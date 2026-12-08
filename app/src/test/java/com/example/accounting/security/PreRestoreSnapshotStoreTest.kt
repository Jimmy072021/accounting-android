package com.example.accounting.security

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * D-01 + T-01：驗證覆蓋前安全快照的 AES-256-GCM + GZIP 加解密往返、
 * 列表排序、路徑遍歷防護、竄改偵測、保留數量上限與刪除清除。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PreRestoreSnapshotStoreTest {

    private lateinit var context: Context
    private lateinit var inMemoryKeyBackend: PreRestoreSnapshotStore.KeyBackend

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PreRestoreSnapshotStore.clearAllSnapshots(context)
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        inMemoryKeyBackend = object : PreRestoreSnapshotStore.KeyBackend {
            override fun getExistingKey(): SecretKey = key
            override fun getOrCreateKey(): SecretKey = key
        }
    }

    @After
    fun tearDown() {
        PreRestoreSnapshotStore.clearAllSnapshots(context)
    }

    @Test
    fun saveListAndDecrypt_roundTripsEncryptedJsonAndPurgesLegacyPlaintextDir() {
        val legacyDir = File(context.filesDir, PreRestoreSnapshotStore.SNAPSHOT_DIR_NAME).apply { mkdirs() }
        val legacyFile = File(legacyDir, "old_plain.json").apply { writeText("""{"leak":true}""") }
        assertTrue(legacyFile.exists())

        val payloadJson = """{"backupVersion":6,"accounts":[{"id":1,"name":"現金"}],"transactions":[]}"""
        val nowMs = 1_750_000_000_000L
        val savedPath = PreRestoreSnapshotStore.saveEncryptedSnapshot(
            context = context,
            json = payloadJson,
            nowMs = nowMs,
            keyBackend = inMemoryKeyBackend
        )
        assertNotNull(savedPath)
        assertFalse("應主動清除舊版 filesDir 明文目錄", legacyDir.exists())

        val savedFile = File(savedPath!!)
        assertTrue(savedFile.exists())
        // 落地檔案不可包含明文 JSON
        assertFalse(String(savedFile.readBytes(), Charsets.ISO_8859_1).contains("backupVersion"))

        val listed = PreRestoreSnapshotStore.listSnapshots(context, nowMs = nowMs + 1000L)
        assertEquals(1, listed.size)
        assertEquals("pre_restore_$nowMs.enc", listed.first().fileName)
        assertEquals(nowMs, listed.first().createdAtMs)

        val decrypted = PreRestoreSnapshotStore.readDecryptedSnapshot(
            context = context,
            fileName = listed.first().fileName,
            keyBackend = inMemoryKeyBackend
        ).getOrThrow()
        assertEquals(payloadJson, decrypted)
    }

    @Test
    fun readDecryptedSnapshot_rejectsPathTraversalAndTamperedCiphertext() {
        val nowMs = 1_750_000_100_000L
        val path = PreRestoreSnapshotStore.saveEncryptedSnapshot(
            context = context,
            json = """{"hello":"world"}""",
            nowMs = nowMs,
            keyBackend = inMemoryKeyBackend
        )!!
        val fileName = File(path).name

        // 拒絕路徑遍歷檔名
        val traversal = PreRestoreSnapshotStore.readDecryptedSnapshot(
            context = context,
            fileName = "../$fileName",
            keyBackend = inMemoryKeyBackend
        )
        assertTrue(traversal.isFailure)

        // 竄改密文最後一個位元組，GCM Tag 必須驗證失敗
        val file = File(path)
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0xFF).toByte()
        file.writeBytes(bytes)

        val tampered = PreRestoreSnapshotStore.readDecryptedSnapshot(
            context = context,
            fileName = fileName,
            keyBackend = inMemoryKeyBackend
        )
        assertTrue(tampered.isFailure)
    }

    @Test
    fun saveEncryptedSnapshot_enforcesMaxThreeRetentionAndAllowsIndividualDelete() {
        val base = 1_750_001_000_000L
        repeat(5) { idx ->
            PreRestoreSnapshotStore.saveEncryptedSnapshot(
                context = context,
                json = """{"index":$idx}""",
                nowMs = base + idx * 1000L,
                keyBackend = inMemoryKeyBackend
            )
        }

        val listed = PreRestoreSnapshotStore.listSnapshots(context, nowMs = base + 10_000L)
        assertEquals(3, listed.size)
        // 由新到舊排序（保留最後 3 份：index 4, 3, 2）
        assertEquals(base + 4000L, listed[0].createdAtMs)
        assertEquals(base + 3000L, listed[1].createdAtMs)
        assertEquals(base + 2000L, listed[2].createdAtMs)

        assertTrue(PreRestoreSnapshotStore.deleteSnapshot(context, listed[1].fileName))
        val afterDelete = PreRestoreSnapshotStore.listSnapshots(context, nowMs = base + 10_000L)
        assertEquals(2, afterDelete.size)
    }
}
