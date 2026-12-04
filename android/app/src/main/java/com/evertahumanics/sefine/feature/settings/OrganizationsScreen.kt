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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.data.MembershipRow
import com.evertahumanics.sefine.core.rbac.Role
import com.evertahumanics.sefine.core.rbac.roleLabel
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineConfirmDialog
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SettingsScaffold
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.feature.shell.OrgAvatar

/**
 * Screen for the web's `/settings/organizations`.
 *
 * Delete is owner-only and blocked while the org is the only one or is active —
 * the server enforces both, but disabling the control explains why up front.
 */
@Composable
fun OrganizationsScreen(
    memberships: List<MembershipRow>,
    activeOrgId: String?,
    onBack: () -> Unit,
    onSetActive: (String) -> Unit,
    onDeleteOrg: (String) -> Unit,
    onLeaveOrg: (String) -> Unit,
) {
    var deleteTarget by remember { mutableStateOf<MembershipRow?>(null) }
    var leaveTarget by remember { mutableStateOf<MembershipRow?>(null) }

    val onlyOne = memberships.size <= 1

    SettingsScaffold(title = "Kelola organisasi", onBack = onBack) {
        Text(
            text = "${memberships.size} organisasi · hapus/keluar hanya bila ada lebih dari satu.",
            style = SefineTheme.text.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (onlyOne) {
            SefineCard {
                Text(
                    text = "Anda hanya punya satu organisasi. Buat atau gabung organisasi lain " +
                        "lebih dulu sebelum bisa menghapusnya.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            memberships.forEach { m ->
                val isActive = m.organizationId == activeOrgId
                val isOwner = Role.from(m.role) == Role.Owner
                // The active org cannot be removed — switch away first.
                val canRemove = !onlyOne && !isActive

                SefineCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OrgAvatar(name = m.organization?.name ?: "Sefine", size = 36.dp)
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = m.organization?.name ?: "-",
                                    style = SefineTheme.text.sectionTitle,
                                )
                                if (isActive) {
                                    Badge("Aktif", MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(
                                text = roleLabel(m.role),
                                style = SefineTheme.text.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isActive) {
                            SefineTextButton(
                                text = "Aktifkan",
                                onClick = { onSetActive(m.organizationId) },
                                variant = SefineButtonVariant.Outline,
                                size = SefineButtonSize.Md,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (isOwner) {
                            ActionIcon(
                                icon = Icons.Filled.Delete,
                                description = "Hapus organisasi",
                                enabled = canRemove,
                                onClick = { deleteTarget = m },
                            )
                        } else {
                            ActionIcon(
                                icon = Icons.Filled.ExitToApp,
                                description = "Keluar",
                                enabled = canRemove,
                                onClick = { leaveTarget = m },
                            )
                        }
                    }

                    if (isActive && !onlyOne) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Beralih ke organisasi lain sebelum menghapus/keluar.",
                            style = SefineTheme.text.tinyLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    deleteTarget?.let { m ->
        SefineConfirmDialog(
            title = "Hapus \"${m.organization?.name}\"?",
            message = "Semua data — transaksi, rekening, tagihan, cicilan, anggota — " +
                "dihapus permanen dan tidak dapat dikembalikan.",
            confirmLabel = "Hapus permanen",
            onConfirm = { onDeleteOrg(m.organizationId) },
            onDismiss = { deleteTarget = null },
        )
    }

    leaveTarget?.let { m ->
        SefineConfirmDialog(
            title = "Keluar dari \"${m.organization?.name}\"?",
            message = "Anda tidak akan bisa mengakses data organisasi ini lagi. " +
                "Minta kode undangan dari owner jika ingin kembali nanti.",
            confirmLabel = "Keluar",
            onConfirm = { onLeaveOrg(m.organizationId) },
            onDismiss = { leaveTarget = null },
        )
    }
}

@Composable
internal fun Badge(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .clip(SefineShapes.pill)
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text = text, style = SefineTheme.text.tinyLabel, color = color)
    }
}

@Composable
internal fun ActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tintOverride: androidx.compose.ui.graphics.Color? = null,
) {
    val tint = tintOverride ?: MaterialTheme.colorScheme.error
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(SefineShapes.control)
            .background(
                if (enabled) MaterialTheme.colorScheme.surfaceVariant
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) tint else tint.copy(alpha = 0.4f),
            modifier = Modifier.size(16.dp),
        )
    }
}
