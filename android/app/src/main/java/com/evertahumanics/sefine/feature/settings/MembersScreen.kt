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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.data.OrgMember
import com.evertahumanics.sefine.core.rbac.Role
import com.evertahumanics.sefine.core.rbac.label
import com.evertahumanics.sefine.core.rbac.roleLabel
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineConfirmDialog
import com.evertahumanics.sefine.core.ui.component.SefineErrorState
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.component.SettingsScaffold
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * Screen for the web's `/settings/members`.
 *
 * Gating mirrors the server RPCs: regenerating the invite, adding and removing
 * members need owner/admin; changing a role needs owner; nobody may change or
 * remove themselves.
 */
@Composable
fun MembersScreen(
    orgId: String,
    role: String?,
    userId: String,
    inviteCode: String?,
    onBack: () -> Unit,
    onLeaveOrg: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.members.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var email by remember { mutableStateOf("") }
    var removeTarget by remember { mutableStateOf<OrgMember?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }

    val canManage = Role.from(role)?.let { it == Role.Owner || it == Role.Admin } == true
    val canChangeRole = Role.from(role) == Role.Owner

    LaunchedEffect(orgId) { viewModel.loadMembers(orgId) }

    SettingsScaffold(title = "Anggota & Peran", onBack = onBack) {
        // ---- invite code ----
        SefineCard {
            Text("Kode undangan", style = SefineTheme.text.sectionTitle)
            Text(
                text = "Bagikan kode ini agar orang bisa bergabung ke organisasi.",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = inviteCode ?: "-",
                    style = SefineTheme.text.value.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f),
                )
                ActionIcon(
                    icon = Icons.Filled.ContentCopy,
                    description = "Salin kode",
                    enabled = inviteCode != null,
                    onClick = { inviteCode?.let { clipboard.setText(AnnotatedString(it)) } },
                    tintOverride = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (canManage) {
                    ActionIcon(
                        icon = Icons.Filled.Refresh,
                        description = "Buat kode baru",
                        enabled = !state.busy,
                        onClick = { viewModel.regenerateInvite(orgId) },
                        tintOverride = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ---- add member ----
        if (canManage) {
            SefineCard {
                Text("Tambah anggota lewat email", style = SefineTheme.text.sectionTitle)
                Text(
                    text = "Untuk pengguna yang sudah terdaftar. Jika belum, bagikan kode " +
                        "undangan agar mereka mendaftar dulu.",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                SefineTextField(
                    value = email,
                    onValueChange = { email = it },
                    placeholder = "email@contoh.com",
                    enabled = !state.busy,
                )
                Spacer(Modifier.height(10.dp))
                SefineTextButton(
                    text = "Tambah",
                    onClick = {
                        viewModel.addMember(orgId, email.trim()) {
                            email = ""
                            viewModel.loadMembers(orgId)
                        }
                    },
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                    enabled = email.isNotBlank() && !state.busy,
                    loading = state.busy,
                )
            }
        }

        state.error?.let {
            SefineErrorState(message = it, onRetry = { viewModel.loadMembers(orgId) })
        }

        // ---- member list ----
        if (state.loading) {
            SefineCard { Text("Memuat…", style = SefineTheme.text.caption) }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.members.forEach { member ->
                    val isSelf = member.userId == userId
                    MemberRow(
                        member = member,
                        isSelf = isSelf,
                        canChangeRole = canChangeRole && !isSelf,
                        canRemove = canManage && !isSelf,
                        busy = state.busy,
                        onRoleChange = { newRole ->
                            viewModel.updateRole(member.id, newRole) {
                                viewModel.loadMembers(orgId)
                            }
                        },
                        onRemove = { removeTarget = member },
                    )
                }
            }
        }

        SefineTextButton(
            text = "Keluar dari organisasi",
            onClick = { confirmLeave = true },
            variant = SefineButtonVariant.Destructive,
            size = SefineButtonSize.Form,
            fullWidth = true,
        )
    }

    removeTarget?.let { member ->
        SefineConfirmDialog(
            title = "Keluarkan anggota?",
            message = "Anggota tidak akan lagi bisa mengakses organisasi ini.",
            confirmLabel = "Keluarkan",
            onConfirm = {
                viewModel.removeMember(member.id) { viewModel.loadMembers(orgId) }
            },
            onDismiss = { removeTarget = null },
        )
    }

    if (confirmLeave) {
        SefineConfirmDialog(
            title = "Keluar dari organisasi?",
            message = "Anda tidak akan bisa mengakses data organisasi ini lagi.",
            confirmLabel = "Keluar",
            onConfirm = onLeaveOrg,
            onDismiss = { confirmLeave = false },
        )
    }
}

@Composable
private fun MemberRow(
    member: OrgMember,
    isSelf: Boolean,
    canChangeRole: Boolean,
    canRemove: Boolean,
    busy: Boolean,
    onRoleChange: (String) -> Unit,
    onRemove: () -> Unit,
) {
    var roleMenu by remember { mutableStateOf(false) }
    val currentRole = Role.from(member.role)

    SefineCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = (member.fullName ?: member.email ?: "Pengguna") +
                        if (isSelf) " (Anda)" else "",
                    style = SefineTheme.text.sectionTitle,
                )
                Text(
                    text = member.email ?: member.userId,
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (canChangeRole) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(SefineShapes.control)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(enabled = !busy) { roleMenu = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = roleLabel(member.role),
                            style = SefineTheme.text.caption,
                        )
                    }
                    DropdownMenu(expanded = roleMenu, onDismissRequest = { roleMenu = false }) {
                        Role.entries.forEach { r ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(r.label, style = SefineTheme.text.body)
                                        if (r == currentRole) {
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
                                    onRoleChange(r.wire)
                                    roleMenu = false
                                },
                            )
                        }
                    }
                }
            } else {
                Badge(
                    text = roleLabel(member.role),
                    color = if (currentRole == Role.Owner) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            if (canRemove) {
                Spacer(Modifier.size(8.dp))
                ActionIcon(
                    icon = Icons.Filled.RemoveCircleOutline,
                    description = "Keluarkan",
                    enabled = !busy,
                    onClick = onRemove,
                )
            }
        }
    }
}
