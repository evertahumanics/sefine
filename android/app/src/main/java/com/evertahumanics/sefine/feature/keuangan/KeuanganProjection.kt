package com.evertahumanics.sefine.feature.keuangan

import com.evertahumanics.sefine.core.data.Bill
import com.evertahumanics.sefine.core.data.Installment
import com.evertahumanics.sefine.core.data.Loan
import com.evertahumanics.sefine.core.data.RecurringIncome
import com.evertahumanics.sefine.core.format.Money
import java.math.BigDecimal
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * Port of the web's `/keuangan` page projection (`app/(app)/keuangan/page.tsx`).
 *
 * The Keuangan list is a *forward-looking schedule*, not a table dump: each
 * recurring bill/installment contributes its real next occurrence plus synthetic
 * ones projected up to a horizon, so the user can see what is coming. Only
 * occurrences falling after the current month are projected — the real one is
 * always shown, even when overdue.
 */

/** How far forward to project, and a per-item cap. */
const val HORIZON_MONTHS = 12
const val MAX_OCCURRENCES = 12

enum class ObligationKind(val label: String) {
    Bill("Tagihan"),
    Installment("Cicilan"),
    Loan("Pinjaman"),
}

/**
 * One scheduled row in the obligations list. `date` is null only for loans with
 * no `start_date`; those sort last.
 */
data class Occurrence(
    val id: String,
    val kind: ObligationKind,
    val name: String,
    val date: LocalDate?,
    val amount: BigDecimal,
    val currency: String,
    val isPaid: Boolean,
    val isProjected: Boolean,
    val frequency: String? = null,
    val endDate: LocalDate? = null,
    val counterparty: String? = null,
    val termMonths: Int? = null,
    val interestRate: BigDecimal? = null,
    val paidCount: Int? = null,
    val accountName: String? = null,
    /** Loans only: true when we lent the money out (a receivable). */
    val isLent: Boolean = false,
) {
    /** For loans, "lent" reads as money owed *to* us, so the sign differs. */
    val isIncoming: Boolean get() = isLent
}

/**
 * Advances a due date by one period. Mirrors the web's `stepDate`; `once` has no
 * next occurrence.
 *
 * Divergence from the web worth knowing: JavaScript's `Date.setMonth` *overflows*
 * a day past the month end (31 Jan + 1 month → 2 or 3 Mar), whereas kotlinx
 * clamps to the last valid day (→ 28/29 Feb). Only due dates on the 29th–31st can
 * tell the two apart, and clamping is the behaviour users expect.
 */
fun stepDate(date: LocalDate, frequency: String): LocalDate? = when (frequency) {
    "weekly" -> date.plus(7, DateTimeUnit.DAY)
    "monthly" -> date.plus(1, DateTimeUnit.MONTH)
    "yearly" -> date.plus(1, DateTimeUnit.YEAR)
    else -> null
}

/**
 * Merges bills, installments and loans into one dated schedule, adding projected
 * occurrences. Mirrors the web's three loops exactly, including the cap and the
 * "only future months" rule.
 */
fun buildObligations(
    bills: List<Bill>,
    installments: List<Installment>,
    loans: List<Loan>,
    today: LocalDate,
): List<Occurrence> {
    val currentYm = Money.yearMonth(today)
    val horizonYm = Money.yearMonth(today.plus(HORIZON_MONTHS, DateTimeUnit.MONTH))
    val out = mutableListOf<Occurrence>()

    bills.forEach { b ->
        val base = {
            Occurrence(
                id = b.id,
                kind = ObligationKind.Bill,
                name = b.name,
                date = b.nextDueDate,
                amount = b.amount,
                currency = b.currency,
                isPaid = b.isPaid,
                isProjected = false,
                frequency = b.frequency,
                endDate = b.endDate,
                accountName = b.account?.name,
            )
        }
        out += base()

        if (b.frequency == "once") return@forEach

        var cursor = b.nextDueDate
        for (k in 0 until MAX_OCCURRENCES) {
            val next = stepDate(cursor, b.frequency) ?: break
            if (b.endDate != null && next > b.endDate) break
            if (Money.yearMonth(next) > horizonYm) break
            if (Money.yearMonth(next) > currentYm) {
                out += base().copy(date = next, isProjected = true)
            }
            cursor = next
        }
    }

    installments.forEach { i ->
        val base = {
            Occurrence(
                id = i.id,
                kind = ObligationKind.Installment,
                name = i.name,
                date = i.nextDueDate,
                amount = i.installmentAmount,
                currency = i.currency,
                isPaid = i.status == "paid",
                isProjected = false,
                counterparty = i.counterparty,
                termMonths = i.termMonths,
                paidCount = i.paidCount,
                interestRate = i.interestRate,
            )
        }
        out += base()

        if (i.status == "paid") return@forEach

        val remaining = (i.termMonths - i.paidCount).coerceAtLeast(0)
        var cursor = i.nextDueDate ?: return@forEach
        // `k` starts at 1: the real occurrence above already covers the first one.
        var k = 1
        while (k < remaining && k <= MAX_OCCURRENCES) {
            val next = stepDate(cursor, "monthly") ?: break
            if (Money.yearMonth(next) > horizonYm) break
            if (Money.yearMonth(next) > currentYm) {
                out += base().copy(date = next, isProjected = true)
            }
            cursor = next
            k++
        }
    }

    loans.forEach { l ->
        val lent = l.direction == "lent"
        out += Occurrence(
            id = l.id,
            kind = ObligationKind.Loan,
            name = l.counterparty?.takeIf { it.isNotBlank() }
                ?: if (lent) "Piutang" else "Pinjaman",
            date = l.startDate,
            amount = l.principal,
            currency = l.currency,
            isPaid = l.status != "active",
            isProjected = false,
            counterparty = l.counterparty,
            termMonths = l.termMonths,
            interestRate = l.interestRate,
            isLent = lent,
        )
    }

    return out
}

/**
 * A recurring income expanded into its schedule. Same shape of logic as
 * [buildObligations], but incomes have no installment/loan variant and their
 * sign is positive.
 */
data class IncomeOccurrence(
    val id: String,
    val name: String,
    val date: LocalDate?,
    val amount: BigDecimal,
    val currency: String,
    val isActive: Boolean,
    val isProjected: Boolean,
    val frequency: String,
    val endDate: LocalDate? = null,
    val isAmountVariable: Boolean = false,
    val accountName: String? = null,
    val categoryName: String? = null,
)

fun buildIncomeOccurrences(
    incomes: List<RecurringIncome>,
    today: LocalDate,
): List<IncomeOccurrence> {
    val currentYm = Money.yearMonth(today)
    val horizonYm = Money.yearMonth(today.plus(HORIZON_MONTHS, DateTimeUnit.MONTH))
    val out = mutableListOf<IncomeOccurrence>()

    incomes.forEach { r ->
        val base = {
            IncomeOccurrence(
                id = r.id,
                name = r.name,
                date = r.nextDueDate,
                amount = r.amount,
                currency = r.currency,
                isActive = r.isActive,
                isProjected = false,
                frequency = r.frequency,
                endDate = r.endDate,
                isAmountVariable = r.isAmountVariable,
                accountName = r.account?.name,
                categoryName = r.category?.name,
            )
        }
        out += base()

        // A finished series projects nothing; the real row still shows below.
        if (!r.isActive || r.frequency == "once") return@forEach

        var cursor = r.nextDueDate
        for (k in 0 until MAX_OCCURRENCES) {
            val next = stepDate(cursor, r.frequency) ?: break
            if (r.endDate != null && next > r.endDate) break
            if (Money.yearMonth(next) > horizonYm) break
            if (Money.yearMonth(next) > currentYm) {
                out += base().copy(date = next, isProjected = true)
            }
            cursor = next
        }
    }

    return out
}
