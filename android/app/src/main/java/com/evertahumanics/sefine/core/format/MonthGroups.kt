package com.evertahumanics.sefine.core.format

import kotlinx.datetime.LocalDate

/**
 * Port of the web's `lib/keuangan-groups.ts`: buckets dated items (bills,
 * installments, loans, recurring incomes) by calendar month so the Keuangan
 * screen can render one collapsible header per month.
 *
 * Default state matches the web: the current month and any past month open,
 * future months collapsed so the upcoming schedule does not dominate the screen.
 */
object MonthGroups {

    /** Sentinel for items with no usable date — sorts last, open by default. */
    const val UNDATED_KEY = "9999-99"

    data class MonthGroup<T>(
        /** `YYYY-MM`, or [UNDATED_KEY]. */
        val key: String,
        /** `Juli 2026`, or `Tanpa tanggal`. */
        val label: String,
        val items: List<T>,
    )

    /** `2026-07` for the given date's month. */
    fun keyOf(date: LocalDate?): String =
        date?.let { Money.yearMonth(it) } ?: UNDATED_KEY

    /** `2026-07` → `Juli 2026`; [UNDATED_KEY] → `Tanpa tanggal`. */
    fun label(key: String): String {
        if (key == UNDATED_KEY) return "Tanpa tanggal"
        val parts = key.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return key
        val month = parts.getOrNull(1)?.toIntOrNull() ?: return key
        if (month !in 1..12) return key
        return Money.monthYear(LocalDate(year, month, 1))
    }

    /** True for months strictly after the given month. */
    fun isFuture(key: String, today: LocalDate): Boolean =
        key != UNDATED_KEY && key > Money.yearMonth(today)

    /** Current and past months open, future months collapsed, undated open. */
    fun defaultOpen(key: String, today: LocalDate): Boolean =
        key == UNDATED_KEY || key <= Money.yearMonth(today)

    /**
     * Groups by the month of [dateOf], sorted chronologically with undated items
     * last. Items inside a group keep their incoming order, so the caller's
     * ordering (e.g. `next_due_date` ascending) is preserved.
     */
    fun <T> groupByMonth(items: List<T>, dateOf: (T) -> LocalDate?): List<MonthGroup<T>> =
        items
            .groupBy { keyOf(dateOf(it)) }
            .toSortedMap()
            .map { (key, groupItems) -> MonthGroup(key, label(key), groupItems) }
}
