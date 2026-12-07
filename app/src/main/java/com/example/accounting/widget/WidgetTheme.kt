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
        previewStartColor = 0xFF83967E,
        previewEndColor = 0xFF5C7059,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xE6F2F5F0.toInt(),
        mutedTextColor = 0xCCF2F5F0.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF465843.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF8A9A86,
        appTranslucentCardHex = 0xFF9BA997,
        appContentCardHex = 0xFFF7F8F5,
        appDarkHex = 0xFF5D6C5A,
        appLightHex = 0xFFE9EEE7,
        appCapsuleNavHex = 0xFF2F362E,
        appOutlineHex = 0xFFE3E7E0,
    ),
    MINT_CREAM(
        id = "mint_cream",
        displayName = "晨霧奶綠",
        bgDrawableRes = R.drawable.widget_bg_mint_cream,
        isLightSurface = true,
        previewStartColor = 0xFFE3ECE0,
        previewEndColor = 0xFFC5D5C0,
        primaryTextColor = 0xFF2D3C2C.toInt(),
        secondaryTextColor = 0xFF475A46.toInt(),
        mutedTextColor = 0xFF5A6E58.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg_sage,
        buttonPreviewBgColor = 0xFF5B6E58,
        buttonTextColor = Color.WHITE,
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg_light,
        appHeaderHex = 0xFF7CA08F,
        appTranslucentCardHex = 0xFF90B1A1,
        appContentCardHex = 0xFFF4F9F6,
        appDarkHex = 0xFF4B6D5D,
        appLightHex = 0xFFE6F0EB,
        appCapsuleNavHex = 0xFF293630,
        appOutlineHex = 0xFFDCE7E1,
    ),
    OAT_MILK(
        id = "oat_milk",
        displayName = "燕麥奶茶",
        bgDrawableRes = R.drawable.widget_bg_oat_milk,
        isLightSurface = false,
        previewStartColor = 0xFFC7B6A3,
        previewEndColor = 0xFFA28E7A,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xEBF9F6F2.toInt(),
        mutedTextColor = 0xD4F9F6F2.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF6B5846.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFFB39D88,
        appTranslucentCardHex = 0xFFC2AE9B,
        appContentCardHex = 0xFFFAF7F4,
        appDarkHex = 0xFF7A6551,
        appLightHex = 0xFFF2ECE6,
        appCapsuleNavHex = 0xFF383029,
        appOutlineHex = 0xFFEAE2DA,
    ),
    PEACH_CREAM(
        id = "peach_cream",
        displayName = "蜜桃奶油",
        bgDrawableRes = R.drawable.widget_bg_peach_cream,
        isLightSurface = true,
        previewStartColor = 0xFFF3E1D6,
        previewEndColor = 0xFFDFC3B3,
        primaryTextColor = 0xFF4B352C.toInt(),
        secondaryTextColor = 0xFF6A4E43.toInt(),
        mutedTextColor = 0xFF7D6054.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg_peach,
        buttonPreviewBgColor = 0xFF8E6757,
        buttonTextColor = Color.WHITE,
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg_light,
        appHeaderHex = 0xFFC6937D,
        appTranslucentCardHex = 0xFFD3A591,
        appContentCardHex = 0xFFFBF7F5,
        appDarkHex = 0xFF8E5E4A,
        appLightHex = 0xFFF6EAE4,
        appCapsuleNavHex = 0xFF3B2E29,
        appOutlineHex = 0xFFEFE1DA,
    ),
    MIST_BLUE(
        id = "mist_blue",
        displayName = "霧霾藍",
        bgDrawableRes = R.drawable.widget_bg_mist_blue,
        isLightSurface = false,
        previewStartColor = 0xFF8FA5B8,
        previewEndColor = 0xFF687F94,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xE6F2F6FA.toInt(),
        mutedTextColor = 0xCCF2F6FA.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF465C70.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF7E95AA,
        appTranslucentCardHex = 0xFF90A5B8,
        appContentCardHex = 0xFFF5F8FA,
        appDarkHex = 0xFF4F657A,
        appLightHex = 0xFFE8EFF4,
        appCapsuleNavHex = 0xFF2A333C,
        appOutlineHex = 0xFFDFE7EE,
    ),
    DUSTY_ROSE(
        id = "dusty_rose",
        displayName = "乾燥玫瑰",
        bgDrawableRes = R.drawable.widget_bg_dusty_rose,
        isLightSurface = false,
        previewStartColor = 0xFFC49F9C,
        previewEndColor = 0xFF9E7774,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xEBFBF6F5.toInt(),
        mutedTextColor = 0xD4FBF6F5.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF734F4C.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFFB58D8A,
        appTranslucentCardHex = 0xFFC3A09D,
        appContentCardHex = 0xFFFAF6F6,
        appDarkHex = 0xFF7E5855,
        appLightHex = 0xFFF4EAE9,
        appCapsuleNavHex = 0xFF3A2D2C,
        appOutlineHex = 0xFFECE0DF,
    ),
    LAVENDER_MIST(
        id = "lavender_mist",
        displayName = "薰衣草霧紫",
        bgDrawableRes = R.drawable.widget_bg_lavender_mist,
        isLightSurface = false,
        previewStartColor = 0xFFA69BB5,
        previewEndColor = 0xFF7F7390,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xEBF8F6FA.toInt(),
        mutedTextColor = 0xD4F8F6FA.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF5A4E6C.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF968AA8,
        appTranslucentCardHex = 0xFFA79CB7,
        appContentCardHex = 0xFFF8F6FA,
        appDarkHex = 0xFF645876,
        appLightHex = 0xFFEFEBF4,
        appCapsuleNavHex = 0xFF312D39,
        appOutlineHex = 0xFFE6E1EE,
    ),
    WARM_STONE(
        id = "warm_stone",
        displayName = "暖霧灰",
        bgDrawableRes = R.drawable.widget_bg_warm_stone,
        isLightSurface = false,
        previewStartColor = 0xFF9C9A93,
        previewEndColor = 0xFF76746D,
        primaryTextColor = Color.WHITE,
        secondaryTextColor = 0xEBF7F7F5.toInt(),
        mutedTextColor = 0xD4F7F7F5.toInt(),
        buttonBgDrawableRes = R.drawable.widget_add_button_bg,
        buttonPreviewBgColor = 0xFFF7F8F5,
        buttonTextColor = 0xFF4F4D47.toInt(),
        tileBgDrawableRes = R.drawable.widget_mini_tile_bg,
        appHeaderHex = 0xFF8E8C85,
        appTranslucentCardHex = 0xFFA09E97,
        appContentCardHex = 0xFFF8F7F5,
        appDarkHex = 0xFF5E5C56,
        appLightHex = 0xFFEEEDE9,
        appCapsuleNavHex = 0xFF33322F,
        appOutlineHex = 0xFFE5E4DF,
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
