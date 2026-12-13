package com.gmi.grokbot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gmi.grokbot.data.AppSettings
import com.gmi.grokbot.data.BackendHealth
import com.gmi.grokbot.ui.theme.AccentSandbox
import com.gmi.grokbot.ui.theme.DangerRed
import com.gmi.grokbot.ui.theme.TextSecondary

@Composable
fun SettingsDialog(
    currentSettings: AppSettings,
    health: BackendHealth?,
    healthError: String?,
    checkingHealth: Boolean,
    onDismiss: () -> Unit,
    onSave: (AppSettings) -> Unit,
    onTestConnection: () -> Unit,
) {
    var backendUrl by remember(currentSettings) { mutableStateOf(currentSettings.backendUrl) }
    var gmiKey by remember(currentSettings) { mutableStateOf(currentSettings.gmiApiKey) }
    var agentboxKey by remember(currentSettings) { mutableStateOf(currentSettings.agentboxApiKey) }
    var agentSlug by remember(currentSettings) { mutableStateOf(currentSettings.agentboxAgentSlug) }
    var firecrawlKey by remember(currentSettings) { mutableStateOf(currentSettings.firecrawlApiKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("GrokBox Settings", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val statusText = when {
                    checkingHealth -> "Checking backend..."
                    health != null -> buildString {
                        append("Backend OK")
                        append(" • GMI: ${if (health.gmiConfigured) "server key" else "BYOK"}")
                        append(" • Firecrawl: ${if (health.firecrawlConfigured) "key" else "free tier"}")
                    }
                    healthError != null -> "Offline: $healthError"
                    else -> "Not checked"
                }
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = if (health != null) AccentSandbox else if (healthError != null) DangerRed else TextSecondary,
                )

                OutlinedTextField(
                    value = backendUrl,
                    onValueChange = { backendUrl = it },
                    label = { Text("Backend URL") },
                    placeholder = { Text("http://10.0.2.2:8000") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Optional BYOK overrides (leave blank if configured on backend):",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )

                OutlinedTextField(
                    value = gmiKey,
                    onValueChange = { gmiKey = it },
                    label = { Text("GMI Cloud API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = agentboxKey,
                    onValueChange = { agentboxKey = it },
                    label = { Text("Agentbox API Key (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = agentSlug,
                    onValueChange = { agentSlug = it },
                    label = { Text("Agentbox Agent Slug") },
                    placeholder = { Text("my-python-agent") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = firecrawlKey,
                    onValueChange = { firecrawlKey = it },
                    label = { Text("Firecrawl API Key (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onTestConnection) {
                        Text("Check Health")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        AppSettings(
                            backendUrl = backendUrl.trim().ifEmpty { "http://10.0.2.2:8000" },
                            gmiApiKey = gmiKey.trim(),
                            agentboxApiKey = agentboxKey.trim(),
                            agentboxAgentSlug = agentSlug.trim(),
                            firecrawlApiKey = firecrawlKey.trim(),
                        )
                    )
                    onDismiss()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
