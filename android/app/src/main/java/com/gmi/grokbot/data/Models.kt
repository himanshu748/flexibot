package com.gmi.grokbot.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

enum class ChatMode(val apiValue: String, val label: String) {
    FAST("fast", "Fast"),
    THINK("think", "Think"),
    DEEPSEARCH("deepsearch", "DeepSearch"),
    IMAGINE("imagine", "Imagine"),
}

@Serializable
data class ModelOption(
    val id: String,
    val label: String,
    val provider: String,
    val category: String,
    @SerialName("supports_reasoning") val supportsReasoning: Boolean = false,
    @SerialName("supports_tools") val supportsTools: Boolean = true,
)

@Serializable
data class SearchSource(
    val title: String,
    val url: String,
    val snippet: String = "",
    val source: String = "web",
)

@Serializable
data class SandboxRun(
    @SerialName("sandbox_id") val sandboxId: String = "",
    val status: String = "completed",
    @SerialName("exit_code") val exitCode: Int? = null,
    val stdout: String = "",
    val stderr: String = "",
)

@Serializable
data class ComposioRun(
    val tool: String = "",
    val status: String = "completed",
    val output: String = "",
)

@Serializable
data class ComposioToolkitStatus(
    val slug: String,
    val name: String,
    val connected: Boolean = false,
)

@Serializable
data class ComposioAuthResponse(
    val toolkit: String,
    @SerialName("redirect_url") val redirectUrl: String,
    @SerialName("connection_id") val connectionId: String = "",
)

@Serializable
data class UiMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" | "assistant"
    val content: String = "",
    val reasoning: String = "",
    val sources: List<SearchSource> = emptyList(),
    val toolResults: List<ToolRecord> = emptyList(),
    val sandboxRuns: List<SandboxRun> = emptyList(),
    val composioRuns: List<ComposioRun> = emptyList(),
    val imageUrls: List<String> = emptyList(),
    val activeToolLabel: String? = null,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
)

@Serializable
data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Chat",
    val messages: List<UiMessage> = emptyList(),
    val sandboxId: String? = null,
    val sandboxPaused: Boolean = false,
    val sandboxStatus: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class AppSettings(
    val direct: Boolean = false,
    val deviceTools: Boolean = true,
    @kotlinx.serialization.Transient val sessionKey: String = "",
    val backendUrl: String = "http://10.0.2.2:8000",
    val gmiApiKey: String = "",
    val agentboxApiKey: String = "",
    val agentboxAgentSlug: String = "",
    val firecrawlApiKey: String = "",
    val composioApiKey: String = "",
    val composioUserId: String = "flexibot-default",
)

@Serializable
data class BackendHealth(
    val status: String = "unknown",
    @SerialName("gmi_configured") val gmiConfigured: Boolean = false,
    @SerialName("agentbox_configured") val agentboxConfigured: Boolean = false,
    @SerialName("firecrawl_configured") val firecrawlConfigured: Boolean = false,
    @SerialName("firecrawl_keyless_available") val firecrawlKeylessAvailable: Boolean = true,
    @SerialName("composio_configured") val composioConfigured: Boolean = false,
)

@Serializable
data class ToolRecord(val name: String, val summary: String, val ok: Boolean)

sealed interface StreamEvent {
    data class ToolResult(val name: String, val summary: String, val ok: Boolean) : StreamEvent
    data class ToolStart(val tool: String, val label: String) : StreamEvent
    data class Sources(val query: String, val items: List<SearchSource>) : StreamEvent
    data class Reasoning(val text: String) : StreamEvent
    data class Delta(val text: String) : StreamEvent
    data class Sandbox(val run: SandboxRun) : StreamEvent
    data class Composio(val run: ComposioRun) : StreamEvent
    data class Image(val urls: List<String>, val model: String, val prompt: String) : StreamEvent
    data class Status(val message: String) : StreamEvent
    data class Error(val message: String, val sandboxId: String? = null, val sandboxStatus: String? = null) : StreamEvent
    data class Done(val model: String, val sandboxId: String?, val sandboxPaused: Boolean = false, val sandboxStatus: String? = null) : StreamEvent
}

val DEFAULT_MODELS: List<ModelOption> = listOf(
    ModelOption("deepseek-ai/DeepSeek-V4-Flash", "DeepSeek V4 Flash", "DeepSeek", "fast", false, true),
    ModelOption("deepseek-ai/DeepSeek-V4-Pro", "DeepSeek V4 Pro", "DeepSeek", "think", true, true),
    ModelOption("deepseek-ai/DeepSeek-R1-0528", "DeepSeek R1", "DeepSeek", "think", true, true),
    ModelOption("anthropic/claude-sonnet-4.6", "Claude Sonnet 4.6", "Anthropic", "balanced", true, true),
    ModelOption("meta-llama/Llama-3.3-70B-Instruct", "Llama 3.3 70B", "Meta", "fast", false, true),
    ModelOption("zai-org/GLM-5-FP8", "GLM-5", "Z.ai", "balanced", true, true),
    ModelOption("gpt-image-2-generate", "GPT Image 2", "OpenAI", "image", false, false),
)

fun Conversation.matches(query: String): Boolean {
    val term = query.trim()
    return term.isEmpty() || title.contains(term, ignoreCase = true) ||
        messages.any { it.content.contains(term, ignoreCase = true) }
}
