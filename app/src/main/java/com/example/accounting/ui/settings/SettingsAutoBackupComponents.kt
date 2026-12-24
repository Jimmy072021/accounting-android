package com.example.accounting.ui.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.accounting.data.backup.AutoBackupFrequency
import com.example.accounting.data.backup.AutoBackupLastStatus
import com.example.accounting.data.backup.AutoBackupRetention
import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme

/**
 * 方案一：SAF 本機指定資料夾自動加密備份設定卡片。
 */
@Composable
internal fun AutoBackupSettingsCard(
    state: AutoBackupUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onConfigurePassword: () -> Unit,
    onSelectFrequency: (AutoBackupFrequency) -> Unit,
    onSelectRetention: (AutoBackupRetention) -> Unit,
    onRunBackupNow: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val config = state.config
    val hasPermissionIssue = config.hasFolder && !state.hasValidFolderPermission
    val isReady = config.hasFolder && state.hasValidFolderPermission && state.hasPassword

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Switch) { onToggleEnabled(!config.enabled) }
                    .padding(vertical = 4.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ext.headerBackground.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = "自動加密備份",
                        tint = ext.sageDark,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "自動加密備份（本機資料夾）",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "定期以 AES-256-GCM (v2) 加密寫入指定資料夾並自動輪替舊檔（絕不輸出明文）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ext.headerBackground
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 步驟 1：指定資料夾 + 步驟 2：自動備份加密密碼
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ext.sageLight.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = ext.sageDark,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "備份資料夾",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    !config.hasFolder -> "尚未選擇（請進入或新建子資料夾，例如 Documents/AccountingBackups）"
                                    hasPermissionIssue -> "${config.folderDisplayName.ifBlank { "已選取資料夾" }}（存取權限已失效，請重新選擇）"
                                    else -> config.folderDisplayName.ifBlank { "已授權資料夾" }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (config.hasFolder && !hasPermissionIssue) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    ext.expense
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = onPickFolder) {
                            Text(
                                text = when {
                                    !config.hasFolder -> "選擇資料夾"
                                    hasPermissionIssue -> "重新授權"
                                    else -> "更換"
                                },
                                color = ext.sageDark,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = ext.sageDark,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "自動備份密碼",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (state.hasPassword) {
                                    "已設定（Keystore 封裝保護，v2 加密相容手動還原）"
                                } else {
                                    "尚未設定（至少 ${BackupCrypto.MIN_PASSWORD_LENGTH} 碼，強制加密）"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.hasPassword) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    ext.expense
                                }
                            )
                        }
                        TextButton(onClick = onConfigurePassword) {
                            Text(
                                text = if (state.hasPassword) "變更" else "設定密碼",
                                color = ext.sageDark,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 頻率選擇（每天 / 每週）
            Text(
                text = "備份頻率（僅在帳本有異動且電量正常時執行）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AutoBackupFrequency.entries.forEach { freq ->
                    val selected = config.frequency == freq
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) ext.headerBackground else Color.Transparent)
                            .clickable(role = Role.RadioButton) { onSelectFrequency(freq) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = freq.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 保留份數輪替（7 / 14 / 30 份）
            Text(
                text = "舊檔自動輪替保留份數（僅管理本 App 自動備份檔）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AutoBackupRetention.entries.forEach { retention ->
                    val selected = config.retention == retention
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) ext.headerBackground else Color.Transparent)
                            .clickable(role = Role.RadioButton) { onSelectRetention(retention) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = retention.label,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 上次備份狀態與錯誤警示
            val lastBackupLabel = remember(config.lastBackupAtMs, config.lastBackupSizeBytes) {
                if (config.lastBackupAtMs > 0L) {
                    val timeStr = DateAndCurrencyUtils.formatCsvDateTime(config.lastBackupAtMs)
                    val kb = ((config.lastBackupSizeBytes + 1023L) / 1024L).coerceAtLeast(1L)
                    "上次成功備份：$timeStr（約 $kb KB）"
                } else {
                    "尚未執行過自動備份"
                }
            }
            Text(
                text = lastBackupLabel,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (config.lastStatus == AutoBackupLastStatus.SKIPPED_NO_CHANGES) {
                Text(
                    text = "最近一次排程檢查：帳本無新異動，已略過重複寫入",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (config.lastStatus == AutoBackupLastStatus.ERROR && !config.lastErrorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ext.expense.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = ext.expense,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "上次備份異常：${config.lastErrorMessage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.expense
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onRunBackupNow,
                enabled = isReady && !state.isRunningNow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.isRunningNow) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ext.sageDark
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("加密備份中…", color = ext.sageDark)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = if (isReady) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "立即執行一次自動加密備份",
                        color = if (isReady) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "提示：自動備份產出標準 v2 加密檔，可直接透過上方「從備份檔還原 (JSON)」輸入此密碼還原；將此資料夾搭配 Syncthing／Nextcloud／雲端同步 App 即可達成跨裝置異地備份。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun AutoBackupPasswordDialog(
    hasExistingPassword: Boolean,
    onDismiss: () -> Unit,
    onSavePassword: (String) -> Unit,
    onClearPassword: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val minLen = BackupCrypto.MIN_PASSWORD_LENGTH
    val isLengthValid = password.length >= minLen
    val isMatched = password == confirmPassword && confirmPassword.isNotEmpty()
    val canConfirm = isLengthValid && isMatched

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = ext.sageDark,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = if (hasExistingPassword) "變更自動備份加密密碼" else "設定自動備份加密密碼",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.expense.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = "自動備份一律採 AES-256-GCM (v2) 強制加密。此密碼僅以本機 Keystore 封裝保存供背景加密使用；換機或重裝後「僅能憑此密碼解密還原」，請務必牢記或妥善記錄，遺失將無法復原！",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.expense,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("輸入加密密碼（至少 $minLen 碼）") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "隱藏密碼" else "顯示密碼"
                            )
                        }
                    },
                    isError = password.isNotEmpty() && !isLengthValid,
                    supportingText = {
                        if (password.isNotEmpty() && !isLengthValid) {
                            Text("密碼長度至少需 $minLen 個字元（目前 ${password.length} 碼）")
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.sageDark,
                        focusedLabelColor = ext.sageDark
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("再次確認加密密碼") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = confirmPassword.isNotEmpty() && password != confirmPassword,
                    supportingText = {
                        if (confirmPassword.isNotEmpty() && password != confirmPassword) {
                            Text("兩次輸入的密碼不一致")
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.sageDark,
                        focusedLabelColor = ext.sageDark
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (hasExistingPassword) {
                    TextButton(
                        onClick = onClearPassword,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("清除已存密碼並停用自動備份", color = ext.expense)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSavePassword(password) },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.headerBackground,
                    contentColor = Color.White
                )
            ) {
                Text("儲存密碼")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
