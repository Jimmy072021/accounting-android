package com.example.accounting.data.backup

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 提供完整備份 JSON 的選配密碼加密與解密（AES-256-GCM + PBKDF2WithHmacSHA256）。
 * 純 JVM 標準密碼學與純 Kotlin JSON 封裝，不依賴 Android Framework，方便單元測試與跨裝置相容。
 */
object BackupCrypto {

    const val ENCRYPTED_FORMAT = "morandi-accounting-backup-enc-v1"
    const val MIN_PASSWORD_LENGTH = 4
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    private const val DEFAULT_ITERATIONS = 120_000
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 600_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val ENCRYPTED_TRUE_REGEX = Regex(""""encrypted"\s*:\s*true\b""")
    private val STRING_FIELD_REGEX_CACHE = mapOf(
        "format" to Regex(""""format"\s*:\s*"([^"]*)""""),
        "salt" to Regex(""""salt"\s*:\s*"([^"]*)""""),
        "iv" to Regex(""""iv"\s*:\s*"([^"]*)""""),
        "ciphertext" to Regex(""""ciphertext"\s*:\s*"([^"]*)"""")
    )
    private val ITERATIONS_REGEX = Regex(""""iterations"\s*:\s*(\d+)""")

    /**
     * 快速偵測輸入的 JSON 內容是否為本 App 加密過的備份封裝檔。
     */
    fun isEncryptedBackup(rawText: String): Boolean {
        val trimmed = rawText.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return false
        if (!ENCRYPTED_TRUE_REGEX.containsMatchIn(trimmed)) return false
        val format = extractStringField(trimmed, "format") ?: return false
        val ciphertext = extractStringField(trimmed, "ciphertext") ?: return false
        return format == ENCRYPTED_FORMAT && ciphertext.isNotBlank()
    }

    /**
     * 使用使用者自訂密碼將完整備份明文 JSON 加密為 AES-256-GCM JSON 封裝檔。
     */
    fun encrypt(plainJson: String, password: CharArray): Result<String> = runCatching {
        require(password.size >= MIN_PASSWORD_LENGTH) {
            "加密密碼至少需輸入 $MIN_PASSWORD_LENGTH 個字元"
        }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }

        val keyBytes = deriveKey(password, salt, DEFAULT_ITERATIONS)
        try {
            val secretKey = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

            val encoder = Base64.getEncoder()
            buildString {
                appendLine("{")
                appendLine("""  "encrypted": true,""")
                appendLine("""  "format": "$ENCRYPTED_FORMAT",""")
                appendLine("""  "cipher": "AES-256-GCM",""")
                appendLine("""  "kdf": "$KDF_ALGORITHM",""")
                appendLine("""  "iterations": $DEFAULT_ITERATIONS,""")
                appendLine("""  "salt": "${encoder.encodeToString(salt)}",""")
                appendLine("""  "iv": "${encoder.encodeToString(iv)}",""")
                appendLine("""  "ciphertext": "${encoder.encodeToString(ciphertext)}"""")
                append("}")
            }
        } finally {
            keyBytes.fill(0)
        }
    }

    /**
     * 使用密碼解密 AES-256-GCM 備份封裝檔，還原出原始完整備份 JSON。
     */
    fun decrypt(encryptedJson: String, password: CharArray): Result<String> = runCatching {
        require(password.isNotEmpty()) { "請輸入備份解密密碼" }
        val trimmed = encryptedJson.trim()
        require(isEncryptedBackup(trimmed)) {
            "此檔案不是有效的加密備份格式"
        }

        val iterations = ITERATIONS_REGEX.find(trimmed)?.groupValues?.get(1)?.toIntOrNull()
            ?: DEFAULT_ITERATIONS
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "備份加密參數異常，無法解密"
        }

        val saltB64 = extractStringField(trimmed, "salt") ?: error("加密備份檔缺少 salt 欄位")
        val ivB64 = extractStringField(trimmed, "iv") ?: error("加密備份檔缺少 iv 欄位")
        val cipherB64 = extractStringField(trimmed, "ciphertext") ?: error("加密備份檔缺少 ciphertext 欄位")

        val decoder = Base64.getDecoder()
        val salt = decoder.decode(saltB64)
        val iv = decoder.decode(ivB64)
        val ciphertext = decoder.decode(cipherB64)
        require(salt.size >= 8 && iv.size == IV_BYTES && ciphertext.size > 16) {
            "加密備份檔資料不完整或已損毀"
        }

        val keyBytes = deriveKey(password, salt, iterations)
        try {
            val secretKey = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ciphertext)
            String(plainBytes, Charsets.UTF_8)
        } catch (_: AEADBadTagException) {
            throw IllegalArgumentException("密碼錯誤或備份檔已被竄改／損毀，請重新確認密碼")
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun extractStringField(json: String, field: String): String? {
        val regex = STRING_FIELD_REGEX_CACHE[field] ?: return null
        return regex.find(json)?.groupValues?.get(1)
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
