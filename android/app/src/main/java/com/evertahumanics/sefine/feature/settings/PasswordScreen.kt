package com.evertahumanics.sefine.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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

/** Mutates the account password; see [SefineRepository.changePassword]. */
class PasswordViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    data class State(
        val busy: Boolean = false,
        val error: String? = null,
        val info: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun change(next: String, onDone: () -> Unit) {
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.changePassword(next) }
                .onSuccess {
                    _state.update { it.copy(busy = false, info = "Kata sandi diperbarui") }
                    onDone()
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = msg(e)) } }
        }
    }

    private fun msg(e: Throwable): String =
        e.message?.takeIf { it.isNotBlank() && it.length < 200 } ?: "Terjadi kesalahan. Coba lagi."
}

/** Screen for the web's `/settings/password` — change the account password. */
@Composable
fun PasswordScreen(
    onBack: () -> Unit,
    viewModel: PasswordViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val mismatch = confirm.isNotEmpty() && next != confirm
    val valid = next.length >= 6 && next == confirm

    SettingsScaffold(title = "Kata sandi", onBack = onBack) {
        Text(
            text = "Lupa kata sandi dan tidak bisa masuk? Gunakan \"Lupa kata sandi\" " +
                "di halaman masuk.",
            style = SefineTheme.text.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SefineCard {
            Text("Ubah kata sandi", style = SefineTheme.text.sectionTitle)
            Spacer(Modifier.height(10.dp))
            SefineTextField(
                value = next,
                onValueChange = { next = it },
                label = "Kata sandi baru",
                placeholder = "Minimal 6 karakter",
                isPassword = true,
                enabled = !state.busy,
            )
            Spacer(Modifier.height(10.dp))
            SefineTextField(
                value = confirm,
                onValueChange = { confirm = it },
                label = "Konfirmasi kata sandi baru",
                isPassword = true,
                enabled = !state.busy,
            )
            if (mismatch) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Konfirmasi kata sandi tidak cocok.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            state.error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.error)
            }
            state.info?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = SefineTheme.text.caption, color = SefineTheme.colors.income)
            }
            Spacer(Modifier.height(12.dp))
            SefineTextButton(
                text = "Simpan kata sandi baru",
                onClick = {
                    viewModel.change(next) {
                        next = ""
                        confirm = ""
                    }
                },
                size = SefineButtonSize.Form,
                fullWidth = true,
                enabled = valid && !state.busy,
                loading = state.busy,
            )
        }
    }
}
