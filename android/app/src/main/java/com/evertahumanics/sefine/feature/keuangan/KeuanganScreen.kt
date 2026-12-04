package com.evertahumanics.sefine.feature.keuangan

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.data.Bill
import com.evertahumanics.sefine.core.ui.component.SefineErrorState
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.navigation.SessionViewModel

/**
 * The web's `/keuangan` page: four segments over one org's forward-looking
 * financial schedule.
 *
 * The four labels match the web's `TABS`, including the fact that "Tagihan"
 * holds all three obligation kinds (bills, installments, loans) — not just
 * bills. Default segment is obligations, as on the web.
 */
private enum class KeuanganTab(val label: String) {
    Obligations("Tagihan"),
    Income("Pendapatan"),
    Budgets("Anggaran"),
    Goals("Target"),
}

@Composable
fun KeuanganScreen(
    sessionViewModel: SessionViewModel,
    onOpenBills: () -> Unit,
    viewModel: KeuanganViewModel = viewModel(),
) {
    val session = sessionViewModel.session
    val orgId = session?.activeOrgId
    val role = session?.role
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(KeuanganTab.Obligations) }

    LaunchedEffect(orgId) {
        orgId?.let { viewModel.reload(it) }
    }

    if (orgId == null) return

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Keuangan", style = SefineTheme.text.pageTitle, modifier = Modifier.padding(top = 4.dp))

        SegmentControl(
            selected = tab,
            onSelect = { tab = it },
        )

        state.error?.let {
            SefineErrorState(message = it, onRetry = { viewModel.reload(orgId) })
        }

        when (tab) {
            KeuanganTab.Obligations -> ObligationsSection(
                occurrences = state.obligations,
                bills = state.bills,
                loading = state.loading,
                busy = state.busy,
                error = state.error,
                role = role,
                onPay = { viewModel.payBill(it, orgId) },
                onPayInstallment = { viewModel.payInstallment(it, orgId) },
                onDelete = { kind, id ->
                    when (kind) {
                        ObligationKind.Bill -> viewModel.deleteBill(id, orgId)
                        ObligationKind.Installment -> viewModel.deleteInstallment(id, orgId)
                        ObligationKind.Loan -> viewModel.deleteLoan(id, orgId)
                    }
                },
                onCreate = { kind, draft, done ->
                    when (kind) {                        ObligationKind.Bill -> viewModel.createBill(
                            name = draft.name,
                            amount = draft.amount,
                            accountId = draft.accountId.orEmpty(),
                            categoryId = draft.categoryId,
                            frequency = draft.frequency,
                            startDate = draft.startDate,
                            endDate = draft.endDate,
                            orgId = orgId,
                            onDone = done,
                        )
                        ObligationKind.Installment -> viewModel.createInstallment(
                            name = draft.name,
                            counterparty = draft.counterparty,
                            principal = draft.amount,
                            termMonths = draft.termMonths,
                            installmentAmount = draft.amount,
                            accountId = draft.accountId,
                            orgId = orgId,
                            onDone = done,
                        )
                        ObligationKind.Loan -> viewModel.createLoan(
                            direction = draft.direction,
                            counterparty = draft.counterparty,
                            principal = draft.amount,
                            interestRate = draft.interestRate,
                            termMonths = draft.termMonths.takeIf { it > 0 },
                            accountId = draft.accountId,
                            orgId = orgId,
                            onDone = done,
                        )
                    }
                },
                accounts = state.accounts,
                expenseCategories = state.expenseCategories,
                currency = state.currency,
                onEditBill = { bill, draft, done ->
                    viewModel.updateBill(
                        id = bill.id,
                        name = draft.name,
                        amount = draft.amount,
                        accountId = draft.accountId,
                        categoryId = draft.categoryId,
                        frequency = draft.frequency,
                        nextDueDate = draft.startDate,
                        endDate = draft.endDate,
                        orgId = orgId,
                        onDone = done,
                    )
                },
                onOpenBills = onOpenBills,
            )

            KeuanganTab.Income -> IncomesSection(
                occurrences = state.incomes,
                loading = state.loading,
                busy = state.busy,
                error = state.error,
                role = role,
                currency = state.currency,
                accounts = state.accounts,
                categories = state.incomeCategories,
                onReceive = { id, amount -> viewModel.receiveIncome(id, amount, orgId) },
                onSkip = { viewModel.skipIncome(it, orgId) },
                onDelete = { viewModel.deleteIncome(it, orgId) },
                onCreate = { draft, done ->
                    viewModel.createRecurringIncome(
                        name = draft.name,
                        amount = draft.amount,
                        accountId = draft.accountId.orEmpty(),
                        categoryId = draft.categoryId,
                        frequency = draft.frequency,
                        startDate = draft.startDate,
                        endDate = draft.endDate,
                        isAmountVariable = draft.isAmountVariable,
                        orgId = orgId,
                        onDone = done,
                    )
                },
            )

            KeuanganTab.Budgets -> BudgetsSection(
                budgets = state.budgets,
                loading = state.loading,
                busy = state.busy,
                error = state.error,
                canManage = com.evertahumanics.sefine.core.rbac.can(role, com.evertahumanics.sefine.core.rbac.Action.BudgetManage),
                currency = state.currency,
                categories = state.expenseCategories,
                onDelete = { viewModel.deleteBudget(it, orgId) },
                onCreate = { name, categoryId, period, amount, done ->
                    viewModel.createBudget(name, categoryId, period, amount, orgId, done)
                },
            )

            KeuanganTab.Goals -> GoalsSection(
                goals = state.goals,
                loading = state.loading,
                busy = state.busy,
                error = state.error,
                currency = state.currency,
                onContribute = { id, amount -> viewModel.contributeToGoal(id, amount, orgId) },
                onDelete = { viewModel.deleteGoal(it, orgId) },
                onCreate = { name, target, date, done ->
                    viewModel.createGoal(name, target, date, orgId, done)
                },
            )
        }
    }
}

/** Four equal segments in a muted track, the active one raised — the web's tab bar. */
@Composable
private fun SegmentControl(
    selected: KeuanganTab,
    onSelect: (KeuanganTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SefineShapes.control)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        KeuanganTab.entries.forEach { entry ->
            val active = entry == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(SefineShapes.control)
                    .background(
                        if (active) MaterialTheme.colorScheme.background else androidx.compose.ui.graphics.Color.Transparent,
                    )
                    .clickable { onSelect(entry) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = entry.label,
                    style = SefineTheme.text.caption,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    color = if (active) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

/** A simple section header used inside the four panes. */
@Composable
internal fun SectionHeading(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = text, style = SefineTheme.text.sectionTitle)
        trailing()
    }
}

@Composable
internal fun SpacedColumn(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    Spacer(Modifier.height(0.dp))
}
