package com.gmi.grokbot

import com.gmi.grokbot.data.AppSettings
import com.gmi.grokbot.data.ChatMode
import com.gmi.grokbot.data.Conversation
import com.gmi.grokbot.data.GrokBoxApiClient
import com.gmi.grokbot.data.StreamEvent
import com.gmi.grokbot.data.UiMessage
import com.gmi.grokbot.ui.applyStreamError
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class StreamErrorStateTest {
    private val inferenceError = "GMI Cloud inference error: upstream unavailable"
    private val reply = UiMessage(role = "assistant", isStreaming = true, activeToolLabel = "Running")
    private val running = Conversation(
        messages = listOf(reply), sandboxId = "sbx_new", sandboxStatus = "running",
    )

    @Test fun successfulAutoPauseIsPersistedAndErrorRemainsVisible() = runBlocking {
        assertTerminalStreamState("paused", true)
    }

    @Test fun failedAutoPauseDoesNotClaimPausedAndKeepsInferenceError() = runBlocking {
        assertTerminalStreamState("unknown", false)
    }

    @Test fun acceptedAutoPauseIsNotConfirmedAndDisabledPauseStaysRunning() = runBlocking {
        assertTerminalStreamState("pausing", false)
        assertTerminalStreamState("running", false)
    }

    private suspend fun assertTerminalStreamState(status: String, paused: Boolean) {
        val stream = """
            event: sandbox
            data: {"sandbox_id":"sbx_new","status":"completed","exit_code":0,"stdout":"/","stderr":""}

            event: delta
            data: {"text":"Partial answer"}

            event: error
            data: {"message":"$inferenceError","sandbox_id":"sbx_new","sandbox_status":"$status","sandbox_paused":$paused}

        """.trimIndent() + "\n\n"
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).code(200).protocol(Protocol.HTTP_1_1)
                .message("OK").body(stream.toResponseBody("text/event-stream".toMediaType())).build()
        }.build()
        val events = withTimeout(5000) {
            GrokBoxApiClient(http).streamChat(
                AppSettings(), listOf(UiMessage(role = "user", content = "pwd")), "demo",
                ChatMode.FAST, false, true, true, false, "conversation", null,
            ).toList()
        }
        assertEquals(3, events.size)
        val sandbox = events[0] as StreamEvent.Sandbox
        val partial = events[1] as StreamEvent.Delta
        val error = events[2] as StreamEvent.Error
        assertEquals(inferenceError, error.message)

        val currentReply = reply.copy(content = partial.text, sandboxRuns = listOf(sandbox.run))
        val afterRun = running.copy(sandboxId = sandbox.run.sandboxId, messages = listOf(currentReply))
        val updated = afterRun.applyStreamError(reply.id, error)
        val restored = Json.decodeFromString<Conversation>(Json.encodeToString(updated))
        assertEquals("sbx_new", restored.sandboxId)
        assertEquals(status, restored.sandboxStatus)
        assertEquals(paused, restored.sandboxPaused)
        with(restored.messages.single()) {
            assertEquals("Partial answer\n\nError: $inferenceError", content)
            assertTrue(isError)
            assertFalse(isStreaming)
            assertNull(activeToolLabel)
            assertEquals(listOf(sandbox.run), sandboxRuns)
        }
    }

    @Test fun legacyAndMalformedMetadataCannotEraseExistingStateOrInferenceError() {
        val alreadyPaused = running.copy(sandboxStatus = "paused", sandboxPaused = true)
        val data = listOf(
            """{"message":"timeout"}""",
            """{"message":"timeout","sandbox_id":"sbx_new","sandbox_paused":false}""",
            """{"message":"timeout","sandbox_id":{},"sandbox_status":[]}""",
            """{"message":"timeout","sandbox_id":"sbx_new","sandbox_status":" "}""",
        )
        for (payload in data) {
            val error = GrokBoxApiClient.parseSseEvent("error", payload) as StreamEvent.Error
            val updated = alreadyPaused.applyStreamError(reply.id, error)
            assertEquals("sbx_new", updated.sandboxId)
            assertEquals("paused", updated.sandboxStatus)
            assertTrue(updated.sandboxPaused)
            assertEquals("timeout", updated.messages.single().content)
            assertTrue(updated.messages.single().isError)
        }
        val legacy = GrokBoxApiClient.parseSseEvent("error",
            """{"message":"timeout","sandbox_id":"sbx_new","sandbox_paused":true}""") as StreamEvent.Error
        assertTrue(running.applyStreamError(reply.id, legacy).sandboxPaused)
    }
}
