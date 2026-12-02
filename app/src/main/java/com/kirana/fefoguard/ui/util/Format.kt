package com.kirana.fefoguard.ui.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Display formatting for money. Formatting only: amounts arrive already rounded by
 * `domain.engine.Money`; nothing here recomputes a total.
 *
 * Uses Indian digit grouping (12,34,567.89), which is how a kirana owner reads money. Amounts
 * below 1,000 are identical to plain "%.2f".
 */
object Rupees {
    fun format(
        amount: Double,
        symbol: String = "₹",
        decimals: Int = 2,
    ): String {
        if (!amount.isFinite()) return symbol + "0." + "0".repeat(decimals)
        val scaled = BigDecimal.valueOf(amount).setScale(decimals, RoundingMode.HALF_UP)
        val negative = scaled.signum() < 0
        val plain = scaled.abs().toPlainString()
        val dot = plain.indexOf('.')
        val intPart = if (dot >= 0) plain.substring(0, dot) else plain
        val frac = if (dot >= 0) plain.substring(dot) else ""
        return (if (negative) "-" else "") + symbol + groupIndian(intPart) + frac
    }

    /** Whole rupees, no paise (chart axes, compact labels). */
    fun whole(
        amount: Double,
        symbol: String = "₹",
    ): String = format(amount, symbol, 0)

    /** Compact form for tight chart labels: 950, 12.4K, 3.2L, 1.1Cr. */
    fun compact(
        amount: Double,
        symbol: String = "₹",
    ): String {
        val a = kotlin.math.abs(amount)
        val sign = if (amount < 0) "-" else ""
        val body =
            when {
                a >= 1_00_00_000 -> trim(a / 1_00_00_000) + "Cr"
                a >= 1_00_000 -> trim(a / 1_00_000) + "L"
                a >= 1_000 -> trim(a / 1_000) + "K"
                else -> BigDecimal.valueOf(a).setScale(0, RoundingMode.HALF_UP).toPlainString()
            }
        return sign + symbol + body
    }

    internal fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        var rest = digits.dropLast(3)
        val groups = ArrayList<String>()
        while (rest.length > 2) {
            groups.add(0, rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) groups.add(0, rest)
        return groups.joinToString(",") + "," + last3
    }

    private fun trim(v: Double): String {
        val s =
            BigDecimal
                .valueOf(
                    v,
                ).setScale(1, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
        return s
    }
}

/** Dates and times in the shop's own words. */
object ShopDates {
    private val dayLine = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
    private val fullDay = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())
    private val stamp = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.getDefault())

    fun today(): String = LocalDate.now().format(fullDay)

    fun todayShort(): String = LocalDate.now().format(dayLine).uppercase(Locale.getDefault())

    fun stamp(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(stamp)

    /** "2026-09" -> "Sep"; falls back to the raw text when it is not yyyy-MM. */
    fun monthShort(monthYear: String): String =
        runCatching {
            val (y, m) = monthYear.split("-").map { it.trim().toInt() }
            java.time.YearMonth
                .of(y, m)
                .format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault()))
        }.getOrDefault(monthYear)
}
