package com.gmi.grokbot.ui

import android.content.Intent
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.gmi.grokbot.R
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.gmi.grokbot.data.ChatMode
import com.gmi.grokbot.data.matches
import com.gmi.grokbot.data.ComposioRun
import com.gmi.grokbot.data.ComposioToolkitStatus
import com.gmi.grokbot.data.SandboxRun
import com.gmi.grokbot.data.SearchSource
import com.gmi.grokbot.data.UiMessage
import com.gmi.grokbot.ui.theme.AccentImagine
import com.gmi.grokbot.ui.theme.AccentSandbox
import com.gmi.grokbot.ui.theme.AccentSearch
import com.gmi.grokbot.ui.theme.AccentThink
import com.gmi.grokbot.ui.theme.BorderSubtle
import com.gmi.grokbot.ui.theme.DangerRed
import com.gmi.grokbot.ui.theme.ObsidianBg
import com.gmi.grokbot.ui.theme.SurfaceDark
import com.gmi.grokbot.ui.theme.SurfaceElevated
import com.gmi.grokbot.ui.theme.TextPrimary
import com.gmi.grokbot.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(viewModel: ChatViewModel) {
    val state by viewModel.uiState.collectAsState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var query by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    val drafts = rememberSaveable(saver = mapSaver(
        save = { map: SnapshotStateMap<String, String> -> map.toMap() },
        restore = { saved -> mutableStateMapOf<String, String>().apply {
            saved.forEach { (key, value) -> put(key, value as String) }
        } }
    )) { mutableStateMapOf<String, String>() }
    val chatId = state.activeConversation.id
    val input = drafts[chatId].orEmpty()
    var showSettings by remember { mutableStateOf(false) }
    var showAppsDialog by remember { mutableStateOf(false) }
    var showSandboxDialog by remember { mutableStateOf(false) }
    var showModelMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val activeConv = state.activeConversation
    val selectedModel = state.models.firstOrNull { it.id == state.selectedModelId } ?: state.models.firstOrNull() ?: com.gmi.grokbot.data.DEFAULT_MODELS.first()

    var follow by remember(chatId) { mutableStateOf(true) }
    LaunchedEffect(chatId) {
        snapshotFlow { listState.isScrollInProgress }.distinctUntilChanged().collect { moving ->
            if (moving) follow = false
            else if (!listState.canScrollForward) follow = true
        }
    }
    LaunchedEffect(chatId, activeConv.messages.size) {
        if (activeConv.messages.isNotEmpty()) {
            listState.scrollToItem(activeConv.messages.lastIndex, Int.MAX_VALUE / 4)
            follow = true
        }
    }
    LaunchedEffect(activeConv.messages.lastOrNull(), follow) {
        if (follow && state.isStreaming && activeConv.messages.isNotEmpty() && !listState.isScrollInProgress) {
            listState.scrollToItem(activeConv.messages.lastIndex, Int.MAX_VALUE / 4)
        }
    }
    pendingDelete?.let { id ->
        val hasVM = state.conversations.any { it.id == id && it.sandboxId != null }
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(if (hasVM) "VM still attached" else "Delete this chat?") },
            text = { Text(if (hasVM) "Open this chat and stop its VM before deleting the history."
                else "This removes the messages and draft from this device.") },
            confirmButton = { TextButton(onClick = {
                if (hasVM) {
                    viewModel.selectConversation(id)
                    scope.launch { drawerState.close() }
                    showSandboxDialog = true
                } else {
                    drafts.remove(id)
                    viewModel.deleteConversation(id)
                }
                pendingDelete = null
            }) { Text(if (hasVM) "VM controls" else "Delete") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }

    if (showSettings) {
        SettingsDialog(
            currentSettings = state.settings,
            autoPauseSandbox = state.autoPauseSandbox,
            health = state.health,
            healthError = state.healthError,
            checkingHealth = state.checkingHealth,
            onToggleAutoPause = { viewModel.toggleAutoPauseSandbox() },
            onDismiss = { showSettings = false },
            onSave = { viewModel.saveSettings(it) },
            onTestConnection = { viewModel.refreshBackendStatus() },
        )
    }

    if (showAppsDialog) {
        ComposioAppsDialog(
            toolkits = state.composioToolkits,
            statusMessage = state.composioStatusMessage,
            onRefresh = { viewModel.refreshComposioToolkits() },
            onConnect = { slug ->
                viewModel.requestComposioConnectLink(slug) { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
            },
            onDismiss = { showAppsDialog = false },
        )
    }

    if (showSandboxDialog && !activeConv.sandboxId.isNullOrBlank()) {
        LaunchedEffect(activeConv.sandboxId) { viewModel.refreshSandbox() }
        AlertDialog(
            onDismissRequest = { showSandboxDialog = false },
            title = { Text("Agentbox VM Control", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.refreshSandbox() }) { Text("Refresh VM status") }
                    Text("Sandbox ID: ${activeConv.sandboxId}", fontSize = 12.sp, color = TextSecondary)
                    Text(
                        text = "Last reported status: ${activeConv.sandboxStatus ?: "unknown"}",
                        fontSize = 13.sp,
                        color = if (activeConv.sandboxPaused) AccentSandbox else AccentImagine,
                    )
                    Text(
                        text = "Pause stops compute while keeping workspace files. Stop & Delete terminates the VM completely.",
                        fontSize = 12.sp,
                        color = TextSecondary,
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = TextPrimary),
                    onClick = {
                        viewModel.stopAndDeleteActiveSandbox()
                        showSandboxDialog = false
                    },
                ) {
                    Text("Stop & Delete VM")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        viewModel.toggleActiveSandboxPause()
                        showSandboxDialog = false
                    }) {
                        Text(if (activeConv.sandboxPaused) "Resume" else "Pause VM")
                    }
                    TextButton(onClick = { showSandboxDialog = false }) {
                        Text("Close")
                    }
                }
            },
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = SurfaceDark) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(painterResource(R.drawable.flex_mark), null, Modifier.size(40.dp).clip(CircleShape))
                    Text("FlexiBot", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    IconButton(onClick = {
                        viewModel.newConversation()
                        scope.launch { drawerState.close() }
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "New Chat", tint = TextPrimary)
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    singleLine = true, shape = RoundedCornerShape(18.dp),
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text("Search chats and messages") },
                )
                val results = remember(query, state.conversations) {
                    state.conversations.filter { it.matches(query) }
                }
                if (results.isEmpty()) Text("No matching chats", Modifier.padding(20.dp), color = TextSecondary)
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(results, key = { it.id }) { conv ->
                        NavigationDrawerItem(
                            label = {
                                Text(
                                    text = conv.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            selected = conv.id == activeConv.id,
                            onClick = {
                                viewModel.selectConversation(conv.id)
                                scope.launch { drawerState.close() }
                            },
                            badge = {
                                IconButton(
                                    onClick = { pendingDelete = conv.id },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        },
    ) {
        Scaffold(
            containerColor = ObsidianBg,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBg),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "History", tint = TextPrimary)
                        }
                    },
                    title = {
                        Box {
                            Surface(
                                onClick = { showModelMenu = true },
                                shape = RoundedCornerShape(20.dp),
                                color = SurfaceElevated,
                                border = BorderStroke(1.dp, BorderSubtle),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = selectedModel.label,
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(
                                        Icons.Default.ExpandMore,
                                        contentDescription = "Select Model",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showModelMenu,
                                onDismissRequest = { showModelMenu = false },
                                containerColor = SurfaceElevated,
                            ) {
                                state.models.forEach { m ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(m.label, color = TextPrimary, fontSize = 14.sp)
                                                Text("${m.provider} • ${m.category}", color = TextSecondary, fontSize = 11.sp)
                                            }
                                        },
                                        onClick = {
                                            viewModel.selectModel(m.id)
                                            showModelMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        if (!activeConv.sandboxId.isNullOrBlank()) {
                            AssistChip(
                                onClick = { showSandboxDialog = true },
                                label = {
                                    Text(
                                        text = if (activeConv.sandboxPaused) "Paused" else "VM",
                                        fontSize = 11.sp,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (activeConv.sandboxPaused) Icons.Default.Pause else Icons.Default.PowerSettingsNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (activeConv.sandboxPaused) AccentSandbox else DangerRed,
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = SurfaceElevated,
                                    labelColor = if (activeConv.sandboxPaused) AccentSandbox else DangerRed,
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    (if (activeConv.sandboxPaused) AccentSandbox else DangerRed).copy(alpha = 0.45f),
                                ),
                            )
                        }
                        if (!state.settings.direct) IconButton(onClick = {
                            viewModel.refreshComposioToolkits()
                            showAppsDialog = true
                        }) {
                            Icon(Icons.Default.Extension, contentDescription = "Composio Apps", tint = TextPrimary)
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = TextPrimary)
                        }
                    },
                )
            },
            bottomBar = {
                ComposerBar(
                    direct = state.settings.direct,
                    input = input,
                    onInputChange = { drafts[chatId] = it },
                    mode = state.mode,
                    onSelectMode = { viewModel.setMode(it) },
                    enableWebSearch = state.enableWebSearch,
                    onToggleWebSearch = { viewModel.toggleWebSearch() },
                    enableSandbox = state.enableSandbox,
                    onToggleSandbox = { viewModel.toggleSandbox() },
                    enableComposio = state.enableComposio,
                    onToggleComposio = { viewModel.toggleComposio() },
                    isStreaming = state.isStreaming,
                    onSend = {
                        if (state.settings.direct && state.settings.sessionKey.isBlank()) showSettings = true
                        else if (input.isNotBlank() && !state.isStreaming) {
                            drafts.remove(chatId)
                            viewModel.sendMessage(input)
                        }
                    },
                    onStop = { viewModel.stopStreaming() },
                )
            },
        ) { innerPadding ->
            if (activeConv.messages.isEmpty()) {
                EmptyWelcome(
                    direct = state.settings.direct,
                    setup = if (state.settings.direct) state.settings.sessionKey.isBlank()
                        else state.healthError != null || (state.health?.gmiConfigured == false && state.settings.gmiApiKey.isBlank()),
                    openSettings = { showSettings = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    onPickPrompt = { prompt, mode, sandbox ->
                        viewModel.setMode(mode)
                        if (sandbox && !state.enableSandbox) viewModel.toggleSandbox()
                        drafts[chatId] = prompt
                    },
                )
            } else {
                Box(Modifier.fillMaxSize().padding(innerPadding)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(activeConv.messages, key = { it.id }) { msg ->
                        val canEdit = msg == activeConv.messages.lastOrNull() && !state.isStreaming && input.isBlank()
                        MessageBubble(msg, if (canEdit) ({
                            drafts[chatId] = activeConv.messages.lastOrNull { it.role == "user" }?.content.orEmpty()
                        }) else null)
                    }
                }
                if (!follow && listState.canScrollForward) {
                    FilledTonalIconButton(
                        onClick = { scope.launch {
                            listState.scrollToItem(activeConv.messages.lastIndex, Int.MAX_VALUE / 4)
                            follow = true
                        } },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp),
                    ) { Icon(Icons.Default.KeyboardArrowDown, "Jump to latest") }
                }
                }
            }
        }
    }
}

@Composable
private fun EmptyWelcome(
    direct: Boolean,
    setup: Boolean,
    openSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onPickPrompt: (String, ChatMode, Boolean) -> Unit,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(painterResource(R.drawable.flex_mark), "FlexiBot", Modifier.size(112.dp).clip(CircleShape))
        Spacer(Modifier.height(12.dp))
        Text("Hi, I’m Flexi!", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            "What shall we figure out today?",
            fontSize = 12.sp,
            color = TextSecondary,
        )
        Spacer(Modifier.height(24.dp))

        if (setup) {
            OutlinedButton(onClick = openSettings) {
                Text(if (direct) "Enter session key" else "Connect GMI or configure server")
            }
            Spacer(Modifier.height(12.dp))
        }
        val starters = if (direct) listOf(
            Triple("What is 18% of 2,450? Show the total with tax.", ChatMode.FAST, false),
            Triple("Explain vector databases with a Python example.", ChatMode.THINK, false),
            Triple("Help me plan a two-day trip from Lucknow.", ChatMode.FAST, false),
        ) else listOf(
            Triple("What happened in AI news today?", ChatMode.FAST, false),
            Triple("Compare two approaches to building a RAG pipeline with sources.", ChatMode.DEEPSEARCH, false),
            Triple("Run Python in Agentbox to plot a random walk.", ChatMode.THINK, true),
            Triple("Design a neon night market in old Lucknow.", ChatMode.IMAGINE, false),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            starters.forEach { (prompt, mode, sandbox) ->
                Surface(
                    onClick = { onPickPrompt(prompt, mode, sandbox) },
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            when (mode) {
                                ChatMode.FAST -> Icons.Default.Bolt
                                ChatMode.THINK -> Icons.Default.Psychology
                                ChatMode.DEEPSEARCH -> Icons.Default.TravelExplore
                                ChatMode.IMAGINE -> Icons.Default.Image
                            }, null, tint = if (mode == ChatMode.FAST || mode == ChatMode.DEEPSEARCH) AccentSearch else AccentThink,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = prompt,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = mode.label,
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: UiMessage, edit: (() -> Unit)?) {
    val isUser = msg.role == "user"
    if (isUser) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(
                shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                color = SurfaceElevated,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.widthIn(max = 310.dp),
            ) {
                Text(
                    text = msg.content,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(R.drawable.flex_mark), null, Modifier.size(30.dp).clip(CircleShape))
            Text("Flexi", fontSize = 13.sp, color = AccentSearch, fontWeight = FontWeight.SemiBold)
        }
        if (!msg.activeToolLabel.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = AccentSearch,
                )
                Text(msg.activeToolLabel, fontSize = 12.sp, color = AccentSearch)
            }
        }

        if (msg.toolResults.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SurfaceDark).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                msg.toolResults.forEach { record ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val title = when (record.name) {
                            "calculate" -> "Calculator"
                            "convert_units" -> "Unit converter"
                            "world_clock" -> "World clock"
                            "firecrawl_search" -> "Web search"
                            "agentbox_run" -> "Agentbox"
                            "generate_image" -> "Image generation"
                            else -> record.name.replace('_', ' ').take(42)
                        }
                        Text(if (record.ok) "✓" else "!", color = if (record.ok) AccentSearch else DangerRed,
                            fontWeight = FontWeight.Bold)
                        Column(Modifier.weight(1f)) {
                            Text(title, color = TextSecondary, fontSize = 12.sp)
                            Text(record.summary, color = TextPrimary, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        if (msg.reasoning.isNotBlank()) {
            ReasoningCard(msg.reasoning, msg.isStreaming)
        }

        if (msg.sources.isNotEmpty()) {
            SourcesCarousel(msg.sources)
        }

        msg.sandboxRuns.forEach { run ->
            SandboxCard(run)
        }

        msg.composioRuns.forEach { run ->
            ComposioCard(run)
        }

        msg.imageUrls.forEach { url ->
            AsyncImage(
                model = url,
                contentDescription = "Generated image",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceDark),
            )
        }

        if (msg.content.isNotBlank()) {
            ReplyBody(msg.content, msg.isStreaming, msg.isError, edit)
        } else if (msg.isStreaming && msg.activeToolLabel.isNullOrBlank()) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun ReasoningCard(reasoning: String, isStreaming: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, AccentThink.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Psychology, contentDescription = null, tint = AccentThink, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (isStreaming) "Thinking..." else "Reasoning trace",
                        color = AccentThink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (expanded) {
                Spacer(Modifier.height(6.dp))
                Text(reasoning, color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun SourcesCarousel(sources: List<SearchSource>) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Language, contentDescription = null, tint = AccentSearch, modifier = Modifier.size(14.dp))
            Text("Firecrawl Sources (${sources.size})", fontSize = 12.sp, color = AccentSearch, fontWeight = FontWeight.SemiBold)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sources) { item ->
                val host = runCatching { Uri.parse(item.url).host.orEmpty().removePrefix("www.") }.getOrDefault(item.url)
                Surface(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.width(200.dp),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(host, color = AccentSearch, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun SandboxCard(run: SandboxRun) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0D1117),
        border = BorderStroke(1.dp, AccentSandbox.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Terminal, contentDescription = null, tint = AccentSandbox, modifier = Modifier.size(15.dp))
                    Text(
                        text = "Agentbox ${run.sandboxId.take(10)}",
                        color = AccentSandbox,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val codeLabel = run.exitCode?.let { "exit $it" } ?: run.status
                Text(codeLabel, color = if (run.exitCode == 0) AccentSandbox else DangerRed, fontSize = 11.sp)
            }
            if (run.stdout.isNotBlank()) {
                Text(
                    text = run.stdout.trimEnd(),
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                )
            }
            if (run.stderr.isNotBlank()) {
                Text(
                    text = run.stderr.trimEnd(),
                    color = DangerRed,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun ComposioCard(run: ComposioRun) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, AccentThink.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Extension, contentDescription = null, tint = AccentThink, modifier = Modifier.size(15.dp))
                    Text(run.tool, color = AccentThink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(run.status, color = if (run.status == "error") DangerRed else AccentSandbox, fontSize = 11.sp)
            }
            if (run.output.isNotBlank()) {
                Text(
                    text = run.output.take(400),
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ComposioAppsDialog(
    toolkits: List<ComposioToolkitStatus>,
    statusMessage: String?,
    onRefresh: () -> Unit,
    onConnect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Composio Connected Apps", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Connect apps via OAuth so FlexiBot can read/act across Gmail, GitHub, Slack, X, Calendar, and Notion.",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
                if (!statusMessage.isNullOrBlank()) {
                    Text(statusMessage, fontSize = 12.sp, color = AccentImagine)
                }
                toolkits.forEach { tk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(tk.name, fontSize = 14.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (tk.connected) "Connected" else "Not connected",
                                fontSize = 11.sp,
                                color = if (tk.connected) AccentSandbox else TextSecondary,
                            )
                        }
                        OutlinedButton(onClick = { onConnect(tk.slug) }) {
                            Text(if (tk.connected) "Reconnect" else "Connect", fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
        dismissButton = {
            TextButton(onClick = onRefresh) { Text("Refresh") }
        },
    )
}

@Composable
private fun ComposerBar(
    direct: Boolean,
    input: String,
    onInputChange: (String) -> Unit,
    mode: ChatMode,
    onSelectMode: (ChatMode) -> Unit,
    enableWebSearch: Boolean,
    onToggleWebSearch: () -> Unit,
    enableSandbox: Boolean,
    onToggleSandbox: () -> Unit,
    enableComposio: Boolean,
    onToggleComposio: () -> Unit,
    isStreaming: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Surface(
        color = SurfaceDark,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ModeChip(
                    selected = mode == ChatMode.FAST,
                    label = "Fast",
                    icon = Icons.Default.Bolt,
                    accent = TextPrimary,
                    onClick = { onSelectMode(ChatMode.FAST) },
                )
                ModeChip(
                    selected = mode == ChatMode.THINK,
                    label = "Think",
                    icon = Icons.Default.Psychology,
                    accent = AccentThink,
                    onClick = { onSelectMode(ChatMode.THINK) },
                )
                if (!direct) {
                ModeChip(
                    selected = mode == ChatMode.DEEPSEARCH,
                    label = "DeepSearch",
                    icon = Icons.Default.TravelExplore,
                    accent = AccentSearch,
                    onClick = { onSelectMode(ChatMode.DEEPSEARCH) },
                )
                ModeChip(
                    selected = mode == ChatMode.IMAGINE,
                    label = "Imagine",
                    icon = Icons.Default.Image,
                    accent = AccentImagine,
                    onClick = { onSelectMode(ChatMode.IMAGINE) },
                )
                ModeChip(
                    selected = enableWebSearch,
                    label = "Firecrawl",
                    icon = Icons.Default.Language,
                    accent = AccentSearch,
                    onClick = onToggleWebSearch,
                )
                ModeChip(
                    selected = enableSandbox,
                    label = "Agentbox",
                    icon = Icons.Default.Terminal,
                    accent = AccentSandbox,
                    onClick = onToggleSandbox,
                )
                ModeChip(
                    selected = enableComposio,
                    label = "Composio",
                    icon = Icons.Default.Extension,
                    accent = AccentThink,
                    onClick = onToggleComposio,
                )
                } else { Text("Direct GMI", Modifier.align(Alignment.CenterVertically).padding(8.dp), color = AccentSearch, fontSize = 12.sp) }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    trailingIcon = { DictateButton { words ->
                        onInputChange(listOf(input.trimEnd(), words).filter { it.isNotBlank() }.joinToString(" "))
                    } },
                    placeholder = {
                        Text(
                            text = when (mode) {
                                ChatMode.IMAGINE -> "Describe an image to generate..."
                                ChatMode.DEEPSEARCH -> "Ask anything to DeepSearch via Firecrawl..."
                                else -> "Ask FlexiBot anything..."
                            },
                            color = TextSecondary,
                            fontSize = 14.sp,
                        )
                    },
                    shape = RoundedCornerShape(22.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BorderSubtle,
                        unfocusedBorderColor = BorderSubtle,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.weight(1f),
                )

                IconButton(
                    enabled = isStreaming || input.isNotBlank(),
                    onClick = { if (isStreaming) onStop() else onSend() },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (isStreaming) DangerRed else if (input.isBlank()) BorderSubtle else AccentSearch),
                ) {
                    Icon(
                        imageVector = if (isStreaming) Icons.Default.Stop else Icons.AutoMirrored.Filled.Send,
                        contentDescription = if (isStreaming) "Stop" else "Send",
                        tint = ObsidianBg,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeChip(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 12.sp) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = ObsidianBg,
            labelColor = TextSecondary,
            iconColor = TextSecondary,
            selectedContainerColor = accent.copy(alpha = 0.16f),
            selectedLabelColor = accent,
            selectedLeadingIconColor = accent,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = BorderSubtle,
            selectedBorderColor = accent.copy(alpha = 0.5f),
        ),
    )
}
