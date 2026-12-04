package com.evertahumanics.sefine.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.analysis.Analysis
import com.evertahumanics.sefine.core.analysis.MonthPoint
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.theme.SefineTheme

/**
 * "Analisis 6 bulan" — three past months of actuals and three projected ones,
 * with income and expense bars per month plus a surplus/deficit callout.
 */
@Composable
fun AnalysisSection(
    analysis: Analysis,
    currency: String,
    hideAmounts: Boolean,
) {
    SefineCard {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Insights,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text("Analisis 6 bulan", style = SefineTheme.text.sectionTitle)
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "3 bulan terakhir (aktual) dan 3 bulan ke depan (perkiraan).",
                style = SefineTheme.text.tinyLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            val allMonths = analysis.past + analysis.future
            // One scale for both halves so the bars are comparable across the divider.
            val maxValue = allMonths
                .flatMap { listOf(it.income, it.expense) }
                .maxOrNull() ?: java.math.BigDecimal.ZERO

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                allMonths.forEach { month ->
                    MonthBars(month = month, maxValue = maxValue, hideAmounts = hideAmounts, currency = currency)
                }
            }

            Spacer(Modifier.height(14.dp))
            SurplusCallout(analysis = analysis, currency = currency, hideAmounts = hideAmounts)
        }
    }
}

@Composable
private fun MonthBars(
    month: MonthPoint,
    maxValue: java.math.BigDecimal,
    hideAmounts: Boolean,
    currency: String,
) {
    val scale = if (maxValue.signum() > 0) maxValue.toDouble() else 1.0

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "${month.label}${if (month.future) "*" else ""}",
            style = SefineTheme.text.caption,
            color = if (month.future) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onBackground
            },
            modifier = Modifier.size(width = 34.dp, height = 18.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Bar(
                fraction = (month.income.toDouble() / scale).toFloat(),
                color = SefineTheme.colors.income,
            )
            Bar(
                fraction = (month.expense.toDouble() / scale).toFloat(),
                color = SefineTheme.colors.expense,
            )
        }
    }

    // Amounts sit on their own line so the bars keep a consistent width.
    Text(
        text = buildString {
            append(if (hideAmounts) "••••" else Money.formatCompactCurrency(month.income, currency))
            append(" masuk · ")
            append(if (hideAmounts) "••••" else Money.formatCompactCurrency(month.expense, currency))
            append(" keluar")
        },
        style = SefineTheme.text.tinyLabel,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 34.dp, bottom = 6.dp),
    )
}

@Composable
private fun Bar(fraction: Float, color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(5.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(color),
        )
    }
}

/** Surplus/deficit over the projected window, coloured by sign. */
@Composable
private fun SurplusCallout(
    analysis: Analysis,
    currency: String,
    hideAmounts: Boolean,
) {
    val surplus = analysis.futureSurplus
    val positive = surplus.signum() >= 0
    val accent = if (positive) SefineTheme.colors.income else SefineTheme.colors.expense
    val container = if (positive) {
        SefineTheme.colors.incomeContainer
    } else {
        SefineTheme.colors.expenseContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.4.dp))
            .background(container)
            .padding(12.dp),
    ) {
        Text(
            text = if (positive) "Perkiraan surplus 3 bulan" else "Perkiraan defisit 3 bulan",
            style = SefineTheme.text.tinyLabel,
            color = accent,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (hideAmounts) "••••••" else Money.formatCurrency(surplus, currency),
            style = SefineTheme.text.value,
            color = accent,
        )
        Text(
            text = buildString {
                append("Masuk ")
                append(if (hideAmounts) "••••" else Money.formatCompactCurrency(analysis.futureIncome, currency))
                append(" · keluar ")
                append(if (hideAmounts) "••••" else Money.formatCompactCurrency(analysis.futureNeed, currency))
            },
            style = SefineTheme.text.tinyLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
