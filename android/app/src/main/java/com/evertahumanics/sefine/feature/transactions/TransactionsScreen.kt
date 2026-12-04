package com.evertahumanics.sefine.feature.transactions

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.data.Transaction
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineEmptyState
import com.evertahumanics.sefine.core.ui.component.SefineErrorState
import com.evertahumanics.sefine.core.ui.component.SefineIconButton
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineSkeleton
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTransactionRow
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import com.evertahumanics.sefine.feature.ads.BannerAd
import com.evertahumanics.sefine.feature.ads.NativeAdSlot
import com.evertahumanics.sefine.navigation.SessionViewModel
import java.math.BigDecimal
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/**
 * Transaction list with the web's three pill tabs and a category filter, grouped
 * by day with a per-day net total.
 */
@Composable
fun TransactionsScreen(
    sessionViewModel: SessionViewModel,
    viewModel: TransactionsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val orgId = sessionViewModel.activeOrgId

    var showSheet by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Transaction?>(null) }
    var deleting by remember { mutableStateOf<Transaction?>(null) }

    LaunchedEffect(orgId) { viewModel.load(orgId) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Text(
                text = "Transaksi",
                style = SefineTheme.text.pageTitle,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            when {
                state.loading && state.all.isEmpty() -> {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        repeat(6) { SefineSkeleton(height = 48.dp) }
                    }
                }

                state.error != null && state.all.isEmpty() -> {
                    Box(Modifier.padding(16.dp)) {
                        SefineErrorState(
                            message = state.error.orEmpty(),
                            onRetry = { orgId?.let { viewModel.refresh(it) } },
                        )
                    }
                }

                state.all.isEmpty() -> {
                    Box(Modifier.padding(16.dp)) {
                        SefineEmptyState(
                            icon = Icons.Filled.ReceiptLong,
                            title = "Belum ada transaksi",
                            hint = "Ketuk tombol + untuk mencatat.",
                        )
                    }
                }

                else -> {
                    // Same placement as the web: banner at the top of the list.
                    BannerAd(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

                    FilterRow(
                        filter = state.filter,
                        onFilter = viewModel::setFilter,
                        categories = state.availableCategories,
                        selectedCategory = state.categoryFilter,
                        onCategory = viewModel::setCategoryFilter,
                    )

                    val monthGroups = state.monthGroups
                    if (monthGroups.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            SefineEmptyState(title = "Tidak ada transaksi yang cocok.")
                        }
                    } else {
                        val listState = rememberLazyListState()
                        // Load the next page when the end scrolls into view,
                        // a few items ahead so the fetch hides behind rendering.
                        val loadMoreThreshold = monthGroups.sumOf { it.days.size * 3 + 4 }
                        LaunchedEffect(listState, state.all.size, state.hasMore) {
                            snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                                .collect { lastVisible ->
                                    if (state.hasMore && !state.loadingMore &&
                                        lastVisible >= loadMoreThreshold - 6
                                    ) {
                                        orgId?.let { viewModel.loadMore(it) }
                                    }
                                }
                        }
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 24.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            monthGroups.forEachIndexed { monthIndex, month ->
                                // Native ad once, partway down the list.
                                if (monthIndex == 1) {
                                    item(key = "native-ad") {
                                        NativeAdSlot(modifier = Modifier.padding(vertical = 4.dp))
                                    }
                                }
                                item(key = "month-${month.ym}") {
                                    MonthHeader(
                                        ym = month.ym,
                                        income = month.income,
                                        expense = month.expense,
                                        currency = sessionViewModel.currency,
                                    )
                                }
                                month.days.forEach { (date, transactions) ->
                                    item(key = "header-${month.ym}-$date") {
                                        val (dayIncome, dayExpense) = dayTotals(transactions)
                                        DayHeader(
                                            date = date,
                                            income = dayIncome,
                                            expense = dayExpense,
                                            currency = sessionViewModel.currency,
                                        )
                                    }
                                    items(transactions, key = { it.id }) { tx ->
                                        SefineTransactionRow(
                                            transaction = tx,
                                            hideAmounts = false,
                                            currency = sessionViewModel.currency,
                                            onClick = { editing = tx },
                                        )
                                    }
                                }
                            }
                            if (state.loadingMore) {
                                item(key = "loading-more") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Local snackbar for save/delete feedback.
        state.toast?.let { message ->
            Snackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                action = {
                    TextButton(onClick = viewModel::dismissToast) { Text("Tutup") }
                },
            ) { Text(message) }
        }
    }

    if (showSheet) {
        TransactionSheet(
            accounts = state.accounts,
            categories = state.categories,
            currency = sessionViewModel.currency,
            saving = state.saving,
            onDismiss = { showSheet = false },
            onSubmit = { type, amount, accountId, toAccountId, categoryId, description, date ->
                val org = orgId ?: return@TransactionSheet
                viewModel.create(
                    orgId = org,
                    type = type,
                    amount = amount,
                    accountId = accountId,
                    toAccountId = toAccountId,
                    categoryId = categoryId,
                    description = description,
                    date = date,
                    onSuccess = { showSheet = false },
                )
            },
        )
    }

    editing?.let { tx ->
        EditTransactionSheet(
            transaction = tx,
            categories = state.categories,
            currency = sessionViewModel.currency,
            saving = state.saving,
            onDismiss = { editing = null },
            onSave = { amount, categoryId, description, date ->
                val org = orgId ?: return@EditTransactionSheet
                viewModel.update(
                    orgId = org,
                    id = tx.id,
                    amount = amount,
                    categoryId = categoryId,
                    description = description,
                    date = date,
                    onSuccess = { editing = null },
                )
            },
            onDelete = {
                editing = null
                deleting = tx
            },
        )
    }

    deleting?.let { tx ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Hapus transaksi?", style = SefineTheme.text.sectionTitle) },
            text = {
                Text(
                    text = "Transaksi ini akan dihapus permanen.",
                    style = SefineTheme.text.caption,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    orgId?.let { viewModel.delete(it, tx.id) }
                    deleting = null
                }) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun FilterRow(
    filter: TxFilter,
    onFilter: (TxFilter) -> Unit,
    categories: List<String>,
    selectedCategory: String?,
    onCategory: (String?) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                TxFilter.All to "Semua",
                TxFilter.Expense to "Pengeluaran",
                TxFilter.Income to "Pemasukan",
            ).forEach { (value, label) ->
                SefineTextButton(
                    text = label,
                    onClick = { onFilter(value) },
                    variant = if (filter == value) {
                        SefineButtonVariant.Default
                    } else {
                        SefineButtonVariant.Outline
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (categories.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .clip(SefineShapes.control)
                    .clickable { onCategory(null) }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (selectedCategory == null) {
                        "Semua kategori"
                    } else {
                        "$selectedCategory · ketuk untuk reset"
                    },
                    style = SefineTheme.text.caption,
                    color = if (selectedCategory == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.take(4).forEach { name ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(
                                if (selectedCategory == name) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                            )
                            .clickable { onCategory(name) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(text = name, style = SefineTheme.text.tinyLabel)
                    }
                }
            }
        }
    }
}

/**
 * Month header: label with the Masuk/Keluar totals on one line — no card,
 * matching the web's plain row above the day groups.
 */
@Composable
private fun MonthHeader(
    ym: String,
    income: BigDecimal,
    expense: BigDecimal,
    currency: String,
) {
    val label = run {
        val parts = ym.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 0
        if (year == 0 || month !in 1..12) {
            ym
        } else {
            Money.monthYear(LocalDate(year, month, 1))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = SefineTheme.text.sectionTitle)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MoneyStat(amount = income, tone = MoneyStatTone.Income, currency = currency)
            MoneyStat(amount = expense, tone = MoneyStatTone.Expense, currency = currency)
        }
    }
}

private enum class MoneyStatTone { Income, Expense }

/**
 * Tinted badge stat used in the month/day headers: icon + amount inside a soft
 * pill — green for income, red for expense. Transfers sum to zero and show
 * `Rp 0`.
 */
@Composable
private fun MoneyStat(
    amount: BigDecimal,
    tone: MoneyStatTone,
    currency: String,
) {
    val icon = if (tone == MoneyStatTone.Income) {
        Icons.Filled.ArrowDownward
    } else {
        Icons.Filled.ArrowUpward
    }
    val color = if (tone == MoneyStatTone.Income) {
        SefineTheme.colors.income
    } else {
        SefineTheme.colors.expense
    }
    Row(
        modifier = Modifier
            .clip(SefineShapes.pill)
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = Money.formatCurrency(amount, currency),
            style = SefineTheme.text.tinyLabel,
            color = color,
        )
    }
}

/** Day header: label left, the same icon+amount stats right. */
@Composable
private fun DayHeader(
    date: LocalDate,
    income: BigDecimal,
    expense: BigDecimal,
    currency: String,
) {
    val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (date == today) "Hari ini" else Money.formatDate(date),
            style = SefineTheme.text.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MoneyStat(amount = income, tone = MoneyStatTone.Income, currency = currency)
            MoneyStat(amount = expense, tone = MoneyStatTone.Expense, currency = currency)
        }
    }
}

private fun dayTotals(transactions: List<Transaction>): Pair<BigDecimal, BigDecimal> {
    var income = BigDecimal.ZERO
    var expense = BigDecimal.ZERO
    transactions.forEach { tx ->
        when (tx.type) {
            "income" -> income += tx.amount
            "expense" -> expense += tx.amount
        }
    }
    return income to expense
}
