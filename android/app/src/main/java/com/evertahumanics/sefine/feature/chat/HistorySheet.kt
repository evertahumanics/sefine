package com.evertahumanics.sefine.feature.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.evertahumanics.sefine.core.data.AiConversation
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.ui.component.SefineButtonSize
import com.evertahumanics.sefine.core.ui.component.SefineButtonVariant
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineEmptyState
import com.evertahumanics.sefine.core.ui.component.SefineTextButton
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

/**
 * The web's "Riwayat percakapan" sheet: previous conversations plus a button to
 * start a new one. There is no delete — the web has none either.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistorySheet(
    conversations: List<AiConversation>,
    onPick: (String) -> Unit,
    onNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Riwayat percakapan", style = SefineTheme.text.pageTitle)
            Spacer(Modifier.height(4.dp))

            SefineTextButton(
                text = "Percakapan baru",
                onClick = onNew,
                variant = SefineButtonVariant.Outline,
                size = SefineButtonSize.Form,
                fullWidth = true,
            )

            if (conversations.isEmpty()) {
                SefineEmptyState(title = "Belum ada riwayat.")
                return@Column
            }

            conversations.forEach { conversation ->
                SefineCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(conversation.id) },
                    ) {
                        Text(
                            text = conversation.title?.takeIf { it.isNotBlank() } ?: "(tanpa judul)",
                            style = SefineTheme.text.sectionTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        conversation.updatedAt?.let { instant ->
                            val date = instant.toLocalDateTime(TimeZone.currentSystemDefault()).date
                            Text(
                                text = Money.formatRelativeDay(
                                    date,
                                    Clock.System.todayIn(TimeZone.currentSystemDefault()),
                                ),
                                style = SefineTheme.text.tinyLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
