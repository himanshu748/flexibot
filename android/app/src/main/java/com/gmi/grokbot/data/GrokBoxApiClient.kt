package com.gmi.grokbot.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit

@Serializable
private data class WireMessage(
    val role: String,
    val content: String,
)

@Serializable
private data class DirectRequest(val model: String, val messages: List<WireMessage>, val stream: Boolean)

@Serializable
private data class WireChatRequest(
    val messages: List<WireMessage>,
    val model: String? = null,
    val mode: String = "fast",
    val enable_web_search: Boolean = true,
    val enable_sandbox: Boolean = false,
    val auto_pause_sandbox: Boolean = true,
    val enable_composio: Boolean = false,
    val composio_user_id: String? = null,
    val conversation_id: String? = null,
    val sandbox_id: String? = null,
)

@Serializable
private data class WireComposioAuthRequest(
    val toolkit: String,
    val user_id: String? = null,
)

class GrokBoxApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun Request.Builder.withKeys(settings: AppSettings): Request.Builder {
        if (settings.gmiApiKey.isNotBlank()) header("X-GMI-API-Key", settings.gmiApiKey.trim())
        if (settings.agentboxApiKey.isNotBlank()) header("X-Agentbox-API-Key", settings.agentboxApiKey.trim())
        if (settings.agentboxAgentSlug.isNotBlank()) header("X-Agentbox-Agent-Slug", settings.agentboxAgentSlug.trim())
        if (settings.firecrawlApiKey.isNotBlank()) header("X-Firecrawl-API-Key", settings.firecrawlApiKey.trim())
        if (settings.composioApiKey.isNotBlank()) header("X-Composio-API-Key", settings.composioApiKey.trim())
        return this
    }

    suspend fun fetchHealth(settings: AppSettings): Result<BackendHealth> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${settings.backendUrl.trimEnd('/')}/health"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string() ?: error("Empty health response")
                json.decodeFromString<BackendHealth>(body)
            }
        }
    }

    suspend fun fetchModels(settings: AppSettings): Result<List<ModelOption>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${settings.backendUrl.trimEnd('/')}/v1/models"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string() ?: error("Empty models response")
                json.decodeFromString<List<ModelOption>>(body)
            }
        }
    }

    suspend fun sandboxStatus(settings: AppSettings, sandboxId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${settings.backendUrl.trimEnd('/')}/v1/sandbox/$sandboxId/status"
            val request = Request.Builder().url(url).withKeys(settings).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Status unavailable")
                json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                    .getValue("status").jsonPrimitive.content
            }
        }
    }

    suspend fun pauseSandbox(settings: AppSettings, sandboxId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${settings.backendUrl.trimEnd('/')}/v1/sandbox/$sandboxId/pause"
            val req = Request.Builder()
                .url(url)
                .withKeys(settings)
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Pause failed: HTTP ${resp.code}")
            }
        }
    }

    suspend fun resumeSandbox(settings: AppSettings, sandboxId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${settings.backendUrl.trimEnd('/')}/v1/sandbox/$sandboxId/resume"
            val req = Request.Builder()
                .url(url)
                .withKeys(settings)
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Resume failed: HTTP ${resp.code}")
            }
        }
    }

    suspend fun deleteSandbox(settings: AppSettings, sandboxId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${settings.backendUrl.trimEnd('/')}/v1/sandbox/$sandboxId"
            val req = Request.Builder()
                .url(url)
                .withKeys(settings)
                .delete()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Delete failed: HTTP ${resp.code}")
            }
        }
    }

    suspend fun fetchComposioToolkits(settings: AppSettings): Result<List<ComposioToolkitStatus>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uid = settings.composioUserId.trim().ifEmpty { "flexibot-default" }
                val url = "${settings.backendUrl.trimEnd('/')}/v1/composio/toolkits?user_id=$uid"
                val req = Request.Builder().url(url).withKeys(settings).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body?.string() ?: error("Empty toolkits response")
                    json.decodeFromString<List<ComposioToolkitStatus>>(body)
                }
            }
        }

    suspend fun authorizeComposioToolkit(settings: AppSettings, toolkit: String): Result<ComposioAuthResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uid = settings.composioUserId.trim().ifEmpty { "flexibot-default" }
                val url = "${settings.backendUrl.trimEnd('/')}/v1/composio/authorize"
                val body = json.encodeToString(WireComposioAuthRequest(toolkit = toolkit, user_id = uid))
                val req = Request.Builder()
                    .url(url)
                    .withKeys(settings)
                    .post(body.toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("HTTP ${resp.code}: $raw")
                    json.decodeFromString<ComposioAuthResponse>(raw)
                }
            }
        }

    fun streamChat(
        settings: AppSettings,
        history: List<UiMessage>,
        modelId: String?,
        mode: ChatMode,
        enableWebSearch: Boolean,
        enableSandbox: Boolean,
        autoPauseSandbox: Boolean,
        enableComposio: Boolean,
        conversationId: String,
        sandboxId: String?,
    ): Flow<StreamEvent> = callbackFlow {
        val wireMessages = history
            .filter { !it.isError && it.content.isNotBlank() }
            .map { WireMessage(role = it.role, content = it.content) }

        val payload = WireChatRequest(
            messages = wireMessages,
            model = modelId,
            mode = mode.apiValue,
            enable_web_search = enableWebSearch,
            enable_sandbox = enableSandbox,
            auto_pause_sandbox = autoPauseSandbox,
            enable_composio = enableComposio,
            composio_user_id = settings.composioUserId.trim().ifEmpty { "flexibot-default" },
            conversation_id = conversationId,
            sandbox_id = sandboxId,
        )

        val request = if (settings.direct) {
            if (settings.sessionKey.isBlank() || modelId.isNullOrBlank()) {
                trySend(StreamEvent.Error("Enter a direct GMI key in Settings to start chatting."))
                close()
                return@callbackFlow
            }
            val body = json.encodeToString(DirectRequest(modelId, wireMessages, true))
            Request.Builder()
                .url("https://api.gmi-serving.com/v1/chat/completions")
                .header("Authorization", "Bearer ${settings.sessionKey.trim()}")
                .post(body.toRequestBody(jsonMediaType))
        } else {
            Request.Builder()
                .url("${settings.backendUrl.trimEnd('/')}/v1/chat/stream")
                .withKeys(settings)
                .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
        }.header("Accept", "text/event-stream").build()

        val listener = object : EventSourceListener() {
            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                val events = runCatching {
                    if (settings.direct) parseDirect(data, modelId.orEmpty())
                    else listOfNotNull(parseSseEvent(type ?: "message", data, json))
                }.getOrElse { listOf(StreamEvent.Error("Invalid streaming response.")) }
                for (parsed in events) {
                    trySendBlocking(parsed)
                    if (parsed is StreamEvent.Done || parsed is StreamEvent.Error) {
                        close()
                    }
                }
            }

            override fun onClosed(eventSource: EventSource) {
                trySendBlocking(StreamEvent.Error("Connection closed before the reply finished."))
                close()
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                val msg = t?.message ?: response?.let { "HTTP ${it.code} ${it.message}" } ?: "Stream connection failed"
                trySendBlocking(StreamEvent.Error(msg))
                close()
            }
        }

        val eventSource = EventSources.createFactory(httpClient).newEventSource(request, listener)
        awaitClose { eventSource.cancel() }
    }

    companion object {
        internal fun parseDirect(data: String, model: String): List<StreamEvent> {
            if (data.trim() == "[DONE]") return listOf(StreamEvent.Done(model, null))
            val obj = Json.parseToJsonElement(data).jsonObject
            if ("error" in obj) return listOf(StreamEvent.Error("GMI could not complete the request."))
            val choice = obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return emptyList()
            val delta = choice["delta"]?.jsonObject
            return buildList {
                (delta?.get("reasoning_content") ?: delta?.get("reasoning"))?.jsonPrimitive
                    ?.contentOrNull?.let { add(StreamEvent.Reasoning(it)) }
                delta?.get("content")?.jsonPrimitive?.contentOrNull?.let { add(StreamEvent.Delta(it)) }
                when (choice["finish_reason"]?.jsonPrimitive?.contentOrNull) {
                    "stop" -> add(StreamEvent.Done(model, null))
                    "length" -> add(StreamEvent.Error("Reply reached the model limit."))
                    "content_filter" -> add(StreamEvent.Error("The model stopped this reply."))
                }
            }
        }

        fun parseSseEvent(type: String, data: String, json: Json = Json { ignoreUnknownKeys = true }): StreamEvent? {
            val obj: JsonObject = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
            return when (type) {
                "tool_start" -> StreamEvent.ToolStart(
                    tool = obj["tool"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    label = obj["label"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
                "sources" -> {
                    val items = obj["items"]?.jsonArray?.mapNotNull { el ->
                        runCatching { json.decodeFromJsonElement(SearchSource.serializer(), el) }.getOrNull()
                    }.orEmpty()
                    StreamEvent.Sources(
                        query = obj["query"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        items = items,
                    )
                }
                "reasoning" -> StreamEvent.Reasoning(obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
                "delta" -> StreamEvent.Delta(obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
                "sandbox" -> {
                    val run = runCatching { json.decodeFromJsonElement(SandboxRun.serializer(), obj) }.getOrNull()
                        ?: return null
                    StreamEvent.Sandbox(run)
                }
                "composio" -> {
                    val run = runCatching { json.decodeFromJsonElement(ComposioRun.serializer(), obj) }.getOrNull()
                        ?: return null
                    StreamEvent.Composio(run)
                }
                "image" -> {
                    val urls = obj["urls"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                    StreamEvent.Image(
                        urls = urls,
                        model = obj["model"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        prompt = obj["prompt"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                }
                "status" -> StreamEvent.Status(obj["message"]?.jsonPrimitive?.contentOrNull.orEmpty())
                "error" -> StreamEvent.Error(
                    message = obj["message"]?.jsonPrimitive?.contentOrNull ?: "Unknown error",
                    sandboxId = obj["sandbox_id"]?.jsonPrimitive?.contentOrNull,
                    sandboxStatus = obj["sandbox_status"]?.jsonPrimitive?.contentOrNull
                        ?: if (obj["sandbox_paused"]?.jsonPrimitive?.contentOrNull == "true") "paused" else null,
                )
                "done" -> StreamEvent.Done(
                    model = obj["model"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    sandboxId = obj["sandbox_id"]?.jsonPrimitive?.contentOrNull,
                    sandboxStatus = obj["sandbox_status"]?.jsonPrimitive?.contentOrNull,
                    sandboxPaused = obj["sandbox_paused"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: false,
                )
                else -> null
            }
        }
    }
}
