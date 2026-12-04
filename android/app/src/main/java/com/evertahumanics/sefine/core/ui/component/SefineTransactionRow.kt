package com.evertahumanics.sefine.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.data.Transaction
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * One ledger row: a type-coloured circular icon, a title, an account · category
 * subtitle, and the signed amount.
 *
 * Sign convention follows the ledger: income is `+`, expense is `-`, and a
 * transfer debit moves money out of the source account, so it reads `-` here.
 */
@Composable
fun SefineTransactionRow(
    transaction: Transaction,
    hideAmounts: Boolean,
    currency: String = "IDR",
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = SefineTheme.colors

    val (icon, tint, container) = when (transaction.type) {
        "income" -> Triple(Icons.Filled.ArrowDownward, colors.income, colors.incomeContainer)
        "expense" -> Triple(Icons.Filled.ArrowUpward, colors.expense, colors.expenseContainer)
        else -> Triple(
            Icons.Filled.SwapHoriz,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        )
    }

    val signedAmount = when (transaction.type) {
        "income" -> "+"
        else -> "-"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(SefineShapes.glass)
            .background(colors.glass)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }

        Column(Modifier.weight(1f)) {
            Text(
                text = transaction.description?.takeIf { it.isNotBlank() }
                    ?: transaction.category?.name
                    ?: defaultTitle(transaction.type),
                style = SefineTheme.text.sectionTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                transaction.account?.name,
                transaction.category?.name?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = SefineTheme.text.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Text(
            text = if (hideAmounts) {
                "••••••"
            } else {
                "$signedAmount${Money.formatCurrency(transaction.amount, currency)}"
            },
            style = SefineTheme.text.amount,
            color = if (transaction.type == "income") colors.income else Color.Unspecified,
        )
    }
}

private fun defaultTitle(type: String): String = when (type) {
    "income" -> "Pemasukan"
    "expense" -> "Pengeluaran"
    else -> "Transfer"
}
