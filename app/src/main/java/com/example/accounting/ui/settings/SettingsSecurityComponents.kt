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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.security.DatabasePassphraseManager
import com.example.accounting.security.KeystoreHardwareLevel
import com.example.accounting.security.LegalClauseSection
import com.example.accounting.security.LegalClauses
import com.example.accounting.ui.theme.AccountingTheme

@Composable
internal fun SecurityAndLegalCard(
    appLockEnabled: Boolean,
    onToggleAppLock: (Boolean) -> Unit,
    appLockAllowWeakBiometricEnabled: Boolean,
    onToggleAppLockAllowWeakBiometric: (Boolean) -> Unit,
    screenPrivacyEnabled: Boolean,
    onToggleScreenPrivacy: (Boolean) -> Unit,
    widgetHideAmountsEnabled: Boolean,
    onToggleWidgetHideAmounts: (Boolean) -> Unit,
    backgroundSyncEnabled: Boolean,
    onToggleBackgroundSync: (Boolean) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenDisclaimer: () -> Unit,
    onOpenOpenSourceLicense: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var showWeakBiometricConfirmDialog by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = ext.sageDark,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "隱私、安全與條款",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            // App 生物辨識／裝置密碼鎖 (BiometricPrompt)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onToggleAppLock(!appLockEnabled) }
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.headerBackground.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = "App 生物辨識鎖",
                        tint = ext.sageDark,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App 生物辨識／裝置密碼鎖",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (appLockAllowWeakBiometricEnabled) {
                            "前景介面保護（已放寬支援 2D 臉部辨識）：啟動 App 或切換至背景超過 5 秒後，以指紋、臉部辨識或裝置密碼解鎖"
                        } else {
                            "前景介面保護（嚴格模式）：預設僅接受強生物辨識（BIOMETRIC_STRONG + CryptoObject）或裝置密碼，與備份密碼強生物辨識獨立運作"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = appLockEnabled,
                    onCheckedChange = onToggleAppLock,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ext.headerBackground
                    )
                )
            }

            if (appLockEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, top = 2.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.sageLight.copy(alpha = 0.45f))
                        .clickable {
                            if (appLockAllowWeakBiometricEnabled) {
                                onToggleAppLockAllowWeakBiometric(false)
                            } else {
                                showWeakBiometricConfirmDialog = true
                            }
                        }
                        .padding(vertical = 8.dp, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Face,
                        contentDescription = "允許 2D 臉部辨識",
                        tint = if (appLockAllowWeakBiometricEnabled) ext.expense else ext.sageDark,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "允許 2D 臉部辨識（較低安全性）",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "改用 BIOMETRIC_WEAK（無硬體 CryptoObject）；部分裝置可能遭照片或影片繞過，不影響加密備份金鑰箱",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = appLockAllowWeakBiometricEnabled,
                        onCheckedChange = { turnOn ->
                            if (turnOn) {
                                showWeakBiometricConfirmDialog = true
                            } else {
                                onToggleAppLockAllowWeakBiometric(false)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ext.expense
                        )
                    )
                }
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

            // 防截圖與切換畫面保護 (FLAG_SECURE)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onToggleScreenPrivacy(!screenPrivacyEnabled) }
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.headerBackground.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = "防截圖保護",
                        tint = ext.sageDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "防截圖與切換畫面隱藏",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "開啟後可防止螢幕截圖／錄影，並於切換 App 預覽時遮蔽財務金額",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = screenPrivacyEnabled,
                    onCheckedChange = onToggleScreenPrivacy,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ext.headerBackground
                    )
                )
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

            // S8：隱藏桌面小工具金額
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Switch) { onToggleWidgetHideAmounts(!widgetHideAmountsEnabled) }
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.headerBackground.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = "隱藏桌面小工具金額",
                        tint = ext.sageDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "隱藏桌面小工具金額",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "預設開啟，桌面小工具以 •••• 遮蔽花費與餘額，避免在主畫面或鎖定螢幕外洩帳務；可依需求手動關閉",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = widgetHideAmountsEnabled,
                    onCheckedChange = onToggleWidgetHideAmounts,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ext.headerBackground
                    )
                )
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

            // MASVS-PRIVACY：背景自動更新股價與公開規則開關
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Switch) { onToggleBackgroundSync(!backgroundSyncEnabled) }
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.headerBackground.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = "背景自動更新股價與公開規則",
                        tint = ext.sageDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "背景自動更新股價與公開規則",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "每 12 小時於連網且快取過期時檢查持股報價與公開規則；關閉後僅於手動刷新或啟用股票推播時連線",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = backgroundSyncEnabled,
                    onCheckedChange = onToggleBackgroundSync,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ext.headerBackground
                    )
                )
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

            // 隱私權與本機資料安全政策
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onOpenPrivacyPolicy)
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
                        imageVector = Icons.Rounded.PrivacyTip,
                        contentDescription = "隱私權政策",
                        tint = ext.transfer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "隱私權與資料安全政策",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "SQLCipher 加密本機資料庫、網路連線範圍、權限說明與加密備份安全須知",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

            // 金融、股票報價與回饋免責條款
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onOpenDisclaimer)
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.expense.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Gavel,
                        contentDescription = "免責條款",
                        tint = ext.expense,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "投資、回饋與免責條款",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "非投顧聲明、股價與回饋範本試算免責、商標聲明及法定責任限制",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

            // B6：開源授權條款（GNU GPL v3.0 與第三方開源元件聲明）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onOpenOpenSourceLicense)
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ext.sageLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = "開源授權條款",
                        tint = ext.sageDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "開源授權與第三方元件（GNU GPL v3.0）",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "檢視本 App 之 GPL-3.0 授權聲明及 SQLCipher、Jetpack、ML Kit 等第三方授權",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            val context = LocalContext.current
            var hardwareLevel by remember { mutableStateOf<KeystoreHardwareLevel?>(null) }
            LaunchedEffect(Unit) {
                hardwareLevel = withContext(Dispatchers.IO) {
                    DatabasePassphraseManager.inspectMasterKeyHardwareLevel()
                }
            }
            val acceptedAtMs = remember(context) {
                AppSecurityPreferences.getTermsAcceptedAtMillis(context)
            }
            val acceptedSuffix = if (acceptedAtMs > 0L) {
                " · 已於 ${DateAndCurrencyUtils.formatCsvDateTime(acceptedAtMs)} 同意"
            } else {
                ""
            }
            val resolvedHardwareLevel = hardwareLevel
            Text(
                text = "本機資料庫主金鑰保護：${resolvedHardwareLevel?.displayLabel ?: "偵測中…"}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (resolvedHardwareLevel == KeystoreHardwareLevel.SOFTWARE) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (resolvedHardwareLevel == KeystoreHardwareLevel.SOFTWARE) {
                    ext.expense
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "條款版本 v${AppSecurityPreferences.CURRENT_TERMS_VERSION} · 更新日期：${LegalClauses.LAST_UPDATED}$acceptedSuffix · 本 App 圖示由 Gemini 生成",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }

    if (showWeakBiometricConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showWeakBiometricConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = ext.expense,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "允許 2D 臉部辨識（降低安全性）？",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Text(
                    text = "預設 App 鎖採用 Class 3 強生物辨識（BIOMETRIC_STRONG + Android Keystore CryptoObject）與裝置密碼，可防止照片繞過與部分 Hook 攻擊。\n\n" +
                        "開啟此選項後，App 鎖將改用 BIOMETRIC_WEAK（無 CryptoObject）以支援 Class 2 2D 臉部辨識，部分裝置上可能被照片或影片騙過。\n\n" +
                        "（加密備份的指紋快捷金鑰箱仍獨立維持最高等級 BIOMETRIC_STRONG + CryptoObject。）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWeakBiometricConfirmDialog = false
                        onToggleAppLockAllowWeakBiometric(true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.expense,
                        contentColor = Color.White
                    )
                ) {
                    Text("了解風險並開啟")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWeakBiometricConfirmDialog = false }) {
                    Text("維持嚴格模式")
                }
            }
        )
    }
}

@Composable
internal fun BackupExportOptionDialog(
    biometricAvailable: Boolean,
    hasSavedBiometricPassword: Boolean,
    onDismiss: () -> Unit,
    onExportPlaintext: () -> Unit,
    onExportWithSavedBiometric: () -> Unit,
    onClearSavedBiometric: () -> Unit,
    onExportEncrypted: (password: String, saveWithBiometric: Boolean) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var useEncryption by remember { mutableStateOf(true) }
    var useManualPasswordMode by remember(hasSavedBiometricPassword) {
        mutableStateOf(!hasSavedBiometricPassword)
    }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var saveWithBiometric by remember(biometricAvailable) { mutableStateOf(biometricAvailable) }
    var showPlaintextRiskConfirm by remember { mutableStateOf(false) }

    val useQuickBiometric = useEncryption && biometricAvailable && hasSavedBiometricPassword && !useManualPasswordMode
    val passwordValid = password.length >= BackupCrypto.MIN_PASSWORD_LENGTH
    val passwordsMatch = password == confirmPassword && confirmPassword.isNotEmpty()
    val canConfirm = !useEncryption || useQuickBiometric || (passwordValid && passwordsMatch)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = when {
                    !useEncryption -> Icons.Rounded.LockOpen
                    useQuickBiometric -> Icons.Rounded.Fingerprint
                    else -> Icons.Rounded.Lock
                },
                contentDescription = null,
                tint = ext.sageDark,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "選擇完整備份匯出方式",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 模式切換膠囊
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.contentCard)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(true to "密碼加密 (推薦)", false to "一般明文 JSON").forEach { (enc, label) ->
                        val selected = useEncryption == enc
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) ext.headerBackground else Color.Transparent)
                                .clickable { useEncryption = enc }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (useEncryption) {
                    if (useQuickBiometric) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ext.contentCard,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(ext.headerBackground.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Fingerprint,
                                            contentDescription = null,
                                            tint = ext.sageDark,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "已綁定指紋快捷加密",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "強生物辨識（BIOMETRIC_STRONG + CryptoObject）搭配 Android Keystore 保護",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.sageDark
                                        )
                                    }
                                }
                                Text(
                                    text = "按下確認後只需驗證指紋，即可沿用您設定的備份密碼一鍵加密匯出；換新手機時輸入相同密碼即可跨裝置還原。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(onClick = { useManualPasswordMode = true }) {
                                        Text("更改加密密碼", color = ext.sageDark)
                                    }
                                    TextButton(onClick = onClearSavedBiometric) {
                                        Text("清除指紋記憶", color = ext.expense)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "使用 AES-256-GCM + PBKDF2 加密整份備份，安全存放於雲端硬碟或傳至新手機，還原時輸入相同密碼即可自動解密。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (biometricAvailable && hasSavedBiometricPassword) {
                            TextButton(
                                onClick = { useManualPasswordMode = false },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = null,
                                    tint = ext.sageDark,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("改回使用已綁定的指紋", color = ext.sageDark)
                            }
                        }

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("設定加密密碼（至少 ${BackupCrypto.MIN_PASSWORD_LENGTH} 碼）") },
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
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ext.headerBackground
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = { Text("再次確認密碼") },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            isError = confirmPassword.isNotEmpty() && !passwordsMatch,
                            supportingText = {
                                when {
                                    password.isNotEmpty() && !passwordValid -> {
                                        Text("密碼長度需至少 ${BackupCrypto.MIN_PASSWORD_LENGTH} 個字元", color = ext.expense)
                                    }
                                    confirmPassword.isNotEmpty() && !passwordsMatch -> {
                                        Text("兩次輸入的密碼不一致", color = ext.expense)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ext.headerBackground
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (biometricAvailable) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ext.contentCard,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { saveWithBiometric = !saveWithBiometric }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = saveWithBiometric,
                                        onCheckedChange = { saveWithBiometric = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = ext.headerBackground,
                                            checkmarkColor = Color.White
                                        )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "以指紋安全記住此密碼（下次免重打）",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "透過 Android Keystore 硬體金鑰加密存於本機；換新手機仍請用此密碼還原",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "提示：於手機系統設定登錄指紋後，即可啟用指紋一鍵加解密備份。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ext.expense.copy(alpha = 0.08f)
                        ) {
                            Text(
                                text = "注意：本 App 不會上傳您的備份密碼。即使啟用指紋快捷記憶，換新手機或重灌時仍須輸入此組密碼，請務必妥善記住。",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.expense,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.expense.copy(alpha = 0.09f)
                    ) {
                        Text(
                            text = "安全提醒：未加密明文 JSON 包含完整帳戶餘額、所有交易紀錄、信用卡末四碼與股票持股；若存放於下載資料夾或雲端空間而遭外流，任何人皆可直接閱讀。建議優先使用「密碼加密」匯出。",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.expense,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        !useEncryption -> showPlaintextRiskConfirm = true
                        useQuickBiometric -> onExportWithSavedBiometric()
                        else -> onExportEncrypted(password, biometricAvailable && saveWithBiometric)
                    }
                },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!useEncryption) ext.expense else ext.headerBackground,
                    contentColor = Color.White
                )
            ) {
                Text(
                    when {
                        !useEncryption -> "下一步：確認明文匯出"
                        useQuickBiometric -> "指紋驗證並加密"
                        biometricAvailable && saveWithBiometric -> "綁定指紋並加密"
                        else -> "加密並選擇儲存位置"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )

    if (showPlaintextRiskConfirm) {
        AlertDialog(
            onDismissRequest = { showPlaintextRiskConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = ext.expense,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "確認以未加密明文匯出？",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Text(
                    text = "此 JSON 檔案不具任何密碼保護，任何可存取該檔案的 App 或雲端同步服務皆可直接檢視您的完整帳務、卡片末四碼與持股明細。\n\n確認了解風險並繼續匯出未加密檔案嗎？",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPlaintextRiskConfirm = false
                        onExportPlaintext()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.expense,
                        contentColor = Color.White
                    )
                ) {
                    Text("確認匯出明文 JSON")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPlaintextRiskConfirm = false
                        useEncryption = true
                    }
                ) {
                    Text("改用密碼加密")
                }
            }
        )
    }
}

@Composable
internal fun BackupDecryptPasswordDialog(
    canUseBiometricDecrypt: Boolean,
    errorMessage: String?,
    isDecrypting: Boolean,
    onDismiss: () -> Unit,
    onBiometricDecrypt: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isDecrypting) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = if (canUseBiometricDecrypt) Icons.Rounded.Fingerprint else Icons.Rounded.Lock,
                contentDescription = null,
                tint = ext.sageDark,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "解密完整備份檔",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (canUseBiometricDecrypt) {
                        "偵測到此備份檔已使用 AES-256-GCM 加密。您可直接以指紋一鍵解密，或手動輸入備份密碼。"
                    } else {
                        "偵測到此備份檔已使用 AES-256-GCM 加密，請輸入匯出時設定的密碼以解密並預覽內容。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (canUseBiometricDecrypt) {
                    OutlinedButton(
                        onClick = onBiometricDecrypt,
                        enabled = !isDecrypting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = ext.sageDark,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isDecrypting) "解密中…" else "使用指紋一鍵解密",
                            color = ext.sageDark,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = ext.subtleDivider)
                        Text(
                            text = "或手動輸入密碼",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = ext.subtleDivider)
                    }
                }

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("備份解密密碼") },
                    singleLine = true,
                    enabled = !isDecrypting,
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
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg ->
                        { Text(msg, color = ext.expense) }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(password) },
                enabled = password.isNotEmpty() && !isDecrypting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.headerBackground,
                    contentColor = Color.White
                )
            ) {
                Text(if (isDecrypting) "解密中…" else "解密並檢視備份")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDecrypting) {
                Text("取消")
            }
        }
    )
}

@Composable
internal fun LegalClausesDialog(
    title: String,
    sections: List<LegalClauseSection>,
    onDismiss: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                sections.forEach { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = ext.sageDark
                        )
                        section.bullets.forEach { bullet ->
                            Text(
                                text = "• $bullet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Text(
                    text = "條款版本：v${AppSecurityPreferences.CURRENT_TERMS_VERSION} · 最後更新日期：${LegalClauses.LAST_UPDATED}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.headerBackground,
                    contentColor = Color.White
                )
            ) {
                Text("我已瞭解")
            }
        }
    )
}
