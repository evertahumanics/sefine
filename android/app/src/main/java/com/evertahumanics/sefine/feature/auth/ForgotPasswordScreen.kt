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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evertahumanics.sefine.BuildConfig
import com.evertahumanics.sefine.core.ui.component.AppBackground
import com.evertahumanics.sefine.core.ui.component.GlassVariant
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * Password recovery happens in the browser, not here.
 *
 * Supabase binds the recovery token to the client that requested it (PKCE: the
 * verifier is stored in that browser), so an emailed link can only be completed
 * in the browser that asked for it. A link sent to this phone could never be
 * exchanged in the app. The 6-digit code that would sidestep that cannot be used
 * either: showing `{{ .Token }}` needs a custom email template, which the project
 * plan does not include.
 *
 * So the app hands the whole flow to the web page, which does it in one client
 * and therefore satisfies PKCE: request the link there → open it in that same
 * browser → set the new password.
 */
@Composable
fun ForgotPasswordScreen(
    onGoToLogin: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val resetUrl = "${BuildConfig.WEB_URL.trimEnd('/')}/reset-password"

    Box(Modifier.fillMaxSize()) {
        AppBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BrandMark(size = 40.dp, fontSize = 18.sp)
            Spacer(Modifier.height(8.dp))
            BrandWordmark(tagline = "Keuangan pribadi & rumah tangga")
            Spacer(Modifier.height(24.dp))

            SefineCard(
                modifier = Modifier.fillMaxWidth().widthIn(max = 384.dp),
                variant = GlassVariant.Strong,
                contentPadding = PaddingValues(24.dp),
            ) {
                Text("Lupa kata sandi", style = SefineTheme.text.cardTitle)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Atur ulang kata sandi lewat peramban. Kami buka halaman " +
                        "pengaturan sandi, lalu ikuti langkah di sana — tautan dari " +
                        "email harus dibuka di peramban yang sama.",
                    style = SefineTheme.text.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(20.dp))

                SefineTextButton(
                    text = "Buka halaman atur ulang",
                    onClick = { uriHandler.openUri(resetUrl) },
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                )

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Setelah kata sandi diubah, kembali ke sini dan masuk " +
                        "dengan kata sandi baru.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Ingat kata sandi Anda? ",
                        style = SefineTheme.text.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Masuk",
                        style = SefineTheme.text.body.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onGoToLogin),
                    )
                }
            }
        }
    }
}
