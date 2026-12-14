package com.example.accounting.notification

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.example.accounting.AccountingApplication
import com.example.accounting.data.backup.AutoBackupPreferences
import com.example.accounting.data.local.DatabaseEncryptionHelper
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.security.DatabaseKeyUnwrapException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * R-01 + T-01：驗證當資料庫金鑰無法解鎖導致 AccountingApplication.isContainerReady == false 時，
 * 所有背景 Workers 均安全回傳 Result.retry()，不會拋出 UninitializedPropertyAccessException 崩潰。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AccountingApplication::class)
class BackgroundWorkersSafetyTest {

    @Before
    fun setUp() {
        DatabaseEncryptionHelper.nativeLibraryLoaderOverride = null
        DatabaseEncryptionHelper.passphraseProviderOverride = null
    }

    @After
    fun tearDown() {
        DatabaseEncryptionHelper.nativeLibraryLoaderOverride = null
        DatabaseEncryptionHelper.passphraseProviderOverride = null
    }

    @Test
    fun workersReturnRetryGracefully_whenDatabaseContainerIsNotReady() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<AccountingApplication>()
        // 先等待 Application.onCreate 的非同步初始化完成，避免測試注入失敗狀態時與背景初始化競態
        app.awaitContainerOrNull()
        // 模擬資料庫初始化處於失敗狀態（透過反射將 databaseInitError 設為鎖定錯誤，使 getContainerOrNull() 與 awaitContainerOrNull() 皆回傳 null）
        val errorField = AccountingApplication::class.java.getDeclaredField("databaseInitError")
        errorField.isAccessible = true
        val originalError = errorField.get(app)
        try {
            errorField.set(app, DatabaseKeyUnwrapException("模擬 Keystore 鎖定"))
            assertFalse(app.isContainerReady)
            assertNull(app.getContainerOrNull())
            assertNull(app.awaitContainerOrNull())

            // 1. RecurringExpenseWorker
            val recurringResult = buildWorker(app) { ctx, params ->
                RecurringExpenseWorker(ctx, params)
            }.doWork()
            assertEquals(ListenableWorker.Result.retry(), recurringResult)

            // 2. BackgroundSyncWorker
            val syncResult = buildWorker(app) { ctx, params ->
                BackgroundSyncWorker(ctx, params)
            }.doWork()
            assertEquals(ListenableWorker.Result.retry(), syncResult)

            // 3. StockPnlReportWorker（開啟提醒設定下亦須安全回傳 retry 而非崩潰）
            StockPnlReminderPreferences.saveConfig(app, StockPnlReminderConfig(enabled = true, hour = 13, minute = 30))
            val pnlResult = buildWorker(app) { ctx, params ->
                StockPnlReportWorker(ctx, params)
            }.doWork()
            assertEquals(ListenableWorker.Result.retry(), pnlResult)

            // 4. AutoBackupWorker（開啟自動加密備份下亦須安全回傳 retry 而非崩潰）
            AutoBackupPreferences.setEnabled(app, true)
            val autoBackupResult = buildWorker(app) { ctx, params ->
                AutoBackupWorker(ctx, params)
            }.doWork()
            assertEquals(ListenableWorker.Result.retry(), autoBackupResult)
        } finally {
            errorField.set(app, originalError)
            StockPnlReminderPreferences.saveConfig(app, StockPnlReminderConfig(enabled = false, hour = 13, minute = 30))
            AutoBackupPreferences.setEnabled(app, false)
        }
    }

    @Test
    fun autoBackupWorker_returnsSuccessImmediatelyWhenDisabledByUser() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<AccountingApplication>()
        AutoBackupPreferences.setEnabled(app, false)
        val result = buildWorker(app) { ctx, params ->
            AutoBackupWorker(ctx, params)
        }.doWork()
        assertEquals("關閉自動備份時應立即成功結束", ListenableWorker.Result.success(), result)
    }

    @Test
    fun backgroundSyncWorker_returnsSuccessImmediatelyWhenDisabledByUser() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<AccountingApplication>()
        AppSecurityPreferences.setBackgroundSyncEnabled(app, false)
        try {
            val result = buildWorker(app) { ctx, params ->
                BackgroundSyncWorker(ctx, params)
            }.doWork()
            assertEquals("關閉背景自動更新時應直接成功返回且不啟動同步", ListenableWorker.Result.success(), result)
        } finally {
            AppSecurityPreferences.setBackgroundSyncEnabled(app, true)
        }
    }

    private fun <W : ListenableWorker> buildWorker(
        context: Context,
        factory: (Context, WorkerParameters) -> W
    ): W {
        val workerFactory = object : androidx.work.WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters
            ): ListenableWorker = factory(appContext, workerParameters)
        }
        @Suppress("UNCHECKED_CAST")
        return TestListenableWorkerBuilder<ListenableWorker>(context)
            .setWorkerFactory(workerFactory)
            .build() as W
    }
}
