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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.LocalInspectionMode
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

    val isInspectionMode = LocalInspectionMode.current
    var targetProgress by remember(chartModel, isInspectionMode) {
        mutableFloatStateOf(if (isInspectionMode) 1f else 0f)
    }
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

    // 依左右平衡後單側最多標籤數動態計算高度與間距，確保所有分類標籤皆能清楚呈現且絕不重疊
    val maxPerSide = remember(visibleSlices) { estimateMaxCalloutsPerSide(visibleSlices) }
    val calloutMinGapDp = if (maxPerSide >= 6) 33.dp else 38.dp
    val baseChartHeight = when {
        visibleSlices.size >= 5 -> 306.dp
        visibleSlices.size >= 3 -> 282.dp
        else -> 248.dp
    }
    val requiredHeightForLabels = if (maxPerSide <= 1) {
        baseChartHeight
    } else {
        ((maxPerSide - 1) * calloutMinGapDp.value + 56f).dp
    }
    val chartHeight = maxOf(baseChartHeight, requiredHeightForLabels)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            contentAlignment = Alignment.Center
        ) {
            val effectiveDonutDp = minOf(
                donutDiameter,
                (maxWidth - 168.dp).coerceAtLeast(112.dp),
                (chartHeight - 64.dp).coerceAtLeast(112.dp)
            )
            val centerHoleTextWidth = (effectiveDonutDp - 58.dp).coerceAtLeast(64.dp)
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

                            visibleSlices.forEach { slice ->
                                val isSelected = slice.id == selectedSliceId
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
                                    minGapY = calloutMinGapDp.toPx(),
                                    verticalPadding = 20.dp.toPx(),
                                    columnGapFromRim = 22.dp.toPx(),
                                    safeRingPadding = 6.dp.toPx()
                                )

                                val isDenseLayout = maxPerSide >= 6
                                val textGap = 5.dp.toPx()
                                val edgeMargin = 4.dp.toPx()
                                val lineSpacingPx = if (isDenseLayout) 1.dp.toPx() else 2.dp.toPx()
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
                                    val pctText = if (node.slice.amount > 0L && node.slice.percentage < 1.0) {
                                        "<1%"
                                    } else {
                                        "$pctInt%"
                                    }
                                    val labelTitle = node.slice.label.take(5)

                                    val availableWidth = if (node.isRightSide) {
                                        (size.width - node.lineEndX - textGap - edgeMargin).coerceAtLeast(36.dp.toPx())
                                    } else {
                                        (node.lineEndX - textGap - edgeMargin).coerceAtLeast(36.dp.toPx())
                                    }.toInt()

                                    val titleFontSize = when {
                                        isSelected || node.isTopSpender -> if (isDenseLayout) 11.sp else 11.5.sp
                                        isDenseLayout -> 10.sp
                                        else -> 10.5.sp
                                    }
                                    val pctFontSize = if (isDenseLayout) 9.5.sp else 10.sp
                                    val titleColor = if (isSelected) sliceColor else onSurfaceColor
                                    val titleLayout = textMeasurer.measure(
                                        text = labelTitle,
                                        style = TextStyle(
                                            fontSize = titleFontSize,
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
                                            fontSize = pctFontSize,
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

            // 圓環中心摘要數字（嚴格限制於實際內孔寬度內並完全置中，避免碰觸圓環）
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(centerHoleTextWidth)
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

private const val REBALANCE_MAX_ABS_COS = 0.50f

private fun estimateMaxCalloutsPerSide(visibleSlices: List<PieSlice>): Int {
    if (visibleSlices.isEmpty()) return 0
    if (visibleSlices.size == 1) return 1
    var startAngle = -90f
    val rightCos = mutableListOf<Float>()
    val leftCos = mutableListOf<Float>()
    visibleSlices.forEach { slice ->
        val midAngleDeg = startAngle + slice.sweepAngle / 2f
        val cosA = cos((midAngleDeg * PI / 180.0).toFloat())
        if (cosA >= 0f) rightCos.add(cosA) else leftCos.add(cosA)
        startAngle += slice.sweepAngle
    }
    if (visibleSlices.size >= 3) {
        while (rightCos.size - leftCos.size >= 2) {
            val idx = rightCos.indices
                .filter { abs(rightCos[it]) < REBALANCE_MAX_ABS_COS }
                .minByOrNull { abs(rightCos[it]) } ?: break
            leftCos.add(rightCos.removeAt(idx))
        }
        while (leftCos.size - rightCos.size >= 2) {
            val idx = leftCos.indices
                .filter { abs(leftCos[it]) < REBALANCE_MAX_ABS_COS }
                .minByOrNull { abs(leftCos[it]) } ?: break
            rightCos.add(leftCos.removeAt(idx))
        }
    }
    return max(rightCos.size, leftCos.size)
}

/**
 * 計算零重疊、絕不壓到圓環本體且不交叉的左右對齊引導標籤座標：
 * 1. 若某側標籤明顯過多且有接近正上/正下方的區塊，自動平衡分流至較空的一側。
 * 2. 同側依繞圓順/逆時針順序排列，並以等張迴歸（PAVA）雙向展開，充分利用上下留白、
 *    嚴格保持 [minGapY] 間距且不超出上下邊界。
 * 3. 每條引導線皆由圓環外緣徑向延伸至轉折點，跨側節點垂直升／降分層繞過圓環頂底，
 *    並依上下行方向分配外肩分層走廊，確保所有分類標籤零裁切、零交叉。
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
                .filter { abs(cos(it.midAngleRad)) < REBALANCE_MAX_ABS_COS }
                .minByOrNull { abs(cos(it.midAngleRad)) } ?: break
            rightList.remove(candidate)
            leftList.add(candidate.copy(isRightSide = false))
        }
        while (leftList.size - rightList.size >= 2) {
            val candidate = leftList
                .filter { abs(cos(it.midAngleRad)) < REBALANCE_MAX_ABS_COS }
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

    val baseElbows = Array(sorted.size) { idx ->
        val node = sorted[idx]
        Offset(node.elbowX, node.elbowY)
    }
    val isRebalancedFlags = BooleanArray(sorted.size) { idx ->
        (cos(sorted[idx].midAngleRad) >= 0f) != isRightSide
    }
    val unitYs = FloatArray(sorted.size) { idx ->
        val node = sorted[idx]
        val radialDist = hypot(node.elbowX - centerX, node.elbowY - centerY).coerceAtLeast(outerRimRadius + 2f)
        (node.elbowY - centerY) / radialDist
    }

    // 為跨側分流的頂／底節點建立分層拱橋高度（自 baseElbow 垂直升／降，絕不倒退跨入另一側領地）
    val exitPoints = Array(sorted.size) { idx -> baseElbows[idx] }

    val topRebalanced = sorted.indices.filter { isRebalancedFlags[it] && unitYs[it] < -0.15f }
    if (topRebalanced.isNotEmpty()) {
        val topClearance = (centerY - safeR - minY).coerceAtLeast(6f)
        val archStep = (topClearance / (topRebalanced.size + 1.5f)).coerceAtMost(safeR * 0.085f).coerceAtLeast(3.5f)
        val firstNonRebalancedTopIdx = topRebalanced.last() + 1
        var ceilingY = centerY - safeR - 3f
        if (firstNonRebalancedTopIdx < sorted.size && unitYs[firstNonRebalancedTopIdx] < -0.5f) {
            ceilingY = min(ceilingY, baseElbows[firstNonRebalancedTopIdx].y - archStep)
        }
        // 由最接近 12 點鐘的內側節點往外側依序疊高，確保外層水平線完全掠過內層上方
        for (k in topRebalanced.lastIndex downTo 0) {
            val idx = topRebalanced[k]
            val targetY = min(ceilingY, baseElbows[idx].y)
            exitPoints[idx] = Offset(baseElbows[idx].x, targetY)
            ceilingY = targetY - archStep
        }
    }

    val bottomRebalanced = sorted.indices.filter { isRebalancedFlags[it] && unitYs[it] > 0.15f }
    if (bottomRebalanced.isNotEmpty()) {
        val bottomClearance = (maxY - (centerY + safeR)).coerceAtLeast(6f)
        val archStep = (bottomClearance / (bottomRebalanced.size + 1.5f)).coerceAtMost(safeR * 0.085f).coerceAtLeast(3.5f)
        val lastNonRebalancedBottomIdx = bottomRebalanced.first() - 1
        var floorY = centerY + safeR + 3f
        if (lastNonRebalancedBottomIdx >= 0 && unitYs[lastNonRebalancedBottomIdx] > 0.5f) {
            floorY = max(floorY, baseElbows[lastNonRebalancedBottomIdx].y + archStep)
        }
        // 由最接近 6 點鐘的內側節點往外側依序下疊，確保外層水平線完全掠過內層下方
        for (k in bottomRebalanced.indices) {
            val idx = bottomRebalanced[k]
            val targetY = max(floorY, baseElbows[idx].y)
            exitPoints[idx] = Offset(baseElbows[idx].x, targetY)
            floorY = targetY + archStep
        }
    }

    // 計算同側上下行分層走廊 X 座標，避免多條折線在垂直段互相交叉：
    // - 向下折（labelY > exitY）：上方節點走較外側走廊（較靠近 columnX），下方節點走較內側
    // - 向上折（labelY < exitY）：上方節點走較內側走廊（較靠近圓環），下方節點走較外側
    val downIndices = sorted.indices.filter { sorted[it].labelY > exitPoints[it].y + 1f }
    val upIndices = sorted.indices.filter { sorted[it].labelY < exitPoints[it].y - 1f }
    val shoulderXs = FloatArray(sorted.size) { centerX + dir * (safeR + corridorWidth * 0.5f) }

    if (downIndices.isNotEmpty()) {
        val total = downIndices.size
        downIndices.forEachIndexed { pos, idx ->
            // pos=0 為最上方（需要最外側），pos=total-1 為最下方（最內側）
            val laneFraction = (total - pos).toFloat() / (total + 1).toFloat()
            val rawX = centerX + dir * (safeR + corridorWidth * (0.18f + 0.72f * laneFraction))
            shoulderXs[idx] = if (isRightSide) {
                max(rawX, exitPoints[idx].x + 2f).coerceAtMost(columnX - 2f)
            } else {
                min(rawX, exitPoints[idx].x - 2f).coerceAtLeast(columnX + 2f)
            }
        }
        // 內到外強制單調（下到上遞增／遞減），避免被 exitPoints.x 推擠後亂序交叉
        for (pos in downIndices.lastIndex - 1 downTo 0) {
            val outerIdx = downIndices[pos]
            val innerIdx = downIndices[pos + 1]
            val minGapX = (corridorWidth / (total + 2f)).coerceAtLeast(1.5f)
            shoulderXs[outerIdx] = if (isRightSide) {
                max(shoulderXs[outerIdx], shoulderXs[innerIdx] + minGapX).coerceAtMost(columnX - 2f)
            } else {
                min(shoulderXs[outerIdx], shoulderXs[innerIdx] - minGapX).coerceAtLeast(columnX + 2f)
            }
        }
    }

    if (upIndices.isNotEmpty()) {
        val total = upIndices.size
        upIndices.forEachIndexed { pos, idx ->
            // pos=0 為最上方（需要最內側），pos=total-1 為最下方（最外側）
            val laneFraction = (pos + 1).toFloat() / (total + 1).toFloat()
            val rawX = centerX + dir * (safeR + corridorWidth * (0.18f + 0.72f * laneFraction))
            shoulderXs[idx] = if (isRightSide) {
                max(rawX, exitPoints[idx].x + 2f).coerceAtMost(columnX - 2f)
            } else {
                min(rawX, exitPoints[idx].x - 2f).coerceAtLeast(columnX + 2f)
            }
        }
        // 內到外強制單調（上到下遞增／遞減）
        for (pos in 1 until upIndices.size) {
            val outerIdx = upIndices[pos]
            val innerIdx = upIndices[pos - 1]
            val minGapX = (corridorWidth / (total + 2f)).coerceAtLeast(1.5f)
            shoulderXs[outerIdx] = if (isRightSide) {
                max(shoulderXs[outerIdx], shoulderXs[innerIdx] + minGapX).coerceAtMost(columnX - 2f)
            } else {
                min(shoulderXs[outerIdx], shoulderXs[innerIdx] - minGapX).coerceAtLeast(columnX + 2f)
            }
        }
    }

    val useStrictCorridor = sorted.size >= 4 || topRebalanced.isNotEmpty() || bottomRebalanced.isNotEmpty()

    sorted.forEachIndexed { idx, node ->
        val anchor = Offset(node.anchorX, node.anchorY)
        val baseElbow = baseElbows[idx]
        val exitPt = exitPoints[idx]
        val end = Offset(columnX, node.labelY)

        val dyLabel = node.labelY - centerY
        val safeEdgeAtLabelY = if (abs(dyLabel) < safeR) {
            centerX + dir * sqrt((safeR * safeR - dyLabel * dyLabel).coerceAtLeast(0f))
        } else {
            val diagStep = abs(node.labelY - exitPt.y).coerceAtMost(abs(columnX - exitPt.x) * 0.45f)
            exitPt.x + dir * diagStep
        }

        val candidateBendX = if (isRightSide) {
            max(exitPt.x, safeEdgeAtLabelY).coerceAtMost(columnX - 3f)
        } else {
            min(exitPt.x, safeEdgeAtLabelY).coerceAtLeast(columnX + 3f)
        }
        val bend = Offset(candidateBendX, node.labelY)

        val directClipsRing = distancePointToSegment(center, exitPt, bend) < safeR - 0.5f
        val elbowInsideLabelSide = (exitPt.x - centerX) * dir < 0f && abs(exitPt.y - centerY) < safeR

        val waypoints = if (!useStrictCorridor && !directClipsRing && !elbowInsideLabelSide) {
            buildCompactWaypoints(listOf(anchor, baseElbow, exitPt, bend, end))
        } else {
            val sx = shoulderXs[idx]
            val shoulder1 = Offset(sx, exitPt.y)
            val shoulder2 = Offset(sx, node.labelY)
            buildCompactWaypoints(listOf(anchor, baseElbow, exitPt, shoulder1, shoulder2, end))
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
