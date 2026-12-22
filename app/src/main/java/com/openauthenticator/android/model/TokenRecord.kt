package com.openauthenticator.android.model

import com.openauthenticator.android.crypto.Totp

data class TokenRecord(
    var id: String = "",
    var name: String = "",
    var remark: String = "",
    var type: String = "TOTP",
    var algorithm: String = "SHA1",
    var secret: String = "",
    var logoUri: String = "",
    var logoLightUri: String = "",
    var logoDarkUri: String = "",
    var logoSource: String = "",
    var digits: Int = 6,
    var period: Int = 30,
    var counter: Long = 0,
    var steamData: String = "",
    var createdAt: Long = 0,
    var modifiedTime: Long = 0
) {
    fun normalizedType(): String = normalizeType(type)

    fun isHotp(): Boolean = normalizedType() == "HOTP"

    fun isSteam(): Boolean = normalizedType() == "Steam"

    fun code(timeMs: Long = System.currentTimeMillis(), counterOverride: Long = counter): String {
        return Totp.generate(
            secret = secret,
            timeMs = timeMs,
            algorithm = effectiveAlgorithm(),
            digits = effectiveDigits(),
            periodSeconds = effectivePeriod(),
            type = normalizedType(),
            counter = counterOverride
        )
    }

    fun formattedCode(timeMs: Long = System.currentTimeMillis(), counterOverride: Long = counter): String {
        return Totp.formatCode(code(timeMs, counterOverride))
    }

    fun nextFormattedCode(timeMs: Long = System.currentTimeMillis()): String {
        val nextTime = if (isHotp()) timeMs else timeMs + effectivePeriod() * 1000L
        val nextCounter = if (isHotp()) counter + 1 else counter
        return Totp.formatCode(code(nextTime, nextCounter))
    }

    fun effectiveAlgorithm(): String = if (normalizedType() == "TOTP") Totp.normalizeAlgorithm(algorithm) else "SHA1"

    fun effectiveDigits(): Int {
        return when (normalizedType()) {
            "Steam" -> 5
            "HOTP" -> if (digits == 8) 8 else 6
            else -> if (digits == 4 || digits == 8) digits else 6
        }
    }

    fun effectivePeriod(): Int = if (normalizedType() == "TOTP" && period == 60) 60 else 30

    fun displayName(): String {
        val trimmedRemark = remark.trim()
        if (trimmedRemark.isEmpty()) return name
        return "$name (${remark.trim()})"
    }

    /**
     * Localized display name: the original app uses a full-width bracket for CJK and a half-width
     * bracket for English locales.
     */
    fun displayName(useAsciiParentheses: Boolean): String {
        val trimmedRemark = remark.trim()
        if (trimmedRemark.isEmpty()) return name
        return if (useAsciiParentheses) {
            "$name ($trimmedRemark)"
        } else {
            "$name（$trimmedRemark）"
        }
    }

    fun sanitized(): TokenRecord {
        val normalizedType = normalizeType(type)
        val normalizedAlgorithm = if (normalizedType == "TOTP") Totp.normalizeAlgorithm(algorithm) else "SHA1"
        val normalizedDigits = when (normalizedType) {
            "Steam" -> 5
            "HOTP" -> if (digits == 8) 8 else 6
            else -> if (digits == 4 || digits == 8) digits else 6
        }
        val normalizedPeriod = if (normalizedType == "TOTP" && period == 60) 60 else 30
        val normalizedCounter = if (counter > 0) counter else 0L
        val created = if (createdAt > 0) createdAt else System.currentTimeMillis()
        return copy(
            type = normalizedType,
            algorithm = normalizedAlgorithm,
            digits = normalizedDigits,
            period = normalizedPeriod,
            counter = normalizedCounter,
            createdAt = created,
            modifiedTime = if (modifiedTime > 0) modifiedTime else created
        )
    }

    companion object {
        fun normalizeType(type: String): String {
            val normalized = type.trim().uppercase()
            return when (normalized) {
                "STEAM" -> "Steam"
                "HOTP" -> "HOTP"
                else -> "TOTP"
            }
        }
    }
}

data class SteamGuardData(
    var accountName: String = "",
    var steamId: String = "",
    var sharedSecret: String = "",
    var identitySecret: String = "",
    var deviceId: String = "",
    var accessToken: String = "",
    var refreshToken: String = "",
    var sessionId: String = "",
    var revocationCode: String = "",
    var serialNumber: String = "",
    var uri: String = "",
    var serverTime: Double = 0.0,
    var tokenGid: String = "",
    var secret1: String = "",
    var status: Int = 0,
    var fullyEnrolled: Boolean = false,
    var maFile: String = ""
)
