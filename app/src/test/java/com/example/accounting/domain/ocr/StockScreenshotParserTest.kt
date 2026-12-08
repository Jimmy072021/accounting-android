package com.example.accounting.domain.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockScreenshotParserTest {

    @Test
    fun parsePortfolioOverview_stackedDualRowBrokerageTable_extractsAllStocksAccurately() {
        // 模擬常見台股券商雙列堆疊表格（含上方總覽卡片 6,249 / -324、雙列表頭、3 檔持股 0050/0056/00981A）
        val boxes = listOf(
            // 上方摘要（應被忽略，不可誤認 6,249 為股票代碼）
            OcrTextBox("累積損益", 100f, 180f, 260f, 220f),
            OcrTextBox("-324", 100f, 230f, 220f, 270f),
            OcrTextBox("成本", 560f, 180f, 650f, 220f),
            OcrTextBox("6,249", 560f, 230f, 700f, 270f),

            // 雙列堆疊表頭
            OcrTextBox("庫存股", 40f, 520f, 160f, 560f),
            OcrTextBox("股價", 250f, 505f, 340f, 540f),
            OcrTextBox("漲跌幅", 250f, 545f, 360f, 580f),
            OcrTextBox("成交均價", 430f, 505f, 560f, 540f),
            OcrTextBox("持有股數", 430f, 545f, 560f, 580f),
            OcrTextBox("市值", 650f, 505f, 740f, 540f),
            OcrTextBox("總成本", 640f, 545f, 760f, 580f),
            OcrTextBox("累積損益", 840f, 505f, 980f, 540f),
            OcrTextBox("報酬率", 860f, 545f, 970f, 580f),

            // 第 1 列：0050
            OcrTextBox("0050", 50f, 610f, 150f, 650f),
            OcrTextBox("現股", 10f, 660f, 45f, 730f),
            OcrTextBox("元大台灣", 55f, 655f, 210f, 695f),
            OcrTextBox("50", 55f, 700f, 120f, 735f),
            OcrTextBox("91.3", 280f, 645f, 360f, 685f),
            OcrTextBox("-0.38%", 265f, 690f, 375f, 725f),
            OcrTextBox("91.98", 450f, 645f, 550f, 685f),
            OcrTextBox("51", 500f, 690f, 550f, 725f),
            OcrTextBox("4,652", 645f, 645f, 760f, 685f),
            OcrTextBox("4,700", 645f, 690f, 760f, 725f),
            OcrTextBox("-60", 880f, 645f, 960f, 685f),
            OcrTextBox("-1.28%", 850f, 690f, 965f, 725f),
            OcrTextBox("下單", 780f, 745f, 890f, 785f),

            // 第 2 列：0056
            OcrTextBox("0056", 50f, 820f, 150f, 860f),
            OcrTextBox("現股", 10f, 870f, 45f, 940f),
            OcrTextBox("元大高股息", 55f, 865f, 220f, 905f),
            OcrTextBox("46.5", 280f, 855f, 360f, 895f),
            OcrTextBox("-0.15%", 265f, 900f, 375f, 935f),
            OcrTextBox("54.77", 450f, 855f, 550f, 895f),
            OcrTextBox("26", 500f, 900f, 550f, 935f),
            OcrTextBox("1,208", 645f, 855f, 760f, 895f),
            OcrTextBox("1,431", 645f, 900f, 760f, 935f),
            OcrTextBox("-230", 870f, 855f, 960f, 895f),
            OcrTextBox("-16.07%", 835f, 900f, 965f, 935f),

            // 第 3 列：00981A
            OcrTextBox("00981A", 50f, 1020f, 185f, 1060f),
            OcrTextBox("主動統一台股增長", 55f, 1065f, 230f, 1105f),
            OcrTextBox("21.42", 265f, 1055f, 365f, 1095f),
            OcrTextBox("0.56%", 275f, 1100f, 365f, 1135f),
            OcrTextBox("29.25", 450f, 1055f, 550f, 1095f),
            OcrTextBox("4", 515f, 1100f, 550f, 1135f),
            OcrTextBox("85", 695f, 1055f, 755f, 1095f),
            OcrTextBox("118", 680f, 1100f, 755f, 1135f),
            OcrTextBox("-34", 880f, 1055f, 960f, 1095f),
            OcrTextBox("-28.81%", 835f, 1100f, 965f, 1135f)
        )

        val result = StockScreenshotParser.parsePortfolioOverview(boxes)
        assertEquals(3, result.items.size)

        val item0050 = result.items.firstOrNull { it.symbol == "0050" }
        assertNotNull(item0050)
        assertEquals("元大台灣50", item0050!!.name)
        assertEquals(51.0, item0050.shares!!, 0.0001)
        assertEquals(91.3, item0050.price!!, 0.0001)
        assertEquals(4_652L, item0050.marketValueTwd)
        assertEquals(4_700L, item0050.totalCostTwd)
        assertEquals(-60L, item0050.unrealizedPnlTwd)

        val item0056 = result.items.firstOrNull { it.symbol == "0056" }
        assertNotNull(item0056)
        assertEquals("元大高股息", item0056!!.name)
        assertEquals(26.0, item0056.shares!!, 0.0001)
        assertEquals(46.5, item0056.price!!, 0.0001)
        assertEquals(1_208L, item0056.marketValueTwd)
        assertEquals(1_431L, item0056.totalCostTwd)
        assertEquals(-230L, item0056.unrealizedPnlTwd)

        val item00981A = result.items.firstOrNull { it.symbol == "00981A" }
        assertNotNull(item00981A)
        assertEquals(4.0, item00981A!!.shares!!, 0.0001)
        assertEquals(21.42, item00981A.price!!, 0.0001)
        assertEquals(85L, item00981A.marketValueTwd)
        assertEquals(118L, item00981A.totalCostTwd)
        assertEquals(-34L, item00981A.unrealizedPnlTwd)
    }

    @Test
    fun parsePortfolioOverview_differentBrokerSingleRowLayout_extractsByReorderedHeaders() {
        // 模擬另一家券商的單列排版且欄位順序不同：標的 | 庫存股數 | 平均成本 | 現價 | 庫存市值 | 未實現損益
        val boxes = listOf(
            OcrTextBox("標的", 30f, 100f, 130f, 135f),
            OcrTextBox("庫存股數", 220f, 100f, 340f, 135f),
            OcrTextBox("平均成本", 380f, 100f, 500f, 135f),
            OcrTextBox("現價", 540f, 100f, 640f, 135f),
            OcrTextBox("庫存市值", 680f, 100f, 820f, 135f),
            OcrTextBox("未實現損益", 860f, 100f, 1020f, 135f),

            OcrTextBox("2330 台積電", 30f, 180f, 195f, 215f),
            OcrTextBox("100", 250f, 180f, 320f, 215f),
            OcrTextBox("950.00", 390f, 180f, 495f, 215f),
            OcrTextBox("1,020.0", 545f, 180f, 650f, 215f),
            OcrTextBox("102,000", 690f, 180f, 820f, 215f),
            OcrTextBox("+6,548", 880f, 180f, 1000f, 215f)
        )

        val result = StockScreenshotParser.parsePortfolioOverview(boxes)
        assertEquals(1, result.items.size)
        val item = result.items.first()
        assertEquals("2330", item.symbol)
        assertEquals("台積電", item.name)
        assertEquals(100.0, item.shares!!, 0.0001)
        assertEquals(950.0, item.averageCost!!, 0.0001)
        assertEquals(1_020.0, item.price!!, 0.0001)
        assertEquals(102_000L, item.marketValueTwd)
        assertEquals(95_000L, item.totalCostTwd)
        assertEquals(6_548L, item.unrealizedPnlTwd)
    }

    @Test
    fun parsePortfolioOverview_cardKeyValueBrokerLayout_extractsFieldsWithoutTableHeader() {
        // 模擬卡片式券商排版（無表格表頭，改以標籤配對數值）
        val boxes = listOf(
            OcrTextBox("00878", 40f, 100f, 150f, 140f),
            OcrTextBox("國泰永續高股息", 165f, 100f, 420f, 140f),
            OcrTextBox("持有股數", 40f, 165f, 160f, 200f),
            OcrTextBox("250股", 200f, 165f, 310f, 200f),
            OcrTextBox("現價", 540f, 165f, 620f, 200f),
            OcrTextBox("22.50", 660f, 165f, 760f, 200f),
            OcrTextBox("總成本", 40f, 225f, 150f, 260f),
            OcrTextBox("5,500", 200f, 225f, 310f, 260f),
            OcrTextBox("市值", 540f, 225f, 620f, 260f),
            OcrTextBox("5,625", 660f, 225f, 760f, 260f),
            OcrTextBox("預估損益", 40f, 285f, 160f, 320f),
            OcrTextBox("+112", 200f, 285f, 300f, 320f)
        )

        val result = StockScreenshotParser.parsePortfolioOverview(boxes)
        assertEquals(1, result.items.size)
        val item = result.items.first()
        assertEquals("00878", item.symbol)
        assertEquals("國泰永續高股息", item.name)
        assertEquals(250.0, item.shares!!, 0.0001)
        assertEquals(22.5, item.price!!, 0.0001)
        assertEquals(5_500L, item.totalCostTwd)
        assertEquals(5_625L, item.marketValueTwd)
        assertEquals(112L, item.unrealizedPnlTwd)
    }

    @Test
    fun parseLotSharesDetail_headerColumnWithSummaryRow_stripsSummaryAndMatchesExpectedTotal() {
        // 模擬單檔 0056 庫存明細表（6 筆定期定額零股 + 底部「合計 26」）
        val boxes = listOf(
            OcrTextBox("成交日期", 40f, 120f, 200f, 155f),
            OcrTextBox("庫存股數", 260f, 120f, 400f, 155f),
            OcrTextBox("成交價", 460f, 120f, 580f, 155f),
            OcrTextBox("市值", 660f, 120f, 780f, 155f),

            OcrTextBox("2025/07/06", 40f, 190f, 210f, 225f),
            OcrTextBox("4", 310f, 190f, 350f, 225f),
            OcrTextBox("54.80", 470f, 190f, 570f, 225f),
            OcrTextBox("186", 680f, 190f, 760f, 225f),

            OcrTextBox("2025/08/06", 40f, 250f, 210f, 285f),
            OcrTextBox("4", 310f, 250f, 350f, 285f),
            OcrTextBox("55.10", 470f, 250f, 570f, 285f),
            OcrTextBox("186", 680f, 250f, 760f, 285f),

            OcrTextBox("2025/09/06", 40f, 310f, 210f, 345f),
            OcrTextBox("4", 310f, 310f, 350f, 345f),
            OcrTextBox("54.50", 470f, 310f, 570f, 345f),
            OcrTextBox("186", 680f, 310f, 760f, 345f),

            OcrTextBox("2025/10/06", 40f, 370f, 210f, 405f),
            OcrTextBox("4", 310f, 370f, 350f, 405f),
            OcrTextBox("54.90", 470f, 370f, 570f, 405f),
            OcrTextBox("186", 680f, 370f, 760f, 405f),

            OcrTextBox("2025/11/06", 40f, 430f, 210f, 465f),
            OcrTextBox("5", 310f, 430f, 350f, 465f),
            OcrTextBox("54.70", 470f, 430f, 570f, 465f),
            OcrTextBox("232", 680f, 430f, 760f, 465f),

            OcrTextBox("2025/12/06", 40f, 490f, 210f, 525f),
            OcrTextBox("5", 310f, 490f, 350f, 525f),
            OcrTextBox("54.60", 470f, 490f, 570f, 525f),
            OcrTextBox("232", 680f, 490f, 760f, 525f),

            // 合計列應被過濾
            OcrTextBox("合計", 40f, 560f, 140f, 595f),
            OcrTextBox("26", 300f, 560f, 360f, 595f),
            OcrTextBox("1,208", 660f, 560f, 780f, 595f)
        )

        val result = StockScreenshotParser.parseLotSharesDetail(boxes, expectedTotalShares = 26.0)
        assertEquals(listOf(4.0, 4.0, 4.0, 4.0, 5.0, 5.0), result.lotShares)
        assertEquals(26.0, result.totalShares, 0.0001)
        assertEquals(true, result.matchesExpectedTotal)
    }

    @Test
    fun parseLotSharesDetail_shareUnitPattern_ignoresTotalSummaryAndDetectsMismatchWhenPartial() {
        val boxes = listOf(
            OcrTextBox("總股數 26股", 40f, 80f, 260f, 120f),
            OcrTextBox("2025/10/06 買進 7股", 40f, 180f, 420f, 215f),
            OcrTextBox("2025/11/06 買進 7股", 40f, 240f, 420f, 275f),
            OcrTextBox("2025/12/06 買進 6股", 40f, 300f, 420f, 335f)
        )

        val partial = StockScreenshotParser.parseLotSharesDetail(boxes, expectedTotalShares = 26.0)
        assertEquals(listOf(7.0, 7.0, 6.0), partial.lotShares)
        assertEquals(20.0, partial.totalShares, 0.0001)
        assertFalse(partial.matchesExpectedTotal ?: true)
        assertTrue(partial.warnings.isNotEmpty())
    }
}
