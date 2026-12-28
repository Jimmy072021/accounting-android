package com.example.accounting.ui.components

import com.example.accounting.domain.calculator.PieSlice
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class PieCalloutLayoutTest {

    @Test
    fun layoutCalloutNodes_keepsAllLabelsOutsideDonutAndNonOverlapping() {
        val centerX = 500f
        val centerY = 420f
        val rimR = 180f
        val minGapY = 85f
        val columnGap = 40f

        // 模擬 6 個集中在 12 點鐘到 3 點鐘方向（最容易互撞與壓到圖表）的分類
        val anglesDeg = listOf(-88f, -75f, -60f, -45f, -20f, 15f)
        val candidates = anglesDeg.mapIndexed { idx, deg ->
            val rad = (deg * PI / 180.0).toFloat()
            val cosA = cos(rad)
            val sinA = sin(rad)
            CalloutLabelNode(
                slice = PieSlice(
                    id = "s$idx",
                    label = "分類$idx",
                    amount = (6 - idx) * 100L,
                    percentage = 16.6,
                    sweepAngle = 60f,
                    colorHex = 0xFF8A9A86,
                    iconKey = "restaurant"
                ),
                midAngleRad = rad,
                isRightSide = cosA >= 0f,
                anchorX = centerX + cosA * rimR,
                anchorY = centerY + sinA * rimR,
                elbowX = centerX + cosA * (rimR + 24f),
                elbowY = centerY + sinA * (rimR + 24f),
                bendX = centerX + cosA * (rimR + 24f),
                lineEndX = centerX + cosA * (rimR + 24f),
                labelY = centerY + sinA * (rimR + 24f),
                isTopSpender = idx == 0
            )
        }

        val placed = layoutCalloutNodes(
            candidates = candidates,
            centerX = centerX,
            centerY = centerY,
            outerRimRadius = rimR,
            canvasWidth = 1000f,
            canvasHeight = 840f,
            minGapY = minGapY,
            verticalPadding = 40f,
            columnGapFromRim = columnGap,
            safeRingPadding = 16f
        )

        // 1) 所有文字端點都嚴格落在圓環外緣之外
        placed.forEach { node ->
            if (node.isRightSide) {
                assertTrue(
                    "Right label end (${node.lineEndX}) should be strictly outside donut (${centerX + rimR})",
                    node.lineEndX > centerX + rimR + 10f
                )
            } else {
                assertTrue(
                    "Left label end (${node.lineEndX}) should be strictly outside donut (${centerX - rimR})",
                    node.lineEndX < centerX - rimR - 10f
                )
            }
        }

        // 2) 同側標籤上下絕不重疊
        listOf(true, false).forEach { isRight ->
            val side = placed.filter { it.isRightSide == isRight }.sortedBy { it.labelY }
            for (i in 1 until side.size) {
                val gap = side[i].labelY - side[i - 1].labelY
                assertTrue("Expected gap >= ${minGapY - 1f}, got $gap", gap >= minGapY - 1f)
            }
        }
    }

    @Test
    fun layoutCalloutNodes_withOneOrTwoSlices_doesNotRebalanceOrShiftNaturalPositions() {
        val centerX = 500f
        val centerY = 420f
        val rimR = 180f

        // 模擬只有 2 個分類且剛好都在右側時，不應被左右搬移或偏移原位
        val anglesDeg = listOf(-70f, 35f)
        val candidates = anglesDeg.mapIndexed { idx, deg ->
            val rad = (deg * PI / 180.0).toFloat()
            val cosA = cos(rad)
            val sinA = sin(rad)
            CalloutLabelNode(
                slice = PieSlice(
                    id = "s$idx",
                    label = "分類$idx",
                    amount = (2 - idx) * 500L,
                    percentage = 50.0,
                    sweepAngle = 180f,
                    colorHex = 0xFF8A9A86,
                    iconKey = "restaurant"
                ),
                midAngleRad = rad,
                isRightSide = true,
                anchorX = centerX + cosA * rimR,
                anchorY = centerY + sinA * rimR,
                elbowX = centerX + cosA * (rimR + 24f),
                elbowY = centerY + sinA * (rimR + 24f),
                bendX = centerX + cosA * (rimR + 24f),
                lineEndX = centerX + cosA * (rimR + 24f),
                labelY = centerY + sinA * (rimR + 24f),
                isTopSpender = idx == 0
            )
        }

        val placed = layoutCalloutNodes(
            candidates = candidates,
            centerX = centerX,
            centerY = centerY,
            outerRimRadius = rimR,
            canvasWidth = 1000f,
            canvasHeight = 840f,
            minGapY = 85f,
            verticalPadding = 40f,
            columnGapFromRim = 40f,
            safeRingPadding = 16f
        )

        assertTrue("2 slices should stay on their original right side", placed.all { it.isRightSide })
        placed.forEach { node ->
            assertTrue(
                "Natural Y should remain unchanged for 2 slices",
                kotlin.math.abs(node.labelY - node.elbowY) < 0.01f
            )
        }
    }

    @Test
    fun layoutCalloutNodes_topClusteredSmallSlices_neverClipRingOrCrossOrOverlapDots() {
        // 模擬真實畫面：1 個超大分類 (88.2%) + 4 個集中在 10:30~12:00 的小分類
        val categories = listOf(
            com.example.accounting.data.local.model.CategoryExpenseSummary(1L, "電話費", "sports_esports", 0xFF8A9A86, 12345L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(2L, "餐飲", "restaurant", 0xFF8A9A86, 1339L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(3L, "娛樂", "sports_esports", 0xFFB88B94, 200L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(4L, "洗衣服", "checkroom", 0xFFA6A9A4, 90L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(5L, "餘額打平", "balance", 0xFF7B92A4, 30L)
        )
        val model = com.example.accounting.domain.calculator.PieChartCalculator.buildExpenseCategoryChart(categories)

        // 模擬 3x 螢幕像素（canvas 1080 x 918，圓環外半徑 208px）
        val centerX = 540f
        val centerY = 459f
        val outerRimR = 208f
        val anchorR = outerRimR + 7.5f
        val elbowR = outerRimR + 33f
        val minGapY = 114f

        var startDeg = -90f
        val candidates = model.slices.mapIndexed { idx, slice ->
            val midDeg = startDeg + slice.sweepAngle / 2f
            startDeg += slice.sweepAngle
            val rad = (midDeg * PI / 180.0).toFloat()
            val cosA = cos(rad)
            val sinA = sin(rad)
            CalloutLabelNode(
                slice = slice,
                midAngleRad = rad,
                isRightSide = cosA >= 0f,
                anchorX = centerX + cosA * anchorR,
                anchorY = centerY + sinA * anchorR,
                elbowX = centerX + cosA * elbowR,
                elbowY = centerY + sinA * elbowR,
                bendX = centerX + cosA * elbowR,
                lineEndX = centerX + cosA * elbowR,
                labelY = centerY + sinA * elbowR,
                isTopSpender = idx == 0
            )
        }

        val placed = layoutCalloutNodes(
            candidates = candidates,
            centerX = centerX,
            centerY = centerY,
            outerRimRadius = outerRimR,
            canvasWidth = 1080f,
            canvasHeight = 918f,
            minGapY = minGapY,
            verticalPadding = 66f,
            columnGapFromRim = 60f,
            safeRingPadding = 18f
        )

        val center = androidx.compose.ui.geometry.Offset(centerX, centerY)

        // 1) 相鄰圓點間距必須大於圓點直徑（12px），絕不互撞重疊
        for (i in placed.indices) {
            for (j in i + 1 until placed.size) {
                val dist = kotlin.math.hypot(
                    placed[i].anchorX - placed[j].anchorX,
                    placed[i].anchorY - placed[j].anchorY
                )
                assertTrue(
                    "Anchor dots ${placed[i].slice.label} and ${placed[j].slice.label} overlap: dist=$dist",
                    dist >= 14f
                )
            }
        }

        // 2) 每一條引導線的任何線段都絕不可切入圓環本體
        placed.forEach { node ->
            assertTrue("Expected waypoints for ${node.slice.label}", node.waypoints.size >= 2)
            for (s in 0 until node.waypoints.lastIndex) {
                val distToCenter = distancePointToSegment(center, node.waypoints[s], node.waypoints[s + 1])
                assertTrue(
                    "Segment $s of ${node.slice.label} clips donut ring: dist=$distToCenter < $outerRimR",
                    distToCenter >= outerRimR + 4f
                )
            }
        }

        // 3) 任何兩條引導線絕不互相交叉
        for (i in placed.indices) {
            for (j in i + 1 until placed.size) {
                val ptsA = placed[i].waypoints
                val ptsB = placed[j].waypoints
                for (sa in 0 until ptsA.lastIndex) {
                    for (sb in 0 until ptsB.lastIndex) {
                        assertTrue(
                            "Leader lines of ${placed[i].slice.label} and ${placed[j].slice.label} intersect!",
                            !segmentsProperlyIntersect(ptsA[sa], ptsA[sa + 1], ptsB[sb], ptsB[sb + 1])
                        )
                    }
                }
            }
        }

        // 4) 同側標籤上下嚴格保持 minGapY
        listOf(true, false).forEach { isRight ->
            val side = placed.filter { it.isRightSide == isRight }.sortedBy { it.labelY }
            for (i in 1 until side.size) {
                val gap = side[i].labelY - side[i - 1].labelY
                assertTrue("Expected gap >= ${minGapY - 1f}, got $gap", gap >= minGapY - 1f)
            }
        }
    }

    @Test
    fun layoutCalloutNodes_twelveCategoriesLikeRealScreen_showsAllWithoutClippingOrCrossing() {
        // 模擬真實畫面 12 個大分類：1 個 52%、1 個 26%、4 個中型與 6 個密集小分類
        val categories = listOf(
            com.example.accounting.data.local.model.CategoryExpenseSummary(1L, "電話費", "call", 0xFF8A9A86, 12_460L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(2L, "餐飲", "restaurant", 0xFF8A9A86, 6_230L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(3L, "生活費", "home", 0xFF7B92A4, 1_756L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(4L, "股票", "trending_up", 0xFF6E8B74, 1_200L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(5L, "日用品", "shopping_bag", 0xFFC49A76, 960L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(6L, "餘額打平", "balance", 0xFF7A9E9F, 480L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(7L, "交通", "commute", 0xFF958FA8, 240L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(8L, "娛樂", "sports_esports", 0xFFB88B94, 200L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(9L, "醫療", "local_hospital", 0xFFC47D72, 160L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(10L, "服飾", "checkroom", 0xFFB59E7A, 120L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(11L, "洗衣服", "local_laundry_service", 0xFFA6A9A4, 100L),
            com.example.accounting.data.local.model.CategoryExpenseSummary(12L, "其他", "more_horiz", 0xFF7B92A4, 56L)
        )
        val model = com.example.accounting.domain.calculator.PieChartCalculator.buildExpenseCategoryChart(categories)
        org.junit.Assert.assertEquals(12, model.slices.size)

        // 模擬 3x 螢幕像素（canvas 1080 x 918，圓環外半徑 208px，minGapY = 33dp = 99px）
        val centerX = 540f
        val centerY = 459f
        val outerRimR = 208f
        val anchorR = outerRimR + 7.5f
        val elbowR = outerRimR + 33f
        val minGapY = 99f

        var startDeg = -90f
        val candidates = model.slices.mapIndexed { idx, slice ->
            val midDeg = startDeg + slice.sweepAngle / 2f
            startDeg += slice.sweepAngle
            val rad = (midDeg * PI / 180.0).toFloat()
            val cosA = cos(rad)
            val sinA = sin(rad)
            CalloutLabelNode(
                slice = slice,
                midAngleRad = rad,
                isRightSide = cosA >= 0f,
                anchorX = centerX + cosA * anchorR,
                anchorY = centerY + sinA * anchorR,
                elbowX = centerX + cosA * elbowR,
                elbowY = centerY + sinA * elbowR,
                bendX = centerX + cosA * elbowR,
                lineEndX = centerX + cosA * elbowR,
                labelY = centerY + sinA * elbowR,
                isTopSpender = idx == 0
            )
        }

        val placed = layoutCalloutNodes(
            candidates = candidates,
            centerX = centerX,
            centerY = centerY,
            outerRimRadius = outerRimR,
            canvasWidth = 1080f,
            canvasHeight = 918f,
            minGapY = minGapY,
            verticalPadding = 60f,
            columnGapFromRim = 66f,
            safeRingPadding = 18f
        )

        // 所有 12 個分類都必須保留並顯示
        org.junit.Assert.assertEquals(12, placed.size)

        val center = androidx.compose.ui.geometry.Offset(centerX, centerY)

        // 1) 每一條引導線絕不可切入圓環本體
        placed.forEach { node ->
            assertTrue("Expected waypoints for ${node.slice.label}", node.waypoints.size >= 2)
            for (s in 0 until node.waypoints.lastIndex) {
                val distToCenter = distancePointToSegment(center, node.waypoints[s], node.waypoints[s + 1])
                assertTrue(
                    "Segment $s of ${node.slice.label} clips donut ring: dist=$distToCenter < $outerRimR",
                    distToCenter >= outerRimR + 4f
                )
            }
        }

        // 2) 任何兩條引導線絕不互相交叉
        for (i in placed.indices) {
            for (j in i + 1 until placed.size) {
                val ptsA = placed[i].waypoints
                val ptsB = placed[j].waypoints
                for (sa in 0 until ptsA.lastIndex) {
                    for (sb in 0 until ptsB.lastIndex) {
                        assertTrue(
                            "Leader lines of ${placed[i].slice.label} and ${placed[j].slice.label} intersect!",
                            !segmentsProperlyIntersect(ptsA[sa], ptsA[sa + 1], ptsB[sb], ptsB[sb + 1])
                        )
                    }
                }
            }
        }

        // 3) 同側標籤上下嚴格保持 minGapY 且都在可視範圍內
        listOf(true, false).forEach { isRight ->
            val side = placed.filter { it.isRightSide == isRight }.sortedBy { it.labelY }
            side.forEach { node ->
                assertTrue("labelY=${node.labelY} out of bounds", node.labelY in 59f..859f)
            }
            for (i in 1 until side.size) {
                val gap = side[i].labelY - side[i - 1].labelY
                assertTrue("Expected gap >= ${minGapY - 1f}, got $gap", gap >= minGapY - 1f)
            }
        }
    }

    private fun segmentsProperlyIntersect(
        a: androidx.compose.ui.geometry.Offset,
        b: androidx.compose.ui.geometry.Offset,
        c: androidx.compose.ui.geometry.Offset,
        d: androidx.compose.ui.geometry.Offset
    ): Boolean {
        fun cross(p: androidx.compose.ui.geometry.Offset, q: androidx.compose.ui.geometry.Offset, r: androidx.compose.ui.geometry.Offset): Float {
            return (q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x)
        }
        val d1 = cross(a, b, c)
        val d2 = cross(a, b, d)
        val d3 = cross(c, d, a)
        val d4 = cross(c, d, b)
        return ((d1 > 0.5f && d2 < -0.5f) || (d1 < -0.5f && d2 > 0.5f)) &&
            ((d3 > 0.5f && d4 < -0.5f) || (d3 < -0.5f && d4 > 0.5f))
    }
}
