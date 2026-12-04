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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.evertahumanics.sefine.core.data.AccountBalance
import com.evertahumanics.sefine.core.data.ReconcileResult
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.rbac.can
import com.evertahumanics.sefine.core.rbac.Action
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineConfirmDialog
import com.evertahumanics.sefine.core.ui.component.SefineEmptyState
import com.evertahumanics.sefine.core.ui.component.SefineErrorState
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.component.SettingsScaffold
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import java.math.BigDecimal

private val ACCOUNT_TYPES = listOf(
    "cash" to "Tunai",
    "bank" to "Bank",
    "ewallet" to "E-Wallet",
    "credit" to "Kartu Kredit",
    "investment" to "Investasi",
)

/** Screen for the web's `/settings/accounts`. */
@Composable
fun AccountsScreen(
    orgId: String,
    role: String?,
    currency: String,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.accounts.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var reconcileTarget by remember { mutableStateOf<AccountBalance?>(null) }
    var archiveTarget by remember { mutableStateOf<AccountBalance?>(null) }

    val canManage = can(role, Action.AccountManage)
    val canReconcile = can(role, Action.TransactionCreate)

    LaunchedEffect(orgId) { viewModel.loadAccounts(orgId) }

    SettingsScaffold(title = "Rekening", onBack = onBack) {
        // Total card
        SefineCard {
            Text(
                text = "Total saldo",
                style = SefineTheme.text.tinyLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = Money.formatCurrency(
                    state.accounts.fold(BigDecimal.ZERO) { acc, a -> acc + a.currentBalance },
                    currency,
                ),
                style = SefineTheme.text.hero,
            )
            Text(
                text = "${state.accounts.size} rekening aktif",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        when {
            state.loading -> SefineCard { Text("Memuat…", style = SefineTheme.text.caption) }
            state.error != null -> SefineErrorState(
                message = state.error!!,
                onRetry = { viewModel.loadAccounts(orgId) },
            )
            state.accounts.isEmpty() -> SefineEmptyState(
                title = "Belum ada rekening",
                hint = if (canManage) {
                    "Tambahkan rekening pertama Anda."
                } else {
                    "Minta admin menambahkan rekening."
                },
                icon = Icons.Filled.AccountBalanceWallet,
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.accounts.forEach { account ->
                    AccountRow(
                        account = account,
                        currency = currency,
                        canManage = canManage,
                        canReconcile = canReconcile,
                        onReconcile = { reconcileTarget = account },
                        onArchive = { archiveTarget = account },
                    )
                }
            }
        }

        if (canManage) {
            SefineTextButton(
                text = "Tambah",
                onClick = { showAdd = true },
                variant = SefineButtonVariant.Default,
                size = SefineButtonSize.Form,
                fullWidth = true,
            )
        }
    }

    if (showAdd) {
        AddAccountSheet(
            currency = currency,
            saving = state.saving,
            error = state.error,
            onDismiss = { showAdd = false },
            onSubmit = { name, type, opening, cur, institution ->
                viewModel.createAccount(orgId, name, type, opening, cur, institution) {
                    showAdd = false
                    viewModel.loadAccounts(orgId)
                }
            },
        )
    }

    reconcileTarget?.let { account ->
        ReconcileSheet(
            account = account,
            currency = currency,
            onDismiss = { reconcileTarget = null },
            onConfirm = { actual ->
                viewModel.reconcile(account, actual, currency) { reconcileTarget = null }
            },
        )
    }

    archiveTarget?.let { account ->
        SefineConfirmDialog(
            title = "Arsipkan rekening?",
            message = "Rekening disembunyikan dari daftar. Transaksi yang sudah dicatat tetap ada.",
            confirmLabel = "Arsipkan",
            onConfirm = {
                viewModel.archiveAccount(account.id) { viewModel.loadAccounts(orgId) }
            },
            onDismiss = { archiveTarget = null },
        )
    }
}

@Composable
private fun AccountRow(
    account: AccountBalance,
    currency: String,
    canManage: Boolean,
    canReconcile: Boolean,
    onReconcile: () -> Unit,
    onArchive: () -> Unit,
) {
    SefineCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(account.name, style = SefineTheme.text.sectionTitle)
                Text(
                    text = buildString {
                        append(ACCOUNT_TYPES.firstOrNull { it.first == account.type }?.second ?: account.type)
                        account.institution?.takeIf { it.isNotBlank() }?.let {
                            append(" · ")
                            append(it)
                        }
                    },
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = Money.formatCurrency(account.currentBalance, account.currency.ifBlank { currency }),
                style = SefineTheme.text.amount,
            )
        }
        if (canReconcile || canManage) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canReconcile) {
                    SefineTextButton(
                        text = "Rekonsiliasi",
                        onClick = onReconcile,
                        variant = SefineButtonVariant.Outline,
                        size = SefineButtonSize.Md,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (canManage) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(SefineShapes.control)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(onClick = onArchive),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Arsipkan",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAccountSheet(
    currency: String,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (String, String, BigDecimal, String, String?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("cash") }
    var openingText by remember { mutableStateOf("") }
    var currencyText by remember { mutableStateOf("IDR") }
    var institution by remember { mutableStateOf("") }

    val canSubmit = name.isNotBlank() && openingText.toBigDecimalOrNull() != null && !saving

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = SefineShapes.glass,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Tambah rekening", style = SefineTheme.text.pageTitle)
            Text(
                text = "Kas, bank, e-wallet, atau kartu kredit.",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SefineTextField(
                value = name,
                onValueChange = { name = it },
                label = "Nama rekening",
                placeholder = "cth. BCA, GoPay",
                enabled = !saving,
            )

            // Type picker
            Column {
                Text(
                    text = "Jenis",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ACCOUNT_TYPES.forEach { (value, label) ->
                        TypeChoice(
                            label = label,
                            selected = type == value,
                            enabled = !saving,
                            onClick = { type = value },
                        )
                    }
                }
            }

            SefineTextField(
                value = openingText,
                onValueChange = { input -> openingText = input.filter { it.isDigit() }.take(15) },
                label = "Saldo awal",
                placeholder = "0",
                prefix = if (currency == "IDR") "Rp" else "$currency ",
                keyboardType = KeyboardType.Number,
                enabled = !saving,
            )

            SefineTextField(
                value = currencyText,
                onValueChange = { currencyText = it.uppercase().take(3) },
                label = "Mata uang",
                placeholder = "IDR",
                enabled = !saving,
            )

            SefineTextField(
                value = institution,
                onValueChange = { institution = it },
                label = "Institusi (opsional)",
                placeholder = "opsional",
                enabled = !saving,
            )

            error?.let {
                Text(it, style = SefineTheme.text.caption, color = MaterialTheme.colorScheme.error)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SefineTextButton(
                    text = "Batal",
                    onClick = onDismiss,
                    variant = SefineButtonVariant.Outline,
                    size = SefineButtonSize.Form,
                    modifier = Modifier.weight(1f),
                )
                SefineTextButton(
                    text = "Simpan rekening",
                    onClick = {
                        val opening = openingText.toBigDecimalOrNull() ?: return@SefineTextButton
                        onSubmit(name.trim(), type, opening, currencyText.ifBlank { "IDR" }, institution.trim().takeIf { it.isNotBlank() })
                    },
                    size = SefineButtonSize.Form,
                    modifier = Modifier.weight(1f),
                    enabled = canSubmit,
                    loading = saving,
                )
            }
        }
    }
}

@Composable
private fun TypeChoice(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SefineShapes.control)
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            style = SefineTheme.text.body,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReconcileSheet(
    account: AccountBalance,
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal) -> Unit,
) {
    var actualText by remember { mutableStateOf("") }
    val actual = actualText.toBigDecimalOrNull()
    val diff = actual?.minus(account.currentBalance)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = SefineShapes.glass,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Rekonsiliasi ${account.name}", style = SefineTheme.text.pageTitle)
            Text(
                text = "Samakan saldo tercatat dengan saldo sebenarnya (dari mutasi / hitung kas).",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Saldo tercatat: ${Money.formatCurrency(account.currentBalance, currency)}",
                style = SefineTheme.text.body,
            )
            SefineTextField(
                value = actualText,
                onValueChange = { input -> actualText = input.filter { it.isDigit() }.take(15) },
                label = "Saldo sebenarnya",
                placeholder = "0",
                prefix = if (currency == "IDR") "Rp" else "$currency ",
                keyboardType = KeyboardType.Number,
            )
            if (diff != null && diff.signum() != 0) {
                val positive = diff.signum() > 0
                Text(
                    text = (if (positive) "Akan ditambah " else "Akan dikurangi ") +
                        Money.formatCurrency(diff.abs(), currency),
                    style = SefineTheme.text.caption,
                    color = if (positive) SefineTheme.colors.income else SefineTheme.colors.expense,
                )
            }
            SefineTextButton(
                text = "Catat penyesuaian",
                onClick = { actual?.let(onConfirm) },
                size = SefineButtonSize.Form,
                fullWidth = true,
                enabled = actual != null && diff != null && diff.signum() != 0,
            )
        }
    }
}
