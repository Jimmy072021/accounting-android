package com.example.accounting.data.backup

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.accounting.notification.AutoBackupExecutor
import com.example.accounting.notification.AutoBackupOutcome
import com.example.accounting.security.AutoBackupPasswordVault
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AutoBackupTest {

    private lateinit var app: Application
    private lateinit var fakeKeyBackend: InMemoryKeyBackend

    private class InMemoryKeyBackend : AutoBackupPasswordVault.KeyBackend {
        private var key: SecretKey? = null

        override fun getExistingKey(): SecretKey? = key

        override fun getOrCreateKey(): SecretKey {
            key?.let { return it }
            val gen = KeyGenerator.getInstance("AES").apply { init(256) }
            return gen.generateKey().also { key = it }
        }

        override fun deleteKey() {
            key = null
        }
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        fakeKeyBackend = InMemoryKeyBackend()
        AutoBackupPasswordVault.clearPassword(app, fakeKeyBackend)
        AutoBackupPreferences.clearFolder(app)
    }

    @After
    fun tearDown() {
        AutoBackupPasswordVault.clearPassword(app, fakeKeyBackend)
        AutoBackupPreferences.clearFolder(app)
    }

    @Test
    fun passwordVault_enforcesMinLength_roundTripsAndClears() {
        val tooShort = "123456789".toCharArray()
        assertTrue(AutoBackupPasswordVault.savePassword(app, tooShort, fakeKeyBackend).isFailure)
        assertFalse(AutoBackupPasswordVault.hasPassword(app, fakeKeyBackend))

        val validPwd = "MyStrongAutoBackup!2026".toCharArray()
        assertTrue(AutoBackupPasswordVault.savePassword(app, validPwd, fakeKeyBackend).isSuccess)
        assertTrue(AutoBackupPasswordVault.hasPassword(app, fakeKeyBackend))

        val loaded = AutoBackupPasswordVault.loadPasswordChars(app, fakeKeyBackend).getOrThrow()
        try {
            assertEquals("MyStrongAutoBackup!2026", String(loaded))
        } finally {
            loaded.fill('\u0000')
        }

        AutoBackupPasswordVault.clearPassword(app, fakeKeyBackend)
        assertFalse(AutoBackupPasswordVault.hasPassword(app, fakeKeyBackend))
        assertTrue(AutoBackupPasswordVault.loadPasswordChars(app, fakeKeyBackend).isFailure)
    }

    @Test
    fun safRetention_prunesOnlyManagedAutoBackupFiles_andKeepsNewest() {
        val entries = listOf(
            // 非本 App 自動備份檔：絕對不可刪除
            AutoBackupFileEntry("u1", "accounting_full_backup_20261201.json", 100L),
            AutoBackupFileEntry("u2", "personal_notes.txt", 200L),
            AutoBackupFileEntry("u3", "photo.jpg", 300L),
            // 本 App 自動備份檔（含新版 _enc.json、舊版 .enc.json 與 OEM 附加重複副檔名／流水號，共 6 份，應保留最新 2 份）
            AutoBackupFileEntry("b1", "accounting_auto_backup_20261201_080000.enc.json", 1000L),
            AutoBackupFileEntry("b2", "accounting_auto_backup_20261202_080000.enc.json.json", 2000L),
            AutoBackupFileEntry("b3", "accounting_auto_backup_20261203_080000_enc.json", 3000L),
            AutoBackupFileEntry("b4", "accounting_auto_backup_20261204_080000.enc (1).json", 4000L),
            AutoBackupFileEntry("b5", "accounting_auto_backup_20261205_080000_enc.json (1)", 5000L),
            AutoBackupFileEntry("b6", "accounting_auto_backup_20261206_080000_enc.json", 6000L)
        )

        val toDelete = SafAutoBackupStorage.selectFilesToPrune(entries, maxKeep = 2)
        assertEquals(listOf("b4", "b3", "b2", "b1"), toDelete.map { it.documentId })
        assertTrue(SafAutoBackupStorage.buildBackupFileName(1_765_700_000_000L).endsWith("_enc.json"))
    }

    @Test
    fun autoBackupExecutor_encryptsStandardV2Backup_skipsWhenUnchanged_andRunsOnMutationOrForce() = runBlocking {
        val plainSample = """{"backupVersion":2,"exportedAt":1700000000000,"accounts":[],"categories":[]}"""
        val password = "AutoBackupPass2026!"
        AutoBackupPasswordVault.savePassword(app, password.toCharArray(), fakeKeyBackend).getOrThrow()
        AutoBackupPreferences.saveFolder(app, "content://com.android.externalstorage.documents/tree/primary%3ABackups", "Backups")
        AutoBackupPreferences.setEnabled(app, true)
        AutoBackupPreferences.markDataMutated(app, nowMs = 1_000L)

        var writeCount = 0
        var lastWrittenPayload: String? = null
        val writer: (android.net.Uri, String, Int, Long) -> Result<AutoBackupWriteResult> = { _, payload, maxKeep, nowMs ->
            writeCount++
            lastWrittenPayload = payload
            assertEquals(7, maxKeep)
            Result.success(
                AutoBackupWriteResult(
                    fileName = SafAutoBackupStorage.buildBackupFileName(nowMs),
                    sizeBytes = payload.toByteArray(Charsets.UTF_8).size.toLong(),
                    prunedCount = 0
                )
            )
        }

        // 1. 首次執行：成功產出標準 v2 加密備份且可用原密碼還原
        val first = AutoBackupExecutor.runBackupInternal(
            context = app,
            buildFullBackupJson = { plainSample },
            force = false,
            keyBackend = fakeKeyBackend,
            writer = writer,
            nowMs = 1_765_700_000_000L
        )
        assertTrue(first is AutoBackupOutcome.Success)
        assertEquals(1, writeCount)
        val encrypted = requireNotNull(lastWrittenPayload)
        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))
        val decrypted = BackupCrypto.decrypt(encrypted, password.toCharArray()).getOrThrow()
        assertEquals(plainSample, decrypted)

        // 2. 無資料異動時再次排程：應直接略過且不呼叫 writer
        val second = AutoBackupExecutor.runBackupInternal(
            context = app,
            buildFullBackupJson = { plainSample },
            force = false,
            keyBackend = fakeKeyBackend,
            writer = writer,
            nowMs = 1_765_700_060_000L
        )
        assertEquals(AutoBackupOutcome.SkippedNoChanges, second)
        assertEquals(1, writeCount)
        assertEquals(AutoBackupLastStatus.SKIPPED_NO_CHANGES, AutoBackupPreferences.getConfig(app).lastStatus)

        // 3. force = true（手動立即備份）：即使無新異動也必須執行
        val forced = AutoBackupExecutor.runBackupInternal(
            context = app,
            buildFullBackupJson = { plainSample },
            force = true,
            keyBackend = fakeKeyBackend,
            writer = writer,
            nowMs = 1_765_700_120_000L
        )
        assertTrue(forced is AutoBackupOutcome.Success)
        assertEquals(2, writeCount)

        // 4. 發生帳本異動後：背景排程應再次執行備份
        AutoBackupPreferences.markDataMutated(app, nowMs = 2_000L)
        val afterMutation = AutoBackupExecutor.runBackupInternal(
            context = app,
            buildFullBackupJson = { plainSample },
            force = false,
            keyBackend = fakeKeyBackend,
            writer = writer,
            nowMs = 1_765_700_180_000L
        )
        assertTrue(afterMutation is AutoBackupOutcome.Success)
        assertEquals(3, writeCount)
    }

    @Test
    fun autoBackupExecutor_distinguishesTransientAndPermissionFailures_andTracksConsecutiveCount() = runBlocking {
        AutoBackupPasswordVault.savePassword(app, "AutoBackupPass2026!".toCharArray(), fakeKeyBackend).getOrThrow()
        AutoBackupPreferences.saveFolder(app, "content://com.android.externalstorage.documents/tree/primary%3ABackups", "Backups")
        AutoBackupPreferences.setEnabled(app, true)

        val transientFail = AutoBackupExecutor.runBackupInternal(
            context = app,
            buildFullBackupJson = { "{}" },
            force = true,
            keyBackend = fakeKeyBackend,
            writer = { _, _, _, _ -> Result.failure(IOException("磁碟暫時忙碌")) }
        )
        assertTrue(transientFail is AutoBackupOutcome.Failed && transientFail.isTransient)
        assertEquals(1, AutoBackupPreferences.getConfig(app).consecutiveFailures)

        val permFail = AutoBackupExecutor.runBackupInternal(
            context = app,
            buildFullBackupJson = { "{}" },
            force = true,
            keyBackend = fakeKeyBackend,
            writer = { _, _, _, _ -> Result.failure(SecurityException("資料夾授權已撤銷")) }
        )
        assertTrue(permFail is AutoBackupOutcome.Failed && !permFail.isTransient)
        assertEquals(2, AutoBackupPreferences.getConfig(app).consecutiveFailures)
        assertEquals(AutoBackupLastStatus.ERROR, AutoBackupPreferences.getConfig(app).lastStatus)

        // 重新選擇資料夾後應清除舊的 ERROR 狀態與連續失敗次數
        AutoBackupPreferences.saveFolder(
            app,
            "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FNewBackups",
            "Documents/NewBackups"
        )
        val refreshed = AutoBackupPreferences.getConfig(app)
        assertEquals(AutoBackupLastStatus.NONE, refreshed.lastStatus)
        assertEquals(0, refreshed.consecutiveFailures)
        assertEquals(null, refreshed.lastErrorMessage)
    }
}
