package com.example.accounting.ui.settings

import android.Manifest
import android.content.Context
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.R
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.remote.AppReleaseInfo
import com.example.accounting.data.remote.AppUpdateCheckResult
import com.example.accounting.data.remote.AppUpdateChecker
import com.example.accounting.domain.util.runCatchingCancellable
import com.example.accounting.notification.AppUpdatePreferences
import com.example.accounting.notification.DailyReminderNotifier
import com.example.accounting.notification.DailyReminderPreferences
import com.example.accounting.notification.StockPnlNotifier
import com.example.accounting.notification.StockPnlReminderPreferences
import com.example.accounting.security.AppLockHelper
import com.example.accounting.security.BiometricBackupVault
import com.example.accounting.security.LegalClauses
import com.example.accounting.ui.theme.AccountingTheme
import kotlinx.coroutines.launch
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
    val backupState by viewModel.backupTransferState.collectAsStateWithLifecycle()
    val preRestoreSnapshots by viewModel.preRestoreSnapshots.collectAsStateWithLifecycle()
    val autoBackupState by viewModel.autoBackupUiState.collectAsStateWithLifecycle()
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
    var showPreRestoreSnapshotsDialog by remember { mutableStateOf(false) }
    var showAutoBackupPasswordDialog by remember { mutableStateOf(false) }
    var pendingEnableAutoBackupAfterSetup by rememberSaveable { mutableStateOf(false) }
    var biometricVaultAvailable by remember { mutableStateOf(BiometricBackupVault.canUseBiometricVault(context)) }
    var hasSavedBiometricPassword by remember { mutableStateOf(BiometricBackupVault.hasSavedPassword(context)) }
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
            runCatchingCancellable {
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
        viewModel.exportFullBackupToUri(context.contentResolver, uri)
    }

    val importFullBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            biometricVaultAvailable = BiometricBackupVault.canUseBiometricVault(context)
            hasSavedBiometricPassword = BiometricBackupVault.hasSavedPassword(context)
        }
        viewModel.importFullBackupFromUri(context.contentResolver, uri)
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        viewModel.exportCsvToUri(context.contentResolver, uri)
    }

    val autoBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = PersistableOpenDocumentTreeContract()
    ) { treeUri ->
        val shouldAutoEnable = pendingEnableAutoBackupAfterSetup
        val saved = viewModel.onAutoBackupFolderSelected(
            treeUri = treeUri,
            autoEnableIfReady = shouldAutoEnable
        )
        if (!saved) {
            pendingEnableAutoBackupAfterSetup = false
        } else if (shouldAutoEnable && !viewModel.autoBackupUiState.value.hasPassword) {
            showAutoBackupPasswordDialog = true
        } else {
            pendingEnableAutoBackupAfterSetup = false
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshAutoBackupState()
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
                text = stringResource(R.string.header_settings),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.header_settings_subtitle),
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

            // 區塊 0.15：A9 深色／淺色外觀模式
            item(key = "appearance_mode_card") {
                AppearanceModeCard(
                    selectedMode = uiState.darkThemeMode,
                    onSelectMode = viewModel::selectDarkThemeMode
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
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(role = Role.Button, onClick = onOpenRecurring)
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
                            val summary = runCatchingCancellable { viewModel.getStockPortfolioSummary() }.getOrNull()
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
                    onDownloadKnownUpdate = { targetUrl ->
                        val releaseUrl = appUpdateConfig.latestKnownReleaseUrl
                            .takeIf { it.isNotBlank() } ?: AppUpdateChecker.DEFAULT_RELEASES_PAGE_URL
                        availableReleaseDialog = AppReleaseInfo(
                            tagName = "v${appUpdateConfig.latestKnownVersion}",
                            versionName = appUpdateConfig.latestKnownVersion,
                            releaseName = "v${appUpdateConfig.latestKnownVersion}",
                            releaseNotesSummary = appUpdateConfig.latestKnownNotes.ifBlank {
                                "點此下載最新正式版安裝檔（APK）。"
                            },
                            htmlUrl = releaseUrl,
                            apkDownloadUrl = targetUrl.takeIf { it != releaseUrl },
                            apkAssetName = appUpdateConfig.latestKnownAssetName.ifBlank { null },
                            apkSha256 = appUpdateConfig.latestKnownApkSha256.ifBlank { null },
                            checksumAssetUrl = appUpdateConfig.latestKnownChecksumUrl.ifBlank { null }
                        )
                    }
                )
            }

            // 區塊 0.95：實驗性測試功能（股票截圖自動辨識）
            item(key = "stock_ocr_beta_card") {
                StockOcrBetaFeatureCard(
                    enabled = uiState.stockOcrBetaEnabled,
                    onToggle = viewModel::setStockOcrBetaEnabled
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
                SettingsDataManagementCard(
                    preRestoreSnapshotCount = preRestoreSnapshots.size,
                    onExportFullBackup = {
                        biometricVaultAvailable = BiometricBackupVault.canUseBiometricVault(context)
                        hasSavedBiometricPassword = BiometricBackupVault.hasSavedPassword(context)
                        showBackupExportOptionDialog = true
                    },
                    onImportFullBackup = {
                        viewModel.markExternalPickerLaunched()
                        importFullBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onOpenPreRestoreSnapshots = {
                        viewModel.refreshPreRestoreSnapshots()
                        showPreRestoreSnapshotsDialog = true
                    },
                    onExportCsv = {
                        viewModel.markExternalPickerLaunched()
                        val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                        exportCsvLauncher.launch("accounting_$stamp.csv")
                    },
                    onRequestResetAll = {
                        resetConfirmInput = ""
                        resetConfirmStep = 1
                    }
                )
            }

            // 區塊 2.5：方案一 — SAF 指定資料夾自動加密備份
            item(key = "auto_backup_settings") {
                AutoBackupSettingsCard(
                    state = autoBackupState,
                    onToggleEnabled = { turnOn ->
                        if (!turnOn) {
                            pendingEnableAutoBackupAfterSetup = false
                            viewModel.setAutoBackupEnabled(false)
                        } else if (!autoBackupState.config.hasFolder || !autoBackupState.hasValidFolderPermission) {
                            pendingEnableAutoBackupAfterSetup = true
                            viewModel.markExternalPickerLaunched()
                            autoBackupFolderLauncher.launch(null)
                        } else if (!autoBackupState.hasPassword) {
                            pendingEnableAutoBackupAfterSetup = true
                            showAutoBackupPasswordDialog = true
                        } else {
                            viewModel.setAutoBackupEnabled(true)
                        }
                    },
                    onPickFolder = {
                        pendingEnableAutoBackupAfterSetup = false
                        viewModel.markExternalPickerLaunched()
                        autoBackupFolderLauncher.launch(null)
                    },
                    onConfigurePassword = {
                        pendingEnableAutoBackupAfterSetup = false
                        showAutoBackupPasswordDialog = true
                    },
                    onSelectFrequency = viewModel::setAutoBackupFrequency,
                    onSelectRetention = viewModel::setAutoBackupRetention,
                    onRunBackupNow = viewModel::runAutoBackupNow
                )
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
                            viewModel.notifyMessage(
                                if (uiState.appLockAllowWeakBiometricEnabled) {
                                    "請先於手機系統設定指紋、臉部辨識或螢幕鎖定密碼後再開啟"
                                } else {
                                    "請先於手機系統設定強生物辨識（如指紋）或螢幕鎖定密碼後再開啟"
                                }
                            )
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
                    appLockAllowWeakBiometricEnabled = uiState.appLockAllowWeakBiometricEnabled,
                    onToggleAppLockAllowWeakBiometric = viewModel::setAppLockAllowWeakBiometricEnabled,
                    screenPrivacyEnabled = uiState.screenPrivacyEnabled,
                    onToggleScreenPrivacy = viewModel::setScreenPrivacyEnabled,
                    widgetHideAmountsEnabled = uiState.widgetHideAmountsEnabled,
                    onToggleWidgetHideAmounts = viewModel::setWidgetHideAmountsEnabled,
                    backgroundSyncEnabled = uiState.backgroundSyncEnabled,
                    onToggleBackgroundSync = viewModel::setBackgroundSyncEnabled,
                    onOpenPrivacyPolicy = { activeLegalDialog = "privacy" },
                    onOpenDisclaimer = { activeLegalDialog = "disclaimer" },
                    onOpenOpenSourceLicense = { activeLegalDialog = "license" }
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
                viewModel.prepareBackupExport(password = null)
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
                        viewModel.prepareBackupExport(password = unlockedPassword)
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
                    viewModel.prepareBackupExport(password = pwd)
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

    if (backupState.pendingEncryptedBackupRaw != null) {
        BackupDecryptPasswordDialog(
            canUseBiometricDecrypt = biometricVaultAvailable && hasSavedBiometricPassword,
            errorMessage = backupState.decryptErrorMessage,
            isDecrypting = backupState.isDecryptingBackup,
            onDismiss = { viewModel.dismissDecryptDialog() },
            onBiometricDecrypt = {
                val activity = AppLockHelper.findFragmentActivity(context)
                if (activity == null) {
                    viewModel.setDecryptError("無法取得驗證畫面，請改用手動輸入密碼")
                    return@BackupDecryptPasswordDialog
                }
                BiometricBackupVault.unlockPasswordWithBiometric(
                    activity = activity,
                    title = "指紋解密完整備份",
                    subtitle = "請驗證指紋以自動帶出備份密碼並解密還原",
                    onSuccess = { unlockedPassword ->
                        viewModel.decryptPendingBackup(unlockedPassword)
                    },
                    onInvalidated = { msg ->
                        hasSavedBiometricPassword = false
                        viewModel.setDecryptError(msg)
                    },
                    onError = { err ->
                        viewModel.setDecryptError(err)
                    }
                )
            },
            onConfirm = { password -> viewModel.decryptPendingBackup(password) }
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

    if (showPreRestoreSnapshotsDialog) {
        PreRestoreSnapshotsDialog(
            snapshots = preRestoreSnapshots,
            onSelectRestore = { info ->
                showPreRestoreSnapshotsDialog = false
                viewModel.previewPreRestoreSnapshot(info.fileName)
            },
            onDeleteSnapshot = { info ->
                viewModel.deletePreRestoreSnapshot(info.fileName)
            },
            onDismiss = { showPreRestoreSnapshotsDialog = false }
        )
    }

    if (showAutoBackupPasswordDialog) {
        AutoBackupPasswordDialog(
            hasExistingPassword = autoBackupState.hasPassword,
            onDismiss = {
                showAutoBackupPasswordDialog = false
                pendingEnableAutoBackupAfterSetup = false
            },
            onSavePassword = { pwd ->
                val saved = viewModel.saveAutoBackupPassword(
                    password = pwd,
                    autoEnableIfReady = pendingEnableAutoBackupAfterSetup
                )
                if (saved) {
                    showAutoBackupPasswordDialog = false
                    pendingEnableAutoBackupAfterSetup = false
                }
            },
            onClearPassword = {
                viewModel.clearAutoBackupPasswordAndDisable()
                showAutoBackupPasswordDialog = false
                pendingEnableAutoBackupAfterSetup = false
            }
        )
    }

    backupState.pendingRestoreBackup?.let { snapshot ->
        ConfirmRestoreBackupDialog(
            snapshot = snapshot,
            onDismiss = { viewModel.dismissRestoreDialog() },
            onConfirmRestore = { viewModel.restoreFullBackup(snapshot) }
        )
    }

    if (resetConfirmStep in 1..2) {
        ResetAllDataStepDialogs(
            step = resetConfirmStep,
            confirmInput = resetConfirmInput,
            onConfirmInputChange = { resetConfirmInput = it },
            onAdvanceToStep2 = {
                resetConfirmInput = ""
                resetConfirmStep = 2
            },
            onConfirmReset = {
                viewModel.resetAllData()
                resetConfirmStep = 0
                resetConfirmInput = ""
            },
            onDismiss = {
                resetConfirmStep = 0
                resetConfirmInput = ""
            }
        )
    }

    availableReleaseDialog?.let { release ->
        AvailableReleaseUpdateDialog(
            installedVersionName = installedVersionName,
            release = release,
            onDownloadApk = { targetUrl ->
                availableReleaseDialog = null
                openTrustedUpdateUrl(targetUrl)
            },
            onOpenReleaseNotes = { notesUrl ->
                availableReleaseDialog = null
                openTrustedUpdateUrl(notesUrl)
            },
            onOpenChecksumFile = { checksumUrl ->
                openTrustedUpdateUrl(checksumUrl)
            },
            onDismiss = { availableReleaseDialog = null }
        )
    }

    when (activeLegalDialog) {
        "privacy" -> LegalClausesDialog(
            title = "隱私權與本機資料安全政策",
            sections = LegalClauses.privacyAndSecuritySections,
            onDismiss = { activeLegalDialog = null }
        )
        "disclaimer" -> LegalClausesDialog(
            title = "投資、回饋與免責條款",
            sections = LegalClauses.financialDisclaimerSections,
            onDismiss = { activeLegalDialog = null }
        )
        "license" -> LegalClausesDialog(
            title = "開源授權與第三方元件（GNU GPL v3.0）",
            sections = LegalClauses.openSourceLicenseSections,
            onDismiss = { activeLegalDialog = null }
        )
    }
}

/**
 * 明確加上讀寫、持久化與前綴授權旗標之 SAF 資料夾選擇 Contract，
 * 避免部分 OEM 檔案選擇器或雲端 Provider 未附帶持久化權限而導致 takePersistableUriPermission 失敗。
 */
private class PersistableOpenDocumentTreeContract : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        return super.createIntent(context, input).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
        }
    }
}
