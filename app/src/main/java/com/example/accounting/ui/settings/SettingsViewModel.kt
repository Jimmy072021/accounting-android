package com.example.accounting.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accounting.AppContainer
import com.example.accounting.data.backup.FullBackupSnapshot
import com.example.accounting.data.local.CategoryType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.domain.calculator.StockPortfolioSummary
import com.example.accounting.security.NavBarAutoHideOption
import com.example.accounting.widget.WidgetTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val selectedTheme: WidgetTheme = WidgetTheme.SAGE,
    val screenPrivacyEnabled: Boolean = false,
    val appLockEnabled: Boolean = false,
    val navBarAutoHideOption: NavBarAutoHideOption = NavBarAutoHideOption.DEFAULT,
    val selectedCategoryType: CategoryType = CategoryType.EXPENSE,
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val incomeCategories: List<CategoryEntity> = emptyList(),
    val subcategoriesByCategory: Map<Long, List<SubcategoryEntity>> = emptyMap(),
    val feedbackMessage: String? = null
)

class SettingsViewModel(
    private val appContainer: AppContainer
) : ViewModel() {

    private val repository = appContainer.repository
    private val selectedTypeFlow = MutableStateFlow(CategoryType.EXPENSE)
    private val feedbackMessageFlow = MutableStateFlow<String?>(null)

    private val categoriesFlow = combine(
        repository.observeCategories(CategoryType.EXPENSE),
        repository.observeCategories(CategoryType.INCOME),
        repository.observeAllSubcategories()
    ) { expenseCats, incomeCats, allSubs ->
        Triple(expenseCats, incomeCats, allSubs.groupBy { it.categoryId })
    }

    private val prefsFlow = combine(
        appContainer.selectedTheme,
        appContainer.screenPrivacyEnabled,
        appContainer.appLockEnabled,
        appContainer.navBarAutoHideOption
    ) { selectedTheme, screenPrivacy, appLock, navBarAutoHide ->
        SettingsPrefsSnapshot(
            selectedTheme = selectedTheme,
            screenPrivacyEnabled = screenPrivacy,
            appLockEnabled = appLock,
            navBarAutoHideOption = navBarAutoHide
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsFlow,
        selectedTypeFlow,
        categoriesFlow,
        feedbackMessageFlow
    ) { prefs, selectedType, catTriple, message ->
        SettingsUiState(
            selectedTheme = prefs.selectedTheme,
            screenPrivacyEnabled = prefs.screenPrivacyEnabled,
            appLockEnabled = prefs.appLockEnabled,
            navBarAutoHideOption = prefs.navBarAutoHideOption,
            selectedCategoryType = selectedType,
            expenseCategories = catTriple.first,
            incomeCategories = catTriple.second,
            subcategoriesByCategory = catTriple.third,
            feedbackMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            selectedTheme = appContainer.selectedTheme.value,
            screenPrivacyEnabled = appContainer.screenPrivacyEnabled.value,
            appLockEnabled = appContainer.appLockEnabled.value,
            navBarAutoHideOption = appContainer.navBarAutoHideOption.value
        )
    )

    fun selectTheme(theme: WidgetTheme) {
        appContainer.selectTheme(theme)
        feedbackMessageFlow.value = "已套用「${theme.displayName}」主題（App 與小工具同步更新）"
    }

    fun setScreenPrivacyEnabled(enabled: Boolean) {
        appContainer.setScreenPrivacyEnabled(enabled)
        feedbackMessageFlow.value = if (enabled) {
            "已開啟防截圖與隱私保護（切換 App 時會自動隱藏畫面）"
        } else {
            "已關閉防截圖與隱私保護"
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        appContainer.setAppLockEnabled(enabled)
        feedbackMessageFlow.value = if (enabled) {
            "已開啟 App 生物辨識／裝置密碼鎖"
        } else {
            "已關閉 App 生物辨識鎖"
        }
    }

    fun selectNavBarAutoHideOption(option: NavBarAutoHideOption) {
        appContainer.selectNavBarAutoHideOption(option)
        feedbackMessageFlow.value = if (option == NavBarAutoHideOption.NEVER) {
            "底部導覽列已設為「永遠顯示（不縮起）」"
        } else {
            "底部導覽列將於 ${option.label} 後自動縮起"
        }
    }

    private data class SettingsPrefsSnapshot(
        val selectedTheme: WidgetTheme,
        val screenPrivacyEnabled: Boolean,
        val appLockEnabled: Boolean,
        val navBarAutoHideOption: NavBarAutoHideOption
    )

    fun selectCategoryType(type: CategoryType) {
        selectedTypeFlow.value = type
    }

    fun clearFeedback() {
        feedbackMessageFlow.value = null
    }

    fun addCategory(name: String, type: CategoryType, iconKey: String, colorHex: Long) {
        viewModelScope.launch {
            repository.addCategory(name, type, iconKey, colorHex)
                .onSuccess { feedbackMessageFlow.value = "已新增分類「${name.trim()}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "新增分類失敗" }
        }
    }

    fun updateCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.updateCategory(category)
                .onSuccess { feedbackMessageFlow.value = "已更新分類「${category.name.trim()}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "更新分類失敗" }
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(category)
                .onSuccess { feedbackMessageFlow.value = "已刪除分類「${category.name}」，原有紀錄已移至「其他」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "刪除分類失敗" }
        }
    }

    fun addSubcategory(categoryId: Long, name: String) {
        viewModelScope.launch {
            repository.addSubcategory(categoryId, name)
                .onSuccess { feedbackMessageFlow.value = "已新增小分類「${name.trim()}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "新增小分類失敗" }
        }
    }

    fun deleteSubcategory(subcategory: SubcategoryEntity) {
        viewModelScope.launch {
            repository.deleteSubcategory(subcategory)
                .onSuccess { feedbackMessageFlow.value = "已刪除小分類「${subcategory.name}」" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "刪除小分類失敗" }
        }
    }

    suspend fun buildExportCsv(): String = repository.buildExportCsv()

    suspend fun getStockPortfolioSummary(): StockPortfolioSummary =
        repository.getStockPortfolioSummaryOnce()

    suspend fun buildFullBackupJson(): String = repository.buildFullBackupJson()

    fun parseFullBackupJson(rawJson: String): Result<FullBackupSnapshot> =
        repository.parseFullBackupJson(rawJson)

    fun restoreFullBackup(snapshot: FullBackupSnapshot) {
        viewModelScope.launch {
            repository.restoreFromFullBackup(snapshot)
                .onSuccess { restored ->
                    feedbackMessageFlow.value =
                        "已完整還原：${restored.regularAccountCount} 個帳戶、${restored.paymentCards.size} 張卡片、${restored.stockHoldings.size} 檔股票、${restored.transactions.size} 筆交易"
                }
                .onFailure {
                    feedbackMessageFlow.value = it.message ?: "還原備份失敗"
                }
        }
    }

    fun notifyMessage(message: String) {
        feedbackMessageFlow.value = message
    }

    fun resetAllData() {
        viewModelScope.launch {
            runCatching { repository.resetAllData() }
                .onSuccess { feedbackMessageFlow.value = "已重置所有帳務與預設分類" }
                .onFailure { feedbackMessageFlow.value = it.message ?: "重置失敗" }
        }
    }
}
