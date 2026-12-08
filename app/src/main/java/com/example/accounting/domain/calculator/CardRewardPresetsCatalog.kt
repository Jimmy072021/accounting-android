package com.example.accounting.domain.calculator

import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.data.local.TaiwanBankCatalog
import com.example.accounting.data.local.model.formatRewardRate
import com.example.accounting.domain.model.CardRewardBasis
import com.example.accounting.domain.model.CardRewardCalcMode
import com.example.accounting.domain.model.CardRewardRounding
import com.example.accounting.domain.model.CardRewardThresholdMode
import com.example.accounting.domain.model.CardRewardType
import com.example.accounting.domain.model.CardType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.NumberFormat
import java.util.Locale

data class CardRewardPreset(
    val id: String,
    val name: String,
    val bankCode: String,
    val bankName: String,
    val cardType: CardType,
    val rewardType: CardRewardType,
    val rewardRatePercent: Double,
    val rewardName: String,
    val rewardCalcMode: CardRewardCalcMode = CardRewardCalcMode.PERCENTAGE,
    val rewardSpendUnit: Long = 0L,
    val rewardUnitsPerSpend: Double = 1.0,
    val rewardMinTxAmount: Long = 0L,
    val rewardMinMonthlySpend: Long = 0L,
    val rewardThresholdMode: CardRewardThresholdMode = CardRewardThresholdMode.FULL_WHEN_MET,
    val rewardBasis: CardRewardBasis = CardRewardBasis.MONTHLY_TOTAL,
    val rewardRounding: CardRewardRounding = CardRewardRounding.ROUND,
    val bonusHighlights: List<String> = emptyList(),
    val exclusions: List<String> = emptyList(),
    val note: String = ""
) {
    fun formatBadge(): String {
        if (rewardType == CardRewardType.NONE) return "無基本回饋"
        return when (rewardCalcMode) {
            CardRewardCalcMode.PERCENTAGE -> {
                val rateStr = "${formatRewardRate(rewardRatePercent)}%"
                if (rewardType == CardRewardType.CASHBACK) {
                    "$rateStr ${rewardName.ifBlank { "現金回饋" }}"
                } else {
                    "$rateStr ${rewardName.ifBlank { "點數回饋" }}"
                }
            }
            CardRewardCalcMode.SPEND_PER_UNIT -> {
                val spendStr = NumberFormat.getNumberInstance(Locale.US).format(rewardSpendUnit)
                val unitStr = formatRewardRate(rewardUnitsPerSpend)
                val suffix = if (rewardType == CardRewardType.CASHBACK) {
                    "元"
                } else {
                    rewardName.ifBlank { "點" }
                }
                "每$$spendStr→$unitStr $suffix"
            }
        }
    }
}

data class CardPresetCatalogSet(
    val schemaVersion: Int,
    val updatedAt: String,
    val updatedLabel: String,
    val presets: List<CardRewardPreset>,
    val isFromRemote: Boolean = false
)

/**
 * 台灣各大發卡銀行（涵蓋主要民營、外商、八大公股、純網銀與郵局）信用卡／簽帳金融卡回饋範本庫。
 * 支援離線內建庫與 GitHub `card_presets.json` 自動同步，新增／編輯卡片時可一鍵套用。
 */
object CardRewardPresetsCatalog {

    const val SUPPORTED_SCHEMA_VERSION = 1
    const val MAX_CATALOG_JSON_BYTES = 256 * 1024 // 256 KB 上限

    private val builtInPresets: List<CardRewardPreset> = listOf(
        // 822 中國信託
        CardRewardPreset(
            id = "ctbc_linepay_debit",
            name = "中信 LINE Pay 簽帳金融卡",
            bankCode = "822",
            bankName = "中國信託",
            cardType = CardType.DEBIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "LINE POINTS",
            rewardBasis = CardRewardBasis.PER_TRANSACTION,
            rewardRounding = CardRewardRounding.ROUND,
            bonusHighlights = listOf("一般消費 1% 無上限", "指定 LINE Pay 加碼合作店家最高 5%～15%"),
            exclusions = listOf("須綁定臺灣 LINE Pay 帳號", "四大超商、全聯／大全聯、SOGO 貴賓廳、歐洲實體不回饋"),
            note = "單筆四捨五入計算，海外消費留意 1.5% 手續費"
        ),
        CardRewardPreset(
            id = "ctbc_linepay_credit",
            name = "中信 LINE Pay 信用卡",
            bankCode = "822",
            bankName = "中國信託",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "LINE POINTS",
            bonusHighlights = listOf("國內一般 1%、海外非歐洲實體 2.8%", "指定 LINE Pay 精選通路專案加碼"),
            exclusions = listOf("四大超商、全聯／大全聯、電信費、稅費、歐洲實體不回饋")
        ),
        CardRewardPreset(
            id = "ctbc_allme_credit",
            name = "中信 ALL ME 卡",
            bankCode = "822",
            bankName = "中國信託",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "中信點",
            bonusHighlights = listOf("一般消費 1%", "中華電信／PChome 等指定通路加碼"),
            exclusions = listOf("超商、全聯／大全聯、稅費與公用事業排除")
        ),
        // 013 國泰世華
        CardRewardPreset(
            id = "cathay_cube_credit",
            name = "國泰 CUBE 信用卡",
            bankCode = "013",
            bankName = "國泰世華",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 3.0,
            rewardName = "小樹點",
            bonusHighlights = listOf("切換「集精選／樂饗購／趣旅行／玩數位」最高 3%（等級越高加碼越多）", "一般非指定消費 0.3%"),
            exclusions = listOf("全聯／大全聯、未切換權益之超商與小額支付、稅費不回饋"),
            note = "若主要刷一般消費而非權益通路，可自行改為 0.3%"
        ),
        CardRewardPreset(
            id = "cathay_cube_debit",
            name = "國泰 CUBE 簽帳金融卡",
            bankCode = "013",
            bankName = "國泰世華",
            cardType = CardType.DEBIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 0.3,
            rewardName = "小樹點",
            bonusHighlights = listOf("一般消費 0.3% 小樹點", "特定年輕客群或海外活動享專案加碼"),
            exclusions = listOf("四大超商、全聯／大全聯、稅款與自動加值排除")
        ),
        // 808 玉山銀行
        CardRewardPreset(
            id = "esun_unicard_credit",
            name = "玉山 Unicard",
            bankCode = "808",
            bankName = "玉山銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "玉山 e point",
            bonusHighlights = listOf("一般消費 1%", "百大特店切換方案最高 3.5%～4.5%"),
            exclusions = listOf("四大超商、全聯／大全聯、麥當勞等小額支付與稅費排除")
        ),
        CardRewardPreset(
            id = "esun_ubear_credit",
            name = "玉山 U Bear 信用卡",
            bankCode = "808",
            bankName = "玉山銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.0,
            rewardName = "現金回饋",
            bonusHighlights = listOf("國內外一般 1%", "指定網購／行動支付最高 3%、影音娛樂加碼"),
            exclusions = listOf("超商、全聯／大全聯、小額支付與稅費不回饋")
        ),
        CardRewardPreset(
            id = "esun_kumamon_credit",
            name = "玉山熊本熊卡",
            bankCode = "808",
            bankName = "玉山銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.0,
            rewardName = "現金回饋",
            bonusHighlights = listOf("一般消費 1%", "日本消費與指定日系通路享加碼與免手續費優惠"),
            exclusions = listOf("超商、全聯、小額支付、稅款與公用事業排除")
        ),
        // 812 台新銀行
        CardRewardPreset(
            id = "taishin_solar_rose_credit",
            name = "台新太陽／玫瑰卡（切換刷）",
            bankCode = "812",
            bankName = "台新銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 3.3,
            rewardName = "台新 Point",
            bonusHighlights = listOf("切換「天天刷／大筆刷／好饗刷」指定通路最高 3.3%", "一般非指定消費 0.3%"),
            exclusions = listOf("未走專案之超商、全聯／大全聯、稅費與保費排除")
        ),
        CardRewardPreset(
            id = "taishin_gogo_credit",
            name = "台新 @GoGo 信用卡",
            bankCode = "812",
            bankName = "台新銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "台新 Point",
            bonusHighlights = listOf("一般消費依權益計點", "指定行動支付與精選網購享高回饋加碼"),
            exclusions = listOf("超商（非台新 Pay 專案）、全聯／大全聯、稅費不回饋")
        ),
        CardRewardPreset(
            id = "taishin_richart_debit",
            name = "台新 Richart 綠狗簽帳金融卡",
            bankCode = "812",
            bankName = "台新銀行",
            cardType = CardType.DEBIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.5,
            rewardName = "現金回饋",
            bonusHighlights = listOf("國內外一般消費 0.5% 現金回饋"),
            exclusions = listOf("四大超商、全聯／大全聯、電信代扣繳與稅費排除")
        ),
        // 012 台北富邦
        CardRewardPreset(
            id = "fubon_j_credit",
            name = "台北富邦 J 卡",
            bankCode = "012",
            bankName = "台北富邦",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "LINE POINTS",
            bonusHighlights = listOf("國內一般 1%", "日韓泰旅遊最高 3%～6% 加碼"),
            exclusions = listOf("四大超商、全聯／大全聯、稅費、醫療與多數保費排除")
        ),
        CardRewardPreset(
            id = "fubon_momo_credit",
            name = "富邦 momo 聯名卡",
            bankCode = "012",
            bankName = "台北富邦",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "momo 幣",
            bonusHighlights = listOf("站外一般消費 1%", "momo 購物網最高 3%～7%"),
            exclusions = listOf("四大超商、全聯／大全聯、稅費與公用事業排除")
        ),
        CardRewardPreset(
            id = "fubon_debit",
            name = "台北富邦簽帳金融卡",
            bankCode = "012",
            bankName = "台北富邦",
            cardType = CardType.DEBIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.5,
            rewardName = "現金回饋",
            bonusHighlights = listOf("一般刷卡消費基礎現金回饋（依當期活動公告）"),
            exclusions = listOf("四大超商、全聯／大全聯、稅費與自動加值排除")
        ),
        // 807 永豐銀行
        CardRewardPreset(
            id = "sinopac_dawho_credit",
            name = "永豐 DAWHO 大戶現金回饋卡",
            bankCode = "807",
            bankName = "永豐銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 2.0,
            rewardName = "現金回饋",
            bonusHighlights = listOf("大戶等級國內 2%、海外 3%", "七大指定通路（外送／旅遊／影音等）最高 7%"),
            exclusions = listOf("全聯／大全聯、四大超商、小額支付與歐洲實體商店排除")
        ),
        CardRewardPreset(
            id = "sinopac_dawho_debit",
            name = "永豐 DAWHO 簽帳金融卡",
            bankCode = "807",
            bankName = "永豐銀行",
            cardType = CardType.DEBIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.6,
            rewardName = "現金回饋",
            bonusHighlights = listOf("國內一般消費 0.6%、海外 1.5%（依大戶等級）"),
            exclusions = listOf("四大超商、全聯／大全聯、歐洲實體與稅費排除")
        ),
        // 810 星展 / 081 滙豐 / 052 渣打
        CardRewardPreset(
            id = "dbs_eco_credit",
            name = "星展 eco 永續卡",
            bankCode = "810",
            bankName = "星展銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.2,
            rewardName = "現金積點",
            bonusHighlights = listOf("國內一般 1.2% 無上限", "日韓泰星美洲指定海外最高 5%"),
            exclusions = listOf("超商、全聯、小額支付、歐洲實體消費與稅費排除")
        ),
        CardRewardPreset(
            id = "hsbc_cashback_credit",
            name = "滙豐現金回饋御璽卡",
            bankCode = "081",
            bankName = "滙豐銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.22,
            rewardName = "現金積點",
            bonusHighlights = listOf("國內 1.22%、海外 2.22% 無上限"),
            exclusions = listOf("四大超商、全聯、小額支付、稅款與保費排除")
        ),
        CardRewardPreset(
            id = "scb_linebank_credit",
            name = "渣打 LINE Bank 聯名卡",
            bankCode = "052",
            bankName = "渣打銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.0,
            rewardName = "現金回饋",
            bonusHighlights = listOf("國內一般 1%、海外 2.5% 無上限"),
            exclusions = listOf("超商、全聯、小額支付、稅費與儲值排除")
        ),
        // 803 聯邦
        CardRewardPreset(
            id = "ubot_jihe_credit",
            name = "聯邦吉鶴卡",
            bankCode = "803",
            bankName = "聯邦銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.0,
            rewardName = "現金回饋",
            bonusHighlights = listOf("國內一般 1% 無上限", "日本消費與指定日系名店加碼"),
            exclusions = listOf("四大超商、全聯、速食店、停車場與稅費排除")
        ),
        CardRewardPreset(
            id = "ubot_line_credit",
            name = "聯邦賴點卡",
            bankCode = "803",
            bankName = "聯邦銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "LINE POINTS",
            bonusHighlights = listOf("國內一般 1%、海外 2.3%（達偶發條件加碼）"),
            exclusions = listOf("四大超商、全聯、小額支付與歐盟部分實體排除")
        ),
        // 八大公股銀行
        CardRewardPreset(
            id = "mega_esecond_credit",
            name = "兆豐 e 秒刷鈦金卡",
            bankCode = "017",
            bankName = "兆豐銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.5,
            rewardName = "現金回饋",
            bonusHighlights = listOf("一般消費 0.5%", "國內外網購最高 3%"),
            exclusions = listOf("全聯／大全聯、超商、台灣 Pay 繳稅費與公用事業排除")
        ),
        CardRewardPreset(
            id = "first_ileo_credit",
            name = "第一銀行 iLEO 信用卡",
            bankCode = "007",
            bankName = "第一銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.5,
            rewardName = "現金回饋",
            bonusHighlights = listOf("一般消費 0.5%", "指定行動支付／海外通路最高 2%～3%"),
            exclusions = listOf("2026 信用卡與簽帳卡同步排除小額支付（超商、速食、停車）與歐洲實體")
        ),
        CardRewardPreset(
            id = "hncb_sny_credit",
            name = "華南 SnY 信用卡",
            bankCode = "008",
            bankName = "華南銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.0,
            rewardName = "現金回饋",
            bonusHighlights = listOf("指定網購與行動支付達門檻享高回饋"),
            exclusions = listOf("四大超商、全聯、小額支付與台灣 Pay 繳稅費排除")
        ),
        CardRewardPreset(
            id = "tcb_kanahei_credit",
            name = "合庫卡娜赫拉聯名卡",
            bankCode = "006",
            bankName = "合作金庫",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.0,
            rewardName = "現金回饋",
            bonusHighlights = listOf("國內一般 1%、海外 2%（指定行動支付另享加碼）"),
            exclusions = listOf("四大超商、全聯、稅款規費與自動加值排除")
        ),
        CardRewardPreset(
            id = "chb_mylo_credit",
            name = "彰銀 My 樂現金回饋卡",
            bankCode = "009",
            bankName = "彰化銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.5,
            rewardName = "現金回饋",
            bonusHighlights = listOf("一般消費 0.5%", "指定 6 大行動支付登錄享高回饋"),
            exclusions = listOf("超商、全聯、稅款與公用事業排除")
        ),
        CardRewardPreset(
            id = "bot_travel_credit",
            name = "臺灣銀行鈦金商旅卡",
            bankCode = "004",
            bankName = "臺灣銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.6,
            rewardName = "現金回饋",
            bonusHighlights = listOf("國內一般 0.6%、海外外幣 1.5%"),
            exclusions = listOf("超商、全聯、稅費、公用事業與台灣 Pay 繳費排除")
        ),
        CardRewardPreset(
            id = "landbank_icash_credit",
            name = "土地銀行 icash 聯名鈦金卡",
            bankCode = "005",
            bankName = "土地銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.0,
            rewardName = "現金回饋",
            bonusHighlights = listOf("一般消費 1% 現金回饋"),
            exclusions = listOf("四大超商、全聯、稅費與自動加值排除")
        ),
        CardRewardPreset(
            id = "tbb_sustain_credit",
            name = "臺灣企銀永續生活悠遊卡",
            bankCode = "050",
            bankName = "臺灣企銀",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.5,
            rewardName = "現金回饋",
            bonusHighlights = listOf("搭配 Hokii 數位帳戶國內最高 2.5%、海外最高 3.5%"),
            exclusions = listOf("超商、全聯、小額支付與稅費排除")
        ),
        // 其他民營銀行
        CardRewardPreset(
            id = "skbank_universe_credit",
            name = "新光寰宇現金回饋卡",
            bankCode = "103",
            bankName = "新光銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.0,
            rewardName = "現金點數",
            bonusHighlights = listOf("國內一般 1%", "指定行動支付與海外最高 3%"),
            exclusions = listOf("2026 全面排除全聯／大全聯、超商與稅費")
        ),
        CardRewardPreset(
            id = "feib_family_credit",
            name = "遠東商銀樂家+卡",
            bankCode = "805",
            bankName = "遠東商銀",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.5,
            rewardName = "現金回饋",
            bonusHighlights = listOf("親子、寵物、指定超市量販享加碼回饋"),
            exclusions = listOf("四大超商、小額支付、稅款與自動加值排除")
        ),
        CardRewardPreset(
            id = "kgi_mobuy_credit",
            name = "凱基魔 BUY 悠遊鈦金卡",
            bankCode = "809",
            bankName = "凱基銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 0.7,
            rewardName = "現金點",
            bonusHighlights = listOf("指定行動支付登錄達門檻最高 4%"),
            exclusions = listOf("超商、全聯、稅款與公用事業排除")
        ),
        CardRewardPreset(
            id = "yuanta_diamond_credit",
            name = "元大鑽金智富卡",
            bankCode = "806",
            bankName = "元大銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.2,
            rewardName = "現金回饋",
            bonusHighlights = listOf("國內 1.2%、海外 2.2% 無上限"),
            exclusions = listOf("四大超商、全聯、小額支付與稅費排除")
        ),
        CardRewardPreset(
            id = "scsb_minions_credit",
            name = "上海商銀小小兵回饋卡",
            bankCode = "011",
            bankName = "上海商銀",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.234,
            rewardName = "現金回饋",
            bonusHighlights = listOf("國內 1.234%、海外 2.234%"),
            exclusions = listOf("超商、全聯、稅款、公用事業與自動加值排除")
        ),
        CardRewardPreset(
            id = "rakuten_pandaj_credit",
            name = "樂天 Panda J 卡",
            bankCode = "826",
            bankName = "樂天銀行",
            cardType = CardType.CREDIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.5,
            rewardName = "刷卡金",
            bonusHighlights = listOf("日本／韓國／泰國旅遊實體與航空加碼"),
            exclusions = listOf("四大超商、全聯、稅款與小額支付排除")
        ),
        // 純網銀與郵局簽帳金融卡
        CardRewardPreset(
            id = "linebank_fastpoint_debit",
            name = "LINE Bank 快點卡（簽帳金融卡）",
            bankCode = "824",
            bankName = "LINE Bank",
            cardType = CardType.DEBIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 1.0,
            rewardName = "LINE POINTS",
            bonusHighlights = listOf("一般消費依當期公告基礎點數", "指定週末／行動支付通路專案加碼"),
            exclusions = listOf("四大超商、全聯／大全聯、稅費、水電瓦斯、電信代扣繳與自動加值排除")
        ),
        CardRewardPreset(
            id = "nextbank_card_debit",
            name = "將來銀行將將卡（簽帳金融卡）",
            bankCode = "823",
            bankName = "將來銀行",
            cardType = CardType.DEBIT,
            rewardType = CardRewardType.POINTS,
            rewardRatePercent = 0.5,
            rewardName = "N 點",
            bonusHighlights = listOf("一般消費 0.5% N 點無上限", "指定海外與行動支付專案加碼"),
            exclusions = listOf("超商、全聯／大全聯、小額支付、稅費與儲值排除")
        ),
        CardRewardPreset(
            id = "obank_debit",
            name = "王道銀行簽帳金融卡",
            bankCode = "048",
            bankName = "王道銀行",
            cardType = CardType.DEBIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 1.0,
            rewardName = "現金回饋",
            bonusHighlights = listOf("一般消費 1% 現金回饋無上限", "指定行動支付／聯名卡另享加碼"),
            exclusions = listOf("超商、全聯、小額支付、稅款、公用事業與儲值排除")
        ),
        CardRewardPreset(
            id = "post_visa_debit",
            name = "中華郵政 VISA 金融卡",
            bankCode = "700",
            bankName = "中華郵政",
            cardType = CardType.DEBIT,
            rewardType = CardRewardType.CASHBACK,
            rewardRatePercent = 0.5,
            rewardName = "現金回饋",
            rewardBasis = CardRewardBasis.PER_TRANSACTION,
            rewardRounding = CardRewardRounding.ROUND,
            bonusHighlights = listOf("一般消費 0.5%（單筆四捨五入，當期指定行動支付另享活動）"),
            exclusions = listOf("超商、全聯、稅款罰單、水電瓦斯、電信費、學費與儲值排除")
        )
    )

    val builtInCatalog: CardPresetCatalogSet = CardPresetCatalogSet(
        schemaVersion = SUPPORTED_SCHEMA_VERSION,
        updatedAt = "2026-12-07",
        updatedLabel = "2026 全台灣各銀行熱門卡回饋庫（內建）",
        presets = builtInPresets,
        isFromRemote = false
    )

    private val _activeCatalog = MutableStateFlow(builtInCatalog)
    val activeCatalog: StateFlow<CardPresetCatalogSet> = _activeCatalog.asStateFlow()

    fun applyCatalog(catalog: CardPresetCatalogSet) {
        if (catalog.presets.isNotEmpty()) {
            _activeCatalog.value = catalog
        }
    }

    fun resetToBuiltIn() {
        _activeCatalog.value = builtInCatalog
    }

    fun search(
        query: String = "",
        bankCodeFilter: String? = null,
        cardTypeFilter: CardType? = null
    ): List<CardRewardPreset> {
        val all = _activeCatalog.value.presets
        val cleanQuery = query.trim()
        val cleanBank = bankCodeFilter?.trim().orEmpty()
        return all.filter { preset ->
            val typeOk = cardTypeFilter == null || preset.cardType == cardTypeFilter
            val bankOk = cleanBank.isEmpty() || preset.bankCode == cleanBank
            val queryOk = cleanQuery.isEmpty() ||
                preset.name.contains(cleanQuery, ignoreCase = true) ||
                preset.bankName.contains(cleanQuery, ignoreCase = true) ||
                preset.bankCode.contains(cleanQuery, ignoreCase = true) ||
                preset.rewardName.contains(cleanQuery, ignoreCase = true) ||
                preset.bonusHighlights.any { it.contains(cleanQuery, ignoreCase = true) }
            typeOk && bankOk && queryOk
        }
    }

    /**
     * 安全解析 GitHub `card_presets.json` 卡片回饋範本檔。
     */
    fun parseCatalogJson(
        rawJson: String,
        isFromRemote: Boolean = true
    ): Result<CardPresetCatalogSet> = runCatching {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_CATALOG_JSON_BYTES) {
            "卡片範本檔超過 256 KB 上限，已拒絕載入"
        }
        val root = FullBackupSerializer.parseJsonObject(rawJson)
        val schemaVersion = (root["schemaVersion"] as? Number)?.toInt() ?: 1
        require(schemaVersion in 1..SUPPORTED_SCHEMA_VERSION) {
            "不支援的卡片範本格式版本（schemaVersion=$schemaVersion）"
        }

        val updatedAt = (root["updatedAt"] as? String)?.trim()?.take(20).orEmpty().ifBlank { "2026-01-01" }
        val updatedLabel = (root["updatedLabel"] as? String)?.trim()?.take(80).orEmpty()
            .ifBlank { "台灣各銀行卡片回饋庫（雲端）" }

        val rawList = (root["cardPresets"] as? List<*>)
            ?: (root["cards"] as? List<*>)
            ?: error("卡片範本檔缺少 cardPresets 陣列")

        val parsedPresets = rawList.mapIndexedNotNull { idx, item ->
            val obj = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val name = (obj["name"] as? String)?.trim()?.take(36).orEmpty()
            if (name.isBlank()) return@mapIndexedNotNull null

            val id = (obj["id"] as? String)?.trim()?.take(48).orEmpty().ifBlank { "card_$idx" }
            val bankCode = (obj["bankCode"] as? String)?.trim()?.filter { it.isDigit() }?.take(5).orEmpty()
            val catalogBankName = TaiwanBankCatalog.banks.firstOrNull { it.code == bankCode }?.name.orEmpty()
            val bankName = (obj["bankName"] as? String)?.trim()?.take(24).orEmpty()
                .ifBlank { catalogBankName.ifBlank { "其他銀行" } }

            val cardTypeRaw = (obj["cardType"] as? String)?.trim()?.uppercase().orEmpty()
            val cardType = when (cardTypeRaw) {
                "DEBIT", "簽帳卡", "簽帳金融卡" -> CardType.DEBIT
                else -> CardType.CREDIT
            }

            val rewardTypeRaw = (obj["rewardType"] as? String)?.trim()?.uppercase().orEmpty()
            val rewardType = when (rewardTypeRaw) {
                "CASHBACK", "現金", "現金回饋" -> CardRewardType.CASHBACK
                "POINTS", "點數", "點數回饋" -> CardRewardType.POINTS
                "NONE", "無" -> CardRewardType.NONE
                else -> CardRewardType.CASHBACK
            }

            val rawRate = (obj["rewardRatePercent"] as? Number)?.toDouble()
                ?: (obj["rewardRatePercent"] as? String)?.toDoubleOrNull()
                ?: 0.0
            val rewardRate = if (rewardType == CardRewardType.NONE || !rawRate.isFinite()) {
                0.0
            } else {
                rawRate.coerceIn(0.0, 100.0)
            }

            val rewardName = (obj["rewardName"] as? String)?.trim()?.take(20).orEmpty()
                .ifBlank {
                    when (rewardType) {
                        CardRewardType.CASHBACK -> "現金回饋"
                        CardRewardType.POINTS -> "點數回饋"
                        CardRewardType.NONE -> ""
                    }
                }

            val calcModeRaw = (obj["rewardCalcMode"] as? String)?.trim()?.uppercase().orEmpty()
            val rewardCalcMode = when (calcModeRaw) {
                "SPEND_PER_UNIT", "PER_SPEND", "滿額給點" -> CardRewardCalcMode.SPEND_PER_UNIT
                else -> CardRewardCalcMode.PERCENTAGE
            }
            val spendUnit = ((obj["rewardSpendUnit"] as? Number)?.toLong()
                ?: (obj["rewardSpendUnit"] as? String)?.toLongOrNull()
                ?: 0L).coerceIn(0L, 1_000_000L)
            val unitsPerSpend = ((obj["rewardUnitsPerSpend"] as? Number)?.toDouble()
                ?: (obj["rewardUnitsPerSpend"] as? String)?.toDoubleOrNull()
                ?: 1.0).takeIf { it.isFinite() }?.coerceIn(0.0, 100_000.0) ?: 1.0
            val minTxAmount = ((obj["rewardMinTxAmount"] as? Number)?.toLong()
                ?: (obj["rewardMinTxAmount"] as? String)?.toLongOrNull()
                ?: 0L).coerceIn(0L, 10_000_000L)
            val minMonthlySpend = ((obj["rewardMinMonthlySpend"] as? Number)?.toLong()
                ?: (obj["rewardMinMonthlySpend"] as? String)?.toLongOrNull()
                ?: 0L).coerceIn(0L, 100_000_000L)
            val thresholdModeRaw = (obj["rewardThresholdMode"] as? String)?.trim()?.uppercase().orEmpty()
            val rewardThresholdMode = when (thresholdModeRaw) {
                "EXCESS_ONLY", "超額" -> CardRewardThresholdMode.EXCESS_ONLY
                else -> CardRewardThresholdMode.FULL_WHEN_MET
            }
            val basisRaw = (obj["rewardBasis"] as? String)?.trim()?.uppercase().orEmpty()
            val rewardBasis = when (basisRaw) {
                "PER_TRANSACTION", "PER_TX", "單筆", "單筆計算" -> CardRewardBasis.PER_TRANSACTION
                "MONTHLY_TOTAL", "MONTHLY", "整月", "整月計算" -> CardRewardBasis.MONTHLY_TOTAL
                else -> if (rewardCalcMode == CardRewardCalcMode.SPEND_PER_UNIT) {
                    CardRewardBasis.PER_TRANSACTION
                } else {
                    CardRewardBasis.MONTHLY_TOTAL
                }
            }
            val roundingRaw = (obj["rewardRounding"] as? String)?.trim()?.uppercase().orEmpty()
            val rewardRounding = when (roundingRaw) {
                "FLOOR", "無條件捨去" -> CardRewardRounding.FLOOR
                else -> CardRewardRounding.ROUND
            }

            val bonusHighlights = ((obj["bonusHighlights"] as? List<*>) ?: emptyList<Any?>())
                .mapNotNull { (it as? String)?.trim()?.take(180)?.takeIf(String::isNotEmpty) }
                .take(8)
            val exclusions = ((obj["exclusions"] as? List<*>) ?: emptyList<Any?>())
                .mapNotNull { (it as? String)?.trim()?.take(180)?.takeIf(String::isNotEmpty) }
                .take(8)
            val note = (obj["note"] as? String)?.trim()?.take(200).orEmpty()

            CardRewardPreset(
                id = id,
                name = name,
                bankCode = bankCode,
                bankName = bankName,
                cardType = cardType,
                rewardType = rewardType,
                rewardRatePercent = rewardRate,
                rewardName = rewardName,
                rewardCalcMode = rewardCalcMode,
                rewardSpendUnit = spendUnit,
                rewardUnitsPerSpend = unitsPerSpend,
                rewardMinTxAmount = minTxAmount,
                rewardMinMonthlySpend = minMonthlySpend,
                rewardThresholdMode = rewardThresholdMode,
                rewardBasis = rewardBasis,
                rewardRounding = rewardRounding,
                bonusHighlights = bonusHighlights,
                exclusions = exclusions,
                note = note
            )
        }.take(200)

        require(parsedPresets.isNotEmpty()) {
            "卡片範本檔未包含任何有效卡片（cardPresets 不可為空）"
        }

        CardPresetCatalogSet(
            schemaVersion = schemaVersion,
            updatedAt = updatedAt,
            updatedLabel = updatedLabel,
            presets = parsedPresets,
            isFromRemote = isFromRemote
        )
    }
}
