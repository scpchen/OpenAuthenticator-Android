package com.openauthenticator.android.crypto

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object Totp {
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val BASE64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val STEAM_ALPHABET = "23456789BCDFGHJKMNPQRTVWXY"
    const val STEAM_CODE_LENGTH = 5
    const val DEFAULT_PERIOD = 30
    const val DEFAULT_DIGITS = 6
    val SUPPORTED_ALGORITHMS = listOf("SHA1", "SHA3", "SHA224", "SHA256", "SHA384", "SHA512")

    fun generate(
        secret: String,
        timeMs: Long = System.currentTimeMillis(),
        algorithm: String = "SHA1",
        digits: Int = DEFAULT_DIGITS,
        periodSeconds: Int = DEFAULT_PERIOD,
        type: String = "TOTP",
        counter: Long = 0L
    ): String {
        val normalizedType = normalizeType(type)
        val normalizedDigits = normalizeDigits(digits, normalizedType)
        val normalizedPeriod = normalizePeriod(periodSeconds)
        val key = decodeSecret(secret, normalizedType)
        if (key.isEmpty()) {
            return zeroCode(normalizedType, normalizedDigits)
        }
        val seconds = timeMs / 1000
        val movingFactor = if (normalizedType == "HOTP") normalizeCounter(counter) else seconds / normalizedPeriod
        val digest = hmac(key, counterToBytes(movingFactor), if (normalizedType == "STEAM") "SHA1" else algorithm)
        if (digest.size < 4) {
            return zeroCode(normalizedType, normalizedDigits)
        }
        if (normalizedType == "STEAM") {
            return steamCode(digest)
        }
        val offset = digest[digest.size - 1].toInt() and 0x0f
        if (offset + 3 >= digest.size) {
            return zeroCode(normalizedType, normalizedDigits)
        }
        val binary = ((digest[offset].toInt() and 0x7f) shl 24) or
            ((digest[offset + 1].toInt() and 0xff) shl 16) or
            ((digest[offset + 2].toInt() and 0xff) shl 8) or
            (digest[offset + 3].toInt() and 0xff)
        var modulus = 1L
        repeat(normalizedDigits) { modulus *= 10L }
        val code = (binary.toLong() and 0xffffffffL) % modulus
        return code.toString().padStart(normalizedDigits, '0')
    }

    fun remainingSeconds(timeMs: Long = System.currentTimeMillis(), periodSeconds: Int = DEFAULT_PERIOD): Int {
        val normalizedPeriod = normalizePeriod(periodSeconds)
        val seconds = timeMs / 1000
        val elapsed = (seconds % normalizedPeriod).toInt()
        return normalizedPeriod - elapsed
    }

    fun formatCode(code: String): String {
        if (code.length <= 4 || !isNumericCode(code)) {
            return code
        }
        val splitIndex = code.length / 2
        return code.substring(0, splitIndex) + " " + code.substring(splitIndex)
    }

    fun isValidSecret(secret: String, type: String = "TOTP"): Boolean {
        return decodeSecret(secret, normalizeType(type)).isNotEmpty()
    }

    fun normalizeSecret(secret: String, type: String = "TOTP"): String {
        val normalizedType = normalizeType(type)
        val base32 = normalizeBase32(secret)
        if (isValidBase32(base32)) {
            return base32
        }
        if (normalizedType == "STEAM") {
            val base64 = normalizeBase64(secret)
            if (isValidBase64(base64)) {
                return base64
            }
        }
        return ""
    }

    fun normalizeType(type: String): String {
        val normalized = type.trim().uppercase()
        if (normalized == "STEAM") return "STEAM"
        if (normalized == "HOTP") return "HOTP"
        return "TOTP"
    }

    fun normalizeAlgorithm(algorithm: String): String {
        val normalized = algorithm.trim().uppercase().replace("-", "")
        return if (SUPPORTED_ALGORITHMS.contains(normalized)) normalized else "SHA1"
    }

    private fun zeroCode(type: String, digits: Int): String {
        return "0".repeat(if (type == "STEAM") STEAM_CODE_LENGTH else digits)
    }

    private fun normalizeDigits(digits: Int, type: String): Int {
        if (type == "STEAM") return STEAM_CODE_LENGTH
        if (type == "HOTP") return if (digits == 8) 8 else DEFAULT_DIGITS
        if (digits == 4 || digits == 8) return digits
        return DEFAULT_DIGITS
    }

    private fun normalizePeriod(periodSeconds: Int): Int = if (periodSeconds == 60) 60 else DEFAULT_PERIOD

    private fun normalizeCounter(counter: Long): Long = if (counter > 0) counter else 0L

    private fun steamCode(digest: ByteArray): String {
        val offset = digest[digest.size - 1].toInt() and 0x0f
        var code = (((digest[offset].toInt() and 0x7f) shl 24) or
            ((digest[offset + 1].toInt() and 0xff) shl 16) or
            ((digest[offset + 2].toInt() and 0xff) shl 8) or
            (digest[offset + 3].toInt() and 0xff)).toLong() and 0xffffffffL
        val result = StringBuilder()
        for (index in 0 until STEAM_CODE_LENGTH) {
            result.append(STEAM_ALPHABET[(code % STEAM_ALPHABET.length).toInt()])
            code /= STEAM_ALPHABET.length.toLong()
        }
        return result.toString()
    }

    private fun isNumericCode(code: String): Boolean {
        for (char in code) {
            if (char < '0' || char > '9') return false
        }
        return true
    }

    private fun hmac(key: ByteArray, message: ByteArray, algorithm: String): ByteArray {
        val normalizedAlgorithm = normalizeAlgorithm(algorithm)
        val macName = when (normalizedAlgorithm) {
            "SHA3" -> "HmacSHA3-256"
            "SHA224" -> "HmacSHA224"
            "SHA256" -> "HmacSHA256"
            "SHA384" -> "HmacSHA384"
            "SHA512" -> "HmacSHA512"
            else -> "HmacSHA1"
        }
        try {
            val mac = Mac.getInstance(macName)
            mac.init(SecretKeySpec(key, macName))
            return mac.doFinal(message)
        } catch (_: Throwable) {
            if (normalizedAlgorithm == "SHA3") {
                return Keccak.hmacSha3_256(key, message)
            }
            return ByteArray(0)
        }
    }

    private fun decodeSecret(secret: String, type: String): ByteArray {
        val base32 = normalizeBase32(secret)
        if (isValidBase32(base32)) {
            return decodeBase32(base32)
        }
        if (type == "STEAM") {
            val base64 = normalizeBase64(secret)
            if (isValidBase64(base64)) {
                return decodeBase64(base64)
            }
        }
        return ByteArray(0)
    }

    private fun normalizeBase32(value: String): String {
        return value.trim().replace(Regex("[\\s-]"), "").replace(Regex("=+$"), "").uppercase()
    }

    private fun isValidBase32(value: String): Boolean {
        if (value.length < 6 || listOf(1, 3, 6).contains(value.length % 8)) {
            return false
        }
        for (char in value) {
            val isLetter = char in 'A'..'Z'
            val isDigit = char in '2'..'7'
            if (!isLetter && !isDigit) {
                return false
            }
        }
        return decodeBase32(value).size >= 4
    }

    private fun decodeBase32(value: String): ByteArray {
        val bytes = ArrayList<Byte>()
        var buffer = 0
        var bitsLeft = 0
        for (char in value) {
            val alphabetIndex = BASE32_ALPHABET.indexOf(char)
            if (alphabetIndex < 0) return ByteArray(0)
            buffer = (buffer shl 5) or alphabetIndex
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                bytes.add(((buffer shr bitsLeft) and 0xff).toByte())
            }
        }
        return bytes.toByteArray()
    }

    private fun normalizeBase64(value: String): String {
        return value.trim().replace(Regex("\\s"), "").replace('-', '+').replace('_', '/')
    }

    private fun isValidBase64(value: String): Boolean {
        if (value.length < 8 || value.length % 4 == 1) {
            return false
        }
        var paddingStarted = false
        var paddingCount = 0
        for (char in value) {
            if (char == '=') {
                paddingStarted = true
                paddingCount++
                if (paddingCount > 2) return false
            } else if (paddingStarted || BASE64_ALPHABET.indexOf(char) < 0) {
                return false
            }
        }
        return decodeBase64(value).size >= 10
    }

    private fun decodeBase64(value: String): ByteArray {
        val normalized = value.replace(Regex("=+$"), "")
        val bytes = ArrayList<Byte>()
        var buffer = 0
        var bitsLeft = 0
        for (char in normalized) {
            val alphabetIndex = BASE64_ALPHABET.indexOf(char)
            if (alphabetIndex < 0) return ByteArray(0)
            buffer = (buffer shl 6) or alphabetIndex
            bitsLeft += 6
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                bytes.add(((buffer shr bitsLeft) and 0xff).toByte())
            }
        }
        return bytes.toByteArray()
    }

    private fun counterToBytes(counter: Long): ByteArray {
        val bytes = ByteArray(8)
        var value = counter
        for (index in 7 downTo 0) {
            bytes[index] = (value and 0xff).toByte()
            value = value ushr 8
        }
        return bytes
    }
}
