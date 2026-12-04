package com.evertahumanics.sefine.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineConfirmDialog
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.component.SettingsScaffold
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * Screen for the web's `/settings/integrations`.
 *
 * Provider configuration is super-admin only. Secrets are never read back — the
 * server returns `has_*` booleans instead — so an empty key field means "keep
 * the stored value", which is what the RPC does when the parameter is omitted.
 */
@Composable
fun IntegrationsScreen(
    isSuperAdmin: Boolean,
    webhookUrl: String,
    onBack: () -> Unit,
    viewModel: IntegrationsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(isSuperAdmin) { viewModel.load(isSuperAdmin) }

    SettingsScaffold(title = "Integrasi", onBack = onBack) {
        // ---- WhatsApp assistant ----
        SefineCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Asisten WhatsApp", style = SefineTheme.text.sectionTitle, modifier = Modifier.weight(1f))
                if (state.link?.isVerified == true) {
                    Badge("Terhubung", SefineTheme.colors.income)
                }
            }

            if (state.link?.isVerified == true) {
                Text(
                    text = "Nomor ${state.link?.phoneNumber} terhubung. Kirim pesan ke nomor " +
                        "WhatsApp Bisnis untuk mencatat transaksi lewat AI.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "Hubungkan nomor WhatsApp Anda agar bisa chat dengan asisten AI.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                SefineTextField(
                    value = state.phone,
                    onValueChange = viewModel::onPhoneChange,
                    placeholder = "cth. 0812xxxx / +62...",
                    keyboardType = KeyboardType.Phone,
                    enabled = !state.busy,
                )
                Spacer(Modifier.height(8.dp))
                SefineTextButton(
                    text = "Kirim kode",
                    onClick = { viewModel.requestCode() },
                    variant = SefineButtonVariant.Outline,
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                    enabled = state.phone.isNotBlank() && !state.busy,
                    loading = state.busy,
                )
                state.issuedCode?.let { code ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Kode dikirim. Untuk pengujian tanpa WA: $code",
                        style = SefineTheme.text.caption,
                        color = SefineTheme.colors.warning,
                    )
                }
                if (state.issuedCode != null) {
                    Spacer(Modifier.height(8.dp))
                    SefineTextField(
                        value = state.code,
                        onValueChange = viewModel::onCodeChange,
                        placeholder = "Kode 6 digit",
                        keyboardType = KeyboardType.Number,
                        enabled = !state.busy,
                    )
                    Spacer(Modifier.height(8.dp))
                    SefineTextButton(
                        text = "Verifikasi",
                        onClick = { viewModel.verify() },
                        size = SefineButtonSize.Form,
                        fullWidth = true,
                        enabled = state.code.length == 6 && !state.busy,
                        loading = state.busy,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Webhook URL:", style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = webhookUrl,
                style = SefineTheme.text.tinyLabel,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        state.error?.let {
            Text(it, style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.error)
        }
        state.info?.let {
            Text(it, style = SefineTheme.text.caption, color = SefineTheme.colors.income)
        }

        // ---- platform AI model list (super admin) ----
        if (isSuperAdmin) {
            SefineCard {
                Text("Provider AI (platform)", style = SefineTheme.text.sectionTitle)
                Text(
                    text = "Kunci API disimpan terenkripsi, dipakai semua organisasi " +
                        "(WA + chat), dan tidak pernah dikirim ke browser.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                ProviderPicker(
                    value = state.provider,
                    busy = state.busy,
                    onChange = viewModel::onProviderChange,
                )
                Spacer(Modifier.height(8.dp))
                SefineTextField(
                    value = state.apiKey,
                    onValueChange = viewModel::onApiKeyChange,
                    label = "API Key",
                    placeholder = "sk-... / sb-...",
                    isPassword = true,
                    enabled = !state.busy,
                )
                if (state.aiConfig?.hasApiKey == true) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Kunci API tersimpan. Kosongkan jika tidak diubah.",
                        style = SefineTheme.text.tinyLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                SefineTextField(
                    value = state.baseUrl,
                    onValueChange = viewModel::onBaseUrlChange,
                    label = "Base URL (opsional)",
                    placeholder = "https://…/v1",
                    enabled = !state.busy,
                )
                Spacer(Modifier.height(8.dp))
                SefineTextField(
                    value = state.model,
                    onValueChange = viewModel::onModelChange,
                    label = "Model (opsional)",
                    placeholder = "claude-sonnet-5",
                    enabled = !state.busy,
                )
                Spacer(Modifier.height(10.dp))
                SefineTextButton(
                    text = "Simpan konfigurasi",
                    onClick = { viewModel.saveAiConfig() },
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                    enabled = !state.busy,
                    loading = state.busy,
                )
            }

            // ---- extra models ----
            SefineCard {
                Text("Model tersedia (${state.models.size})", style = SefineTheme.text.sectionTitle)
                Spacer(Modifier.height(8.dp))
                state.models.forEach { model ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(model.label ?: model.modelId, style = SefineTheme.text.body)
                            Text(
                                text = "${model.provider} · ${model.modelId}",
                                style = SefineTheme.text.tinyLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(SefineShapes.control)
                                .clickable(enabled = !state.busy) {
                                    viewModel.deleteModel(model.id)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Hapus model",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                SefineTextField(
                    value = state.newModelId,
                    onValueChange = viewModel::onNewModelIdChange,
                    placeholder = "model-id",
                    enabled = !state.busy,
                )
                Spacer(Modifier.height(8.dp))
                SefineTextField(
                    value = state.newModelLabel,
                    onValueChange = viewModel::onNewModelLabelChange,
                    placeholder = "label",
                    enabled = !state.busy,
                )
                Spacer(Modifier.height(8.dp))
                SefineTextButton(
                    text = "Tambah",
                    onClick = { viewModel.addModel() },
                    variant = SefineButtonVariant.Outline,
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                    enabled = state.newModelId.isNotBlank() && !state.busy,
                )
            }
        } else {
            SefineCard(variant = com.evertahumanics.sefine.core.ui.component.GlassVariant.Subtle) {
                Text(
                    text = "AI dikonfigurasi oleh admin platform.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Explicit provider selector, mirroring the web's `Picker`. It must not be
 * inferred from the base URL: OpenAI's default endpoint is blank, so
 * "openai + default URL" would collapse back to anthropic.
 */
@Composable
private fun ProviderPicker(
    value: String,
    busy: Boolean,
    onChange: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val label = PROVIDERS.firstOrNull { it.first == value }?.second ?: value

    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "Provider",
            style = SefineTheme.text.sectionTitle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SefineShapes.control)
                    .clickable(enabled = !busy) { open = true }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = SefineTheme.text.body, modifier = Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                PROVIDERS.forEach { (id, name) ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(name, style = SefineTheme.text.body)
                                if (id == value) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        },
                        onClick = {
                            onChange(id)
                            open = false
                        },
                    )
                }
            }
        }
    }
}

private val PROVIDERS = listOf(
    "anthropic" to "Anthropic (Claude)",
    "openai" to "OpenAI / kompatibel (9router dll.)",
)

/** Screen for the web's `/settings/credits` (super admin only). */
@Composable
fun CreditsScreen(
    onBack: () -> Unit,
    viewModel: IntegrationsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.loadUsage() }

    SettingsScaffold(title = "Penggunaan kredit AI", onBack = onBack) {
        val total = state.usage.sumOf { it.totalCredits }
        val calls = state.usage.sumOf { it.calls }

        SefineCard {
            Text(
                text = "Total kredit (1 credit ≈ 1000 token)",
                style = SefineTheme.text.tinyLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = String.format(java.util.Locale("id", "ID"), "%.1f", total),
                style = SefineTheme.text.hero,
            )
            Text(
                text = "$calls panggilan · ${state.usage.size} pengguna",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.error?.let {
            Text(it, style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.error)
        }

        if (!state.usageLoading && state.usage.isEmpty()) {
            SefineCard {
                Text(
                    text = "Belum ada penggunaan AI.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SefineCard {
            Text("Per pengguna", style = SefineTheme.text.sectionTitle)
            Spacer(Modifier.height(8.dp))
            state.usage.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(row.email ?: row.userId, style = SefineTheme.text.body, maxLines = 1)
                        Text(
                            text = "${row.calls} panggilan · in ${row.totalInput} / out ${row.totalOutput} token",
                            style = SefineTheme.text.tinyLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = String.format(java.util.Locale("id", "ID"), "%.1f", row.totalCredits),
                        style = SefineTheme.text.amount,
                    )
                }
            }
        }
    }
}
