package com.example.accounting.widget

import android.content.Context
import android.graphics.Color
import androidx.annotation.DrawableRes
import androidx.core.content.edit
import com.example.accounting.R

/**
 * App 介面與桌面小工具同步使用的 8 款柔和莫蘭迪主題。
 */
enum class WidgetTheme(
    val id: String,
    val displayName: String,
    // 桌面小工具背景與對比色
    @param:DrawableRes val bgDrawableRes: Int,
    val isLightSurface: Boolean,
    val previewStartColor: Long,
    val previewEndColor: Long,
    val primaryTextColor: Int,
    val secondaryTextColor: Int,
    val mutedTextColor: Int,
    @param:DrawableRes val buttonBgDrawableRes: Int,
    val buttonPreviewBgColor: Long,
    val buttonTextColor: Int,
    @param:DrawableRes val tileBgDrawableRes: Int,
    // App 整體介面色系（與小工具保持同一套莫蘭迪柔和調性）
    val appHeaderHex: Long,
    val appTranslucentCardHex: Long,
    val appContentCardHex: Long,
    val appDarkHex: Long,
    val appLightHex: Long,
    val appCapsuleNavHex: Long,
    val appOutlineHex: Long,
) {
    SAGE(
        id = "sage",
        displayName = "莫蘭迪綠",
        bgDrawableRes = R.drawable.widget_expense_bg,
        isLightSurface = false,
        previewStartColor = 0xFF72866D,
        previewEndColor = 0xFF4E624B,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xEDF2F5F0.toInt(),
        mutedTextColor = 0xDCF2F5F0.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF3B4D38.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF5B6D58,
        appTranslucentCardHex = 0xFF4B5C48,
        appContentCardHex = 0xFFF7F8F5,
        appDarkHex = 0xFF425240,
        appLightHex = 0xFFE9EEE7,
        appCapsuleNavHex = 0xFF2B322A,
        appOutlineHex = 0xFFDCE2D8,
    ),
    MINT_CREAM(
        id = "mint_cream",
        displayName = "晨霧奶綠",
        bgDrawableRes = R.drawable.widget_bg_mint_cream,
        isLightSurface = true,
        previewStartColor = 0xFFE3ECE0,
        previewEndColor = 0xFFC5D5C0,
        primaryTextColor = 0xFF243323.toInt(),
        secondaryTextColor = 0xFF394D38.toInt(),
        mutedTextColor = 0xFF465C45.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg_sage,
        buttonPreviewBgColor = 0xFF496E5D,
        buttonTextColor = Color.WHITE,
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg_light,
        appHeaderHex = 0xFF496E5D,
        appTranslucentCardHex = 0xFF3C5E4E,
        appContentCardHex = 0xFFF4F9F6,
        appDarkHex = 0xFF345445,
        appLightHex = 0xFFE6F0EB,
        appCapsuleNavHex = 0xFF25322C,
        appOutlineHex = 0xFFD7E3DD,
    ),
    OAT_MILK(
        id = "oat_milk",
        displayName = "燕麥奶茶",
        bgDrawableRes = R.drawable.widget_bg_oat_milk,
        isLightSurface = false,
        previewStartColor = 0xFF9F8974,
        previewEndColor = 0xFF7A6450,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xF0F9F6F2.toInt(),
        mutedTextColor = 0xDFF9F6F2.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF5A4736.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF7A6450,
        appTranslucentCardHex = 0xFF685341,
        appContentCardHex = 0xFFFAF7F4,
        appDarkHex = 0xFF5A4736,
        appLightHex = 0xFFF2ECE6,
        appCapsuleNavHex = 0xFF332B24,
        appOutlineHex = 0xFFE6DDD4,
    ),
    PEACH_CREAM(
        id = "peach_cream",
        displayName = "蜜桃奶油",
        bgDrawableRes = R.drawable.widget_bg_peach_cream,
        isLightSurface = true,
        previewStartColor = 0xFFF3E1D6,
        previewEndColor = 0xFFDFC3B3,
        primaryTextColor = 0xFF422C24.toInt(),
        secondaryTextColor = 0xFF5B3F35.toInt(),
        mutedTextColor = 0xFF6B4C41.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg_peach,
        buttonPreviewBgColor = 0xFF8E5B47,
        buttonTextColor = Color.WHITE,
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg_light,
        appHeaderHex = 0xFF8E5B47,
        appTranslucentCardHex = 0xFF7B4D3B,
        appContentCardHex = 0xFFFBF7F5,
        appDarkHex = 0xFF6B4131,
        appLightHex = 0xFFF6EAE4,
        appCapsuleNavHex = 0xFF362924,
        appOutlineHex = 0xFFEBDCD4,
    ),
    MIST_BLUE(
        id = "mist_blue",
        displayName = "霧霾藍",
        bgDrawableRes = R.drawable.widget_bg_mist_blue,
        isLightSurface = false,
        previewStartColor = 0xFF6F889E,
        previewEndColor = 0xFF4C657A,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xEDF2F6FA.toInt(),
        mutedTextColor = 0xDCF2F6FA.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF34495A.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF4C657A,
        appTranslucentCardHex = 0xFF3E5568,
        appContentCardHex = 0xFFF5F8FA,
        appDarkHex = 0xFF34495A,
        appLightHex = 0xFFE8EFF4,
        appCapsuleNavHex = 0xFF252E37,
        appOutlineHex = 0xFFD9E3EB,
    ),
    DUSTY_ROSE(
        id = "dusty_rose",
        displayName = "乾燥玫瑰",
        bgDrawableRes = R.drawable.widget_bg_dusty_rose,
        isLightSurface = false,
        previewStartColor = 0xFFA67874,
        previewEndColor = 0xFF885855,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xF0FBF6F5.toInt(),
        mutedTextColor = 0xDFFBF6F5.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF653D3B.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF885855,
        appTranslucentCardHex = 0xFF754946,
        appContentCardHex = 0xFFFAF6F6,
        appDarkHex = 0xFF653D3B,
        appLightHex = 0xFFF4EAE9,
        appCapsuleNavHex = 0xFF352827,
        appOutlineHex = 0xFFE8DADA,
    ),
    LAVENDER_MIST(
        id = "lavender_mist",
        displayName = "薰衣草霧紫",
        bgDrawableRes = R.drawable.widget_bg_lavender_mist,
        isLightSurface = false,
        previewStartColor = 0xFF86799A,
        previewEndColor = 0xFF67597A,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xF0F8F6FA.toInt(),
        mutedTextColor = 0xDFF8F6FA.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF493D59.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF67597A,
        appTranslucentCardHex = 0xFF574A68,
        appContentCardHex = 0xFFF8F6FA,
        appDarkHex = 0xFF493D59,
        appLightHex = 0xFFEFEBF4,
        appCapsuleNavHex = 0xFF2D2835,
        appOutlineHex = 0xFFE2DCEB,
    ),
    WARM_STONE(
        id = "warm_stone",
        displayName = "暖霧灰",
        bgDrawableRes = R.drawable.widget_bg_warm_stone,
        isLightSurface = false,
        previewStartColor = 0xFF807E77,
        previewEndColor = 0xFF615F58,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xF0F7F7F5.toInt(),
        mutedTextColor = 0xDFF7F7F5.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF45433D.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF615F58,
        appTranslucentCardHex = 0xFF514F49,
        appContentCardHex = 0xFFF8F7F5,
        appDarkHex = 0xFF45433D,
        appLightHex = 0xFFEEEDE9,
        appCapsuleNavHex = 0xFF2E2D2A,
        appOutlineHex = 0xFFE1E0DA,
    );

    companion object {
        fun fromId(id: String?): WidgetTheme =
            entries.firstOrNull { it.id == id } ?: SAGE
    }
}

object WidgetThemePreferences {
    private const val PREFS_NAME = "accounting_widget_prefs"
    private const val KEY_THEME_ID = "selected_widget_theme_id"

    fun getSelectedTheme(context: Context): WidgetTheme {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WidgetTheme.fromId(prefs.getString(KEY_THEME_ID, WidgetTheme.SAGE.id))
    }

    fun setSelectedTheme(context: Context, theme: WidgetTheme) {
        val appContext = context.applicationContext
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_THEME_ID, theme.id)
        }
        ExpenseWidgetProvider.requestUpdate(appContext)
    }
}
