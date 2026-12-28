package com.example.accounting.domain.calculator

import com.example.accounting.data.backup.FullBackupSerializer
import com.example.accounting.data.local.TaiwanBankCatalog
import com.example.accounting.domain.util.DateAndCurrencyUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

data class RewardExclusionGroup(
    val id: String,
    val title: String,
    val badge: String,
    val summary: String,
    val examples: String,
    val keywords: List<String>,
    val hint: String
)

data class RewardExclusionMatch(
    val group: RewardExclusionGroup,
    val matchedKeyword: String
)

data class BankSpecificRewardRule(
    val bank: String,
    val bankCodes: List<String> = emptyList(),
    val note: String = "",
    val rewarded: List<String> = emptyList(),
    val excluded: List<String> = emptyList()
)

data class RewardExclusionRuleSet(
    val schemaVersion: Int,
    val updatedAt: String,
    val updatedLabel: String,
    val coveredIssuers: List<String> = emptyList(),
    val bankNotes: List<String>,
    val bankSpecificNotes: List<BankSpecificRewardRule> = emptyList(),
    val rewardedGroups: List<RewardExclusionGroup> = emptyList(),
    val groups: List<RewardExclusionGroup>,
    val isFromRemote: Boolean = false
)

/**
 * 台灣主要發卡銀行（含中國信託 LINE Pay、國泰世華、玉山、台新、富邦、永豐、公股與純網銀）
 * 2025–2026 最新「回饋／不回饋規則」與自動辨識引擎。
 * 同時相容 schemaVersion 1（groups）與 schemaVersion 2（excludedGroups / rewardedGroups / bankSpecificNotes）。
 */
object CardRewardExclusionRules {

    const val SUPPORTED_SCHEMA_VERSION = 2
    const val MAX_RULES_JSON_BYTES = 256 * 1024 // 256 KB 上限，防止惡意大檔
    const val DATA_UPDATED_LABEL = "2026 年（民國 115 年）全台灣銀行回饋與不回饋整理"

    private val builtInGroups: List<RewardExclusionGroup> = listOf(
        RewardExclusionGroup(
            id = "convenience_store",
            title = "四大便利商店（含行動支付結帳）",
            badge = "最常踩雷",
            summary = "7-ELEVEN、全家、萊爾富、OK 超商之實體門市、代收代付或官方線上商城消費（即使綁定 LINE Pay／Apple Pay 結帳，底層為超商通常仍不回饋）。",
            examples = "7-11、全家、萊爾富、OK 超商、OPENPOINT 門市消費",
            keywords = listOf(
                "7-11", "7-eleven", "711", "小七", "統一超商", "統一超",
                "全家", "familymart", "萊爾富", "hilife", "hi-life",
                "ok超商", "ok mart", "okmart", "便利商店", "超商"
            ),
            hint = "四大超商（含綁 LINE Pay 刷卡）多數銀行排除一般消費回饋"
        ),
        RewardExclusionGroup(
            id = "pxmart",
            title = "全聯與大全聯體系（2026 擴大排除）",
            badge = "2026 新制",
            summary = "2026/1/1 起中信、國泰、台新、富邦、玉山、永豐、兆豐、新光等主要銀行正式將「全聯福利中心」擴大至「大全聯」、PXGo!、全電商及 PX Pay／全支付於全聯體系之消費全面排除。",
            examples = "全聯、大全聯、PX Pay、PXGo!、全聯全支付",
            keywords = listOf(
                "大全聯", "全聯", "pxmart", "px pay", "pxpay", "pxgo", "全電商"
            ),
            hint = "全聯／大全聯（含 PX Pay 與全支付）屬 2026 銀行排除通路"
        ),
        RewardExclusionGroup(
            id = "telecom",
            title = "電信費與電話費",
            badge = "常漏掉",
            summary = "中華電信、台灣大哥大、遠傳等各型態實體刷卡、官網、App 繳費及信用卡自動代扣繳電信費。",
            examples = "電話費、手機月租費、中華電信、台灣大哥大、遠傳、固網光世代",
            keywords = listOf(
                "電話費", "電信費", "手機費", "門號費", "通話費",
                "中華電信", "台灣大哥大", "台灣大", "遠傳", "亞太電信", "台灣之星", "光世代"
            ),
            hint = "電信／電話費（含 App 與代扣繳）多數銀行不計入一般消費回饋"
        ),
        RewardExclusionGroup(
            id = "utilities",
            title = "水電瓦斯、停車與 eTag",
            badge = "公用事業",
            summary = "台電、台水、台北自來水、天然氣瓦斯、社區管理費、各縣市路邊停車費、公路養管費（原燃料費）、eTag 儲值與 eTag 智慧停車。",
            examples = "電費、水費、瓦斯費、管理費、路邊停車費、eTag 儲值",
            keywords = listOf(
                "電費", "台電", "水費", "台水", "自來水", "瓦斯費", "瓦斯", "天然氣",
                "管理費", "社區管理費", "停車費", "路邊停車", "etag", "智慧停車",
                "燃料費", "公路養管費"
            ),
            hint = "公用事業費、管理費與 eTag 屬非一般消費排除項目"
        ),
        RewardExclusionGroup(
            id = "taxes_and_fines",
            title = "稅款、政府規費與罰鍰",
            badge = "公務機關",
            summary = "綜合所得稅、房屋稅、地價稅、牌照稅、交通違規罰單、監理規費，以及透過中信 i 繳費、全國繳費網、公務機關信用卡繳費平臺之繳款。",
            examples = "綜所稅、房屋稅、牌照稅、交通罰單、監理費、i繳費、全國繳費網",
            keywords = listOf(
                "所得稅", "房屋稅", "地價稅", "牌照稅", "繳稅", "稅款", "綜所稅",
                "罰單", "罰鍰", "規費", "監理", "i繳費", "全國繳費網"
            ),
            hint = "稅款、政府規費與罰鍰均不計入一般消費回饋"
        ),
        RewardExclusionGroup(
            id = "medical_and_tuition",
            title = "醫療院所、健保與學雜費",
            badge = "醫療／教育",
            summary = "公立與多數私立醫療院所掛號費／醫藥費、醫指付 APP、健保費，以及各級學校學雜費與註冊費。",
            examples = "醫院掛號費、診所醫療費、醫指付、健保費、大學學費",
            keywords = listOf(
                "醫療費", "掛號費", "醫藥費", "看診", "醫院", "診所", "醫指付",
                "健保費", "健保", "學費", "學雜費", "註冊費"
            ),
            hint = "醫療院所、健保費與學雜費多列為一般消費排除項目"
        ),
        RewardExclusionGroup(
            id = "stored_value_and_installment",
            title = "儲值、電子票證自動加值與分期",
            badge = "儲值／分期",
            summary = "悠遊卡／一卡通／icash 自動加值與各類儲值金，以及特約商店分期付款、單筆消費分期與帳單分期（中信等銀行全面排除）。",
            examples = "悠遊卡自動加值、一卡通加值、禮券儲值、刷卡分期、帳單分期",
            keywords = listOf(
                "悠遊卡", "一卡通", "icash", "自動加值", "加值", "儲值",
                "分期付款", "帳單分期", "分期靈活金", "分期"
            ),
            hint = "電子票證自動加值、儲值金與分期交易多數無基本回饋"
        ),
        RewardExclusionGroup(
            id = "small_amount_platform",
            title = "小額支付平台（NCCC）",
            badge = "需留意",
            summary = "透過聯合信用卡處理中心「小額支付平台」請款之連鎖速食店、手搖飲、販賣機、部分停車場與蝦皮店到店等。",
            examples = "麥當勞、肯德基、部分手搖飲、販賣機、蝦皮店到店",
            keywords = listOf(
                "小額支付", "麥當勞", "肯德基", "漢堡王", "摩斯漢堡", "蝦皮店到店", "販賣機"
            ),
            hint = "若門市透過 NCCC 小額支付平台請款則無回饋（有活動可手動開啟）"
        ),
        RewardExclusionGroup(
            id = "finance_europe_other",
            title = "投資、保費、歐洲實體、貴賓廳與手續費",
            badge = "其他排除",
            summary = "基金／境外投資平台（eToro、Wise、Revolut）、加密貨幣、博弈、多數保費、年費／手續費／違約金／預借現金、歐盟及英國等歐洲實體商店、遠東 SOGO 貴賓廳（2026 新增），以及帳務「餘額打平」。",
            examples = "保費、基金扣款、加密貨幣、歐洲實體消費、SOGO 貴賓廳、年費、餘額打平",
            keywords = listOf(
                "保費", "保險", "壽險", "產險", "基金", "etoro", "wise", "revolut",
                "加密貨幣", "虛擬貨幣", "幣安", "binance", "預借現金", "年費",
                "手續費", "違約金", "sogo貴賓廳", "貴賓廳", "餘額打平", "打平"
            ),
            hint = "金融投資、手續費、保費或餘額打平不計入一般刷卡回饋"
        )
    )

    private val builtInRewardedGroups: List<RewardExclusionGroup> = listOf(
        RewardExclusionGroup(
            id = "general_dining_retail",
            title = "一般餐廳、百貨專櫃與零售門市",
            badge = "全行核心",
            summary = "獨立餐廳、咖啡廳、百貨專櫃、服飾美妝、一般量販（如家樂福）與非小額支付平台之實體店家。",
            examples = "一般餐廳、咖啡廳、百貨專櫃、家樂福、服飾門市",
            keywords = listOf("餐廳", "餐飲", "百貨", "服飾", "家樂福"),
            hint = "全台灣發卡行核心一般消費項目"
        ),
        RewardExclusionGroup(
            id = "ecommerce_digital",
            title = "國內外電商網購與數位訂閱",
            badge = "普遍計入",
            summary = "momo、PChome、蝦皮購物、Amazon、App Store、Google Play、Netflix、Spotify 等一般網購與訂閱。",
            examples = "momo、PChome、蝦皮、App Store、Netflix、Spotify",
            keywords = listOf("momo", "pchome", "蝦皮", "netflix", "spotify"),
            hint = "大型電商與影音訂閱普遍計入一般消費"
        ),
        RewardExclusionGroup(
            id = "travel_transport",
            title = "航空機票、飯店住宿與高鐵／臺鐵",
            badge = "旅遊主力",
            summary = "航空公司官網、飯店住宿、Agoda／Klook、高鐵與臺鐵一般車票（限官網／窗口，非超商櫃檯付款）。",
            examples = "高鐵、臺鐵、機票、飯店、Agoda、Klook",
            keywords = listOf("高鐵", "台鐵", "機票", "飯店", "klook"),
            hint = "非超商付款之旅遊交通普遍計入回饋"
        ),
        RewardExclusionGroup(
            id = "overseas_non_eu",
            title = "非歐洲海外消費（日韓美泰等）",
            badge = "海外加碼",
            summary = "日本、韓國、美國、東南亞等實體店面或外幣結算消費，多數卡片享基礎或海外加碼回饋（須扣除 1.5% 海外手續費）。",
            examples = "日本實體刷卡、韓國實體刷卡、美國外幣消費",
            keywords = listOf("海外消費", "日本", "韓國", "外幣"),
            hint = "日韓美泰等海外消費通常計入回饋"
        )
    )

    private val builtInBankNotes: List<String> = listOf(
        "【全行共通原則】綁定 LINE Pay／Apple Pay／街口等結帳時，仍以「底層收單商店」認定是否回饋，超商／全聯／醫療通常一樣不回饋。",
        "【2026 全聯與大全聯新制】2026/1/1 起中信、國泰、台新、玉山、永豐、富邦、兆豐、新光等主要銀行擴大排除全聯與大全聯體系。",
        "【中信 LINE Pay 簽帳卡】須完成臺灣 LINE Pay 帳號綁定才享 1% 回饋，單筆四捨五入計算，且僅就折抵點數後的實刷金額計回饋。"
    )

    private val builtInBankSpecificNotes: List<BankSpecificRewardRule> = listOf(
        BankSpecificRewardRule(
            bank = "中國信託銀行",
            bankCodes = listOf("822"),
            rewarded = listOf(
                "一般餐廳、百貨、網購（momo／PChome／蝦皮）、高鐵與指定 LINE Pay 加碼店家",
                "LINE Pay 簽帳金融卡綁定臺灣 LINE Pay 享一般消費 1% LINE POINTS（單筆四捨五入）",
                "日韓美泰等非歐洲海外消費（留意 1.5% 海外交易手續費）"
            ),
            excluded = listOf(
                "四大超商實體與線上（含綁 LINE Pay 結帳）",
                "全聯與大全聯體系（含 PX Pay／全支付，2026 擴大排除）",
                "遠東 SOGO 百貨貴賓廳（2026 新增）、歐盟與英國實體店面",
                "電信費、水電瓦斯、稅款罰單、醫療學費、悠遊卡自動加值、刷卡分期"
            )
        ),
        BankSpecificRewardRule(
            bank = "國泰世華銀行",
            bankCodes = listOf("013"),
            rewarded = listOf(
                "一般餐廳、百貨、網購與海外消費",
                "CUBE 卡切換「集精選／樂饗購／趣旅行／玩數位」等權益方案可享指定通路（含部分超商與加油站）小樹點加碼"
            ),
            excluded = listOf(
                "全聯與大全聯體系（含 PX Pay／全支付）",
                "未切換至指定權益之四大超商、NCCC 小額支付（麥當勞等）",
                "水電瓦斯、電信代扣繳、稅款規費、醫療費、電子票證自動加值"
            )
        ),
        BankSpecificRewardRule(
            bank = "玉山銀行",
            bankCodes = listOf("808"),
            rewarded = listOf(
                "一般餐飲、百貨、網購、數位訂閱與日韓海外消費",
                "Unicard 等指定卡別於百大特店或非全聯之全支付一般通路依方案計 e point"
            ),
            excluded = listOf(
                "四大超商、全聯與大全聯體系（含 PX Pay／全支付於全聯）",
                "麥當勞等小額支付平台連鎖速食與停車場",
                "公用事業費、電信費、稅款、醫療學費、分期付款與自動加值"
            )
        ),
        BankSpecificRewardRule(
            bank = "台新銀行",
            bankCodes = listOf("812"),
            rewarded = listOf(
                "一般消費、網購、旅遊交通與海外實體",
                "Richart／太陽／玫瑰等指定卡切換權益或使用台新 Pay 於指定超商可依專案拿台新 Point"
            ),
            excluded = listOf(
                "一般卡片之四大超商實體與線上（未走指定專案時）",
                "全聯與大全聯體系（大全聯聯名卡除外）",
                "電信費、水電瓦斯、稅費罰單、醫療費、保費（多數卡別）與分期"
            )
        ),
        BankSpecificRewardRule(
            bank = "台北富邦銀行",
            bankCodes = listOf("012"),
            rewarded = listOf(
                "一般餐飲零售、百貨、網購與日韓旅遊（J 卡等）",
                "指定聯名卡於合作集團通路（如 momo／Costco）享專案回饋"
            ),
            excluded = listOf(
                "全聯與大全聯體系（含 PX Pay／全支付）、四大超商",
                "稅款、水電瓦斯、電信代扣繳、醫療學費、多數卡別之保費與自動加值"
            )
        ),
        BankSpecificRewardRule(
            bank = "永豐銀行",
            bankCodes = listOf("807"),
            rewarded = listOf(
                "一般消費、網購、外送、影音與旅遊（大戶卡／幣倍卡達門檻享加碼）",
                "非歐洲海外消費"
            ),
            excluded = listOf(
                "全聯與大全聯（含 PX Pay／全支付）、四大超商、NCCC 小額支付",
                "歐盟與英國等歐洲實體商店、稅費、公用事業、電信費與自動加值"
            )
        ),
        BankSpecificRewardRule(
            bank = "星展／滙豐／渣打（外商銀行）",
            bankCodes = listOf("810", "081", "052"),
            rewarded = listOf(
                "國內外一般餐廳、百貨、網購與非排除海外外幣消費（主打無腦現金或哩程回饋）"
            ),
            excluded = listOf(
                "NCCC 小額支付（超商、連鎖速食、停車場）、全聯",
                "公用事業費、稅款、醫療費、自動加值；星展等部分外商排除歐盟／英國實體消費"
            )
        ),
        BankSpecificRewardRule(
            bank = "聯邦／新光／兆豐／第一等國內銀行",
            bankCodes = listOf("803", "103", "017", "007", "008", "006", "009", "004", "005", "050"),
            rewarded = listOf(
                "一般實體消費、網購、高鐵旅遊與指定行動支付加碼（依各卡權益）"
            ),
            excluded = listOf(
                "四大超商、NCCC 小額支付（第一銀行 2026 信用卡與簽帳卡同步排除）",
                "全聯與大全聯（兆豐、新光等 2026 全面排除）、台灣 Pay 繳稅費、公用事業與規費"
            )
        ),
        BankSpecificRewardRule(
            bank = "LINE Bank／將來／王道／中華郵政（簽帳金融卡）",
            bankCodes = listOf("824", "823", "048", "700"),
            rewarded = listOf(
                "一般實體門市、大型電商網購與指定行動支付／週末專案加碼（單筆多採四捨五入）"
            ),
            excluded = listOf(
                "四大超商、全聯／大全聯、稅款罰單、水電瓦斯與電信代扣繳",
                "悠遊卡／一卡通自動加值、電子支付帳戶儲值與轉帳"
            )
        )
    )

    val builtInRuleSet: RewardExclusionRuleSet = RewardExclusionRuleSet(
        schemaVersion = SUPPORTED_SCHEMA_VERSION,
        updatedAt = "2026-12-07",
        updatedLabel = DATA_UPDATED_LABEL,
        coveredIssuers = TaiwanBankCatalog.banks.map { it.name },
        bankNotes = builtInBankNotes,
        bankSpecificNotes = builtInBankSpecificNotes,
        rewardedGroups = builtInRewardedGroups,
        groups = builtInGroups,
        isFromRemote = false
    )

    private val _activeRuleSet = MutableStateFlow(builtInRuleSet)
    val activeRuleSet: StateFlow<RewardExclusionRuleSet> = _activeRuleSet.asStateFlow()

    val groups: List<RewardExclusionGroup>
        get() = _activeRuleSet.value.groups

    val ctbcLinePayNotes: List<String>
        get() = _activeRuleSet.value.bankNotes

    val currentUpdatedLabel: String
        get() = _activeRuleSet.value.updatedLabel

    private val YEAR_PREFIX_REGEX = Regex("""^(\d{4})\b""")

    /**
     * 計算回饋／不回饋入口按鈕顯示的年份：
     * 取「目前有效規則檔 updatedAt 年份」與「台北時區當下年份」較新者，
     * 確保跨年時間推進或提前同步新年份規則檔時，介面年份皆自動更新。
     */
    fun resolveDisplayYear(
        ruleSet: RewardExclusionRuleSet = _activeRuleSet.value,
        today: LocalDate = DateAndCurrencyUtils.currentDate()
    ): Int {
        val ruleYear = YEAR_PREFIX_REGEX.find(ruleSet.updatedAt.trim())
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?.takeIf { it in 2020..2100 }
        return maxOf(ruleYear ?: today.year, today.year)
    }

    fun applyRuleSet(ruleSet: RewardExclusionRuleSet) {
        if (ruleSet.groups.isNotEmpty()) {
            _activeRuleSet.value = ruleSet
        }
    }

    fun resetToBuiltIn() {
        _activeRuleSet.value = builtInRuleSet
    }

    /**
     * 依卡片發卡銀行代碼（如 "822"）或卡片／銀行名稱，找出對應的個別銀行回饋與不回饋規則。
     */
    fun findBankRule(
        bankCode: String?,
        cardOrBankName: String? = null
    ): BankSpecificRewardRule? {
        val rules = _activeRuleSet.value.bankSpecificNotes
        if (rules.isEmpty()) return null

        val cleanCode = bankCode?.trim().orEmpty()
        if (cleanCode.isNotEmpty()) {
            rules.firstOrNull { rule -> cleanCode in rule.bankCodes }?.let { return it }
            val catalogBank = TaiwanBankCatalog.banks.firstOrNull { it.code == cleanCode }
            if (catalogBank != null) {
                rules.firstOrNull { rule ->
                    rule.bank.contains(catalogBank.name, ignoreCase = true) ||
                        catalogBank.aliases.any { alias -> rule.bank.contains(alias, ignoreCase = true) }
                }?.let { return it }
            }
        }

        val cleanName = cardOrBankName?.trim().orEmpty()
        if (cleanName.isNotEmpty()) {
            rules.firstOrNull { rule ->
                rule.bank.contains(cleanName, ignoreCase = true) ||
                    cleanName.contains(rule.bank.removeSuffix("銀行"), ignoreCase = true)
            }?.let { return it }
        }
        return null
    }

    /**
     * 安全解析遠端或快取 JSON 規則檔（同時支援 schemaVersion 1 與 2）：
     * - v1: groups, bankNotes
     * - v2: excludedGroups, rewardedGroups, coveredIssuers, bankNotes, bankSpecificNotes
     */
    fun parseRuleSetJson(
        rawJson: String,
        isFromRemote: Boolean = true
    ): Result<RewardExclusionRuleSet> = runCatching {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_RULES_JSON_BYTES) {
            "規則檔超過 256 KB 上限，已拒絕載入"
        }
        val root = FullBackupSerializer.parseJsonObject(rawJson)
        val schemaVersion = (root["schemaVersion"] as? Number)?.toInt() ?: 1
        require(schemaVersion in 1..SUPPORTED_SCHEMA_VERSION) {
            "不支援的規則檔格式版本（schemaVersion=$schemaVersion）"
        }

        val updatedAt = (root["updatedAt"] as? String)?.trim()?.take(20).orEmpty().ifBlank { "2026-01-01" }
        val updatedLabel = (root["updatedLabel"] as? String)?.trim()?.take(80).orEmpty()
            .ifBlank { DATA_UPDATED_LABEL }

        val coveredIssuers = ((root["coveredIssuers"] as? List<*>) ?: emptyList<Any?>())
            .mapNotNull { (it as? String)?.trim()?.take(40)?.takeIf(String::isNotEmpty) }
            .distinct()
            .take(60)

        val rawNotes = (root["bankNotes"] as? List<*>)
            ?: (root["ctbcLinePayNotes"] as? List<*>)
            ?: emptyList<Any?>()
        val bankNotes = rawNotes
            .mapNotNull { (it as? String)?.trim()?.take(320)?.takeIf(String::isNotEmpty) }
            .take(15)

        val bankSpecificNotes = parseBankSpecificRules(root["bankSpecificNotes"] as? List<*>)

        // 支援 v2 的 excludedGroups，亦向下相容 v1 的 groups
        val rawExcluded = (root["excludedGroups"] as? List<*>)
            ?: (root["groups"] as? List<*>)
            ?: error("規則檔缺少 excludedGroups 或 groups 陣列")
        val parsedExcluded = parseGroupList(rawExcluded, defaultBadge = "不回饋", defaultHintSuffix = "屬常見銀行排除項目")
        require(parsedExcluded.isNotEmpty()) {
            "規則檔未包含任何有效的排除項目（excludedGroups / groups 不可為空）"
        }

        val parsedRewarded = parseGroupList(
            rawList = root["rewardedGroups"] as? List<*>,
            defaultBadge = "一般回饋",
            defaultHintSuffix = "多數銀行認定為一般消費"
        )

        RewardExclusionRuleSet(
            schemaVersion = schemaVersion,
            updatedAt = updatedAt,
            updatedLabel = updatedLabel,
            coveredIssuers = coveredIssuers,
            bankNotes = bankNotes.ifEmpty { builtInBankNotes },
            bankSpecificNotes = bankSpecificNotes,
            rewardedGroups = parsedRewarded,
            groups = parsedExcluded,
            isFromRemote = isFromRemote
        )
    }

    private fun parseBankSpecificRules(rawList: List<*>?): List<BankSpecificRewardRule> {
        if (rawList.isNullOrEmpty()) return emptyList()
        return rawList.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            val bank = (obj["bank"] as? String)?.trim()?.take(60).orEmpty()
            if (bank.isBlank()) return@mapNotNull null

            val explicitCodes = buildList {
                (obj["bankCode"] as? String)?.trim()?.take(10)?.takeIf(String::isNotEmpty)?.let(::add)
                ((obj["bankCodes"] as? List<*>) ?: emptyList<Any?>())
                    .mapNotNull { (it as? String)?.trim()?.take(10)?.takeIf(String::isNotEmpty) }
                    .forEach(::add)
            }.distinct()

            val inferredCodes = if (explicitCodes.isNotEmpty()) {
                explicitCodes
            } else {
                inferBankCodesFromName(bank)
            }

            val note = (obj["note"] as? String)?.trim()?.take(400).orEmpty()
            val rewarded = ((obj["rewarded"] as? List<*>) ?: emptyList<Any?>())
                .mapNotNull { (it as? String)?.trim()?.take(240)?.takeIf(String::isNotEmpty) }
                .take(15)
            val excluded = ((obj["excluded"] as? List<*>) ?: emptyList<Any?>())
                .mapNotNull { (it as? String)?.trim()?.take(240)?.takeIf(String::isNotEmpty) }
                .take(15)

            if (note.isBlank() && rewarded.isEmpty() && excluded.isEmpty()) return@mapNotNull null

            BankSpecificRewardRule(
                bank = bank,
                bankCodes = inferredCodes,
                note = note,
                rewarded = rewarded,
                excluded = excluded
            )
        }.take(60)
    }

    private fun inferBankCodesFromName(bankTitle: String): List<String> {
        val segments = bankTitle
            .split("／", "/", "、", "（", "）", "(", ")")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val result = linkedSetOf<String>()
        for (segment in segments) {
            val exactNameMatches = TaiwanBankCatalog.banks.filter { info ->
                segment.contains(info.name, ignoreCase = true)
            }
            if (exactNameMatches.isNotEmpty()) {
                exactNameMatches.forEach { result.add(it.code) }
            } else {
                TaiwanBankCatalog.banks
                    .filter { info ->
                        info.aliases.any { alias ->
                            alias.length >= 2 && segment.startsWith(alias, ignoreCase = true)
                        }
                    }
                    .forEach { result.add(it.code) }
            }
        }
        return result.toList()
    }

    private fun parseGroupList(
        rawList: List<*>?,
        defaultBadge: String,
        defaultHintSuffix: String
    ): List<RewardExclusionGroup> {
        if (rawList.isNullOrEmpty()) return emptyList()
        return rawList.mapIndexedNotNull { idx, item ->
            val obj = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val id = (obj["id"] as? String)?.trim()?.take(48).orEmpty().ifBlank { "group_$idx" }
            val title = (obj["title"] as? String)?.trim()?.take(50).orEmpty()
            if (title.isBlank()) return@mapIndexedNotNull null
            val badge = (obj["badge"] as? String)?.trim()?.take(14).orEmpty().ifBlank { defaultBadge }
            val summary = (obj["summary"] as? String)?.trim()?.take(360).orEmpty()
            val examples = (obj["examples"] as? String)?.trim()?.take(180).orEmpty()
            val hint = (obj["hint"] as? String)?.trim()?.take(140).orEmpty()
                .ifBlank { "$title $defaultHintSuffix" }

            val rawKeywords = obj["keywords"] as? List<*> ?: emptyList<Any?>()
            val keywords = rawKeywords
                .mapNotNull { (it as? String)?.trim()?.lowercase()?.take(40) }
                .filter { it.length >= 2 } // 過濾單字元關鍵字，避免誤判一般消費
                .distinct()
                .take(150)

            if (keywords.isEmpty()) return@mapIndexedNotNull null
            RewardExclusionGroup(
                id = id,
                title = title,
                badge = badge,
                summary = summary,
                examples = examples.ifBlank { keywords.take(6).joinToString("、") },
                keywords = keywords,
                hint = hint
            )
        }.take(50)
    }

    /**
     * 依大分類名稱、小分類名稱與備註自動比對是否命中銀行「不回饋排除項目」。
     * 命中時回傳對應規則與關鍵字，供記帳頁自動切換為「不計回饋」並允許使用者手動覆寫。
     */
    fun detectExclusion(
        categoryName: String?,
        subcategoryName: String?,
        note: String?
    ): RewardExclusionMatch? {
        val combined = listOfNotNull(categoryName, subcategoryName, note)
            .joinToString(" ")
            .trim()
            .lowercase()
        if (combined.isBlank()) return null

        for (group in _activeRuleSet.value.groups) {
            for (keyword in group.keywords) {
                if (combined.contains(keyword.lowercase())) {
                    return RewardExclusionMatch(
                        group = group,
                        matchedKeyword = keyword
                    )
                }
            }
        }
        return null
    }
}
