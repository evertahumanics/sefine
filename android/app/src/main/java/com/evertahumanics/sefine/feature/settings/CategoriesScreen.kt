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
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.data.AccountRef
import com.evertahumanics.sefine.core.data.Category
import com.evertahumanics.sefine.core.rbac.Action
import com.evertahumanics.sefine.core.rbac.can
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

/** Screen for the web's `/settings/categories`. */
@Composable
fun CategoriesScreen(
    orgId: String,
    role: String?,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.categories.collectAsStateWithLifecycle()
    var newName by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf("expense") }
    var deleteTarget by remember { mutableStateOf<Category?>(null) }

    val canManage = can(role, Action.CategoryManage)

    LaunchedEffect(orgId) { viewModel.loadCategories(orgId) }

    SettingsScaffold(title = "Kategori", onBack = onBack) {
        if (canManage) {
            Text(
                text = "Akun default dipakai otomatis saat mencatat",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ---- add ----
        if (canManage) {
            SefineCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("expense" to "Pengeluaran", "income" to "Pemasukan")
                        .forEach { (value, label) ->
                            SefineTextButton(
                                text = label,
                                onClick = { newType = value },
                                variant = if (newType == value) {
                                    SefineButtonVariant.Default
                                } else {
                                    SefineButtonVariant.Outline
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                }
                Spacer(Modifier.height(10.dp))
                SefineTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = "Nama kategori",
                    enabled = !state.saving,
                )
                Spacer(Modifier.height(10.dp))
                SefineTextButton(
                    text = "Tambah",
                    onClick = {
                        val name = newName.trim()
                        if (name.isBlank()) return@SefineTextButton
                        viewModel.createCategory(orgId, name, newType) {
                            newName = ""
                            viewModel.loadCategories(orgId)
                        }
                    },
                    size = SefineButtonSize.Form,
                    fullWidth = true,
                    enabled = newName.isNotBlank() && !state.saving,
                    loading = state.saving,
                )
            }
        }

        state.error?.let {
            SefineErrorState(message = it, onRetry = { viewModel.loadCategories(orgId) })
        }

        if (state.loading) {
            SefineCard { Text("Memuat…", style = SefineTheme.text.caption) }
        } else {
            // `transfer` categories exist in the enum but are never shown, matching
            // the web which renders only the two sections below.
            CategorySection(
                title = "Pengeluaran",
                icon = Icons.Filled.TrendingDown,
                categories = state.categories.filter { it.type == "expense" },
                accounts = state.accountOptions,
                canManage = canManage,
                onDelete = { deleteTarget = it },
                onSetDefault = { category, accountId ->
                    viewModel.setCategoryDefault(category.id, accountId) {
                        viewModel.loadCategories(orgId)
                    }
                },
            )
            CategorySection(
                title = "Pemasukan",
                icon = Icons.Filled.TrendingUp,
                categories = state.categories.filter { it.type == "income" },
                accounts = state.accountOptions,
                canManage = canManage,
                onDelete = { deleteTarget = it },
                onSetDefault = { category, accountId ->
                    viewModel.setCategoryDefault(category.id, accountId) {
                        viewModel.loadCategories(orgId)
                    }
                },
            )
        }
    }

    deleteTarget?.let { category ->
        SefineConfirmDialog(
            title = "Hapus kategori?",
            message = "Kategori akan dihapus. Transaksi yang sudah ada tetap tercatat.",
            confirmLabel = "Hapus",
            onConfirm = {
                viewModel.deleteCategory(category.id) { viewModel.loadCategories(orgId) }
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun CategorySection(
    title: String,
    icon: ImageVector,
    categories: List<Category>,
    accounts: List<AccountRef>,
    canManage: Boolean,
    onDelete: (Category) -> Unit,
    onSetDefault: (Category, String?) -> Unit,
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(title, style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))

        if (categories.isEmpty()) {
            SefineCard {
                Text("Belum ada kategori.", style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { category ->
                SefineCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = category.name,
                            style = SefineTheme.text.body,
                            modifier = Modifier.weight(1f),
                        )
                        if (category.isSystem) {
                            Box(
                                modifier = Modifier
                                    .clip(SefineShapes.pill)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "bawaan",
                                    style = SefineTheme.text.tinyLabel,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (canManage) {
                            Spacer(Modifier.size(8.dp))
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(SefineShapes.control)
                                    .clickable { onDelete(category) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Hapus",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    if (canManage) {
                        Spacer(Modifier.height(8.dp))
                        DefaultAccountPicker(
                            accounts = accounts,
                            selectedId = category.defaultAccountId,
                            onSelect = { onSetDefault(category, it) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DefaultAccountPicker(
    accounts: List<AccountRef>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val selectedName = accounts.firstOrNull { it.id == selectedId }?.name

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SefineShapes.control)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedName ?: "Akun default",
                style = SefineTheme.text.caption,
                color = if (selectedName != null) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
            )
            Text("Ubah", style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.primary)
        }

        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Tanpa default", style = SefineTheme.text.body) },
                onClick = {
                    onSelect(null)
                    open = false
                },
            )
            accounts.forEach { account ->
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(account.name, style = SefineTheme.text.body)
                            if (account.id == selectedId) {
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
                        onSelect(account.id)
                        open = false
                    },
                )
            }
        }
    }
}
