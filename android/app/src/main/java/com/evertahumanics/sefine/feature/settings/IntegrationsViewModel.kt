package com.evertahumanics.sefine.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.evertahumanics.sefine.core.data.AiUsageRow
import com.evertahumanics.sefine.core.data.PlatformAiConfig
import com.evertahumanics.sefine.core.data.PlatformModel
import com.evertahumanics.sefine.core.data.SefineRepository
import com.evertahumanics.sefine.core.data.WhatsappLink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject

class IntegrationsViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    data class State(
        val busy: Boolean = false,
        val error: String? = null,
        val info: String? = null,
        val link: WhatsappLink? = null,
        // WhatsApp verification
        val phone: String = "",
        val code: String = "",
        val issuedCode: String? = null,
        // AI config
        val aiConfig: PlatformAiConfig? = null,
        val provider: String = "anthropic",
        val apiKey: String = "",
        val baseUrl: String = "",
        val model: String = "",
        val models: List<PlatformModel> = emptyList(),
        val newModelId: String = "",
        val newModelLabel: String = "",
        // usage
        val usage: List<AiUsageRow> = emptyList(),
        val usageLoading: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun onPhoneChange(v: String) = _state.update { it.copy(phone = v) }
    fun onCodeChange(v: String) = _state.update { it.copy(code = v.filter { c -> c.isDigit() }.take(6)) }
    fun onProviderChange(v: String) = _state.update { it.copy(provider = v) }
    fun onApiKeyChange(v: String) = _state.update { it.copy(apiKey = v) }
    fun onBaseUrlChange(v: String) = _state.update { it.copy(baseUrl = v) }
    fun onModelChange(v: String) = _state.update { it.copy(model = v) }
    fun onNewModelIdChange(v: String) = _state.update { it.copy(newModelId = v) }
    fun onNewModelLabelChange(v: String) = _state.update { it.copy(newModelLabel = v) }

    fun load(isSuperAdmin: Boolean) {
        viewModelScope.launch {
            runCatching { repo.loadWhatsappLink() }
                .onSuccess { link ->
                    _state.update { it.copy(link = link, phone = link?.phoneNumber.orEmpty()) }
                }
            if (isSuperAdmin) {
                runCatching { repo.loadPlatformAiConfig() }
                    .onSuccess { cfg ->
                        _state.update {
                            it.copy(
                                aiConfig = cfg,
                                provider = cfg?.provider ?: "anthropic",
                                baseUrl = cfg?.baseUrl.orEmpty(),
                                model = cfg?.model.orEmpty(),
                            )
                        }
                    }
                runCatching { repo.loadPlatformModels() }
                    .onSuccess { list -> _state.update { it.copy(models = list) } }
            }
        }
    }

    fun requestCode() {
        val phone = _state.value.phone.trim()
        if (phone.isBlank()) return
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { repo.requestWaVerification(phone) }
                .onSuccess { code ->
                    _state.update {
                        it.copy(
                            busy = false,
                            issuedCode = code,
                            info = "Kode verifikasi dibuat.",
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = msg(e)) } }
        }
    }

    fun verify() {
        val s = _state.value
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.verifyWa(s.phone.trim(), s.code) }
                .onSuccess { ok ->
                    if (ok) {
                        runCatching { repo.loadWhatsappLink() }
                            .onSuccess { link ->
                                _state.update {
                                    it.copy(busy = false, link = link, info = "Nomor terverifikasi.")
                                }
                            }
                    } else {
                        _state.update { it.copy(busy = false, error = "Kode tidak valid atau kedaluwarsa.") }
                    }
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = msg(e)) } }
        }
    }

    fun saveAiConfig() {
        val s = _state.value
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching {
                repo.setPlatformAiConfig(
                    provider = s.provider,
                    // Blank keeps the stored secret — the RPC treats null as "no change".
                    apiKey = s.apiKey.takeIf { it.isNotBlank() },
                    baseUrl = s.baseUrl.takeIf { it.isNotBlank() },
                    model = s.model.takeIf { it.isNotBlank() },
                )
            }
                .onSuccess {
                    _state.update { it.copy(busy = false, apiKey = "", info = "Konfigurasi disimpan.") }
                    load(isSuperAdmin = true)
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = msg(e)) } }
        }
    }

    fun addModel() {
        val s = _state.value
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching {
                repo.upsertPlatformModel(
                    provider = s.provider,
                    modelId = s.newModelId.trim(),
                    label = s.newModelLabel.trim().takeIf { it.isNotBlank() },
                )
            }
                .onSuccess {
                    _state.update { it.copy(busy = false, newModelId = "", newModelLabel = "") }
                    runCatching { repo.loadPlatformModels() }
                        .onSuccess { list -> _state.update { it.copy(models = list) } }
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = msg(e)) } }
        }
    }

    fun deleteModel(id: String) {
        viewModelScope.launch {
            runCatching { repo.deletePlatformModel(id) }
                .onSuccess {
                    runCatching { repo.loadPlatformModels() }
                        .onSuccess { list -> _state.update { it.copy(models = list) } }
                }
                .onFailure { e -> _state.update { it.copy(error = msg(e)) } }
        }
    }

    fun loadUsage() {
        _state.update { it.copy(usageLoading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.loadAiUsage() }
                .onSuccess { rows -> _state.update { it.copy(usageLoading = false, usage = rows) } }
                .onFailure { e -> _state.update { it.copy(usageLoading = false, error = msg(e)) } }
        }
    }

    private fun msg(e: Throwable): String =
        e.message?.takeIf { it.isNotBlank() && it.length < 200 } ?: "Terjadi kesalahan. Coba lagi."
}
