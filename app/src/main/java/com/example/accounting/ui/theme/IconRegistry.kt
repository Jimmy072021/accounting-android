package com.example.accounting.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Commute
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalPostOffice
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

data class IconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

object IconRegistry {

    val categoryIconOptions: List<IconOption> = listOf(
        IconOption("restaurant", "餐飲", Icons.Rounded.Restaurant),
        IconOption("coffee", "飲品", Icons.Rounded.Coffee),
        IconOption("commute", "交通", Icons.Rounded.Commute),
        IconOption("shopping_bag", "日用品", Icons.Rounded.ShoppingBag),
        IconOption("sports_esports", "娛樂", Icons.Rounded.SportsEsports),
        IconOption("menu_book", "學習", Icons.AutoMirrored.Rounded.MenuBook),
        IconOption("volunteer_activism", "生活費", Icons.Rounded.VolunteerActivism),
        IconOption("work", "打工", Icons.Rounded.Work),
        IconOption("home", "居住", Icons.Rounded.Home),
        IconOption("medical", "醫療", Icons.Rounded.LocalHospital),
        IconOption("gift", "禮物", Icons.Rounded.Redeem),
        IconOption("travel", "旅行", Icons.Rounded.Flight),
        IconOption("pets", "寵物", Icons.Rounded.Pets),
        IconOption("savings", "儲蓄", Icons.Rounded.Savings),
        IconOption("balance", "打平", Icons.Rounded.Balance),
        IconOption("more_horiz", "其他", Icons.Rounded.MoreHoriz)
    )

    val accountIconOptions: List<IconOption> = listOf(
        IconOption("cash", "現金", Icons.Rounded.Payments),
        IconOption("post_office", "郵局", Icons.Rounded.LocalPostOffice),
        IconOption("bank", "銀行", Icons.Rounded.AccountBalance),
        IconOption("e_wallet", "電子支付", Icons.Rounded.PhoneAndroid),
        IconOption("card", "卡片", Icons.Rounded.CreditCard),
        IconOption("wallet", "錢包", Icons.Rounded.AccountBalanceWallet),
        IconOption("atm", "提款", Icons.Rounded.LocalAtm),
        IconOption("savings", "儲蓄", Icons.Rounded.Savings)
    )

    fun resolve(key: String?): ImageVector = when (key) {
        "restaurant" -> Icons.Rounded.Restaurant
        "coffee" -> Icons.Rounded.Coffee
        "commute" -> Icons.Rounded.Commute
        "bus" -> Icons.Rounded.DirectionsBus
        "shopping_bag" -> Icons.Rounded.ShoppingBag
        "sports_esports" -> Icons.Rounded.SportsEsports
        "menu_book" -> Icons.AutoMirrored.Rounded.MenuBook
        "volunteer_activism" -> Icons.Rounded.VolunteerActivism
        "work" -> Icons.Rounded.Work
        "home" -> Icons.Rounded.Home
        "medical" -> Icons.Rounded.LocalHospital
        "gift" -> Icons.Rounded.Redeem
        "travel" -> Icons.Rounded.Flight
        "pets" -> Icons.Rounded.Pets
        "savings" -> Icons.Rounded.Savings
        "balance" -> Icons.Rounded.Balance
        "cash" -> Icons.Rounded.Payments
        "post_office" -> Icons.Rounded.LocalPostOffice
        "bank" -> Icons.Rounded.AccountBalance
        "e_wallet" -> Icons.Rounded.PhoneAndroid
        "card" -> Icons.Rounded.CreditCard
        "wallet" -> Icons.Rounded.AccountBalanceWallet
        "atm" -> Icons.Rounded.LocalAtm
        "transfer" -> Icons.Rounded.SwapHoriz
        "trending_up" -> Icons.AutoMirrored.Rounded.TrendingUp
        "trending_down" -> Icons.AutoMirrored.Rounded.TrendingDown
        else -> Icons.Rounded.MoreHoriz
    }
}
