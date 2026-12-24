package com.example.accounting.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.domain.util.runCatchingCancellable
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

data class AutoBackupFileEntry(
    val documentId: String,
    val displayName: String,
    val lastModifiedMs: Long
)

data class AutoBackupWriteResult(
    val fileName: String,
    val sizeBytes: Long,
    val prunedCount: Int
)

/**
 * 方案一（SAF 指定資料夾自動加密備份）之檔案存取與輪替管理。
 * 直接使用 Android Framework [DocumentsContract]，不額外引入第三方相依套件。
 */
object SafAutoBackupStorage {

    private const val FILE_PREFIX = "accounting_auto_backup_"
    // 使用單一點號副檔名，避免部分 Android ExternalStorageProvider 對 .enc.json 自動追加額外 .json
    private const val FILE_SUFFIX = "_enc.json"
    private const val MIME_TYPE_JSON = "application/json"

    // 同時相容新版 `_enc.json`、舊版 `.enc.json`，以及 OEM SAF 自動附加之重複 `.json` 或 ` (N)` 流水號
    private val FILE_NAME_REGEX = Regex(
        """^accounting_auto_backup_\d{8}_\d{6}(?: \(\d+\))?(?:_enc|\.enc)(?: \(\d+\))?\.json(?:\.json)?(?: \(\d+\))?$"""
    )

    private val TIMESTAMP_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)

    fun buildBackupFileName(nowMs: Long = System.currentTimeMillis()): String {
        val stamp = Instant.ofEpochMilli(nowMs)
            .atZone(DateAndCurrencyUtils.ACCOUNTING_ZONE_ID)
            .format(TIMESTAMP_FORMATTER)
        return "$FILE_PREFIX$stamp$FILE_SUFFIX"
    }

    fun isManagedAutoBackupFileName(displayName: String): Boolean =
        FILE_NAME_REGEX.matches(displayName.trim())

    /**
     * 純演算法：僅針對符合本 App 自動備份命名格式之檔案，依最新優先排序並回傳超出 [maxKeep] 應刪除的舊檔清單。
     * 資料夾中任何其他使用者檔案一律不受影響。
     */
    fun selectFilesToPrune(
        entries: List<AutoBackupFileEntry>,
        maxKeep: Int
    ): List<AutoBackupFileEntry> {
        val safeKeep = maxKeep.coerceAtLeast(1)
        val managed = entries
            .filter { isManagedAutoBackupFileName(it.displayName) }
            .sortedWith(
                compareByDescending<AutoBackupFileEntry> { it.lastModifiedMs }
                    .thenByDescending { it.displayName }
            )
        return if (managed.size <= safeKeep) emptyList() else managed.drop(safeKeep)
    }

    fun takePersistableReadWritePermission(
        context: Context,
        treeUri: Uri,
        previousTreeUriString: String? = null
    ): Result<Unit> = runCatchingCancellable {
        val resolver = context.applicationContext.contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(treeUri, flags)
        if (!previousTreeUriString.isNullOrBlank() && previousTreeUriString != treeUri.toString()) {
            try {
                resolver.releasePersistableUriPermission(Uri.parse(previousTreeUriString), flags)
            } catch (_: Throwable) {
                // 舊授權若已被系統回收則略過
            }
        }
    }

    fun hasPersistedReadWritePermission(context: Context, treeUri: Uri): Boolean {
        val target = treeUri.toString()
        return context.applicationContext.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri.toString() == target && perm.isReadPermission && perm.isWritePermission
        }
    }

    fun resolveFolderDisplayName(context: Context, treeUri: Uri): String {
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        if (!treeDocId.isNullOrBlank()) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val queried = try {
                context.applicationContext.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
                }
            } catch (_: Throwable) {
                null
            }
            if (!queried.isNullOrBlank()) {
                val cleanPath = treeDocId.substringAfter(':', missingDelimiterValue = "").trim('/')
                return if (cleanPath.isNotEmpty() && cleanPath.contains('/')) cleanPath else queried
            }
            val fallbackPath = treeDocId.substringAfter(':', missingDelimiterValue = treeDocId).trim('/')
            if (fallbackPath.isNotEmpty()) return fallbackPath
        }
        return treeUri.lastPathSegment?.substringAfter(':')?.takeIf { it.isNotBlank() } ?: "已選取資料夾"
    }

    /**
     * 將已加密之 `v2` JSON 寫入使用者授權的 SAF 資料夾，寫入成功後依 [maxKeep] 自動清理最舊的歷史自動備份檔。
     * 若寫入中途失敗，立即刪除未完成的半成品檔案。
     */
    fun writeEncryptedBackupAndPrune(
        context: Context,
        treeUri: Uri,
        encryptedJson: String,
        maxKeep: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Result<AutoBackupWriteResult> = runCatchingCancellable {
        if (!hasPersistedReadWritePermission(context, treeUri)) {
            throw SecurityException("資料夾存取授權已失效，請至設定頁重新選擇自動備份資料夾")
        }
        val resolver = context.applicationContext.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val fileName = buildBackupFileName(nowMs)
        val payloadBytes = encryptedJson.toByteArray(Charsets.UTF_8)

        val createdUri = DocumentsContract.createDocument(
            resolver,
            parentDocUri,
            MIME_TYPE_JSON,
            fileName
        ) ?: throw IOException("無法在指定資料夾建立備份檔案，請確認儲存空間與資料夾權限")

        try {
            // 新建空檔使用 "w"（並在部分嚴格 Provider 不接受 mode 時回退預設 openOutputStream），避免 "wt" 拋出 IllegalArgumentException
            val stream = openSafWriteStream(resolver, createdUri)
                ?: throw IOException("無法開啟備份檔案寫入串流")
            stream.use { out ->
                out.write(payloadBytes)
                out.flush()
            }
        } catch (err: Throwable) {
            try {
                DocumentsContract.deleteDocument(resolver, createdUri)
            } catch (_: Throwable) {
                // 忽略清理半成品檔案的次要例外
            }
            throw err
        }

        val actualDisplayName = queryDocumentDisplayName(resolver, createdUri) ?: fileName
        val prunedCount = pruneOldAutoBackups(resolver, treeUri, treeDocId, maxKeep)
        AutoBackupWriteResult(
            fileName = actualDisplayName,
            sizeBytes = payloadBytes.size.toLong(),
            prunedCount = prunedCount
        )
    }

    private fun openSafWriteStream(
        resolver: android.content.ContentResolver,
        uri: Uri
    ): java.io.OutputStream? {
        return try {
            resolver.openOutputStream(uri, "w")
        } catch (_: IllegalArgumentException) {
            resolver.openOutputStream(uri)
        } catch (_: UnsupportedOperationException) {
            resolver.openOutputStream(uri)
        }
    }

    private fun queryDocumentDisplayName(
        resolver: android.content.ContentResolver,
        documentUri: Uri
    ): String? {
        return try {
            resolver.query(
                documentUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun pruneOldAutoBackups(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        treeDocId: String,
        maxKeep: Int
    ): Int {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val entries = mutableListOf<AutoBackupFileEntry>()
        try {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0 && !cursor.isNull(idIdx)) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else continue
                    val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    entries += AutoBackupFileEntry(
                        documentId = docId,
                        displayName = name,
                        lastModifiedMs = mod
                    )
                }
            }
        } catch (_: Throwable) {
            return 0
        }

        val toDelete = selectFilesToPrune(entries, maxKeep)
        var deleted = 0
        toDelete.forEach { entry ->
            try {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, entry.documentId)
                if (DocumentsContract.deleteDocument(resolver, docUri)) {
                    deleted++
                }
            } catch (_: Throwable) {
                // 單筆舊檔刪除失敗不影響本次已完成的新備份
            }
        }
        return deleted
    }
}
