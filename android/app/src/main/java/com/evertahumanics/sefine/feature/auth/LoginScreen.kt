package com.evertahumanics.sefine.feature.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.ui.component.AppBackground
import com.evertahumanics.sefine.core.ui.component.GlassVariant
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * Email/password sign-in, mirroring the web's `/login`. Google sign-in is out of
 * scope for this release (and the provider is not enabled in Supabase), so there
 * is no Google button here.
 */
@Composable
fun LoginScreen(
    onSignedIn: () -> Unit,
    onGoToRegister: () -> Unit,
    onGoToForgotPassword: () -> Unit,
    viewModel: AuthViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()

    Box(Modifier.fillMaxSize()) {
        AppBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // The web's (auth) layout: mark + wordmark + tagline, 24dp below.
            BrandMark(size = 40.dp, fontSize = 18.sp)
            Spacer(Modifier.height(8.dp))
            BrandWordmark(tagline = "Keuangan pribadi & rumah tangga")
            Spacer(Modifier.height(24.dp))

            SefineCard(
                modifier = Modifier.fillMaxWidth().widthIn(max = 384.dp),
                variant = GlassVariant.Strong,
                contentPadding = PaddingValues(24.dp),
            ) {
                Text("Masuk", style = SefineTheme.text.cardTitle)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Selamat datang kembali. Lanjutkan mencatat keuangan Anda.",
                    style = SefineTheme.text.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(20.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SefineTextField(
                        value = state.email,
                        onValueChange = viewModel::onEmailChange,
                        label = "Email",
                        placeholder = "kamu@email.com",
                        enabled = !state.loading,
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    )
                    SefineTextField(
                        value = state.password,
                        onValueChange = viewModel::onPasswordChange,
                        label = "Kata sandi",
                        placeholder = "••••••••",
                        enabled = !state.loading,
                        isPassword = true,
                        imeAction = ImeAction.Done,
                    )
                }

                state.error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = it,
                        style = SefineTheme.text.caption,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                state.info?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = it,
                        style = SefineTheme.text.caption,
                        color = SefineTheme.colors.income,
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Lupa kata sandi?",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(
                        enabled = !state.loading,
                        onClick = onGoToForgotPassword,
                    ),
                )

                Spacer(Modifier.height(12.dp))

                SefineTextButton(
                    text = "Masuk",
                    onClick = { viewModel.signIn(onSignedIn) },
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                    enabled = state.canSubmitLogin,
                    loading = state.loading,
                )

                Spacer(Modifier.height(20.dp))

                // The web renders this inside the card (`mt-5 text-center`).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Belum punya akun? ",
                        style = SefineTheme.text.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Daftar",
                        style = SefineTheme.text.body.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(
                            enabled = !state.loading,
                            onClick = onGoToRegister,
                        ),
                    )
                }
            }
        }
    }
}
