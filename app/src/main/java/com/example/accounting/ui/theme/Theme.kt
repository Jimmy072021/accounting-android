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
        return AccountingExtendedColors(
            headerBackground = baseHeader,
            translucentCard = baseTranslucent,
            contentCard = Color(theme.appContentCardHex),
            sageDark = Color(theme.appDarkHex),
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
    // A9：深色模式保留所選莫蘭迪色相，並拉高深底上的強調色明度以符合 WCAG AA 對比
    val darkHeader = lerp(baseHeader, MorandiDarkBackground, 0.32f)
    val darkTranslucent = lerp(baseTranslucent, MorandiDarkBackground, 0.42f)
    val darkAccent = lerp(baseHeader, Color.White, 0.48f)
    return AccountingExtendedColors(
        headerBackground = darkHeader,
        translucentCard = darkTranslucent,
        contentCard = MorandiDarkContentCard,
        sageDark = darkAccent,
        sageLight = MorandiDarkSageLight,
        income = MorandiDarkIncomeGreen,
        expense = MorandiDarkExpenseTerracotta,
        transfer = MorandiDarkTransferBlue,
        balance = MorandiDarkBalanceGold,
        capsuleNavBackground = Color(0xFF1F2420),
        subtleDivider = MorandiDarkOutline,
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
            onPrimary = MorandiDarkBackground,
            primaryContainer = ext.headerBackground,
            onPrimaryContainer = MorandiDarkTextPrimary,
            secondary = ext.sageDark,
            onSecondary = MorandiDarkBackground,
            secondaryContainer = ext.translucentCard,
            onSecondaryContainer = MorandiDarkTextPrimary,
            tertiary = MorandiDarkBalanceGold,
            onTertiary = MorandiDarkBackground,
            background = MorandiDarkBackground,
            onBackground = MorandiDarkTextPrimary,
            surface = MorandiDarkSurface,
            onSurface = MorandiDarkTextPrimary,
            surfaceVariant = ext.contentCard,
            onSurfaceVariant = MorandiDarkTextSecondary,
            outline = ext.subtleDivider,
            error = MorandiDarkExpenseTerracotta,
            onError = MorandiDarkBackground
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
                isAppearanceLightStatusBars = false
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
