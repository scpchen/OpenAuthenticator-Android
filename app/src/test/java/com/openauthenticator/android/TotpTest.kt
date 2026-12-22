package com.openauthenticator.android

import com.openauthenticator.android.crypto.Keccak
import com.openauthenticator.android.crypto.Totp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TotpTest {
    private val sha1Key = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
    private val sha256Key = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZA"
    private val sha512Key = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQGEZDGNA"

    @Test
    fun rfc6238Vectors() {
        val sha1 = mapOf(
            59L to "94287082",
            1111111109L to "07081804",
            1111111111L to "14050471",
            1234567890L to "89005924",
            2000000000L to "69279037",
            20000000000L to "65353130"
        )
        val sha256 = mapOf(
            59L to "46119246",
            1111111109L to "68084774",
            1111111111L to "67062674",
            1234567890L to "91819424",
            2000000000L to "90698825",
            20000000000L to "77737706"
        )
        val sha512 = mapOf(
            59L to "90693936",
            1111111109L to "25091201",
            1111111111L to "99943326",
            1234567890L to "93441116",
            2000000000L to "38618901",
            20000000000L to "47863826"
        )
        for ((time, expected) in sha1) {
            assertEquals(expected, Totp.generate(sha1Key, time * 1000, "SHA1", 8, 30, "TOTP"))
        }
        for ((time, expected) in sha256) {
            assertEquals(expected, Totp.generate(sha256Key, time * 1000, "SHA256", 8, 30, "TOTP"))
        }
        for ((time, expected) in sha512) {
            assertEquals(expected, Totp.generate(sha512Key, time * 1000, "SHA512", 8, 30, "TOTP"))
        }
    }

    @Test
    fun rfc4226HotpVectors() {
        val expected = listOf("755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489")
        expected.forEachIndexed { counter, code ->
            assertEquals(code, Totp.generate(sha1Key, 0, "SHA1", 6, 30, "HOTP", counter.toLong()))
        }
    }

    @Test
    fun extraAlgorithms() {
        assertEquals("812810", Totp.generate(sha1Key, 0, "SHA224", 6, 30, "HOTP", 1))
        assertEquals("080675", Totp.generate(sha1Key, 0, "SHA384", 6, 30, "HOTP", 1))
        assertEquals("GG5F5", Totp.generate("MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=", 0, "SHA1", 6, 30, "Steam", 0))
    }

    @Test
    fun lowerCaseAndSpacedSecretIsAccepted() {
        assertEquals("94287082", Totp.generate("gezd gnbv gy3t qojq gezd gnbv gy3t qojq", 59000, "SHA1", 8, 30))
    }

    @Test
    fun invalidSecrets() {
        assertFalse(Totp.isValidSecret("", "TOTP"))
        assertFalse(Totp.isValidSecret("abc", "TOTP"))
        assertFalse(Totp.isValidSecret("0189!!!!", "TOTP"))
        assertTrue(Totp.isValidSecret(sha1Key, "TOTP"))
        assertTrue(Totp.isValidSecret("MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=", "Steam"))
        assertFalse(Totp.isValidSecret("MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=", "TOTP"))
    }

    @Test
    fun formatCode() {
        assertEquals("123 456", Totp.formatCode("123456"))
        assertEquals("0123 4567", Totp.formatCode("01234567"))
        assertEquals("1234", Totp.formatCode("1234"))
        assertEquals("GG5F5", Totp.formatCode("GG5F5"))
    }

    @Test
    fun remainingSeconds() {
        assertEquals(30, Totp.remainingSeconds(30_000))
        assertEquals(29, Totp.remainingSeconds(31_000))
        assertEquals(1, Totp.remainingSeconds(59_500))
        assertEquals(60, Totp.remainingSeconds(60_000, 60))
    }

    @Test
    fun keccakVectors() {
        assertEquals("a7ffc6f8bf1ed76651c14756a061d662f580ff4de43b49fa82d80a4b80f8434a", hex(Keccak.sha3_256(ByteArray(0))))
        assertEquals("3a985da74fe225b2045c172d6bd390bd855f086e3e9d525b46bfe24511431532", hex(Keccak.sha3_256("abc".toByteArray())))
        assertEquals("806e97c421ed9e8a19dd4c5898664602e4b153379ff6fb9d6bd8b13571610203", hex(Keccak.hmacSha3_256("12345678901234567890".toByteArray(), "abc".toByteArray())))
        assertEquals("ac9c7e65e8d5a7399a794aaf26a4ee7c8ac2334b829d4d01c97bab8aa060b683", hex(Keccak.hmacSha3_256(ByteArray(200) { 'k'.code.toByte() }, "abc".toByteArray())))
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
