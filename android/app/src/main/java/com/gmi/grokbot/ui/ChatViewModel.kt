package com.gmi.grokbot.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gmi.grokbot.data.AppSettings
import com.gmi.grokbot.data.BackendHealth
import com.gmi.grokbot.data.ChatMode
import com.gmi.grokbot.data.ComposioToolkitStatus
import com.gmi.grokbot.data.Conversation
import com.gmi.grokbot.data.DEFAULT_MODELS
import com.gmi.grokbot.data.GrokBoxApiClient
import com.gmi.grokbot.data.LocalStore
import com.gmi.grokbot.data.ModelOption
import com.gmi.grokbot.data.StreamEvent
import com.gmi.grokbot.data.UiMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val conversations: List<Conversation> = listOf(Conversation()),
    val activeConversationId: String = "",
    val models: List<ModelOption> = DEFAULT_MODELS,
    val selectedModelId: String = DEFAULT_MODELS.first().id,
    val mode: ChatMode = ChatMode.FAST,
    val enableWebSearch: Boolean = true,
    val enableSandbox: Boolean = false,
    val autoPauseSandbox: Boolean = true,
    val enableComposio: Boolean = false,
    val composioToolkits: List<ComposioToolkitStatus> = emptyList(),
    val composioStatusMessage: String? = null,
    val isStreaming: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val health: BackendHealth? = null,
    val healthError: String? = null,
    val checkingHealth: Boolean = false,
) {
    val activeConversation: Conversation
        get() = conversations.firstOrNull { it.id == activeConversationId } ?: conversations.first()
}

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LocalStore(application.applicationContext)
    private val api = GrokBoxApiClient()
    private var streamJob: Job? = null
    private var saveJob: Job? = null

    private val initialConv = Conversation()
    private val _uiState = MutableStateFlow(
        ChatUiState(
            conversations = listOf(initialConv),
            activeConversationId = initialConv.id,
        )
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val savedSettings = store.settingsFlow.first()
            val savedConvs = store.conversationsFlow.first()
            val list = savedConvs.ifEmpty { listOf(Conversation()) }.map { conv ->
                conv.copy(messages = conv.messages.map { msg ->
                    if (msg.isStreaming) msg.copy(isStreaming = false, activeToolLabel = null,
                        isError = true, content = msg.content.ifBlank { "Reply interrupted" }) else msg
                })
            }
            _uiState.update {
                it.copy(
                    settings = savedSettings,
                    conversations = list,
                    activeConversationId = list.first().id,
                )
            }
            refreshBackendStatus()
        }
    }

    fun setMode(mode: ChatMode) {
        _uiState.update { state ->
            val preferredModel = when (mode) {
                ChatMode.FAST -> state.models.firstOrNull { it.category == "fast" }?.id ?: state.selectedModelId
                ChatMode.THINK, ChatMode.DEEPSEARCH ->
                    state.models.firstOrNull { it.category == "think" }?.id ?: state.selectedModelId
                ChatMode.IMAGINE -> state.models.firstOrNull { it.category == "image" }?.id ?: state.selectedModelId
            }
            state.copy(
                mode = mode,
                selectedModelId = preferredModel,
                enableWebSearch = if (mode == ChatMode.DEEPSEARCH) true else state.enableWebSearch,
            )
        }
    }

    fun selectModel(modelId: String) {
        _uiState.update { it.copy(selectedModelId = modelId) }
    }

    fun toggleWebSearch() {
        _uiState.update { it.copy(enableWebSearch = !it.enableWebSearch) }
    }

    fun toggleSandbox() {
        _uiState.update { it.copy(enableSandbox = !it.enableSandbox) }
    }

    fun toggleAutoPauseSandbox() {
        _uiState.update { it.copy(autoPauseSandbox = !it.autoPauseSandbox) }
    }

    fun toggleComposio() {
        _uiState.update { it.copy(enableComposio = !it.enableComposio) }
    }

    fun refreshComposioToolkits() {
        val currentSettings = _uiState.value.settings
        viewModelScope.launch {
            val res = api.fetchComposioToolkits(currentSettings)
            _uiState.update { state ->
                state.copy(
                    composioToolkits = res.getOrDefault(state.composioToolkits),
                    composioStatusMessage = res.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun requestComposioConnectLink(toolkit: String, onUrlReady: (String) -> Unit) {
        val currentSettings = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update { it.copy(composioStatusMessage = "Creating connect link for $toolkit...") }
            val res = api.authorizeComposioToolkit(currentSettings, toolkit)
            res.onSuccess { auth ->
                _uiState.update { it.copy(composioStatusMessage = null) }
                if (auth.redirectUrl.isNotBlank()) onUrlReady(auth.redirectUrl)
            }.onFailure { err ->
                _uiState.update { it.copy(composioStatusMessage = err.message ?: "Connect failed") }
            }
        }
    }

    fun stopAndDeleteActiveSandbox() {
        val conv = _uiState.value.activeConversation
        val sbxId = conv.sandboxId ?: return
        val settings = _uiState.value.settings
        viewModelScope.launch {
            val res = api.deleteSandbox(settings, sbxId)
            if (res.isSuccess) {
                updateConversation(conv.id) { it.copy(sandboxId = null, sandboxPaused = false, sandboxStatus = null) }
            }
        }
    }

    fun newConversation() {
        stopStreaming()
        val conv = Conversation()
        _uiState.update { state ->
            val updated = listOf(conv) + state.conversations
            persistConversations(updated)
            state.copy(conversations = updated, activeConversationId = conv.id)
        }
    }

    fun selectConversation(id: String) {
        stopStreaming()
        _uiState.update { it.copy(activeConversationId = id) }
    }

    fun deleteConversation(id: String) {
        if (_uiState.value.conversations.any { it.id == id && it.sandboxId != null }) return
        if (_uiState.value.activeConversationId == id) stopStreaming()
        _uiState.update { state ->
            val remaining = state.conversations.filterNot { it.id == id }.ifEmpty { listOf(Conversation()) }
            val nextActive = if (state.activeConversationId == id) remaining.first().id else state.activeConversationId
            persistConversations(remaining)
            state.copy(conversations = remaining, activeConversationId = nextActive)
        }
    }

    fun saveSettings(newSettings: AppSettings) {
        if (newSettings.direct != _uiState.value.settings.direct) {
            stopStreaming()
            newConversation()
        }
        _uiState.update { it.copy(settings = newSettings) }
        viewModelScope.launch {
            refreshBackendStatus()
            store.saveSettings(newSettings)
        }
    }

    fun refreshBackendStatus() {
        val currentSettings = _uiState.value.settings
        if (currentSettings.direct) {
            _uiState.update { state ->
                state.copy(models = DEFAULT_MODELS.filter { it.category != "image" },
                    mode = ChatMode.FAST, selectedModelId = DEFAULT_MODELS.first().id,
                    checkingHealth = false, health = null, healthError = null,
                    enableSandbox = false, enableComposio = false, enableWebSearch = false)
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(checkingHealth = true, healthError = null) }
            val healthRes = api.fetchHealth(currentSettings)
            val modelsRes = api.fetchModels(currentSettings)
            if (_uiState.value.settings != currentSettings) return@launch
            _uiState.update { state ->
                state.copy(
                    checkingHealth = false,
                    health = healthRes.getOrNull(),
                    healthError = healthRes.exceptionOrNull()?.message,
                    models = modelsRes.getOrNull()?.takeIf { it.isNotEmpty() } ?: state.models,
                )
            }
        }
    }

    fun refreshSandbox() {
        val conv = _uiState.value.activeConversation
        val id = conv.sandboxId ?: return
        val settings = _uiState.value.settings
        viewModelScope.launch {
            val status = api.sandboxStatus(settings, id).getOrDefault("unknown")
            updateConversation(conv.id) {
                if (it.sandboxId == id) it.copy(sandboxStatus = status, sandboxPaused = status == "paused") else it
            }
        }
    }

    fun toggleActiveSandboxPause() {
        val conv = _uiState.value.activeConversation
        val sbxId = conv.sandboxId ?: return
        val settings = _uiState.value.settings
        viewModelScope.launch {
            val res = if (conv.sandboxPaused) {
                api.resumeSandbox(settings, sbxId)
            } else {
                api.pauseSandbox(settings, sbxId)
            }
            val status = when {
                res.isFailure -> "unknown"
                conv.sandboxPaused -> "resuming"
                else -> "pausing"
            }
            updateConversation(conv.id) {
                if (it.sandboxId == sbxId) it.copy(sandboxStatus = status, sandboxPaused = false) else it
            }
        }
    }

    fun stopStreaming() {
        streamJob?.cancel()
        streamJob = null
        val convId = _uiState.value.activeConversation.id
        updateConversation(convId) { conv ->
            conv.copy(
                messages = conv.messages.map { m ->
                    if (m.isStreaming) m.copy(isStreaming = false, activeToolLabel = null) else m
                }
            )
        }
        _uiState.update { it.copy(isStreaming = false) }
    }

    fun sendMessage(rawText: String) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() || _uiState.value.isStreaming) return

        val state = _uiState.value
        val conv = state.activeConversation
        val userMsg = UiMessage(role = "user", content = prompt)
        val assistantMsg = UiMessage(role = "assistant", isStreaming = true)

        val newTitle = if (conv.messages.isEmpty()) prompt.take(36) else conv.title
        val historyWithUser = conv.messages + userMsg
        updateConversation(conv.id) {
            it.copy(
                title = newTitle,
                messages = historyWithUser + assistantMsg,
                updatedAt = System.currentTimeMillis(),
            )
        }
        _uiState.update { it.copy(isStreaming = true) }

        streamJob = viewModelScope.launch {
            api.streamChat(
                settings = state.settings,
                history = historyWithUser,
                modelId = state.selectedModelId,
                mode = state.mode,
                enableWebSearch = state.enableWebSearch,
                enableSandbox = state.enableSandbox,
                autoPauseSandbox = state.autoPauseSandbox,
                enableComposio = state.enableComposio,
                conversationId = conv.id,
                sandboxId = conv.sandboxId,
            ).catch {
                emit(StreamEvent.Error("Could not start the chat. Check your backend address in Settings."))
            }.collect { event ->
                when (event) {
                    is StreamEvent.ToolResult -> patchAssistant(conv.id, assistantMsg.id) {
                        val record = com.gmi.grokbot.data.ToolRecord(event.name, event.summary, event.ok)
                        it.copy(toolResults = it.toolResults + record, activeToolLabel = null)
                    }
                    is StreamEvent.ToolStart -> patchAssistant(conv.id, assistantMsg.id) {
                        it.copy(activeToolLabel = event.label)
                    }
                    is StreamEvent.Status -> patchAssistant(conv.id, assistantMsg.id) {
                        it.copy(activeToolLabel = event.message)
                    }
                    is StreamEvent.Sources -> patchAssistant(conv.id, assistantMsg.id) {
                        it.copy(
                            sources = (it.sources + event.items).distinctBy { s -> s.url },
                            activeToolLabel = null,
                        )
                    }
                    is StreamEvent.Reasoning -> patchAssistant(conv.id, assistantMsg.id) {
                        it.copy(reasoning = it.reasoning + event.text)
                    }
                    is StreamEvent.Delta -> patchAssistant(conv.id, assistantMsg.id) {
                        it.copy(content = it.content + event.text, activeToolLabel = null)
                    }
                    is StreamEvent.Sandbox -> {
                        patchAssistant(conv.id, assistantMsg.id) {
                            it.copy(sandboxRuns = it.sandboxRuns + event.run, activeToolLabel = null)
                        }
                        if (event.run.sandboxId.isNotBlank() && event.run.status != "error") {
                            updateConversation(conv.id) {
                                it.copy(sandboxId = event.run.sandboxId, sandboxPaused = false, sandboxStatus = "running")
                            }
                        }
                    }
                    is StreamEvent.Composio -> patchAssistant(conv.id, assistantMsg.id) {
                        it.copy(composioRuns = it.composioRuns + event.run, activeToolLabel = null)
                    }
                    is StreamEvent.Image -> patchAssistant(conv.id, assistantMsg.id) {
                        it.copy(imageUrls = (it.imageUrls + event.urls).distinct(), activeToolLabel = null)
                    }
                    is StreamEvent.Error -> {
                        if (!event.sandboxId.isNullOrBlank() && event.sandboxStatus != null) {
                            updateConversation(conv.id) {
                                it.copy(sandboxId = event.sandboxId, sandboxStatus = event.sandboxStatus,
                                    sandboxPaused = event.sandboxStatus == "paused")
                            }
                        }
                        patchAssistant(conv.id, assistantMsg.id) {
                            it.copy(
                                content = if (it.content.isBlank()) event.message else "${it.content}\n\nError: ${event.message}",
                                isStreaming = false,
                                isError = true,
                                activeToolLabel = null,
                            )
                        }
                        _uiState.update { it.copy(isStreaming = false) }
                    }
                    is StreamEvent.Done -> {
                        patchAssistant(conv.id, assistantMsg.id) {
                            it.copy(isStreaming = false, activeToolLabel = null)
                        }
                        if (!event.sandboxId.isNullOrBlank()) {
                            updateConversation(conv.id) {
                                it.copy(
                                    sandboxId = event.sandboxId,
                                    sandboxStatus = event.sandboxStatus ?: if (event.sandboxPaused) "paused" else it.sandboxStatus,
                                    sandboxPaused = event.sandboxStatus?.let { status -> status == "paused" }
                                        ?: (event.sandboxPaused || it.sandboxPaused),
                                )
                            }
                        }
                        _uiState.update { it.copy(isStreaming = false) }
                    }
                }
            }
            patchAssistant(conv.id, assistantMsg.id) { it.copy(isStreaming = false, activeToolLabel = null) }
            _uiState.update { it.copy(isStreaming = false) }
        }
    }

    private fun patchAssistant(convId: String, msgId: String, transform: (UiMessage) -> UiMessage) {
        updateConversation(convId) { conv ->
            conv.copy(messages = conv.messages.map { if (it.id == msgId) transform(it) else it })
        }
    }

    private fun updateConversation(convId: String, transform: (Conversation) -> Conversation) {
        _uiState.update { state ->
            val updated = state.conversations.map { if (it.id == convId) transform(it) else it }
            persistConversations(updated)
            state.copy(conversations = updated)
        }
    }

    private fun persistConversations(list: List<Conversation>) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            if (list.any { it.messages.lastOrNull()?.isStreaming == true }) delay(350)
            store.saveConversations(list)
        }
    }
}
