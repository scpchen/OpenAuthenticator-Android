package com.openauthenticator.android.data

import java.net.URLDecoder
import java.util.Base64

/**
 * Parser for Google Authenticator's `otpauth-migration://offline?data=...` export QR codes.
 * Ported from GoogleAuthenticatorMigration.ets.
 */
object GoogleAuthMigration {
    data class OtpParameter(
        val secret: String,
        val name: String,
        val issuer: String,
        val algorithm: String,
        val digits: Int,
        val type: String,
        val counter: Long
    )

    private const val PREFIX = "otpauth-migration://offline?"

    fun parse(uri: String): List<OtpParameter> {
        if (!uri.lowercase().startsWith(PREFIX)) return emptyList()
        val data = queryValue(uri.substring(PREFIX.length), "data")
        if (data.isEmpty()) return emptyList()
        return try {
            parsePayload(decodePayload(data))
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun decodePayload(data: String): ByteArray {
        var normalized = data.replace(" ", "+").replace("-", "+").replace("_", "/")
        while (normalized.length % 4 != 0) {
            normalized += "="
        }
        return Base64.getDecoder().decode(normalized)
    }

    private fun parsePayload(payload: ByteArray): List<OtpParameter> {
        val records = ArrayList<OtpParameter>()
        val reader = ProtoReader(payload)
        while (reader.hasRemaining()) {
            val tag = reader.readVarint()
            val field = (tag shr 3).toInt()
            val wireType = (tag and 7L).toInt()
            if (field == 1 && wireType == 2) {
                val record = parseParameter(reader.readBytes())
                if (record.secret.isNotEmpty() && record.algorithm.isNotEmpty()) {
                    records.add(record)
                }
            } else {
                reader.skip(wireType)
            }
        }
        return records
    }

    private fun parseParameter(payload: ByteArray): OtpParameter {
        var secret = ""
        var name = ""
        var issuer = ""
        var algorithm = "SHA1"
        var digits = 6
        var type = "TOTP"
        var counter = 0L
        val reader = ProtoReader(payload)
        while (reader.hasRemaining()) {
            val tag = reader.readVarint()
            val field = (tag shr 3).toInt()
            val wireType = (tag and 7L).toInt()
            when {
                field == 1 && wireType == 2 -> secret = base32(reader.readBytes())
                field == 2 && wireType == 2 -> name = String(reader.readBytes(), Charsets.UTF_8)
                field == 3 && wireType == 2 -> issuer = String(reader.readBytes(), Charsets.UTF_8)
                field == 4 && wireType == 0 -> algorithm = algorithm(reader.readVarint())
                field == 5 && wireType == 0 -> digits = if (reader.readVarint() == 2L) 8 else 6
                field == 6 && wireType == 0 -> type = if (reader.readVarint() == 1L) "HOTP" else "TOTP"
                field == 7 && wireType == 0 -> counter = reader.readVarint()
                else -> reader.skip(wireType)
            }
        }
        return OtpParameter(secret, name, issuer, algorithm, digits, type, counter)
    }

    private fun queryValue(query: String, key: String): String {
        for (pair in query.split("&")) {
            val equalIndex = pair.indexOf('=')
            val rawKey = if (equalIndex >= 0) pair.substring(0, equalIndex) else pair
            if (decode(rawKey) == key) {
                return decode(if (equalIndex >= 0) pair.substring(equalIndex + 1) else "")
            }
        }
        return ""
    }

    private fun decode(value: String): String {
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Throwable) {
            value
        }
    }

    private fun algorithm(value: Long): String {
        return when (value) {
            2L -> "SHA256"
            3L -> "SHA512"
            4L -> ""
            else -> "SHA1"
        }
    }

    private fun base32(bytes: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val result = StringBuilder()
        var buffer = 0
        var bits = 0
        for (byte in bytes) {
            buffer = (buffer shl 8) or (byte.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                result.append(alphabet[(buffer shr bits) and 31])
            }
            buffer = if (bits > 0) buffer and ((1 shl bits) - 1) else 0
        }
        if (bits > 0) {
            result.append(alphabet[(buffer shl (5 - bits)) and 31])
        }
        return result.toString()
    }

    private class ProtoReader(private val bytes: ByteArray) {
        private var offset = 0

        fun hasRemaining(): Boolean = offset < bytes.size

        fun readVarint(): Long {
            var value = 0L
            var multiplier = 1L
            var index = 0
            while (index < 10 && offset < bytes.size) {
                val byte = bytes[offset++].toInt() and 0xff
                value += (byte and 0x7f).toLong() * multiplier
                if ((byte and 0x80) == 0) {
                    return value
                }
                multiplier *= 128L
                index++
            }
            return value
        }

        fun readBytes(): ByteArray {
            val length = readVarint().toInt()
            val end = minOf(offset + length, bytes.size)
            val value = bytes.copyOfRange(offset, maxOf(offset, end))
            offset = end
            return value
        }

        fun skip(wireType: Int) {
            when (wireType) {
                0 -> readVarint()
                1 -> offset = minOf(offset + 8, bytes.size)
                2 -> readBytes()
                5 -> offset = minOf(offset + 4, bytes.size)
                else -> offset = bytes.size
            }
        }
    }
}
