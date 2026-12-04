package com.evertahumanics.sefine.feature.keuangan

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
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.data.AccountBalance
import com.evertahumanics.sefine.core.data.Bill
import com.evertahumanics.sefine.core.data.Category
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import java.math.BigDecimal
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

// ===================== shared field widgets =====================

/**
 * Failure text shown inside a sheet. A sheet covers the page, so an error
 * rendered on the page behind it would be invisible — the web shows it here
 * for the same reason.
 */
@Composable
private fun SheetError(message: String?) {
    if (message == null) return
    Text(
        text = message,
        style = SefineTheme.text.caption,
        color = MaterialTheme.colorScheme.error,
    )
}

/** Dropdown over `(wireValue to label)` pairs — the web's `Picker`. */
@Composable
internal fun OptionPicker(
    label: String?,
    value: String?,
    options: List<Pair<String, String>>,
    placeholder: String,
    onChange: (String?) -> Unit,
    allowNone: Boolean = false,
    noneLabel: String = "Tanpa",
) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == value }?.second

    Column(Modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                text = label,
                style = SefineTheme.text.sectionTitle,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SefineShapes.control)
                    .clickable { open = true }
                    .padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = current ?: placeholder,
                    style = SefineTheme.text.body,
                    color = if (current == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                if (allowNone) {
                    DropdownMenuItem(
                        text = { Text(noneLabel, style = SefineTheme.text.body) },
                        onClick = {
                            onChange(null)
                            open = false
                        },
                    )
                }
                options.forEach { (wire, text) ->
                    DropdownMenuItem(
                        text = { Text(text, style = SefineTheme.text.body) },
                        onClick = {
                            onChange(wire)
                            open = false
                        },
                    )
                }
            }
        }
    }
}

/** A tappable date row backed by Material's date picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateField(
    label: String,
    value: LocalDate?,
    onChange: (LocalDate?) -> Unit,
    allowClear: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        Text(label, style = SefineTheme.text.sectionTitle, modifier = Modifier.padding(bottom = 6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SefineShapes.control)
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Event,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = value?.let { Money.formatDate(it) } ?: "Pilih tanggal",
                style = SefineTheme.text.body,
                color = if (value == null) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f),
            )
            if (allowClear && value != null) {
                TextButton(onClick = { onChange(null) }) {
                    Text("Kosongkan", style = SefineTheme.text.tinyLabel)
                }
            }
        }
    }

    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = value
                ?.atStartOfDayIn(TimeZone.UTC)
                ?.toEpochMilliseconds(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        // The picker returns UTC midnight; read it back in UTC so
                        // the calendar day does not shift by the device offset.
                        onChange(
                            Instant.fromEpochMilliseconds(millis)
                                .toLocalDateTime(TimeZone.UTC)
                                .date,
                        )
                    }
                    open = false
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { open = false }) { Text("Batal") }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

/** Digits-only money field; amounts are whole units, as on the web. */
@Composable
private fun MoneyField(
    label: String,
    value: BigDecimal,
    onChange: (BigDecimal) -> Unit,
    currency: String,
    placeholder: String = "0",
) {
    var text by remember {
        mutableStateOf(if (value.signum() > 0) value.toBigInteger().toString() else "")
    }
    SefineTextField(
        value = text,
        onValueChange = { input ->
            text = input.filter { it.isDigit() }.take(15)
            onChange(text.toBigDecimalOrNull() ?: BigDecimal.ZERO)
        },
        label = label,
        placeholder = placeholder,
        prefix = if (currency == "IDR") "Rp" else "$currency ",
        keyboardType = KeyboardType.Number,
    )
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
) {
    SefineTextField(
        value = value,
        onValueChange = { input -> onChange(input.filter { it.isDigit() }.take(3)) },
        label = label,
        placeholder = placeholder,
        keyboardType = KeyboardType.Number,
    )
}

// ===================== edit bill sheet =====================

/**
 * Edit a bill's underlying record — one save updates the whole series, since
 * every projected occurrence on the Keuangan screen derives from this row.
 * Mirrors the web's `EditBillSheet`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditBillSheet(
    bill: Bill?,
    accounts: List<AccountBalance>,
    categories: List<Category>,
    currency: String,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (Bill, ObligationDraft) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Reset the draft whenever a different bill is opened.
    var draft by remember(bill?.id) {
        mutableStateOf(
            if (bill == null) {
                ObligationDraft()
            } else {
                ObligationDraft(
                    name = bill.name,
                    amount = bill.amount,
                    accountId = bill.accountId,
                    categoryId = bill.categoryId,
                    frequency = bill.frequency,
                    startDate = bill.nextDueDate,
                    endDate = bill.endDate,
                )
            },
        )
    }

    val accountOptions = accounts.map { it.id to it.name }
    val categoryOptions = categories.map { it.id to it.name }
    val freqOptions = FREQ_LABELS.entries.map { it.key to it.value }

    val valid = bill != null && draft.name.isNotBlank() &&
        draft.amount.signum() > 0 && draft.accountId != null

    if (bill == null) return

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Edit tagihan", style = SefineTheme.text.pageTitle)
            Text(
                text = "Perubahan berlaku untuk seluruh tagihan ini — termasuk proyeksi bulan-bulan berikutnya.",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SefineTextField(
                value = draft.name,
                onValueChange = { draft = draft.copy(name = it) },
                label = "Nama",
                placeholder = "cth. Listrik PLN",
            )
            MoneyField(
                label = "Nominal",
                value = draft.amount,
                onChange = { draft = draft.copy(amount = it) },
                currency = currency,
            )
            OptionPicker(
                label = "Akun pembayaran",
                value = draft.accountId,
                options = accountOptions,
                placeholder = "Pilih akun",
                onChange = { draft = draft.copy(accountId = it) },
            )
            OptionPicker(
                label = "Kategori (opsional)",
                value = draft.categoryId,
                options = categoryOptions,
                placeholder = "Tanpa kategori",
                allowNone = true,
                noneLabel = "Tanpa kategori",
                onChange = { draft = draft.copy(categoryId = it) },
            )
            OptionPicker(
                label = "Frekuensi",
                value = draft.frequency,
                options = freqOptions,
                placeholder = "Bulanan",
                onChange = { draft = draft.copy(frequency = it ?: "monthly") },
            )
            DateField(
                label = "Jatuh tempo",
                value = draft.startDate,
                onChange = { draft = draft.copy(startDate = it) },
            )
            DateField(
                label = "Berakhir (opsional)",
                value = draft.endDate,
                onChange = { draft = draft.copy(endDate = it) },
            )

            SheetError(error)

            SefineTextButton(
                text = "Simpan",
                onClick = { onSubmit(bill, draft) },
                size = SefineButtonSize.Form,
                fullWidth = true,
                enabled = valid && !busy,
                loading = busy,
            )
        }
    }
}

// ===================== obligation sheet =====================

/**
 * Mirrors the web's `AddObligationSheet`: pick one of three kinds, then fill the
 * fields for that kind. The kind buttons come first because they change which
 * fields exist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ObligationSheet(
    accounts: List<AccountBalance>,
    categories: List<Category>,
    currency: String,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (ObligationKind, ObligationDraft) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var kind by remember { mutableStateOf(ObligationKind.Bill) }
    var draft by remember { mutableStateOf(ObligationDraft()) }
    var principalText by remember { mutableStateOf("") }
    var termText by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf("") }

    val accountOptions = accounts.map { it.id to it.name }
    val categoryOptions = categories.map { it.id to it.name }
    val freqOptions = FREQ_LABELS.entries.map { it.key to it.value }

    val valid = when (kind) {
        ObligationKind.Bill ->
            draft.name.isNotBlank() && draft.amount.signum() > 0 && draft.accountId != null
        ObligationKind.Installment ->
            draft.name.isNotBlank() && principalText.toBigDecimalOrNull()?.signum() == 1 &&
                termText.toIntOrNull() != null && (termText.toIntOrNull() ?: 0) > 0 &&
                draft.amount.signum() > 0
        ObligationKind.Loan -> principalText.toBigDecimalOrNull()?.signum() == 1
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Tambah kewajiban", style = SefineTheme.text.pageTitle)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KindButton(
                    label = "Tagihan",
                    icon = Icons.Filled.Event,
                    selected = kind == ObligationKind.Bill,
                    modifier = Modifier.weight(1f),
                    onClick = { kind = ObligationKind.Bill },
                )
                KindButton(
                    label = "Cicilan",
                    icon = Icons.Filled.SwapHoriz,
                    selected = kind == ObligationKind.Installment,
                    modifier = Modifier.weight(1f),
                    onClick = { kind = ObligationKind.Installment },
                )
                KindButton(
                    label = "Pinjaman",
                    icon = Icons.Filled.Paid,
                    selected = kind == ObligationKind.Loan,
                    modifier = Modifier.weight(1f),
                    onClick = { kind = ObligationKind.Loan },
                )
            }

            when (kind) {
                ObligationKind.Bill -> {
                    SefineTextField(
                        value = draft.name,
                        onValueChange = { draft = draft.copy(name = it) },
                        label = "Nama",
                        placeholder = "cth. Listrik PLN",
                    )
                    MoneyField(
                        label = "Nominal",
                        value = draft.amount,
                        onChange = { draft = draft.copy(amount = it) },
                        currency = currency,
                    )
                    OptionPicker(
                        label = "Akun pembayaran",
                        value = draft.accountId,
                        options = accountOptions,
                        placeholder = "Pilih akun",
                        onChange = { draft = draft.copy(accountId = it) },
                    )
                    OptionPicker(
                        label = "Kategori (opsional)",
                        value = draft.categoryId,
                        options = categoryOptions,
                        placeholder = "Tanpa kategori",
                        allowNone = true,
                        noneLabel = "Tanpa kategori",
                        onChange = { draft = draft.copy(categoryId = it) },
                    )
                    OptionPicker(
                        label = "Frekuensi",
                        value = draft.frequency,
                        options = freqOptions,
                        placeholder = "Bulanan",
                        onChange = { draft = draft.copy(frequency = it ?: "monthly") },
                    )
                    DateField(
                        label = "Mulai",
                        value = draft.startDate,
                        onChange = { draft = draft.copy(startDate = it) },
                    )
                    // A one-off bill has no end date — it is a single occurrence.
                    if (draft.frequency != "once") {
                        DateField(
                            label = "Berakhir (opsional)",
                            value = draft.endDate,
                            onChange = { draft = draft.copy(endDate = it) },
                        )
                    }
                }

                ObligationKind.Installment -> {
                    SefineTextField(
                        value = draft.name,
                        onValueChange = { draft = draft.copy(name = it) },
                        label = "Nama",
                        placeholder = "cth. Motor",
                    )
                    SefineTextField(
                        value = draft.counterparty.orEmpty(),
                        onValueChange = { draft = draft.copy(counterparty = it) },
                        label = "Pihak (opsional)",
                        placeholder = "cth. Adira",
                    )
                    SefineTextField(
                        value = principalText,
                        onValueChange = { principalText = it.filter { c -> c.isDigit() }.take(15) },
                        label = "Pokok",
                        placeholder = "0",
                        prefix = if (currency == "IDR") "Rp" else "$currency ",
                        keyboardType = KeyboardType.Number,
                    )
                    NumberField(
                        label = "Tenor (bulan)",
                        value = termText,
                        onChange = { termText = it },
                        placeholder = "12",
                    )
                    MoneyField(
                        label = "Nominal per cicilan",
                        value = draft.amount,
                        onChange = { draft = draft.copy(amount = it) },
                        currency = currency,
                    )
                    OptionPicker(
                        label = "Akun pembayaran",
                        value = draft.accountId,
                        options = accountOptions,
                        placeholder = "Pilih akun",
                        allowNone = true,
                        noneLabel = "Tanpa akun",
                        onChange = { draft = draft.copy(accountId = it) },
                    )
                }

                ObligationKind.Loan -> {
                    OptionPicker(
                        label = "Arah",
                        value = draft.direction,
                        options = listOf("borrowed" to "Dipinjam (kita berutang)", "lent" to "Meminjamkan"),
                        placeholder = "Dipinjam",
                        onChange = { draft = draft.copy(direction = it ?: "borrowed") },
                    )
                    SefineTextField(
                        value = draft.counterparty.orEmpty(),
                        onValueChange = { draft = draft.copy(counterparty = it) },
                        label = "Pihak (opsional)",
                        placeholder = "cth. Budi",
                    )
                    SefineTextField(
                        value = principalText,
                        onValueChange = { principalText = it.filter { c -> c.isDigit() }.take(15) },
                        label = "Pokok",
                        placeholder = "0",
                        prefix = if (currency == "IDR") "Rp" else "$currency ",
                        keyboardType = KeyboardType.Number,
                    )
                    NumberField(
                        label = "Tenor (bulan, opsional)",
                        value = termText,
                        onChange = { termText = it },
                        placeholder = "12",
                    )
                    SefineTextField(
                        value = rateText,
                        onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' }.take(6) },
                        label = "Bunga %/tahun (opsional)",
                        placeholder = "0",
                        keyboardType = KeyboardType.Decimal,
                    )
                    OptionPicker(
                        label = "Akun (opsional)",
                        value = draft.accountId,
                        options = accountOptions,
                        placeholder = "Tanpa akun",
                        allowNone = true,
                        noneLabel = "Tanpa akun",
                        onChange = { draft = draft.copy(accountId = it) },
                    )
                }
            }

            SheetError(error)

            SefineTextButton(
                text = "Simpan",
                onClick = {
                    val principal = principalText.toBigDecimalOrNull() ?: BigDecimal.ZERO
                    val rate = rateText.toBigDecimalOrNull()
                    val term = termText.toIntOrNull() ?: 0
                    // Installments reuse `amount` for the per-month figure and
                    // carry the principal separately; the create call reads both.
                    onSubmit(
                        kind,
                        draft.copy(
                            principal = if (kind == ObligationKind.Bill) draft.amount else principal,
                            termMonths = term,
                            interestRate = rate,
                        ),
                    )
                },
                size = SefineButtonSize.Form,
                fullWidth = true,
                enabled = valid && !busy,
                loading = busy,
            )
        }
    }
}

@Composable
private fun KindButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    SefineCard(
        modifier = modifier,
        variant = if (selected) {
            com.evertahumanics.sefine.core.ui.component.GlassVariant.Strong
        } else {
            com.evertahumanics.sefine.core.ui.component.GlassVariant.Subtle
        },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp),
            )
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
}

// ===================== recurring income sheet =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IncomeSheet(
    accounts: List<AccountBalance>,
    categories: List<Category>,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (IncomeDraft) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember { mutableStateOf(IncomeDraft()) }
    val currency = accounts.firstOrNull()?.currency ?: "IDR"
    val valid = draft.name.isNotBlank() && draft.amount.signum() > 0 && draft.accountId != null

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Tambah pendapatan berulang", style = SefineTheme.text.pageTitle)

            SefineTextField(
                value = draft.name,
                onValueChange = { draft = draft.copy(name = it) },
                label = "Nama",
                placeholder = "cth. Gaji bulanan",
            )
            MoneyField(
                label = "Nominal",
                value = draft.amount,
                onChange = { draft = draft.copy(amount = it) },
                currency = currency,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Nominal bisa berubah", style = SefineTheme.text.sectionTitle)
                    Text(
                        text = "Jika aktif, nominal diminta setiap kali diterima.",
                        style = SefineTheme.text.tinyLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = draft.isAmountVariable,
                    onCheckedChange = { draft = draft.copy(isAmountVariable = it) },
                )
            }

            OptionPicker(
                label = "Masuk ke akun",
                value = draft.accountId,
                options = accounts.map { it.id to it.name },
                placeholder = "Pilih akun",
                onChange = { draft = draft.copy(accountId = it) },
            )
            OptionPicker(
                label = "Kategori (opsional)",
                value = draft.categoryId,
                options = categories.map { it.id to it.name },
                placeholder = "Tanpa kategori",
                allowNone = true,
                noneLabel = "Tanpa kategori",
                onChange = { draft = draft.copy(categoryId = it) },
            )
            OptionPicker(
                label = "Frekuensi",
                value = draft.frequency,
                options = FREQ_LABELS.entries.map { it.key to it.value },
                placeholder = "Bulanan",
                onChange = { draft = draft.copy(frequency = it ?: "monthly") },
            )
            DateField(
                label = "Mulai",
                value = draft.startDate,
                onChange = { draft = draft.copy(startDate = it) },
            )
            if (draft.frequency != "once") {
                DateField(
                    label = "Berakhir (opsional)",
                    value = draft.endDate,
                    onChange = { draft = draft.copy(endDate = it) },
                )
            }

            SheetError(error)

            SefineTextButton(
                text = "Simpan",
                onClick = { onSubmit(draft) },
                size = SefineButtonSize.Form,
                fullWidth = true,
                enabled = valid && !busy,
                loading = busy,
            )
        }
    }
}

// ===================== budget sheet =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BudgetSheet(
    categories: List<Category>,
    currency: String,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (name: String?, categoryId: String?, period: String, amount: BigDecimal) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<String?>(null) }
    var period by remember { mutableStateOf("monthly") }
    var amount by remember { mutableStateOf(BigDecimal.ZERO) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Tambah anggaran", style = SefineTheme.text.pageTitle)
            SefineTextField(
                value = name,
                onValueChange = { name = it },
                label = "Nama (opsional)",
                placeholder = "cth. Belanja bulanan",
            )
            OptionPicker(
                label = "Kategori",
                value = categoryId,
                options = categories.map { it.id to it.name },
                placeholder = "Keseluruhan",
                allowNone = true,
                noneLabel = "Keseluruhan (semua pengeluaran)",
                onChange = { categoryId = it },
            )
            OptionPicker(
                label = "Periode",
                value = period,
                options = BUDGET_PERIODS,
                placeholder = "Bulanan",
                onChange = { period = it ?: "monthly" },
            )
            MoneyField(
                label = "Batas",
                value = amount,
                onChange = { amount = it },
                currency = currency,
            )
            SheetError(error)

            SefineTextButton(
                text = "Simpan",
                onClick = {
                    onSubmit(name.trim().takeIf { it.isNotBlank() }, categoryId, period, amount)
                },
                size = SefineButtonSize.Form,
                fullWidth = true,
                enabled = amount.signum() > 0 && !busy,
                loading = busy,
            )
        }
    }
}

// ===================== goal sheet =====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalSheet(
    currency: String,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (name: String, target: BigDecimal, targetDate: LocalDate?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(BigDecimal.ZERO) }
    var targetDate by remember { mutableStateOf<LocalDate?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Tambah target", style = SefineTheme.text.pageTitle)
            SefineTextField(
                value = name,
                onValueChange = { name = it },
                label = "Nama",
                placeholder = "cth. Dana darurat",
            )
            MoneyField(
                label = "Target",
                value = target,
                onChange = { target = it },
                currency = currency,
            )
            DateField(
                label = "Tanggal target (opsional)",
                value = targetDate,
                onChange = { targetDate = it },
            )
            SheetError(error)

            SefineTextButton(
                text = "Simpan",
                onClick = { onSubmit(name.trim(), target, targetDate) },
                size = SefineButtonSize.Form,
                fullWidth = true,
                enabled = name.isNotBlank() && target.signum() > 0 && !busy,
                loading = busy,
            )
        }
    }
}
