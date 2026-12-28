package com.example.accounting.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accounting.domain.calculator.PieChartUiModel
import com.example.accounting.domain.calculator.PieSlice
import com.example.accounting.domain.util.DateAndCurrencyUtils
import com.example.accounting.ui.theme.AccountingTheme
import com.example.accounting.ui.theme.IconRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal data class CalloutLabelNode(
    val slice: PieSlice,
    val midAngleRad: Float,
    val isRightSide: Boolean,
    val anchorX: Float,
    val anchorY: Float,
    val elbowX: Float,
    val elbowY: Float,
    var bendX: Float,
    var lineEndX: Float,
    var labelY: Float,
    val isTopSpender: Boolean,
    var waypoints: List<Offset> = emptyList()
)

private data class CachedCalloutDrawItem(
    val sliceColor: Color,
    val isSelected: Boolean,
    val anchor: Offset,
    val dotRadius: Float,
    val path: Path,
    val lineStroke: Stroke,
    val titleLayout: TextLayoutResult,
    val pctLayout: TextLayoutResult,
    val titleColor: Color,
    val titleTopLeft: Offset,
    val pctTopLeft: Offset
)

@Composable
fun MorandiDonutChart(
    chartModel: PieChartUiModel,
    selectedSliceId: String?,
    onSliceClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    donutDiameter: Dp = 144.dp,
    onSliceDrillDown: ((PieSlice) -> Unit)? = null,
    drillDownActionLabel: (PieSlice) -> String = { "查看「${it.label}」小分類圖表" },
    drillDownContentDescription: String = "查看小分類",
    hintText: String? = null
) {
    val ext = AccountingTheme.extendedColors
    val selectedSlice = chartModel.slices.firstOrNull { it.id == selectedSliceId }
    val textMeasurer = rememberTextMeasurer()
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant

    var targetProgress by remember(chartModel) { mutableFloatStateOf(0f) }
    LaunchedEffect(chartModel) {
        targetProgress = 1f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "pieSweepAnimation"
    )

    val visibleSlices = remember(chartModel) {
        chartModel.slices.filter { it.sweepAngle > 0f }
    }
    val topSliceId = remember(visibleSlices) {
        visibleSlices.maxByOrNull { it.amount }?.id
    }
    val maxAmount = remember(chartModel) {
        chartModel.slices.maxOfOrNull { it.amount }?.coerceAtLeast(1L) ?: 1L
    }

    // 依圖表上的標籤數量自動提供充足垂直空間，避免標籤上下擠壓重疊
    val calloutCount = visibleSlices.size.coerceAtMost(6)
    val chartHeight = when {
        calloutCount >= 5 -> 306.dp
        calloutCount >= 3 -> 282.dp
        else -> 248.dp
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            contentAlignment = Alignment.Center
        ) {
            // A12：以 drawWithCache 快取圓環幾何、拉線 Path 與文字排版，動畫幀僅讀取 animatedProgress 繪製
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(visibleSlices, donutDiameter, selectedSliceId, onSliceDrillDown) {
                        detectTapGestures { tapOffset ->
                            if (visibleSlices.isEmpty()) return@detectTapGestures
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val dist = hypot(tapOffset.x - center.x, tapOffset.y - center.y)
                            val outerRadius = (donutDiameter.toPx() / 2f) + 18.dp.toPx()
                            val innerRadius = (donutDiameter.toPx() / 2f) - 38.dp.toPx()
                            if (dist < innerRadius || dist > outerRadius) return@detectTapGestures

                            var angleDeg = Math.toDegrees(
                                atan2((tapOffset.y - center.y).toDouble(), (tapOffset.x - center.x).toDouble())
                            ).toFloat()
                            angleDeg = (angleDeg + 90f + 360f) % 360f

                            var acc = 0f
                            visibleSlices.forEach { slice ->
                                val end = acc + slice.sweepAngle
                                if (angleDeg >= acc && angleDeg < end) {
                                    val sliceCanDrill = slice.drillDownCategoryId != null || slice.drillDownSubcategoryId != null
                                    if (slice.id == selectedSliceId && sliceCanDrill && onSliceDrillDown != null) {
                                        onSliceDrillDown(slice)
                                    } else {
                                        onSliceClick(slice.id)
                                    }
                                    return@detectTapGestures
                                }
                                acc = end
                            }
                        }
                    }
                    .drawWithCache {
                        val baseStrokeWidth = 23.dp.toPx()
                        val selectedStrokeWidth = 28.dp.toPx()
                        val baseStroke = Stroke(width = baseStrokeWidth, cap = StrokeCap.Butt)
                        val selectedStroke = Stroke(width = selectedStrokeWidth, cap = StrokeCap.Butt)
                        val emptyStroke = Stroke(width = baseStrokeWidth)

                        // 確保左右各有充足標籤欄寬，圓環不壓縮文字區
                        val maxDonutByWidth = (size.width - 168.dp.toPx()).coerceAtLeast(112.dp.toPx())
                        val maxDonutByHeight = (size.height - 64.dp.toPx()).coerceAtLeast(112.dp.toPx())
                        val donutSizePx = donutDiameter.toPx().coerceAtMost(min(maxDonutByWidth, maxDonutByHeight))
                        val arcDiameter = (donutSizePx - selectedStrokeWidth).coerceAtLeast(72.dp.toPx())
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val topLeft = Offset(center.x - arcDiameter / 2f, center.y - arcDiameter / 2f)
                        val arcSize = Size(arcDiameter, arcDiameter)

                        val gapDegrees = if (visibleSlices.size > 1) 1.6f else 0f
                        val cachedCallouts: List<CachedCalloutDrawItem> = if (chartModel.isEmpty || visibleSlices.isEmpty()) {
                            emptyList()
                        } else {
                            var finalStartAngle = -90f
                            val rawCandidates = mutableListOf<CalloutLabelNode>()
                            val outerRimRadius = arcDiameter / 2f + baseStrokeWidth / 2f

                            val calloutAllowedIds = visibleSlices
                                .sortedByDescending { it.amount }
                                .take(6)
                                .map { it.id }
                                .toSet()

                            visibleSlices.forEach { slice ->
                                val isSelected = slice.id == selectedSliceId
                                if (slice.id in calloutAllowedIds) {
                                    val midAngleDeg = if (visibleSlices.size == 1) {
                                        0f
                                    } else {
                                        finalStartAngle + slice.sweepAngle / 2f
                                    }
                                    val midRad = (midAngleDeg * PI / 180.0).toFloat()
                                    val cosA = cos(midRad)
                                    val sinA = sin(midRad)
                                    val rimR = outerRimRadius + if (isSelected) 4.5.dp.toPx() else 2.5.dp.toPx()
                                    val elbowR = outerRimRadius + 11.dp.toPx()
                                    val anchorX = center.x + cosA * rimR
                                    val anchorY = center.y + sinA * rimR
                                    val elbowX = center.x + cosA * elbowR
                                    val elbowY = center.y + sinA * elbowR

                                    rawCandidates += CalloutLabelNode(
                                        slice = slice,
                                        midAngleRad = midRad,
                                        isRightSide = cosA >= 0f,
                                        anchorX = anchorX,
                                        anchorY = anchorY,
                                        elbowX = elbowX,
                                        elbowY = elbowY,
                                        bendX = elbowX,
                                        lineEndX = elbowX,
                                        labelY = elbowY,
                                        isTopSpender = slice.id == topSliceId && visibleSlices.size > 1
                                    )
                                }
                                finalStartAngle += slice.sweepAngle
                            }

                            if (rawCandidates.isEmpty()) {
                                emptyList()
                            } else {
                                val placedNodes = layoutCalloutNodes(
                                    candidates = rawCandidates,
                                    centerX = center.x,
                                    centerY = center.y,
                                    outerRimRadius = outerRimRadius,
                                    canvasWidth = size.width,
                                    canvasHeight = size.height,
                                    minGapY = 38.dp.toPx(),
                                    verticalPadding = 22.dp.toPx(),
                                    columnGapFromRim = 20.dp.toPx(),
                                    safeRingPadding = 6.dp.toPx()
                                )

                                val textGap = 5.dp.toPx()
                                val edgeMargin = 4.dp.toPx()
                                val lineSpacingPx = 2.dp.toPx()
                                val boldLineStroke = Stroke(
                                    width = 1.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                                val normalLineStroke = Stroke(
                                    width = 1.15.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )

                                placedNodes.map { node ->
                                    val isSelected = node.slice.id == selectedSliceId
                                    val sliceColor = Color(node.slice.colorHex)
                                    val pts = node.waypoints.ifEmpty {
                                        listOf(
                                            Offset(node.anchorX, node.anchorY),
                                            Offset(node.bendX, node.labelY),
                                            Offset(node.lineEndX, node.labelY)
                                        )
                                    }
                                    val path = Path().apply {
                                        moveTo(pts.first().x, pts.first().y)
                                        for (idx in 1 until pts.size) {
                                            lineTo(pts[idx].x, pts[idx].y)
                                        }
                                    }

                                    val pctInt = node.slice.percentage.roundToInt()
                                    val pctText = if (node.slice.percentage in 0.1f..0.9f) "<1%" else "$pctInt%"
                                    val labelTitle = node.slice.label.take(5)

                                    val availableWidth = if (node.isRightSide) {
                                        (size.width - node.lineEndX - textGap - edgeMargin).coerceAtLeast(36.dp.toPx())
                                    } else {
                                        (node.lineEndX - textGap - edgeMargin).coerceAtLeast(36.dp.toPx())
                                    }.toInt()

                                    val titleColor = if (isSelected) sliceColor else onSurfaceColor
                                    val titleLayout = textMeasurer.measure(
                                        text = labelTitle,
                                        style = TextStyle(
                                            fontSize = if (isSelected || node.isTopSpender) 11.5.sp else 10.5.sp,
                                            fontWeight = if (isSelected || node.isTopSpender) FontWeight.Bold else FontWeight.SemiBold,
                                            color = titleColor
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        constraints = Constraints(maxWidth = availableWidth)
                                    )
                                    val pctLayout = textMeasurer.measure(
                                        text = pctText,
                                        style = TextStyle(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = sliceColor
                                        ),
                                        maxLines = 1,
                                        constraints = Constraints(maxWidth = availableWidth)
                                    )

                                    val totalTextH = titleLayout.size.height + lineSpacingPx + pctLayout.size.height
                                    val textTop = (node.labelY - totalTextH / 2f).coerceIn(2f, size.height - totalTextH - 2f)
                                    val titleX = if (node.isRightSide) {
                                        node.lineEndX + textGap
                                    } else {
                                        (node.lineEndX - textGap - titleLayout.size.width).coerceAtLeast(edgeMargin)
                                    }
                                    val pctX = if (node.isRightSide) {
                                        node.lineEndX + textGap
                                    } else {
                                        (node.lineEndX - textGap - pctLayout.size.width).coerceAtLeast(edgeMargin)
                                    }

                                    CachedCalloutDrawItem(
                                        sliceColor = sliceColor,
                                        isSelected = isSelected,
                                        anchor = Offset(node.anchorX, node.anchorY),
                                        dotRadius = if (isSelected) 2.8.dp.toPx() else 2.0.dp.toPx(),
                                        path = path,
                                        lineStroke = if (isSelected || node.isTopSpender) boldLineStroke else normalLineStroke,
                                        titleLayout = titleLayout,
                                        pctLayout = pctLayout,
                                        titleColor = titleColor,
                                        titleTopLeft = Offset(titleX, textTop),
                                        pctTopLeft = Offset(pctX, textTop + titleLayout.size.height + lineSpacingPx)
                                    )
                                }
                            }
                        }

                        onDrawBehind {
                            if (chartModel.isEmpty || visibleSlices.isEmpty()) {
                                drawArc(
                                    color = ext.sageLight,
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = emptyStroke
                                )
                            } else {
                                val progress = animatedProgress
                                var animatedStartAngle = -90f
                                visibleSlices.forEach { slice ->
                                    val isSelected = slice.id == selectedSliceId
                                    val actualSweep = ((slice.sweepAngle - gapDegrees).coerceAtLeast(1.2f)) * progress
                                    drawArc(
                                        color = Color(slice.colorHex),
                                        startAngle = animatedStartAngle,
                                        sweepAngle = actualSweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = if (isSelected) selectedStroke else baseStroke
                                    )
                                    animatedStartAngle += slice.sweepAngle * progress
                                }

                                val labelAlpha = ((progress - 0.65f) / 0.35f).coerceIn(0f, 1f)
                                if (labelAlpha > 0.02f && cachedCallouts.isNotEmpty()) {
                                    cachedCallouts.forEach { item ->
                                        drawCircle(
                                            color = item.sliceColor.copy(alpha = labelAlpha),
                                            radius = item.dotRadius,
                                            center = item.anchor
                                        )
                                        drawPath(
                                            path = item.path,
                                            color = item.sliceColor.copy(
                                                alpha = (if (item.isSelected) 0.95f else 0.80f) * labelAlpha
                                            ),
                                            style = item.lineStroke
                                        )
                                        drawText(
                                            textLayoutResult = item.titleLayout,
                                            color = item.titleColor,
                                            alpha = labelAlpha,
                                            topLeft = item.titleTopLeft
                                        )
                                        drawText(
                                            textLayoutResult = item.pctLayout,
                                            color = item.sliceColor,
                                            alpha = labelAlpha,
                                            topLeft = item.pctTopLeft
                                        )
                                    }
                                }
                            }
                        }
                    }
            )

            // 圓環中心摘要數字
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width((donutDiameter - 48.dp).coerceAtLeast(72.dp))
            ) {
                val centerLabel = selectedSlice?.label ?: chartModel.centerTitle
                val centerAmountText = when {
                    selectedSlice != null -> DateAndCurrencyUtils.formatAmount(selectedSlice.amount)
                    chartModel.isEmpty -> "NT$ 0"
                    else -> DateAndCurrencyUtils.formatAmount(chartModel.centerAmount)
                }
                val centerValueColor = when {
                    selectedSlice != null -> Color(selectedSlice.colorHex)
                    chartModel.isOverdraft -> ext.expense
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurfaceVariantColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = centerAmountText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = centerValueColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selectedSlice != null) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = DateAndCurrencyUtils.formatPercentage(selectedSlice.percentage),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(selectedSlice.colorHex)
                    )
                }
            }
        }

        if (selectedSlice != null &&
            (selectedSlice.drillDownCategoryId != null || selectedSlice.drillDownSubcategoryId != null) &&
            onSliceDrillDown != null
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(selectedSlice.colorHex).copy(alpha = 0.16f))
                    .clickable { onSliceDrillDown(selectedSlice) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = drillDownActionLabel(selectedSlice),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(selectedSlice.colorHex)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Color(selectedSlice.colorHex),
                    modifier = Modifier.size(16.dp)
                )
            }
        } else if (!hintText.isNullOrBlank() && chartModel.slices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = hintText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (chartModel.isOverdraft && chartModel.overdraftAmount > 0L) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ext.expense.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "本月透支 ${DateAndCurrencyUtils.formatAmount(chartModel.overdraftAmount)}（結餘以 0.0% 顯示）",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = ext.expense
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (chartModel.slices.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                chartModel.slices.forEachIndexed { index, slice ->
                    val canDrill = (slice.drillDownCategoryId != null || slice.drillDownSubcategoryId != null) &&
                        onSliceDrillDown != null
                    PieLegendRow(
                        rank = index + 1,
                        isTopSpender = slice.id == topSliceId && chartModel.slices.size > 1,
                        relativeRatio = (slice.amount.toFloat() / maxAmount.toFloat()).coerceIn(0.04f, 1f),
                        slice = slice,
                        isSelected = slice.id == selectedSliceId,
                        canDrillDown = canDrill,
                        drillDownContentDescription = drillDownContentDescription,
                        onClick = {
                            if (canDrill) {
                                onSliceDrillDown(slice)
                            } else {
                                onSliceClick(slice.id)
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * 計算零重疊、絕不壓到圓環本體且不交叉的左右對齊引導標籤座標：
 * 1. 若某側標籤明顯過多且有接近正上/正下方的區塊，自動平衡分流至較空的一側。
 * 2. 同側依繞圓順/逆時針順序排列，並以等張迴歸（PAVA）雙向展開，充分利用上下留白、
 *    嚴格保持 [minGapY] 間距且不超出上下邊界。
 * 3. 每條引導線皆由圓環外緣徑向延伸至轉折點，若直線會逼近圓環或與相鄰線交叉，
 *    自動改走分層外肩走廊繞行，保證零裁切圓環、零交叉。
 */
internal fun layoutCalloutNodes(
    candidates: List<CalloutLabelNode>,
    centerX: Float,
    centerY: Float,
    outerRimRadius: Float,
    canvasWidth: Float,
    canvasHeight: Float,
    minGapY: Float,
    verticalPadding: Float,
    columnGapFromRim: Float,
    safeRingPadding: Float
): List<CalloutLabelNode> {
    if (candidates.isEmpty()) return emptyList()

    val rightList = candidates.filter { it.isRightSide }.toMutableList()
    val leftList = candidates.filter { !it.isRightSide }.toMutableList()

    // 只有 1～2 個分類時維持各自自然位置，不左右搬移；
    // 3 個以上分類較擁擠時才啟用左右平衡分流與避讓。
    if (candidates.size >= 3) {
        while (rightList.size - leftList.size >= 2) {
            val candidate = rightList
                .filter { abs(cos(it.midAngleRad)) < 0.42f }
                .minByOrNull { abs(cos(it.midAngleRad)) } ?: break
            rightList.remove(candidate)
            leftList.add(candidate.copy(isRightSide = false))
        }
        while (leftList.size - rightList.size >= 2) {
            val candidate = leftList
                .filter { abs(cos(it.midAngleRad)) < 0.42f }
                .minByOrNull { abs(cos(it.midAngleRad)) } ?: break
            leftList.remove(candidate)
            rightList.add(candidate.copy(isRightSide = true))
        }
    }

    val minY = verticalPadding
    val maxY = (canvasHeight - verticalPadding).coerceAtLeast(minY)
    val rightColumnX = (centerX + outerRimRadius + columnGapFromRim).coerceAtMost(canvasWidth * 0.76f)
    val leftColumnX = (centerX - outerRimRadius - columnGapFromRim).coerceAtLeast(canvasWidth * 0.24f)
    val maxHalfSpan = min(rightColumnX - centerX, centerX - leftColumnX)
    val safeR = (outerRimRadius + safeRingPadding).coerceAtMost((maxHalfSpan - 2f).coerceAtLeast(outerRimRadius + 1f))

    val resolvedRight = layoutSingleSide(
        nodes = rightList,
        isRightSide = true,
        preserveNaturalY = candidates.size <= 2,
        centerX = centerX,
        centerY = centerY,
        outerRimRadius = outerRimRadius,
        safeR = safeR,
        columnX = rightColumnX,
        minGapY = minGapY,
        minY = minY,
        maxY = maxY
    )

    val resolvedLeft = layoutSingleSide(
        nodes = leftList,
        isRightSide = false,
        preserveNaturalY = candidates.size <= 2,
        centerX = centerX,
        centerY = centerY,
        outerRimRadius = outerRimRadius,
        safeR = safeR,
        columnX = leftColumnX,
        minGapY = minGapY,
        minY = minY,
        maxY = maxY
    )

    return resolvedRight + resolvedLeft
}

private fun layoutSingleSide(
    nodes: List<CalloutLabelNode>,
    isRightSide: Boolean,
    preserveNaturalY: Boolean,
    centerX: Float,
    centerY: Float,
    outerRimRadius: Float,
    safeR: Float,
    columnX: Float,
    minGapY: Float,
    minY: Float,
    maxY: Float
): List<CalloutLabelNode> {
    if (nodes.isEmpty()) return emptyList()
    val dir = if (isRightSide) 1f else -1f

    val sorted = nodes.sortedBy { sideAngularOrder(it.midAngleRad, isRightSide) }

    if (preserveNaturalY) {
        sorted.forEach { node ->
            node.labelY = node.elbowY.coerceIn(minY, maxY)
        }
    } else {
        resolveSideVerticalOverlaps(sorted, minGapY, minY, maxY)
    }

    val center = Offset(centerX, centerY)
    val corridorWidth = (abs(columnX - centerX) - safeR).coerceAtLeast(2f)

    // 先依外圈高度與角度決定每個節點的徑向起點與非交叉折線路徑
    sorted.forEachIndexed { idx, node ->
        val anchor = Offset(node.anchorX, node.anchorY)
        val radialDist = hypot(node.elbowX - centerX, node.elbowY - centerY).coerceAtLeast(outerRimRadius + 2f)
        val unitX = (node.elbowX - centerX) / radialDist
        val unitY = (node.elbowY - centerY) / radialDist

        // 被跨側分流的節點（位於頂部或底部中線另一側），確保徑向延伸點嚴格高於/低於圓環頂底，
        // 這樣水平橫跨上方/下方時絕不會切到圓環或撞到鄰近節點。
        val isRebalanced = (cos(node.midAngleRad) >= 0f) != isRightSide
        var elbowR = radialDist
        if (isRebalanced && abs(unitY) > 0.2f) {
            val requiredR = (safeR + 3f) / abs(unitY)
            elbowR = max(elbowR, requiredR)
        }
        // 當多個小切片密集擠在頂部或底部時，越靠近 12/6 點鐘的徑向稍微多伸出一點，讓折線層次分明不貼在一起
        if (sorted.size >= 3 && abs(unitY) > 0.85f) {
            val distFromPoleIdx = if (unitY < 0f) idx else (sorted.lastIndex - idx)
            val tierBoost = ((2 - distFromPoleIdx).coerceAtLeast(0)) * (corridorWidth * 0.18f)
            elbowR += tierBoost
        }

        val elbow = Offset(centerX + unitX * elbowR, centerY + unitY * elbowR)
        val dyLabel = node.labelY - centerY
        val safeEdgeAtLabelY = if (abs(dyLabel) < safeR) {
            centerX + dir * sqrt((safeR * safeR - dyLabel * dyLabel).coerceAtLeast(0f))
        } else {
            val diagStep = abs(node.labelY - elbow.y).coerceAtMost(abs(columnX - elbow.x) * 0.45f)
            elbow.x + dir * diagStep
        }

        val candidateBendX = if (isRightSide) {
            max(elbow.x, safeEdgeAtLabelY).coerceAtMost(columnX - 3f)
        } else {
            min(elbow.x, safeEdgeAtLabelY).coerceAtLeast(columnX + 3f)
        }
        val bend = Offset(candidateBendX, node.labelY)
        val end = Offset(columnX, node.labelY)

        val directClipsRing = distancePointToSegment(center, elbow, bend) < safeR - 0.5f
        val elbowInsideLabelSide = (elbow.x - centerX) * dir < 0f && abs(elbow.y - centerY) < safeR

        val waypoints = if (!directClipsRing && !elbowInsideLabelSide) {
            buildCompactWaypoints(listOf(anchor, elbow, bend, end))
        } else {
            // 改走外肩分層走廊：同側越靠近頂/底部的節點走越外側走廊，保證零裁切圓環且彼此絕不交叉
            val isUpper = elbow.y <= centerY
            val laneRank = if (isUpper) {
                (sorted.lastIndex - idx).coerceAtLeast(0)
            } else {
                idx
            }
            val laneFraction = (laneRank + 1).toFloat() / (sorted.size + 1).toFloat()
            val shoulderOffset = (corridorWidth * (0.25f + 0.65f * laneFraction)).coerceAtMost(corridorWidth - 1.5f)
            val shoulderX = centerX + dir * (safeR + shoulderOffset)
            val shoulderXClamped = if (isRightSide) {
                max(shoulderX, elbow.x).coerceAtMost(columnX - 2f)
            } else {
                min(shoulderX, elbow.x).coerceAtLeast(columnX + 2f)
            }
            val shoulder1 = Offset(shoulderXClamped, elbow.y)
            val shoulder2 = Offset(shoulderXClamped, node.labelY)
            buildCompactWaypoints(listOf(anchor, elbow, shoulder1, shoulder2, end))
        }

        node.lineEndX = columnX
        node.bendX = if (waypoints.size >= 2) waypoints[waypoints.size - 2].x else candidateBendX
        node.waypoints = waypoints
    }

    return sorted
}

private fun sideAngularOrder(midAngleRad: Float, isRightSide: Boolean): Float {
    val halfPi = (PI / 2.0).toFloat()
    val twoPi = (PI * 2.0).toFloat()
    val raw = if (isRightSide) {
        midAngleRad + halfPi
    } else {
        -halfPi - midAngleRad
    }
    var wrapped = raw % twoPi
    if (wrapped < -halfPi) wrapped += twoPi
    if (wrapped >= 3f * halfPi) wrapped -= twoPi
    return wrapped
}

private fun buildCompactWaypoints(points: List<Offset>): List<Offset> {
    val result = ArrayList<Offset>(points.size)
    for (pt in points) {
        val last = result.lastOrNull()
        if (last == null || hypot(pt.x - last.x, pt.y - last.y) > 0.75f) {
            result.add(pt)
        }
    }
    return result
}

internal fun distancePointToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-6f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
    val projX = a.x + t * dx
    val projY = a.y + t * dy
    return hypot(p.x - projX, p.y - projY)
}

private fun resolveSideVerticalOverlaps(
    nodes: List<CalloutLabelNode>,
    minGapY: Float,
    minY: Float,
    maxY: Float
): List<CalloutLabelNode> {
    if (nodes.isEmpty()) return emptyList()
    if (nodes.size == 1) {
        nodes[0].labelY = nodes[0].elbowY.coerceIn(minY, maxY)
        return nodes
    }

    // 等張迴歸（Pool Adjacent Violators）：讓群聚的標籤同時向空白的上方與下方均勻散開，
    // 而不是單向硬推向下導致線條切入圓環。
    class Block(var sum: Float, var count: Int, val startIdx: Int) {
        val avg: Float get() = sum / count
    }

    val blocks = mutableListOf<Block>()
    for (i in nodes.indices) {
        val shifted = nodes[i].elbowY - i * minGapY
        blocks.add(Block(sum = shifted, count = 1, startIdx = i))
        while (blocks.size >= 2 && blocks[blocks.size - 2].avg > blocks.last().avg) {
            val last = blocks.removeAt(blocks.lastIndex)
            val prev = blocks.last()
            prev.sum += last.sum
            prev.count += last.count
        }
    }

    val ys = FloatArray(nodes.size)
    for (block in blocks) {
        val base = block.avg
        for (k in 0 until block.count) {
            val idx = block.startIdx + k
            ys[idx] = base + idx * minGapY
        }
    }

    if (ys.first() < minY) {
        ys[0] = minY
        for (i in 1 until ys.size) {
            ys[i] = max(ys[i], ys[i - 1] + minGapY)
        }
    }
    if (ys.last() > maxY) {
        ys[ys.lastIndex] = maxY
        for (i in ys.lastIndex - 1 downTo 0) {
            ys[i] = min(ys[i], ys[i + 1] - minGapY)
        }
    }
    if (ys.first() < minY) {
        val step = (maxY - minY) / (ys.size - 1)
        for (i in ys.indices) {
            ys[i] = minY + i * step
        }
    }

    nodes.forEachIndexed { idx, node ->
        node.labelY = ys[idx]
    }
    return nodes
}

@Composable
private fun PieLegendRow(
    rank: Int,
    isTopSpender: Boolean,
    relativeRatio: Float,
    slice: PieSlice,
    isSelected: Boolean,
    canDrillDown: Boolean,
    drillDownContentDescription: String,
    onClick: () -> Unit
) {
    val ext = AccountingTheme.extendedColors
    val sliceColor = Color(slice.colorHex)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) sliceColor.copy(alpha = 0.10f) else ext.contentCard)
            .then(
                if (isSelected) {
                    Modifier.border(1.dp, sliceColor.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(sliceColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = IconRegistry.resolve(slice.iconKey),
                contentDescription = slice.label,
                tint = sliceColor,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = slice.label,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!slice.subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ext.sageLight)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = slice.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.sageDark,
                            maxLines = 1
                        )
                    }
                }
                if (isTopSpender) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(sliceColor.copy(alpha = 0.18f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "#1 最高",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = sliceColor
                        )
                    }
                } else if (rank <= 3) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ext.sageLight)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(relativeRatio)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(sliceColor)
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = DateAndCurrencyUtils.formatAmount(slice.amount),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = DateAndCurrencyUtils.formatPercentage(slice.percentage),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = sliceColor
            )
        }

        if (canDrillDown) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = drillDownContentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
