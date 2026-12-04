package com.evertahumanics.sefine.feature.keuangan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.format.MonthGroups
import com.evertahumanics.sefine.core.rbac.Action
import com.evertahumanics.sefine.core.rbac.can
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineEmptyState
import com.evertahumanics.sefine.core.ui.component.SefineErrorState
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SettingsScaffold
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * The web's `/bills` page: this org's bills only, without the forward projection
 * or the installments/loans the Keuangan tab merges in.
 *
 * It reuses [KeuanganViewModel] and simply filters the merged obligations down to
 * bills, so the two screens cannot disagree about what a bill is or what it
 * costs. The web implements these as separate queries; the shared model is
 * deliberate here because the redundancy is otherwise pure duplication.
 */
@Composable
fun BillsScreen(
    orgId: String,
    role: String?,
    currency: String,
    onBack: () -> Unit,
    viewModel: KeuanganViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var addOpen by remember { mutableStateOf(false) }

    LaunchedEffect(orgId) { viewModel.reload(orgId) }

    val bills = state.obligations.filter { it.kind == ObligationKind.Bill }
    val active = bills.filter { !it.isPaid }
    val done = bills.filter { it.isPaid }

    SettingsScaffold(title = "Tagihan", onBack = onBack) {
        val canManage = can(role, Action.LoanManage)

        SefineCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeading("Tagihan berulang", Modifier.weight(1f))
                if (canManage) {
                    SefineTextButton(
                        text = "+ Tambah",
                        onClick = { addOpen = true },
                        enabled = !state.busy,
                    )
                }
            }
            Text(
                text = "Tagihan bulanan/mingguan/tahunan. Yang sudah dibayar tetap " +
                    "tercatat di Transaksi.",
                style = SefineTheme.text.tinyLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        state.error?.let {
            SefineErrorState(message = it, onRetry = { viewModel.reload(orgId) })
        }

        if (state.loading) {
            SefineCard { Text("Memuat…", style = SefineTheme.text.caption) }
            return@SettingsScaffold
        }

        if (bills.isEmpty()) {
            SefineEmptyState(
                title = "Belum ada tagihan",
                icon = Icons.Filled.Event,
                hint = if (canManage) {
                    "Ketuk + Tambah untuk mencatat tagihan pertama."
                } else {
                    "Hanya admin organisasi yang bisa menambah tagihan."
                },
            )
            return@SettingsScaffold
        }

        MonthGroups.groupByMonth(active) { it.date }.forEach { group ->
            SectionHeading(group.label)
            SpacedColumn {
                group.items.forEach { occurrence ->
                    BillRow(occurrence, state.busy, can(role, Action.BillPay)) {
                        viewModel.payBill(occurrence.id, orgId)
                    }
                }
            }
        }

        if (done.isNotEmpty()) {
            SectionHeading("Selesai (${done.size})")
            SpacedColumn {
                done.forEach { occurrence ->
                    BillRow(occurrence, state.busy, canPay = false) {}
                }
            }
        }
    }

    if (addOpen) {
        ObligationSheet(
            accounts = state.accounts,
            categories = state.expenseCategories,
            currency = if (currency.isNotBlank()) currency else state.currency,
            busy = state.busy,
            error = state.error,
            onDismiss = { addOpen = false },
            onSubmit = { _, draft ->
                viewModel.createBill(
                    name = draft.name,
                    amount = draft.amount,
                    accountId = draft.accountId.orEmpty(),
                    categoryId = draft.categoryId,
                    frequency = draft.frequency,
                    startDate = draft.startDate,
                    endDate = draft.endDate,
                    orgId = orgId,
                    onDone = { addOpen = false },
                )
            },
        )
    }
}

/**
 * Bills-only row. Deliberately slimmer than the Keuangan obligation row: this
 * page has no delete (matching the web) and no projection badge.
 */
@Composable
private fun BillRow(
    occurrence: Occurrence,
    busy: Boolean,
    canPay: Boolean,
    onPay: () -> Unit,
) {
    SefineCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(occurrence.name, style = SefineTheme.text.sectionTitle)
                Text(
                    text = listOfNotNull(
                        occurrence.accountName ?: "Tanpa akun",
                        freqLabel(occurrence.frequency),
                        occurrence.endDate?.let {
                            "s/d ${com.evertahumanics.sefine.core.format.Money.formatDate(it)}"
                        },
                    ).joinToString(" · "),
                    style = SefineTheme.text.tinyLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = com.evertahumanics.sefine.core.format.Money.formatCurrency(
                    occurrence.amount,
                    occurrence.currency,
                ),
                style = SefineTheme.text.amount,
            )
            if (canPay && !occurrence.isPaid) {
                Spacer(Modifier.width(6.dp))
                ActionButton(
                    icon = Icons.Filled.Event,
                    description = "Tandai lunas",
                    enabled = !busy,
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onPay,
                )
            }
        }
    }
}
