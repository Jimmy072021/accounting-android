package com.example.accounting.ui.theme

import androidx.compose.ui.graphics.Color

// ===== 核心莫蘭迪灰綠四色 =====
val MorandiSagePrimary = Color(0xFF8A9A86)       // 主背景 / 頂部區塊
val MorandiSageCard = Color(0xFF9BA997)          // 半透明卡片底色
val MorandiCreamSurface = Color(0xFFF7F8F5)      // 米白內容卡片
val MorandiPureWhite = Color(0xFFFFFFFF)         // 主畫面底色

// ===== 延伸莫蘭迪中性色 =====
val MorandiSageDark = Color(0xFF5D6C5A)          // 深灰綠（強調按鈕、選中狀態）
val MorandiSageLight = Color(0xFFE9EEE7)         // 極淺灰綠（Chip 底色、進度軌道）
val MorandiTextPrimary = Color(0xFF2D342C)       // 主文字
val MorandiTextSecondary = Color(0xFF6E776C)     // 次要文字
val MorandiOutline = Color(0xFFE3E7E0)           // 細分隔線與描邊
val MorandiCapsuleNavBg = Color(0xFF2F362E)      // 膠囊導覽列深色底

// ===== 收支語意色（低飽和莫蘭迪調性） =====
val MorandiIncomeGreen = Color(0xFF67896B)       // 收入（鼠尾草深綠）
val MorandiExpenseTerracotta = Color(0xFFC47D72) // 支出 / 透支（莫蘭迪赤陶紅）
val MorandiTransferBlue = Color(0xFF7B92A4)      // 轉帳（莫蘭迪霧霾藍）
val MorandiBalanceGold = Color(0xFFB59E7A)       // 結餘（莫蘭迪燕麥金）

// ===== 分類與帳戶可選莫蘭迪色盤 =====
val MorandiColorHexOptions: List<Long> = listOf(
    0xFF8A9A86, // 莫蘭迪灰綠
    0xFF6E8B74, // 森林鼠尾草
    0xFF7B92A4, // 霧霾藍
    0xFF8CA6A3, // 霧青綠
    0xFFC49A76, // 燕麥棕
    0xFFB59E7A, // 奶茶金
    0xFFB88B94, // 煙燻玫瑰
    0xFF958FA8, // 莫蘭迪薰衣草
    0xFFC47D72, // 赤陶紅
    0xFFA6A9A4  // 暖岩灰
)
