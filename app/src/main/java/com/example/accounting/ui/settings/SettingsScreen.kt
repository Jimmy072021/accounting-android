package com.example.accounting.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.notification.DailyReminderConfig
import com.example.accounting.notification.DailyReminderNotifier
import com.example.accounting.notification.DailyReminderPreferences
import com.example.accounting.notification.StockPnlNotifier
import com.example.accounting.notification.StockPnlReminderConfig
import com.example.accounting.notification.StockPnlReminderPreferences
import com.example.accounting.security.LegalClauseSection
import com.example.accounting.security.LegalClauses
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry
import com.example.accounting.ui.theme.MorandiColorHexOptions
import com.example.accounting.widget.WidgetTheme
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
    var pendingRestoreBackup by remember { mutableStateOf<FullBackupSnapshot?>(null) }
    var activeLegalDialog by remember { mutableStateOf<String?>(null) }
    var reminderConfig by remember { mutableStateOf(DailyReminderPreferences.getConfig(context)) }
    var showReminderTimePicker by remember { mutableStateOf(false) }
    var stockPnlConfig by remember { mutableStateOf(StockPnlReminderPreferences.getConfig(context)) }
    var showStockPnlTimePicker by remember { mutableStateOf(false) }
    var pendingNotificationPermissionTarget by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingNotificationPermissionTarget
        pendingNotificationPermissionTarget = null
        if (target == "stock_pnl") {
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
        } else {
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

    val exportFullBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.buildFullBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("無法開啟輸出檔案")
                    }
                }.onSuccess {
                    viewModel.notifyMessage("已成功建立完整備份（含帳戶、卡片、股票、分類與明細）")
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
                    viewModel.parseFullBackupJson(raw).getOrThrow()
                }.onSuccess { snapshot ->
                    pendingRestoreBackup = snapshot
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

                        // 完整備份 (JSON)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                                    exportFullBackupLauncher.launch("accounting_full_backup_$stamp.json")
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
                                    text = "一次備份銀行帳戶、股票、卡片、大/小分類、固定開支與所有明細（可存至 Google 雲端硬碟）",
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
                                    text = "選取手機或 Google 雲端硬碟中的備份檔，一鍵還原完整帳本",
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
                    screenPrivacyEnabled = uiState.screenPrivacyEnabled,
                    onToggleScreenPrivacy = viewModel::setScreenPrivacyEnabled,
                    onOpenPrivacyPolicy = { activeLegalDialog = "privacy" },
                    onOpenDisclaimer = { activeLegalDialog = "disclaimer" }
                )
            }
        }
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

@Composable
private fun SecurityAndLegalCard(
    screenPrivacyEnabled: Boolean,
    onToggleScreenPrivacy: (Boolean) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenDisclaimer: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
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
                        .background(ext.headerBackground.copy(alpha = 0.18f)),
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

            // 隱私權與本機資料安全政策
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenPrivacyPolicy)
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
                        text = "純本機儲存、網路連線範圍、權限說明與備份檔安全須知",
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
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenDisclaimer)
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

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "條款版本 v${com.example.accounting.security.AppSecurityPreferences.CURRENT_TERMS_VERSION} · 更新日期：${LegalClauses.LAST_UPDATED} · 記帳資料僅存於本機 · 本 App 圖示由 Gemini 生成",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun LegalClausesDialog(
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
                    text = "條款版本：v${com.example.accounting.security.AppSecurityPreferences.CURRENT_TERMS_VERSION} · 最後更新日期：${LegalClauses.LAST_UPDATED}",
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

@Composable
private fun CategoryRow(
    category: CategoryEntity,
    subcategories: List<SubcategoryEntity>,
    onManageSubcategories: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val catColor = Color(category.colorHex)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(catColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = IconRegistry.resolve(category.iconKey),
                contentDescription = category.name,
                tint = catColor,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (category.isLivingAllowance) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ext.sageLight)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "生活費專屬",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.sageDark
                        )
                    }
                } else if (category.isDefault) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "預設",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (subcategories.isNotEmpty()) {
                val preview = subcategories.take(4).joinToString("、") { it.name } +
                    if (subcategories.size > 4) " 等${subcategories.size}項" else ""
                Text(
                    text = preview,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(ext.sageLight)
                .clickable(onClick = onManageSubcategories)
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (subcategories.isEmpty()) "+小分類" else "小分類(${subcategories.size})",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = ext.sageDark
            )
        }

        Spacer(modifier = Modifier.width(2.dp))

        IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "編輯分類",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        if (!category.isDefault) {
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "刪除分類",
                    tint = ext.expense,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubcategoryManagerDialog(
    category: CategoryEntity,
    subcategories: List<SubcategoryEntity>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onDelete: (SubcategoryEntity) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val catColor = Color(category.colorHex)
    var newName by remember(category.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("「${category.name}」小分類管理") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (subcategories.isEmpty()) {
                    Text(
                        text = "尚未建立小分類，新增後即可在記帳與圖表分析中使用。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        subcategories.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(catColor.copy(alpha = 0.14f))
                                    .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = sub.name,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "刪除${sub.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .clickable { onDelete(sub) }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(16) },
                        label = { Text("新增小分類") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.headerBackground
                        )
                    )
                    Button(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            onAdd(newName.trim())
                            newName = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("新增", color = Color.White)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成")
            }
        }
    )
}

@Composable
private fun CategoryEditorDialog(
    type: CategoryType,
    initialCategory: CategoryEntity?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Long) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    var name by remember(initialCategory?.id) { mutableStateOf(initialCategory?.name.orEmpty()) }
    var iconKey by remember(initialCategory?.id) {
        mutableStateOf(initialCategory?.iconKey ?: IconRegistry.categoryIconOptions.first().key)
    }
    var colorHex by remember(initialCategory?.id) {
        mutableLongStateOf(initialCategory?.colorHex ?: MorandiColorHexOptions.first())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialCategory == null) "新增${type.displayName}分類" else "編輯${type.displayName}分類"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("分類名稱") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ext.headerBackground
                    )
                )

                Text("圖示", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconRegistry.categoryIconOptions.forEach { opt ->
                        val selected = opt.key == iconKey
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (selected) Color(colorHex) else ext.contentCard)
                                .clickable { iconKey = opt.key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = opt.label,
                                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Text("代表色", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MorandiColorHexOptions.forEach { hex ->
                        val selected = hex == colorHex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (selected) Modifier.border(2.5.dp, ext.sageDark, CircleShape) else Modifier
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, iconKey, colorHex) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("儲存", color = Color.White)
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
private fun WidgetThemePickerCard(
    selectedTheme: WidgetTheme,
    onSelectTheme: (WidgetTheme) -> Unit,
) {
    val ext = AccountingTheme.extendedColors
    val primaryColor = Color(selectedTheme.primaryTextColor)
    val secondaryColor = Color(selectedTheme.secondaryTextColor)
    val mutedColor = Color(selectedTheme.mutedTextColor)
    val tileBgColor = if (selectedTheme.isLightSurface) {
        Color.White.copy(alpha = 0.50f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = ext.sageDark,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "主題配色",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = selectedTheme.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = ext.sageDark
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "點選柔和莫蘭迪色系，App 介面與桌面小工具會同步換色",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 即時迷你預覽卡片（極簡留白 2×2 桌面小工具樣式）
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(204.dp)
                        .height(172.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(selectedTheme.previewStartColor),
                                    Color(selectedTheme.previewEndColor),
                                ),
                                start = Offset.Zero,
                                end = Offset(500f, 500f)
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = if (selectedTheme.isLightSurface) {
                                Color(0xFF5B6E58).copy(alpha = 0.20f)
                            } else {
                                Color.White.copy(alpha = 0.22f)
                            },
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // 頂部：簡潔標題 + 右上柔和記帳鍵
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "本月支出",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = secondaryColor
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(selectedTheme.buttonPreviewBgColor))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "+ 記帳",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(selectedTheme.buttonTextColor)
                            )
                        }
                    }

                    // 中央留白大字
                    Text(
                        text = "NT$ 12,480",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // 底部單一毛玻璃資訊列
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(tileBgColor)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "本日支出",
                                fontSize = 9.5.sp,
                                color = mutedColor,
                                maxLines = 1
                            )
                            Text(
                                text = "$320",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor,
                                maxLines = 1
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "可用結餘",
                                fontSize = 9.5.sp,
                                color = mutedColor,
                                maxLines = 1
                            )
                            Text(
                                text = "$17,520",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 8 款柔和莫蘭迪色票（2 列 × 4 欄）
            val themeRows = WidgetTheme.entries.chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                themeRows.forEach { rowThemes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowThemes.forEach { theme ->
                            val isSelected = theme == selectedTheme
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent
                                    )
                                    .clickable { onSelectTheme(theme) }
                                    .padding(vertical = 7.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color(theme.previewStartColor),
                                                    Color(theme.previewEndColor),
                                                )
                                            )
                                        )
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) {
                                                ext.sageDark
                                            } else {
                                                Color.Black.copy(alpha = 0.08f)
                                            },
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "已選取",
                                            tint = Color(theme.primaryTextColor),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = theme.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyReminderCard(
    config: DailyReminderConfig,
    onToggle: (Boolean) -> Unit,
    onPickTimeClick: () -> Unit,
    onQuickSelectTime: (Int, Int) -> Unit,
    onSendTestNotification: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val quickPresets = remember {
        listOf(
            Triple("午休", 12, 30),
            Triple("下班", 18, 30),
            Triple("睡前", 21, 0),
            Triple("晚間", 22, 30)
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (config.enabled) ext.sageLight else MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (config.enabled) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.NotificationsOff
                        },
                        contentDescription = "每日記帳提醒",
                        tint = if (config.enabled) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "每日記帳提醒",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (config.enabled) {
                            "每天 ${config.formattedTime()} 通知，點擊通知直接記一筆"
                        } else {
                            "關閉中，開啟後每天定時提醒您記帳"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ext.headerBackground
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = ext.subtleDivider)
            Spacer(modifier = Modifier.height(12.dp))

            // 提醒時間選擇列
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(onClick = onPickTimeClick)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AccessTime,
                        contentDescription = null,
                        tint = ext.sageDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "每日通知時間",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = config.formattedTime(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (config.enabled) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "修改",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.sageDark
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 常用時段快選 + 測試通知
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPresets.forEach { preset ->
                        val label = preset.first
                        val h = preset.second
                        val m = preset.third
                        val isSelected = config.hour == h && config.minute == m
                        val timeFormatted = "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSelected) ext.headerBackground else MaterialTheme.colorScheme.surface
                                )
                                .clickable { onQuickSelectTime(h, m) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "$label $timeFormatted",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (config.enabled) {
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(
                        onClick = onSendTestNotification,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "測試通知",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.sageDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "受系統省電模式影響，實際提醒時間可能略有誤差；鎖定畫面預設隱藏支出金額。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MorandiTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "選擇每日提醒時間",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = ext.contentCard,
                        selectorColor = ext.headerBackground,
                        containerColor = MaterialTheme.colorScheme.surface,
                        timeSelectorSelectedContainerColor = ext.sageLight,
                        timeSelectorUnselectedContainerColor = ext.contentCard,
                        timeSelectorSelectedContentColor = ext.sageDark,
                        timeSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(state.hour, state.minute) },
                colors = ButtonDefaults.buttonColors(containerColor = ext.headerBackground)
            ) {
                Text("確定", color = Color.White)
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
private fun StockPnlReminderCard(
    config: StockPnlReminderConfig,
    onToggle: (Boolean) -> Unit,
    onPickTimeClick: () -> Unit,
    onQuickSelectTime: (Int, Int) -> Unit,
    onSendTestNotification: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val quickPresets = remember {
        listOf(
            Triple("收盤", 13, 30),
            Triple("盤後", 14, 0),
            Triple("下午", 16, 0),
            Triple("晚間", 21, 0)
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.contentCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (config.enabled) ext.sageLight else MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                        contentDescription = "每日股票損益通知",
                        tint = if (config.enabled) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "每日股票損益推播",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (config.enabled) {
                            "每天 ${config.formattedTime()} 推送股票總損益與報酬率 %，點擊直達損益圖表"
                        } else {
                            "關閉中，開啟後預設每日 13:30 推送股票總損益"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ext.headerBackground
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = ext.subtleDivider)
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(onClick = onPickTimeClick)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AccessTime,
                        contentDescription = null,
                        tint = ext.sageDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "每日推播時間",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = config.formattedTime(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (config.enabled) ext.sageDark else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "修改",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.sageDark
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPresets.forEach { preset ->
                        val label = preset.first
                        val h = preset.second
                        val m = preset.third
                        val isSelected = config.hour == h && config.minute == m
                        val timeFormatted = "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSelected) ext.headerBackground else MaterialTheme.colorScheme.surface
                                )
                                .clickable { onQuickSelectTime(h, m) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "$label $timeFormatted",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (config.enabled) {
                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(
                        onClick = onSendTestNotification,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "測試通知",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ext.sageDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "受系統省電模式影響，實際推播時間可能略有誤差；鎖定畫面預設隱藏損益金額與個股明細。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

