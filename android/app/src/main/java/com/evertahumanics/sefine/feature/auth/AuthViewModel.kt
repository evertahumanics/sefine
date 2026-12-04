package com.evertahumanics.sefine.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.evertahumanics.sefine.core.data.SefineRepository
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val orgName: String = "",
    val inviteCode: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val info: String? = null,
    val done: Boolean = false,
) {
    val canSubmitLogin: Boolean
        get() = email.isNotBlank() && password.isNotBlank() && !loading

    val canSubmitRegister: Boolean
        get() = email.isNotBlank() && password.length >= 6 && !loading

    val canCreateOrg: Boolean get() = orgName.isNotBlank() && !loading
    val canJoinOrg: Boolean get() = inviteCode.isNotBlank() && !loading
}

class AuthViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, error = null) }
    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, error = null) }
    fun onOrgNameChange(value: String) = _state.update { it.copy(orgName = value, error = null) }
    fun onInviteCodeChange(value: String) = _state.update { it.copy(inviteCode = value, error = null) }
    fun dismissMessages() = _state.update { it.copy(error = null, info = null) }

    fun signIn(onSuccess: () -> Unit) = run {
        val current = _state.value
        if (!current.canSubmitLogin) return@run
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.signIn(current.email.trim(), current.password) }
                .onSuccess {
                    _state.update { it.copy(loading = false) }
                    onSuccess()
                }
                .onFailure { e ->
                    _state.update { it.copy(loading = false, error = authMessage(e)) }
                }
        }
    }

    /**
     * The Supabase project may require email confirmation. When it does, sign-up
     * returns no session, so the user is told to confirm rather than being sent
     * into the app with no session.
     */
    fun signUp(onSuccess: () -> Unit) = run {
        val current = _state.value
        if (!current.canSubmitRegister) return@run
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.signUp(current.email.trim(), current.password) }
                .onSuccess {
                    val session = repo.hasSession()
                    _state.update {
                        it.copy(
                            loading = false,
                            info = if (session) null else {
                                "Cek email Anda untuk mengonfirmasi akun, lalu masuk."
                            },
                        )
                    }
                    if (session) onSuccess()
                }
                .onFailure { e ->
                    _state.update { it.copy(loading = false, error = authMessage(e)) }
                }
        }
    }

    fun createOrganization(onSuccess: () -> Unit) = run {
        val current = _state.value
        if (!current.canCreateOrg) return@run
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.createOrganization(current.orgName.trim()) }
                .onSuccess {
                    _state.update { it.copy(loading = false) }
                    onSuccess()
                }
                .onFailure { e ->
                    _state.update { it.copy(loading = false, error = authMessage(e)) }
                }
        }
    }

    fun joinOrganization(onSuccess: () -> Unit) = run {
        val current = _state.value
        if (!current.canJoinOrg) return@run
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.joinOrganization(current.inviteCode.trim()) }
                .onSuccess {
                    _state.update { it.copy(loading = false) }
                    onSuccess()
                }
                .onFailure { e ->
                    // The DB raises messages like "Kode undangan tidak valid"
                    // which are already in Indonesian and safe to show.
                    _state.update { it.copy(loading = false, error = authMessage(e)) }
                }
        }
    }

    fun signOut(onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.signOut() }
            onDone()
        }
    }

    /**
     * Supabase surfaces problems either as an HTTP status (wrapped by the SDK) or
     * as a Postgres error message. Prefer the server's own wording — the RPCs
     * raise Indonesian text meant for the user — and fall back to something
     * actionable for connectivity failures.
     */
    private fun authMessage(e: Throwable): String {
        val raw = e.message?.trim().orEmpty()
        return when {
            e is IOException -> "Tidak dapat terhubung. Periksa koneksi Anda."
            raw.isBlank() -> "Terjadi kesalahan. Coba lagi."
            raw.contains("Invalid login credentials", ignoreCase = true) ->
                "Email atau kata sandi salah."
            raw.contains("Email not confirmed", ignoreCase = true) ->
                "Email belum dikonfirmasi. Cek kotak masuk Anda."
            raw.contains("User already registered", ignoreCase = true) ->
                "Email ini sudah terdaftar. Coba masuk."
            raw.contains("Password should be", ignoreCase = true) ->
                "Kata sandi minimal 6 karakter."
            // Supabase phrases both cases in one message ("Token has expired or
            // is invalid"), so the wording here must not claim which one it was.
            raw.contains("token", ignoreCase = true) &&
                (raw.contains("expired", ignoreCase = true) ||
                    raw.contains("invalid", ignoreCase = true)) ->
                "Kode tidak valid atau sudah kedaluwarsa. Minta kode baru."
            raw.contains("For security purposes", ignoreCase = true) ->
                "Terlalu sering mencoba. Tunggu sebentar, lalu coba lagi."
            raw.length > 200 -> "Terjadi kesalahan. Coba lagi."
            else -> raw
        }
    }
}
