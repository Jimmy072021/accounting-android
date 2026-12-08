package com.example.accounting.domain.util

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object DateAndCurrencyUtils {

    private val dateHeaderFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日")
    private val fullDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd")
    private val csvDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val shortTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun currentYearMonth(): YearMonth = YearMonth.now()

    fun YearMonth.toYearMonthInt(): Int = year * 100 + monthValue

    fun Int.toYearMonth(): YearMonth = YearMonth.of(this / 100, this % 100)

    fun timestampToYearMonthInt(timestamp: Long, zoneId: ZoneId = ZoneId.systemDefault()): Int {
        val date = Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDate()
        return date.year * 100 + date.monthValue
    }

    fun timestampToLocalDate(timestamp: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate {
        return Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDate()
    }

    fun localDateToTimestamp(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return date.atTime(12, 0).atZone(zoneId).toInstant().toEpochMilli()
    }

    fun formatMonthChip(yearMonth: YearMonth): String {
        val currentYear = YearMonth.now().year
        return if (yearMonth.year == currentYear) {
            "${yearMonth.monthValue}月"
        } else {
            "${yearMonth.year}年${yearMonth.monthValue}月"
        }
    }

    fun formatYearMonthFull(yearMonth: YearMonth): String {
        return "${yearMonth.year}年 ${yearMonth.monthValue}月"
    }

    fun formatDateGroupHeader(date: LocalDate): String {
        val today = LocalDate.now()
        val weekDay = when (date.dayOfWeek.value) {
            1 -> "週一"
            2 -> "週二"
            3 -> "週三"
            4 -> "週四"
            5 -> "週五"
            6 -> "週六"
            else -> "週日"
        }
        val prefix = when (date) {
            today -> "今天 · "
            today.minusDays(1) -> "昨天 · "
            else -> ""
        }
        return "$prefix${date.format(dateHeaderFormatter)} $weekDay"
    }

    fun formatFullDate(timestamp: Long): String {
        return timestampToLocalDate(timestamp).format(fullDateFormatter)
    }

    fun formatCsvDateTime(timestamp: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(timestamp).atZone(zoneId).format(csvDateTimeFormatter)
    }

    fun formatTimeShort(timestamp: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(timestamp).atZone(zoneId).format(shortTimeFormatter)
    }

    private fun formatGroupedUnsigned(value: Long): String {
        val safeAbs = if (value == Long.MIN_VALUE) Long.MAX_VALUE else abs(value)
        return String.format(Locale.US, "%,d", safeAbs)
    }

    fun formatAmount(amount: Long, showCurrency: Boolean = true): String {
        val prefix = if (showCurrency) "NT$ " else ""
        return if (amount < 0) {
            "-${prefix}${formatGroupedUnsigned(amount)}"
        } else {
            "${prefix}${formatGroupedUnsigned(amount)}"
        }
    }

    fun formatSignedAmount(amount: Long, showCurrency: Boolean = false): String {
        val prefix = if (showCurrency) "NT$ " else ""
        return when {
            amount > 0 -> "+${prefix}${formatGroupedUnsigned(amount)}"
            amount < 0 -> "-${prefix}${formatGroupedUnsigned(amount)}"
            else -> "${prefix}0"
        }
    }

    fun formatPercentage(percent: Double): String {
        val safe = if (percent.isFinite()) percent else 0.0
        return String.format(Locale.US, "%.1f%%", safe)
    }
}
