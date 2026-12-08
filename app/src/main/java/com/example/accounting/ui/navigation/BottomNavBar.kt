package com.example.accounting.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accounting.R
import com.example.accounting.ui.theme.AccountingTheme

enum class AppDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val label: String,
    val icon: ImageVector
) {
    HOME("home", R.string.nav_home, "明細", Icons.AutoMirrored.Rounded.ReceiptLong),
    CHART("chart", R.string.nav_chart, "圖表", Icons.Rounded.PieChart),
    ACCOUNT("account", R.string.nav_account, "帳戶", Icons.Rounded.AccountBalanceWallet),
    SETTINGS("settings", R.string.nav_settings, "設定", Icons.Rounded.Settings)
}

@Composable
fun FloatingCapsuleBottomBar(
    currentRoute: String?,
    showAddButton: Boolean,
    isNavBarVisible: Boolean,
    onRevealNavBar: () -> Unit,
    onNavigate: (AppDestination) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    onNavBarFocusChanged: (Boolean) -> Unit = {}
) {
    val ext = AccountingTheme.extendedColors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 僅在「明細」頁面顯示置中藥丸型按鈕「+ 記一筆」
        AnimatedVisibility(
            visible = showAddButton,
            enter = fadeIn(tween(180)) + expandVertically(tween(200), expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(180), shrinkTowards = Alignment.Bottom)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(50),
                    color = ext.headerBackground,
                    border = if (ext.isDark) {
                        BorderStroke(1.dp, ext.sageDark.copy(alpha = 0.32f))
                    } else {
                        null
                    },
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.action_quick_add),
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_quick_add),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
                Spacer(modifier = Modifier.height(if (isNavBarVisible) 10.dp else 6.dp))
            }
        }

        // 自動隱藏的圓角膠囊型 4 分頁導覽列
        AnimatedVisibility(
            visible = isNavBarVisible,
            enter = fadeIn(tween(220)) +
                expandVertically(tween(240), expandFrom = Alignment.Bottom) +
                slideInVertically(tween(240)) { it / 2 },
            exit = fadeOut(tween(220)) +
                shrinkVertically(tween(240), shrinkTowards = Alignment.Bottom) +
                slideOutVertically(tween(240)) { it / 2 }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onNavBarFocusChanged(it.hasFocus) }
                    .shadow(elevation = 10.dp, shape = RoundedCornerShape(32.dp), clip = false)
                    .clip(RoundedCornerShape(32.dp))
                    .background(ext.capsuleNavBackground)
                    .then(
                        if (ext.isDark) {
                            Modifier.border(
                                width = 1.dp,
                                color = ext.subtleDivider.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(32.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppDestination.entries.forEach { destination ->
                    val isSelected = currentRoute == destination.route
                    val label = stringResource(destination.labelRes)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                when {
                                    !isSelected -> Color.Transparent
                                    ext.isDark -> ext.sageDark.copy(alpha = 0.22f)
                                    else -> ext.headerBackground.copy(alpha = 0.36f)
                                }
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = label
                            }
                            .clickable(role = Role.Tab) { onNavigate(destination) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }
        }

        // 導覽列隱藏時顯示極簡上拉／點擊喚出小把手，觸控區滿足 48dp 無障礙規範
        val revealNavBarDesc = stringResource(R.string.cd_reveal_nav_bar)
        AnimatedVisibility(
            visible = !isNavBarVisible,
            enter = fadeIn(tween(200)) + expandVertically(tween(200), expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(160), shrinkTowards = Alignment.Bottom)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dragAmount ->
                            if (dragAmount < -6f) {
                                onRevealNavBar()
                            }
                        }
                    }
                    .semantics { contentDescription = revealNavBarDesc }
                    .clickable(role = Role.Button, onClick = onRevealNavBar),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ext.capsuleNavBackground.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
