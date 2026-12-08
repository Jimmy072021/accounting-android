package com.example.accounting.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.accounting.security.AppSecurityPreferences
import com.example.accounting.widget.WidgetTheme

@Immutable
data class AccountingExtendedColors(
    val headerBackground: Color = MorandiSagePrimary,
    val translucentCard: Color = MorandiSageCard,
    val headerTabSelectedBackground: Color = MorandiPureWhite,
    val headerTabSelectedContent: Color = MorandiSageDark,
    val background: Color = MorandiPureWhite,
    val surface: Color = MorandiPureWhite,
    val contentCard: Color = MorandiCreamSurface,
    val sageDark: Color = MorandiSageDark,
    val sageLight: Color = MorandiSageLight,
    val income: Color = MorandiIncomeGreen,
    val expense: Color = MorandiExpenseTerracotta,
    val transfer: Color = MorandiTransferBlue,
    val balance: Color = MorandiBalanceGold,
    val capsuleNavBackground: Color = MorandiCapsuleNavBg,
    val subtleDivider: Color = MorandiOutline,
    val isDark: Boolean = false
)

val LocalAccountingColors = staticCompositionLocalOf { AccountingExtendedColors() }

private fun buildExtendedColors(
    theme: WidgetTheme,
    isDark: Boolean
): AccountingExtendedColors {
    val baseHeader = Color(theme.appHeaderHex)
    val baseTranslucent = Color(theme.appTranslucentCardHex)
    if (!isDark) {
        val lightAccent = Color(theme.appDarkHex)
        return AccountingExtendedColors(
            headerBackground = baseHeader,
            translucentCard = baseTranslucent,
            headerTabSelectedBackground = MorandiPureWhite,
            headerTabSelectedContent = lightAccent,
            background = MorandiPureWhite,
            surface = MorandiPureWhite,
            contentCard = Color(theme.appContentCardHex),
            sageDark = lightAccent,
            sageLight = Color(theme.appLightHex),
            income = MorandiIncomeGreen,
            expense = MorandiExpenseTerracotta,
            transfer = MorandiTransferBlue,
            balance = MorandiBalanceGold,
            capsuleNavBackground = Color(theme.appCapsuleNavHex),
            subtleDivider = Color(theme.appOutlineHex),
            isDark = false
        )
    }
    // 深色模式以中性石墨炭黑為底，僅依所選莫蘭迪主題融入極低比例色相以維持和諧不偏濁綠；
    // 表面明度依階層遞增（background < contentCard < surface < sageLight），避免內嵌區塊與彈窗下陷。
    val darkBackground = lerp(MorandiDarkBackground, baseHeader, 0.04f)
    val darkContentCard = lerp(MorandiDarkContentCard, baseHeader, 0.06f)
    val darkSurface = lerp(MorandiDarkSurface, baseHeader, 0.08f)
    val darkSageLight = lerp(MorandiDarkSageLight, baseHeader, 0.16f)
    val darkOutline = lerp(MorandiDarkOutline, baseHeader, 0.12f)
    val darkHeader = lerp(MorandiDarkHeaderBase, baseHeader, 0.48f)
    val darkTranslucent = lerp(darkHeader, MorandiDarkHeaderScrim, 0.38f)
    val darkHeaderTabSelected = lerp(darkHeader, Color.White, 0.14f)
    val darkAccent = lerp(baseHeader, Color.White, 0.56f)
    val darkCapsuleNav = lerp(MorandiDarkCapsuleNavBase, baseHeader, 0.10f)
    return AccountingExtendedColors(
        headerBackground = darkHeader,
        translucentCard = darkTranslucent,
        headerTabSelectedBackground = darkHeaderTabSelected,
        headerTabSelectedContent = Color.White,
        background = darkBackground,
        surface = darkSurface,
        contentCard = darkContentCard,
        sageDark = darkAccent,
        sageLight = darkSageLight,
        income = MorandiDarkIncomeGreen,
        expense = MorandiDarkExpenseTerracotta,
        transfer = MorandiDarkTransferBlue,
        balance = MorandiDarkBalanceGold,
        capsuleNavBackground = darkCapsuleNav,
        subtleDivider = darkOutline,
        isDark = true
    )
}

private fun buildColorScheme(ext: AccountingExtendedColors): ColorScheme =
    if (!ext.isDark) {
        lightColorScheme(
            primary = ext.headerBackground,
            onPrimary = MorandiPureWhite,
            primaryContainer = ext.sageLight,
            onPrimaryContainer = MorandiTextPrimary,
            secondary = ext.sageDark,
            onSecondary = MorandiPureWhite,
            secondaryContainer = ext.translucentCard,
            onSecondaryContainer = MorandiPureWhite,
            tertiary = MorandiBalanceGold,
            onTertiary = MorandiPureWhite,
            background = MorandiPureWhite,
            onBackground = MorandiTextPrimary,
            surface = MorandiPureWhite,
            onSurface = MorandiTextPrimary,
            surfaceVariant = ext.contentCard,
            onSurfaceVariant = MorandiTextSecondary,
            outline = ext.subtleDivider,
            error = MorandiExpenseTerracotta,
            onError = MorandiPureWhite
        )
    } else {
        darkColorScheme(
            primary = ext.sageDark,
            onPrimary = ext.background,
            primaryContainer = ext.headerBackground,
            onPrimaryContainer = MorandiDarkTextPrimary,
            secondary = ext.sageDark,
            onSecondary = ext.background,
            secondaryContainer = ext.translucentCard,
            onSecondaryContainer = MorandiDarkTextPrimary,
            tertiary = MorandiDarkBalanceGold,
            onTertiary = ext.background,
            background = ext.background,
            onBackground = MorandiDarkTextPrimary,
            surface = ext.surface,
            onSurface = MorandiDarkTextPrimary,
            surfaceVariant = ext.contentCard,
            onSurfaceVariant = MorandiDarkTextSecondary,
            surfaceContainerLowest = ext.background,
            surfaceContainerLow = ext.contentCard,
            surfaceContainer = ext.contentCard,
            surfaceContainerHigh = ext.surface,
            surfaceContainerHighest = ext.sageLight,
            outline = ext.subtleDivider,
            outlineVariant = ext.subtleDivider.copy(alpha = 0.65f),
            error = MorandiDarkExpenseTerracotta,
            onError = ext.background
        )
    }

private val AccountingTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

object AccountingTheme {
    val extendedColors: AccountingExtendedColors
        @Composable get() = LocalAccountingColors.current
}

@Composable
fun AccountingTheme(
    theme: WidgetTheme = WidgetTheme.SAGE,
    darkThemeMode: String = AppSecurityPreferences.DARK_MODE_SYSTEM,
    lightStatusBarsWhenLightTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (darkThemeMode) {
        AppSecurityPreferences.DARK_MODE_DARK -> true
        AppSecurityPreferences.DARK_MODE_LIGHT -> false
        else -> systemDark
    }
    val extendedColors = remember(theme, useDarkTheme) {
        buildExtendedColors(theme = theme, isDark = useDarkTheme)
    }
    val colorScheme = remember(extendedColors) { buildColorScheme(extendedColors) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                // U-01：一般頁面頂部為深色莫蘭迪橫幅故維持淺色狀態列文字；
                // 鎖定遮罩／資料庫恢復畫面在淺色模式下背景為白底，需切換深色狀態列文字避免白底白字
                isAppearanceLightStatusBars = lightStatusBarsWhenLightTheme && !useDarkTheme
                isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    CompositionLocalProvider(LocalAccountingColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AccountingTypography,
            content = content
        )
    }
}
