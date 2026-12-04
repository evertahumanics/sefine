package com.evertahumanics.sefine

import com.evertahumanics.sefine.core.analysis.AnalysisEngine
import com.evertahumanics.sefine.core.data.AnalysisBillRow
import com.evertahumanics.sefine.core.data.AnalysisIncomeRow
import com.evertahumanics.sefine.core.data.AnalysisInstallmentRow
import com.evertahumanics.sefine.core.data.AnalysisTxRow
import java.math.BigDecimal
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The analysis drives the dashboard's 6-month chart. The cases below pin the
 * parts of `lib/analysis.ts` that are easy to get wrong: window boundaries,
 * the frequency switch, a paid one-off bill, and an installment running out.
 */
class AnalysisTest {

    private val now = LocalDate(2026, 10, 15)

    private fun tx(
        date: String,
        type: String,
        amount: String,
        source: String? = null,
        sourceRef: String? = null,
    ) = AnalysisTxRow(
        type = type,
        amount = BigDecimal(amount),
        source = source,
        sourceRef = sourceRef,
        transactionDate = LocalDate.parse(date),
    )

    private fun bill(
        amount: String,
        frequency: String = "monthly",
        nextDue: String,
        isPaid: Boolean = false,
        endDate: String? = null,
    ) = AnalysisBillRow(
        amount = BigDecimal(amount),
        frequency = frequency,
        nextDueDate = LocalDate.parse(nextDue),
        isPaid = isPaid,
        endDate = endDate?.let { LocalDate.parse(it) },
    )

    private fun emptyAnalysis() = AnalysisEngine.compute(
        now = now,
        transactions = emptyList(),
        bills = emptyList(),
        incomes = emptyList(),
        installments = emptyList(),
    )

    @Test
    fun `window is three past months ending with the current one`() {
        val a = emptyAnalysis()
        assertEquals(listOf("2026-08", "2026-09", "2026-10"), a.past.map { it.key })
        assertEquals(listOf("2026-11", "2026-12", "2027-01"), a.future.map { it.key })
        assertEquals(false, a.past.first().future)
        assertEquals(true, a.future.first().future)
    }

    @Test
    fun `past months aggregate real transactions and compute surplus`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = listOf(
                tx("2026-10-02", "income", "5000000"),
                tx("2026-10-05", "expense", "1500000"),
                tx("2026-10-08", "expense", "500000"),
                // A transfer leg must not count as income or expense.
                tx("2026-10-09", "transfer_debit", "200000"),
                // Outside the window entirely.
                tx("2026-07-01", "expense", "999999"),
            ),
            bills = emptyList(),
            incomes = emptyList(),
            installments = emptyList(),
        )

        val october = a.past.last()
        assertEquals("2026-10", october.key)
        assertEquals(0, BigDecimal("5000000").compareTo(october.income))
        assertEquals(0, BigDecimal("2000000").compareTo(october.expense))
        assertEquals(0, BigDecimal("3000000").compareTo(october.surplus))
    }

    @Test
    fun `recurring bill-sourced expenses are counted separately as bills`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = listOf(
                tx("2026-10-03", "expense", "300000", source = "recurring", sourceRef = "bill:abc"),
                tx("2026-10-04", "expense", "100000"),
            ),
            bills = emptyList(),
            incomes = emptyList(),
            installments = emptyList(),
        )
        val october = a.past.last()
        assertEquals(0, BigDecimal("400000").compareTo(october.expense))
        assertEquals(0, BigDecimal("300000").compareTo(october.bills))
    }

    @Test
    fun `monthly bill projects into every future month`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = emptyList(),
            bills = listOf(bill("250000", nextDue = "2026-10-20")),
            incomes = emptyList(),
            installments = emptyList(),
        )
        a.future.forEach { month ->
            assertEquals(0, BigDecimal("250000").compareTo(month.expense))
            assertEquals(0, BigDecimal("250000").compareTo(month.bills))
        }
        assertEquals(0, BigDecimal("750000").compareTo(a.futureNeed))
    }

    @Test
    fun `weekly bill projects roughly four times per month`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = emptyList(),
            bills = listOf(bill("100000", frequency = "weekly", nextDue = "2026-10-01")),
            incomes = emptyList(),
            installments = emptyList(),
        )
        // November 2026 has 30 days → round(30/7) = 4 occurrences.
        val november = a.future.first()
        assertEquals("2026-11", november.key)
        assertEquals(0, BigDecimal("400000").compareTo(november.expense))
    }

    @Test
    fun `a paid one-off bill does not recur`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = emptyList(),
            bills = listOf(bill("500000", frequency = "once", nextDue = "2026-11-10", isPaid = true)),
            incomes = emptyList(),
            installments = emptyList(),
        )
        assertEquals(0, BigDecimal.ZERO.compareTo(a.futureNeed))
    }

    @Test
    fun `an unpaid one-off bill lands only in its own month`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = emptyList(),
            bills = listOf(bill("500000", frequency = "once", nextDue = "2026-11-10")),
            incomes = emptyList(),
            installments = emptyList(),
        )
        assertEquals(0, BigDecimal("500000").compareTo(a.future[0].expense)) // Nov
        assertEquals(0, BigDecimal.ZERO.compareTo(a.future[1].expense)) // Dec
        assertEquals(0, BigDecimal.ZERO.compareTo(a.future[2].expense)) // Jan
    }

    @Test
    fun `end date cuts the item off`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = emptyList(),
            bills = listOf(bill("100000", nextDue = "2026-10-20", endDate = "2026-12-15")),
            incomes = emptyList(),
            installments = emptyList(),
        )
        // Ends 15 Dec, so Nov and Dec are still within range, Jan is past the end.
        assertEquals(0, BigDecimal("100000").compareTo(a.future[0].expense))
        assertEquals(0, BigDecimal("100000").compareTo(a.future[1].expense))
        assertEquals(0, BigDecimal.ZERO.compareTo(a.future[2].expense))
    }

    @Test
    fun `installment stops once the term is paid off`() {
        // 4 of 5 months paid → one payment left, so only the first future month pays.
        val a = AnalysisEngine.compute(
            now = now,
            transactions = emptyList(),
            bills = emptyList(),
            incomes = emptyList(),
            installments = listOf(
                AnalysisInstallmentRow(
                    installmentAmount = BigDecimal("1000000"),
                    paidCount = 4,
                    termMonths = 5,
                    status = "active",
                ),
            ),
        )
        assertEquals(0, BigDecimal("1000000").compareTo(a.future[0].expense))
        assertEquals(0, BigDecimal.ZERO.compareTo(a.future[1].expense))
        assertEquals(0, BigDecimal.ZERO.compareTo(a.future[2].expense))
    }

    @Test
    fun `a fully paid installment contributes nothing`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = emptyList(),
            bills = emptyList(),
            incomes = emptyList(),
            installments = listOf(
                AnalysisInstallmentRow(
                    installmentAmount = BigDecimal("1000000"),
                    paidCount = 5,
                    termMonths = 5,
                    status = "paid",
                ),
            ),
        )
        assertEquals(0, BigDecimal.ZERO.compareTo(a.futureNeed))
    }

    @Test
    fun `recurring income projects into every future month and sets surplus`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = emptyList(),
            bills = listOf(bill("2000000", nextDue = "2026-10-20")),
            incomes = listOf(
                AnalysisIncomeRow(
                    amount = BigDecimal("8000000"),
                    frequency = "monthly",
                    nextDueDate = LocalDate.parse("2026-10-25"),
                ),
            ),
            installments = emptyList(),
        )
        assertEquals(0, BigDecimal("24000000").compareTo(a.futureIncome))
        assertEquals(0, BigDecimal("6000000").compareTo(a.futureNeed))
        assertEquals(0, BigDecimal("18000000").compareTo(a.futureSurplus))
        assertEquals(0, BigDecimal("6000000").compareTo(a.future[0].surplus))
    }

    @Test
    fun `an inactive recurring income is ignored`() {
        val a = AnalysisEngine.compute(
            now = now,
            transactions = emptyList(),
            bills = emptyList(),
            incomes = listOf(
                AnalysisIncomeRow(
                    amount = BigDecimal("8000000"),
                    frequency = "monthly",
                    nextDueDate = LocalDate.parse("2026-10-25"),
                    isActive = false,
                ),
            ),
            installments = emptyList(),
        )
        assertEquals(0, BigDecimal.ZERO.compareTo(a.futureIncome))
    }
}
