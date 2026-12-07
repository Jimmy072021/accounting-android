package com.example.accounting.domain.calculator

import com.example.accounting.data.local.entity.SubcategoryEntity

/**
 * 依據交易「備註」自動辨識最符合的小分類（例如：早餐、午餐、晚餐、飲料/點心、宵夜、捷運等）。
 *
 * 辨識順序：
 * 1. 直接比對使用者在該大分類底下的小分類名稱（含斜線拆字，如「飲料/點心」拆為「飲料」「點心」），
 *    優先選擇字數最長、出現位置最靠前的項目，因此使用者自訂小分類（如「早午餐」「手搖飲」）會優先命中。
 * 2. 若備註未直接包含小分類名稱，再比對內建的台灣日常關鍵字詞庫（如「蛋餅」「豆漿」→「早餐」，
 *    「便當」「自助餐」→「午餐」，「鹹酥雞」「雞排」→「宵夜」，「星巴克」「拿鐵」→「飲料/點心」）。
 */
object SubcategoryAutoClassifier {

    data class MatchResult(
        val subcategory: SubcategoryEntity,
        val matchedKeyword: String
    )

    private val splitDelimiters = charArrayOf('/', '／', '、', '・', '·', ' ', '&', '＆', ',', '，')

    private data class KeywordRule(
        val targetNameHints: List<String>,
        val keywords: List<String>
    )

    private val keywordRules: List<KeywordRule> = listOf(
        KeywordRule(
            targetNameHints = listOf("早餐"),
            keywords = listOf(
                "早點", "蛋餅", "吐司", "土司", "三明治", "飯糰", "飯團",
                "豆漿", "饅頭", "包子", "燒餅", "油條", "鐵板麵", "漢堡蛋",
                "蘿蔔糕", "美而美", "麥味登", "拉亞", "晨間廚房", "美芝城",
                "早安", "breakfast"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("午餐"),
            keywords = listOf(
                "商業午餐", "中餐", "午飯", "中午吃", "中午", "便當", "自助餐", "lunch"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("晚餐"),
            keywords = listOf(
                "晚飯", "晚上吃", "dinner"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("宵夜", "消夜"),
            keywords = listOf(
                "宵夜", "消夜", "鹹酥雞", "鹽酥雞", "雞排", "滷味", "串燒", "炸物", "半夜"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("飲料", "點心", "下午茶", "咖啡"),
            keywords = listOf(
                "手搖飲", "手搖", "珍珠奶茶", "珍奶", "鮮奶茶", "奶茶",
                "紅茶", "綠茶", "青茶", "烏龍茶", "四季春", "拿鐵", "美式", "咖啡",
                "星巴克", "路易莎", "cama", "50嵐", "五十嵐", "迷客夏", "麻古",
                "清心", "可不可", "得正", "龜記", "一沐日", "鶴茶樓", "五桐號",
                "茶湯會", "大苑子", "八曜", "下午茶", "甜點", "蛋糕", "麵包",
                "餅乾", "零食", "豆花", "仙草", "剉冰", "刨冰", "霜淇淋",
                "冰淇淋", "雞蛋糕", "紅豆餅", "車輪餅", "布丁", "泡芙", "甜甜圈",
                "coffee", "boba"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("聚餐"),
            keywords = listOf(
                "聚會", "尾牙", "春酒", "慶生", "慶功", "請客", "吃到飽",
                "燒肉", "烤肉", "火鍋", "麻辣鍋", "壽喜燒", "熱炒", "居酒屋",
                "餐酒館", "合菜", "buffet"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("捷運", "公車"),
            keywords = listOf(
                "捷運", "公車", "客運", "悠遊卡", "一卡通", "tpass", "月票",
                "輕軌", "ubike", "youbike", "通勤"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("加油", "停車"),
            keywords = listOf(
                "加油", "油錢", "無鉛", "中油", "台塑", "停車費", "停車",
                "etag", "過路費", "換機油", "洗車"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("計程車"),
            keywords = listOf(
                "計程車", "小黃", "uber", "叫車", "55688", "line taxi", "yoxi"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("高鐵", "台鐵"),
            keywords = listOf(
                "高鐵", "台鐵", "臺鐵", "火車", "自強號", "莒光號", "區間車", "普悠瑪", "太魯閣", "車票"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("生活雜貨", "雜貨"),
            keywords = listOf(
                "全聯", "家樂福", "好市多", "costco", "大潤發", "寶雅", "小北",
                "衛生紙", "洗衣精", "日用品", "五金", "ikea"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("服飾", "鞋包"),
            keywords = listOf(
                "衣服", "褲子", "外套", "鞋子", "球鞋", "包包", "uniqlo", "zara", "襪子", "內衣"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("美妝", "保養"),
            keywords = listOf(
                "保養", "化妝", "面膜", "洗面乳", "防曬", "口紅", "屈臣氏", "康是美", "理髮", "剪髮", "美甲"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("水電", "網路"),
            keywords = listOf(
                "電費", "水費", "瓦斯", "網路費", "電信", "電話費", "手機費",
                "中華電信", "台灣大哥大", "遠傳", "房租", "管理費"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("影音", "訂閱"),
            keywords = listOf(
                "netflix", "spotify", "youtube", "disney", "kkbox", "icloud",
                "apple one", "chatgpt", "訂閱", "會員"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("遊戲"),
            keywords = listOf(
                "遊戲", "課金", "steam", "switch", "ps5", "xbox", "儲值", "點數", "mycard"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("電影", "展覽"),
            keywords = listOf(
                "電影", "威秀", "國賓", "秀泰", "展覽", "門票", "演唱會", "音樂會", "ktv", "唱歌"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("旅遊"),
            keywords = listOf(
                "機票", "住宿", "飯店", "民宿", "訂房", "agoda", "booking", "klook", "kkday", "旅遊", "出遊"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("書籍", "課程"),
            keywords = listOf(
                "博客來", "誠品", "課程", "補習", "學費", "講義", "udemy", "hahow", "買書"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("文具", "工具"),
            keywords = listOf(
                "文具", "筆記本", "影印", "列印", "九乘九", "光南"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("考試", "證照"),
            keywords = listOf(
                "報名費", "考試", "多益", "toeic", "雅思", "托福", "檢定", "證照"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("醫療", "保健"),
            keywords = listOf(
                "掛號", "看醫生", "看診", "診所", "醫院", "藥局", "買藥", "牙醫", "保健", "維他命", "葉黃素"
            )
        ),
        KeywordRule(
            targetNameHints = listOf("禮物", "人情"),
            keywords = listOf(
                "禮物", "紅包", "白包", "送禮", "伴手禮", "捐款"
            )
        )
    )

    fun matchFromNote(
        note: String,
        subcategories: List<SubcategoryEntity>
    ): MatchResult? {
        val normalized = note.trim().lowercase()
        if (normalized.isEmpty() || subcategories.isEmpty()) return null

        // 第一輪：直接比對該大分類下的小分類名稱（最長詞優先，若同長則出現位置較前者優先）
        var bestDirect: ScoredMatch? = null
        subcategories.forEach { sub ->
            val candidateTokens = buildDirectTokens(sub.name)
            candidateTokens.forEach { token ->
                val idx = normalized.indexOf(token.lowercase())
                if (idx >= 0) {
                    val candidate = ScoredMatch(
                        subcategory = sub,
                        matchedKeyword = token,
                        tokenLength = token.length,
                        position = idx
                    )
                    if (bestDirect == null || candidate.isBetterThan(bestDirect!!)) {
                        bestDirect = candidate
                    }
                }
            }
        }
        bestDirect?.let {
            return MatchResult(subcategory = it.subcategory, matchedKeyword = it.matchedKeyword)
        }

        // 第二輪：以日常關鍵字詞庫對應現有的小分類
        var bestRule: ScoredMatch? = null
        keywordRules.forEach { rule ->
            val targetSub = subcategories.firstOrNull { sub ->
                val subLower = sub.name.lowercase()
                rule.targetNameHints.any { hint -> subLower.contains(hint.lowercase()) }
            } ?: return@forEach

            rule.keywords.forEach { kw ->
                val idx = normalized.indexOf(kw.lowercase())
                if (idx >= 0) {
                    val candidate = ScoredMatch(
                        subcategory = targetSub,
                        matchedKeyword = kw,
                        tokenLength = kw.length,
                        position = idx
                    )
                    if (bestRule == null || candidate.isBetterThan(bestRule!!)) {
                        bestRule = candidate
                    }
                }
            }
        }
        return bestRule?.let {
            MatchResult(subcategory = it.subcategory, matchedKeyword = it.matchedKeyword)
        }
    }

    private fun buildDirectTokens(subcategoryName: String): List<String> {
        val full = subcategoryName.trim()
        if (full.isEmpty()) return emptyList()
        val parts = full.split(*splitDelimiters)
            .map { it.trim() }
            .filter { it.length >= 2 }
        return buildList {
            add(full)
            parts.forEach { part ->
                if (part != full) add(part)
            }
        }
    }

    private data class ScoredMatch(
        val subcategory: SubcategoryEntity,
        val matchedKeyword: String,
        val tokenLength: Int,
        val position: Int
    ) {
        fun isBetterThan(other: ScoredMatch): Boolean {
            if (tokenLength != other.tokenLength) return tokenLength > other.tokenLength
            if (position != other.position) return position < other.position
            return subcategory.sortOrder < other.subcategory.sortOrder
        }
    }
}
