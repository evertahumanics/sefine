package com.evertahumanics.sefine.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.ui.component.AppBackground
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * Org onboarding, mirroring the web's `/welcome`: create a new organisation or
 * join an existing one with an invite code.
 *
 * This gate is mandatory — every finance row is scoped by `organization_id`, so
 * a signed-in user without an active org has nothing to show.
 */
@Composable
fun WelcomeScreen(
    onReady: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: AuthViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    var creatingNew by remember { mutableStateOf(true) }

    Box(Modifier.fillMaxSize()) {
        AppBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.height(40.dp))
            BrandMark(size = 40.dp, cornerRadius = 14.4.dp, fontSize = 18.sp)
            Spacer(Modifier.height(12.dp))
            BrandWordmark(tagline = "Kelola keuangan bersama")
            Spacer(Modifier.height(24.dp))

            SefineCard(modifier = Modifier.fillMaxWidth().widthIn(max = 384.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Segmented switch — the web's two tabs.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SefineTextButton(
                            text = "Buat baru",
                            onClick = { creatingNew = true },
                            variant = if (creatingNew) {
                                SefineButtonVariant.Default
                            } else {
                                SefineButtonVariant.Outline
                            },
                            modifier = Modifier.weight(1f),
                        )
                        SefineTextButton(
                            text = "Gabung",
                            onClick = { creatingNew = false },
                            variant = if (!creatingNew) {
                                SefineButtonVariant.Default
                            } else {
                                SefineButtonVariant.Outline
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (creatingNew) {
                        Text(
                            text = "Buat organisasi baru untuk mulai mencatat keuangan.",
                            style = SefineTheme.text.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SefineTextField(
                            value = state.orgName,
                            onValueChange = viewModel::onOrgNameChange,
                            label = "Nama organisasi",
                            placeholder = "Contoh: Keluarga Everta",
                            enabled = !state.loading,
                            imeAction = ImeAction.Done,
                        )
                        Text(
                            text = "Mata uang bawaan: IDR",
                            style = SefineTheme.text.tinyLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SefineTextButton(
                            text = "Buat organisasi",
                            onClick = { viewModel.createOrganization(onReady) },
                            size = SefineButtonSize.Form,
                            fullWidth = true,
                            enabled = state.canCreateOrg,
                            loading = state.loading,
                        )
                    } else {
                        Text(
                            text = "Masukkan kode undangan dari anggota organisasi.",
                            style = SefineTheme.text.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SefineTextField(
                            value = state.inviteCode,
                            onValueChange = viewModel::onInviteCodeChange,
                            label = "Kode undangan",
                            placeholder = "8 karakter",
                            enabled = !state.loading,
                            imeAction = ImeAction.Done,
                        )
                        SefineTextButton(
                            text = "Gabung organisasi",
                            onClick = { viewModel.joinOrganization(onReady) },
                            size = SefineButtonSize.Form,
                            fullWidth = true,
                            enabled = state.canJoinOrg,
                            loading = state.loading,
                        )
                    }

                    state.error?.let {
                        Text(
                            text = it,
                            style = SefineTheme.text.caption,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            SefineTextButton(
                text = "Keluar",
                onClick = onSignOut,
                variant = SefineButtonVariant.Ghost,
                enabled = !state.loading,
            )
        }
    }
}
