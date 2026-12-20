package com.gmi.grokbot

import com.gmi.grokbot.data.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class DirectChatTest {
    @Test fun neverPersistsSessionKey() {
        val saved = Json.encodeToString(AppSettings(direct = true, sessionKey = "test-only"))
        assertFalse(saved.contains("test-only"))
        assertTrue(Json.decodeFromString<AppSettings>(saved).sessionKey.isEmpty())
    }

    @Test fun sendsOnlyChatFieldsAndReadsMixedDeltas() = runBlocking {
        val requests = mutableListOf<Request>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requests.add(chain.request())
            val stream = """
                data: {"choices":[{"delta":{"reasoning_content":"step","content":"answer"}}]}

                data: [DONE]

            """.trimIndent() + "\n\n"
            Response.Builder().request(chain.request()).code(200).protocol(Protocol.HTTP_1_1)
                .message("OK").body(stream.toResponseBody("text/event-stream".toMediaType())).build()
        }.build()
        val events = withTimeout(5000) {
            GrokBoxApiClient(client).streamChat(
                AppSettings(direct = true, deviceTools = false, sessionKey = "test-only", agentboxApiKey = "box-only"),
                listOf(UiMessage(role = "user", content = "hello")), "demo", ChatMode.THINK,
                true, true, true, true, "conversation", "sandbox"
            ).toList()
        }
        val request = requests.single()
        assertEquals("https://api.gmi-serving.com/v1/chat/completions", request.url.toString())
        assertEquals("Bearer test-only", request.header("Authorization"))
        assertNull(request.header("X-Agentbox-API-Key"))
        val data = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
        assertFalse(data.contains("sandbox"))
        assertFalse(data.contains("tools"))
        assertFalse(data.contains("test-only"))
        assertTrue(data.contains("hello"))
        assertEquals(listOf(StreamEvent.Reasoning("step"), StreamEvent.Delta("answer"),
            StreamEvent.Done("demo", null)), events)
    }
}
