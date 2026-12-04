package com.evertahumanics.sefine.feature.keuangan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.evertahumanics.sefine.core.data.AccountBalance
import com.evertahumanics.sefine.core.data.Bill
import com.evertahumanics.sefine.core.data.Budget
import com.evertahumanics.sefine.core.data.Category
import com.evertahumanics.sefine.core.data.SavingsGoal
import com.evertahumanics.sefine.core.data.SefineRepository
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn

/** A budget joined with what has actually been spent against it this month. */
data class BudgetProgress(
    val id: String,
    val name: String?,
    val amount: BigDecimal,
    val period: String,
    val categoryName: String?,
    val spent: BigDecimal,
) {
    val over: Boolean get() = spent > amount
    val remaining: BigDecimal get() = amount - spent
    /** Capped at 100 so the bar cannot overflow its track. */
    val percent: Float
        get() = if (amount.signum() <= 0) {
            0f
        } else {
            spent.multiply(BigDecimal(100))
                .divide(amount, 1, RoundingMode.HALF_UP)
                .toFloat()
                .coerceIn(0f, 100f)
        }
}

/**
 * State for the Keuangan tab. One instance is created with `viewModel()` per
 * screen, and every mutation reloads so the projections stay consistent.
 */
class KeuanganViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    data class State(
        val loading: Boolean = false,
        val busy: Boolean = false,
        val error: String? = null,
        val info: String? = null,
        val obligations: List<Occurrence> = emptyList(),
        val incomes: List<IncomeOccurrence> = emptyList(),
        val budgets: List<BudgetProgress> = emptyList(),
        val goals: List<SavingsGoal> = emptyList(),
        /** Non-archived accounts, for the form pickers. */
        val accounts: List<AccountBalance> = emptyList(),
        val expenseCategories: List<Category> = emptyList(),
        val incomeCategories: List<Category> = emptyList(),
        /** Raw bill rows — the edit sheet prefills from these (has ids). */
        val bills: List<Bill> = emptyList(),
    ) {
        val currency: String get() = accounts.firstOrNull()?.currency ?: "IDR"
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

    fun reload(orgId: String) {
        _state.update { it.copy(loading = it.obligations.isEmpty() && it.budgets.isEmpty()) }
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val monthStart = LocalDate(today.year, today.monthNumber, 1)
                    // Mirrors the web's Promise.all: eight reads, one round trip.
                    val bills = async { repo.loadBills(orgId) }
                    val rawBills = bills
                    val installments = async { repo.loadInstallments(orgId) }
                    val loans = async { repo.loadLoans(orgId) }
                    val incomes = async { repo.loadRecurringIncomes(orgId) }
                    val budgets = async { repo.loadBudgets(orgId) }
                    val categories = async { repo.loadCategoriesFull(orgId) }
                    val expenses = async {
                        repo.loadMonthExpenses(orgId, monthStart.minus(DatePeriod(months = 0)))
                    }
                    val goals = async { repo.loadSavingsGoals(orgId) }
                    val accounts = async { repo.loadAccounts(orgId) }

                    Loaded(
                        obligations = buildObligations(
                            bills.await(), installments.await(), loans.await(), today,
                        ),
                        incomes = buildIncomeOccurrences(incomes.await(), today),
                        budgets = mergeBudgets(budgets.await(), expenses.await()),
                        goals = goals.await(),
                        accounts = accounts.await(),
                        categories = categories.await(),
                        bills = rawBills.await(),
                    )
                }
            }
                .onSuccess { loaded ->
                    _state.update {
                        it.copy(
                            loading = false,
                            error = null,
                            obligations = loaded.obligations,
                            incomes = loaded.incomes,
                            budgets = loaded.budgets,
                            goals = loaded.goals,
                            accounts = loaded.accounts,
                            expenseCategories = loaded.categories.filter { c -> c.type == "expense" },
                            incomeCategories = loaded.categories.filter { c -> c.type == "income" },
                            bills = loaded.bills,
                        )
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(loading = false, error = message(e)) }
                }
        }
    }

    /**
     * Budget spend comes from this month's expense transactions: a
     * category-scoped budget counts only its own category, while an overall
     * budget (no category) counts every expense — exactly the web's rule.
     */
    private fun mergeBudgets(budgets: List<Budget>, expenses: List<com.evertahumanics.sefine.core.data.BudgetSpendRow>): List<BudgetProgress> {
        val byCategory = mutableMapOf<String, BigDecimal>()
        var total = BigDecimal.ZERO
        expenses.forEach { row ->
            total += row.amount
            val key = row.categoryId
            if (key != null) byCategory[key] = (byCategory[key] ?: BigDecimal.ZERO) + row.amount
        }
        return budgets.map { b ->
            BudgetProgress(
                id = b.id,
                name = b.name,
                amount = b.amount,
                period = b.period,
                categoryName = b.category?.name,
                spent = b.categoryId?.let { byCategory[it] ?: BigDecimal.ZERO } ?: total,
            )
        }
    }

    // ---- obligations ----

    fun createBill(
        name: String,
        amount: BigDecimal,
        accountId: String,
        categoryId: String?,
        frequency: String,
        startDate: LocalDate?,
        endDate: LocalDate?,
        orgId: String,
        onDone: () -> Unit,
    ) = mutate(orgId, onDone) {
        repo.createBill(name, amount, accountId, categoryId, frequency, startDate, endDate)
    }

    fun payBill(id: String, orgId: String) = mutate(orgId) { repo.payBill(id) }

    fun updateBill(
        id: String,
        name: String,
        amount: BigDecimal,
        accountId: String?,
        categoryId: String?,
        frequency: String,
        nextDueDate: LocalDate?,
        endDate: LocalDate?,
        orgId: String,
        onDone: () -> Unit,
    ) = mutate(orgId, onDone) {
        repo.updateBill(id, name, amount, accountId, categoryId, frequency, nextDueDate, endDate)
    }

    fun deleteBill(id: String, orgId: String) = mutate(orgId) { repo.deleteBill(id) }

    fun createInstallment(
        name: String,
        counterparty: String?,
        principal: BigDecimal,
        termMonths: Int,
        installmentAmount: BigDecimal,
        accountId: String?,
        orgId: String,
        onDone: () -> Unit,
    ) = mutate(orgId, onDone) {
        repo.createInstallment(
            orgId, name, counterparty, principal, termMonths, installmentAmount, accountId,
        )
    }

    fun payInstallment(id: String, orgId: String) = mutate(orgId) { repo.payInstallment(id) }

    fun deleteInstallment(id: String, orgId: String) = mutate(orgId) { repo.deleteInstallment(id) }

    fun createLoan(
        direction: String,
        counterparty: String?,
        principal: BigDecimal,
        interestRate: BigDecimal?,
        termMonths: Int?,
        accountId: String?,
        orgId: String,
        onDone: () -> Unit,
    ) = mutate(orgId, onDone) {
        repo.createLoan(orgId, direction, counterparty, principal, interestRate, termMonths, accountId)
    }

    fun setLoanStatus(id: String, status: String, orgId: String) = mutate(orgId) {
        repo.setLoanStatus(id, status)
    }

    fun deleteLoan(id: String, orgId: String) = mutate(orgId) { repo.deleteLoan(id) }

    // ---- recurring incomes ----

    fun createRecurringIncome(
        name: String,
        amount: BigDecimal,
        accountId: String,
        categoryId: String?,
        frequency: String,
        startDate: LocalDate?,
        endDate: LocalDate?,
        isAmountVariable: Boolean,
        orgId: String,
        onDone: () -> Unit,
    ) = mutate(orgId, onDone) {
        repo.createRecurringIncome(
            name, amount, accountId, categoryId, frequency, startDate, endDate, isAmountVariable,
        )
    }

    fun receiveIncome(id: String, amount: BigDecimal?, orgId: String) = mutate(orgId) {
        repo.receiveRecurringIncome(id, amount)
    }

    fun skipIncome(id: String, orgId: String) = mutate(orgId) { repo.skipRecurringIncome(id) }

    fun deleteIncome(id: String, orgId: String) = mutate(orgId) { repo.deleteRecurringIncome(id) }

    // ---- budgets & goals ----

    fun createBudget(
        name: String?,
        categoryId: String?,
        period: String,
        amount: BigDecimal,
        orgId: String,
        onDone: () -> Unit,
    ) = mutate(orgId, onDone) { repo.createBudget(orgId, name, categoryId, period, amount) }

    fun deleteBudget(id: String, orgId: String) = mutate(orgId) { repo.deleteBudget(id) }

    fun createGoal(
        name: String,
        targetAmount: BigDecimal,
        targetDate: LocalDate?,
        orgId: String,
        onDone: () -> Unit,
    ) = mutate(orgId, onDone) { repo.createSavingsGoal(orgId, name, targetAmount, targetDate) }

    fun contributeToGoal(id: String, amount: BigDecimal, orgId: String) = mutate(orgId) {
        repo.contributeToGoal(id, amount)
    }

    fun deleteGoal(id: String, orgId: String) = mutate(orgId) { repo.deleteSavingsGoal(id) }

    fun clearError() = _state.update { it.copy(error = null, info = null) }

    /**
     * Every mutation has the same shape: flag busy, run, reload on success, and
     * surface a readable message on failure. Centralised so no call site can
     * forget the reload and leave a stale projection on screen.
     */
    private fun mutate(orgId: String, onDone: () -> Unit = {}, block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess {
                    _state.update { it.copy(busy = false) }
                    onDone()
                    reload(orgId)
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = message(e)) } }
        }
    }

    private fun message(e: Throwable): String = when (e) {
        is IOException -> "Tidak bisa terhubung. Periksa koneksi Anda."
        else -> e.message?.replace(Regex("\\s+"), " ")?.trim()?.take(200)?.takeIf { it.isNotBlank() }
            ?: (e::class.simpleName ?: "Terjadi kesalahan") + ". Coba lagi."
    }

    private data class Loaded(
        val obligations: List<Occurrence>,
        val incomes: List<IncomeOccurrence>,
        val budgets: List<BudgetProgress>,
        val goals: List<SavingsGoal>,
        val accounts: List<AccountBalance>,
        val categories: List<Category>,
        val bills: List<Bill> = emptyList(),
    )
}
