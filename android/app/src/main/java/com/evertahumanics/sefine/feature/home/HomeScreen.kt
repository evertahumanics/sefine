package com.evertahumanics.sefine.feature.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.analysis.Analysis
import com.evertahumanics.sefine.core.data.DashboardData
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.ui.component.DashboardSkeleton
import com.evertahumanics.sefine.core.ui.component.GlassVariant
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineEmptyState
import com.evertahumanics.sefine.core.ui.component.SefineErrorState
import com.evertahumanics.sefine.core.ui.component.SefineIconButton
import com.evertahumanics.sefine.core.ui.component.SefineTransactionRow
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.core.ui.theme.ThemePreference
import com.evertahumanics.sefine.navigation.SessionViewModel
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/**
 * The dashboard, reproducing the web's `/` page top to bottom: balance with the
 * privacy toggle, the two month-to-date stat cards, upcoming bills, spending by
 * category, recent activity, the accounts link, then the 6-month analysis.
 */
@Composable
fun HomeScreen(
    sessionViewModel: SessionViewModel,
    onOpenTransactions: () -> Unit,
    onOpenBills: () -> Unit,
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val orgId = sessionViewModel.activeOrgId
    val currency = sessionViewModel.currency

    androidx.compose.runtime.LaunchedEffect(orgId) {
        viewModel.load(orgId, currency)
    }

    when (val s = state) {
        is HomeState.Loading -> {
            LazyColumn(contentPadding = PaddingValues(16.dp)) {
                item { DashboardSkeleton() }
            }
        }

        is HomeState.Error -> {
            LazyColumn(contentPadding = PaddingValues(16.dp)) {
                item {
                    SefineErrorState(
                        message = s.message,
                        onRetry = { orgId?.let { viewModel.refresh(it, currency) } },
                    )
                }
            }
        }

        is HomeState.Ready -> {
            DashboardContent(
                data = s.data,
                analysis = s.analysis,
                onOpenTransactions = onOpenTransactions,
                onOpenBills = onOpenBills,
            )
        }
    }
}

@Composable
private fun DashboardContent(
    data: DashboardData,
    analysis: Analysis,
    onOpenTransactions: () -> Unit,
    onOpenBills: () -> Unit,
) {
    val themePreference = com.evertahumanics.sefine.core.ui.theme.LocalThemePreference.current
    val hide = com.evertahumanics.sefine.core.ui.theme.LocalHideAmounts.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // ---- Total saldo ----
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Total saldo",
                        style = SefineTheme.text.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SefineIconButton(
                        onClick = { themePreference?.updateHideAmounts(!hide) },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Icon(
                            imageVector = if (hide) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (hide) "Tampilkan nominal" else "Sembunyikan nominal",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Text(
                    text = masked(hide, Money.formatCurrency(data.totalBalance, data.currency)),
                    style = SefineTheme.text.hero,
                )
                Text(
                    text = "${data.accounts.size} rekening · ${data.currency}",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        // ---- Masuk / Keluar bulan ini ----
        item {
            val monthLabel = Money.longMonth(
                Clock.System.todayIn(TimeZone.currentSystemDefault()),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(
                    label = "Masuk ($monthLabel)",
                    value = masked(hide, Money.formatCompactCurrency(data.monthIncome, data.currency)),
                    tone = StatTone.Income,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "Keluar ($monthLabel)",
                    value = masked(hide, Money.formatCompactCurrency(data.monthExpense, data.currency)),
                    tone = StatTone.Expense,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // ---- Tagihan berikutnya (only when there is one) ----
        if (data.upcomingBills.isNotEmpty()) {
            item {
                SefineCard {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Tagihan berikutnya", style = SefineTheme.text.sectionTitle)
                            Row(
                                modifier = Modifier.clickable(onClick = onOpenBills),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Lihat semua",
                                    style = SefineTheme.text.caption,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
                        data.upcomingBills.forEach { bill ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(SefineTheme.colors.warningContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarMonth,
                                        contentDescription = null,
                                        tint = SefineTheme.colors.warning,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = bill.name,
                                        style = SefineTheme.text.sectionTitle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = Money.formatRelativeDay(bill.nextDueDate, today),
                                        style = SefineTheme.text.caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = masked(
                                        hide,
                                        Money.formatCurrency(bill.amount, bill.currency),
                                    ),
                                    style = SefineTheme.text.amount,
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---- Belanja per kategori ----
        item {
            val monthLabel = Money.longMonth(
                Clock.System.todayIn(TimeZone.currentSystemDefault()),
            )
            SefineCard {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Belanja per kategori", style = SefineTheme.text.sectionTitle)
                        Text(
                            text = monthLabel,
                            style = SefineTheme.text.sectionTitle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (data.topSpending.isEmpty()) {
                        Text(
                            text = "Belum ada pengeluaran bulan ini.",
                            style = SefineTheme.text.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                        )
                    } else {
                        val max = data.topSpending.first().second
                        data.topSpending.forEach { (name, value) ->
                            Column(Modifier.padding(vertical = 5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = name,
                                        style = SefineTheme.text.caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = masked(
                                            hide,
                                            Money.formatCurrency(value, data.currency),
                                        ),
                                        style = SefineTheme.text.caption,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                CategoryBar(
                                    fraction = if (max.signum() > 0) {
                                        (value.toDouble() / max.toDouble()).toFloat()
                                    } else {
                                        0f
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---- Aktivitas terbaru ----
        item {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Aktivitas terbaru", style = SefineTheme.text.sectionTitle)
                    Row(
                        modifier = Modifier.clickable(onClick = onOpenTransactions),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Lihat semua",
                            style = SefineTheme.text.caption,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (data.recentTransactions.isEmpty()) {
                    SefineEmptyState(
                        title = "Belum ada transaksi. Ketuk + untuk mencatat.",
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.recentTransactions.forEach { tx ->
                            SefineTransactionRow(
                                transaction = tx,
                                hideAmounts = hide,
                                currency = data.currency,
                            )
                        }
                    }
                }
            }
        }

        // ---- Kelola rekening ----
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SefineShapes.glass)
                    .background(SefineTheme.colors.glass)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(SefineShapes.control)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = "Kelola rekening",
                    style = SefineTheme.text.sectionTitle,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // ---- Analisis 6 bulan ----
        item { AnalysisSection(analysis = analysis, currency = data.currency, hideAmounts = hide) }
    }
}

private enum class StatTone { Income, Expense }

@Composable
private fun StatCard(
    label: String,
    value: String,
    tone: StatTone,
    modifier: Modifier = Modifier,
) {
    val accent = if (tone == StatTone.Income) SefineTheme.colors.income else SefineTheme.colors.expense
    val container = if (tone == StatTone.Income) {
        SefineTheme.colors.incomeContainer
    } else {
        SefineTheme.colors.expenseContainer
    }

    SefineCard(modifier = modifier, variant = GlassVariant.Subtle) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (tone == StatTone.Income) {
                            Icons.Filled.ArrowDownward
                        } else {
                            Icons.Filled.ArrowUpward
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = label,
                    style = SefineTheme.text.tinyLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(text = value, style = SefineTheme.text.value)
        }
    }
}

/** Thin rounded progress bar; the web enforces a 6% minimum width. */
@Composable
private fun CategoryBar(fraction: Float) {
    val width = (fraction.coerceIn(0f, 1f) * 100f).coerceAtLeast(6f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(width / 100f)
                .height(6.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

private fun masked(hide: Boolean, value: String): String = if (hide) "••••••" else value
