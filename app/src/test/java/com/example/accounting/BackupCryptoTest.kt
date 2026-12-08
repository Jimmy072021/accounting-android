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
              "backupVersion": 3,
              "note": "玉山銀行薪轉 & 台灣高鐵、咖啡 NT$125",
              "transactions": [{"amount": 125, "note": "拿鐵"}]
            }
        """.trimIndent()

        val encrypted = BackupCrypto.encrypt(sampleJson, "Morandi#2026".toCharArray()).getOrThrow()
        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))
        assertFalse(encrypted.contains("玉山銀行薪轉"))
        assertFalse(encrypted.contains("拿鐵"))

        val decrypted = BackupCrypto.decrypt(encrypted, "Morandi#2026".toCharArray()).getOrThrow()
        assertEquals(sampleJson, decrypted)
    }

    @Test
    fun encrypt_usesRandomSaltAndIv() {
        val payload = """{"backupVersion":3,"accounts":[]}"""
        val first = BackupCrypto.encrypt(payload, "secret1234".toCharArray()).getOrThrow()
        val second = BackupCrypto.encrypt(payload, "secret1234".toCharArray()).getOrThrow()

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
        assertFalse(BackupCrypto.isEncryptedBackup("""{"backupVersion": 3, "accounts": []}"""))
        assertFalse(BackupCrypto.isEncryptedBackup("not a json"))
        assertFalse(BackupCrypto.isEncryptedBackup(""))
    }

    @Test
    fun decrypt_failsWithFriendlyErrorWhenPasswordWrong() {
        val encrypted = BackupCrypto.encrypt("""{"k":"v"}""", "correct-pass".toCharArray()).getOrThrow()
        val result = BackupCrypto.decrypt(encrypted, "wrong-pass".toCharArray())

        assertTrue(result.isFailure)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("密碼錯誤"))
    }

    @Test
    fun decrypt_failsWhenCiphertextTampered() {
        val encrypted = BackupCrypto.encrypt("""{"amount":99999}""", "good-pass".toCharArray()).getOrThrow()
        val cipherRegex = Regex("""("ciphertext"\s*:\s*")([^"]+)(")""")
        val tampered = cipherRegex.replace(encrypted) { match ->
            val orig = match.groupValues[2]
            val flipped = if (orig.first() == 'A') 'B' else 'A'
            match.groupValues[1] + flipped + orig.substring(1) + match.groupValues[3]
        }

        val result = BackupCrypto.decrypt(tampered, "good-pass".toCharArray())
        assertTrue(result.isFailure)
    }

    @Test
    fun encrypt_rejectsTooShortPassword() {
        val resultShort = BackupCrypto.encrypt("""{"k":"v"}""", "123".toCharArray())
        assertTrue(resultShort.isFailure)
        assertTrue(resultShort.exceptionOrNull()?.message.orEmpty().contains("${BackupCrypto.MIN_PASSWORD_LENGTH}"))

        val resultSeven = BackupCrypto.encrypt("""{"k":"v"}""", "1234567".toCharArray())
        assertTrue(resultSeven.isFailure)

        val resultEight = BackupCrypto.encrypt("""{"k":"v"}""", "12345678".toCharArray())
        assertTrue(resultEight.isSuccess)
        assertTrue(resultEight.getOrThrow().contains(""""iterations": ${BackupCrypto.DEFAULT_ITERATIONS}"""))
        assertEquals(600_000, BackupCrypto.DEFAULT_ITERATIONS)
    }

    @Test
    fun decrypt_remainsBackwardCompatibleWithLegacy120kIterationsBackup() {
        val sampleJson = """{"backupVersion":3,"note":"舊版120k加密備份"}"""
        val password = "legacyPass#1".toCharArray()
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
              "format": "${BackupCrypto.ENCRYPTED_FORMAT}",
              "cipher": "AES-256-GCM",
              "kdf": "PBKDF2WithHmacSHA256",
              "iterations": $legacyIterations,
              "salt": "${encoder.encodeToString(salt)}",
              "iv": "${encoder.encodeToString(iv)}",
              "ciphertext": "${encoder.encodeToString(ciphertext)}"
            }
        """.trimIndent()

        val decrypted = BackupCrypto.decrypt(legacyEnvelope, "legacyPass#1".toCharArray()).getOrThrow()
        assertEquals(sampleJson, decrypted)
    }

    @Test
    fun navBarAutoHideOption_roundTripsAllValuesAndFallsBackToDefault() {
        NavBarAutoHideOption.entries.forEach { option ->
            assertEquals(option, NavBarAutoHideOption.fromDelayMillis(option.delayMillis))
        }
        assertEquals(NavBarAutoHideOption.NEVER, NavBarAutoHideOption.fromDelayMillis(0L))
        val fallback = NavBarAutoHideOption.fromDelayMillis(999_999L)
        assertEquals(NavBarAutoHideOption.DEFAULT, fallback)
    }
}
