package com.gmi.grokbot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
    autoPauseSandbox: Boolean,
    health: BackendHealth?,
    healthError: String?,
    checkingHealth: Boolean,
    onToggleAutoPause: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (AppSettings) -> Unit,
    onTestConnection: () -> Unit,
) {
    var direct by remember(currentSettings) { mutableStateOf(currentSettings.direct) }
    var deviceTools by remember(currentSettings) { mutableStateOf(currentSettings.deviceTools) }
    var sessionKey by remember(currentSettings) { mutableStateOf(currentSettings.sessionKey) }
    var backendUrl by remember(currentSettings) { mutableStateOf(currentSettings.backendUrl) }
    var gmiKey by remember(currentSettings) { mutableStateOf(currentSettings.gmiApiKey) }
    var agentboxKey by remember(currentSettings) { mutableStateOf(currentSettings.agentboxApiKey) }
    var agentSlug by remember(currentSettings) { mutableStateOf(currentSettings.agentboxAgentSlug) }
    var firecrawlKey by remember(currentSettings) { mutableStateOf(currentSettings.firecrawlApiKey) }
    var composioKey by remember(currentSettings) { mutableStateOf(currentSettings.composioApiKey) }
    var composioUserId by remember(currentSettings) { mutableStateOf(currentSettings.composioUserId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("FlexiBot Settings", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Direct GMI chat", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Switch(checked = direct, onCheckedChange = { direct = it })
                }
                if (direct) {
                    Text("Fast and Think connect to GMI Cloud without a server. Requests use your GMI balance. Web search and connected apps require a backend.", fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Device tools", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Switch(checked = deviceTools, onCheckedChange = { deviceTools = it })
                    }
                    Text("Math, conversions and world time run on this phone. Results return to GMI for the answer. Each follow-up can use credits.", color = TextSecondary, fontSize = 12.sp)
                    OutlinedTextField(value = sessionKey, onValueChange = { sessionKey = it },
                        label = { Text("GMI key for this session") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Text("This key stays in memory and clears when the app process closes. Changing connection starts a new chat.", color = TextSecondary, fontSize = 12.sp)
                } else {
                val statusText = when {
                    checkingHealth -> "Checking backend..."
                    health != null -> buildString {
                        append("Backend OK")
                        append(" • GMI: ${if (health.gmiConfigured) "server" else "BYOK"}")
                        append(" • Firecrawl: ${if (health.firecrawlConfigured) "key" else "free"}")
                        append(" • Composio: ${if (health.composioConfigured) "server" else "BYOK"}")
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-pause Agentbox VM", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("Pause VM after each turn to avoid idle billing", fontSize = 11.sp, color = TextSecondary)
                    }
                    Switch(checked = autoPauseSandbox, onCheckedChange = { onToggleAutoPause() })
                }

                Text(
                    text = "Optional BYOK overrides (leave blank if set in backend/.env):",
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

                OutlinedTextField(
                    value = composioKey,
                    onValueChange = { composioKey = it },
                    label = { Text("Composio API Key (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = composioUserId,
                    onValueChange = { composioUserId = it },
                    label = { Text("Composio User ID") },
                    placeholder = { Text("flexibot-default") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onTestConnection) {
                        Text("Check saved connection")
                    }
                }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = if (direct) sessionKey.isNotBlank() else backendUrl.trim().let {
                    it.startsWith("https://") || it.startsWith("http://")
                },
                onClick = {
                    onSave(
                        AppSettings(
                            direct = direct,
                            deviceTools = deviceTools,
                            sessionKey = if (direct) sessionKey.trim() else "",
                            backendUrl = backendUrl.trim().ifEmpty { "http://10.0.2.2:8000" },
                            gmiApiKey = gmiKey.trim(),
                            agentboxApiKey = agentboxKey.trim(),
                            agentboxAgentSlug = agentSlug.trim(),
                            firecrawlApiKey = firecrawlKey.trim(),
                            composioApiKey = composioKey.trim(),
                            composioUserId = composioUserId.trim().ifEmpty { "flexibot-default" },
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
