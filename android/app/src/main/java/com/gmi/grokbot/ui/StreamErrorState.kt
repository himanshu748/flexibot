package com.gmi.grokbot.ui

import com.gmi.grokbot.data.Conversation
import com.gmi.grokbot.data.StreamEvent

/** Apply the terminal error and any reported VM state in one conversation update. */
internal fun Conversation.applyStreamError(messageId: String, event: StreamEvent.Error): Conversation {
    val withSandbox = if (!event.sandboxId.isNullOrBlank() && !event.sandboxStatus.isNullOrBlank()) {
        copy(
            sandboxId = event.sandboxId,
            sandboxStatus = event.sandboxStatus,
            sandboxPaused = event.sandboxStatus == "paused",
        )
    } else {
        this // A legacy or unrelated inference error does not report a VM state.
    }
    return withSandbox.copy(
        messages = messages.map { message ->
            if (message.id != messageId) message else message.copy(
                content = if (message.content.isBlank()) event.message else "${message.content}\n\nError: ${event.message}",
                isStreaming = false,
                isError = true,
                activeToolLabel = null,
            )
        },
    )
}
