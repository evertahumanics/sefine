package com.evertahumanics.sefine.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.evertahumanics.sefine.core.format.Money
import com.evertahumanics.sefine.core.ui.component.SefineCard
import com.evertahumanics.sefine.core.ui.component.SefineIconButton
import com.evertahumanics.sefine.core.ui.component.SefineTextField
import com.evertahumanics.sefine.core.ui.theme.SefineShapes
import com.evertahumanics.sefine.core.ui.theme.SefineTheme
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/** Opening prompts, matching the web's `SUGGESTIONS`. */
private val SUGGESTIONS = listOf(
    "Berapa total saldo saya?",
    "Pengeluaran terbesar bulan ini",
    "Tagihan jatuh tempo dekat",
    "Pemasukan vs pengeluaran",
)

/**
 * The web's `/chat`: an assistant conversation over the org's own data.
 *
 * The reply arrives complete (the `ai-chat` function does not stream), so the
 * pending state is a typing indicator rather than incremental text.
 */
@Composable
fun ChatScreen(
    orgId: String,
    onBack: () -> Unit,
    viewModel: ChatViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var historyOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.start() }

    // Keep the newest bubble in view as the transcript grows.
    LaunchedEffect(state.messages.size, state.sending) {
        val target = state.messages.size - if (state.sending) 0 else 1
        if (target >= 0) listState.animateScrollToItem(target.coerceAtLeast(0))
    }

    Column(Modifier.fillMaxSize()) {
        // ---- header ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SefineIconButton(onClick = onBack, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Kembali",
                    modifier = Modifier.size(18.dp),
                )
            }
            Text("Asisten AI", style = SefineTheme.text.pageTitle, modifier = Modifier.weight(1f))
            SefineIconButton(onClick = { historyOpen = true }, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = "Riwayat percakapan",
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Box(Modifier.weight(1f)) {
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                state.messages.isEmpty() -> EmptyChat(onPick = { viewModel.send(it) })

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.messages) { message -> Bubble(message) }
                    if (state.sending) {
                        item { TypingIndicator() }
                    }
                }
            }
        }

        // ---- composer ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 16.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SefineTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = "Tulis pesan…",
                imeAction = ImeAction.Send,
                modifier = Modifier.weight(1f),
            )
            val canSend = input.isNotBlank() && !state.sending
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(SefineShapes.control)
                    .background(
                        if (canSend) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    )
                    .clickable(enabled = canSend) {
                        viewModel.send(input)
                        input = ""
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (state.sending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Kirim",
                        tint = if (canSend) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    if (historyOpen) {
        HistorySheet(
            conversations = state.conversations,
            onPick = {
                viewModel.openConversation(it)
                historyOpen = false
            },
            onNew = {
                viewModel.newConversation()
                historyOpen = false
            },
            onDismiss = { historyOpen = false },
        )
    }
}

@Composable
private fun EmptyChat(onPick: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Halo! Ada yang bisa saya bantu?", style = SefineTheme.text.value)
        Spacer(Modifier.height(16.dp))
        SUGGESTIONS.forEach { prompt ->
            SefineCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            ) {
                Text(
                    text = prompt,
                    style = SefineTheme.text.body,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(prompt) },
                )
            }
        }
    }
}

@Composable
private fun Bubble(message: ChatMessage) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    if (message.isUser) {
                        SefineShapes.glass
                    } else {
                        SefineShapes.glass
                    },
                )
                .background(
                    if (message.isUser) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        SefineTheme.colors.glassSubtle
                    },
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = message.text,
                style = SefineTheme.text.body,
                color = if (message.isUser) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        if (!message.isUser && message.tokens > 0) {
            Text(
                text = "${message.tokens} token",
                style = SefineTheme.text.tinyLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Three dots standing in for the reply that is still being generated. */
@Composable
private fun TypingIndicator() {
    Box(
        modifier = Modifier
            .clip(SefineShapes.glass)
            .background(SefineTheme.colors.glassSubtle)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = "•••",
            style = SefineTheme.text.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
