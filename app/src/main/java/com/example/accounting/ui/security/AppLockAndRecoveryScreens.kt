package com.example.accounting.ui.security

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.accounting.R
import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.ui.theme.AccountingTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * 啟動效能最佳化：背景 IO 執行緒載入 SQLCipher 與解包金鑰期間顯示的輕量莫蘭迪骨架畫面，
 * 外觀與首頁頂部區塊無縫銜接，且不含任何敏感金額，避免冷啟動主執行緒卡頓或白屏閃爍。
 */
@Composable
internal fun StartupLoadingScreen() {
    val ext = AccountingTheme.extendedColors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(ext.headerBackground)
                .statusBarsPadding()
                .padding(top = 12.dp, bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .width(124.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ext.translucentCard)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .width(84.dp)
                            .height(44.dp)
                            .clip(RoundedCornerShape(50))
                            .background(ext.translucentCard)
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ext.translucentCard)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(92.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(ext.translucentCard)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(92.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(ext.translucentCard)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ext.contentCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
            ) {}
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ext.contentCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            ) {}
        }
    }
}

/**
 * R-02：資料庫加密金鑰無法解鎖時的恢復畫面。
 * 提供三條明確路徑：
 * 1. 重新嘗試解鎖既有金鑰（完全不動磁碟檔案）。
 * 2. 從先前匯出的 JSON／加密備份檔驗證後隔離舊檔並重建還原。
 * 3. 進階逃生選項：雙重確認（需輸入「重建」）隔離舊檔並重建空白加密帳本。
 */
@Composable
internal fun DatabaseRecoveryScreen(
    errorMessage: String?,
    onRetryUnlock: suspend () -> Unit,
    onRestoreFromBackup: suspend (FullBackupSnapshot) -> Result<String>,
    onResetCorruptedDatabase: suspend () -> Result<Unit>
) {
    val ext = AccountingTheme.extendedColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var pendingEncryptedRaw by remember { mutableStateOf<String?>(null) }
    var decryptPassword by remember { mutableStateOf("") }
    var decryptError by remember { mutableStateOf<String?>(null) }
    var pendingParsedSnapshot by remember { mutableStateOf<FullBackupSnapshot?>(null) }
    var showAdvancedResetSection by remember { mutableStateOf(false) }
    var showConfirmResetDialog by remember { mutableStateOf(false) }
    var resetConfirmInput by remember { mutableStateOf("") }

    val pickBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isBusy = true
        statusMessage = null
        scope.launch {
            val readResult = runCatchingCancellable {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8 * 1024)
                        val out = ByteArrayOutputStream()
                        var totalRead = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalRead += read
                            if (totalRead > FullBackupSerializer.MAX_ENCRYPTED_FILE_BYTES) {
                                error("所選檔案超過 70 MB 上限，請確認是否為本 App 的 JSON 備份檔")
                            }
                            out.write(buffer, 0, read)
                        }
                        out.toString(Charsets.UTF_8.name())
                    } ?: error("無法讀取所選檔案")
                }
                if (BackupCrypto.isEncryptedBackup(raw)) {
                    raw to null
                } else {
                    null to FullBackupSerializer.decode(raw).getOrThrow()
                }
            }
            isBusy = false
            readResult.onSuccess { pair ->
                val encRaw = pair.first
                val snapshot = pair.second
                if (encRaw != null) {
                    pendingEncryptedRaw = encRaw
                    decryptPassword = ""
                    decryptError = null
                } else if (snapshot != null) {
                    pendingParsedSnapshot = snapshot
                }
            }.onFailure { err ->
                statusMessage = "讀取備份檔失敗：${err.message}"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(ext.expense.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "資料庫金鑰鎖定",
                    tint = ext.expense,
                    modifier = Modifier.size(38.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "帳本加密金鑰暫時無法解鎖",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = errorMessage
                    ?: "系統安全元件（Android Keystore）暫時無法存取既有加密金鑰。為保護您的資料，本 App 未覆寫既有金鑰或清空資料庫。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "建議先確認裝置已解鎖並點選「重新嘗試解鎖」，或重新啟動手機後再試；若系統金鑰已永久遺失，可改由先前的 JSON 備份重建帳本。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (!statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.expense.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.expense,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (isBusy) {
                CircularProgressIndicator(color = ext.headerBackground)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "正在處理還原／重建作業…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Button(
                    onClick = {
                        isBusy = true
                        statusMessage = null
                        scope.launch {
                            onRetryUnlock()
                            isBusy = false
                        }
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.headerBackground,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(text = "重新嘗試解鎖")
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        pickBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        tint = ext.sageDark,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "從 JSON／加密備份檔重建帳本",
                        color = ext.sageDark
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                TextButton(onClick = { showAdvancedResetSection = !showAdvancedResetSection }) {
                    Text(
                        text = if (showAdvancedResetSection) "收合進階重置選項" else "無法解鎖也無備份？展開進階選項",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                if (showAdvancedResetSection) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.expense.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "若確認原金鑰已永久遺失且沒有備份檔，可隔離無法讀取的舊資料庫檔並建立全新的空白加密帳本（舊檔會移至隔離區，不影響系統外備份）。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            TextButton(
                                onClick = {
                                    resetConfirmInput = ""
                                    showConfirmResetDialog = true
                                }
                            ) {
                                Text(
                                    text = "隔離舊檔並重建空白帳本",
                                    color = ext.expense,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 加密備份檔密碼輸入對話框
    if (pendingEncryptedRaw != null) {
        AlertDialog(
            onDismissRequest = {
                if (!isBusy) {
                    pendingEncryptedRaw = null
                    decryptPassword = ""
                    decryptError = null
                }
            },
            title = { Text("輸入備份檔解密密碼") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "此備份檔採用 AES-256-GCM 加密，驗證成功後才會隔離舊檔並重建帳本。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = decryptPassword,
                        onValueChange = {
                            decryptPassword = it
                            decryptError = null
                        },
                        label = { Text("備份密碼") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!decryptError.isNullOrBlank()) {
                        Text(
                            text = decryptError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.expense
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = decryptPassword.isNotEmpty() && !isBusy,
                    onClick = {
                        val rawEnc = pendingEncryptedRaw ?: return@Button
                        val pwdChars = decryptPassword.toCharArray()
                        isBusy = true
                        decryptError = null
                        scope.launch {
                            val decoded = try {
                                runCatchingCancellable {
                                    val plain = withContext(Dispatchers.Default) {
                                        BackupCrypto.decrypt(rawEnc, pwdChars).getOrThrow()
                                    }
                                    FullBackupSerializer.decode(plain).getOrThrow()
                                }
                            } finally {
                                pwdChars.fill('\u0000')
                            }
                            isBusy = false
                            decoded.onSuccess { snap ->
                                pendingEncryptedRaw = null
                                decryptPassword = ""
                                pendingParsedSnapshot = snap
                            }.onFailure { err ->
                                decryptError = err.message ?: "密碼錯誤或備份檔已損壞"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
                ) {
                    Text("解密並預覽", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isBusy,
                    onClick = {
                        pendingEncryptedRaw = null
                        decryptPassword = ""
                        decryptError = null
                    }
                ) {
                    Text("取消")
                }
            }
        )
    }

    // 備份檔驗證完成後的最後確認對話框
    pendingParsedSnapshot?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { if (!isBusy) pendingParsedSnapshot = null },
            title = { Text("確認隔離舊檔並還原備份？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "備份檔已驗證通過，包含：",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• ${snapshot.regularAccountCount} 個帳戶、${snapshot.paymentCards.size} 張卡片\n• ${snapshot.stockHoldings.size} 檔股票、${snapshot.transactions.size} 筆交易明細",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "系統會先將無法解鎖的舊資料庫移至隔離區，建立新金鑰並立即還原以上資料。",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.expense
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        pendingParsedSnapshot = null
                        isBusy = true
                        statusMessage = null
                        scope.launch {
                            val res = onRestoreFromBackup(snapshot)
                            isBusy = false
                            res.onFailure { err ->
                                statusMessage = "重建並還原失敗：${err.message}"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
                ) {
                    Text("確認重建並還原", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(enabled = !isBusy, onClick = { pendingParsedSnapshot = null }) {
                    Text("取消")
                }
            }
        )
    }

    // 雙重確認重建空白帳本對話框
    if (showConfirmResetDialog) {
        val phraseMatched = resetConfirmInput.trim() == "重建"
        AlertDialog(
            onDismissRequest = { if (!isBusy) showConfirmResetDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = ext.expense,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = "最後確認：重建空白加密帳本",
                    color = ext.expense,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "此操作會將無法解鎖的舊資料庫移入本機隔離區並清除舊金鑰槽，接著以全新空白帳本重新啟動。請輸入「重建」兩字以啟用按鈕。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = resetConfirmInput,
                        onValueChange = { resetConfirmInput = it },
                        placeholder = { Text("請輸入「重建」") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.expense,
                            cursorColor = ext.expense
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = phraseMatched && !isBusy,
                    onClick = {
                        showConfirmResetDialog = false
                        isBusy = true
                        statusMessage = null
                        scope.launch {
                            val res = onResetCorruptedDatabase()
                            isBusy = false
                            res.onFailure { err ->
                                statusMessage = "重建空白帳本失敗：${err.message}"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.expense,
                        contentColor = Color.White
                    )
                ) {
                    Text("確認重建")
                }
            },
            dismissButton = {
                TextButton(enabled = !isBusy, onClick = { showConfirmResetDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
internal fun AppLockOverlay(
    errorMessage: String?,
    showUnlockAction: Boolean,
    showMissingCredentialFallback: Boolean,
    allowWeakBiometric: Boolean = false,
    onUnlockClick: () -> Unit,
    onDisableLockFallback: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {}
            )
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(ext.sageLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.cd_locked),
                    tint = ext.sageDark,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.lock_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (allowWeakBiometric) R.string.lock_subtitle_weak else R.string.lock_subtitle
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.expense,
                    textAlign = TextAlign.Center
                )
            }
            if (showUnlockAction) {
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onUnlockClick,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.headerBackground,
                        contentColor = Color.White
                    )
                ) {
                    if (allowWeakBiometric) {
                        Icon(
                            imageVector = Icons.Rounded.Face,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.size(5.dp))
                    }
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(text = stringResource(R.string.lock_unlock_button))
                }
            }
            if (showMissingCredentialFallback) {
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onDisableLockFallback) {
                    Text(
                        text = stringResource(R.string.lock_disable_fallback),
                        color = ext.sageDark
                    )
                }
            }
        }
    }
}
