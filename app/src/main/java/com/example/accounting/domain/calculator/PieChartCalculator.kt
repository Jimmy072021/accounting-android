package com.example.accounting.domain.calculator

import com.example.accounting.data.local.TransactionType
import com.example.accounting.data.local.entity.CategoryEntity
import com.example.accounting.data.local.entity.SubcategoryEntity
import com.example.accounting.data.local.model.CategoryExpenseSummary
import com.example.accounting.data.local.model.SubcategoryExpenseSummary
import com.example.accounting.data.local.model.TransactionWithDetails
import java.util.Locale
import kotlin.math.floor

data class PieSlice(
    val id: String,
    val label: String,
    val amount: Long,
    val percentage: Double,     // 四捨五入至小數第 1 位，所有正值區塊加總為 100.0
    val sweepAngle: Float,      // 繪圖角度（總和 360f，0 金額不繪弧段）
    val colorHex: Long,
    val iconKey: String? = null,
    val subtitle: String? = null,
    val drillDownCategoryId: Long? = null,
    val drillDownSubcategoryId: Long? = null
)

data class PieChartUiModel(
    val slices: List<PieSlice> = emptyList(),
    val isEmpty: Boolean = true,
    val centerTitle: String = "",
    val centerAmount: Long = 0L,
    val isOverdraft: Boolean = false,
    val overdraftAmount: Long = 0L
)

object PieChartCalculator {

    private const val COLOR_INCOME = 0xFF67896B
    private const val COLOR_EXPENSE = 0xFFC47D72
    private const val COLOR_BALANCE = 0xFFB59E7A

    private val SUBCATEGORY_MORANDI_PALETTE = listOf(
        0xFF8A9A86, // 鼠尾草綠
        0xFFC49A76, // 暖燕麥橘
        0xFF7B92A4, // 霧藍灰
        0xFFB88B94, // 乾燥玫瑰
        0xFF958FA8, // 薰衣草霧紫
        0xFF7A9E9F, // 莫蘭迪青灰
        0xFFC47D72, // 陶土紅棕
        0xFFB59E7A, // 奶茶卡其
        0xFF6E8B74, // 深森林綠
        0xFFA6A9A4  // 霧灰石
    )

    /**
     * 模式一：當月「收入、支出、結餘」佔比圓餅圖
     * 若結餘 <= 0（透支或剛好歸零），結餘區塊金額夾限為 0（0.0%），並額外標示透支金額。
     */
    fun buildOverviewChart(summary: MonthlyBalanceSummary): PieChartUiModel {
        val income = summary.totalIncome.coerceAtLeast(0L)
        val expense = summary.totalExpense.coerceAtLeast(0L)
        val positiveBalance = summary.cumulativeBalance.coerceAtLeast(0L)

        val totalForChart = income + expense + positiveBalance
        if (totalForChart <= 0L) {
            return PieChartUiModel(
                slices = emptyList(),
                isEmpty = true,
                centerTitle = "本月尚無資料",
                centerAmount = 0L,
                isOverdraft = summary.isOverdraft,
                overdraftAmount = summary.overdraftAmount
            )
        }

        val rawItems = listOf(
            RawPieItem("income", "本月收入", income, COLOR_INCOME, "trending_up"),
            RawPieItem("expense", "本月支出", expense, COLOR_EXPENSE, "trending_down"),
            RawPieItem("balance", "累積結餘", positiveBalance, COLOR_BALANCE, "savings")
        )

        val slices = computeSlices(rawItems)
        val centerTitle = if (summary.isOverdraft) "本月已透支" else "累積結餘"
        val centerAmount = if (summary.isOverdraft) summary.overdraftAmount else summary.cumulativeBalance

        return PieChartUiModel(
            slices = slices,
            isEmpty = false,
            centerTitle = centerTitle,
            centerAmount = centerAmount,
            isOverdraft = summary.isOverdraft,
            overdraftAmount = summary.overdraftAmount
        )
    }

    /**
     * 模式二：「各支出大分類佔比」圓餅圖（可點擊任一大分類深入檢視小分類）
     */
    fun buildExpenseCategoryChart(categories: List<CategoryExpenseSummary>): PieChartUiModel {
        val positiveItems = categories
            .filter { it.totalAmount > 0L }
            .sortedByDescending { it.totalAmount }
        val totalExpense = positiveItems.sumOf { it.totalAmount }
        if (totalExpense <= 0L) {
            return PieChartUiModel(
                slices = emptyList(),
                isEmpty = true,
                centerTitle = "本月尚無支出",
                centerAmount = 0L
            )
        }

        val rawItems = positiveItems.map {
            RawPieItem(
                id = "cat_${it.categoryId}",
                label = it.categoryName,
                amount = it.totalAmount,
                colorHex = it.colorHex,
                iconKey = it.iconKey,
                drillDownCategoryId = it.categoryId
            )
        }

        return PieChartUiModel(
            slices = computeSlices(rawItems),
            isEmpty = false,
            centerTitle = "本月總支出",
            centerAmount = totalExpense
        )
    }

    /**
     * 「收入總表」：各收入大分類佔比圓餅圖（可點擊任一大分類深入檢視小分類）
     */
    fun buildIncomeCategoryChart(categories: List<CategoryExpenseSummary>): PieChartUiModel {
        val positiveItems = categories
            .filter { it.totalAmount > 0L }
            .sortedByDescending { it.totalAmount }
        val totalIncome = positiveItems.sumOf { it.totalAmount }
        if (totalIncome <= 0L) {
            return PieChartUiModel(
                slices = emptyList(),
                isEmpty = true,
                centerTitle = "本月尚無收入",
                centerAmount = 0L
            )
        }

        val rawItems = positiveItems.map {
            RawPieItem(
                id = "inc_${it.categoryId}",
                label = it.categoryName,
                amount = it.totalAmount,
                colorHex = it.colorHex,
                iconKey = it.iconKey,
                drillDownCategoryId = it.categoryId
            )
        }

        return PieChartUiModel(
            slices = computeSlices(rawItems),
            isEmpty = false,
            centerTitle = "本月總收入",
            centerAmount = totalIncome
        )
    }

    /**
     * 「結餘佔比」圓餅圖：以本月可用資金（上月滾存 + 本月收入）為基準，
     * 顯示「剩餘結餘」與「本月已支出」各佔本月幾%。
     */
    fun buildBalanceRatioChart(summary: MonthlyBalanceSummary): PieChartUiModel {
        val expense = summary.totalExpense.coerceAtLeast(0L)
        val positiveBalance = summary.cumulativeBalance.coerceAtLeast(0L)

        if (expense <= 0L && positiveBalance <= 0L && !summary.isOverdraft) {
            return PieChartUiModel(
                slices = emptyList(),
                isEmpty = true,
                centerTitle = "本月尚無收支資料",
                centerAmount = 0L,
                isOverdraft = false,
                overdraftAmount = 0L
            )
        }

        val spentOrOverdraftAmount = if (summary.isOverdraft && expense == 0L) {
            summary.overdraftAmount
        } else {
            expense
        }
        val spentLabel = if (summary.isOverdraft && expense == 0L) "累積透支" else "本月已支出"

        val rawItems = listOf(
            RawPieItem(
                id = "balance_remaining",
                label = "剩餘結餘",
                amount = positiveBalance,
                colorHex = COLOR_INCOME,
                iconKey = "savings",
                subtitle = if (summary.isOverdraft) "目前無剩餘結餘" else "本月尚未動用資金"
            ),
            RawPieItem(
                id = "balance_spent",
                label = spentLabel,
                amount = spentOrOverdraftAmount,
                colorHex = COLOR_EXPENSE,
                iconKey = "trending_down",
                subtitle = if (summary.isOverdraft) "已超出本月可用資金" else "佔本月可用資金"
            )
        )

        val slices = computeSlices(rawItems)
        val balancePercentage = slices.firstOrNull { it.id == "balance_remaining" }?.percentage ?: 0.0
        val formattedPct = String.format(Locale.US, "%.1f", balancePercentage)
        val centerTitle = if (summary.isOverdraft) {
            "結餘 0.0% · 透支"
        } else {
            "結餘佔 $formattedPct%"
        }
        val centerAmount = if (summary.isOverdraft) summary.overdraftAmount else positiveBalance

        return PieChartUiModel(
            slices = slices,
            isEmpty = false,
            centerTitle = centerTitle,
            centerAmount = centerAmount,
            isOverdraft = summary.isOverdraft,
            overdraftAmount = summary.overdraftAmount
        )
    }

    /**
     * 下鑽檢視：單一大分類的「各小分類佔比」圓餅圖（支出或收入皆適用，例如：餐飲 → 早餐／午餐／晚餐）
     */
    fun buildSubcategoryDrillDownChart(
        categoryName: String,
        subcategories: List<SubcategoryExpenseSummary>,
        emptyLabel: String = "尚無支出"
    ): PieChartUiModel {
        val positiveItems = subcategories
            .filter { it.totalAmount > 0L }
            .sortedByDescending { it.totalAmount }
        val totalAmount = positiveItems.sumOf { it.totalAmount }
        if (totalAmount <= 0L) {
            return PieChartUiModel(
                slices = emptyList(),
                isEmpty = true,
                centerTitle = "${categoryName}${emptyLabel}",
                centerAmount = 0L
            )
        }

        val rawItems = positiveItems.mapIndexed { index, item ->
            RawPieItem(
                id = "sub_${item.categoryId}_${item.subcategoryId}",
                label = item.subcategoryName,
                amount = item.totalAmount,
                colorHex = SUBCATEGORY_MORANDI_PALETTE[index % SUBCATEGORY_MORANDI_PALETTE.size],
                iconKey = item.iconKey,
                subtitle = if (item.subcategoryId <= 0L) "未指定小分類" else categoryName,
                drillDownCategoryId = item.categoryId,
                drillDownSubcategoryId = item.subcategoryId
            )
        }

        return PieChartUiModel(
            slices = computeSlices(rawItems),
            isEmpty = false,
            centerTitle = "${categoryName}總計",
            centerAmount = totalAmount
        )
    }

    /**
     * 模式三：「全月小分類消費排行」圓餅圖（跨大分類比較哪些小分類最花錢，例如午餐、飲料、捷運等）
     */
    fun buildAllSubcategoryRankingChart(
        subcategories: List<SubcategoryExpenseSummary>
    ): PieChartUiModel {
        val positiveItems = subcategories
            .filter { it.totalAmount > 0L }
            .sortedByDescending { it.totalAmount }
        val totalExpense = positiveItems.sumOf { it.totalAmount }
        if (totalExpense <= 0L) {
            return PieChartUiModel(
                slices = emptyList(),
                isEmpty = true,
                centerTitle = "本月尚無支出",
                centerAmount = 0L
            )
        }

        val rawItems = positiveItems.mapIndexed { index, item ->
            val subtitle = if (item.subcategoryId <= 0L) {
                "${item.categoryName} · 未細分"
            } else {
                item.categoryName
            }
            RawPieItem(
                id = "rank_${item.categoryId}_${item.subcategoryId}",
                label = item.subcategoryName,
                amount = item.totalAmount,
                colorHex = SUBCATEGORY_MORANDI_PALETTE[index % SUBCATEGORY_MORANDI_PALETTE.size],
                iconKey = item.iconKey,
                subtitle = subtitle
            )
        }

        return PieChartUiModel(
            slices = computeSlices(rawItems),
            isEmpty = false,
            centerTitle = "小分類總支出",
            centerAmount = totalExpense
        )
    }

    /**
     * 拆分感知聚合：依大分類統計個人實際支出。
     * - 未拆分的 `EXPENSE`：以母筆 `amount` 計入母筆大分類。
     * - 已拆分的 `EXPENSE`：改依各筆 `split.amount` 計入其對應大分類；
     *   若 `excludeReimbursable == true`（預設），則排除 `split.isReimbursable == true` 之代墊項目。
     */
    fun aggregateExpenseByCategory(
        transactions: List<TransactionWithDetails>,
        categoriesById: Map<Long, CategoryEntity>,
        excludeReimbursable: Boolean = true
    ): List<CategoryExpenseSummary> {
        val totals = LinkedHashMap<Long, Long>()
        transactions.forEach { item ->
            val tx = item.transaction
            if (tx.type != TransactionType.EXPENSE) return@forEach
            if (item.splits.isNotEmpty()) {
                item.splits.forEach { split ->
                    if (split.amount <= 0L) return@forEach
                    if (excludeReimbursable && split.isReimbursable) return@forEach
                    val catId = split.categoryId ?: -1L
                    totals[catId] = (totals[catId] ?: 0L) + split.amount
                }
            } else if (tx.amount > 0L) {
                val catId = tx.categoryId ?: -1L
                totals[catId] = (totals[catId] ?: 0L) + tx.amount
            }
        }
        return totals.entries
            .filter { it.value > 0L }
            .map { (catId, sum) ->
                val cat = categoriesById[catId]
                CategoryExpenseSummary(
                    categoryId = cat?.id ?: -1L,
                    categoryName = cat?.name ?: "未分類",
                    iconKey = cat?.iconKey ?: "more_horiz",
                    colorHex = cat?.colorHex ?: 0xFFA6A9A4L,
                    totalAmount = sum
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    /**
     * 拆分感知聚合：針對指定大分類，依小分類統計個人實際支出。
     */
    fun aggregateExpenseBySubcategory(
        transactions: List<TransactionWithDetails>,
        categoryId: Long,
        categoriesById: Map<Long, CategoryEntity>,
        subcategoriesById: Map<Long, SubcategoryEntity>,
        excludeReimbursable: Boolean = true
    ): List<SubcategoryExpenseSummary> {
        val totals = LinkedHashMap<Long, Long>()
        transactions.forEach { item ->
            val tx = item.transaction
            if (tx.type != TransactionType.EXPENSE) return@forEach
            if (item.splits.isNotEmpty()) {
                item.splits.forEach { split ->
                    if (split.amount <= 0L) return@forEach
                    if (excludeReimbursable && split.isReimbursable) return@forEach
                    val splitCatId = split.categoryId ?: -1L
                    if (splitCatId != categoryId) return@forEach
                    val subId = split.subcategoryId ?: -1L
                    totals[subId] = (totals[subId] ?: 0L) + split.amount
                }
            } else if (tx.amount > 0L) {
                val txCatId = tx.categoryId ?: -1L
                if (txCatId != categoryId) return@forEach
                val subId = tx.subcategoryId ?: -1L
                totals[subId] = (totals[subId] ?: 0L) + tx.amount
            }
        }
        val cat = categoriesById[categoryId]
        val catName = cat?.name ?: "未分類"
        val iconKey = cat?.iconKey ?: "more_horiz"
        val colorHex = cat?.colorHex ?: 0xFFA6A9A4L
        return totals.entries
            .filter { it.value > 0L }
            .map { (subId, sum) ->
                val sub = subcategoriesById[subId]
                SubcategoryExpenseSummary(
                    categoryId = cat?.id ?: -1L,
                    categoryName = catName,
                    subcategoryId = sub?.id ?: -1L,
                    subcategoryName = sub?.name ?: "一般${catName}",
                    iconKey = iconKey,
                    colorHex = colorHex,
                    totalAmount = sum
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    /**
     * 篩選出歸屬於指定 `(categoryId, subcategoryId)` 的支出交易（包含透過拆分歸屬該小分類的交易），
     * 並回傳每筆交易在該小分類下計入的金額（拆分交易為相符子項加總，未拆分交易為母筆金額）。
     */
    fun filterExpenseTransactionsForSubcategory(
        transactions: List<TransactionWithDetails>,
        categoryId: Long,
        subcategoryId: Long,
        excludeReimbursable: Boolean = true
    ): Pair<List<TransactionWithDetails>, Map<Long, Long>> {
        val matched = mutableListOf<TransactionWithDetails>()
        val amountsByTxId = LinkedHashMap<Long, Long>()
        transactions.forEach { item ->
            val tx = item.transaction
            if (tx.type != TransactionType.EXPENSE) return@forEach
            if (item.splits.isNotEmpty()) {
                val matchingSum = item.splits
                    .filter { split ->
                        split.amount > 0L &&
                            (!excludeReimbursable || !split.isReimbursable) &&
                            (split.categoryId ?: -1L) == categoryId &&
                            (split.subcategoryId ?: -1L) == subcategoryId
                    }
                    .sumOf { it.amount }
                if (matchingSum > 0L) {
                    matched.add(item)
                    amountsByTxId[tx.id] = matchingSum
                }
            } else {
                val txCatId = tx.categoryId ?: -1L
                val txSubId = tx.subcategoryId ?: -1L
                if (txCatId == categoryId && txSubId == subcategoryId) {
                    matched.add(item)
                    amountsByTxId[tx.id] = tx.amount
                }
            }
        }
        return matched to amountsByTxId
    }

    /**
     * 依交易清單（含拆分明細）直接建置「各支出大分類佔比」圓餅圖。
     */
    fun buildExpenseCategoryChartFromTransactions(
        transactions: List<TransactionWithDetails>,
        categoriesById: Map<Long, CategoryEntity>,
        excludeReimbursable: Boolean = true
    ): PieChartUiModel = buildExpenseCategoryChart(
        aggregateExpenseByCategory(
            transactions = transactions,
            categoriesById = categoriesById,
            excludeReimbursable = excludeReimbursable
        )
    )

    /**
     * 依交易清單（含拆分明細）直接建置單一大分類的「小分類佔比」圓餅圖。
     */
    fun buildSubcategoryDrillDownChartFromTransactions(
        categoryId: Long,
        categoryName: String,
        transactions: List<TransactionWithDetails>,
        categoriesById: Map<Long, CategoryEntity>,
        subcategoriesById: Map<Long, SubcategoryEntity>,
        excludeReimbursable: Boolean = true
    ): PieChartUiModel = buildSubcategoryDrillDownChart(
        categoryName = categoryName,
        subcategories = aggregateExpenseBySubcategory(
            transactions = transactions,
            categoryId = categoryId,
            categoriesById = categoriesById,
            subcategoriesById = subcategoriesById,
            excludeReimbursable = excludeReimbursable
        ),
        emptyLabel = "尚無支出"
    )

    private data class RawPieItem(
        val id: String,
        val label: String,
        val amount: Long,
        val colorHex: Long,
        val iconKey: String?,
        val subtitle: String? = null,
        val drillDownCategoryId: Long? = null,
        val drillDownSubcategoryId: Long? = null
    )

    /**
     * 使用最大餘數法（Largest Remainder Method）計算至小數第 1 位（千分比單位 = 1000），
     * 確保所有非零區塊百分比總和精確為 100.0%，且角度總和為 360f。
     */
    private fun computeSlices(items: List<RawPieItem>): List<PieSlice> {
        val total = items.sumOf { it.amount.coerceAtLeast(0L) }
        if (total <= 0L) return emptyList()

        // 以 0.1% 為最小單位（滿分 1000 代表 100.0%）
        val positiveIndices = items.indices.filter { items[it].amount > 0L }
        val exactTenths = items.map { item ->
            if (item.amount <= 0L) 0.0 else (item.amount.toDouble() * 1000.0) / total.toDouble()
        }
        val flooredTenths = exactTenths.map { floor(it).toInt() }.toMutableList()
        var remainder = 1000 - flooredTenths.sum()

        if (remainder > 0 && positiveIndices.isNotEmpty()) {
            val sortedByFraction = positiveIndices.sortedByDescending { idx ->
                exactTenths[idx] - flooredTenths[idx]
            }
            var cursor = 0
            while (remainder > 0) {
                flooredTenths[sortedByFraction[cursor % sortedByFraction.size]] += 1
                remainder -= 1
                cursor += 1
            }
        }

        // 繪圖角度計算（對極小非零區塊確保最小 5 度可視寬度，避免相鄰圓點與細切片重疊）
        val rawAngles = items.map { item ->
            if (item.amount <= 0L) 0f else (item.amount.toFloat() / total.toFloat()) * 360f
        }.toMutableList()

        if (positiveIndices.size > 1) {
            val minVisibleAngle = 5f.coerceAtMost(180f / positiveIndices.size)
            var deficit = 0f
            positiveIndices.forEach { idx ->
                if (rawAngles[idx] in 0.0001f..minVisibleAngle) {
                    deficit += (minVisibleAngle - rawAngles[idx])
                    rawAngles[idx] = minVisibleAngle
                }
            }
            if (deficit > 0f) {
                val donorIndices = positiveIndices.filter { rawAngles[it] > minVisibleAngle }
                val totalExcess = donorIndices.sumOf { (rawAngles[it] - minVisibleAngle).toDouble() }.toFloat()
                if (totalExcess > 0f) {
                    val scale = (deficit / totalExcess).coerceAtMost(1f)
                    donorIndices.forEach { idx ->
                        rawAngles[idx] -= (rawAngles[idx] - minVisibleAngle) * scale
                    }
                }
            }
        }

        return items.mapIndexed { idx, item ->
            PieSlice(
                id = item.id,
                label = item.label,
                amount = item.amount,
                percentage = flooredTenths[idx] / 10.0,
                sweepAngle = rawAngles[idx],
                colorHex = item.colorHex,
                iconKey = item.iconKey,
                subtitle = item.subtitle,
                drillDownCategoryId = item.drillDownCategoryId,
                drillDownSubcategoryId = item.drillDownSubcategoryId
            )
        }
    }
}
