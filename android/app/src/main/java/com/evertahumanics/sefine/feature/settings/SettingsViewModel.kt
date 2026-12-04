package com.evertahumanics.sefine.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.evertahumanics.sefine.core.data.AccountBalance
import com.evertahumanics.sefine.core.data.Category
import com.evertahumanics.sefine.core.data.OrgMember
import com.evertahumanics.sefine.core.data.SefineRepository
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Holds the loaded state for the settings sub-screens. A single instance per
 * screen is created with `viewModel()`, so each keeps its own list.
 *
 * `error` carries a user-facing message; `busy` guards the action button so a
 * double-tap can't fire a mutation twice.
 */
class SettingsViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    data class AccountsState(
        val loading: Boolean = false,
        val accounts: List<AccountBalance> = emptyList(),
        val saving: Boolean = false,
        val error: String? = null,
        val info: String? = null,
    )

    data class CategoriesState(
        val loading: Boolean = false,
        val categories: List<Category> = emptyList(),
        val accountOptions: List<com.evertahumanics.sefine.core.data.AccountRef> = emptyList(),
        val saving: Boolean = false,
        val error: String? = null,
    )

    private val _accounts = MutableStateFlow(AccountsState())
    val accounts: StateFlow<AccountsState> = _accounts.asStateFlow()

    private val _categories = MutableStateFlow(CategoriesState())
    val categories: StateFlow<CategoriesState> = _categories.asStateFlow()

    // ---- accounts ----

    fun loadAccounts(orgId: String) {
        _accounts.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.loadAccounts(orgId) }
                .onSuccess { list ->
                    _accounts.update { it.copy(loading = false, accounts = list) }
                }
                .onFailure { e ->
                    _accounts.update { it.copy(loading = false, error = message(e)) }
                }
        }
    }

    fun createAccount(
        orgId: String,
        name: String,
        type: String,
        openingBalance: BigDecimal,
        currency: String,
        institution: String?,
        onSuccess: () -> Unit,
    ) {
        _accounts.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            runCatching {
                repo.createAccount(orgId, name, type, openingBalance, currency, institution)
            }
                .onSuccess { onSuccess() }
                .onFailure { e -> _accounts.update { it.copy(saving = false, error = message(e)) } }
        }
    }

    /**
     * Reconciliation writes a single adjusting transaction server-side (income
     * if the real balance is higher, expense if lower) and returns the diff so
     * the UI can report what changed.
     */
    fun reconcile(
        account: AccountBalance,
        actual: BigDecimal,
        currency: String,
        onDone: () -> Unit,
    ) {
        _accounts.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.reconcileAccount(account.id, actual) }
                .onSuccess { result ->
                    _accounts.update { it.copy(saving = false, info = reconcileMessage(result)) }
                    onDone()
                }
                .onFailure { e ->
                    _accounts.update { it.copy(saving = false, error = message(e)) }
                }
        }
    }

    private fun reconcileMessage(result: com.evertahumanics.sefine.core.data.ReconcileResult): String {
        if (result.diff.signum() == 0) return "Sudah cocok — tidak perlu penyesuaian."
        val sign = if (result.diff.signum() > 0) "+" else "-"
        return "Disesuaikan $sign${result.diff.abs().toPlainString()}"
    }

    fun archiveAccount(id: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.archiveAccount(id) }
                .onSuccess { onSuccess() }
                .onFailure { e -> _accounts.update { it.copy(error = message(e)) } }
        }
    }

    // ---- categories ----

    fun loadCategories(orgId: String) {
        _categories.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching {
                // Seed first, then read — the seed RPC is idempotent and returns
                // early once any category exists.
                repo.ensureDefaultCategories(orgId)
                repo.loadCategoriesFull(orgId) to repo.loadAccountRefs(orgId)
            }
                .onSuccess { (cats, accounts) ->
                    _categories.update {
                        it.copy(loading = false, categories = cats, accountOptions = accounts)
                    }
                }
                .onFailure { e ->
                    _categories.update { it.copy(loading = false, error = message(e)) }
                }
        }
    }

    fun createCategory(orgId: String, name: String, type: String, onSuccess: () -> Unit) {
        _categories.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.createCategory(orgId, name, type) }
                .onSuccess { onSuccess() }
                .onFailure { e -> _categories.update { it.copy(saving = false, error = message(e)) } }
        }
    }

    fun deleteCategory(id: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.deleteCategory(id) }
                .onSuccess { onSuccess() }
                .onFailure { e -> _categories.update { it.copy(error = message(e)) } }
        }
    }

    fun setCategoryDefault(categoryId: String, accountId: String?, onSuccess: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.setCategoryDefaultAccount(categoryId, accountId) }
                .onSuccess { onSuccess() }
                .onFailure { e -> _categories.update { it.copy(error = message(e)) } }
        }
    }

    data class MembersState(
        val loading: Boolean = false,
        val members: List<OrgMember> = emptyList(),
        val busy: Boolean = false,
        val error: String? = null,
    )

    private val _members = MutableStateFlow(MembersState())
    val members: StateFlow<MembersState> = _members.asStateFlow()

    // ---- members & invite ----

    fun loadMembers(orgId: String) {
        _members.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.loadMembers(orgId) }
                .onSuccess { list -> _members.update { it.copy(loading = false, members = list) } }
                .onFailure { e -> _members.update { it.copy(loading = false, error = message(e)) } }
        }
    }

    fun regenerateInvite(orgId: String) {
        _members.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.regenerateInviteCode(orgId) }
                .onSuccess { _members.update { it.copy(busy = false) } }
                .onFailure { e -> _members.update { it.copy(busy = false, error = message(e)) } }
        }
    }

    fun addMember(orgId: String, email: String, onSuccess: () -> Unit) {
        _members.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.addMemberByEmail(orgId, email) }
                .onSuccess {
                    _members.update { it.copy(busy = false) }
                    onSuccess()
                }
                .onFailure { e -> _members.update { it.copy(busy = false, error = message(e)) } }
        }
    }

    fun updateRole(memberId: String, role: String, onSuccess: () -> Unit) {
        _members.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.updateMemberRole(memberId, role) }
                .onSuccess {
                    _members.update { it.copy(busy = false) }
                    onSuccess()
                }
                .onFailure { e -> _members.update { it.copy(busy = false, error = message(e)) } }
        }
    }

    fun removeMember(memberId: String, onSuccess: () -> Unit) {
        _members.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.removeMember(memberId) }
                .onSuccess {
                    _members.update { it.copy(busy = false) }
                    onSuccess()
                }
                .onFailure { e -> _members.update { it.copy(busy = false, error = message(e)) } }
        }
    }

    private fun message(e: Throwable): String {
        val raw = e.message?.trim().orEmpty()
        return when {
            e is IOException -> "Tidak dapat terhubung. Periksa koneksi Anda."
            raw.isBlank() -> "Terjadi kesalahan. Coba lagi."
            raw.length > 200 -> "Terjadi kesalahan. Coba lagi."
            else -> raw
        }
    }
}
