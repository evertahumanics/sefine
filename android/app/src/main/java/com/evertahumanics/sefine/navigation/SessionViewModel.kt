package com.evertahumanics.sefine.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.evertahumanics.sefine.core.data.SefineRepository
import com.evertahumanics.sefine.core.data.SessionContext
import kotlinx.coroutines.launch

/**
 * Owns the resolved session for the whole app — the equivalent of the web's
 * `getSessionContext()` plus its redirect rules.
 *
 * Held at the activity scope so every screen reads one source of truth and a
 * refresh after sign-in / org creation re-routes consistently.
 */
class SessionViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    var gate: AuthGate by mutableStateOf(AuthGate.Loading)
        private set

    var session: SessionContext.Authenticated? by mutableStateOf(null)
        private set

    /**
     * Whether the passcode gate has been satisfied. Held here, at the activity
     * scope, because each bottom-nav tab composes its own `AppShell`: a flag
     * remembered inside the gate would reset on every tab switch and re-lock the
     * app. This mirrors the web, where the unlocked flag lives in
     * `sessionStorage` and so survives navigation but not process death.
     */
    var appUnlocked: Boolean by mutableStateOf(false)
        private set

    fun markAppUnlocked() {
        appUnlocked = true
    }

    val currency: String get() = session?.currency ?: "IDR"
    val activeOrgId: String? get() = session?.activeOrgId

    init {
        refresh()
    }

    /** Re-resolves the session and recomputes the gate. */
    fun refresh() {
        viewModelScope.launch {
            gate = AuthGate.Loading
            val result = runCatching { repo.loadSession() }
            val resolved = result.getOrNull()

            gate = when {
                resolved == null -> AuthGate.SignedOut
                resolved is SessionContext.Unauthenticated -> AuthGate.SignedOut
                resolved is SessionContext.Authenticated && resolved.activeOrgId == null ->
                    AuthGate.NeedsOrg
                resolved is SessionContext.Authenticated -> {
                    session = resolved
                    AuthGate.Ready
                }
                else -> AuthGate.SignedOut
            }
            if (gate != AuthGate.Ready) session = null
        }
    }

    fun signOut() {
        viewModelScope.launch {
            runCatching { repo.signOut() }
            session = null
            appUnlocked = false
            gate = AuthGate.SignedOut
        }
    }

    fun switchOrganization(orgId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repo.setActiveOrganization(orgId) }
                .onSuccess {
                    refresh()
                    onDone()
                }
        }
    }

    /** Deletes an org (owner only) and re-resolves the session afterwards. */
    fun deleteOrganization(orgId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repo.deleteOrganization(orgId) }
                .onSuccess {
                    refresh()
                    onDone()
                }
        }
    }

    fun leaveOrganization(orgId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repo.leaveOrganization(orgId) }
                .onSuccess {
                    refresh()
                    onDone()
                }
        }
    }

    /**
     * "Lupa passcode": stamp a reset request, then sign out. Signing back in
     * within the recovery window proves mailbox ownership, which authorises
     * clearing the PIN.
     */
    fun requestPasscodeReset() {
        viewModelScope.launch {
            runCatching { repo.requestPasscodeReset() }
            runCatching { repo.signOut() }
            session = null
            appUnlocked = false
            gate = AuthGate.SignedOut
        }
    }

    /**
     * After a fresh sign-in, clear the PIN once. The web uses a short-lived
     * cookie; here the pending flag is recomputed from the profile, so clearing
     * the timestamp stops it from firing again.
     */
    fun consumePasscodeReset() {
        viewModelScope.launch {
            runCatching { repo.setPasscode(null) }
            appUnlocked = true
            refresh()
        }
    }

    fun repository(): SefineRepository = repo
}
