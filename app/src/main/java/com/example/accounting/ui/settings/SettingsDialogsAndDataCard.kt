package com.example.accounting.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.data.remote.AppReleaseInfo
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.security.PreRestoreSnapshotInfo
import com.example.accounting.ui.theme.AccountingTheme

/**
 * 設定頁的資料備份、匯出與重置卡片（由 SettingsScreen 拆分以維持模組可維護性）。
 */
@Composable
internal fun SettingsDataManagementCard(
    preRestoreSnapshotCount: Int,
    onExportFullBackup: () -> Unit,
    onImportFullBackup: () -> Unit,
    onOpenPreRestoreSnapshots: () -> Unit,
    onExportCsv: () -> Unit,
    onRequestResetAll: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "資料備份、匯出與重置",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))

            // 完整備份 (JSON)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onExportFullBackup)
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.headerBackground.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Backup,
                        contentDescription = "完整備份",
                        tint = ext.sageDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "匯出完整備份檔 (JSON)",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "一次備份帳戶、股票、卡片、分類與明細，支援 AES-256 密碼加密與指紋快捷加密",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

            // 從完整備份還原 (JSON)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onImportFullBackup)
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.transfer.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = "還原備份",
                        tint = ext.transfer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "從備份檔還原 (JSON)",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "選取明文或密碼加密備份檔，還原前自動在本機保留覆蓋前安全快照",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (preRestoreSnapshotCount > 0) {
                HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

                // D-01：回復覆蓋前本機安全快照入口
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button, onClick = onOpenPreRestoreSnapshots)
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ext.balance.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = "回復覆蓋前安全快照",
                            tint = ext.balance,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "回復覆蓋前安全快照（$preRestoreSnapshotCount 份）",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "檢視或回復前次還原覆蓋前自動加密保存的本機帳本快照（保留 7 天）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

            // 匯出 CSV 報表
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onExportCsv)
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.headerBackground.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "匯出 CSV",
                        tint = ext.sageDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "匯出完整報表 (CSV)",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "以 UTF-8 CSV 匯出明細、帳戶、卡片、股票、分類與固定開支，支援 Excel 開啟",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

            // 重置所有資料
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onRequestResetAll)
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.expense.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "重置資料",
                        tint = ext.expense,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "重置所有資料",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = ext.expense
                    )
                    Text(
                        text = "清空所有交易並還原預設帳戶與收支分類",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun ConfirmRestoreBackupDialog(
    snapshot: FullBackupSnapshot,
    onDismiss: () -> Unit,
    onConfirmRestore: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val exportedTimeLabel = remember(snapshot.exportedAt) {
        DateAndCurrencyUtils.formatCsvDateTime(snapshot.exportedAt)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Restore,
                contentDescription = null,
                tint = ext.sageDark,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "確認還原此份完整備份？",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "備份時間：$exportedTimeLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.sageLight.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "• 銀行 / 現金帳戶：${snapshot.regularAccountCount} 個",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• 信用卡 / 簽帳卡：${snapshot.paymentCards.size} 張",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• 股票持股：${snapshot.stockHoldings.size} 檔",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• 收支大分類 / 小分類：${snapshot.categories.size} / ${snapshot.subcategories.size} 個",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• 固定開支與訂閱：${snapshot.recurringExpenses.size} 筆",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• 交易明細：${snapshot.transactions.size} 筆",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Text(
                    text = "還原後會以備份檔內容覆蓋目前的帳本資料（覆蓋前將自動保留一份本機安全快照）。",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.expense
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmRestore,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.headerBackground,
                    contentColor = Color.White
                )
            ) {
                Text("確認還原")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
internal fun ResetAllDataStepDialogs(
    step: Int,
    confirmInput: String,
    onConfirmInputChange: (String) -> Unit,
    onAdvanceToStep2: () -> Unit,
    onConfirmReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    if (step == 1) {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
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
                    text = "步驟 1/2：確定要清空所有資料？",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "所有交易明細、帳戶餘額、卡片設定、固定開支、股票持股與自訂分類/細項將會被永久清空，並恢復預設設定。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.expense.copy(alpha = 0.08f)
                    ) {
                        Text(
                            text = "提醒：清空後無法復原，建議先使用「匯出完整備份檔 (JSON)」備份再執行。",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.expense,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onAdvanceToStep2) {
                    Text(
                        text = "繼續下一步",
                        color = ext.expense,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        )
    } else if (step == 2) {
        val isPhraseMatched = confirmInput.trim() == "清空"
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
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
                    text = "步驟 2/2：最後確認清空",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = ext.expense
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "此操作無法復原！為防止誤按，請在下方輸入「清空」兩字，才會啟用清除按鈕。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = onConfirmInputChange,
                        placeholder = { Text("請輸入「清空」") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.expense,
                            unfocusedBorderColor = ext.subtleDivider,
                            cursorColor = ext.expense
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmReset,
                    enabled = isPhraseMatched,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.expense,
                        contentColor = Color.White,
                        disabledContainerColor = ext.subtleDivider.copy(alpha = 0.6f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                ) {
                    Text("永久清空資料")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
internal fun AvailableReleaseUpdateDialog(
    installedVersionName: String,
    release: AppReleaseInfo,
    onDownloadApk: (String) -> Unit,
    onOpenReleaseNotes: (String) -> Unit,
    onOpenChecksumFile: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val context = LocalContext.current
    var copiedSha256 by remember(release.apkSha256) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "發現新版本 v${release.versionName}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "目前版本：v$installedVersionName → 最新版本：v${release.versionName}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = ext.sageDark
                )
                if (!release.apkAssetName.isNullOrBlank()) {
                    Text(
                        text = "安裝檔：${release.apkAssetName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = release.releaseNotesSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                val sha256 = release.apkSha256?.trim().orEmpty()
                if (sha256.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ext.contentCard)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "官方 APK SHA-256 指紋",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(ClipData.newPlainText("APK SHA-256", sha256))
                                        copiedSha256 = true
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "複製 SHA-256",
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (copiedSha256) "已複製" else "複製",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark
                                )
                            }
                        }
                        Text(
                            text = sha256,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "下載 APK 後可比對本指紋，確認安裝檔未遭竄改。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = "安全提醒：安裝前建議比對 Release 頁面附帶的 SHA256SUMS.txt 雜湊值。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val checksumUrl = release.checksumAssetUrl
                if (!checksumUrl.isNullOrBlank() && onOpenChecksumFile != null) {
                    Text(
                        text = "開啟官方 SHA256SUMS.txt 校驗檔 ›",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = ext.sageDark,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenChecksumFile(checksumUrl) }
                            .padding(vertical = 2.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onDownloadApk(release.preferredDownloadUrl) },
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("立即下載 APK", color = Color.White)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (release.htmlUrl != release.preferredDownloadUrl) {
                    TextButton(onClick = { onOpenReleaseNotes(release.htmlUrl) }) {
                        Text("查看更新頁", color = ext.sageDark)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("稍後")
                }
            }
        }
    )
}

/**
 * D-01：列出並管理本機加密保存的「覆蓋前安全快照」，支援一鍵預覽並回復或手動刪除。
 */
@Composable
internal fun PreRestoreSnapshotsDialog(
    snapshots: List<PreRestoreSnapshotInfo>,
    onSelectRestore: (PreRestoreSnapshotInfo) -> Unit,
    onDeleteSnapshot: (PreRestoreSnapshotInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = ext.sageDark,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "本機覆蓋前安全快照",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "每次還原備份覆蓋前，系統會自動以硬體 Keystore 加密留存一份覆蓋前帳本（最多 3 份、保存 7 天）。點選即可預覽並回復至該時間點。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (snapshots.isEmpty()) {
                    Text(
                        text = "目前沒有留存任何安全快照。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    snapshots.forEach { info ->
                        val timeLabel = remember(info.createdAtMs) {
                            DateAndCurrencyUtils.formatCsvDateTime(info.createdAtMs)
                        }
                        val sizeKb = ((info.sizeBytes + 1023L) / 1024L).coerceAtLeast(1L)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ext.contentCard,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = timeLabel,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "加密快照 · 約 $sizeKb KB",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onSelectRestore(info) }) {
                                    Text("回復", color = ext.sageDark, fontWeight = FontWeight.SemiBold)
                                }
                                IconButton(onClick = { onDeleteSnapshot(info) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "刪除此快照",
                                        tint = ext.expense,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("關閉")
            }
        }
    )
}
