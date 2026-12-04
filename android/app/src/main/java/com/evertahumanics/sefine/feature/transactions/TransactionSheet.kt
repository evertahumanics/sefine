package com.evertahumanics.sefine.feature.transactions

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.data.AccountBalance
import com.evertahumanics.sefine.core.data.Category
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import java.math.BigDecimal
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/**
 * Quick-add / edit transaction sheet.
 *
 * Amounts are entered in whole Rupiah (the web's UX) and parsed straight into a
 * BigDecimal — never through Double.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionSheet(
    accounts: List<AccountBalance>,
    categories: List<Category>,
    currency: String,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        type: String,
        amount: BigDecimal,
        accountId: String,
        toAccountId: String?,
        categoryId: String?,
        description: String?,
        date: LocalDate,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var type by remember { mutableStateOf("expense") }
    var amountText by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var toAccountId by remember { mutableStateOf(accounts.drop(1).firstOrNull()?.id) }
    var categoryId by remember { mutableStateOf<String?>(null) }
    var description by remember { mutableStateOf("") }
    var date by remember {
        mutableStateOf(Clock.System.todayIn(TimeZone.currentSystemDefault()))
    }

    val parsedAmount = amountText.toBigDecimalOrNull()
    val relevantCategories = categories.filter { it.type == type }
    val canSubmit = parsedAmount != null && parsedAmount.signum() > 0 &&
        accountId != null && !saving &&
        (type != "transfer" || (toAccountId != null && toAccountId != accountId))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = SefineShapes.glass,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Catat transaksi", style = SefineTheme.text.pageTitle)

            // Type segmented control
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("expense" to "Pengeluaran", "income" to "Pemasukan", "transfer" to "Transfer")
                    .forEach { (value, label) ->
                        SefineTextButton(
                            text = label,
                            onClick = {
                                type = value
                                categoryId = null
                            },
                            variant = if (type == value) {
                                SefineButtonVariant.Default
                            } else {
                                SefineButtonVariant.Outline
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
            }

            SefineTextField(
                value = amountText,
                onValueChange = { input ->
                    // Digits only; the field is whole Rupiah.
                    amountText = input.filter { it.isDigit() }.take(15)
                },
                label = "Jumlah",
                placeholder = "0",
                prefix = if (currency == "IDR") "Rp" else "$currency ",
                keyboardType = KeyboardType.Number,
                enabled = !saving,
            )

            // Show the formatted value so grouping mistakes are obvious while typing.
            parsedAmount?.let { parsed ->
                Text(
                    text = Money.formatCurrency(parsed, currency),
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            PickerRow(
                label = if (type == "transfer") "Dari rekening" else "Rekening",
                options = accounts.map { it.id to it.name },
                selected = accountId,
                enabled = !saving,
                onSelect = { accountId = it },
            )

            if (type == "transfer") {
                PickerRow(
                    label = "Ke rekening",
                    options = accounts.filter { it.id != accountId }.map { it.id to it.name },
                    selected = toAccountId,
                    enabled = !saving,
                    onSelect = { toAccountId = it },
                )
            } else {
                PickerRow(
                    label = "Kategori (opsional)",
                    options = relevantCategories.map { it.id to it.name },
                    selected = categoryId,
                    enabled = !saving,
                    onSelect = { categoryId = it },
                    allowNone = true,
                )
            }

            SefineTextField(
                value = description,
                onValueChange = { description = it },
                label = "Catatan (opsional)",
                enabled = !saving,
                singleLine = false,
                minLines = 2,
                imeAction = ImeAction.Done,
            )

            Text(
                text = "Tanggal: ${Money.toYmd(date)} (hari ini)",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SefineTextButton(
                    text = "Batal",
                    onClick = onDismiss,
                    variant = SefineButtonVariant.Outline,
                    size = SefineButtonSize.Form,
                    modifier = Modifier.weight(1f),
                )
                SefineTextButton(
                    text = "Simpan",
                    onClick = {
                        val amount = parsedAmount ?: return@SefineTextButton
                        val account = accountId ?: return@SefineTextButton
                        onSubmit(
                            type,
                            amount,
                            account,
                            if (type == "transfer") toAccountId else null,
                            categoryId,
                            description.takeIf { it.isNotBlank() },
                            date,
                        )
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

/** A simple labelled choice list rendered as full-width tap targets. */
@Composable
private fun PickerRow(
    label: String,
    options: List<Pair<String, String>>,
    selected: String?,
    enabled: Boolean,
    onSelect: (String?) -> Unit,
    allowNone: Boolean = false,
) {
    Column {
        Text(
            text = label,
            style = SefineTheme.text.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))

        if (options.isEmpty()) {
            Text(
                text = "Belum ada pilihan.",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (allowNone) {
                ChoiceChip(
                    text = "Tanpa kategori",
                    selected = selected == null,
                    enabled = enabled,
                    onClick = { onSelect(null) },
                )
            }
            options.forEach { (id, name) ->
                ChoiceChip(
                    text = name,
                    selected = selected == id,
                    enabled = enabled,
                    onClick = { onSelect(id) },
                )
            }
        }
    }
}

@Composable
private fun ChoiceChip(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SefineShapes.control)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            style = SefineTheme.text.body,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onBackground
            },
        )
    }
}
