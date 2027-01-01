package com.krish.pushhub.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.Release

@Composable
fun ReleasesScreen(vm: MainViewModel, route: Route.Releases) {
    val loader = rememberLoader(route.repo, cacheKey = "releases:${vm.user}:${route.repo}") { vm.api.listReleases(route.repo) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Release?>(null) }
    val openLink = rememberLinkOpener(vm)

    DetailScreen(
        title = "Releases",
        subtitle = route.repo,
        onBack = { vm.back() },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New release") },
            )
        },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { list ->
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (list.isEmpty()) item { EmptyHint("No releases yet. Tap New release to publish one with your APK attached.") }
                    items(list, key = { it.id }, contentType = { "release" }) { r ->
                        ReleaseCard(vm, route.repo, r, openLink) { deleting = r }
                    }
                }
            }
        }
    }

    if (creating) {
        NewReleaseDialog(vm, route.repo, onDismiss = { creating = false }) {
            creating = false
            LoaderCache.clear()
            loader.load(silent = true)
        }
    }
    deleting?.let { r ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete release ${r.tag}?") },
            text = { Text("The release and its files are removed. The tag stays.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    vm.background({ vm.api.deleteRelease(route.repo, r.id) }) {
                        vm.toast("Release deleted")
                        loader.load(silent = true)
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ReleaseCard(vm: MainViewModel, repo: String, r: Release, onLink: (String) -> Unit, onDelete: () -> Unit) {
    var notes by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(r.tag, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (r.draft) AssistChip(onClick = {}, label = { Text("Draft") })
                if (r.prerelease) AssistChip(onClick = {}, label = { Text("Pre-release") })
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete release") }
            }
            if (r.name.isNotBlank() && r.name != r.tag) Text(r.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                "${r.author.ifEmpty { "someone" }} · ${timeAgo(r.publishedAt)} ago",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (r.body.isNotBlank()) {
                TextButton(onClick = { notes = !notes }) { Text(if (notes) "Hide notes" else "Show notes") }
                if (notes) Markdown(r.body, repo = repo, breaks = false, onLink = onLink)
            }
            r.assets.forEach { a ->
              Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${humanSize(a.size)} · ${a.downloads} downloads",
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
                        FilledTonalButton(onClick = { vm.downloadReleaseAsset(repo, a) }) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (a.name.endsWith(".apk", ignoreCase = true)) "Install" else "Download")
                        }
                    }
                }
                if (vm.downloading == a.id) {
                    if (vm.downloadProgress >= 0f) {
                        androidx.compose.material3.LinearProgressIndicator(progress = { vm.downloadProgress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
              }
            }
        }
    }
}

private fun displayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) return c.getString(0)
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "file"
}

@Composable
private fun NewReleaseDialog(vm: MainViewModel, repo: String, onDismiss: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var tag by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(vm.currentRepo?.defaultBranch ?: "main") }
    var pre by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files = it }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("New release") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(tag, { tag = it }, label = { Text("Tag (for example v1.0.0)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(target, { target = it }, label = { Text("Branch to tag") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pre-release", Modifier.weight(1f))
                    Switch(pre, { pre = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Save as draft", Modifier.weight(1f))
                    Switch(draft, { draft = it })
                }
                TextButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                    Text(if (files.isEmpty()) "Attach files (APK…)" else "${files.size} file(s) attached. Change")
                }
                files.forEach { Text(displayName(context, it), style = MaterialTheme.typography.bodySmall) }
                if (busy) Text("Publishing…", color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            TextButton(
                enabled = tag.isNotBlank() && !busy,
                onClick = {
                    busy = true
                    val picked = files
                    vm.background({
                        val rel = vm.api.createRelease(repo, tag.trim(), title.trim().ifEmpty { tag.trim() }, notes, target.trim(), pre, draft)
                        for (uri in picked) {
                            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: continue
                            vm.api.uploadReleaseAsset(repo, rel.id, displayName(context, uri), bytes)
                        }
                    }, done = {
                        vm.toast("Release published")
                        onDone()
                    })
                },
            ) { Text("Publish") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}
