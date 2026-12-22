package com.openauthenticator.android.data

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.openauthenticator.android.crypto.Totp
import com.openauthenticator.android.model.SteamGuardData
import com.openauthenticator.android.model.TokenRecord
import com.openauthenticator.android.ui.I18n
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Import / export logic ported from the HarmonyOS OpenAuthenticator (Index.ets + SteamGuardData.ets).
 */
object ImportExport {
    private val ALGORITHM_OPTIONS = listOf("SHA1", "SHA3", "SHA224", "SHA256", "SHA384", "SHA512")
    private val gson = Gson()
    private val prettyGson: Gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
    private val random = SecureRandom()

    data class ImportResult(val records: List<TokenRecord>, val rejected: Int)

    data class MergeResult(val tokens: MutableList<TokenRecord>, val added: Int, val updated: Int)

    private class Collector {
        val records = ArrayList<TokenRecord>()
        var rejected = 0
    }

    fun newId(): String {
        val suffix = random.nextInt(1_000_000)
        return "${System.currentTimeMillis()}-$suffix"
    }

    fun normalizeAlgorithm(algorithm: String): String {
        val normalized = algorithm.trim().uppercase().replace("-", "")
        val candidate = if (normalized.startsWith("SHA3")) "SHA3" else normalized
        return if (ALGORITHM_OPTIONS.contains(candidate)) candidate else "SHA1"
    }

    private fun isKnownAlgorithm(algorithm: String): Boolean {
        val normalized = algorithm.trim().uppercase().replace("-", "")
        val candidate = if (normalized.startsWith("SHA3")) "SHA3" else normalized
        return ALGORITHM_OPTIONS.contains(candidate)
    }

    fun standardAlgorithmForType(type: String, algorithm: String): String {
        return if (type == "TOTP") normalizeAlgorithm(algorithm) else "SHA1"
    }

    fun standardDigitsForType(type: String, digits: Int?): Int {
        if (type == "Steam") return 5
        if (type == "HOTP") return if (digits == 8) 8 else 6
        if (digits == 4 || digits == 8) return digits!!
        return 6
    }

    fun standardPeriodForType(type: String, period: Int?): Int {
        if (type == "Steam" || type == "HOTP") return 30
        return if (period == 60) 60 else 30
    }

    private fun normalizeCounter(counter: Long?): Long = if (counter != null && counter > 0) counter else 0L

    fun parseImportedTokenContent(content: String): ImportResult {
        val collector = Collector()
        val trimmed = content.trim().removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) {
            return ImportResult(emptyList(), 0)
        }

        val sdaData = parseSdaMaFile(trimmed)
        if (sdaData != null && sdaData.sharedSecret.isNotEmpty()) {
            collector.records.add(
                createImportedTokenRecord(
                    name = sdaData.accountName.ifEmpty { I18n.t("Steam 令牌") },
                    remark = "Steam",
                    secret = sdaData.sharedSecret,
                    type = "Steam",
                    algorithm = "SHA1",
                    digits = 5,
                    period = 30,
                    counter = 0L,
                    steamData = serializeSteamGuardData(sdaData)
                )
            )
            return uniqueTokenRecordsWithValidation(collector.records, true)
        }

        var parsedJson = false
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                collectImportedJsonTokens(JsonParser.parseString(trimmed), collector)
                parsedJson = true
            } catch (_: Throwable) {
                parsedJson = false
            }
        }

        if (!parsedJson) {
            val lines = trimmed.split(Regex("\\r?\\n"))
            val header = importHeader(lines)
            lines.forEachIndexed { index, line ->
                val record = parseImportedLine(line, header, index)
                if (record != null) {
                    collector.records.add(record)
                }
            }
        }
        return uniqueTokenRecordsWithValidation(collector.records, true)
    }

    private fun importHeader(lines: List<String>): Map<String, Int> {
        val header = HashMap<String, Int>()
        if (lines.isEmpty()) return header
        val columns = splitImportLine(lines[0])
        val hasSecret = columns.any { it.trim().lowercase() == "secret" }
        if (!hasSecret) return header
        columns.forEachIndexed { index, column ->
            header[column.trim().lowercase()] = index
        }
        return header
    }

    private fun parseImportedLine(line: String, header: Map<String, Int>, index: Int): TokenRecord? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        val uriStart = trimmed.indexOf("otpauth://")
        if (uriStart >= 0) {
            return createTokenFromScannedValue(trimmed.substring(uriStart))
        }
        val columns = splitImportLine(trimmed)
        if (columns.isEmpty() || (header.isNotEmpty() && index == 0)) return null

        if (header.isNotEmpty()) {
            val secret = headerValue(columns, header, "secret")
            if (secret.isEmpty()) return null
            return createImportedTokenRecord(
                name = headerValue(columns, header, "name").ifEmpty { headerValue(columns, header, "account") },
                remark = headerValue(columns, header, "issuer").ifEmpty { headerValue(columns, header, "remark") },
                secret = secret,
                type = headerValue(columns, header, "type"),
                algorithm = headerValue(columns, header, "algorithm").ifEmpty { headerValue(columns, header, "algo") },
                digits = parseIntOrNull(headerValue(columns, header, "digits")),
                period = parseIntOrNull(headerValue(columns, header, "period")),
                counter = parseLongOrNull(headerValue(columns, header, "counter"))
            )
        }

        if (columns.size >= 2) {
            return createImportedTokenRecord(
                name = columns[0],
                remark = if (columns.size > 2) columns[2] else "",
                secret = columns[1],
                type = if (columns.size > 3) columns[3] else "TOTP",
                algorithm = if (columns.size > 4) columns[4] else "SHA1",
                digits = if (columns.size > 5) parseIntOrNull(columns[5]) else 6,
                period = if (columns.size > 6) parseIntOrNull(columns[6]) else 30,
                counter = if (columns.size > 7) parseLongOrNull(columns[7]) else 0L
            )
        }
        return createImportedTokenRecord(
            name = I18n.t("导入令牌") + (index + 1),
            remark = "",
            secret = columns[0],
            type = "TOTP",
            algorithm = "SHA1",
            digits = 6,
            period = 30,
            counter = 0L
        )
    }

    private fun splitImportLine(line: String): List<String> {
        val delimiter = when {
            line.contains('\t') -> '\t'
            line.contains(';') -> ';'
            else -> ','
        }
        return line.split(delimiter).map { it.trim().replace(Regex("^\"|\"$"), "") }
    }

    private fun headerValue(columns: List<String>, header: Map<String, Int>, key: String): String {
        val index = header[key] ?: return ""
        if (index < 0 || index >= columns.size) return ""
        return columns[index].trim()
    }

    private fun collectImportedJsonTokens(value: JsonElement, collector: Collector) {
        if (value.isJsonPrimitive && value.asJsonPrimitive.isString) {
            val text = value.asString
            val normalized = text.trim().lowercase()
            if (normalized.startsWith("otpauth://") || normalized.startsWith("otpauth-migration://offline?")) {
                val imported = createTokensFromScannedValue(text)
                if (imported.isEmpty()) collector.rejected++
                collector.records.addAll(imported)
            }
            return
        }
        if (value.isJsonArray) {
            value.asJsonArray.forEach { collectImportedJsonTokens(it, collector) }
            return
        }
        if (!value.isJsonObject) return
        val source = value.asJsonObject

        val tokenItems = importedJsonValue(source, "tokens")
        if (tokenItems != null && tokenItems.isJsonArray) {
            tokenItems.asJsonArray.forEach { collectImportedJsonTokens(it, collector) }
            return
        }
        val uriItems = importedJsonValue(source, "uris")
        if (uriItems != null && uriItems.isJsonArray) {
            uriItems.asJsonArray.forEach { collectImportedJsonTokens(it, collector) }
            return
        }

        val uri = firstString(source, listOf("uri", "url", "totp", "otpUri", "otpAuthUri", "otpauth", "otpAuth"))
        val embeddedSteamData = firstString(source, listOf("steamData"))
        if (uri.isNotEmpty() && embeddedSteamData.isEmpty() && (uri.startsWith("otpauth://", true) || uri.startsWith("otpauth-migration://", true) || uri.startsWith("{") || uri.startsWith("["))) {
            val uriRecords = createTokensFromScannedValue(uri)
            if (uriRecords.isEmpty()) collector.rejected++
            collector.records.addAll(uriRecords)
            return
        }

        val info = objectValue(importedJsonValue(source, "info"))
        val otp = objectValue(importedJsonValue(source, "otp"))
        val steamSession = objectValue(importedJsonValue(source, "Session")) ?: objectValue(importedJsonValue(source, "session"))
        val tokenSource = info ?: otp ?: source
        val secretKeys = listOf("secret", "secretKey", "secret_key", "shared_secret", "tokenSecret", "otpSecret", "otp_secret", "seed", "key")
        val secret = firstString(source, secretKeys).ifEmpty { firstString(tokenSource, secretKeys) }
        if (secret.isNotEmpty()) {
            var jsonType = firstString(source, listOf("type", "tokenType", "otpType", "otp_type"))
                .ifEmpty { firstString(tokenSource, listOf("type", "tokenType", "otpType", "otp_type")) }
            if (jsonType.isEmpty() && firstString(tokenSource, listOf("shared_secret")).isNotEmpty()) {
                jsonType = "Steam"
            }
            var steamData = ""
            if (TokenRecord.normalizeType(jsonType) == "Steam") {
                val stored = parseSteamGuardData(firstString(source, listOf("steamData")))
                val normalized = SteamGuardData(
                    accountName = firstString(source, listOf("account_name", "accountName", "username", "name")).ifEmpty { stored.accountName },
                    steamId = firstString(source, listOf("steamid", "steamId", "steamID"))
                        .ifEmpty { if (steamSession != null) firstString(steamSession, listOf("SteamID", "steamId", "steamid")) else "" }
                        .ifEmpty { stored.steamId },
                    sharedSecret = firstString(source, listOf("shared_secret", "sharedSecret")).ifEmpty { secret }.ifEmpty { stored.sharedSecret },
                    identitySecret = firstString(source, listOf("identity_secret", "identitySecret")).ifEmpty { stored.identitySecret },
                    deviceId = firstString(source, listOf("device_id", "deviceId", "deviceID")).ifEmpty { stored.deviceId },
                    accessToken = firstString(source, listOf("access_token", "accessToken"))
                        .ifEmpty { if (steamSession != null) firstString(steamSession, listOf("AccessToken", "accessToken")) else "" }
                        .ifEmpty { stored.accessToken },
                    refreshToken = firstString(source, listOf("refresh_token", "refreshToken"))
                        .ifEmpty { if (steamSession != null) firstString(steamSession, listOf("RefreshToken", "refreshToken")) else "" }
                        .ifEmpty { stored.refreshToken },
                    sessionId = firstString(source, listOf("session_id", "sessionId"))
                        .ifEmpty { if (steamSession != null) firstString(steamSession, listOf("SessionID", "sessionId")) else "" }
                        .ifEmpty { stored.sessionId },
                    revocationCode = firstString(source, listOf("revocation_code", "revocationCode")).ifEmpty { stored.revocationCode },
                    serialNumber = firstString(source, listOf("serial_number", "serialNumber")).ifEmpty { stored.serialNumber },
                    uri = firstString(source, listOf("steam_uri")).ifEmpty { stored.uri },
                    serverTime = firstNumber(source, listOf("server_time", "serverTime")).takeIf { it != 0.0 } ?: stored.serverTime,
                    tokenGid = firstString(source, listOf("token_gid", "tokenGid")).ifEmpty { stored.tokenGid },
                    secret1 = firstString(source, listOf("secret_1", "secret1")).ifEmpty { stored.secret1 },
                    status = firstNumber(source, listOf("status")).toInt().takeIf { it != 0 } ?: stored.status,
                    fullyEnrolled = importedJsonValue(source, "fully_enrolled")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
                        ?: stored.fullyEnrolled,
                    maFile = firstString(source, listOf("maFile")).ifEmpty { stored.maFile }
                )
                steamData = serializeSteamGuardData(normalized)
            }
            val nameKeys = listOf("name", "service", "label", "accountName", "account_name", "account", "accountId", "account_id", "username")
            val issuerKeys = listOf("issuer", "remark", "platform", "provider", "vendor", "email")
            collector.records.add(
                createImportedTokenRecord(
                    name = firstString(source, nameKeys).ifEmpty { firstString(tokenSource, nameKeys) },
                    remark = firstString(source, issuerKeys).ifEmpty { firstString(tokenSource, issuerKeys) },
                    secret = secret,
                    type = jsonType,
                    algorithm = firstString(source, listOf("algorithm", "algo")).ifEmpty { firstString(tokenSource, listOf("algorithm", "algo")) },
                    digits = firstNumber(source, listOf("digits")).takeIf { it != 0.0 }?.toInt()
                        ?: firstNumber(tokenSource, listOf("digits")).takeIf { it != 0.0 }?.toInt(),
                    period = firstNumber(source, listOf("period", "interval", "timeStep", "time_step")).takeIf { it != 0.0 }?.toInt()
                        ?: firstNumber(tokenSource, listOf("period", "interval", "timeStep", "time_step")).takeIf { it != 0.0 }?.toInt(),
                    counter = firstNumber(source, listOf("counter")).takeIf { it != 0.0 }?.toLong()
                        ?: firstNumber(tokenSource, listOf("counter")).takeIf { it != 0.0 }?.toLong(),
                    steamData = steamData
                )
            )
            return
        }

        val skipKeys = listOf("uri", "url", "totp", "otpuri", "otpauthuri", "otpauth", "info", "otp")
        for (key in source.keySet()) {
            if (!skipKeys.contains(key.lowercase())) {
                collectImportedJsonTokens(source.get(key), collector)
            }
        }
    }

    fun createImportedTokenRecord(
        name: String,
        remark: String,
        secret: String,
        type: String,
        algorithm: String,
        digits: Int?,
        period: Int?,
        counter: Long?,
        steamData: String = ""
    ): TokenRecord {
        val rawType = type.trim()
        val tokenType = TokenRecord.normalizeType(rawType.ifEmpty { "TOTP" })
        val configValid = isImportedConfigurationValid(rawType, tokenType, algorithm, digits, period, counter)
        val normalizedSecret = if (configValid) Totp.normalizeSecret(secret, tokenType) else ""
        val now = System.currentTimeMillis()
        return TokenRecord(
            id = newId(),
            name = if (name.trim().isNotEmpty()) name.trim() else I18n.t("导入令牌"),
            remark = remark.trim(),
            type = tokenType,
            algorithm = standardAlgorithmForType(tokenType, algorithm.ifEmpty { "SHA1" }),
            secret = normalizedSecret,
            digits = standardDigitsForType(tokenType, digits),
            period = standardPeriodForType(tokenType, period),
            counter = normalizeCounter(counter),
            steamData = if (tokenType == "Steam") steamData else "",
            createdAt = now,
            modifiedTime = now
        )
    }

    private fun isImportedConfigurationValid(
        rawType: String,
        tokenType: String,
        algorithm: String,
        digits: Int?,
        period: Int?,
        counter: Long?
    ): Boolean {
        val normalizedRawType = rawType.trim().uppercase()
        if (normalizedRawType.isNotEmpty() && normalizedRawType != "TOTP" && normalizedRawType != "HOTP" && normalizedRawType != "STEAM") {
            return false
        }
        val normalizedAlgorithm = algorithm.trim().uppercase()
        if (normalizedAlgorithm.isNotEmpty()) {
            if (tokenType == "TOTP" && !isKnownAlgorithm(normalizedAlgorithm)) return false
            if (tokenType != "TOTP" && normalizedAlgorithm != "SHA1" && normalizedAlgorithm != "SHA-1") return false
        }
        if (digits != null && digits > 0) {
            if (tokenType == "Steam" && digits != 5) return false
            if (tokenType == "HOTP" && digits != 6 && digits != 8) return false
            if (tokenType == "TOTP" && digits != 4 && digits != 6 && digits != 8) return false
        }
        if (period != null && period > 0) {
            if (tokenType == "TOTP" && period != 30 && period != 60) return false
            if (tokenType == "Steam" && period != 30) return false
        }
        return counter == null || counter >= 0
    }

    fun isValidTokenRecord(record: TokenRecord): Boolean {
        val type = record.normalizedType()
        return record.name.trim().isNotEmpty() &&
            Totp.isValidSecret(record.secret, type) &&
            isImportedConfigurationValid(type, type, record.algorithm, record.effectiveDigits(), record.effectivePeriod(), record.counter)
    }

    fun uniqueTokenRecordsWithValidation(records: List<TokenRecord>, trackRejected: Boolean): ImportResult {
        val unique = ArrayList<TokenRecord>()
        var rejected = 0
        for (record in records) {
            if (!isValidTokenRecord(record)) {
                if (trackRejected) rejected++
                continue
            }
            val exists = unique.any { it.secret == record.secret && it.name == record.name && it.type == record.type }
            if (!exists) unique.add(record)
        }
        return ImportResult(unique, rejected)
    }

    fun mergeImportedTokens(records: List<TokenRecord>, currentTokens: List<TokenRecord>): MergeResult {
        var updated = 0
        val merged = currentTokens.toMutableList()
        val addedTokens = ArrayList<TokenRecord>()
        for (record in records) {
            val recordType = record.normalizedType()
            val existingIndex = merged.indexOfFirst { token ->
                token.secret == record.secret && token.normalizedType() == recordType &&
                    (recordType == "Steam" || token.name == record.name)
            }
            if (existingIndex < 0) {
                addedTokens.add(record)
                continue
            }
            val current = merged[existingIndex]
            if (recordType != "Steam" || record.steamData.isEmpty() || record.steamData == current.steamData) {
                continue
            }
            merged[existingIndex] = current.copy(
                name = record.name.ifEmpty { current.name },
                remark = record.remark.ifEmpty { current.remark },
                type = "Steam",
                algorithm = "SHA1",
                secret = record.secret,
                digits = 5,
                period = 30,
                counter = 0,
                steamData = record.steamData,
                modifiedTime = System.currentTimeMillis()
            )
            updated++
        }
        val result = ArrayList<TokenRecord>(addedTokens.size + merged.size)
        result.addAll(addedTokens)
        result.addAll(merged)
        return MergeResult(result, addedTokens.size, updated)
    }

    fun createTokensFromScannedValue(scannedValue: String): List<TokenRecord> {
        val trimmed = scannedValue.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val collector = Collector()
            try {
                collectImportedJsonTokens(JsonParser.parseString(trimmed), collector)
            } catch (_: Throwable) {
            }
            return uniqueTokenRecordsWithValidation(collector.records, false).records
        }
        if (trimmed.lowercase().startsWith("otpauth-migration://offline?")) {
            val records = GoogleAuthMigration.parse(trimmed).map { item ->
                createImportedTokenRecord(
                    name = item.name,
                    remark = item.issuer,
                    secret = item.secret,
                    type = item.type,
                    algorithm = item.algorithm,
                    digits = item.digits,
                    period = 30,
                    counter = item.counter
                )
            }
            return uniqueTokenRecordsWithValidation(records, false).records
        }
        val record = createTokenFromScannedValue(trimmed)
        return if (record != null) listOf(record) else emptyList()
    }

    fun createTokenFromScannedValue(scannedValue: String): TokenRecord? {
        val rawValue = scannedValue.trim()
        if (rawValue.isEmpty()) return null

        var name = I18n.t("扫描令牌")
        var remark = ""
        var secret = rawValue
        var type = "TOTP"
        var algorithm = "SHA1"
        var digits = 6
        var period = 30
        var counter = 0L
        val lowerValue = rawValue.lowercase()

        if (lowerValue.startsWith("otpauth://totp/") ||
            lowerValue.startsWith("otpauth://hotp/") ||
            lowerValue.startsWith("otpauth://steam/")
        ) {
            if (lowerValue.startsWith("otpauth://hotp/")) {
                type = "HOTP"
            } else if (lowerValue.startsWith("otpauth://steam/")) {
                type = "Steam"
            }
            val schemeEnd = rawValue.indexOf('/', "otpauth://".length)
            if (schemeEnd < 0) return null
            val payload = rawValue.substring(schemeEnd + 1)
            val queryStart = payload.indexOf('?')
            val rawLabel = if (queryStart >= 0) payload.substring(0, queryStart) else payload
            val label = decodeQrText(rawLabel)
            val params = parseQrQuery(if (queryStart >= 0) payload.substring(queryStart + 1) else "")
            val parsedSecret = params["secret"]?.trim() ?: ""
            if (parsedSecret.isEmpty()) return null

            secret = parsedSecret
            algorithm = normalizeAlgorithm(params["algorithm"] ?: algorithm)
            val parsedDigits = parseIntOrNull(params["digits"] ?: "")
            if (parsedDigits == 4 || parsedDigits == 6 || parsedDigits == 8) digits = parsedDigits
            val parsedPeriod = parseIntOrNull(params["period"] ?: "")
            if (parsedPeriod == 30 || parsedPeriod == 60) period = parsedPeriod
            val parsedCounter = parseLongOrNull(params["counter"] ?: "")
            if (parsedCounter != null && parsedCounter >= 0) counter = parsedCounter
            val issuer = (params["issuer"] ?: "").trim()
            if (issuer.lowercase() == "steam") type = "Steam"
            if (issuer.isNotEmpty()) remark = issuer

            val labelParts = label.split(":")
            if (labelParts.size > 1 && labelParts[1].trim().isNotEmpty()) {
                name = labelParts[1].trim()
                if (remark.isEmpty()) remark = labelParts[0].trim()
            } else if (label.trim().isNotEmpty()) {
                name = label.trim()
            } else if (issuer.isNotEmpty()) {
                name = issuer
            }
        }

        type = TokenRecord.normalizeType(type)
        algorithm = standardAlgorithmForType(type, algorithm)
        digits = standardDigitsForType(type, digits)
        period = standardPeriodForType(type, period)
        secret = Totp.normalizeSecret(secret, type)
        if (secret.isEmpty()) return null

        val now = System.currentTimeMillis()
        return TokenRecord(
            id = newId(),
            name = name,
            remark = remark,
            type = type,
            algorithm = algorithm,
            secret = secret,
            digits = digits,
            period = period,
            counter = counter,
            createdAt = now,
            modifiedTime = now
        )
    }

    private fun parseQrQuery(query: String): Map<String, String> {
        val params = HashMap<String, String>()
        if (query.isEmpty()) return params
        for (pair in query.split("&")) {
            val equalIndex = pair.indexOf('=')
            val rawKey = if (equalIndex >= 0) pair.substring(0, equalIndex) else pair
            val rawValue = if (equalIndex >= 0) pair.substring(equalIndex + 1) else ""
            val key = decodeQrText(rawKey).lowercase()
            if (key.isNotEmpty()) params[key] = decodeQrText(rawValue)
        }
        return params
    }

    private fun decodeQrText(value: String): String {
        return try {
            URLDecoder.decode(value.replace("+", "%20"), "UTF-8")
        } catch (_: Throwable) {
            value
        }
    }

    fun buildOtpAuthUri(token: TokenRecord): String {
        val type = token.normalizedType().lowercase()
        val rawLabel = if (token.remark.trim().isNotEmpty()) "${token.remark.trim()}:${token.name}" else token.name
        val label = encodeComponent(rawLabel)
        val params = ArrayList<String>()
        params.add("secret=" + encodeComponent(token.secret))
        params.add("algorithm=" + (token.algorithm.ifEmpty { "SHA1" }))
        params.add("digits=" + token.effectiveDigits())
        params.add("period=" + token.effectivePeriod())
        if (token.remark.trim().isNotEmpty()) {
            params.add("issuer=" + encodeComponent(token.remark.trim()))
        }
        if (type == "hotp") {
            params.add("counter=" + token.counter)
        }
        return "otpauth://$type/$label?" + params.joinToString("&")
    }

    private fun encodeComponent(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }

    fun buildExportJson(tokens: List<TokenRecord>): String {
        val uris = JsonArray()
        val portableTokens = JsonArray()
        for (token in tokens) {
            val uri = buildOtpAuthUri(token)
            uris.add(uri)
            val portable = JsonObject()
            portable.addProperty("uri", uri)
            portable.addProperty("name", token.name)
            portable.addProperty("issuer", token.remark)
            portable.addProperty("account", token.name)
            portable.addProperty("secret", token.secret)
            portable.addProperty("type", token.normalizedType())
            portable.addProperty("algorithm", token.algorithm.ifEmpty { "SHA1" })
            portable.addProperty("digits", token.effectiveDigits())
            portable.addProperty("period", token.effectivePeriod())
            portable.addProperty("counter", token.counter)
            if (token.normalizedType() == "Steam" && token.steamData.isNotEmpty()) {
                val steam = parseSteamGuardData(token.steamData)
                portable.addProperty("steamData", token.steamData)
                portable.addProperty("shared_secret", steam.sharedSecret)
                portable.addProperty("identity_secret", steam.identitySecret)
                portable.addProperty("device_id", steam.deviceId)
                portable.addProperty("steamid", steam.steamId)
                portable.addProperty("access_token", steam.accessToken)
                portable.addProperty("refresh_token", steam.refreshToken)
                portable.addProperty("session_id", steam.sessionId)
                portable.addProperty("revocation_code", steam.revocationCode)
                portable.addProperty("serial_number", steam.serialNumber)
                portable.addProperty("steam_uri", steam.uri)
                portable.addProperty("server_time", steam.serverTime)
                portable.addProperty("token_gid", steam.tokenGid)
                portable.addProperty("secret_1", steam.secret1)
                portable.addProperty("status", steam.status)
                portable.addProperty("fully_enrolled", steam.fullyEnrolled)
                portable.addProperty("maFile", steam.maFile)
            }
            portableTokens.add(portable)
        }
        val root = JsonObject()
        root.addProperty("encrypted", false)
        root.addProperty("exportDate", isoNow())
        root.addProperty("app", "Authenticator")
        root.addProperty("format", "otpauth-uri")
        root.addProperty("version", 2)
        root.add("uris", uris)
        root.add("tokens", portableTokens)
        return prettyGson.toJson(root)
    }

    fun exportFileName(): String {
        val format = SimpleDateFormat("yyyyMMdd", Locale.US)
        format.timeZone = TimeZone.getDefault()
        return "OpenAuthenticator_backup_${format.format(Date())}.json"
    }

    fun exportStamp(): String {
        val format = SimpleDateFormat("yyyyMMdd", Locale.US)
        format.timeZone = TimeZone.getDefault()
        return format.format(Date())
    }

    private fun isoNow(): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date())
    }

    // region JSON helpers

    private fun importedJsonValue(source: JsonObject, key: String): JsonElement? {
        if (source.has(key)) {
            val value = source.get(key)
            if (value != null && !value.isJsonNull) return value
        }
        val normalizedKey = key.lowercase()
        for (sourceKey in source.keySet()) {
            if (sourceKey.lowercase() == normalizedKey) {
                val value = source.get(sourceKey)
                if (value != null && !value.isJsonNull) return value
            }
        }
        return null
    }

    private fun objectValue(value: JsonElement?): JsonObject? {
        return if (value != null && value.isJsonObject) value.asJsonObject else null
    }

    private fun firstString(source: JsonObject, keys: List<String>): String {
        for (key in keys) {
            val value = importedJsonValue(source, key)
            if (value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                val text = value.asString
                if (text.trim().isNotEmpty()) return text.trim()
            }
        }
        return ""
    }

    private fun firstNumber(source: JsonObject, keys: List<String>): Double {
        for (key in keys) {
            val value = importedJsonValue(source, key)
            if (value != null && value.isJsonPrimitive) {
                val primitive: JsonPrimitive = value.asJsonPrimitive
                if (primitive.isNumber) {
                    return try {
                        primitive.asDouble
                    } catch (_: Throwable) {
                        0.0
                    }
                }
                if (primitive.isString) {
                    primitive.asString.trim().toDoubleOrNull()?.let { return it }
                }
            }
        }
        return 0.0
    }

    private fun parseIntOrNull(value: String): Int? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        return trimmed.toIntOrNull()
    }

    private fun parseLongOrNull(value: String): Long? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        return trimmed.toLongOrNull()
    }

    // endregion

    // region Steam Guard data

    fun emptySteamGuardData(): SteamGuardData = SteamGuardData()

    fun parseSteamGuardData(value: String): SteamGuardData {
        if (value.trim().isEmpty()) return emptySteamGuardData()
        return try {
            val obj = JsonParser.parseString(value).asJsonObject
            SteamGuardData(
                accountName = optString(obj, "accountName"),
                steamId = optString(obj, "steamId"),
                sharedSecret = optString(obj, "sharedSecret"),
                identitySecret = optString(obj, "identitySecret"),
                deviceId = optString(obj, "deviceId"),
                accessToken = optString(obj, "accessToken"),
                refreshToken = optString(obj, "refreshToken"),
                sessionId = optString(obj, "sessionId"),
                revocationCode = optString(obj, "revocationCode"),
                serialNumber = optString(obj, "serialNumber"),
                uri = optString(obj, "uri"),
                serverTime = optDouble(obj, "serverTime"),
                tokenGid = optString(obj, "tokenGid"),
                secret1 = optString(obj, "secret1"),
                status = optInt(obj, "status"),
                fullyEnrolled = obj.has("fullyEnrolled") && obj.get("fullyEnrolled").isJsonPrimitive &&
                    obj.get("fullyEnrolled").asJsonPrimitive.isBoolean && obj.get("fullyEnrolled").asBoolean,
                maFile = optString(obj, "maFile")
            )
        } catch (_: Throwable) {
            emptySteamGuardData()
        }
    }

    private fun optString(obj: JsonObject, key: String): String {
        val value = obj.get(key) ?: return ""
        return if (value.isJsonPrimitive) value.asString else ""
    }

    private fun optDouble(obj: JsonObject, key: String): Double {
        val value = obj.get(key) ?: return 0.0
        return try {
            if (value.isJsonPrimitive && value.asJsonPrimitive.isNumber) value.asDouble else 0.0
        } catch (_: Throwable) {
            0.0
        }
    }

    private fun optInt(obj: JsonObject, key: String): Int {
        val value = obj.get(key) ?: return 0
        return try {
            if (value.isJsonPrimitive && value.asJsonPrimitive.isNumber) value.asInt else 0
        } catch (_: Throwable) {
            0
        }
    }

    fun serializeSteamGuardData(data: SteamGuardData): String = gson.toJson(data)

    fun parseSdaMaFile(value: String): SteamGuardData? {
        val trimmed = value.trim().removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
        return try {
            val parsed = JsonParser.parseString(trimmed).asJsonObject
            val sharedSecret = optString(parsed, "shared_secret")
            if (sharedSecret.isEmpty()) return null
            val session = objectValue(parsed.get("Session")) ?: objectValue(parsed.get("session"))
            val extractedSteamId = extractJsonInteger(trimmed, "SteamID")
            SteamGuardData(
                accountName = optString(parsed, "account_name"),
                steamId = extractedSteamId.ifEmpty {
                    if (session != null) {
                        val sid = session.get("SteamID")
                        if (sid != null && sid.isJsonPrimitive) sid.asString else ""
                    } else {
                        ""
                    }
                },
                sharedSecret = sharedSecret,
                identitySecret = optString(parsed, "identity_secret"),
                deviceId = optString(parsed, "device_id"),
                accessToken = if (session != null) optString(session, "AccessToken") else "",
                refreshToken = if (session != null) optString(session, "RefreshToken") else "",
                sessionId = if (session != null) optString(session, "SessionID") else "",
                revocationCode = optString(parsed, "revocation_code"),
                serialNumber = optString(parsed, "serial_number"),
                uri = optString(parsed, "uri"),
                serverTime = optDouble(parsed, "server_time"),
                tokenGid = optString(parsed, "token_gid"),
                secret1 = optString(parsed, "secret_1"),
                status = optInt(parsed, "status"),
                fullyEnrolled = parsed.has("fully_enrolled") && parsed.get("fully_enrolled").isJsonPrimitive &&
                    parsed.get("fully_enrolled").asJsonPrimitive.isBoolean && parsed.get("fully_enrolled").asBoolean,
                maFile = trimmed
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractJsonInteger(value: String, key: String): String {
        val match = Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*\"?(\\d+)\"?", RegexOption.IGNORE_CASE).find(value)
        return match?.groupValues?.getOrNull(1) ?: ""
    }

    fun createSdaMaFile(data: SteamGuardData): String {
        val steamIdValue = if (Regex("^\\d+$").matches(data.steamId)) data.steamId else jsonString(data.steamId)
        return "{" +
            "\"shared_secret\":" + jsonString(data.sharedSecret) + "," +
            "\"serial_number\":" + jsonString(data.serialNumber) + "," +
            "\"revocation_code\":" + jsonString(data.revocationCode) + "," +
            "\"uri\":" + jsonString(data.uri) + "," +
            "\"server_time\":" + maxOf(0, Math.floor(data.serverTime).toLong()).toString() + "," +
            "\"account_name\":" + jsonString(data.accountName) + "," +
            "\"token_gid\":" + jsonString(data.tokenGid) + "," +
            "\"identity_secret\":" + jsonString(data.identitySecret) + "," +
            "\"secret_1\":" + jsonString(data.secret1) + "," +
            "\"status\":" + Math.floor(data.status.toDouble()).toLong().toString() + "," +
            "\"device_id\":" + jsonString(data.deviceId) + "," +
            "\"fully_enrolled\":" + (if (data.fullyEnrolled) "true" else "false") + "," +
            "\"Session\":{" +
            "\"SteamID\":" + steamIdValue + "," +
            "\"AccessToken\":" + jsonString(data.accessToken) + "," +
            "\"RefreshToken\":" + jsonString(data.refreshToken) + "," +
            "\"SessionID\":" + jsonString(data.sessionId) +
            "}}"
    }

    private fun jsonString(value: String): String = gson.toJson(value ?: "")

    fun buildMaFileContent(token: TokenRecord): String {
        val data = parseSteamGuardData(token.steamData)
        if (data.sharedSecret.isEmpty()) data.sharedSecret = token.secret
        if (data.accountName.isEmpty()) data.accountName = token.remark.trim().ifEmpty { token.name }
        if (data.maFile.trim().isNotEmpty() && parseSdaMaFile(data.maFile)?.sharedSecret?.isNotEmpty() == true) {
            return data.maFile.trim()
        }
        return createSdaMaFile(data)
    }

    // endregion
}
