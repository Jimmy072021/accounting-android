package com.example.accounting.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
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
    val subtleDivider: Color = MorandiOutline
)

val LocalAccountingColors = staticCompositionLocalOf { AccountingExtendedColors() }

private fun buildExtendedColors(theme: WidgetTheme): AccountingExtendedColors =
    AccountingExtendedColors(
        headerBackground = Color(theme.appHeaderHex),
        translucentCard = Color(theme.appTranslucentCardHex),
        contentCard = Color(theme.appContentCardHex),
        sageDark = Color(theme.appDarkHex),
        sageLight = Color(theme.appLightHex),
        income = MorandiIncomeGreen,
        expense = MorandiExpenseTerracotta,
        transfer = MorandiTransferBlue,
        balance = MorandiBalanceGold,
        capsuleNavBackground = Color(theme.appCapsuleNavHex),
        subtleDivider = Color(theme.appOutlineHex)
    )

private fun buildColorScheme(ext: AccountingExtendedColors) = lightColorScheme(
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
    content: @Composable () -> Unit
) {
    val extendedColors = remember(theme) { buildExtendedColors(theme) }
    val colorScheme = remember(extendedColors) { buildColorScheme(extendedColors) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = true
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
