package com.evertahumanics.sefine.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.rbac.roleLabel
import com.evertahumanics.sefine.core.ui.component.GlassVariant
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineConfirmDialog
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SettingsMenuRow
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.core.ui.theme.ThemeMode
import com.evertahumanics.sefine.core.ui.theme.ThemePreference
import com.evertahumanics.sefine.feature.shell.OrgAvatar
import com.evertahumanics.sefine.navigation.SessionViewModel

/**
 * The "Saya" screen — the web's settings hub, which is a menu of sub-screens
 * rather than a page of controls. Tampilan and Privasi stay inline because they
 * need no server round trip.
 */
@Composable
fun SettingsScreen(
    sessionViewModel: SessionViewModel,
    themePreference: ThemePreference,
    darkTheme: Boolean,
    onOpenAccounts: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onOpenOrganizations: () -> Unit = {},
    onOpenMembers: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenPassword: () -> Unit = {},
    onOpenIntegrations: () -> Unit = {},
    onOpenCredits: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
) {
    var confirmSignOut by remember { mutableStateOf(false) }
    val session = sessionViewModel.session

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Pengaturan",
            style = SefineTheme.text.pageTitle,
            modifier = Modifier.padding(vertical = 8.dp),
        )

        // ---- active organisation ----
        SefineCard {
            Text(
                text = "Organisasi aktif",
                style = SefineTheme.text.tinyLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OrgAvatar(name = session?.orgName ?: "Sefine", size = 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = session?.orgName ?: "Sefine",
                        style = SefineTheme.text.sectionTitle,
                    )
                    Text(
                        text = buildString {
                            append("Peran Anda: ")
                            append(roleLabel(session?.role))
                            session?.email?.let {
                                append(" · ")
                                append(it)
                            }
                            if (session?.isSuperAdmin == true) append(" · Super admin")
                        },
                        style = SefineTheme.text.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ---- menu ----
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Super admins get the platform-only entry, exactly as on the web.
            if (session?.isSuperAdmin == true) {
                SettingsMenuRow(
                    icon = Icons.Filled.Paid,
                    label = "Penggunaan kredit AI",
                    description = "Token/credit per pengguna (admin platform)",
                    onClick = onOpenCredits,
                )
            }
            SettingsMenuRow(
                icon = Icons.Filled.Apartment,
                label = "Organisasi",
                description = "Kelola, hapus, atau keluar organisasi",
                onClick = onOpenOrganizations,
            )
            SettingsMenuRow(
                icon = Icons.Filled.People,
                label = "Anggota & peran",
                description = "Kelola siapa bisa akses organisasi",
                onClick = onOpenMembers,
            )
            SettingsMenuRow(
                icon = Icons.Filled.Tag,
                label = "Kategori",
                description = "Atur kategori pemasukan & pengeluaran",
                onClick = onOpenCategories,
            )
            SettingsMenuRow(
                icon = Icons.Filled.Wallet,
                label = "Rekening",
                description = "Kas, bank, e-wallet",
                onClick = onOpenAccounts,
            )
            SettingsMenuRow(
                icon = Icons.Filled.SmartToy,
                label = "WhatsApp & AI",
                description = "Asisten chat & provider AI",
                onClick = onOpenIntegrations,
            )
            SettingsMenuRow(
                icon = Icons.Filled.Lock,
                label = "Keamanan",
                description = "Passcode untuk membuka app",
                onClick = onOpenSecurity,
            )
            SettingsMenuRow(
                icon = Icons.Filled.Key,
                label = "Kata sandi",
                description = "Ubah kata sandi akun",
                onClick = onOpenPassword,
            )
            SettingsMenuRow(
                icon = Icons.Filled.Palette,
                label = "Tampilan",
                description = "Tema terang/gelap",
                onClick = onOpenAppearance,
            )
        }

        Text(
            text = "Tagihan, Pinjaman, Cicilan, Anggaran & Target ada di menu Keuangan " +
                "di bilah bawah.",
            style = SefineTheme.text.tinyLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        // ---- privacy ----
        SefineCard {
            Column {
                Text("Privasi", style = SefineTheme.text.sectionTitle)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SefineShapes.control)
                        .clickable { themePreference.updateHideAmounts(!themePreference.hideAmounts) }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Sembunyikan nominal", style = SefineTheme.text.body)
                        Text(
                            text = "Tampilkan saldo sebagai •••••• di Beranda.",
                            style = SefineTheme.text.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(SefineShapes.pill)
                            .background(
                                if (themePreference.hideAmounts) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            ),
                    )
                }
            }
        }

        SefineTextButton(
            text = "Keluar",
            onClick = { confirmSignOut = true },
            variant = SefineButtonVariant.Destructive,
            size = SefineButtonSize.Form,
            fullWidth = true,
        )
    }

    if (confirmSignOut) {
        SefineConfirmDialog(
            title = "Keluar dari akun?",
            message = "Anda perlu masuk lagi untuk mengakses data.",
            confirmLabel = "Keluar",
            onConfirm = { sessionViewModel.signOut() },
            onDismiss = { confirmSignOut = false },
        )
    }
}
