package com.gmi.grokbot

import com.gmi.grokbot.data.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class DeviceToolsTest {
    private fun args(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun exactDecimalArithmeticAndConversion() {
        assertEquals("0.3", DeviceTools.execute("calculate", args("""{"a":0.1,"b":0.2,"op":"add"}""")))
        assertEquals("441", DeviceTools.execute("calculate", args("""{"a":18,"b":2450,"op":"percent_of"}""")))
        assertEquals("1.609344 km", DeviceTools.execute("convert_units", args("""{"value":1,"from":"mi","to":"km"}""")))
    }

    @Test fun rejectsInvalidOperations() {
        assertTrue(runCatching { DeviceTools.execute("calculate", args("""{"a":1,"b":0,"op":"divide"}""")) }.isFailure)
        assertTrue(runCatching { DeviceTools.execute("convert_units", args("""{"value":1,"from":"mi","to":"kg"}""")) }.isFailure)
        assertTrue(runCatching { DeviceTools.execute("other", args("{}")) }.isFailure)
    }

    @Test fun clockSupportsHalfHourZones() {
        val clock = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC)
        assertTrue(DeviceTools.execute("world_clock", args("""{"zone":"Asia/Kolkata"}"""), clock).contains("05:30"))
    }

    @Test fun streamsSplitToolArgumentsAndSendsLinkedResult() = runBlocking {
        val requests = mutableListOf<JsonObject>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val buf = Buffer()
            chain.request().body!!.writeTo(buf)
            requests.add(args(buf.readUtf8()))
            val lines = if (requests.size == 1) listOf(
                """{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"a1","function":{"name":"calcu","arguments":"{\"op\":\"add\","}}]}}]}""",
                """{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"name":"late","arguments":"\"a\":2,\"b\":3}"}}]},"finish_reason":"tool_calls"}]}"""
            ) else listOf("""{"choices":[{"delta":{"content":"Five"},"finish_reason":"stop"}]}""")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(lines.joinToString("") { "data: $it\n\n" }.toResponseBody("text/event-stream".toMediaType())).build()
        }.build()
        val events = withTimeout(5000) {
            client.directChat("test", "demo", listOf(UiMessage(role = "user", content = "2+3")), true).toList()
        }
        assertEquals(listOf(StreamEvent.ToolResult("calculate", "5", true), StreamEvent.Delta("Five"),
            StreamEvent.Done("demo", null)), events)
        assertEquals(2, requests.size)
        val last = requests.last().getValue("messages").jsonArray.last().jsonObject
        assertEquals("a1", last.getValue("tool_call_id").jsonPrimitive.content)
        assertEquals("5", last.getValue("content").jsonPrimitive.content)
    }

    @Test fun displaysBackendToolOutcomes() {
        assertEquals(StreamEvent.ToolResult("firecrawl_search", "3 sources", true),
            GrokBoxApiClient.parseSseEvent("tool_result", """{"tool":"firecrawl_search","ok":true,"summary":"3 sources"}"""))
    }
}
