package com.evertahumanics.sefine.feature.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.evertahumanics.sefine.core.data.AccountBalance
import com.evertahumanics.sefine.core.data.Category
import com.evertahumanics.sefine.core.data.SefineRepository
import com.evertahumanics.sefine.core.data.TRANSACTIONS_PAGE_SIZE
import com.evertahumanics.sefine.core.data.Transaction
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The web's three tabs. */
enum class TxFilter { All, Expense, Income }

data class TransactionsUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val all: List<Transaction> = emptyList(),
    val accounts: List<AccountBalance> = emptyList(),
    val categories: List<Category> = emptyList(),
    val filter: TxFilter = TxFilter.All,
    val categoryFilter: String? = null,
    val saving: Boolean = false,
    val toast: String? = null,
    /** Older pages are being fetched for infinite scroll. */
    val loadingMore: Boolean = false,
    /** False once a page came back short — the list has hit the end. */
    val hasMore: Boolean = false,
) {
    /** Filtering is client-side, exactly like the web. */
    val visible: List<Transaction>
        get() {
            val byType = when (filter) {
                TxFilter.All -> all
                TxFilter.Expense -> all.filter { it.type == "expense" }
                TxFilter.Income -> all.filter { it.type == "income" }
            }
            return categoryFilter
                ?.let { name -> byType.filter { it.category?.name == name } }
                ?: byType
        }

    /** Category names present in the current data, for the filter picker. */
    val availableCategories: List<String>
        get() = all.mapNotNull { it.category?.name }.distinct().sorted()

    /** Day groups with their net total, newest first. */
    val groups: List<Pair<LocalDate, List<Transaction>>>
        get() = visible
            .groupBy { it.transactionDate }
            .toList()
            .sortedByDescending { it.first }

    /** One month of transactions with its Masuk/Keluar totals. */
    data class MonthGroup(
        val ym: String,
        val income: BigDecimal,
        val expense: BigDecimal,
        val days: List<Pair<LocalDate, List<Transaction>>>,
    )

    /**
     * Month groups (newest first), each holding its day groups in the same
     * order [groups] would produce. The month key is the ISO `YYYY-MM` of the
     * transaction date.
     */
    val monthGroups: List<MonthGroup>
        get() {
            val byMonth = LinkedHashMap<String, MutableList<Transaction>>()
            for (t in visible) {
                val key = "${t.transactionDate.year}-${t.transactionDate.monthNumber
                    .toString().padStart(2, '0')}"
                byMonth.getOrPut(key) { mutableListOf() }.add(t)
            }
            return byMonth.map { (ym, items) ->
                val income = items.filter { it.type == "income" }
                    .fold(BigDecimal.ZERO) { acc, t -> acc + t.amount }
                val expense = items.filter { it.type == "expense" }
                    .fold(BigDecimal.ZERO) { acc, t -> acc + t.amount }
                MonthGroup(
                    ym = ym,
                    income = income,
                    expense = expense,
                    days = items
                        .groupBy { it.transactionDate }
                        .toList()
                        .sortedByDescending { it.first },
                )
            }
        }
}

class TransactionsViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(TransactionsUiState())
    val state: StateFlow<TransactionsUiState> = _state.asStateFlow()

    private var loadedOrgId: String? = null
    private var loadingMoreJob: kotlinx.coroutines.Job? = null

    /**
     * Called each time the tab comes back into view. The ViewModel outlives the
     * composable, so it re-fetches instead of trusting what it holds — otherwise
     * a transaction added elsewhere leaves this list stale. An already-populated
     * list refreshes silently rather than dropping back to the loading state.
     */
    fun load(orgId: String?) {
        if (orgId == null) {
            _state.value = _state.value.copy(loading = false, error = "Tidak ada organisasi aktif.")
            return
        }
        val hasData = loadedOrgId == orgId && _state.value.all.isNotEmpty()
        loadedOrgId = orgId
        refresh(orgId, silent = hasData)
    }

    fun refresh(orgId: String, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _state.value = _state.value.copy(loading = true, error = null)
            runCatching {
                // Loaded together so the add/edit sheet has its pickers ready.
                val txs = repo.loadTransactions(orgId)
                val accounts = repo.loadAccounts(orgId)
                val categories = repo.loadCategories(orgId)
                Triple(txs, accounts, categories)
            }
                .onSuccess { (txs, accounts, categories) ->
                    _state.value = _state.value.copy(
                        loading = false,
                        error = null,
                        all = txs,
                        accounts = accounts,
                        categories = categories,
                        hasMore = txs.size >= TRANSACTIONS_PAGE_SIZE,
                    )
                }
                .onFailure { e ->
                    // A silent refresh keeps the list on screen; a cold load has
                    // nothing to keep, so it reports.
                    if (!silent) {
                        _state.value = _state.value.copy(loading = false, error = messageFor(e))
                    }
                }
        }
    }

    /**
     * Fetches the next older page and appends it. A full page came back, so
     * `hasMore` stays true and scrolling near the end keeps loading; a short
     * page ends the scroll. De-duped by id — an edit elsewhere could shift
     * rows across page boundaries.
     */
    fun loadMore(orgId: String) {
        val current = _state.value
        if (current.loadingMore || !current.hasMore || current.all.isEmpty()) return
        loadingMoreJob?.cancel()
        loadingMoreJob = viewModelScope.launch {
            _state.value = current.copy(loadingMore = true)
            runCatching {
                repo.loadTransactionsPage(orgId, current.all.size, TRANSACTIONS_PAGE_SIZE)
            }
                .onSuccess { page ->
                    _state.value = _state.value.let { s ->
                        val seen = s.all.mapTo(HashSet()) { it.id }
                        val fresh = page.filter { it.id !in seen }
                        s.copy(
                            all = s.all + fresh,
                            loadingMore = false,
                            hasMore = page.size >= TRANSACTIONS_PAGE_SIZE,
                        )
                    }
                }
                .onFailure { e ->
                    _state.value = _state.value.copy(
                        loadingMore = false,
                        toast = messageFor(e),
                    )
                }
        }
    }

    fun setFilter(filter: TxFilter) = _state.value.let { current ->
        _state.value = current.copy(filter = filter)
    }

    fun setCategoryFilter(name: String?) = _state.value.let { current ->
        _state.value = current.copy(
            categoryFilter = if (current.categoryFilter == name) null else name,
        )
    }

    fun dismissToast() {
        _state.value = _state.value.copy(toast = null)
    }

    fun create(
        orgId: String,
        type: String,
        amount: BigDecimal,
        accountId: String,
        toAccountId: String?,
        categoryId: String?,
        description: String?,
        date: LocalDate,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _state.value = _state.value.copy(saving = true)
            runCatching {
                repo.createTransaction(
                    type = type,
                    amount = amount,
                    accountId = accountId,
                    toAccountId = toAccountId,
                    categoryId = categoryId,
                    description = description,
                    date = date,
                )
            }
                .onSuccess {
                    _state.value = _state.value.copy(saving = false, toast = "Transaksi tersimpan")
                    refresh(orgId)
                    onSuccess()
                }
                .onFailure { e ->
                    _state.value = _state.value.copy(saving = false, toast = messageFor(e))
                }
        }
    }

    fun update(
        orgId: String,
        id: String,
        amount: BigDecimal,
        categoryId: String?,
        description: String?,
        date: LocalDate,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _state.value = _state.value.copy(saving = true)
            runCatching {
                repo.updateTransaction(
                    id = id,
                    amount = amount,
                    categoryId = categoryId,
                    description = description,
                    date = date,
                )
            }
                .onSuccess {
                    _state.value = _state.value.copy(saving = false, toast = "Perubahan tersimpan")
                    refresh(orgId)
                    onSuccess()
                }
                .onFailure { e ->
                    _state.value = _state.value.copy(saving = false, toast = messageFor(e))
                }
        }
    }

    fun delete(orgId: String, id: String) {
        viewModelScope.launch {
            runCatching { repo.deleteTransaction(id) }
                .onSuccess {
                    _state.value = _state.value.copy(toast = "Transaksi dihapus")
                    refresh(orgId)
                }
                .onFailure { e ->
                    // The RPC only allows owner/admin to delete.
                    _state.value = _state.value.copy(toast = messageFor(e))
                }
        }
    }

    private fun messageFor(e: Throwable): String = when {
        e is IOException -> "Tidak dapat terhubung. Periksa koneksi Anda."
        else -> e.message?.takeIf { it.isNotBlank() } ?: "Terjadi kesalahan. Coba lagi."
    }
}
