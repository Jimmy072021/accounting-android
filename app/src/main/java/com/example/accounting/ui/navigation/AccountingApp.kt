package com.example.accounting.ui.navigation

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.accounting.AppContainer
import com.example.accounting.data.local.model.TransactionWithDetails
import com.example.accounting.notification.DailyReminderNotifier
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.security.LegalClauses
import com.example.accounting.ui.account.AccountScreen
import com.example.accounting.ui.account.AccountViewModel
import com.example.accounting.ui.account.AssetSectionTab
import com.example.accounting.ui.chart.ChartScreen
import com.example.accounting.ui.chart.ChartViewModel
import com.example.accounting.ui.components.AddEditTransactionSheet
import com.example.accounting.ui.components.TransactionEditorViewModel
import com.example.accounting.ui.home.HomeScreen
import com.example.accounting.ui.home.HomeViewModel
import com.example.accounting.ui.recurring.RecurringExpenseSheet
import com.example.accounting.ui.recurring.RecurringExpenseViewModel
import com.example.accounting.ui.settings.SettingsScreen
import com.example.accounting.ui.settings.SettingsViewModel
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.viewmodel.AccountingViewModelFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A2 + S4：提供目前 App 鎖定／隱私遮罩狀態，供子畫面避免於鎖定期間開啟新視窗或外洩語意樹。
 */
val LocalAppLocked = compositionLocalOf { false }

private fun isAssistiveNavigationActive(manager: AccessibilityManager?): Boolean {
    if (manager == null) return false
    if (manager.isTouchExplorationEnabled) return true
    val assistiveFeedbackMask = AccessibilityServiceInfo.FEEDBACK_SPOKEN or
        AccessibilityServiceInfo.FEEDBACK_BRAILLE or
        AccessibilityServiceInfo.FEEDBACK_AUDIBLE or
        AccessibilityServiceInfo.FEEDBACK_HAPTIC
    return manager.getEnabledAccessibilityServiceList(assistiveFeedbackMask).isNotEmpty()
}

@Composable
fun AccountingApp(
    appContainer: AppContainer,
    openAddTransactionTrigger: Int = 0,
    openStocksTrigger: Int = 0
) {
    val context = LocalContext.current
    val isAppLocked = LocalAppLocked.current
    val ext = AccountingTheme.extendedColors
    val navController = rememberNavController()
    val activityStoreOwner = checkNotNull(LocalViewModelStoreOwner.current) {
        "AccountingApp 必須在 ViewModelStoreOwner 作用域內使用"
    }
    val factory = remember(appContainer) { AccountingViewModelFactory(appContainer) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // 啟動效能最佳化：僅在首頁立即建立 HomeViewModel，其餘 5 個分頁與彈窗 ViewModel 改為首次進入時才惰性建立
    val homeViewModel: HomeViewModel = viewModel(
        viewModelStoreOwner = activityStoreOwner,
        factory = factory
    )

    val navBarAutoHideOption by appContainer.navBarAutoHideOption.collectAsStateWithLifecycle()
    val navBarAutoHideDelayMs = navBarAutoHideOption.delayMillis
    val globalNotice by appContainer.globalNotice.collectAsStateWithLifecycle()

    // U1：偵測 TalkBack／切換存取等輔助服務與系統建議操作逾時，啟用時停用自動縮起
    val systemAccessibilityManager = remember(context) {
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
    var isAccessibilityActive by remember(systemAccessibilityManager) {
        mutableStateOf(isAssistiveNavigationActive(systemAccessibilityManager))
    }
    DisposableEffect(systemAccessibilityManager) {
        if (systemAccessibilityManager == null) return@DisposableEffect onDispose {}
        val touchListener = AccessibilityManager.TouchExplorationStateChangeListener {
            isAccessibilityActive = isAssistiveNavigationActive(systemAccessibilityManager)
        }
        val stateListener = AccessibilityManager.AccessibilityStateChangeListener {
            isAccessibilityActive = isAssistiveNavigationActive(systemAccessibilityManager)
        }
        systemAccessibilityManager.addTouchExplorationStateChangeListener(touchListener)
        systemAccessibilityManager.addAccessibilityStateChangeListener(stateListener)
        onDispose {
            systemAccessibilityManager.removeTouchExplorationStateChangeListener(touchListener)
            systemAccessibilityManager.removeAccessibilityStateChangeListener(stateListener)
        }
    }
    val composeAccessibilityManager = LocalAccessibilityManager.current
    val effectiveAutoHideDelayMs = remember(
        navBarAutoHideDelayMs,
        isAccessibilityActive,
        composeAccessibilityManager
    ) {
        if (navBarAutoHideDelayMs <= 0L || isAccessibilityActive) {
            0L
        } else {
            val recommended = composeAccessibilityManager?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = navBarAutoHideDelayMs,
                containsIcons = true,
                containsText = true,
                containsControls = true
            ) ?: navBarAutoHideDelayMs
            if (recommended == Long.MAX_VALUE) 0L else maxOf(navBarAutoHideDelayMs, recommended)
        }
    }

    var showTransactionSheet by rememberSaveable { mutableStateOf(false) }
    var editingTransactionId by rememberSaveable { mutableStateOf<Long?>(null) }
    var clickedEditingTransaction by remember { mutableStateOf<TransactionWithDetails?>(null) }
    var pendingOpenStocksTab by rememberSaveable { mutableStateOf(false) }
    var showRecurringSheet by rememberSaveable { mutableStateOf(false) }
    var isNavBarVisible by rememberSaveable { mutableStateOf(true) }
    var isNavBarFocused by remember { mutableStateOf(false) }
    var navBarRevealNonce by remember { mutableIntStateOf(0) }
    var showTermsConsentDialog by rememberSaveable {
        mutableStateOf(!AppSecurityPreferences.hasAcceptedCurrentTerms(context))
    }

    LaunchedEffect(globalNotice) {
        val msg = globalNotice ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(msg)
        appContainer.clearGlobalNotice()
    }

    val startupNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* 系統授權結果由系統保存，實際排程提醒仍由設定頁開關控制 */ }

    // 首次開啟 App（完成隱私條款確認後）自動跳出 Android 系統通知權限詢問視窗（僅詢問一次）
    LaunchedEffect(showTermsConsentDialog) {
        if (!showTermsConsentDialog &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !DailyReminderNotifier.hasNotificationPermission(context) &&
            !AppSecurityPreferences.hasRequestedNotificationPermission(context)
        ) {
            AppSecurityPreferences.markNotificationPermissionRequested(context)
            startupNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val revealNavBar: () -> Unit = {
        isNavBarVisible = true
        navBarRevealNonce += 1
    }

    LaunchedEffect(openAddTransactionTrigger) {
        if (openAddTransactionTrigger > 0) {
            editingTransactionId = null
            clickedEditingTransaction = null
            showTransactionSheet = true
        }
    }

    LaunchedEffect(openStocksTrigger) {
        if (openStocksTrigger > 0) {
            pendingOpenStocksTab = true
            navController.navigate(AppDestination.ACCOUNT.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            revealNavBar()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isHomeRoute = currentRoute == null || currentRoute == AppDestination.HOME.route

    // U1：依有效自動縮起時間收起導覽列；若設為「不縮起」、啟用無障礙輔助或導覽列具焦點時保持常駐顯示
    LaunchedEffect(
        isNavBarVisible,
        navBarRevealNonce,
        currentRoute,
        effectiveAutoHideDelayMs,
        isNavBarFocused
    ) {
        if (effectiveAutoHideDelayMs <= 0L || isNavBarFocused) {
            isNavBarVisible = true
        } else if (isNavBarVisible) {
            delay(effectiveAutoHideDelayMs)
            isNavBarVisible = false
        }
    }

    // 往下滑動瀏覽清單時立即收起導覽列（僅在啟用自動縮起且未啟用無障礙服務時）；往上回滑時重新喚出並重啟倒數
    val nestedScrollConnection = remember(effectiveAutoHideDelayMs, isNavBarFocused) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (effectiveAutoHideDelayMs <= 0L || isNavBarFocused) return Offset.Zero
                if (source == NestedScrollSource.UserInput) {
                    if (available.y < -18f && isNavBarVisible) {
                        isNavBarVisible = false
                    } else if (available.y > 28f && !isNavBarVisible) {
                        isNavBarVisible = true
                        navBarRevealNonce += 1
                    }
                }
                return Offset.Zero
            }
        }
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val snackbarBottomPadding by animateDpAsState(
        targetValue = when {
            isNavBarVisible && isHomeRoute -> 128.dp
            isNavBarVisible -> 84.dp
            isHomeRoute -> 84.dp
            else -> 40.dp
        },
        label = "snackbarBottomPadding"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection)
    ) {
        NavHost(
            navController = navController,
            startDestination = AppDestination.HOME.route,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(AppDestination.HOME.route) {
                HomeScreen(
                    viewModel = homeViewModel,
                    onTransactionClick = { tx ->
                        editingTransactionId = tx.transaction.id
                        clickedEditingTransaction = tx
                        showTransactionSheet = true
                    },
                    onOpenRecurring = { showRecurringSheet = true },
                    onOpenSettings = {
                        navController.navigate(AppDestination.SETTINGS.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                        revealNavBar()
                    }
                )
            }
            composable(AppDestination.CHART.route) {
                val chartViewModel: ChartViewModel = viewModel(
                    viewModelStoreOwner = activityStoreOwner,
                    factory = factory
                )
                DisposableEffect(chartViewModel) {
                    onDispose { chartViewModel.closeCategoryDrillDown() }
                }
                ChartScreen(
                    viewModel = chartViewModel,
                    onTransactionClick = { tx ->
                        editingTransactionId = tx.transaction.id
                        clickedEditingTransaction = tx
                        showTransactionSheet = true
                    },
                    onShowMessage = showMessage
                )
            }
            composable(AppDestination.ACCOUNT.route) {
                val accountViewModel: AccountViewModel = viewModel(
                    viewModelStoreOwner = activityStoreOwner,
                    factory = factory
                )
                LaunchedEffect(pendingOpenStocksTab) {
                    if (pendingOpenStocksTab) {
                        accountViewModel.selectTab(AssetSectionTab.STOCKS)
                        pendingOpenStocksTab = false
                    }
                }
                AccountScreen(
                    viewModel = accountViewModel,
                    onTransactionClick = { tx ->
                        editingTransactionId = tx.transaction.id
                        clickedEditingTransaction = tx
                        showTransactionSheet = true
                    },
                    onShowMessage = showMessage
                )
            }
            composable(AppDestination.SETTINGS.route) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    viewModelStoreOwner = activityStoreOwner,
                    factory = factory
                )
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onShowMessage = showMessage,
                    onOpenRecurring = { showRecurringSheet = true }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = snackbarBottomPadding, start = 16.dp, end = 16.dp)
        )

        FloatingCapsuleBottomBar(
            currentRoute = currentRoute,
            showAddButton = isHomeRoute,
            isNavBarVisible = isNavBarVisible,
            onRevealNavBar = revealNavBar,
            onNavigate = { destination ->
                navController.navigate(destination.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
                revealNavBar()
            },
            onAddClick = {
                editingTransactionId = null
                clickedEditingTransaction = null
                showTransactionSheet = true
            },
            onNavBarFocusChanged = { focused -> isNavBarFocused = focused },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showTransactionSheet) {
        val editorViewModel: TransactionEditorViewModel = viewModel(
            viewModelStoreOwner = activityStoreOwner,
            factory = factory
        )
        val restoredEditingTransaction by editorViewModel.editingTransaction.collectAsStateWithLifecycle()
        LaunchedEffect(editingTransactionId, clickedEditingTransaction) {
            val clicked = clickedEditingTransaction
            if (clicked != null) {
                editorViewModel.setEditingTransaction(clicked)
            } else {
                editorViewModel.restoreEditingTransactionByIdIfNeeded(editingTransactionId)
            }
        }
        val activeEditingTx = clickedEditingTransaction ?: restoredEditingTransaction
        if (editingTransactionId == null || activeEditingTx != null) {
            AddEditTransactionSheet(
                viewModel = editorViewModel,
                editingTransaction = activeEditingTx,
                onDismiss = {
                    showTransactionSheet = false
                    editingTransactionId = null
                    clickedEditingTransaction = null
                    editorViewModel.setEditingTransaction(null)
                },
                onSaved = { message ->
                    showTransactionSheet = false
                    editingTransactionId = null
                    clickedEditingTransaction = null
                    editorViewModel.setEditingTransaction(null)
                    showMessage(message)
                }
            )
        }
    }

    if (showRecurringSheet) {
        val recurringViewModel: RecurringExpenseViewModel = viewModel(
            viewModelStoreOwner = activityStoreOwner,
            factory = factory
        )
        RecurringExpenseSheet(
            viewModel = recurringViewModel,
            onDismiss = { showRecurringSheet = false },
            onShowMessage = showMessage
        )
    }

    var previewLegalType by remember { mutableStateOf<String?>(null) }

    if (showTermsConsentDialog && !isAppLocked) {
        AlertDialog(
            onDismissRequest = { /* 需明確閱讀並點擊同意 */ },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = ext.sageDark,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = "隱私安全政策與免責條款 (v${AppSecurityPreferences.CURRENT_TERMS_VERSION})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "為保障您的帳務隱私與使用權益，請於使用前先瞭解以下重要條款：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.sageLight.copy(alpha = 0.45f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LegalClauses.firstLaunchHighlights.forEach { item ->
                                Text(
                                    text = "• $item",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ext.contentCard,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .clickable { previewLegalType = "privacy" }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "閱讀完整隱私政策",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ext.contentCard,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .clickable { previewLegalType = "disclaimer" }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "閱讀完整免責條款",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ext.sageDark
                                )
                            }
                        }
                    }
                    Text(
                        text = "更新日期：${LegalClauses.LAST_UPDATED} · 日後隨時可於「設定 → 隱私、安全與條款」查閱完整內容，並可開啟「防截圖與切換畫面隱藏」。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        AppSecurityPreferences.markCurrentTermsAccepted(context)
                        showTermsConsentDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.headerBackground,
                        contentColor = Color.White
                    )
                ) {
                    Text("我已審閱並同意")
                }
            }
        )
    }

    if (previewLegalType != null && !isAppLocked) {
        val isPrivacy = previewLegalType == "privacy"
        val sections = if (isPrivacy) {
            LegalClauses.privacyAndSecuritySections
        } else {
            LegalClauses.financialDisclaimerSections
        }
        AlertDialog(
            onDismissRequest = { previewLegalType = null },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = if (isPrivacy) "隱私權與本機資料安全政策" else "投資、回饋與免責條款",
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
                        text = "條款版本：v${AppSecurityPreferences.CURRENT_TERMS_VERSION} · 更新日期：${LegalClauses.LAST_UPDATED}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { previewLegalType = null }) {
                    Text("返回", color = ext.sageDark)
                }
            }
        )
    }
}
