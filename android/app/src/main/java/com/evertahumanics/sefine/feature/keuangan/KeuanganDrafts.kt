package com.evertahumanics.sefine.feature.keuangan

import java.math.BigDecimal
import kotlinx.datetime.LocalDate

/**
 * Form state for the three obligation kinds, kept in one type because the web
 * uses a single sheet that switches fields by kind. Fields not relevant to the
 * chosen kind are simply ignored by the create call.
 */
data class ObligationDraft(
    val name: String = "",
    /** Bill amount, or the per-installment amount for an installment. */
    val amount: BigDecimal = BigDecimal.ZERO,
    /** Installment/loan principal — distinct from the per-installment amount. */
    val principal: BigDecimal = BigDecimal.ZERO,
    val accountId: String? = null,
    val categoryId: String? = null,
    val frequency: String = "monthly",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val counterparty: String? = null,
    val termMonths: Int = 0,
    /** Loans only: `borrowed` (default) or `lent`. */
    val direction: String = "borrowed",
    val interestRate: BigDecimal? = null,
)

/** Form state for a recurring income. */
data class IncomeDraft(
    val name: String = "",
    val amount: BigDecimal = BigDecimal.ZERO,
    val accountId: String? = null,
    val categoryId: String? = null,
    val frequency: String = "monthly",
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    /** When true the received amount is prompted each time. */
    val isAmountVariable: Boolean = false,
)

/** Labels for the `sys_frequency` enum, matching the web's `FREQ_LABEL`. */
internal val FREQ_LABELS = mapOf(
    "once" to "Sekali",
    "weekly" to "Mingguan",
    "monthly" to "Bulanan",
    "yearly" to "Tahunan",
)

internal fun freqLabel(wire: String?): String = FREQ_LABELS[wire] ?: (wire ?: "-")

/** Labels for `sys_budget_period`. */
internal val BUDGET_PERIODS = listOf(
    "weekly" to "Mingguan",
    "monthly" to "Bulanan",
    "yearly" to "Tahunan",
)

internal fun periodLabel(wire: String): String =
    BUDGET_PERIODS.firstOrNull { it.first == wire }?.second ?: wire
