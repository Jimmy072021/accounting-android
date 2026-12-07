package com.example.accounting.data.local

data class TaiwanBankInfo(
    val code: String,
    val name: String,
    val colorHex: Long,
    val aliases: List<String> = emptyList()
)

object TaiwanBankCatalog {

    val banks: List<TaiwanBankInfo> = listOf(
        TaiwanBankInfo("004", "臺灣銀行", 0xFF7B92A4, listOf("台銀", "台灣銀行")),
        TaiwanBankInfo("005", "土地銀行", 0xFF6E8B74, listOf("土銀")),
        TaiwanBankInfo("006", "合作金庫", 0xFF8A9A86, listOf("合庫")),
        TaiwanBankInfo("007", "第一銀行", 0xFF67896B, listOf("一銀")),
        TaiwanBankInfo("008", "華南銀行", 0xFFC47D72, listOf("華銀")),
        TaiwanBankInfo("009", "彰化銀行", 0xFFB59E7A, listOf("彰銀")),
        TaiwanBankInfo("011", "上海商銀", 0xFF958FA8, listOf("上海銀行")),
        TaiwanBankInfo("012", "台北富邦", 0xFF7B92A4, listOf("富邦", "富邦銀行")),
        TaiwanBankInfo("013", "國泰世華", 0xFF67896B, listOf("國泰", "國泰銀行")),
        TaiwanBankInfo("016", "高雄銀行", 0xFF8CA6A3),
        TaiwanBankInfo("017", "兆豐銀行", 0xFF958FA8, listOf("兆豐")),
        TaiwanBankInfo("021", "花旗銀行", 0xFF7B92A4, listOf("花旗")),
        TaiwanBankInfo("048", "王道銀行", 0xFFC49A76, listOf("王道", "O-Bank")),
        TaiwanBankInfo("050", "臺灣企銀", 0xFFB59E7A, listOf("台企銀", "台灣企銀")),
        TaiwanBankInfo("052", "渣打銀行", 0xFF6E8B74, listOf("渣打")),
        TaiwanBankInfo("053", "台中銀行", 0xFF8CA6A3, listOf("台中商銀")),
        TaiwanBankInfo("054", "京城銀行", 0xFF8A9A86),
        TaiwanBankInfo("081", "滙豐銀行", 0xFFC47D72, listOf("匯豐", "HSBC")),
        TaiwanBankInfo("101", "瑞興銀行", 0xFFA6A9A4),
        TaiwanBankInfo("102", "華泰銀行", 0xFFB59E7A),
        TaiwanBankInfo("103", "新光銀行", 0xFFC47D72, listOf("新光")),
        TaiwanBankInfo("108", "陽信銀行", 0xFF6E8B74, listOf("陽信")),
        TaiwanBankInfo("118", "板信銀行", 0xFF7B92A4, listOf("板信")),
        TaiwanBankInfo("147", "三信商銀", 0xFF8CA6A3),
        TaiwanBankInfo("700", "中華郵政", 0xFF6E8B74, listOf("郵局", "郵政")),
        TaiwanBankInfo("803", "聯邦銀行", 0xFF7B92A4, listOf("聯邦")),
        TaiwanBankInfo("805", "遠東商銀", 0xFFC49A76, listOf("遠銀", "遠東銀行")),
        TaiwanBankInfo("806", "元大銀行", 0xFF7B92A4, listOf("元大")),
        TaiwanBankInfo("807", "永豐銀行", 0xFFC47D72, listOf("永豐", "大戶")),
        TaiwanBankInfo("808", "玉山銀行", 0xFF67896B, listOf("玉山")),
        TaiwanBankInfo("809", "凱基銀行", 0xFF958FA8, listOf("凱基")),
        TaiwanBankInfo("810", "星展銀行", 0xFFC47D72, listOf("星展", "DBS")),
        TaiwanBankInfo("812", "台新銀行", 0xFFB88B94, listOf("台新", "Richart")),
        TaiwanBankInfo("816", "安泰銀行", 0xFF8CA6A3, listOf("安泰")),
        TaiwanBankInfo("822", "中國信託", 0xFF6E8B74, listOf("中信", "CTBC")),
        TaiwanBankInfo("823", "將來銀行", 0xFFB59E7A, listOf("將來", "Next Bank")),
        TaiwanBankInfo("824", "LINE Bank", 0xFF67896B, listOf("連線銀行", "linebank")),
        TaiwanBankInfo("826", "樂天銀行", 0xFFC47D72, listOf("樂天"))
    )

    fun search(query: String): List<TaiwanBankInfo> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return banks
        return banks.filter { bank ->
            bank.code.contains(trimmed, ignoreCase = true) ||
                bank.name.contains(trimmed, ignoreCase = true) ||
                bank.aliases.any { it.contains(trimmed, ignoreCase = true) }
        }
    }
}
