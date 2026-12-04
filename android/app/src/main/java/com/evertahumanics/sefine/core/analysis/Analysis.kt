package com.evertahumanics.sefine.core.analysis

import com.evertahumanics.sefine.core.data.AnalysisBillRow
import com.evertahumanics.sefine.core.data.AnalysisIncomeRow
import com.evertahumanics.sefine.core.data.AnalysisInstallmentRow
import com.evertahumanics.sefine.core.data.AnalysisTxRow
import com.evertahumanics.sefine.core.format.Money
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.datetime.LocalDate

/**
 * Port of the web app's `lib/analysis.ts`: a rolling 6-month view — 3 past months
 * of REAL transactions plus 3 future months PROJECTED from recurring items.
 *
 * Past "tagihan" is the subset of expenses written by `pay_bill`
 * (`source = 'recurring'`, `source_ref` prefixed `bill:`). Future figures are
 * best-effort estimates from each item's frequency and next due date.
 */
data class MonthPoint(
    val key: String,
    val label: String,
    val income: BigDecimal,
    val expense: BigDecimal,
    val bills: BigDecimal,
    val surplus: BigDecimal,
    val future: Boolean,
)

data class Analysis(
    val past: List<MonthPoint>,
    val future: List<MonthPoint>,
    val futureIncome: BigDecimal,
    val futureNeed: BigDecimal,
    val futureSurplus: BigDecimal,
)

object AnalysisEngine {

    fun compute(
        now: LocalDate,
        transactions: List<AnalysisTxRow>,
        bills: List<AnalysisBillRow>,
        incomes: List<AnalysisIncomeRow>,
        installments: List<AnalysisInstallmentRow>,
    ): Analysis {
        val thisMonth = startOfMonth(now)
        val pastMonths = listOf(addMonths(thisMonth, -2), addMonths(thisMonth, -1), thisMonth)
        val futureMonths = listOf(addMonths(thisMonth, 1), addMonths(thisMonth, 2), addMonths(thisMonth, 3))

        // ---- past: actuals grouped by month ----
        val pastByKey = LinkedHashMap<String, MonthPoint>()
        for (m in pastMonths) {
            pastByKey[ym(m)] = MonthPoint(
                key = ym(m),
                label = Money.shortMonth(m),
                income = BigDecimal.ZERO,
                expense = BigDecimal.ZERO,
                bills = BigDecimal.ZERO,
                surplus = BigDecimal.ZERO,
                future = false,
            )
        }

        var incomeByMonth = linkedMapOf<String, BigDecimal>()
        var expenseByMonth = linkedMapOf<String, BigDecimal>()
        var billsByMonth = linkedMapOf<String, BigDecimal>()
        for (k in pastByKey.keys) {
            incomeByMonth[k] = BigDecimal.ZERO
            expenseByMonth[k] = BigDecimal.ZERO
            billsByMonth[k] = BigDecimal.ZERO
        }

        for (t in transactions) {
            val key = "${t.transactionDate.year}-" +
                t.transactionDate.monthNumber.toString().padStart(2, '0')
            if (!pastByKey.containsKey(key)) continue
            when (t.type) {
                "income" -> incomeByMonth[key] = incomeByMonth.getValue(key) + t.amount
                "expense" -> {
                    expenseByMonth[key] = expenseByMonth.getValue(key) + t.amount
                    if (t.source == "recurring" && t.sourceRef?.startsWith("bill:") == true) {
                        billsByMonth[key] = billsByMonth.getValue(key) + t.amount
                    }
                }
            }
        }

        val past = pastByKey.keys.map { key ->
            val income = incomeByMonth.getValue(key)
            val expense = expenseByMonth.getValue(key)
            MonthPoint(
                key = key,
                label = pastByKey.getValue(key).label,
                income = income,
                expense = expense,
                bills = billsByMonth.getValue(key),
                surplus = income - expense,
                future = false,
            )
        }

        // ---- future: projection per month ----
        val future = futureMonths.mapIndexed { index, m ->
            val offset = index + 1
            var monthIncome = BigDecimal.ZERO
            var need = BigDecimal.ZERO
            var tagihan = BigDecimal.ZERO

            for (b in bills) {
                // A paid one-off bill will not recur.
                val active = !(b.frequency == "once" && b.isPaid)
                if (!active) continue
                val projected = projectRecurring(
                    amount = b.amount,
                    frequency = b.frequency,
                    nextDueDate = b.nextDueDate,
                    endDate = b.endDate,
                    isActive = true,
                    month = m,
                )
                tagihan += projected
                need += projected
            }

            for (inst in installments) {
                need += projectInstallment(inst, offset)
            }

            for (inc in incomes) {
                monthIncome += projectRecurring(
                    amount = inc.amount,
                    frequency = inc.frequency,
                    nextDueDate = inc.nextDueDate,
                    endDate = inc.endDate,
                    isActive = inc.isActive,
                    month = m,
                )
            }

            MonthPoint(
                key = ym(m),
                label = Money.shortMonth(m),
                income = monthIncome,
                expense = need,
                bills = tagihan,
                surplus = monthIncome - need,
                future = true,
            )
        }

        val futureIncome = future.fold(BigDecimal.ZERO) { acc, p -> acc + p.income }
        val futureNeed = future.fold(BigDecimal.ZERO) { acc, p -> acc + p.expense }

        return Analysis(
            past = past,
            future = future,
            futureIncome = futureIncome,
            futureNeed = futureNeed,
            futureSurplus = futureIncome - futureNeed,
        )
    }

    /**
     * What an item contributes in a future month. Mirrors the web's `switch`:
     * monthly recurs once started, weekly roughly four times a month, and
     * yearly/once lands at most once inside the 3-month window.
     */
    private fun projectRecurring(
        amount: BigDecimal,
        frequency: String,
        nextDueDate: LocalDate,
        endDate: LocalDate?,
        isActive: Boolean,
        month: LocalDate,
    ): BigDecimal {
        if (!isActive) return BigDecimal.ZERO
        if (amount.signum() <= 0) return BigDecimal.ZERO

        val monthEnd = lastOfMonth(month)

        // Honour the item's end date.
        if (endDate != null && endDate < month) return BigDecimal.ZERO

        return when (frequency) {
            "monthly" -> if (nextDueDate <= monthEnd) amount else BigDecimal.ZERO
            "weekly" -> if (nextDueDate <= monthEnd) {
                val occurrences = BigDecimal(daysInMonth(month))
                    .divide(BigDecimal(7), 0, RoundingMode.HALF_UP)
                amount * occurrences
            } else {
                BigDecimal.ZERO
            }
            // yearly / once / anything else
            else -> if (nextDueDate >= month && nextDueDate <= monthEnd) amount else BigDecimal.ZERO
        }
    }

    /** Monthly payments continue until the term is paid off. */
    private fun projectInstallment(inst: AnalysisInstallmentRow, offset: Int): BigDecimal {
        if (inst.status == "paid") return BigDecimal.ZERO
        val remaining = inst.termMonths - inst.paidCount
        if (remaining <= 0) return BigDecimal.ZERO
        return if (offset <= remaining) inst.installmentAmount else BigDecimal.ZERO
    }

    // ---- month maths ----

    fun startOfMonth(d: LocalDate): LocalDate = LocalDate(d.year, d.monthNumber, 1)

    fun addMonths(d: LocalDate, n: Int): LocalDate {
        val total = d.year * 12 + (d.monthNumber - 1) + n
        return LocalDate(total / 12, total % 12 + 1, 1)
    }

    fun lastOfMonth(d: LocalDate): LocalDate = addMonths(d, 1).minusOneDay()

    private fun daysInMonth(d: LocalDate): Int = lastOfMonth(d).dayOfMonth

    /** `YYYY-MM`. */
    fun ym(d: LocalDate): String =
        "${d.year}-${d.monthNumber.toString().padStart(2, '0')}"

    private fun LocalDate.minusOneDay(): LocalDate =
        kotlinx.datetime.LocalDate.fromEpochDays(this.toEpochDays() - 1)
}
