package com.example.accounting

import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.security.NavBarAutoHideOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    @Test
    fun encryptAndDecryptRoundTrip_preservesUtf8Json() {
        val sampleJson = """
            {
              "backupVersion": 1,
              "note": "玉山銀行薪轉 & 台灣高鐵、咖啡 NT$125",
              "transactions": [{"amount": 125, "note": "拿鐵"}]
            }
        """.trimIndent()

        val encrypted = BackupCrypto.encrypt(sampleJson, "Morandi#2026".toCharArray()).getOrThrow()
        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))
        assertTrue(encrypted.contains(BackupCrypto.ENCRYPTED_FORMAT_V2))
        assertFalse(encrypted.contains("玉山銀行薪轉"))
        assertFalse(encrypted.contains("拿鐵"))

        val decrypted = BackupCrypto.decrypt(encrypted, "Morandi#2026".toCharArray()).getOrThrow()
        assertEquals(sampleJson, decrypted)
    }

    @Test
    fun encrypt_usesRandomSaltAndIv() {
        val payload = """{"backupVersion":1,"accounts":[]}"""
        val first = BackupCrypto.encrypt(payload, "secret123456".toCharArray()).getOrThrow()
        val second = BackupCrypto.encrypt(payload, "secret123456".toCharArray()).getOrThrow()

        assertNotEquals(first, second)
        val saltRegex = Regex(""""salt"\s*:\s*"([^"]+)"""")
        val ivRegex = Regex(""""iv"\s*:\s*"([^"]+)"""")
        val cipherRegex = Regex(""""ciphertext"\s*:\s*"([^"]+)"""")
        assertNotEquals(saltRegex.find(first)?.groupValues?.get(1), saltRegex.find(second)?.groupValues?.get(1))
        assertNotEquals(ivRegex.find(first)?.groupValues?.get(1), ivRegex.find(second)?.groupValues?.get(1))
        assertNotEquals(cipherRegex.find(first)?.groupValues?.get(1), cipherRegex.find(second)?.groupValues?.get(1))
    }

    @Test
    fun isEncryptedBackup_distinguishesPlaintextAndInvalidInput() {
        assertFalse(BackupCrypto.isEncryptedBackup("""{"backupVersion": 1, "accounts": []}"""))
        assertFalse(BackupCrypto.isEncryptedBackup("not a json"))
        assertFalse(BackupCrypto.isEncryptedBackup(""))
        // 非法或偽造 JSON 字串應由真正的 JSON 解析器拒絕
        assertFalse(BackupCrypto.isEncryptedBackup("""{"encrypted": true, "format": "morandi-accounting-backup-enc-v2", "ciphertext": "abc" trailing}"""))
    }

    @Test
    fun decrypt_failsWithFriendlyErrorWhenPasswordWrong() {
        val encrypted = BackupCrypto.encrypt("""{"k":"v"}""", "correct-pass-1".toCharArray()).getOrThrow()
        val result = BackupCrypto.decrypt(encrypted, "wrong-pass-1".toCharArray())

        assertTrue(result.isFailure)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("密碼錯誤"))
    }

    @Test
    fun decrypt_failsWhenCiphertextTampered() {
        val encrypted = BackupCrypto.encrypt("""{"amount":99999}""", "good-pass-10".toCharArray()).getOrThrow()
        val cipherRegex = Regex("""("ciphertext"\s*:\s*")([^"]+)(")""")
        val tampered = cipherRegex.replace(encrypted) { match ->
            val orig = match.groupValues[2]
            val flipped = if (orig.first() == 'A') 'B' else 'A'
            match.groupValues[1] + flipped + orig.substring(1) + match.groupValues[3]
        }

        val result = BackupCrypto.decrypt(tampered, "good-pass-10".toCharArray())
        assertTrue(result.isFailure)
    }

    @Test
    fun decrypt_v2RejectsTamperedHeaderAad() {
        val encrypted = BackupCrypto.encrypt("""{"amount":500}""", "StrongPass#2026".toCharArray()).getOrThrow()
        // 竄改標頭 iterations（即使密碼相同，AAD 不一致也必須解密失敗）
        val tamperedHeader = encrypted.replace(
            """"iterations": ${BackupCrypto.DEFAULT_ITERATIONS}""",
            """"iterations": 100000"""
        )
        val result = BackupCrypto.decrypt(tamperedHeader, "StrongPass#2026".toCharArray())
        assertTrue(result.isFailure)
    }

    @Test
    fun encrypt_requiresAtLeastTenCharacters() {
        assertEquals(10, BackupCrypto.MIN_PASSWORD_LENGTH)

        val resultShort = BackupCrypto.encrypt("""{"k":"v"}""", "123".toCharArray())
        assertTrue(resultShort.isFailure)
        assertTrue(resultShort.exceptionOrNull()?.message.orEmpty().contains("${BackupCrypto.MIN_PASSWORD_LENGTH}"))

        val resultNine = BackupCrypto.encrypt("""{"k":"v"}""", "123456789".toCharArray())
        assertTrue(resultNine.isFailure)

        val resultTen = BackupCrypto.encrypt("""{"k":"v"}""", "1234567890".toCharArray())
        assertTrue(resultTen.isSuccess)
        assertTrue(resultTen.getOrThrow().contains(""""iterations": ${BackupCrypto.DEFAULT_ITERATIONS}"""))
        assertEquals(600_000, BackupCrypto.DEFAULT_ITERATIONS)
    }

    @Test
    fun decrypt_remainsBackwardCompatibleWithLegacyV1AndShortPassword() {
        val sampleJson = """{"backupVersion":1,"note":"舊版v1 120k 8碼加密備份"}"""
        val password = "legacy88".toCharArray()
        val salt = ByteArray(16) { (it + 1).toByte() }
        val iv = ByteArray(12) { (it + 10).toByte() }
        val legacyIterations = 120_000

        val factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(
            javax.crypto.spec.PBEKeySpec(password, salt, legacyIterations, 256)
        ).encoded
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(keyBytes, "AES"),
            javax.crypto.spec.GCMParameterSpec(128, iv)
        )
        val ciphertext = cipher.doFinal(sampleJson.toByteArray(Charsets.UTF_8))
        val encoder = java.util.Base64.getEncoder()
        val legacyEnvelope = """
            {
              "encrypted": true,
              "format": "${BackupCrypto.ENCRYPTED_FORMAT_V1}",
              "cipher": "AES-256-GCM",
              "kdf": "PBKDF2WithHmacSHA256",
              "iterations": $legacyIterations,
              "salt": "${encoder.encodeToString(salt)}",
              "iv": "${encoder.encodeToString(iv)}",
              "ciphertext": "${encoder.encodeToString(ciphertext)}"
            }
        """.trimIndent()

        assertTrue(BackupCrypto.isEncryptedBackup(legacyEnvelope))
        val decrypted = BackupCrypto.decrypt(legacyEnvelope, "legacy88".toCharArray()).getOrThrow()
        assertEquals(sampleJson, decrypted)
    }

    @Test
    fun navBarAutoHideOption_roundTripsAllValuesAndFallsBackToDefault() {
        NavBarAutoHideOption.entries.forEach { option ->
            assertEquals(option, NavBarAutoHideOption.fromDelayMillis(option.delayMillis))
        }
        assertEquals(NavBarAutoHideOption.NEVER, NavBarAutoHideOption.fromDelayMillis(0L))
        assertEquals(NavBarAutoHideOption.NEVER, NavBarAutoHideOption.DEFAULT)
        val fallback = NavBarAutoHideOption.fromDelayMillis(999_999L)
        assertEquals(NavBarAutoHideOption.DEFAULT, fallback)
    }

    @Test
    fun b2_encryptUsesGzipCompressionAndProtectsCompressionHeaderWithAad() {
        val sampleJson = """{"backupVersion":1,"note":"${"重複備註內容 ".repeat(200)}"}"""
        val encrypted = BackupCrypto.encrypt(sampleJson, "CompressPass#2026".toCharArray()).getOrThrow()

        assertTrue(encrypted.contains(""""compression": "gzip""""))
        assertEquals(sampleJson, BackupCrypto.decrypt(encrypted, "CompressPass#2026".toCharArray()).getOrThrow())

        // 竄改或移除 compression 標頭都必須因 AAD 不符而解密失敗
        val strippedCompression = encrypted.replace("""  "compression": "gzip",${System.lineSeparator()}""", "")
            .replace("""  "compression": "gzip",""" + "\n", "")
        assertTrue(BackupCrypto.decrypt(strippedCompression, "CompressPass#2026".toCharArray()).isFailure)
    }

    @Test
    fun b2_decryptRemainsBackwardCompatibleWithUncompressedV2() {
        val sampleJson = """{"backupVersion":1,"note":"舊版無壓縮 v2 加密備份"}"""
        val password = "LegacyV2Pass#2026".toCharArray()
        val salt = ByteArray(16) { (it + 3).toByte() }
        val iv = ByteArray(12) { (it + 7).toByte() }
        val iterations = 120_000
        val encoder = java.util.Base64.getEncoder()
        val saltB64 = encoder.encodeToString(salt)
        val ivB64 = encoder.encodeToString(iv)

        val aad = listOf(
            BackupCrypto.ENCRYPTED_FORMAT_V2,
            "AES-256-GCM",
            "PBKDF2WithHmacSHA256",
            iterations.toString(),
            saltB64,
            ivB64
        ).joinToString("\n").toByteArray(Charsets.UTF_8)

        val factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(
            javax.crypto.spec.PBEKeySpec(password, salt, iterations, 256)
        ).encoded
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(keyBytes, "AES"),
            javax.crypto.spec.GCMParameterSpec(128, iv)
        )
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(sampleJson.toByteArray(Charsets.UTF_8))

        val legacyV2Envelope = """
            {
              "encrypted": true,
              "format": "${BackupCrypto.ENCRYPTED_FORMAT_V2}",
              "cipher": "AES-256-GCM",
              "kdf": "PBKDF2WithHmacSHA256",
              "iterations": $iterations,
              "aad": "header-v2",
              "salt": "$saltB64",
              "iv": "$ivB64",
              "ciphertext": "${encoder.encodeToString(ciphertext)}"
            }
        """.trimIndent()

        assertTrue(BackupCrypto.isEncryptedBackup(legacyV2Envelope))
        assertEquals(sampleJson, BackupCrypto.decrypt(legacyV2Envelope, password).getOrThrow())
    }
}
