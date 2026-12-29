package com.example.accounting.data.backup

import com.example.accounting.domain.util.runCatchingCancellable
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 提供完整備份 JSON 的選配密碼加密與解密（AES-256-GCM + PBKDF2WithHmacSHA256）。
 * 純 JVM 標準密碼學與純 Kotlin JSON 封裝，不依賴 Android Framework，方便單元測試與跨裝置相容。
 *
 * S15 + B2：
 * - v2 格式以完整 JSON 解析器讀取封裝欄位（不再用正規表示式擷取），
 *   並將 format / cipher / kdf / iterations / salt / iv（以及可選 compression）以 AAD 綁定至 GCM 驗證標籤，
 *   任何標頭被竄改（例如降低 iterations 或變更壓縮模式）都會導致解密失敗。
 * - B2：新建立的加密備份會先進行 GZIP 壓縮再加密（標頭註記 `"compression": "gzip"`），
 *   大幅縮小體積並避免大型帳本因 Base64 膨脹碰觸匯入上限；解壓縮時嚴格限制解壓大小防止 zip bomb。
 * - 仍可解密舊版 v1（無 AAD）與無 compression 欄位之 v2 備份，確保完全向下相容。
 */
object BackupCrypto {

    const val ENCRYPTED_FORMAT_V1 = "morandi-accounting-backup-enc-v1"
    const val ENCRYPTED_FORMAT_V2 = "morandi-accounting-backup-enc-v2"

    /** 新建立的加密備份一律使用 v2 格式 */
    const val ENCRYPTED_FORMAT = ENCRYPTED_FORMAT_V2

    /** S4：加密密碼最少 10 碼（解密端僅要求非空，以相容舊版 8 碼密碼建立的備份） */
    const val MIN_PASSWORD_LENGTH = 10

    private const val CIPHER_NAME = "AES-256-GCM"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    private const val COMPRESSION_GZIP = "gzip"
    const val DEFAULT_ITERATIONS = 600_000
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val SUPPORTED_FORMATS = setOf(ENCRYPTED_FORMAT_V1, ENCRYPTED_FORMAT_V2)

    private data class Envelope(
        val format: String,
        val cipherName: String,
        val kdf: String,
        val iterations: Int,
        val saltB64: String,
        val ivB64: String,
        val ciphertextB64: String,
        val compression: String? = null
    )

    /**
     * 快速偵測輸入的 JSON 內容是否為本 App 加密過的備份封裝檔（v1 或 v2）。
     */
    fun isEncryptedBackup(rawText: String): Boolean = parseEnvelopeOrNull(rawText) != null

    /**
     * 使用使用者自訂密碼將完整備份明文 JSON 經 GZIP 壓縮後加密為 AES-256-GCM v2 JSON 封裝檔（標頭以 AAD 綁定）。
     */
    fun encrypt(plainJson: String, password: CharArray): Result<String> = runCatchingCancellable {
        require(password.size >= MIN_PASSWORD_LENGTH) {
            "加密密碼至少需輸入 $MIN_PASSWORD_LENGTH 個字元"
        }
        val plainBytes = plainJson.toByteArray(Charsets.UTF_8)
        var payloadToEncrypt: ByteArray? = null
        var keyBytes: ByteArray? = null
        try {
            require(plainBytes.size <= FullBackupSerializer.MAX_BACKUP_BYTES) {
                "備份內容超過 50 MB 上限，無法進行加密備份"
            }
            payloadToEncrypt = compressGzip(plainBytes)

            val random = SecureRandom()
            val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
            val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
            val encoder = Base64.getEncoder()
            val saltB64 = encoder.encodeToString(salt)
            val ivB64 = encoder.encodeToString(iv)

            val header = Envelope(
                format = ENCRYPTED_FORMAT_V2,
                cipherName = CIPHER_NAME,
                kdf = KDF_ALGORITHM,
                iterations = DEFAULT_ITERATIONS,
                saltB64 = saltB64,
                ivB64 = ivB64,
                ciphertextB64 = "",
                compression = COMPRESSION_GZIP
            )

            keyBytes = deriveKey(password, salt, DEFAULT_ITERATIONS)
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildAad(header))
            val ciphertext = cipher.doFinal(payloadToEncrypt)

            buildString {
                appendLine("{")
                appendLine("""  "encrypted": true,""")
                appendLine("""  "format": "${header.format}",""")
                appendLine("""  "cipher": "${header.cipherName}",""")
                appendLine("""  "kdf": "${header.kdf}",""")
                appendLine("""  "iterations": ${header.iterations},""")
                appendLine("""  "compression": "${header.compression}",""")
                appendLine("""  "aad": "header-v2",""")
                appendLine("""  "salt": "$saltB64",""")
                appendLine("""  "iv": "$ivB64",""")
                appendLine("""  "ciphertext": "${encoder.encodeToString(ciphertext)}"""")
                append("}")
            }
        } finally {
            keyBytes?.fill(0)
            payloadToEncrypt?.fill(0)
            plainBytes.fill(0)
        }
    }

    /**
     * 使用密碼解密 AES-256-GCM 備份封裝檔（自動辨識 v1／v2 及是否含 GZIP 壓縮），還原出原始完整備份 JSON。
     */
    fun decrypt(encryptedJson: String, password: CharArray): Result<String> = runCatchingCancellable {
        require(password.isNotEmpty()) { "請輸入備份解密密碼" }
        val envelope = parseEnvelopeOrNull(encryptedJson)
            ?: throw IllegalArgumentException("此檔案不是有效的加密備份格式")

        require(envelope.iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "備份加密參數異常，無法解密"
        }
        require(envelope.kdf == KDF_ALGORITHM && envelope.cipherName == CIPHER_NAME) {
            "不支援的備份加密演算法"
        }
        require(envelope.compression == null || envelope.compression == COMPRESSION_GZIP) {
            "不支援的備份壓縮格式：${envelope.compression}"
        }

        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(envelope.saltB64) }.getOrNull()
        val iv = runCatching { decoder.decode(envelope.ivB64) }.getOrNull()
        val ciphertext = runCatching { decoder.decode(envelope.ciphertextB64) }.getOrNull()
        require(salt != null && iv != null && ciphertext != null) { "加密備份檔資料不完整或已損毀" }
        require(salt.size >= 8 && iv.size == IV_BYTES && ciphertext.size > 16) {
            "加密備份檔資料不完整或已損毀"
        }

        val keyBytes = deriveKey(password, salt, envelope.iterations)
        var decryptedBytes: ByteArray? = null
        var plainBytes: ByteArray? = null
        try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            if (envelope.format == ENCRYPTED_FORMAT_V2) {
                cipher.updateAAD(buildAad(envelope))
            }
            decryptedBytes = cipher.doFinal(ciphertext)
            plainBytes = when (envelope.compression) {
                COMPRESSION_GZIP -> decompressGzipBounded(decryptedBytes, FullBackupSerializer.MAX_BACKUP_BYTES)
                null -> {
                    require(decryptedBytes.size <= FullBackupSerializer.MAX_BACKUP_BYTES) {
                        "解密後的備份內容超過 50 MB 上限"
                    }
                    decryptedBytes
                }
                else -> throw IllegalArgumentException("不支援的備份壓縮格式：${envelope.compression}")
            }
            String(plainBytes, Charsets.UTF_8)
        } catch (_: AEADBadTagException) {
            throw IllegalArgumentException("密碼錯誤或備份檔已被竄改／損毀，請重新確認密碼")
        } finally {
            keyBytes.fill(0)
            decryptedBytes?.fill(0)
            if (plainBytes !== decryptedBytes) {
                plainBytes?.fill(0)
            }
        }
    }

    /**
     * 以實際 JSON 解析讀取封裝欄位；欄位型別不符、缺漏或格式不明時回傳 null。
     */
    private fun parseEnvelopeOrNull(rawText: String): Envelope? {
        val trimmed = rawText.removePrefix("\uFEFF").trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        if (trimmed.length > FullBackupSerializer.MAX_ENCRYPTED_FILE_BYTES) return null
        val root = runCatching { FullBackupSerializer.parseJsonObject(trimmed) }.getOrNull() ?: return null
        if (root["encrypted"] != true) return null
        val format = root["format"] as? String ?: return null
        if (format !in SUPPORTED_FORMATS) return null
        val ciphertext = (root["ciphertext"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val salt = root["salt"] as? String ?: return null
        val iv = root["iv"] as? String ?: return null
        val iterations = when (val raw = root["iterations"]) {
            null -> DEFAULT_ITERATIONS
            is Long -> raw.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
            is Int -> raw
            else -> return null
        }
        val compressionRaw = root["compression"]
        val compression = when (compressionRaw) {
            null -> null
            is String -> compressionRaw
            else -> return null
        }
        return Envelope(
            format = format,
            cipherName = (root["cipher"] as? String) ?: CIPHER_NAME,
            kdf = (root["kdf"] as? String) ?: KDF_ALGORITHM,
            iterations = iterations,
            saltB64 = salt,
            ivB64 = iv,
            ciphertextB64 = ciphertext,
            compression = compression
        )
    }

    /** v2 AAD：以固定順序與分隔字元串接所有標頭欄位（向下相容無 compression 之舊 v2） */
    private fun buildAad(envelope: Envelope): ByteArray {
        val fields = buildList {
            add(envelope.format)
            add(envelope.cipherName)
            add(envelope.kdf)
            add(envelope.iterations.toString())
            add(envelope.saltB64)
            add(envelope.ivB64)
            if (envelope.compression != null) {
                add(envelope.compression)
            }
        }
        return fields.joinToString(separator = "\n").toByteArray(Charsets.UTF_8)
    }

    private fun compressGzip(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(input.size / 3 + 64)
        GZIPOutputStream(out).use { gzip ->
            gzip.write(input)
        }
        return out.toByteArray()
    }

    private fun decompressGzipBounded(compressed: ByteArray, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
            while (true) {
                val read = gzip.read(buffer)
                if (read <= 0) break
                total += read
                require(total <= maxBytes) {
                    "備份檔解壓後超過 ${maxBytes / (1024 * 1024)} MB 安全上限，已拒絕還原"
                }
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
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
