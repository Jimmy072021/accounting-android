package com.example.accounting.data.backup

import android.content.Context
import androidx.core.content.edit

enum class AutoBackupFrequency(
    val intervalHours: Long,
    val storageKey: String,
    val label: String
) {
    DAILY(24L, "DAILY", "每天"),
    WEEKLY(168L, "WEEKLY", "每週");

    companion object {
        val DEFAULT: AutoBackupFrequency = DAILY

        fun fromStorageKey(key: String?): AutoBackupFrequency =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: DEFAULT
    }
}

enum class AutoBackupRetention(
    val maxFiles: Int,
    val label: String
) {
    SEVEN(7, "保留 7 份"),
    FOURTEEN(14, "保留 14 份"),
    THIRTY(30, "保留 30 份");

    companion object {
        val DEFAULT: AutoBackupRetention = SEVEN

        fun fromMaxFiles(count: Int): AutoBackupRetention =
            entries.firstOrNull { it.maxFiles == count } ?: DEFAULT
    }
}

enum class AutoBackupLastStatus(val storageKey: String) {
    NONE("NONE"),
    SUCCESS("SUCCESS"),
    SKIPPED_NO_CHANGES("SKIPPED_NO_CHANGES"),
    ERROR("ERROR");

    companion object {
        fun fromStorageKey(key: String?): AutoBackupLastStatus =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: NONE
    }
}

data class AutoBackupConfig(
    val enabled: Boolean = false,
    val treeUriString: String? = null,
    val folderDisplayName: String = "",
    val frequency: AutoBackupFrequency = AutoBackupFrequency.DEFAULT,
    val retention: AutoBackupRetention = AutoBackupRetention.DEFAULT,
    val lastBackupAtMs: Long = 0L,
    val lastBackupFileName: String? = null,
    val lastBackupSizeBytes: Long = 0L,
    val lastStatus: AutoBackupLastStatus = AutoBackupLastStatus.NONE,
    val lastErrorMessage: String? = null,
    val consecutiveFailures: Int = 0,
    val lastDataMutationVersion: Long = 0L,
    val lastBackedUpMutationVersion: Long = -1L
) {
    val hasFolder: Boolean
        get() = !treeUriString.isNullOrBlank()
}

/**
 * 方案一（SAF 指定資料夾自動加密備份）設定與執行狀態儲存。
 * 全數存放於已排除 Android 雲端備份之 `accounting_security_prefs`（SAF URI 與本機輪替狀態皆屬裝置專屬）。
 */
object AutoBackupPreferences {

    private const val PREFS_NAME = "accounting_security_prefs"
    private const val KEY_ENABLED = "auto_backup_enabled"
    private const val KEY_TREE_URI = "auto_backup_tree_uri"
    private const val KEY_FOLDER_NAME = "auto_backup_folder_name"
    private const val KEY_FREQUENCY = "auto_backup_frequency"
    private const val KEY_RETENTION = "auto_backup_retention"
    private const val KEY_LAST_BACKUP_AT = "auto_backup_last_at_ms"
    private const val KEY_LAST_FILE_NAME = "auto_backup_last_file_name"
    private const val KEY_LAST_SIZE_BYTES = "auto_backup_last_size_bytes"
    private const val KEY_LAST_STATUS = "auto_backup_last_status"
    private const val KEY_LAST_ERROR = "auto_backup_last_error"
    private const val KEY_CONSECUTIVE_FAILURES = "auto_backup_consecutive_failures"
    private const val KEY_MUTATION_VERSION = "auto_backup_data_mutation_version"
    private const val KEY_BACKED_UP_MUTATION_VERSION = "auto_backup_backed_up_mutation_version"

    private val mutationLock = Any()

    fun getConfig(context: Context): AutoBackupConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AutoBackupConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            treeUriString = prefs.getString(KEY_TREE_URI, null)?.takeIf { it.isNotBlank() },
            folderDisplayName = prefs.getString(KEY_FOLDER_NAME, "").orEmpty(),
            frequency = AutoBackupFrequency.fromStorageKey(prefs.getString(KEY_FREQUENCY, null)),
            retention = AutoBackupRetention.fromMaxFiles(
                prefs.getInt(KEY_RETENTION, AutoBackupRetention.DEFAULT.maxFiles)
            ),
            lastBackupAtMs = prefs.getLong(KEY_LAST_BACKUP_AT, 0L),
            lastBackupFileName = prefs.getString(KEY_LAST_FILE_NAME, null)?.takeIf { it.isNotBlank() },
            lastBackupSizeBytes = prefs.getLong(KEY_LAST_SIZE_BYTES, 0L),
            lastStatus = AutoBackupLastStatus.fromStorageKey(prefs.getString(KEY_LAST_STATUS, null)),
            lastErrorMessage = prefs.getString(KEY_LAST_ERROR, null)?.takeIf { it.isNotBlank() },
            consecutiveFailures = prefs.getInt(KEY_CONSECUTIVE_FAILURES, 0).coerceAtLeast(0),
            lastDataMutationVersion = prefs.getLong(KEY_MUTATION_VERSION, 0L),
            lastBackedUpMutationVersion = prefs.getLong(KEY_BACKED_UP_MUTATION_VERSION, -1L)
        )
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, enabled)
            if (!enabled) {
                putInt(KEY_CONSECUTIVE_FAILURES, 0)
            }
        }
    }

    fun saveFolder(context: Context, treeUriString: String, displayName: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_TREE_URI, treeUriString)
            putString(KEY_FOLDER_NAME, displayName.trim())
            // 更換資料夾後視為新目標，清除舊錯誤與異常狀態並要求下次排程執行至少一次備份
            putLong(KEY_BACKED_UP_MUTATION_VERSION, -1L)
            putInt(KEY_CONSECUTIVE_FAILURES, 0)
            putString(KEY_LAST_STATUS, AutoBackupLastStatus.NONE.storageKey)
            remove(KEY_LAST_ERROR)
        }
    }

    fun clearFolder(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            remove(KEY_TREE_URI)
            remove(KEY_FOLDER_NAME)
            putBoolean(KEY_ENABLED, false)
            putLong(KEY_BACKED_UP_MUTATION_VERSION, -1L)
            putInt(KEY_CONSECUTIVE_FAILURES, 0)
        }
    }

    fun setFrequency(context: Context, frequency: AutoBackupFrequency) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_FREQUENCY, frequency.storageKey)
        }
    }

    fun setRetention(context: Context, retention: AutoBackupRetention) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putInt(KEY_RETENTION, retention.maxFiles)
        }
    }

    /**
     * 帳本發生任何資料寫入／異動時遞增單調遞增版本號，供背景排程判斷是否略過無異動備份。
     */
    fun markDataMutated(context: Context, nowMs: Long = System.currentTimeMillis()): Long {
        synchronized(mutationLock) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val prev = prefs.getLong(KEY_MUTATION_VERSION, 0L)
            val next = maxOf(prev + 1L, nowMs)
            prefs.edit { putLong(KEY_MUTATION_VERSION, next) }
            return next
        }
    }

    fun getDataMutationVersion(context: Context): Long {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_MUTATION_VERSION, 0L)
    }

    fun shouldSkipDueToNoChanges(config: AutoBackupConfig, force: Boolean): Boolean {
        if (force) return false
        return config.lastBackupAtMs > 0L &&
            config.lastBackedUpMutationVersion >= config.lastDataMutationVersion
    }

    fun recordSuccess(
        context: Context,
        fileName: String,
        sizeBytes: Long,
        mutationVersion: Long,
        completedAtMs: Long = System.currentTimeMillis()
    ) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putLong(KEY_LAST_BACKUP_AT, completedAtMs)
            putString(KEY_LAST_FILE_NAME, fileName)
            putLong(KEY_LAST_SIZE_BYTES, sizeBytes.coerceAtLeast(0L))
            putString(KEY_LAST_STATUS, AutoBackupLastStatus.SUCCESS.storageKey)
            remove(KEY_LAST_ERROR)
            putInt(KEY_CONSECUTIVE_FAILURES, 0)
            putLong(KEY_BACKED_UP_MUTATION_VERSION, mutationVersion)
        }
    }

    fun recordSkippedNoChanges(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_LAST_STATUS, AutoBackupLastStatus.SKIPPED_NO_CHANGES.storageKey)
            remove(KEY_LAST_ERROR)
            putInt(KEY_CONSECUTIVE_FAILURES, 0)
        }
    }

    /**
     * 紀錄失敗並回傳更新後的連續失敗次數。
     */
    fun recordFailure(context: Context, errorMessage: String): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val failures = prefs.getInt(KEY_CONSECUTIVE_FAILURES, 0).coerceAtLeast(0) + 1
        prefs.edit {
            putString(KEY_LAST_STATUS, AutoBackupLastStatus.ERROR.storageKey)
            putString(KEY_LAST_ERROR, errorMessage.take(300))
            putInt(KEY_CONSECUTIVE_FAILURES, failures)
        }
        return failures
    }
}
