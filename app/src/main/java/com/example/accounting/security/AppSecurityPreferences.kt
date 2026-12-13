package com.example.accounting.security

import android.content.Context
import androidx.core.content.edit
import com.example.accounting.domain.calculator.StockValuationConfig
import com.example.accounting.domain.calculator.TaiwanStockMarketValueRounding

/**
 * 底部導覽列自動縮起時間選項（0L 表示永遠顯示、不自動縮起）。
 */
enum class NavBarAutoHideOption(
    val delayMillis: Long,
    val label: String
) {
    NEVER(0L, "不縮起"),
    TWO_SECONDS(2_000L, "2 秒"),
    THREE_HALF_SECONDS(3_500L, "3.5 秒"),
    FIVE_SECONDS(5_000L, "5 秒"),
    TEN_SECONDS(10_000L, "10 秒");

    companion object {
        // U1（WCAG 2.2.1）：預設永久顯示導覽列，避免新使用者與無障礙使用者操作時導覽列突發消失
        val DEFAULT: NavBarAutoHideOption = NEVER

        fun fromDelayMillis(delayMillis: Long): NavBarAutoHideOption =
            entries.firstOrNull { it.delayMillis == delayMillis } ?: DEFAULT
    }
}

/**
 * 管理本機隱私保護設定（防截圖 FLAG_SECURE、App 生物辨識鎖）、條款同意紀錄與導覽列收合偏好。
 */
object AppSecurityPreferences {

    private const val PREFS_NAME = "accounting_security_prefs"
    private const val UI_PREFS_NAME = "accounting_ui_prefs"
    private const val KEY_SCREEN_PRIVACY_ENABLED = "screen_privacy_enabled"
    private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
    private const val KEY_APP_LOCK_ALLOW_WEAK_BIOMETRIC = "app_lock_allow_weak_biometric"
    private const val KEY_WIDGET_HIDE_AMOUNTS = "widget_hide_amounts"
    private const val KEY_BACKGROUND_SYNC_ENABLED = "background_sync_enabled"
    private const val KEY_DARK_THEME_MODE = "dark_theme_mode"
    private const val KEY_TERMS_ACCEPTED_VERSION = "terms_accepted_version"
    private const val KEY_TERMS_ACCEPTED_AT = "terms_accepted_at_ms"
    private const val KEY_NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested"
    private const val KEY_NAV_BAR_AUTO_HIDE_MS = "nav_bar_auto_hide_ms"
    private const val KEY_STOCK_OCR_BETA_ENABLED = "stock_ocr_beta_enabled"
    private const val KEY_STOCK_TW_MV_ROUNDING = "stock_tw_mv_rounding"
    private const val KEY_STOCK_TW_FEE_DISCOUNT_ZHE = "stock_tw_fee_discount_zhe"
    private const val KEY_MIGRATION_HINT_DISMISSED = "migration_hint_v110_dismissed"

    const val CURRENT_TERMS_VERSION = 3
    const val DARK_MODE_SYSTEM = "SYSTEM"
    const val DARK_MODE_LIGHT = "LIGHT"
    const val DARK_MODE_DARK = "DARK"

    fun isScreenPrivacyEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SCREEN_PRIVACY_ENABLED, false)
    }

    fun setScreenPrivacyEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_SCREEN_PRIVACY_ENABLED, enabled)
        }
    }

    fun isAppLockEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_APP_LOCK_ENABLED, false)
    }

    fun setAppLockEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_APP_LOCK_ENABLED, enabled)
        }
    }

    /**
     * F-01：是否允許 App 鎖定使用 Class 2 弱生物辨識（如 2D 臉部辨識）。
     * 預設關閉（false），僅允許 BIOMETRIC_STRONG + Android Keystore CryptoObject 或裝置密碼。
     */
    fun isAppLockAllowWeakBiometricEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_APP_LOCK_ALLOW_WEAK_BIOMETRIC, false)
    }

    fun setAppLockAllowWeakBiometricEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_APP_LOCK_ALLOW_WEAK_BIOMETRIC, enabled)
        }
    }

    /**
     * S8 + F-03：隱藏桌面小工具金額。預設開啟（true），避免未開 App 鎖時在桌面或鎖定螢幕直接外洩支出金額；
     * 使用者可依個人需求於設定頁手動關閉。
     */
    fun isWidgetHideAmountsEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_WIDGET_HIDE_AMOUNTS, true)
    }

    fun setWidgetHideAmountsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_WIDGET_HIDE_AMOUNTS, enabled)
        }
    }

    /**
     * MASVS-PRIVACY：每 12 小時背景自動更新股價與公開規則開關（預設開啟；關閉後取消 WorkManager 排程且背景不發起連線）。
     */
    fun isBackgroundSyncEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_BACKGROUND_SYNC_ENABLED, true)
    }

    fun setBackgroundSyncEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_BACKGROUND_SYNC_ENABLED, enabled)
        }
    }

    /**
     * A9：深淺色外觀模式（"SYSTEM" / "LIGHT" / "DARK"）。
     */
    fun getDarkThemeMode(context: Context): String {
        return context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DARK_THEME_MODE, "SYSTEM") ?: "SYSTEM"
    }

    fun setDarkThemeMode(context: Context, mode: String) {
        context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_DARK_THEME_MODE, mode)
        }
    }

    fun hasAcceptedCurrentTerms(context: Context): Boolean {
        val acceptedVersion = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_TERMS_ACCEPTED_VERSION, 0)
        return acceptedVersion >= CURRENT_TERMS_VERSION
    }

    fun markCurrentTermsAccepted(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putInt(KEY_TERMS_ACCEPTED_VERSION, CURRENT_TERMS_VERSION)
            putLong(KEY_TERMS_ACCEPTED_AT, System.currentTimeMillis())
        }
    }

    fun getTermsAcceptedAtMillis(context: Context): Long {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_TERMS_ACCEPTED_AT, 0L)
    }

    fun hasRequestedNotificationPermission(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, false)
    }

    fun markNotificationPermissionRequested(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED, true)
        }
    }

    fun getNavBarAutoHideOption(context: Context): NavBarAutoHideOption {
        val ms = context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_NAV_BAR_AUTO_HIDE_MS, NavBarAutoHideOption.DEFAULT.delayMillis)
        return NavBarAutoHideOption.fromDelayMillis(ms)
    }

    fun setNavBarAutoHideOption(context: Context, option: NavBarAutoHideOption) {
        context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE).edit {
            putLong(KEY_NAV_BAR_AUTO_HIDE_MS, option.delayMillis)
        }
    }

    /**
     * 實驗性測試功能開關：股票截圖本機離線 OCR 辨識（預設關閉，需於設定手動開啟）。
     */
    fun isStockOcrBetaEnabled(context: Context): Boolean {
        return context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_STOCK_OCR_BETA_ENABLED, false)
    }

    fun setStockOcrBetaEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_STOCK_OCR_BETA_ENABLED, enabled)
        }
    }

    /**
     * 台股估值算法偏好：市值取整方式（無條件捨去 / 四捨五入）與券商賣出手續費折數（預設 10 折無折扣）。
     */
    fun getStockValuationConfig(context: Context): StockValuationConfig {
        val prefs = context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
        val rounding = TaiwanStockMarketValueRounding.fromStorageKey(
            prefs.getString(KEY_STOCK_TW_MV_ROUNDING, TaiwanStockMarketValueRounding.DEFAULT.storageKey)
        )
        val discountRaw = prefs.getFloat(
            KEY_STOCK_TW_FEE_DISCOUNT_ZHE,
            StockValuationConfig.DEFAULT_TAIWAN_FEE_DISCOUNT_ZHE.toFloat()
        ).toDouble()
        return StockValuationConfig(
            taiwanMarketValueRounding = rounding,
            taiwanBrokerFeeDiscountZhe = discountRaw
        ).sanitized()
    }

    fun setStockValuationConfig(context: Context, config: StockValuationConfig) {
        val sanitized = config.sanitized()
        context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_STOCK_TW_MV_ROUNDING, sanitized.taiwanMarketValueRounding.storageKey)
            putFloat(KEY_STOCK_TW_FEE_DISCOUNT_ZHE, sanitized.safeFeeDiscountZhe.toFloat())
        }
    }

    /**
     * R1：記錄使用者是否已關閉首次安裝後的「舊版資料還原引導」提示卡片。
     */
    fun isMigrationHintDismissed(context: Context): Boolean {
        return context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_MIGRATION_HINT_DISMISSED, false)
    }

    fun markMigrationHintDismissed(context: Context) {
        context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_MIGRATION_HINT_DISMISSED, true)
        }
    }
}
