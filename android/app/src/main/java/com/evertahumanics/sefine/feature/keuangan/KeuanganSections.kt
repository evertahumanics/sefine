package com.evertahumanics.sefine.feature.keuangan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.data.AccountBalance
import com.evertahumanics.sefine.core.data.Bill
import com.evertahumanics.sefine.core.data.Category
import com.evertahumanics.sefine.core.data.SavingsGoal
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.format.MonthGroups
import com.evertahumanics.sefine.core.rbac.Action
import com.evertahumanics.sefine.core.rbac.can
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineConfirmDialog
import com.evertahumanics.sefine.core.ui.component.SefineEmptyState
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import java.math.BigDecimal
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

private fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

private fun daysUntil(date: LocalDate, today: LocalDate): Long =
    (date.toEpochDays() - today.toEpochDays()).toLong()

/** Status chip text + tint, the web's `dueStatus`. */
private data class DueStatus(val label: String, val color: Color)

/** Not `@Composable`-free: the tints come from the theme. */
@Composable
private fun dueStatus(date: LocalDate?, isPaid: Boolean): DueStatus {
    val warning = SefineTheme.colors.warning
    val muted = Color.Unspecified
    if (isPaid) return DueStatus("Lunas", muted)
    if (date == null) return DueStatus("—", muted)
    val diff = daysUntil(date, today())
    return when {
        diff < 0 -> DueStatus("Terlambat", SefineTheme.colors.expense)
        diff == 0L -> DueStatus("Hari ini", warning)
        diff <= 7 -> DueStatus("$diff hari lagi", warning)
        else -> DueStatus(Money.formatRelativeDay(date, today()), muted)
    }
}

@Composable
private fun StatusChip(status: DueStatus) {
    val color = if (status.color == Color.Unspecified) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        status.color
    }
    Text(text = status.label, style = SefineTheme.text.tinyLabel, color = color)
}

/** Day + short-month tile, tinted by how close the due date is. */
@Composable
private fun DateTile(date: LocalDate?, isPaid: Boolean, incoming: Boolean) {
    val accent = when {
        isPaid -> MaterialTheme.colorScheme.onSurfaceVariant
        date == null -> MaterialTheme.colorScheme.onSurfaceVariant
        daysUntil(date, today()) < 0 -> SefineTheme.colors.expense
        daysUntil(date, today()) <= 7 -> SefineTheme.colors.warning
        incoming -> SefineTheme.colors.income
        else -> MaterialTheme.colorScheme.primary
    }
    Column(
        modifier = Modifier
            .size(width = 44.dp, height = 46.dp)
            .clip(SefineShapes.control)
            .background(accent.copy(alpha = 0.12f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = date?.dayOfMonth?.toString() ?: "–",
            style = SefineTheme.text.value,
            color = accent,
        )
        Text(
            text = date?.let { Money.shortMonth(it) } ?: "",
            style = SefineTheme.text.tinyLabel,
            color = accent,
        )
    }
}

// ===================== obligations (bills + installments + loans) =====================

@Composable
internal fun ObligationsSection(
    occurrences: List<Occurrence>,
    bills: List<Bill>,
    loading: Boolean,
    busy: Boolean,
    error: String?,
    role: String?,
    accounts: List<AccountBalance>,
    expenseCategories: List<Category>,
    currency: String,
    onPay: (String) -> Unit,
    onPayInstallment: (String) -> Unit,
    onDelete: (ObligationKind, String) -> Unit,
    onCreate: (ObligationKind, ObligationDraft, () -> Unit) -> Unit,
    onEditBill: (Bill, ObligationDraft, () -> Unit) -> Unit,
    onOpenBills: () -> Unit,
) {
    val canManage = can(role, Action.LoanManage)
    val canPay = can(role, Action.BillPay)
    var filter by remember { mutableStateOf<ObligationKind?>(null) }
    var search by remember { mutableStateOf("") }
    var addOpen by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<Bill?>(null) }
    var deleteTarget by remember { mutableStateOf<Occurrence?>(null) }
    // Pay needs confirmation too: it writes an expense transaction.
    var payTarget by remember { mutableStateOf<Occurrence?>(null) }

    val filtered = occurrences.filter { o ->
        (filter == null || o.kind == filter) &&
            (search.isBlank() ||
                o.name.contains(search, ignoreCase = true) ||
                o.counterparty?.contains(search, ignoreCase = true) == true)
    }
    val active = filtered.filter { !it.isPaid }
    val done = filtered.filter { it.isPaid }
    val groups = MonthGroups.groupByMonth(active) { it.date }

    SefineCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeading("Jadwal", Modifier.weight(1f))
            if (canManage) {
                SefineTextButton(
                    text = "+ Tambah",
                    onClick = { addOpen = true },
                    enabled = !busy,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        SefineTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = "Cari tagihan, cicilan, pinjaman…",
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip("Semua", filter == null) { filter = null }
            ObligationKind.entries.forEach { kind ->
                FilterChip(kind.label, filter == kind) { filter = kind }
            }
        }
    }

    ObligationsBody(
        loading = loading,
        busy = busy,
        canPay = canPay,
        canDelete = canManage,
        canEditBill = canManage,
        bills = bills,
        groups = groups,
        done = done,
        onPayRequest = { payTarget = it },
        onDeleteRequest = { deleteTarget = it },
        onEditRequest = { editTarget = it },
    )

    if (addOpen) {
        ObligationSheet(
            accounts = accounts,
            categories = expenseCategories,
            currency = currency,
            busy = busy,
            error = error,
            onDismiss = { addOpen = false },
            onSubmit = { kind, draft ->
                onCreate(kind, draft) { addOpen = false }
            },
        )
    }

    editTarget?.let { target ->
        EditBillSheet(
            bill = target,
            accounts = accounts,
            categories = expenseCategories,
            currency = currency,
            busy = busy,
            error = error,
            onDismiss = { editTarget = null },
            onSubmit = { bill, draft ->
                onEditBill(bill, draft) { editTarget = null }
            },
        )
    }

    payTarget?.let { target ->
        SefineConfirmDialog(
            title = if (target.kind == ObligationKind.Loan) {
                "Tandai lunas ${target.name}?"
            } else {
                "Bayar ${target.name}?"
            },
            message = if (target.kind == ObligationKind.Loan) {
                "Status pinjaman menjadi lunas."
            } else {
                "Akan dicatat sebagai pengeluaran dari akun terkait."
            },
            confirmLabel = if (target.kind == ObligationKind.Loan) {
                "Tandai lunas"
            } else {
                "Bayar"
            },
            destructive = false,
            onConfirm = {
                if (target.kind == ObligationKind.Installment) {
                    onPayInstallment(target.id)
                } else {
                    onPay(target.id)
                }
            },
            onDismiss = { payTarget = null },
        )
    }

    deleteTarget?.let { target ->
        SefineConfirmDialog(
            title = "Hapus ${target.kind.label.lowercase()}?",
            message = "Data akan dihapus permanen. Transaksi yang sudah dicatat tetap ada.",
            confirmLabel = "Hapus",
            onConfirm = { onDelete(target.kind, target.id) },
            onDismiss = { deleteTarget = null },
        )
    }
}

/**
 * The list body, split out from [ObligationsSection] on purpose: the loading and
 * empty states `return` early, and an early return in the same composable would
 * skip the add sheet that is declared after them.
 */
@Composable
private fun ObligationsBody(
    loading: Boolean,
    busy: Boolean,
    canPay: Boolean,
    canDelete: Boolean,
    canEditBill: Boolean,
    bills: List<Bill>,
    groups: List<MonthGroups.MonthGroup<Occurrence>>,
    done: List<Occurrence>,
    onPayRequest: (Occurrence) -> Unit,
    onDeleteRequest: (Occurrence) -> Unit,
    onEditRequest: (Bill) -> Unit,
) {
    if (loading) {
        SefineCard { Text("Memuat…", style = SefineTheme.text.caption) }
        return
    }

    if (groups.isEmpty() && done.isEmpty()) {
        SefineEmptyState(
            title = "Belum ada tagihan",
            icon = Icons.Filled.Event,
            hint = "Ketuk + untuk mencatat tagihan, cicilan, atau pinjaman.",
        )
        return
    }

    // Paid per month: settled items ("Selesai") whose due date falls there.
    val paidByMonth = done
        .mapNotNull { o -> o.date?.let { Money.yearMonth(it) to o.amount } }
        .fold(mutableMapOf<String, BigDecimal>()) { acc, (key, amount) ->
            acc[key] = (acc[key] ?: BigDecimal.ZERO) + amount
            acc
        }

    groups.forEach { group ->
        val groupTotal = group.items.fold(BigDecimal.ZERO) { acc, o -> acc + o.amount }
        val paid = paidByMonth[group.key] ?: BigDecimal.ZERO
        SectionHeading(group.label) {
            ProgressStatBadge(
                paid = Money.formatCurrency(paid),
                total = Money.formatCurrency(groupTotal),
            )
        }
        SpacedColumn {
            group.items.forEach { o ->
                ObligationRow(
                    occurrence = o,
                    busy = busy,
                    canPay = canPay,
                    canDelete = canDelete,
                    canEditBill = canEditBill && o.kind == ObligationKind.Bill && !o.isProjected,
                    bill = bills.firstOrNull { it.id == o.id }.takeIf { o.kind == ObligationKind.Bill && !o.isProjected },
                    onPay = { onPayRequest(o) },
                    onDelete = { onDeleteRequest(o) },
                    onEdit = { bill -> onEditRequest(bill) },
                )
            }
            SefineCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Total ${group.label}",
                        style = SefineTheme.text.tinyLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = Money.formatCurrency(groupTotal),
                        style = SefineTheme.text.tinyLabel,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (done.isNotEmpty()) {
        SectionHeading("Selesai (${done.size})")
        SpacedColumn {
            done.forEach { o ->
                ObligationRow(
                    occurrence = o,
                    busy = busy,
                    canPay = false,
                    canDelete = canDelete,
                    canEditBill = false,
                    bill = null,
                    onPay = {},
                    onDelete = { onDeleteRequest(o) },
                    onEdit = {},
                )
            }
        }
    }
}

/**
 * Progress pill for month headers: paid amount in income green, then the total
 * in muted grey — the colour split reads as "done / whole".
 */
@Composable
private fun ProgressStatBadge(paid: String, total: String) {
    Row(
        modifier = Modifier
            .clip(SefineShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = paid,
            style = SefineTheme.text.tinyLabel,
            fontWeight = FontWeight.SemiBold,
            color = SefineTheme.colors.income,
        )
        Text(
            text = "/",
            style = SefineTheme.text.tinyLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = total,
            style = SefineTheme.text.tinyLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(SefineShapes.pill)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = SefineTheme.text.tinyLabel,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun ObligationRow(
    occurrence: Occurrence,
    busy: Boolean,
    canPay: Boolean,
    canDelete: Boolean,
    canEditBill: Boolean,
    bill: Bill?,
    onPay: () -> Unit,
    onDelete: () -> Unit,
    onEdit: (Bill) -> Unit,
) {
    val o = occurrence
    val amountColor = when {
        o.isPaid -> MaterialTheme.colorScheme.onSurfaceVariant
        o.isIncoming -> SefineTheme.colors.income
        o.kind == ObligationKind.Loan -> MaterialTheme.colorScheme.onSurface
        else -> SefineTheme.colors.expense
    }
    val status = dueStatus(o.date, o.isPaid)

    SefineCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DateTile(date = o.date, isPaid = o.isPaid, incoming = o.isIncoming)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = o.name,
                        style = SefineTheme.text.sectionTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (o.isProjected) {
                        Spacer(Modifier.width(6.dp))
                        Badge("Proyeksi", MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    text = metaLine(o),
                    style = SefineTheme.text.tinyLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                StatusChip(status)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Money.formatCurrency(o.amount, o.currency),
                    style = SefineTheme.text.amount,
                    color = amountColor,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Projected rows are forecasts, so nothing can be paid yet.
                    if (canPay && !o.isProjected && !o.isPaid && o.kind != ObligationKind.Loan) {
                        ActionButton(
                            icon = Icons.Filled.CheckCircle,
                            description = "Tandai lunas",
                            enabled = !busy,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onPay,
                        )
                    }
                    if (canEditBill && bill != null) {
                        ActionButton(
                            icon = Icons.Filled.Edit,
                            description = "Edit",
                            enabled = !busy,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = { onEdit(bill) },
                        )
                    }
                    if (canDelete && !o.isProjected) {
                        ActionButton(
                            icon = Icons.Filled.Delete,
                            description = "Hapus",
                            enabled = !busy,
                            tint = MaterialTheme.colorScheme.error,
                            onClick = onDelete,
                        )
                    }
                }
            }
        }
    }
}

private fun metaLine(o: Occurrence): String = when (o.kind) {
    ObligationKind.Bill -> listOfNotNull(
        o.accountName ?: "Tanpa akun",
        freqLabel(o.frequency),
        o.endDate?.let { "s/d ${Money.formatDate(it)}" },
    ).joinToString(" · ")

    ObligationKind.Installment -> listOfNotNull(
        o.counterparty,
        o.termMonths?.let { "${o.paidCount ?: 0}/$it cicil" },
    ).joinToString(" · ").ifBlank { "Cicilan" }

    ObligationKind.Loan -> listOfNotNull(
        if (o.isLent) "Meminjamkan" else "Dipinjam",
        o.counterparty,
        o.termMonths?.let { "$it bln" },
        o.interestRate?.takeIf { it.signum() > 0 }?.let { "${it.stripTrailingZeros().toPlainString()}%/th" },
    ).joinToString(" · ")
}

@Composable
internal fun Badge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(SefineShapes.pill)
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(text = text, style = SefineTheme.text.tinyLabel, color = color)
    }
}

@Composable
internal fun ActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(SefineShapes.control)
            .background(
                if (enabled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}

// ===================== recurring incomes =====================

@Composable
internal fun IncomesSection(
    occurrences: List<IncomeOccurrence>,
    loading: Boolean,
    busy: Boolean,
    error: String?,
    role: String?,
    currency: String,
    accounts: List<AccountBalance>,
    categories: List<Category>,
    onReceive: (String, BigDecimal?) -> Unit,
    onSkip: (String) -> Unit,
    onDelete: (String) -> Unit,
    onCreate: (IncomeDraft, () -> Unit) -> Unit,
) {
    val canManage = can(role, Action.LoanManage)
    val canReceive = can(role, Action.BillPay)
    var addOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<IncomeOccurrence?>(null) }
    var receiveTarget by remember { mutableStateOf<IncomeOccurrence?>(null) }

    val active = occurrences.filter { it.isActive }
    val done = occurrences.filter { !it.isActive }
    val groups = MonthGroups.groupByMonth(active) { it.date }

    SefineCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeading("Pendapatan berulang", Modifier.weight(1f))
            if (canManage) {
                SefineTextButton(text = "+ Tambah", onClick = { addOpen = true }, enabled = !busy)
            }
        }
    }

    IncomesBody(
        loading = loading,
        busy = busy,
        canReceive = canReceive,
        canDelete = canManage,
        currency = currency,
        groups = groups,
        done = done,
        onReceiveClick = { r ->
            // Variable income needs an amount prompt; fixed does not.
            if (r.isAmountVariable) receiveTarget = r else onReceive(r.id, null)
        },
        onSkip = onSkip,
        onDeleteRequest = { deleteTarget = it },
    )

    if (addOpen) {
        IncomeSheet(
            accounts = accounts,
            categories = categories,
            busy = busy,
            error = error,
            onDismiss = { addOpen = false },
            onSubmit = { draft -> onCreate(draft) { addOpen = false } },
        )
    }

    receiveTarget?.let { target ->
        AmountPromptDialog(
            title = "Terima pendapatan",
            message = "Masukkan nominal yang diterima untuk \"${target.name}\".",
            confirmLabel = "Terima",
            initial = target.amount,
            currency = currency,
            onConfirm = { amount ->
                onReceive(target.id, amount)
                receiveTarget = null
            },
            onDismiss = { receiveTarget = null },
        )
    }

    deleteTarget?.let { target ->
        SefineConfirmDialog(
            title = "Hapus pendapatan?",
            message = "Jadwal berulang ini akan dihapus. Transaksi yang sudah tercatat tetap ada.",
            confirmLabel = "Hapus",
            onConfirm = { onDelete(target.id) },
            onDismiss = { deleteTarget = null },
        )
    }
}

/** List body for [IncomesSection]; see [ObligationsBody] for why it is split out. */
@Composable
private fun IncomesBody(
    loading: Boolean,
    busy: Boolean,
    canReceive: Boolean,
    canDelete: Boolean,
    currency: String,
    groups: List<MonthGroups.MonthGroup<IncomeOccurrence>>,
    done: List<IncomeOccurrence>,
    onReceiveClick: (IncomeOccurrence) -> Unit,
    onSkip: (String) -> Unit,
    onDeleteRequest: (IncomeOccurrence) -> Unit,
) {
    if (loading) {
        SefineCard { Text("Memuat…", style = SefineTheme.text.caption) }
        return
    }

    if (groups.isEmpty() && done.isEmpty()) {
        SefineEmptyState(
            title = "Belum ada pendapatan berulang",
            icon = Icons.Filled.Paid,
            hint = "Catat gaji atau pemasukan rutin agar proyeksi lebih akurat.",
        )
        return
    }

    // Received per month: inactive schedules whose due date falls there.
    val paidByMonth = done
        .mapNotNull { r -> r.date?.let { Money.yearMonth(it) to r.amount } }
        .fold(mutableMapOf<String, BigDecimal>()) { acc, (key, amount) ->
            acc[key] = (acc[key] ?: BigDecimal.ZERO) + amount
            acc
        }

    groups.forEach { group ->
        val groupTotal = group.items.fold(BigDecimal.ZERO) { acc, r -> acc + r.amount }
        val paid = paidByMonth[group.key] ?: BigDecimal.ZERO
        SectionHeading(group.label) {
            ProgressStatBadge(
                paid = Money.formatCurrency(paid),
                total = Money.formatCurrency(groupTotal),
            )
        }
        SpacedColumn {
            group.items.forEach { r ->
                IncomeRow(
                    occurrence = r,
                    currency = currency,
                    busy = busy,
                    canReceive = canReceive,
                    canDelete = canDelete,
                    onReceive = { onReceiveClick(r) },
                    onSkip = { onSkip(r.id) },
                    onDelete = { onDeleteRequest(r) },
                )
            }
            SefineCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Total ${group.label}",
                        style = SefineTheme.text.tinyLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "+" + Money.formatCurrency(groupTotal),
                        style = SefineTheme.text.tinyLabel,
                        fontWeight = FontWeight.SemiBold,
                        color = SefineTheme.colors.income,
                    )
                }
            }
        }
    }

    if (done.isNotEmpty()) {
        SectionHeading("Selesai (${done.size})")
        SpacedColumn {
            done.forEach { r ->
                IncomeRow(
                    occurrence = r,
                    currency = currency,
                    busy = busy,
                    canReceive = false,
                    canDelete = canDelete,
                    onReceive = {},
                    onSkip = {},
                    onDelete = { onDeleteRequest(r) },
                )
            }
        }
    }
}

@Composable
private fun IncomeRow(
    occurrence: IncomeOccurrence,
    currency: String,
    busy: Boolean,
    canReceive: Boolean,
    canDelete: Boolean,
    onReceive: () -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit,
) {
    val r = occurrence
    val muted = r.isProjected || !r.isActive

    SefineCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DateTile(date = r.date, isPaid = !r.isActive, incoming = true)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = r.name,
                        style = SefineTheme.text.sectionTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (r.isProjected) {
                        Spacer(Modifier.width(6.dp))
                        Badge("Proyeksi", MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    text = listOfNotNull(
                        r.accountName,
                        r.categoryName,
                        freqLabel(r.frequency),
                        r.endDate?.let { "s/d ${Money.formatDate(it)}" },
                    ).joinToString(" · ").ifBlank { "Pendapatan" },
                    style = SefineTheme.text.tinyLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                val status = dueStatus(r.date, !r.isActive)
                StatusChip(status)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (r.isAmountVariable) "± " else "+ ") +
                        Money.formatCurrency(r.amount, r.currency),
                    style = SefineTheme.text.amount,
                    color = if (muted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        SefineTheme.colors.income
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (canReceive && !r.isProjected && r.isActive) {
                        ActionButton(
                            icon = Icons.Filled.CheckCircle,
                            description = "Terima",
                            enabled = !busy,
                            tint = SefineTheme.colors.income,
                            onClick = onReceive,
                        )
                        ActionButton(
                            icon = Icons.Filled.Event,
                            description = "Lewati",
                            enabled = !busy,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = onSkip,
                        )
                    }
                    if (canDelete && !r.isProjected) {
                        ActionButton(
                            icon = Icons.Filled.Delete,
                            description = "Hapus",
                            enabled = !busy,
                            tint = MaterialTheme.colorScheme.error,
                            onClick = onDelete,
                        )
                    }
                }
            }
        }
    }
}

// ===================== budgets =====================

@Composable
internal fun BudgetsSection(
    budgets: List<BudgetProgress>,
    loading: Boolean,
    busy: Boolean,
    error: String?,
    canManage: Boolean,
    currency: String,
    categories: List<Category>,
    onDelete: (String) -> Unit,
    onCreate: (String?, String?, String, BigDecimal, () -> Unit) -> Unit,
) {
    var addOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<BudgetProgress?>(null) }

    SefineCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeading("Anggaran", Modifier.weight(1f))
            if (canManage) {
                SefineTextButton(text = "+ Tambah", onClick = { addOpen = true }, enabled = !busy)
            }
        }
    }

    BudgetsBody(
        budgets = budgets,
        loading = loading,
        busy = busy,
        canManage = canManage,
        currency = currency,
        onDeleteRequest = { deleteTarget = it },
    )

    if (addOpen) {
        BudgetSheet(
            categories = categories,
            currency = currency,
            busy = busy,
            error = error,
            onDismiss = { addOpen = false },
            onSubmit = { name, categoryId, period, amount ->
                onCreate(name, categoryId, period, amount) { addOpen = false }
            },
        )
    }

    deleteTarget?.let { target ->
        SefineConfirmDialog(
            title = "Hapus anggaran?",
            message = "Batas ini akan dihapus. Transaksi tidak terpengaruh.",
            confirmLabel = "Hapus",
            onConfirm = { onDelete(target.id) },
            onDismiss = { deleteTarget = null },
        )
    }
}

/** List body for [BudgetsSection]; see [ObligationsBody] for why it is split out. */
@Composable
private fun BudgetsBody(
    budgets: List<BudgetProgress>,
    loading: Boolean,
    busy: Boolean,
    canManage: Boolean,
    currency: String,
    onDeleteRequest: (BudgetProgress) -> Unit,
) {
    if (loading) {
        SefineCard { Text("Memuat…", style = SefineTheme.text.caption) }
        return
    }

    if (budgets.isEmpty()) {
        SefineEmptyState(
            title = "Belum ada anggaran",
            icon = Icons.Filled.Savings,
            hint = "Atur batas pengeluaran per kategori atau keseluruhan.",
        )
        return
    }

    SpacedColumn {
        budgets.forEach { b ->
            SefineCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = b.name ?: b.categoryName ?: "Anggaran keseluruhan",
                            style = SefineTheme.text.sectionTitle,
                        )
                        Text(
                            text = "${Money.formatCurrency(b.spent, currency)} / " +
                                Money.formatCurrency(b.amount, currency),
                            style = SefineTheme.text.tinyLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (b.over && canManage) {
                        Badge("Melebihi batas", SefineTheme.colors.expense)
                    }
                    if (canManage) {
                        Spacer(Modifier.width(6.dp))
                        ActionButton(
                            icon = Icons.Filled.Delete,
                            description = "Hapus",
                            enabled = !busy,
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { onDeleteRequest(b) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { b.percent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(SefineShapes.pill),
                    color = if (b.over) SefineTheme.colors.expense else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = periodLabel(b.period) + " · " +
                        if (b.over) {
                            "Kelebihan ${Money.formatCurrency(b.remaining.abs(), currency)}"
                        } else {
                            "Sisa ${Money.formatCurrency(b.remaining, currency)}"
                        },
                    style = SefineTheme.text.tinyLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ===================== savings goals =====================

@Composable
internal fun GoalsSection(
    goals: List<SavingsGoal>,
    loading: Boolean,
    busy: Boolean,
    error: String?,
    currency: String,
    onContribute: (String, BigDecimal) -> Unit,
    onDelete: (String) -> Unit,
    onCreate: (String, BigDecimal, LocalDate?, () -> Unit) -> Unit,
) {
    var addOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SavingsGoal?>(null) }
    var contributeTarget by remember { mutableStateOf<SavingsGoal?>(null) }

    SefineCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeading("Target tabungan", Modifier.weight(1f))
            SefineTextButton(text = "+ Tambah", onClick = { addOpen = true }, enabled = !busy)
        }
    }

    GoalsBody(
        goals = goals,
        loading = loading,
        busy = busy,
        currency = currency,
        onContributeRequest = { contributeTarget = it },
        onDeleteRequest = { deleteTarget = it },
    )

    if (addOpen) {
        GoalSheet(
            currency = currency,
            busy = busy,
            error = error,
            onDismiss = { addOpen = false },
            onSubmit = { name, target, date ->
                onCreate(name, target, date) { addOpen = false }
            },
        )
    }

    contributeTarget?.let { target ->
        AmountPromptDialog(
            title = "Tambah dana",
            message = "Masukkan nominal untuk \"${target.name}\".",
            confirmLabel = "Tambah",
            initial = BigDecimal.ZERO,
            currency = currency,
            onConfirm = { amount ->
                onContribute(target.id, amount)
                contributeTarget = null
            },
            onDismiss = { contributeTarget = null },
        )
    }

    deleteTarget?.let { target ->
        SefineConfirmDialog(
            title = "Hapus target?",
            message = "Target ini akan dihapus permanen.",
            confirmLabel = "Hapus",
            onConfirm = { onDelete(target.id) },
            onDismiss = { deleteTarget = null },
        )
    }
}

/** List body for [GoalsSection]; see [ObligationsBody] for why it is split out. */
@Composable
private fun GoalsBody(
    goals: List<SavingsGoal>,
    loading: Boolean,
    busy: Boolean,
    currency: String,
    onContributeRequest: (SavingsGoal) -> Unit,
    onDeleteRequest: (SavingsGoal) -> Unit,
) {
    if (loading) {
        SefineCard { Text("Memuat…", style = SefineTheme.text.caption) }
        return
    }

    if (goals.isEmpty()) {
        SefineEmptyState(
            title = "Belum ada target",
            icon = Icons.Filled.Savings,
            hint = "Tetapkan target agar progres tabungan terlihat.",
        )
        return
    }

    SpacedColumn {
        goals.forEach { g ->
            val done = g.isCompleted || g.currentAmount >= g.targetAmount
            val percent = if (g.targetAmount.signum() <= 0) {
                0f
            } else {
                g.currentAmount.multiply(BigDecimal(100))
                    .divide(g.targetAmount, 1, java.math.RoundingMode.HALF_UP)
                    .toFloat()
                    .coerceIn(0f, 100f)
            }
            val remaining = (g.targetAmount - g.currentAmount).coerceAtLeast(BigDecimal.ZERO)

            SefineCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = SefineTheme.text.sectionTitle)
                        Text(
                            text = "${Money.formatCurrency(g.currentAmount, currency)} / " +
                                Money.formatCurrency(g.targetAmount, currency),
                            style = SefineTheme.text.tinyLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        g.targetDate?.let {
                            Text(
                                text = "target ${Money.formatDate(it)}",
                                style = SefineTheme.text.tinyLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (done) Badge("Tercapai", SefineTheme.colors.income)
                    Spacer(Modifier.width(6.dp))
                    ActionButton(
                        icon = Icons.Filled.Delete,
                        description = "Hapus",
                        enabled = !busy,
                        tint = MaterialTheme.colorScheme.error,
                        onClick = { onDeleteRequest(g) },
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(SefineShapes.pill),
                    color = if (done) SefineTheme.colors.income else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                if (!done) {
                    Text(
                        text = "Sisa ${Money.formatCurrency(remaining, currency)}",
                        style = SefineTheme.text.tinyLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    SefineTextButton(
                        text = "Tambah dana",
                        onClick = { onContributeRequest(g) },
                        enabled = !busy,
                        fullWidth = true,
                    )
                }
            }
        }
    }
}

/** Digits-only amount prompt used by "Tambah dana" and variable income receipts. */
@Composable
internal fun AmountPromptDialog(
    title: String,
    message: String,
    confirmLabel: String,
    initial: BigDecimal,
    currency: String,
    onConfirm: (BigDecimal) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(if (initial.signum() > 0) initial.toBigInteger().toString() else "") }
    val amount = text.toBigDecimalOrNull()
    val valid = amount != null && amount.signum() > 0

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = SefineTheme.text.sectionTitle) },
        text = {
            Column {
                Text(message, style = SefineTheme.text.caption)
                Spacer(Modifier.height(10.dp))
                SefineTextField(
                    value = text,
                    onValueChange = { input -> text = input.filter { it.isDigit() }.take(15) },
                    placeholder = "0",
                    prefix = if (currency == "IDR") "Rp" else "$currency ",
                    keyboardType = KeyboardType.Number,
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = { amount?.let(onConfirm) },
                enabled = valid,
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
