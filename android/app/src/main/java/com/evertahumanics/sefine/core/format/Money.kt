package com.evertahumanics.sefine.core.format

import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.datetime.LocalDate

/**
 * Port of the web app's `lib/format.ts`. Indonesian locale, IDR by default.
 *
 * The strings are assembled by hand rather than through `java.text.NumberFormat`
 * because the details that make the two apps look alike are exactly the ones a
 * locale formatter gets subtly wrong:
 *  - `formatCurrency` puts a NON-BREAKING SPACE (U+00A0) between `Rp` and the
 *    digits, while `formatCompactCurrency` uses no space at all;
 *  - thousands group with `.` and decimals use `,`.
 * Every expectation below was read off the browser's own `Intl` output.
 */
object Money {

    private const val NBSP = " "
    private val SHORT_MONTHS = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
    )

    private val LONG_MONTHS = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )

    /** `Rp 1.234.567` — whole units, no decimals. */
    fun formatCurrency(amount: BigDecimal, currency: String = "IDR"): String {
        val negative = amount.signum() < 0
        val digits = group(amount.abs().setScale(0, RoundingMode.HALF_UP))
        val body = if (currency == "IDR") {
            "Rp$NBSP$digits"
        } else {
            // Matches the web's fallback branch for non-IDR currencies.
            "$currency $digits"
        }
        return if (negative) "-$body" else body
    }

    /** `Rp 1,2 jt` / `Rp 3,4 rb` / `Rp 2,1 M` — note: no space after `Rp`. */
    fun formatCompactCurrency(amount: BigDecimal, currency: String = "IDR"): String {
        val negative = amount.signum() < 0
        val abs = amount.abs()
        val prefix = if (currency == "IDR") "Rp" else "$currency "

        val billion = BigDecimal("1000000000")
        val million = BigDecimal("1000000")
        val thousand = BigDecimal("1000")

        val (scaled, suffix) = when {
            abs >= billion -> abs.divide(billion, 6, RoundingMode.HALF_UP) to " M"
            abs >= million -> abs.divide(million, 6, RoundingMode.HALF_UP) to " jt"
            abs >= thousand -> abs.divide(thousand, 6, RoundingMode.HALF_UP) to " rb"
            else -> abs to ""
        }

        // One decimal, trailing zeros trimmed (`1.0` → `1`, like Intl).
        val rounded = scaled.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros()
        val number = if (rounded.scale() <= 0) {
            rounded.toBigInteger().toString()
        } else {
            rounded.toPlainString().replace('.', ',')
        }

        val body = "$prefix$number$suffix"
        return if (negative) "-$body" else body
    }

    /** `1.234.567` — grouped, no decimals, no symbol. */
    fun formatNumber(amount: BigDecimal): String =
        group(amount.setScale(0, RoundingMode.HALF_UP))

    /** Local `YYYY-MM-DD`. Never go through UTC — that shifts the day. */
    fun toYmd(date: LocalDate): String =
        "${date.year}-${date.monthNumber.toString().padStart(2, '0')}-" +
            date.dayOfMonth.toString().padStart(2, '0')

    /** `15 Okt 2026`. */
    fun formatDate(date: LocalDate): String =
        "${date.dayOfMonth} ${SHORT_MONTHS[date.monthNumber - 1]} ${date.year}"

    /** `Hari ini` / `Besok` / `Kemarin`, else the formatted date. */
    fun formatRelativeDay(date: LocalDate, today: LocalDate): String =
        when (daysBetween(today, date)) {
            0L -> "Hari ini"
            1L -> "Besok"
            -1L -> "Kemarin"
            else -> formatDate(date)
        }

    /** `Okt` — used by the 6-month analysis chart labels. */
    fun shortMonth(date: LocalDate): String = SHORT_MONTHS[date.monthNumber - 1]

    /** `Juli` — the bare month name, for dashboard stat labels. */
    fun longMonth(date: LocalDate): String = LONG_MONTHS[date.monthNumber - 1]

    /** `Juli 2026` — the Keuangan month-group headers. */
    fun monthYear(date: LocalDate): String =
        "${LONG_MONTHS[date.monthNumber - 1]} ${date.year}"

    /** `2026-07` — the key a month group is bucketed by. */
    fun yearMonth(date: LocalDate): String =
        "${date.year}-${date.monthNumber.toString().padStart(2, '0')}"

    /** A short relative due label, e.g. `3 hari lagi` / `Terlambat 2 hari`. */
    fun relativeDueLabel(date: LocalDate, today: LocalDate): String {
        val diff = daysBetween(today, date)
        return when {
            diff == 0L -> "Hari ini"
            diff == 1L -> "Besok"
            diff == -1L -> "Kemarin"
            diff > 1L -> "$diff hari lagi"
            else -> "${-diff} hari lalu"
        }
    }

    private fun daysBetween(from: LocalDate, to: LocalDate): Long =
        (to.toEpochDays() - from.toEpochDays()).toLong()

    /**
     * Groups the integer part with `.` every three digits, matching the browser's
     * `id-ID` output. `BigDecimal.toPlainString()` is used so no scientific
     * notation or locale surprises can creep in.
     */
    private fun group(value: BigDecimal): String {
        val plain = value.setScale(0, RoundingMode.HALF_UP).toBigInteger().toString()
        val negative = plain.startsWith("-")
        val digits = if (negative) plain.substring(1) else plain

        val grouped = buildString {
            for ((index, ch) in digits.withIndex()) {
                if (index > 0 && (digits.length - index) % 3 == 0) append('.')
                append(ch)
            }
        }
        return if (negative) "-$grouped" else grouped
    }
}
