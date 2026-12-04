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
import com.evertahumanics.sefine.core.data.Category
import com.evertahumanics.sefine.core.data.Transaction
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import java.math.BigDecimal
import kotlinx.datetime.LocalDate

/**
 * Edit sheet for an existing transaction. Only the fields the `update_transaction`
 * RPC accepts are editable — account and type are fixed after creation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTransactionSheet(
    transaction: Transaction,
    categories: List<Category>,
    currency: String,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (amount: BigDecimal, categoryId: String?, description: String?, date: LocalDate) -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var amountText by remember {
        // Show whole units, the way the amount is displayed everywhere else.
        mutableStateOf(
            transaction.amount.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString(),
        )
    }
    var categoryId by remember { mutableStateOf(transaction.category?.id) }
    var description by remember { mutableStateOf(transaction.description.orEmpty()) }

    val parsed = amountText.toBigDecimalOrNull()
    val canSave = parsed != null && parsed.signum() > 0 && !saving
    val relevant = categories.filter { it.type == transaction.type }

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
            Text("Ubah transaksi", style = SefineTheme.text.pageTitle)

            Text(
                text = listOfNotNull(
                    transaction.account?.name,
                    typeLabel(transaction.type),
                ).joinToString(" · "),
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SefineTextField(
                value = amountText,
                onValueChange = { input -> amountText = input.filter { it.isDigit() }.take(15) },
                label = "Jumlah",
                prefix = if (currency == "IDR") "Rp" else "$currency ",
                keyboardType = KeyboardType.Number,
                enabled = !saving,
            )

            parsed?.let {
                Text(
                    text = Money.formatCurrency(it, currency),
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (transaction.type != "transfer") {
                Text(
                    text = "Kategori",
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChoiceRow(
                        text = "Tanpa kategori",
                        selected = categoryId == null,
                        enabled = !saving,
                        onClick = { categoryId = null },
                    )
                    relevant.forEach { category ->
                        ChoiceRow(
                            text = category.name,
                            selected = categoryId == category.id,
                            enabled = !saving,
                            onClick = { categoryId = category.id },
                        )
                    }
                }
            }

            SefineTextField(
                value = description,
                onValueChange = { description = it },
                label = "Catatan",
                enabled = !saving,
                singleLine = false,
                minLines = 2,
                imeAction = ImeAction.Done,
            )

            Text(
                text = "Tanggal: ${Money.toYmd(transaction.transactionDate)}",
                style = SefineTheme.text.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SefineTextButton(
                    text = "Hapus",
                    onClick = onDelete,
                    variant = SefineButtonVariant.Destructive,
                    size = SefineButtonSize.Form,
                    modifier = Modifier.weight(1f),
                    enabled = !saving,
                )
                SefineTextButton(
                    text = "Simpan",
                    onClick = {
                        val amount = parsed ?: return@SefineTextButton
                        onSave(
                            amount,
                            categoryId,
                            description.takeIf { it.isNotBlank() },
                            transaction.transactionDate,
                        )
                    },
                    size = SefineButtonSize.Form,
                    modifier = Modifier.weight(1f),
                    enabled = canSave,
                    loading = saving,
                )
            }
        }
    }
}

@Composable
private fun ChoiceRow(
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

private fun typeLabel(type: String): String = when (type) {
    "income" -> "Pemasukan"
    "expense" -> "Pengeluaran"
    "transfer_debit" -> "Transfer keluar"
    "transfer_credit" -> "Transfer masuk"
    else -> type
}
