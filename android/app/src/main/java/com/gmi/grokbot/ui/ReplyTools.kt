package com.gmi.grokbot.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gmi.grokbot.ui.theme.*

@Composable
internal fun DictateButton(onResult: (String) -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.takeIf(String::isNotBlank)?.let(onResult)
        }
    }
    IconButton(onClick = {
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Dictate a message")
        runCatching { launcher.launch(request) }.onFailure {
            Toast.makeText(context, "Speech input unavailable on this device", Toast.LENGTH_SHORT).show()
        }
    }) { Icon(Icons.Default.Mic, "Dictate message", tint = AccentSearch) }
}

@Composable
private fun CopyButton(text: String, label: String) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    IconButton(onClick = {
        clipboard.setText(AnnotatedString(text))
        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
    }) { Icon(Icons.Default.ContentCopy, label, tint = TextSecondary, modifier = Modifier.size(18.dp)) }
}

internal data class ReplyPart(val text: String, val language: String? = null)

internal fun splitReply(raw: String): List<ReplyPart> = buildList {
    val lines = mutableListOf<String>()
    var language: String? = null
    fun flush() {
        if (lines.isNotEmpty()) {
            val body = lines.joinToString("\n")
            if (body.isNotBlank()) add(ReplyPart(if (language == null) body.trim() else body, language))
            lines.clear()
        }
    }
    for (line in raw.lineSequence()) {
        if (line.trimStart().startsWith("```")) {
            flush()
            language = if (language == null) line.trim().drop(3).trim() else null
        } else lines.add(line)
    }
    flush()
}

private val emphasis = Regex("""\*\*([^*\n]+)\*\*|`([^`\n]+)`""")
private val heading = Regex("""^#{1,4} +""")

private fun formatReply(text: String) = buildAnnotatedString {
    text.lines().forEachIndexed { index, line ->
        if (index > 0) append("\n")
        val title = heading.containsMatchIn(line)
        val plain = line.replaceFirst(heading, "").replaceFirst(Regex("""^[-*] """), "• ")
        withStyle(if (title) SpanStyle(fontWeight = FontWeight.Bold, fontSize = 19.sp) else SpanStyle()) {
            var offset = 0
            emphasis.findAll(plain).forEach { match ->
                append(plain.substring(offset, match.range.first))
                if (match.groups[1] != null) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(match.groupValues[1]) }
                } else {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = AccentSearch)) {
                        append(match.groupValues[2])
                    }
                }
                offset = match.range.last + 1
            }
            append(plain.substring(offset))
        }
    }
}

@Composable
internal fun ReplyBody(text: String, streaming: Boolean, error: Boolean, edit: (() -> Unit)?) {
    val context = LocalContext.current
    if (streaming) {
        Text(text, color = TextPrimary, fontSize = 16.sp, lineHeight = 25.sp)
        return
    }
    remember(text) { splitReply(text) }.forEach { part ->
        if (part.language == null) {
            SelectionContainer {
                Text(remember(part.text) { formatReply(part.text) },
                    color = if (error) DangerRed else TextPrimary, fontSize = 16.sp, lineHeight = 25.sp)
            }
        } else {
            Column(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(16.dp))) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(part.language.ifBlank { "Code" }, fontSize = 13.sp, color = AccentSearch,
                        modifier = Modifier.weight(1f))
                    CopyButton(part.text, "Copy code")
                }
                HorizontalDivider(color = BorderSubtle)
                SelectionContainer {
                    Text(part.text, color = TextPrimary, fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp, lineHeight = 21.sp, softWrap = false,
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(14.dp))
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        CopyButton(text, "Copy reply")
        IconButton(onClick = {
            val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(share, "Share reply"))
        }) { Icon(Icons.Default.Share, "Share reply", tint = TextSecondary, modifier = Modifier.size(18.dp)) }
        if (edit != null) TextButton(onClick = edit) { Text("Edit prompt", color = AccentSearch) }
    }
}
