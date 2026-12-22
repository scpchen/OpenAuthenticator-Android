package com.openauthenticator.android

import com.google.gson.JsonParser
import com.openauthenticator.android.data.ImportExport
import com.openauthenticator.android.model.TokenRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportExportTest {
    private val key = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

    @Test
    fun otpauthUriIsParsed() {
        val uri = "otpauth://totp/GitHub:alice%40example.com?secret=gezdgnbvgy3tqojqgezdgnbvgy3tqojq&issuer=GitHub&algorithm=SHA256&digits=8&period=60"
        val token = ImportExport.createTokenFromScannedValue(uri)
        assertNotNull(token)
        token!!
        assertEquals("alice@example.com", token.name)
        assertEquals("GitHub", token.remark)
        assertEquals("TOTP", token.type)
        assertEquals("SHA256", token.algorithm)
        assertEquals(8, token.digits)
        assertEquals(60, token.period)
        assertEquals(key, token.secret)
    }

    @Test
    fun otpauthHotpUriIsParsed() {
        val uri = "otpauth://hotp/ACME:bob?secret=$key&issuer=ACME&counter=7"
        val token = ImportExport.createTokenFromScannedValue(uri)!!
        assertEquals("HOTP", token.type)
        assertEquals(7L, token.counter)
        assertEquals(6, token.digits)
    }

    @Test
    fun rawSecretIsAccepted() {
        val token = ImportExport.createTokenFromScannedValue(key)!!
        assertEquals("TOTP", token.type)
        assertEquals(key, token.secret)
    }

    @Test
    fun steamBase64SecretIsAccepted() {
        val uri = "otpauth://totp/Steam:steamuser?secret=MTIzNDU2Nzg5MDEyMzQ1Njc4OTA%3D&issuer=Steam"
        val token = ImportExport.createTokenFromScannedValue(uri)!!
        assertEquals("Steam", token.type)
        assertEquals(5, token.digits)
        assertEquals("MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=", token.secret)
    }

    @Test
    fun googleMigrationUriIsParsed() {
        val uri = "otpauth-migration://offline?data=CjkKFDEyMzQ1Njc4OTAxMjM0NTY3ODkwEhFhbGljZUBleGFtcGxlLmNvbRoGR2l0SHViIAIoAjACOAAKJQoQAQIDBAUGBwgJCgsMDQ4PEBIDYm9iGgRBQ01FIAEoATABOCo"
        val tokens = ImportExport.createTokensFromScannedValue(uri)
        assertEquals(2, tokens.size)
        val first = tokens[0]
        assertEquals("alice@example.com", first.name)
        assertEquals("GitHub", first.remark)
        assertEquals("SHA256", first.algorithm)
        assertEquals(8, first.digits)
        assertEquals("TOTP", first.type)
        assertEquals(key, first.secret)
        val second = tokens[1]
        assertEquals("bob", second.name)
        assertEquals("ACME", second.remark)
        assertEquals("HOTP", second.type)
        assertEquals(42L, second.counter)
        assertEquals(6, second.digits)
    }

    @Test
    fun jsonTokenListIsParsed() {
        val json = """
        {
          "encrypted": false,
          "tokens": [
            {"name":"GitHub","issuer":"GitHub","secret":"$key","type":"TOTP","algorithm":"SHA-256","digits":8,"period":60},
            {"issuer":"Steam","shared_secret":"MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=","account_name":"steamuser"},
            {"name":"Bad","issuer":"Bad","secret":"!!!"}
          ]
        }
        """.trimIndent()
        val result = ImportExport.parseImportedTokenContent(json)
        assertEquals(2, result.records.size)
        assertEquals(1, result.rejected)
        assertEquals("SHA256", result.records[0].algorithm)
        assertEquals(8, result.records[0].digits)
        assertEquals("Steam", result.records[1].type)
        assertEquals(5, result.records[1].digits)
        assertEquals("steamuser", result.records[1].name)
    }

    @Test
    fun csvWithHeaderIsParsed() {
        val csv = "name,issuer,secret,type,algorithm,digits,period\n" +
            "GitHub,GitHub,$key,TOTP,SHA1,6,30\n" +
            "Broken,X,!!!bad,TOTP,SHA1,6,30\n" +
            "Broken2,X,0189@@@,TOTP,SHA1,6,30\n" +
            "GitHub,GitHub,$key,TOTP,SHA1,6,30\n"
        val result = ImportExport.parseImportedTokenContent(csv)
        assertEquals(1, result.records.size)
        assertEquals(2, result.rejected)
        assertEquals("GitHub", result.records[0].name)
    }

    @Test
    fun positionalLinesAreParsed() {
        val text = "GitHub;$key;GitHub;TOTP;SHA256;6;30\n$key"
        val result = ImportExport.parseImportedTokenContent(text)
        assertEquals(2, result.records.size)
        assertEquals("SHA256", result.records[0].algorithm)
        assertEquals("导入令牌2", result.records[1].name)
    }

    @Test
    fun otpauthLinesAreParsed() {
        val text = "###\n" +
            "otpauth://totp/GitHub:alice?secret=$key&issuer=GitHub\n" +
            "otpauth://totp/ACME:bob?secret=$key&issuer=ACME\n"
        val result = ImportExport.parseImportedTokenContent(text)
        assertEquals(2, result.records.size)
    }

    @Test
    fun maFileIsParsed() {
        val maFile = """
        {
          "shared_secret": "MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=",
          "serial_number": "123",
          "revocation_code": "R12345",
          "uri": "otpauth://totp/Steam:steamuser?secret=MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=&issuer=Steam",
          "server_time": 1700000000,
          "account_name": "steamuser",
          "token_gid": "abcd",
          "identity_secret": "aWRlbnRpdHk=",
          "secret_1": "c2VjcmV0MQ==",
          "status": 1,
          "device_id": "android:1234",
          "fully_enrolled": true,
          "Session": {
            "SteamID": 76561198000000000,
            "AccessToken": "access",
            "RefreshToken": "refresh",
            "SessionID": "session"
          }
        }
        """.trimIndent()
        val result = ImportExport.parseImportedTokenContent(maFile)
        assertEquals(1, result.records.size)
        val token = result.records[0]
        assertEquals("Steam", token.type)
        assertEquals("steamuser", token.name)
        assertEquals("Steam", token.remark)
        assertEquals("MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=", token.secret)
        assertTrue(token.steamData.isNotEmpty())

        val data = ImportExport.parseSteamGuardData(token.steamData)
        assertEquals("76561198000000000", data.steamId)
        assertEquals("aWRlbnRpdHk=", data.identitySecret)
        assertEquals("android:1234", data.deviceId)
        assertEquals("access", data.accessToken)
        assertTrue(data.fullyEnrolled)

        val maFileOut = ImportExport.buildMaFileContent(token)
        val reparsed = ImportExport.parseSdaMaFile(maFileOut)
        assertNotNull(reparsed)
        assertEquals("76561198000000000", reparsed!!.steamId)
        assertEquals("steamuser", reparsed.accountName)
        assertEquals("MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=", reparsed.sharedSecret)
    }

    @Test
    fun exportRoundTrip() {
        val first = ImportExport.createTokenFromScannedValue("otpauth://totp/GitHub:alice?secret=$key&issuer=GitHub&algorithm=SHA256")!!
        val second = ImportExport.createTokenFromScannedValue("otpauth://totp/Steam:steamuser?secret=MTIzNDU2Nzg5MDEyMzQ1Njc4OTA%3D&issuer=Steam")!!
        val hotp = ImportExport.createTokenFromScannedValue("otpauth://hotp/ACME:bob?secret=$key&issuer=ACME&counter=5")!!
        val json = ImportExport.buildExportJson(listOf(first, second, hotp))
        val root = JsonParser.parseString(json).asJsonObject
        assertEquals("otpauth-uri", root.get("format").asString)
        assertEquals(3, root.getAsJsonArray("uris").size())
        assertEquals(3, root.getAsJsonArray("tokens").size())

        val result = ImportExport.parseImportedTokenContent(json)
        assertEquals(3, result.records.size)
        assertEquals(0, result.rejected)
        val names = result.records.map { it.name }.toSet()
        assertEquals(setOf("alice", "steamuser", "bob"), names)
        assertEquals("Steam", result.records.first { it.name == "steamuser" }.type)
        assertEquals(5L, result.records.first { it.name == "bob" }.counter)
    }

    @Test
    fun otpAuthUriContainsIssuerAndAlgorithm() {
        val token = TokenRecord(
            id = "1",
            name = "alice",
            remark = "GitHub",
            type = "TOTP",
            algorithm = "SHA256",
            secret = key,
            digits = 8,
            period = 60
        )
        val uri = ImportExport.buildOtpAuthUri(token)
        assertEquals("otpauth://totp/GitHub%3Aalice?secret=$key&algorithm=SHA256&digits=8&period=60&issuer=GitHub", uri)
    }

    @Test
    fun mergeUpdatesSteamAndSkipsExisting() {
        val existing = ImportExport.createTokenFromScannedValue("otpauth://totp/GitHub:alice?secret=$key&issuer=GitHub")!!
        val same = ImportExport.createTokenFromScannedValue("otpauth://totp/GitHub:alice?secret=$key&issuer=GitHub")!!
        val merged = ImportExport.mergeImportedTokens(listOf(same), listOf(existing))
        assertEquals(0, merged.added)
        assertEquals(1, merged.tokens.size)

        val steamExisting = TokenRecord(id = "s", name = "steamuser", remark = "Steam", type = "Steam", secret = "MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=", digits = 5)
        val steamImported = ImportExport.parseImportedTokenContent("""{"shared_secret":"MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=","account_name":"steamuser","device_id":"android:999"}""").records[0]
        val mergedSteam = ImportExport.mergeImportedTokens(listOf(steamImported), listOf(steamExisting))
        assertEquals(0, mergedSteam.added)
        assertEquals(1, mergedSteam.updated)
        assertTrue(mergedSteam.tokens[0].steamData.contains("android:999"))
    }

    @Test
    fun unrecognizedContentProducesNothing() {
        val result = ImportExport.parseImportedTokenContent("hello world !!! ###, not a token")
        assertTrue(result.records.isEmpty())
        assertNull(ImportExport.createTokenFromScannedValue("not a token!!!"))
        assertTrue(ImportExport.createTokensFromScannedValue("not a token!!!").isEmpty())
    }
}
