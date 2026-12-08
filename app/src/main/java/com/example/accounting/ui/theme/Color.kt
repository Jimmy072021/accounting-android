package com.example.accounting.ui.theme

import androidx.compose.ui.graphics.Color

// ===== 核心莫蘭迪灰綠四色（A10：已調整至符合 WCAG AA >= 4.5:1 對比標準） =====
val MorandiSagePrimary = Color(0xFF5B6D58)       // 主背景 / 頂部區塊（搭白字 CR 5.57:1）
val MorandiSageCard = Color(0xFF4B5C48)          // 半透明卡片底色（搭白字 CR 7.0:1）
val MorandiCreamSurface = Color(0xFFF7F8F5)      // 米白內容卡片
val MorandiPureWhite = Color(0xFFFFFFFF)         // 主畫面底色

// ===== 延伸莫蘭迪中性色 =====
val MorandiSageDark = Color(0xFF425240)          // 深灰綠（強調按鈕、選中狀態、圖示強調色）
val MorandiSageLight = Color(0xFFE9EEE7)         // 極淺灰綠（Chip 底色、進度軌道）
val MorandiTextPrimary = Color(0xFF242B23)       // 主文字（CR > 13:1）
val MorandiTextSecondary = Color(0xFF525B50)     // 次要文字（於米白底 CR 6.65:1）
val MorandiOutline = Color(0xFFDCE2D8)           // 細分隔線與描邊
val MorandiCapsuleNavBg = Color(0xFF2B322A)      // 膠囊導覽列深色底

// ===== 收支語意色（淺色模式：低飽和莫蘭迪調性，全數 >= 5.2:1 對比） =====
val MorandiIncomeGreen = Color(0xFF436B49)       // 收入（深鼠尾草綠，CR 5.76:1）
val MorandiExpenseTerracotta = Color(0xFFA64B41) // 支出 / 透支（深莫蘭迪赤陶紅，CR 5.35:1）
val MorandiTransferBlue = Color(0xFF4A657A)      // 轉帳（深莫蘭迪霧霾藍，CR 5.77:1）
val MorandiBalanceGold = Color(0xFF7E643A)       // 結餘（深莫蘭迪燕麥金，CR 5.26:1）

// ===== A9：深色模式莫蘭迪色盤（夜間低刺眼且對比均 >= 5.5:1） =====
val MorandiDarkBackground = Color(0xFF141715)    // 主畫面深灰綠底
val MorandiDarkSurface = Color(0xFF1C201D)       // 一般表面 / 對話框底色
val MorandiDarkContentCard = Color(0xFF232924)   // 內容卡片底色
val MorandiDarkSageLight = Color(0xFF2E362F)     // 深色 Chip / 進度條軌道
val MorandiDarkOutline = Color(0xFF39433B)       // 深色細分隔線
val MorandiDarkTextPrimary = Color(0xFFEAEFE9)   // 深色主文字（CR > 13:1）
val MorandiDarkTextSecondary = Color(0xFFAAB4A8) // 深色次要文字（CR > 7.5:1）
val MorandiDarkIncomeGreen = Color(0xFF8AC292)   // 深色模式收入
val MorandiDarkExpenseTerracotta = Color(0xFFE5988E) // 深色模式支出
val MorandiDarkTransferBlue = Color(0xFF96B8D1)  // 深色模式轉帳
val MorandiDarkBalanceGold = Color(0xFFD8BE92)   // 深色模式結餘

// ===== 分類與帳戶可選莫蘭迪色盤 =====
val MorandiColorHexOptions: List<Long> = listOf(
    0xFF5B6D58, // 莫蘭迪灰綠
    0xFF4B6D54, // 森林鼠尾草
    0xFF4E6B80, // 霧霾藍
    0xFF4F7370, // 霧青綠
    0xFF946B49, // 燕麥棕
    0xFF856B43, // 奶茶金
    0xFF8F5D68, // 煙燻玫瑰
    0xFF6B6380, // 莫蘭迪薰衣草
    0xFFA64B41, // 赤陶紅
    0xFF6C706A  // 暖岩灰
)
