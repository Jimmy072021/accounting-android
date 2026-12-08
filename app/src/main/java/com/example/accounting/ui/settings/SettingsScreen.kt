package com.example.accounting.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.backup.BackupCrypto
import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.remote.AppReleaseInfo
import com.example.accounting.data.remote.AppUpdateCheckResult
import com.example.accounting.data.remote.AppUpdateChecker
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.notification.AppUpdatePreferences
import com.example.accounting.notification.DailyReminderNotifier
import com.example.accounting.notification.DailyReminderPreferences
import com.example.accounting.notification.StockPnlNotifier
import com.example.accounting.notification.StockPnlReminderPreferences
import com.example.accounting.security.AppLockHelper
import com.example.accounting.security.BiometricBackupVault
import com.example.accounting.security.LegalClauses
import com.example.accounting.ui.theme.AccountingTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onShowMessage: (String) -> Unit,
    onOpenRecurring: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ext = AccountingTheme.extendedColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var deletingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var managingSubcategoriesCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var resetConfirmStep by remember { mutableIntStateOf(0) }
    var resetConfirmInput by remember { mutableStateOf("") }
    var showBackupExportOptionDialog by remember { mutableStateOf(false) }
    var biometricVaultAvailable by remember { mutableStateOf(BiometricBackupVault.canUseBiometricVault(context)) }
    var hasSavedBiometricPassword by remember { mutableStateOf(BiometricBackupVault.hasSavedPassword(context)) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedBackupRaw by remember { mutableStateOf<String?>(null) }
    var decryptErrorMessage by remember { mutableStateOf<String?>(null) }
    var isDecryptingBackup by remember { mutableStateOf(false) }
    var pendingRestoreBackup by remember { mutableStateOf<FullBackupSnapshot?>(null) }
    var activeLegalDialog by remember { mutableStateOf<String?>(null) }
    var reminderConfig by remember { mutableStateOf(DailyReminderPreferences.getConfig(context)) }
    var showReminderTimePicker by remember { mutableStateOf(false) }
    var stockPnlConfig by remember { mutableStateOf(StockPnlReminderPreferences.getConfig(context)) }
    var showStockPnlTimePicker by remember { mutableStateOf(false) }
    val installedVersionName = remember(context) { AppUpdateChecker.getInstalledVersionName(context) }
    var appUpdateConfig by remember { mutableStateOf(AppUpdatePreferences.getConfig(context)) }
    var isCheckingAppUpdate by remember { mutableStateOf(false) }
    var availableReleaseDialog by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var pendingNotificationPermissionTarget by remember { mutableStateOf<String?>(null) }

    val openTrustedUpdateUrl: (String) -> Unit = { url ->
        if (AppUpdateChecker.isTrustedDownloadUrl(url)) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }.onFailure {
                viewModel.notifyMessage("無法開啟瀏覽器下載連結，請稍後再試")
            }
        } else {
            viewModel.notifyMessage("更新連結驗證未通過，已取消開啟")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingNotificationPermissionTarget
        pendingNotificationPermissionTarget = null
        when (target) {
            "stock_pnl" -> {
                if (granted) {
                    val updated = stockPnlConfig.copy(enabled = true)
                    stockPnlConfig = updated
                    StockPnlReminderPreferences.saveConfig(context, updated)
                    viewModel.notifyMessage("已開啟每日 ${updated.formattedTime()} 股票損益通知")
                } else {
                    val updated = stockPnlConfig.copy(enabled = false)
                    stockPnlConfig = updated
                    StockPnlReminderPreferences.saveConfig(context, updated)
                    viewModel.notifyMessage("未授權通知權限，請於系統設定允許通知後再開啟")
                }
            }

            "app_update" -> {
                if (granted) {
                    AppUpdatePreferences.setEnabled(context, true)
                    appUpdateConfig = AppUpdatePreferences.getConfig(context)
                    viewModel.notifyMessage("已開啟新版本更新推播，發現新版時將自動通知")
                } else {
                    AppUpdatePreferences.setEnabled(context, false)
                    appUpdateConfig = AppUpdatePreferences.getConfig(context)
                    viewModel.notifyMessage("未授權通知權限，請於系統設定允許通知後再開啟")
                }
            }

            else -> {
                if (granted) {
                    val updated = reminderConfig.copy(enabled = true)
                    reminderConfig = updated
                    DailyReminderPreferences.saveConfig(context, updated)
                    viewModel.notifyMessage("已開啟每日 ${updated.formattedTime()} 記帳提醒")
                } else {
                    val updated = reminderConfig.copy(enabled = false)
                    reminderConfig = updated
                    DailyReminderPreferences.saveConfig(context, updated)
                    viewModel.notifyMessage("未授權通知權限，請於系統設定允許通知後再開啟")
                }
            }
        }
    }

    val exportFullBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val passwordToUse = pendingExportPassword
        pendingExportPassword = null
        if (uri != null) {
            scope.launch {
                runCatching {
                    val plainJson = viewModel.buildFullBackupJson()
                    val outputContent = if (passwordToUse != null) {
                        val pwdChars = passwordToUse.toCharArray()
                        try {
                            withContext(Dispatchers.Default) {
                                BackupCrypto.encrypt(plainJson, pwdChars).getOrThrow()
                            }
                        } finally {
                            pwdChars.fill('\u0000')
                        }
                    } else {
                        plainJson
                    }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(outputContent.toByteArray(Charsets.UTF_8))
                        } ?: error("無法開啟輸出檔案")
                    }
                }.onSuccess {
                    if (passwordToUse != null) {
                        viewModel.notifyMessage("已成功建立加密完整備份（AES-256-GCM）")
                    } else {
                        viewModel.notifyMessage("已成功建立完整備份（含帳戶、卡片、股票、分類與明細）")
                    }
                }.onFailure {
                    viewModel.notifyMessage("完整備份失敗：${it.message}")
                }
            }
        }
    }

    val importFullBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val raw = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            // 串流限制最多讀取 10 MB，避免誤選大型檔案造成記憶體溢位 (OOM)
                            val buffer = ByteArray(8 * 1024)
                            val out = ByteArrayOutputStream()
                            var totalRead = 0
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                totalRead += read
                                if (totalRead > FullBackupSerializer.MAX_BACKUP_BYTES) {
                                    error("所選檔案超過 10 MB 上限，請確認是否為本 App 的 JSON 備份檔")
                                }
                                out.write(buffer, 0, read)
                            }
                            out.toString(Charsets.UTF_8.name())
                        } ?: error("無法讀取所選檔案")
                    }
                    if (BackupCrypto.isEncryptedBackup(raw)) {
                        raw to null
                    } else {
                        null to viewModel.parseFullBackupJson(raw).getOrThrow()
                    }
                }.onSuccess { (encryptedRaw, snapshot) ->
                    if (encryptedRaw != null) {
                        biometricVaultAvailable = BiometricBackupVault.canUseBiometricVault(context)
                        hasSavedBiometricPassword = BiometricBackupVault.hasSavedPassword(context)
                        pendingEncryptedBackupRaw = encryptedRaw
                        decryptErrorMessage = null
                    } else if (snapshot != null) {
                        pendingRestoreBackup = snapshot
                    }
                }.onFailure {
                    viewModel.notifyMessage("讀取備份失敗：${it.message}")
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val csv = viewModel.buildExportCsv()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(csv.toByteArray(Charsets.UTF_8))
                        } ?: error("無法開啟輸出檔案")
                    }
                }.onSuccess {
                    viewModel.notifyMessage("已成功匯出完整 CSV 報表（含明細、帳戶、卡片、股票與分類）")
                }.onFailure {
                    viewModel.notifyMessage("匯出失敗：${it.message}")
                }
            }
        }
    }

    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let {
            onShowMessage(it)
            viewModel.clearFeedback()
        }
    }

    val currentCategories = when (uiState.selectedCategoryType) {
        CategoryType.EXPENSE -> uiState.expenseCategories
        CategoryType.INCOME -> uiState.incomeCategories
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 頂部莫蘭迪標題列
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                .background(ext.headerBackground)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Text(
                text = "設定",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "App 與小工具柔和配色、分類管理與資料備份",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.86f)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = 148.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 區塊 0：App 與桌面小工具同步配色選擇器
            item(key = "widget_theme_picker") {
                WidgetThemePickerCard(
                    selectedTheme = uiState.selectedTheme,
                    onSelectTheme = { theme -> viewModel.selectTheme(theme) }
                )
            }

            // 區塊 0.25：底部導覽列自動縮起設定
            item(key = "nav_bar_auto_hide") {
                NavBarAutoHideCard(
                    selectedOption = uiState.navBarAutoHideOption,
                    onSelectOption = viewModel::selectNavBarAutoHideOption
                )
            }

            // 區塊 0.5：固定開支與訂閱費管理入口
            item(key = "recurring_entry") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.contentCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onOpenRecurring)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(ext.sageLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EventRepeat,
                                contentDescription = "固定開支與訂閱費",
                                tint = ext.sageDark,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "固定開支與訂閱費",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "管理 Netflix、房租、月租費等每月自動扣款項目",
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
                }
            }

            // 區塊 0.75：每日記帳提醒設定
            item(key = "daily_reminder_card") {
                DailyReminderCard(
                    config = reminderConfig,
                    onToggle = { turnOn ->
                        if (turnOn) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !DailyReminderNotifier.hasNotificationPermission(context)
                            ) {
                                pendingNotificationPermissionTarget = "daily_reminder"
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else if (!DailyReminderNotifier.hasNotificationPermission(context)) {
                                viewModel.notifyMessage("系統通知已關閉，請先至手機設定開啟本 App 通知")
                            } else {
                                val updated = reminderConfig.copy(enabled = true)
                                reminderConfig = updated
                                DailyReminderPreferences.saveConfig(context, updated)
                                viewModel.notifyMessage("已開啟每日 ${updated.formattedTime()} 記帳提醒")
                            }
                        } else {
                            val updated = reminderConfig.copy(enabled = false)
                            reminderConfig = updated
                            DailyReminderPreferences.saveConfig(context, updated)
                            viewModel.notifyMessage("已關閉每日記帳提醒")
                        }
                    },
                    onPickTimeClick = { showReminderTimePicker = true },
                    onQuickSelectTime = { hour, minute ->
                        val updated = reminderConfig.copy(hour = hour, minute = minute)
                        reminderConfig = updated
                        DailyReminderPreferences.saveConfig(context, updated)
                        if (updated.enabled) {
                            viewModel.notifyMessage("已將提醒時間調整為每天 ${updated.formattedTime()}")
                        } else {
                            viewModel.notifyMessage("已設定時間為 ${updated.formattedTime()}（開啟開關後開始提醒）")
                        }
                    },
                    onSendTestNotification = {
                        val sent = DailyReminderNotifier.showReminderNotification(
                            context = context,
                            todayExpenseCount = 0,
                            todayExpenseAmount = 0L,
                            isTest = true
                        )
                        viewModel.notifyMessage(
                            if (sent) "已發送測試通知，請查看上方通知列" else "請先允許通知權限再測試"
                        )
                    }
                )
            }

            // 區塊 0.85：每日股票總損益推播（預設 13:30 台股收盤）
            item(key = "stock_pnl_reminder_card") {
                StockPnlReminderCard(
                    config = stockPnlConfig,
                    onToggle = { turnOn ->
                        if (turnOn) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !DailyReminderNotifier.hasNotificationPermission(context)
                            ) {
                                pendingNotificationPermissionTarget = "stock_pnl"
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else if (!DailyReminderNotifier.hasNotificationPermission(context)) {
                                viewModel.notifyMessage("系統通知已關閉，請先至手機設定開啟本 App 通知")
                            } else {
                                val updated = stockPnlConfig.copy(enabled = true)
                                stockPnlConfig = updated
                                StockPnlReminderPreferences.saveConfig(context, updated)
                                viewModel.notifyMessage("已開啟每日 ${updated.formattedTime()} 股票損益通知")
                            }
                        } else {
                            val updated = stockPnlConfig.copy(enabled = false)
                            stockPnlConfig = updated
                            StockPnlReminderPreferences.saveConfig(context, updated)
                            viewModel.notifyMessage("已關閉每日股票損益通知")
                        }
                    },
                    onPickTimeClick = { showStockPnlTimePicker = true },
                    onQuickSelectTime = { hour, minute ->
                        val updated = stockPnlConfig.copy(hour = hour, minute = minute)
                        stockPnlConfig = updated
                        StockPnlReminderPreferences.saveConfig(context, updated)
                        if (updated.enabled) {
                            viewModel.notifyMessage("已將股票損益通知調整為每天 ${updated.formattedTime()}")
                        } else {
                            viewModel.notifyMessage("已設定時間為 ${updated.formattedTime()}（開啟開關後開始推播）")
                        }
                    },
                    onSendTestNotification = {
                        scope.launch {
                            val summary = runCatching { viewModel.getStockPortfolioSummary() }.getOrNull()
                            if (summary == null) {
                                viewModel.notifyMessage("讀取股票持股失敗")
                                return@launch
                            }
                            val sent = StockPnlNotifier.showStockPnlNotification(
                                context = context,
                                summary = summary,
                                isTest = true
                            )
                            viewModel.notifyMessage(
                                if (sent) "已發送股票損益測試通知，請查看上方通知列" else "請先允許通知權限再測試"
                            )
                        }
                    }
                )
            }

            // 區塊 0.9：新版本更新推播（背景檢查 GitHub Releases，點擊通知直接下載新版 APK）
            item(key = "app_update_notification_card") {
                AppUpdateNotificationCard(
                    currentVersion = installedVersionName,
                    config = appUpdateConfig,
                    isChecking = isCheckingAppUpdate,
                    onToggle = { turnOn ->
                        if (turnOn) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !DailyReminderNotifier.hasNotificationPermission(context)
                            ) {
                                pendingNotificationPermissionTarget = "app_update"
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else if (!DailyReminderNotifier.hasNotificationPermission(context)) {
                                viewModel.notifyMessage("系統通知已關閉，請先至手機設定開啟本 App 通知")
                            } else {
                                AppUpdatePreferences.setEnabled(context, true)
                                appUpdateConfig = AppUpdatePreferences.getConfig(context)
                                viewModel.notifyMessage("已開啟新版本更新推播，發現新版時將自動通知")
                            }
                        } else {
                            AppUpdatePreferences.setEnabled(context, false)
                            appUpdateConfig = AppUpdatePreferences.getConfig(context)
                            viewModel.notifyMessage("已關閉新版本更新推播")
                        }
                    },
                    onCheckNow = {
                        if (isCheckingAppUpdate) return@AppUpdateNotificationCard
                        isCheckingAppUpdate = true
                        scope.launch {
                            val result = AppUpdateChecker.checkForUpdate(context)
                            isCheckingAppUpdate = false
                            appUpdateConfig = AppUpdatePreferences.getConfig(context)
                            result.onSuccess { checkResult ->
                                when (checkResult) {
                                    is AppUpdateCheckResult.UpdateAvailable -> {
                                        availableReleaseDialog = checkResult.release
                                    }
                                    is AppUpdateCheckResult.UpToDate -> {
                                        viewModel.notifyMessage("目前已是最新版本（v${checkResult.currentVersion}）")
                                    }
                                }
                            }.onFailure { err ->
                                viewModel.notifyMessage(err.message ?: "檢查更新失敗，請確認網路連線")
                            }
                        }
                    },
                    onDownloadKnownUpdate = openTrustedUpdateUrl
                )
            }

            // 區塊 1：收支分類管理
            item(key = "category_management") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.contentCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "收支分類管理",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ext.headerBackground)
                                    .clickable { showAddCategoryDialog = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "新增分類",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "新增分類",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CategoryType.entries.forEach { catType ->
                                val isSelected = uiState.selectedCategoryType == catType
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) ext.headerBackground else Color.Transparent)
                                        .clickable { viewModel.selectCategoryType(catType) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${catType.displayName}分類",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        currentCategories.forEachIndexed { index, category ->
                            CategoryRow(
                                category = category,
                                subcategories = uiState.subcategoriesByCategory[category.id].orEmpty(),
                                onManageSubcategories = { managingSubcategoriesCategory = category },
                                onEdit = { editingCategory = category },
                                onDelete = { deletingCategory = category }
                            )
                            if (index < currentCategories.lastIndex) {
                                HorizontalDivider(
                                    color = ext.subtleDivider,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 區塊 2：資料備份、匯出與重置
            item(key = "data_management") {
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

                        // 完整備份 (JSON — 支援明文、AES-256-GCM 密碼加密與指紋快捷記憶)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    biometricVaultAvailable = BiometricBackupVault.canUseBiometricVault(context)
                                    hasSavedBiometricPassword = BiometricBackupVault.hasSavedPassword(context)
                                    showBackupExportOptionDialog = true
                                }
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

                        // 從完整備份還原 (JSON — 自動偵測加密或明文格式)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    importFullBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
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
                                    text = "選取明文或密碼加密備份檔，自動偵測格式並一鍵還原完整帳本",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(vertical = 4.dp))

                        // 匯出 CSV 報表
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                                    exportCsvLauncher.launch("accounting_$stamp.csv")
                                }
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

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    resetConfirmInput = ""
                                    resetConfirmStep = 1
                                }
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

            // 區塊 3：隱私、安全與免責條款
            item(key = "security_and_legal") {
                SecurityAndLegalCard(
                    appLockEnabled = uiState.appLockEnabled,
                    onToggleAppLock = { turnOn ->
                        val activity = AppLockHelper.findFragmentActivity(context)
                        if (activity == null) {
                            viewModel.notifyMessage("目前畫面無法啟動生物辨識驗證，請重新開啟 App 再試")
                        } else if (!AppLockHelper.canAuthenticate(context)) {
                            viewModel.notifyMessage("請先於手機系統設定指紋、臉部辨識或螢幕鎖定密碼後再開啟")
                        } else {
                            AppLockHelper.authenticate(
                                activity = activity,
                                title = if (turnOn) "開啟 App 生物辨識鎖" else "關閉 App 生物辨識鎖",
                                subtitle = if (turnOn) {
                                    "驗證身分後將啟用啟動與背景重鎖保護"
                                } else {
                                    "請先驗證身分以確認關閉保護鎖"
                                },
                                onSuccess = { viewModel.setAppLockEnabled(turnOn) },
                                onError = { err -> viewModel.notifyMessage("驗證失敗：$err") }
                            )
                        }
                    },
                    screenPrivacyEnabled = uiState.screenPrivacyEnabled,
                    onToggleScreenPrivacy = viewModel::setScreenPrivacyEnabled,
                    onOpenPrivacyPolicy = { activeLegalDialog = "privacy" },
                    onOpenDisclaimer = { activeLegalDialog = "disclaimer" }
                )
            }
        }
    }

    if (showBackupExportOptionDialog) {
        BackupExportOptionDialog(
            biometricAvailable = biometricVaultAvailable,
            hasSavedBiometricPassword = hasSavedBiometricPassword,
            onDismiss = { showBackupExportOptionDialog = false },
            onExportPlaintext = {
                showBackupExportOptionDialog = false
                pendingExportPassword = null
                val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                exportFullBackupLauncher.launch("accounting_full_backup_$stamp.json")
            },
            onExportWithSavedBiometric = {
                val activity = AppLockHelper.findFragmentActivity(context)
                if (activity == null) {
                    viewModel.notifyMessage("無法取得驗證畫面，請改用手動輸入密碼")
                    return@BackupExportOptionDialog
                }
                BiometricBackupVault.unlockPasswordWithBiometric(
                    activity = activity,
                    title = "指紋加密備份",
                    subtitle = "請驗證指紋，以沿用本機安全備份密碼加密匯出",
                    onSuccess = { unlockedPassword ->
                        showBackupExportOptionDialog = false
                        pendingExportPassword = unlockedPassword
                        val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                        exportFullBackupLauncher.launch("accounting_full_backup_encrypted_$stamp.json")
                    },
                    onInvalidated = { msg ->
                        hasSavedBiometricPassword = false
                        viewModel.notifyMessage(msg)
                    },
                    onError = { err ->
                        viewModel.notifyMessage("指紋驗證失敗：$err")
                    }
                )
            },
            onClearSavedBiometric = {
                BiometricBackupVault.clearSavedPassword(context)
                hasSavedBiometricPassword = false
                viewModel.notifyMessage("已清除本機指紋備份密碼記憶（既有加密檔仍可用原密碼還原）")
            },
            onExportEncrypted = { pwd, saveWithBiometric ->
                val launchEncryptedExport = {
                    showBackupExportOptionDialog = false
                    pendingExportPassword = pwd
                    val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                    exportFullBackupLauncher.launch("accounting_full_backup_encrypted_$stamp.json")
                }
                if (saveWithBiometric && biometricVaultAvailable) {
                    val activity = AppLockHelper.findFragmentActivity(context)
                    if (activity == null) {
                        viewModel.notifyMessage("無法取得驗證畫面，已改直接匯出加密備份")
                        launchEncryptedExport()
                    } else {
                        BiometricBackupVault.savePasswordWithBiometric(
                            activity = activity,
                            password = pwd,
                            onSuccess = {
                                hasSavedBiometricPassword = true
                                launchEncryptedExport()
                            },
                            onError = { err ->
                                viewModel.notifyMessage("指紋綁定失敗：$err")
                            }
                        )
                    }
                } else {
                    launchEncryptedExport()
                }
            }
        )
    }

    pendingEncryptedBackupRaw?.let { encryptedRaw ->
        fun decryptBackupWithPassword(password: String) {
            isDecryptingBackup = true
            decryptErrorMessage = null
            scope.launch {
                val pwdChars = password.toCharArray()
                val result = runCatching {
                    val plainJson = withContext(Dispatchers.Default) {
                        BackupCrypto.decrypt(encryptedRaw, pwdChars).getOrThrow()
                    }
                    viewModel.parseFullBackupJson(plainJson).getOrThrow()
                }
                pwdChars.fill('\u0000')
                isDecryptingBackup = false
                result.onSuccess { snapshot ->
                    pendingEncryptedBackupRaw = null
                    decryptErrorMessage = null
                    pendingRestoreBackup = snapshot
                }.onFailure { err ->
                    decryptErrorMessage = err.message ?: "解密失敗，請重新確認密碼"
                }
            }
        }

        BackupDecryptPasswordDialog(
            canUseBiometricDecrypt = biometricVaultAvailable && hasSavedBiometricPassword,
            errorMessage = decryptErrorMessage,
            isDecrypting = isDecryptingBackup,
            onDismiss = {
                pendingEncryptedBackupRaw = null
                decryptErrorMessage = null
            },
            onBiometricDecrypt = {
                val activity = AppLockHelper.findFragmentActivity(context)
                if (activity == null) {
                    decryptErrorMessage = "無法取得驗證畫面，請改用手動輸入密碼"
                    return@BackupDecryptPasswordDialog
                }
                BiometricBackupVault.unlockPasswordWithBiometric(
                    activity = activity,
                    title = "指紋解密完整備份",
                    subtitle = "請驗證指紋以自動帶出備份密碼並解密還原",
                    onSuccess = { unlockedPassword ->
                        decryptBackupWithPassword(unlockedPassword)
                    },
                    onInvalidated = { msg ->
                        hasSavedBiometricPassword = false
                        decryptErrorMessage = msg
                    },
                    onError = { err ->
                        decryptErrorMessage = err
                    }
                )
            },
            onConfirm = { password -> decryptBackupWithPassword(password) }
        )
    }

    if (showAddCategoryDialog) {
        CategoryEditorDialog(
            type = uiState.selectedCategoryType,
            initialCategory = null,
            onDismiss = { showAddCategoryDialog = false },
            onConfirm = { name, iconKey, colorHex ->
                viewModel.addCategory(name, uiState.selectedCategoryType, iconKey, colorHex)
                showAddCategoryDialog = false
            }
        )
    }

    editingCategory?.let { cat ->
        CategoryEditorDialog(
            type = cat.type,
            initialCategory = cat,
            onDismiss = { editingCategory = null },
            onConfirm = { name, iconKey, colorHex ->
                viewModel.updateCategory(cat.copy(name = name, iconKey = iconKey, colorHex = colorHex))
                editingCategory = null
            }
        )
    }

    deletingCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text("刪除分類「${cat.name}」？") },
            text = { Text("原屬於此分類的交易紀錄將會自動歸入「其他」分類，不會遺失帳務資料。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCategory(cat)
                        deletingCategory = null
                    }
                ) {
                    Text("確定刪除", color = ext.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCategory = null }) {
                    Text("取消")
                }
            }
        )
    }

    managingSubcategoriesCategory?.let { cat ->
        val subs = uiState.subcategoriesByCategory[cat.id].orEmpty()
        SubcategoryManagerDialog(
            category = cat,
            subcategories = subs,
            onDismiss = { managingSubcategoriesCategory = null },
            onAdd = { subName -> viewModel.addSubcategory(cat.id, subName) },
            onDelete = { sub -> viewModel.deleteSubcategory(sub) }
        )
    }

    if (showReminderTimePicker) {
        MorandiTimePickerDialog(
            initialHour = reminderConfig.hour,
            initialMinute = reminderConfig.minute,
            onDismiss = { showReminderTimePicker = false },
            onConfirm = { hour, minute ->
                showReminderTimePicker = false
                val updated = reminderConfig.copy(hour = hour, minute = minute)
                reminderConfig = updated
                DailyReminderPreferences.saveConfig(context, updated)
                if (updated.enabled) {
                    viewModel.notifyMessage("已更新每日提醒時間為 ${updated.formattedTime()}")
                } else {
                    viewModel.notifyMessage("已設定提醒時間為 ${updated.formattedTime()}")
                }
            }
        )
    }

    if (showStockPnlTimePicker) {
        MorandiTimePickerDialog(
            initialHour = stockPnlConfig.hour,
            initialMinute = stockPnlConfig.minute,
            onDismiss = { showStockPnlTimePicker = false },
            onConfirm = { hour, minute ->
                showStockPnlTimePicker = false
                val updated = stockPnlConfig.copy(hour = hour, minute = minute)
                stockPnlConfig = updated
                StockPnlReminderPreferences.saveConfig(context, updated)
                if (updated.enabled) {
                    viewModel.notifyMessage("已更新每日股票損益通知時間為 ${updated.formattedTime()}")
                } else {
                    viewModel.notifyMessage("已設定股票損益通知時間為 ${updated.formattedTime()}")
                }
            }
        )
    }

    pendingRestoreBackup?.let { snapshot ->
        val exportedTimeLabel = remember(snapshot.exportedAt) {
            DateAndCurrencyUtils.formatCsvDateTime(snapshot.exportedAt)
        }
        AlertDialog(
            onDismissRequest = { pendingRestoreBackup = null },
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
                        text = "還原後會以備份檔內容覆蓋目前的帳本資料，請確認後再執行。",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.expense
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.restoreFullBackup(snapshot)
                        pendingRestoreBackup = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.headerBackground,
                        contentColor = Color.White
                    )
                ) {
                    Text("確認還原")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreBackup = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (resetConfirmStep == 1) {
        AlertDialog(
            onDismissRequest = {
                resetConfirmStep = 0
                resetConfirmInput = ""
            },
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
                TextButton(
                    onClick = {
                        resetConfirmInput = ""
                        resetConfirmStep = 2
                    }
                ) {
                    Text(
                        text = "繼續下一步",
                        color = ext.expense,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        resetConfirmStep = 0
                        resetConfirmInput = ""
                    }
                ) {
                    Text("取消")
                }
            }
        )
    } else if (resetConfirmStep == 2) {
        val isPhraseMatched = resetConfirmInput.trim() == "清空"
        AlertDialog(
            onDismissRequest = {
                resetConfirmStep = 0
                resetConfirmInput = ""
            },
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
                        value = resetConfirmInput,
                        onValueChange = { resetConfirmInput = it },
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
                    onClick = {
                        viewModel.resetAllData()
                        resetConfirmStep = 0
                        resetConfirmInput = ""
                    },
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
                TextButton(
                    onClick = {
                        resetConfirmStep = 0
                        resetConfirmInput = ""
                    }
                ) {
                    Text("取消")
                }
            }
        )
    }

    availableReleaseDialog?.let { release ->
        AlertDialog(
            onDismissRequest = { availableReleaseDialog = null },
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
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetUrl = release.preferredDownloadUrl
                        availableReleaseDialog = null
                        openTrustedUpdateUrl(targetUrl)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
                ) {
                    Text("立即下載 APK", color = Color.White)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (release.htmlUrl != release.preferredDownloadUrl) {
                        TextButton(
                            onClick = {
                                val notesUrl = release.htmlUrl
                                availableReleaseDialog = null
                                openTrustedUpdateUrl(notesUrl)
                            }
                        ) {
                            Text("查看更新頁", color = ext.sageDark)
                        }
                    }
                    TextButton(onClick = { availableReleaseDialog = null }) {
                        Text("稍後")
                    }
                }
            }
        )
    }

    if (activeLegalDialog == "privacy") {
        LegalClausesDialog(
            title = "隱私權與本機資料安全政策",
            sections = LegalClauses.privacyAndSecuritySections,
            onDismiss = { activeLegalDialog = null }
        )
    } else if (activeLegalDialog == "disclaimer") {
        LegalClausesDialog(
            title = "投資、回饋與免責條款",
            sections = LegalClauses.financialDisclaimerSections,
            onDismiss = { activeLegalDialog = null }
        )
    }
}
