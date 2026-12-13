package com.gmi.grokbot

import com.gmi.grokbot.data.GrokBoxApiClient
import com.gmi.grokbot.data.StreamEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SseParserTest {
    @Test
    fun parsesSourcesReasoningSandboxAndDeltaEvents() {
        val sources = GrokBoxApiClient.parseSseEvent(
            "sources",
            """{"query":"gmi cloud","items":[{"title":"GMI Cloud","url":"https://www.gmicloud.ai","snippet":"GPU cloud"}]}"""
        )
        assertTrue(sources is StreamEvent.Sources)
        assertEquals("https://www.gmicloud.ai", (sources as StreamEvent.Sources).items.first().url)

        val reasoning = GrokBoxApiClient.parseSseEvent("reasoning", """{"text":"Checking facts..."}""")
        assertEquals(StreamEvent.Reasoning("Checking facts..."), reasoning)

        val sandbox = GrokBoxApiClient.parseSseEvent(
            "sandbox",
            """{"sandbox_id":"sbx_42","status":"completed","exit_code":0,"stdout":"ok\n","stderr":""}"""
        )
        assertTrue(sandbox is StreamEvent.Sandbox)
        assertEquals("sbx_42", (sandbox as StreamEvent.Sandbox).run.sandboxId)

        val delta = GrokBoxApiClient.parseSseEvent("delta", """{"text":"Hello"}""")
        assertEquals(StreamEvent.Delta("Hello"), delta)

        val composio = GrokBoxApiClient.parseSseEvent(
            "composio",
            """{"tool":"GMAIL_FETCH_EMAILS","status":"completed","output":"{}"}"""
        )
        assertTrue(composio is StreamEvent.Composio)
        assertEquals("GMAIL_FETCH_EMAILS", (composio as StreamEvent.Composio).run.tool)

        val done = GrokBoxApiClient.parseSseEvent(
            "done",
            """{"model":"deepseek-ai/DeepSeek-V4-Pro","sandbox_id":"sbx_42","sandbox_paused":true}"""
        )
        assertTrue(done is StreamEvent.Done)
        assertTrue((done as StreamEvent.Done).sandboxPaused)
    }
}
