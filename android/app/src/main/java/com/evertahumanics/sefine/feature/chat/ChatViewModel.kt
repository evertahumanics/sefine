package com.evertahumanics.sefine.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.evertahumanics.sefine.core.data.AiConversation
import com.evertahumanics.sefine.core.data.SefineRepository
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One rendered bubble. `tokens` is shown only on assistant replies. */
data class ChatMessage(
    val role: String,
    val text: String,
    val tokens: Long = 0,
) {
    val isUser: Boolean get() = role == "user"
}

/**
 * Drives the AI chat. History lives in Postgres (`ai_conversations` /
 * `ai_messages`), written server-side by the `ai-chat` function, so the app only
 * has to read it back — no local persistence.
 */
class ChatViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    data class State(
        val loading: Boolean = true,
        val sending: Boolean = false,
        val error: String? = null,
        val messages: List<ChatMessage> = emptyList(),
        val conversations: List<AiConversation> = emptyList(),
        val conversationId: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Loads the newest conversation and its messages, matching the web on mount. */
    fun start() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.loadAiConversations() }
                .onSuccess { conversations ->
                    val latest = conversations.firstOrNull()
                    val messages = if (latest == null) {
                        emptyList()
                    } else {
                        runCatching { repo.loadAiMessages(latest.id) }.getOrDefault(emptyList())
                            .map { ChatMessage(role = it.role, text = it.text) }
                    }
                    _state.update {
                        it.copy(
                            loading = false,
                            conversations = conversations,
                            conversationId = latest?.id,
                            messages = messages,
                        )
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(loading = false, error = message(e)) }
                }
        }
    }

    fun openConversation(id: String) {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.loadAiMessages(id) }
                .onSuccess { rows ->
                    _state.update {
                        it.copy(
                            loading = false,
                            conversationId = id,
                            messages = rows.map { m -> ChatMessage(role = m.role, text = m.text) },
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = message(e)) } }
        }
    }

    /** Drops the local transcript; the next send starts a fresh conversation. */
    fun newConversation() {
        _state.update { it.copy(conversationId = null, messages = emptyList(), error = null) }
    }

    /**
     * Optimistically appends the user's bubble, then the assistant's. A failed
     * turn becomes an assistant bubble carrying the error, like the web's `⚠️`
     * message — the transcript should still show what was attempted.
     */
    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _state.value.sending) return

        _state.update {
            it.copy(
                sending = true,
                error = null,
                messages = it.messages + ChatMessage(role = "user", text = trimmed),
            )
        }
        viewModelScope.launch {
            val conversationId = _state.value.conversationId
            runCatching { repo.sendAiChat(trimmed, conversationId) }
                .onSuccess { reply ->
                    _state.update {
                        it.copy(
                            sending = false,
                            conversationId = reply.conversationId ?: it.conversationId,
                            messages = it.messages + ChatMessage(
                                role = "assistant",
                                text = reply.reply,
                                tokens = reply.usage?.total ?: 0,
                            ),
                        )
                    }
                    // A new conversation now exists, so the history list changed.
                    runCatching { repo.loadAiConversations() }
                        .onSuccess { list -> _state.update { it.copy(conversations = list) } }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            sending = false,
                            messages = it.messages + ChatMessage(
                                role = "assistant",
                                text = "⚠️ ${message(e)}",
                            ),
                        )
                    }
                }
        }
    }

    /**
     * Plain connectivity wording only when there is genuinely no connection.
     * ktor's timeout exceptions extend [IOException], so treating every
     * IOException as "check your connection" would hide a slow assistant behind
     * a misleading message — those get their own wording.
     */
    private fun message(e: Throwable): String = when {
        e is io.ktor.client.plugins.HttpRequestTimeoutException ->
            "Asisten terlalu lama menjawab. Coba lagi."

        e is io.ktor.client.network.sockets.ConnectTimeoutException ||
            e is io.ktor.client.network.sockets.SocketTimeoutException ->
            "Koneksi ke asisten habis waktu. Coba lagi."

        e is IOException -> "Tidak bisa terhubung ke asisten. Periksa koneksi Anda."

        else -> e.message?.replace(Regex("\\s+"), " ")?.trim()?.take(200)
            ?.takeIf { it.isNotBlank() }
            ?: (e::class.simpleName ?: "Terjadi kesalahan") + ". Coba lagi."
    }
}
