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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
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

                    val groups = state.groups
                    if (groups.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            SefineEmptyState(title = "Tidak ada transaksi yang cocok.")
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 24.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            groups.forEachIndexed { index, (date, transactions) ->
                                // Native ad once, partway down the list.
                                if (index == 2) {
                                    item(key = "native-ad") {
                                        NativeAdSlot(modifier = Modifier.padding(vertical = 4.dp))
                                    }
                                }
                                item(key = "header-$date") {
                                    DayHeader(
                                        date = date,
                                        net = netOf(transactions),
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

/** Day header with the day's net movement, coloured by sign. */
@Composable
private fun DayHeader(date: LocalDate, net: BigDecimal, currency: String) {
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
        Text(
            text = Money.formatCurrency(net, currency),
            style = SefineTheme.text.caption,
            color = if (net.signum() >= 0) {
                SefineTheme.colors.income
            } else {
                SefineTheme.colors.expense
            },
        )
    }
}

private fun netOf(transactions: List<Transaction>): BigDecimal =
    transactions.fold(BigDecimal.ZERO) { acc, tx ->
        when (tx.type) {
            "income" -> acc + tx.amount
            else -> acc - tx.amount
        }
    }
