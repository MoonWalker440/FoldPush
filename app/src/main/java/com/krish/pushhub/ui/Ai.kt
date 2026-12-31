package com.krish.pushhub.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.AiClient
import com.krish.pushhub.data.AiConfig
import com.krish.pushhub.data.AiEvent
import com.krish.pushhub.data.AiProvider
import com.krish.pushhub.data.AiRequest
import com.krish.pushhub.data.AiStore
import com.krish.pushhub.data.AiTask
import com.krish.pushhub.data.aiUrlProblem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AiMsg(val role: String, val text: String)

/** Chat state for the AI screen. Lives in the ViewModel so a running answer survives leaving the screen. */
class AiChat(context: android.content.Context) {
    private val store = AiStore(context)
    private val client = AiClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    var config by mutableStateOf(store.load())
        private set
    val messages = mutableStateListOf<AiMsg>()
    var running by mutableStateOf(false)
        private set
    var status by mutableStateOf("")
        private set
    private var sessionId: String? = null
    private var projectPath: String? = null
    private var streaming = false
    private val historyFile = java.io.File(context.filesDir, "ai_chat.json")

    init {
        try {
            if (historyFile.exists()) {
                val o = org.json.JSONObject(historyFile.readText())
                sessionId = o.optString("sessionId").ifBlank { null }
                projectPath = o.optString("projectPath").ifBlank { null }
                val arr = o.optJSONArray("messages")
                if (arr != null) for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    messages.add(AiMsg(m.optString("role"), m.optString("text")))
                }
            }
        } catch (e: Exception) {
            historyFile.delete()
        }
    }

    private fun saveHistory() {
        try {
            if (messages.isEmpty()) {
                historyFile.delete()
                return
            }
            val arr = org.json.JSONArray()
            messages.takeLast(200).forEach { arr.put(org.json.JSONObject().put("role", it.role).put("text", it.text)) }
            historyFile.writeText(
                org.json.JSONObject().put("sessionId", sessionId.orEmpty()).put("projectPath", projectPath.orEmpty())
                    .put("messages", arr).toString(),
            )
        } catch (e: Exception) {
            // History is a convenience; never crash over it.
        }
    }

    fun update(c: AiConfig) {
        config = c
        store.save(c)
    }

    fun newChat() {
        stop()
        messages.clear()
        sessionId = null
        projectPath = null
        status = ""
        saveHistory()
    }

    fun stop() {
        client.cancel()
        job?.cancel()
        running = false
    }

    suspend fun test(): String? = withContext(Dispatchers.IO) {
        aiUrlProblem(config.url)?.let { return@withContext it }
        try {
            client.ping(config.url, config.key)
            null
        } catch (e: Exception) {
            e.message ?: "Could not reach the server"
        }
    }

    fun send(text: String, target: String, githubToken: String?) {
        val c = config
        val problem = aiUrlProblem(c.url)
        if (problem != null || c.key.isBlank()) {
            messages.add(AiMsg("error", problem ?: "Add your API key in the AI settings (gear icon)."))
            return
        }
        val t = target.trim()
        val readOnly = c.task == AiTask.ASK || c.task == AiTask.EXPLAIN || c.task == AiTask.REVIEW
        val prompt = when (c.task) {
            AiTask.ASK -> text
            AiTask.EXPLAIN -> "Explain this project. $text"
            AiTask.REVIEW -> "Review this codebase and list concrete problems. Do not modify any files. $text"
            AiTask.EDIT, AiTask.PR -> text
        }
        val local = projectPath
        val req = AiRequest(
            message = prompt,
            githubUrl = if (local == null && t.isNotEmpty() && !t.startsWith("/")) "https://github.com/${t.removePrefix("https://github.com/")}" else null,
            projectPath = local ?: t.takeIf { it.startsWith("/") },
            provider = c.provider,
            model = c.model,
            sessionId = sessionId,
            createBranch = c.task == AiTask.EDIT || c.task == AiTask.PR,
            createPR = c.task == AiTask.PR,
            readOnly = readOnly,
            githubToken = if (c.shareGithubToken) githubToken else null,
        )
        messages.add(AiMsg("user", text))
        running = true
        status = "Starting…"
        streaming = false
        job = scope.launch {
            try {
                client.run(c.url, c.key, req) { ev -> handle(ev) }
            } catch (e: Exception) {
                if (running) withContext(Dispatchers.Main) { messages.add(AiMsg("error", e.message ?: "Connection lost")) }
            } finally {
                withContext(Dispatchers.Main) {
                    running = false
                    status = ""
                    streaming = false
                }
            }
        }
    }

    private fun handle(ev: AiEvent) {
        scope.launch(Dispatchers.Main) {
            when (ev) {
                is AiEvent.Session -> if (ev.id.isNotBlank()) sessionId = ev.id
                is AiEvent.Status -> {
                    if (ev.projectPath.isNotBlank()) projectPath = ev.projectPath
                    if (ev.text.isNotBlank()) status = ev.text
                }
                is AiEvent.Delta -> {
                    status = "Writing…"
                    if (streaming && messages.lastOrNull()?.role == "ai") {
                        val last = messages.removeAt(messages.lastIndex)
                        messages.add(AiMsg("ai", last.text + ev.text))
                    } else {
                        messages.add(AiMsg("ai", ev.text))
                        streaming = true
                    }
                }
                AiEvent.StreamEnd -> {}
                is AiEvent.Text -> {
                    if (ev.text.isBlank()) return@launch
                    if (streaming && messages.lastOrNull()?.role == "ai") {
                        messages.removeAt(messages.lastIndex)
                    }
                    messages.add(AiMsg("ai", ev.text))
                    streaming = false
                }
                is AiEvent.Tool -> {
                    status = "Using ${ev.name}…"
                    streaming = false
                    messages.add(AiMsg("tool", ev.name))
                }
                is AiEvent.Error -> messages.add(AiMsg("error", ev.text))
            }
            saveHistory()
        }
    }
}

@Composable
fun AiScreen(vm: MainViewModel, route: Route.Ai) {
    val chat = vm.ai
    val c = chat.config
    var target by remember { mutableStateOf(route.repo.orEmpty()) }
    var input by remember { mutableStateOf(route.prompt) }
    var settings by remember { mutableStateOf(c.url.isBlank() || c.key.isBlank()) }
    val openLink = rememberLinkOpener(vm)
    val list = rememberLazyListState()
    LaunchedEffect(chat.messages.size, chat.messages.lastOrNull()?.text?.length) {
        if (chat.messages.isNotEmpty()) list.animateScrollToItem(chat.messages.lastIndex)
    }

    DetailScreen(
        title = "AI",
        subtitle = c.provider.label + " · " + c.task.label,
        onBack = { vm.back() },
        actions = {
            IconButton(onClick = { chat.newChat() }) { Icon(Icons.Filled.Add, contentDescription = "New chat") }
            IconButton(onClick = { settings = true }) { Icon(Icons.Filled.Settings, contentDescription = "AI settings") }
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            placeholder = { Text(c.task.hint) },
                            maxLines = 5,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f),
                        )
                        if (chat.running) {
                            IconButton(onClick = { chat.stop() }) { Icon(Icons.Filled.Stop, contentDescription = "Stop") }
                        } else {
                            IconButton(
                                enabled = input.isNotBlank(),
                                onClick = {
                                    val q = input.trim()
                                    input = ""
                                    chat.send(q, target, vm.api.token)
                                },
                            ) { Icon(Icons.Filled.Send, contentDescription = "Send") }
                        }
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiProvider.values().forEach { p ->
                        FilterChip(selected = c.provider == p, onClick = { chat.update(c.copy(provider = p)) }, label = { Text(p.label) })
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiTask.values().forEach { t ->
                        FilterChip(selected = c.task == t, onClick = { chat.update(c.copy(task = t)) }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("Repository (owner/name) or server folder (/path)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (chat.running) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(chat.status, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
            }
            if (chat.messages.isEmpty()) {
                EmptyHint("Pick an AI and a task, then describe what you want. Edit + PR creates a branch and opens a pull request when it is done.")
            }
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(chat.messages.size, contentType = { chat.messages[it].role }) { i ->
                    val m = chat.messages[i]
                    when (m.role) {
                        "user" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                SelectionContainer { Text(m.text, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onPrimaryContainer) }
                            }
                        }
                        "tool" -> Text("🔧 ${m.text}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        "error" -> Text(m.text, color = MaterialTheme.colorScheme.error)
                        else -> Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Box(Modifier.padding(12.dp)) { Markdown(text = m.text, onLink = openLink) }
                        }
                    }
                }
            }
        }
    }

    if (settings) AiSettingsDialog(vm, onDismiss = { settings = false })
}

@Composable
private fun AiSettingsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val chat = vm.ai
    var url by remember { mutableStateOf(chat.config.url) }
    var key by remember { mutableStateOf(chat.config.key) }
    var model by remember { mutableStateOf(chat.config.model) }
    var share by remember { mutableStateOf(chat.config.shareGithubToken) }
    var result by remember { mutableStateOf("") }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun commit() = chat.update(chat.config.copy(url = url.trim(), key = key.trim(), model = model.trim(), shareGithubToken = share))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI server") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "FoldPush talks to your own CloudCLI (claudecodeui) server. Create an API key in its web UI under Settings, API keys.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(url, { url = it }, label = { Text("Server address") }, placeholder = { Text("https://my-server.example") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    key, { key = it }, label = { Text("API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(model, { model = it }, label = { Text("Model (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Send my GitHub token for private repos", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = share, onCheckedChange = { share = it })
                }
                if (result.isNotBlank()) Text(result, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Default)
            }
        },
        confirmButton = { TextButton(onClick = { commit(); onDismiss() }) { Text("Save") } },
        dismissButton = {
            TextButton(onClick = {
                commit()
                result = "Testing…"
                scope.launch { result = chat.test() ?: "Connected" }
            }) { Text("Test") }
        },
    )
}
