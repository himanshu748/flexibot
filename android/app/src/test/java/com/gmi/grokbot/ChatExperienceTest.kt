package com.gmi.grokbot

import com.gmi.grokbot.data.*
import com.gmi.grokbot.ui.ReplyPart
import com.gmi.grokbot.ui.splitReply
import org.junit.Assert.*
import org.junit.Test

class ChatExperienceTest {
    @Test fun preservesPauseStateOnErrorAndSupportsLegacyMessages() {
        val failure = GrokBoxApiClient.parseSseEvent("error",
            """{"message":"timeout","sandbox_id":"vm1","sandbox_status":"pausing","sandbox_paused":false}""")
        assertEquals(StreamEvent.Error("timeout", "vm1", "pausing"), failure)
        assertEquals(StreamEvent.Error("failed"), GrokBoxApiClient.parseSseEvent("error", """{"message":"failed"}"""))
        assertEquals(StreamEvent.Error("timeout", "vm1", "paused"),
            GrokBoxApiClient.parseSseEvent("error", """{"message":"timeout","sandbox_id":"vm1","sandbox_paused":true}"""))
    }

    @Test fun neverConfusesPauseAcceptanceWithCompletion() {
        val done = GrokBoxApiClient.parseSseEvent("done",
            """{"model":"demo","sandbox_id":"vm1","sandbox_status":"pausing","sandbox_paused":false}""") as StreamEvent.Done
        assertFalse(done.sandboxPaused)
        assertEquals("pausing", done.sandboxStatus)
    }

    @Test fun findsHistoryByTitleAndBody() {
        val chat = Conversation(title = "Python", messages = listOf(UiMessage(role = "user", content = "Plot monthly totals")))
        assertTrue(chat.matches(" PYTHON "))
        assertTrue(chat.matches("Monthly"))
        assertFalse(chat.matches("Java"))
        assertTrue(chat.matches(" "))
    }

    @Test fun preservesIndentationAndSurroundingText() {
        val input = "Example\n```python\nif a:\n    print(a)\n```\nDone"
        assertEquals(listOf(ReplyPart("Example"), ReplyPart("if a:\n    print(a)", "python"), ReplyPart("Done")),
            splitReply(input))
    }

    @Test fun keepsUnfinishedCode() {
        assertEquals(listOf(ReplyPart("  a = 1", "")), splitReply("```\n  a = 1"))
    }
}
