@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.krish.pushhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import com.krish.pushhub.data.Workflow
import com.krish.pushhub.data.WfInput
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.Job
import com.krish.pushhub.data.Run
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StatusIcon(status: String, conclusion: String, size: Dp = 22.dp) {
    val colors = LocalStateColors.current
    when {
        status != "completed" -> CircularProgressIndicator(modifier = Modifier.size(size), strokeWidth = 2.5.dp)
        conclusion == "success" -> Icon(
            Icons.Filled.CheckCircle, contentDescription = "Succeeded", tint = colors.open, modifier = Modifier.size(size),
        )
        conclusion == "failure" || conclusion == "timed_out" || conclusion == "startup_failure" -> Icon(
            Icons.Filled.Cancel, contentDescription = "Failed", tint = colors.closed, modifier = Modifier.size(size),
        )
        else -> Icon(
            Icons.Filled.Info, contentDescription = conclusion, tint = colors.neutral, modifier = Modifier.size(size),
        )
    }
}

// ---- repo tab: runs + start a workflow ---------------------------------------------

@Composable
fun ActionsTab(vm: MainViewModel) {
    val repo = vm.currentRepo ?: return
    var pickWorkflow by remember { mutableStateOf(false) }
    var inputsFor by remember { mutableStateOf<Pair<Workflow, List<WfInput>>?>(null) }
    val inputValues = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }

    // Keep running builds fresh while this tab is visible.
    LaunchedEffect(Unit) {
        while (true) {
            delay(8000)
            if (vm.runs.any { it.inProgress }) vm.loadRuns(silent = true)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(onClick = { pickWorkflow = true }) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Run workflow")
            }
            OutlinedButton(onClick = { vm.loadRuns() }) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Refresh")
            }
        }
        if (vm.runsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn {
            items(vm.runs, key = { it.id }) { run ->
                ListItem(
                    headlineContent = { Text(run.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("${run.name} · ${run.branch} · ${timeAgo(run.created)}") },
                    leadingContent = { StatusIcon(run.status, run.conclusion) },
                    modifier = Modifier.clickable { vm.navigate(Route.RunDetail(repo.fullName, run.id)) },
                )
                HorizontalDivider()
            }
            if (vm.runs.isEmpty() && !vm.runsLoading) {
                item { EmptyHint("No workflow runs yet. Pushing a repo with a workflow file starts one.") }
            }
        }
    }

    if (pickWorkflow) {
        AlertDialog(
            onDismissRequest = { pickWorkflow = false },
            title = { Text("Run on ${vm.branch}") },
            text = {
                if (vm.workflows.isEmpty()) {
                    Text("No workflows found in this repository.")
                } else {
                    Column {
                        vm.workflows.forEach { w ->
                            ListItem(
                                headlineContent = { Text(w.name) },
                                supportingContent = { Text(w.path) },
                                modifier = Modifier.clickable {
                                    pickWorkflow = false
                                    vm.loadWorkflowInputs(w) { list ->
                                        if (list.isEmpty()) {
                                            vm.dispatchWorkflow(w)
                                        } else {
                                            inputValues.clear()
                                            list.forEach { inputValues[it.name] = it.default }
                                            inputsFor = w to list
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickWorkflow = false }) { Text("Close") } },
        )
    }
    inputsFor?.let { (w, list) ->
        val missing = list.any { it.required && inputValues[it.name].isNullOrBlank() }
        AlertDialog(
            onDismissRequest = { inputsFor = null },
            title = { Text(w.name) },
            text = {
                Column(
                    Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    list.forEach { i ->
                        if (i.type == "boolean") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(i.name, Modifier.weight(1f))
                                Switch(
                                    checked = inputValues[i.name] == "true",
                                    onCheckedChange = { inputValues[i.name] = it.toString() },
                                )
                            }
                        } else if (i.options.isNotEmpty()) {
                            Text(i.name + if (i.required) " *" else "", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                i.options.forEach { o ->
                                    FilterChip(
                                        selected = inputValues[i.name] == o,
                                        onClick = { inputValues[i.name] = o },
                                        label = { Text(o) },
                                    )
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = inputValues[i.name].orEmpty(),
                                onValueChange = { inputValues[i.name] = it },
                                label = { Text(i.name + if (i.required) " *" else "") },
                                supportingText = if (i.description.isNotBlank()) ({ Text(i.description) }) else null,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !missing,
                    onClick = {
                        val values = inputValues.toMap().filterValues { it.isNotEmpty() }
                        inputsFor = null
                        vm.dispatchWorkflow(w, values)
                    },
                ) { Text("Run") }
            },
            dismissButton = { TextButton(onClick = { inputsFor = null }) { Text("Cancel") } },
        )
    }
}

// ---- run detail ----------------------------------------------------------------------

private class RunBundle(val run: Run, val jobs: List<Job>)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RunDetailScreen(vm: MainViewModel, route: Route.RunDetail) {
    val loader = rememberLoader(route.repo, route.runId) {
        RunBundle(vm.api.getRun(route.repo, route.runId), vm.api.listJobs(route.repo, route.runId))
    }
    val uriHandler = LocalUriHandler.current
    var deleteTarget by remember { mutableStateOf<com.krish.pushhub.data.ArtifactItem?>(null) }
    deleteTarget?.let { t ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete artifact?") },
            text = { Text("${t.name} (${humanSize(t.size)}) will be removed from GitHub. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { deleteTarget = null; vm.deleteArtifact(route.repo, t) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }

    LaunchedEffect(route.runId) {
        vm.loadArtifacts(route.repo, route.runId)
        while (true) {
            delay(6000)
            if (loader.value?.run?.inProgress == true) loader.load(silent = true)
        }
    }

    DetailScreen(title = "Run", subtitle = route.repo, onBack = { vm.back() }) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { b ->
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatusIcon(b.run.status, b.run.conclusion, 26.dp)
                                Text(b.run.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                "${b.run.name} · ${b.run.branch} · ${timeAgo(b.run.created)} ago · " +
                                    if (b.run.inProgress) b.run.status.replace('_', ' ') else b.run.conclusion,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (b.run.inProgress) {
                                    OutlinedButton(onClick = {
                                        vm.background({ vm.api.cancelRun(route.repo, route.runId) }) {
                                            vm.toast("Cancelling…")
                                            loader.load(silent = true)
                                        }
                                    }) { Text("Cancel run") }
                                } else {
                                    FilledTonalButton(onClick = {
                                        vm.background({ vm.api.rerunRun(route.repo, route.runId, false) }) {
                                            vm.toast("Re-running all jobs")
                                            loader.load(silent = true)
                                        }
                                    }) { Text("Re-run all") }
                                    if (b.run.conclusion == "failure") {
                                        OutlinedButton(onClick = {
                                            vm.background({ vm.api.rerunRun(route.repo, route.runId, true) }) {
                                                vm.toast("Re-running failed jobs")
                                                loader.load(silent = true)
                                            }
                                        }) { Text("Re-run failed") }
                                    }
                                }
                                OutlinedButton(onClick = { uriHandler.openUri(b.run.url) }) { Text("Open on GitHub") }
                            }
                        }
                    }

                    item { Text("Jobs", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                    items(b.jobs, key = { it.id }) { job ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { vm.navigate(Route.JobLog(route.repo, job.id, job.name)) },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    StatusIcon(job.status, job.conclusion)
                                    Text(job.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Text("Log ›", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                                job.steps.forEach { s ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        StatusIcon(s.status, s.conclusion, 16.dp)
                                        Text(
                                            s.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item { Text("Artifacts", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                    if (vm.artifactsLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (!vm.artifactsLoading && vm.artifacts.isEmpty()) {
                        item {
                            Text(
                                if (b.run.inProgress) "Available when the run finishes." else "No artifacts on this run.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(vm.artifacts, key = { "a${it.id}" }) { a ->
                      Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (a.expired) "Expired" else humanSize(a.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (vm.downloading == a.id) {
                                Text(
                                    if (vm.downloadProgress >= 0f) "${(vm.downloadProgress * 100).toInt()}%" else "…",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            } else {
                                FilledTonalButton(
                                    onClick = { vm.downloadArtifact(a) },
                                    enabled = !a.expired && vm.downloading == null,
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Get")
                                }
                            }
                            IconButton(onClick = { deleteTarget = a }, enabled = vm.downloading == null) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete artifact")
                            }
                        }
                        if (vm.downloading == a.id) {
                            if (vm.downloadProgress >= 0f) {
                                LinearProgressIndicator(progress = { vm.downloadProgress }, modifier = Modifier.fillMaxWidth())
                            } else {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                            }
                        }
                      }
                    }
                    item {
                        Text(
                            "If an artifact holds an APK, it is saved to Downloads and the installer opens.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

// ---- job log ----------------------------------------------------------------------------

private val LOG_TIME = Regex("^\\d{4}-\\d{2}-\\d{2}T[\\d:.]+Z ?")

@Composable
fun JobLogScreen(vm: MainViewModel, route: Route.JobLog) {
    val loader = rememberLoader(route.repo, route.jobId) { vm.api.getJobLog(route.repo, route.jobId) }
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val colors = LocalStateColors.current

    val lines = remember(loader.value) {
        loader.value.orEmpty().split('\n').map { LOG_TIME.replaceFirst(it, "") }
    }
    val firstError = lines.indexOfFirst { it.contains("##[error]") || it.contains("error:", ignoreCase = true) }

    // Failures are almost always at the end, so open on the last line.
    LaunchedEffect(lines.size) {
        if (lines.size > 1) listState.scrollToItem(lines.lastIndex)
    }

    DetailScreen(
        title = route.name,
        subtitle = "Job log",
        onBack = { vm.back() },
        actions = {
            TextButton(onClick = {
                val tail = lines.takeLast(80).joinToString("\n").takeLast(6000)
                vm.navigate(Route.Ai(route.repo, "This GitHub Actions job (${route.name}) failed. Explain why and how to fix it. Log tail:\n\n$tail"))
            }) { Text("Ask AI") }
            if (firstError >= 0) {
                IconButton(onClick = { scope.launch { listState.animateScrollToItem(firstError) } }) {
                    Icon(Icons.Filled.Warning, contentDescription = "Jump to first error")
                }
            }
            IconButton(onClick = { scope.launch { listState.animateScrollToItem(lines.lastIndex.coerceAtLeast(0)) } }) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Jump to end")
            }
            IconButton(onClick = {
                clipboard.setText(AnnotatedString(lines.joinToString("\n")))
                vm.toast("Log copied")
            }) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy log") }
        },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) {
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(lines.size) { idx ->
                        val line = lines[idx]
                        val isErr = line.contains("##[error]")
                        val isGroup = line.startsWith("##[group]")
                        Text(
                            line.removePrefix("##[group]").removePrefix("##[error]").ifEmpty { " " },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontWeight = if (isGroup) FontWeight.Bold else FontWeight.Normal,
                            color = if (isErr) colors.closed else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}
