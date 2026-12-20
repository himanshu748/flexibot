package com.gmi.grokbot.data

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources

private class PartialCall {
    var id = ""
    var name = ""
    var args = ""

    fun append(part: JsonObject) {
        part["id"]?.jsonPrimitive?.contentOrNull?.let { id = it }
        val fn = part["function"]?.jsonObject ?: return
        name += fn["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        args += fn["arguments"]?.jsonPrimitive?.contentOrNull.orEmpty()
        require(id.length <= 256 && name.length <= 80 && args.length <= 2048)
    }

    fun wire() = buildJsonObject {
        put("id", id)
        put("type", "function")
        putJsonObject("function") {
            put("name", name)
            put("arguments", args)
        }
    }
}

private class DirectFailure(message: String) : Exception(message)

private fun OkHttpClient.frames(request: Request) = callbackFlow<String> {
    val listener = object : EventSourceListener() {
        override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
            trySendBlocking(data)
        }
        override fun onClosed(eventSource: EventSource) { close() }
        override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
            val reason = when (response?.code) {
                401, 403 -> "Check the session key and model access in Settings."
                400, 422 -> "Model rejected the request. Try disabling device tools or changing models."
                429 -> "GMI rate limit reached. Try again later."
                else -> "Connection to GMI was interrupted."
            }
            close(DirectFailure(reason))
        }
    }
    val source = EventSources.createFactory(this@frames).newEventSource(request, listener)
    awaitClose { source.cancel() }
}

internal fun OkHttpClient.directChat(
    key: String, model: String, history: List<UiMessage>, toolsEnabled: Boolean,
): Flow<StreamEvent> = flow {
    if (key.isBlank() || model.isBlank()) throw DirectFailure("Enter a GMI key in Settings.")
    val messages = history.filter { !it.isError && it.content.isNotBlank() }.map {
        buildJsonObject { put("role", it.role); put("content", it.content) }
    }.toMutableList()
    var remaining = if (toolsEnabled) 6 else 0
    for (round in 0..3) {
        val allowTools = round < 3 && remaining > 0
        val body = buildJsonObject {
            put("model", model)
            put("stream", true)
            put("messages", JsonArray(messages))
            if (allowTools) put("tools", DeviceTools.schemas)
        }
        val request = Request.Builder().url("https://api.gmi-serving.com/v1/chat/completions")
            .header("Authorization", "Bearer ${key.trim()}")
            .header("Accept", "text/event-stream")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build()
        val calls = sortedMapOf<Int, PartialCall>()
        val text = StringBuilder()
        val thinking = StringBuilder()
        var ended = false
        frames(request).takeWhile { data ->
            if (data.trim() == "[DONE]") {
                ended = true
                return@takeWhile false
            }
            val obj = Json.parseToJsonElement(data).jsonObject
            if ("error" in obj) throw DirectFailure("GMI could not complete the request.")
            val choice = obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@takeWhile true
            val delta = choice["delta"]?.takeUnless { it is JsonNull }?.jsonObject
            (delta?.get("reasoning_content") ?: delta?.get("reasoning"))?.jsonPrimitive?.contentOrNull?.let {
                thinking.append(it)
                emit(StreamEvent.Reasoning(it))
            }
            delta?.get("content")?.jsonPrimitive?.contentOrNull?.let {
                text.append(it)
                emit(StreamEvent.Delta(it))
            }
            delta?.get("tool_calls")?.takeUnless { it is JsonNull }?.jsonArray?.forEach { item ->
                val part = item.jsonObject
                val index = part["index"]?.jsonPrimitive?.int ?: 0
                if (!allowTools || index !in 0 until remaining) throw DirectFailure("Device tool limit reached.")
                calls.getOrPut(index) { PartialCall() }.append(part)
            }
            when (choice["finish_reason"]?.jsonPrimitive?.contentOrNull) {
                null -> true
                "stop", "tool_calls" -> { ended = true; false }
                else -> throw DirectFailure("The model stopped before finishing this reply.")
            }
        }.collect()
        if (!ended) throw DirectFailure("The reply was interrupted. No incomplete calls were run.")
        if (calls.isEmpty()) {
            if (text.isBlank()) throw DirectFailure("The model returned an empty reply.")
            emit(StreamEvent.Done(model, null))
            return@flow
        }
        if (calls.values.any { it.id.isBlank() || it.name.isBlank() } ||
            calls.values.distinctBy { it.id }.size != calls.size) throw DirectFailure("Invalid tool call IDs.")
        messages.add(buildJsonObject {
            put("role", "assistant")
            put("content", text.toString())
            if (thinking.isNotEmpty()) put("reasoning_content", thinking.toString())
            put("tool_calls", JsonArray(calls.values.map { it.wire() }))
        })
        for (call in calls.values) {
            remaining--
            val result = runCatching {
                DeviceTools.execute(call.name, Json.parseToJsonElement(call.args).jsonObject)
            }
            val value = result.getOrDefault("Invalid arguments. Check operation, units or time zone.")
            emit(StreamEvent.ToolResult(call.name, value, result.isSuccess))
            messages.add(buildJsonObject {
                put("role", "tool")
                put("tool_call_id", call.id)
                put("content", value)
            })
        }
    }
}.catch { err ->
    emit(StreamEvent.Error(if (err is DirectFailure) err.message.orEmpty() else "Could not read GMI response."))
}
