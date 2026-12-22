package com.openauthenticator.android.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.openauthenticator.android.model.TokenRecord
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local token storage. The plaintext JSON is encrypted with an AES-256-GCM key that never leaves
 * the Android Keystore, then written to app-private storage.
 */
class TokenStore(context: Context) {
    private val appContext = context.applicationContext
    private val file = File(appContext.filesDir, "tokens.dat")
    private val gson = Gson()

    @Synchronized
    fun load(): MutableList<TokenRecord> {
        val records = readPlainRecords()
        if (records == null) {
            return mutableListOf()
        }
        return records.map { it.sanitized() }.toMutableList()
    }

    @Synchronized
    fun save(tokens: List<TokenRecord>): Boolean {
        return try {
            val payload = JsonObject().apply {
                addProperty("version", 1)
                add("tokens", gson.toJsonTree(tokens))
            }
            val plain = gson.toJson(payload).toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain)
            val out = ByteArray(2 + iv.size + encrypted.size)
            out[0] = FORMAT_VERSION
            out[1] = iv.size.toByte()
            System.arraycopy(iv, 0, out, 2, iv.size)
            System.arraycopy(encrypted, 0, out, 2 + iv.size, encrypted.size)
            val tmp = File(appContext.filesDir, "tokens.dat.tmp")
            tmp.writeBytes(out)
            if (!tmp.renameTo(file)) {
                file.writeBytes(out)
                tmp.delete()
            }
            true
        } catch (e: Throwable) {
            Log.e(TAG, "save failed", e)
            false
        }
    }

    private fun readPlainRecords(): List<TokenRecord>? {
        if (!file.exists()) {
            return mutableListOf()
        }
        return try {
            val bytes = file.readBytes()
            if (bytes.size < 14 || bytes[0].toInt() != FORMAT_VERSION.toInt()) {
                return null
            }
            val ivLength = bytes[1].toInt() and 0xff
            if (bytes.size <= 2 + ivLength) {
                return null
            }
            val iv = bytes.copyOfRange(2, 2 + ivLength)
            val encrypted = bytes.copyOfRange(2 + ivLength, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(encrypted)
            val root = JsonParser.parseString(String(plain, Charsets.UTF_8)).asJsonObject
            val array = root.getAsJsonArray("tokens") ?: return mutableListOf()
            val type = object : TypeToken<List<TokenRecord>>() {}.type
            val list: List<TokenRecord> = gson.fromJson(array, type)
            list.toMutableList()
        } catch (e: Throwable) {
            Log.e(TAG, "load failed", e)
            null
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
        keyStore.load(null)
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val TAG = "TokenStore"
        private const val FORMAT_VERSION: Byte = 1
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "open_authenticator_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
