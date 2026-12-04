package com.evertahumanics.sefine.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.evertahumanics.sefine.core.data.SefineRepository
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.component.SettingsScaffold
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Passcode mutations. The PIN is sent as plain text — Postgres hashes it with
 * bcrypt (`set_passcode`), so the app never stores or hashes it locally.
 */
class PasscodeViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    data class State(
        val busy: Boolean = false,
        val error: String? = null,
        val info: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun enable(pin: String, onDone: () -> Unit) {
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.setPasscode(pin) }
                .onSuccess {
                    _state.update { it.copy(busy = false, info = "Passcode diaktifkan") }
                    onDone()
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = msg(e)) } }
        }
    }

    /** Verifies the old PIN before replacing it, matching the web's change flow. */
    fun change(current: String, next: String, onDone: () -> Unit) {
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching {
                if (!repo.verifyPasscode(current)) error("PIN saat ini salah.")
                repo.setPasscode(next)
            }
                .onSuccess {
                    _state.update { it.copy(busy = false, info = "Passcode diperbarui") }
                    onDone()
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = msg(e)) } }
        }
    }

    fun disable(current: String, onDone: () -> Unit) {
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching {
                if (!repo.verifyPasscode(current)) error("PIN saat ini salah.")
                repo.setPasscode(null)
            }
                .onSuccess {
                    _state.update { it.copy(busy = false, info = "Passcode dimatikan") }
                    onDone()
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = msg(e)) } }
        }
    }

    private fun msg(e: Throwable): String =
        e.message?.takeIf { it.isNotBlank() && it.length < 200 } ?: "Terjadi kesalahan. Coba lagi."
}

/** Screen for the web's `/settings/security`. */
@Composable
fun SecurityScreen(
    hasPasscode: Boolean,
    onBack: () -> Unit,
    onChanged: () -> Unit,
    viewModel: PasscodeViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    SettingsScaffold(title = "Keamanan", onBack = onBack) {
        Text(
            text = "Passcode hanya diminta saat app pertama dibuka. Lupa PIN? Ketuk " +
                "\"Lupa passcode\" di layar kunci — Anda akan keluar lalu masuk lagi " +
                "(membuktikan kepemilikan email) untuk mereset.",
            style = SefineTheme.text.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!hasPasscode) {
            var pin by remember { mutableStateOf("") }
            var confirm by remember { mutableStateOf("") }
            val mismatch = confirm.isNotEmpty() && pin != confirm
            val valid = pin.length == 6 && pin.all { it.isDigit() } && pin == confirm

            SefineCard {
                Text("Aktifkan passcode", style = SefineTheme.text.sectionTitle)
                Text(
                    text = "Minta PIN 6 digit setiap kali app pertama dibuka.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                PinField("PIN baru", pin, { pin = it.take(6) }, state.busy)
                Spacer(Modifier.height(10.dp))
                PinField("Konfirmasi PIN", confirm, { confirm = it.take(6) }, state.busy)
                if (mismatch) {
                    Spacer(Modifier.height(6.dp))
                    Text("Konfirmasi PIN tidak cocok.", style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.error)
                }
                state.error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(12.dp))
                SefineTextButton(
                    text = "Aktifkan",
                    onClick = { viewModel.enable(pin, onChanged) },
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                    enabled = valid && !state.busy,
                    loading = state.busy,
                )
            }
        } else {
            var current by remember { mutableStateOf("") }
            var next by remember { mutableStateOf("") }
            var confirmNext by remember { mutableStateOf("") }
            val nextValid = next.length == 6 && next == confirmNext

            SefineCard {
                Text("Ubah passcode", style = SefineTheme.text.sectionTitle)
                Spacer(Modifier.height(10.dp))
                PinField("PIN saat ini", current, { current = it.take(6) }, state.busy)
                Spacer(Modifier.height(10.dp))
                PinField("PIN baru", next, { next = it.take(6) }, state.busy)
                Spacer(Modifier.height(10.dp))
                PinField("Konfirmasi PIN baru", confirmNext, { confirmNext = it.take(6) }, state.busy)
                state.error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(12.dp))
                SefineTextButton(
                    text = "Ubah",
                    onClick = { viewModel.change(current, next, onChanged) },
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                    enabled = current.length == 6 && nextValid && !state.busy,
                    loading = state.busy,
                )
            }

            var disablePin by remember { mutableStateOf("") }
            SefineCard {
                Text("Nonaktifkan passcode", style = SefineTheme.text.sectionTitle)
                Spacer(Modifier.height(10.dp))
                PinField("PIN saat ini", disablePin, { disablePin = it.take(6) }, state.busy)
                Spacer(Modifier.height(12.dp))
                SefineTextButton(
                    text = "Nonaktifkan",
                    onClick = { viewModel.disable(disablePin, onChanged) },
                    variant = SefineButtonVariant.Destructive,
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                    enabled = disablePin.length == 6 && !state.busy,
                    loading = state.busy,
                )
            }
        }
    }
}

/**
 * `busy` is inverted here rather than at the call site: taking an `enabled` flag
 * and passing `state.busy` into it disables the fields precisely when the app is
 * idle, which makes them impossible to focus or type into.
 */
@Composable
private fun PinField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    busy: Boolean,
) {
    SefineTextField(
        value = value,
        onValueChange = { input -> onChange(input.filter { it.isDigit() }) },
        label = label,
        // Matches the web's `PinField` verbatim: faint placeholder dots (muted
        // foreground) versus dark value dots (on-surface) is what tells an empty
        // field from a filled one.
        placeholder = "••••••",
        isPassword = true,
        keyboardType = KeyboardType.NumberPassword,
        enabled = !busy,
    )
}
