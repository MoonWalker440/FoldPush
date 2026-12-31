@file:OptIn(ExperimentalMaterial3Api::class)

package com.krish.pushhub.ui

import androidx.compose.material3.Checkbox
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.RepoTab
import com.krish.pushhub.data.StagedKind
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun UploadTab(vm: MainViewModel) {
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.stageUris(uris)
    }
    val pickZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.stageUris(listOf(uri))
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.stageFolder(uri)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Add to this push", style = MaterialTheme.typography.titleMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { pickFiles.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Files")
            }
            FilledTonalButton(
                onClick = {
                    pickZip.launch(
                        arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
                    )
                },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("ZIP")
            }
            FilledTonalButton(
                onClick = { pickFolder.launch(null) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Folder")
            }
        }

        var presetDialog by remember { mutableStateOf(false) }
        var renaming by remember { mutableStateOf<com.krish.pushhub.data.Staged?>(null) }
        var renameText by remember { mutableStateOf("") }
        renaming?.let { item ->
            AlertDialog(
                onDismissRequest = { renaming = null },
                title = { Text("Rename before upload") },
                text = {
                    OutlinedTextField(renameText, { renameText = it }, label = { Text("Name in the repo") }, singleLine = true)
                },
                confirmButton = { TextButton(onClick = { vm.renameStaged(item, renameText); renaming = null }) { Text("Rename") } },
                dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
            )
        }
        vm.previewList?.let { list -> PreviewDialog(vm, list) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.presets.forEach { p ->
                var del by remember { mutableStateOf(false) }
                Box {
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = Color.Transparent,
                        modifier = Modifier.tap(onLongClick = { del = true }, onClick = { vm.applyPreset(p) }),
                    ) {
                        Text(p.name, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    DropdownMenu(expanded = del, onDismissRequest = { del = false }) {
                        DropdownMenuItem(text = { Text("Delete preset") }, onClick = { del = false; vm.deletePreset(p) })
                    }
                }
            }
            AssistChip(onClick = { presetDialog = true }, label = { Text("+ Save as preset") })
        }
        if (presetDialog) {
            var name by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { presetDialog = false },
                title = { Text("Save preset") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Saves the branch, folder, ZIP and commit message options. Long-press a preset to delete it.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    }
                },
                confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.savePreset(name); presetDialog = false }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { presetDialog = false }) { Text("Cancel") } },
            )
        }

        OutlinedCard(Modifier.fillMaxWidth()) {
            if (vm.staged.isEmpty()) {
                Text(
                    "Nothing staged yet. Pick files, a ZIP or a whole folder, or share files to FoldPush from any app.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column {
                    val total = vm.staged.sumOf { it.size }
                    Text(
                        "${vm.staged.size} item${if (vm.staged.size == 1) "" else "s"}" +
                            (if (total > 0) " · ${humanSize(total)}" else "") +
                            " ready to push as one commit",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
                    )
                    vm.staged.forEach { s ->
                        ListItem(
                            headlineContent = { Text(s.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                val size = humanSize(s.size)
                                Text(
                                    when (s.kind) {
                                        StagedKind.FILE -> size
                                        StagedKind.ZIP ->
                                            if (vm.extractZips) "ZIP · extracted into the repo" else "ZIP · pushed as one file"
                                        StagedKind.FOLDER -> "Folder"
                                    }
                                )
                            },
                            leadingContent = {
                                Icon(
                                    when (s.kind) {
                                        StagedKind.FILE -> Icons.Filled.Description
                                        StagedKind.ZIP -> Icons.Filled.FolderZip
                                        StagedKind.FOLDER -> Icons.Filled.Folder
                                    },
                                    contentDescription = null,
                                )
                            },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { renaming = s; renameText = s.name }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Rename")
                                    }
                                    IconButton(onClick = { vm.unstage(s) }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove")
                                    }
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                    TextButton(
                        onClick = { vm.loadPreview() },
                        enabled = !vm.previewing && vm.currentRepo != null,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) { Text(if (vm.previewing) "Listing files…" else "Preview files (untick any)") }
                }
            }
        }

        Text("Options", style = MaterialTheme.typography.titleMedium)

        var branchMenu by remember { mutableStateOf(false) }
        var browse by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { branchMenu = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(GhIcons.Branch, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Branch: ${vm.branch}", modifier = Modifier.weight(1f), maxLines = 1)
            }
            DropdownMenu(expanded = branchMenu, onDismissRequest = { branchMenu = false }) {
                vm.branches.forEach { b ->
                    DropdownMenuItem(text = { Text(b) }, onClick = { branchMenu = false; vm.selectBranch(b) })
                }
            }
        }
        OutlinedTextField(
            value = vm.targetDir,
            onValueChange = { vm.targetDir = it },
            label = { Text("Upload into folder (empty = repo root)") },
            placeholder = { Text("e.g. app/src/main") },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { browse = true }) { Icon(Icons.Filled.Folder, contentDescription = "Browse folders") }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Goes to: ${vm.branch} / ${vm.targetDir.trim('/').ifEmpty { "(repo root)" }}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (browse) FolderPickerDialog(vm, onDismiss = { browse = false }, onPick = { vm.targetDir = it; browse = false })
        SwitchRow(
            title = "Extract ZIPs",
            subtitle = "Unpack ZIP files into the repo instead of uploading the .zip itself",
            checked = vm.extractZips,
            onChange = { vm.extractZips = it },
        )
        SwitchRow(
            title = "Keep the folder itself",
            subtitle = "On: a picked folder is uploaded with its name and everything inside it. Off: only its contents go into the target folder",
            checked = vm.keepRoot,
            onChange = { vm.keepRoot = it },
        )
        SwitchRow(
            title = "Shrink big photos",
            subtitle = "JPG and PNG files are scaled to 2048 px on the longest side before upload",
            checked = vm.compressImages,
            onChange = { vm.compressImages = it },
        )
        SwitchRow(
            title = "Pack everything into one ZIP",
            subtitle = "Makes a ZIP on this phone and uploads just that file",
            checked = vm.zipAll,
            onChange = { vm.zipAll = it },
        )
        if (vm.zipAll) {
            OutlinedTextField(
                value = vm.zipName,
                onValueChange = { vm.zipName = it },
                label = { Text("ZIP file name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        OutlinedTextField(
            value = vm.newBranchName,
            onValueChange = { vm.newBranchName = it.replace(' ', '-') },
            label = { Text("Push to a new branch (optional)") },
            placeholder = { Text("e.g. add-screenshots") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (vm.newBranchName.isNotBlank()) {
            SwitchRow(
                title = "Open a pull request",
                subtitle = "Opens a pull request from the new branch into ${vm.branch}",
                checked = vm.openPr,
                onChange = { vm.openPr = it },
            )
        }
        OutlinedTextField(
            value = vm.commitMessage,
            onValueChange = { vm.commitMessage = it },
            label = { Text("Commit message") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = { vm.startPush() },
            enabled = vm.staged.isNotEmpty() && !vm.pushing && vm.commitMessage.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Icon(Icons.Filled.CloudUpload, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (vm.lastPushFailed) "Retry push to ${vm.newBranchName.ifBlank { vm.branch }}" else "Push ${vm.staged.size} item(s) to ${vm.newBranchName.ifBlank { vm.branch }}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (vm.pushing) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val total = vm.staged.sumOf { it.size }
                    val known = total > 0 && vm.staged.none { it.kind == com.krish.pushhub.data.StagedKind.FOLDER || (it.kind == com.krish.pushhub.data.StagedKind.ZIP && vm.extractZips) }
                    if (known) {
                        LinearProgressIndicator(progress = { (vm.pushBytes.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Text(vm.pushStatus, style = MaterialTheme.typography.bodyMedium)
                    if (vm.pushFiles > 0) {
                        Text(
                            "${vm.pushFiles} files · ${humanSize(vm.pushBytes)}" + (if (vm.pushSpeed > 0) " · ${humanSize(vm.pushSpeed)}/s" else ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { vm.cancelPush() }) { Text("Cancel") }
                }
            }
        }

        vm.lastPush?.let { res ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Pushed ${res.files} file(s)", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Commit ${res.commitSha.take(7)} on ${res.branch.ifBlank { vm.branch }}" + (res.prNumber?.let { " · PR #$it opened" } ?: ""),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (res.skipped.isNotEmpty()) {
                        Text("Skipped ${res.skipped.size}:", style = MaterialTheme.typography.labelLarge)
                        res.skipped.take(8).forEach {
                            Text("• $it", style = MaterialTheme.typography.bodySmall)
                        }
                        if (res.skipped.size > 8) {
                            Text("…and ${res.skipped.size - 8} more", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    FilledTonalButton(onClick = { vm.selectRepoTab(RepoTab.ACTIONS) }) { Text("View builds") }
                }
            }
        }

        Text(
            "Files over 30 MB are skipped. Everything lands in a single commit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Browse the repository's folders, create a new one, and choose where uploads go. */
@Composable
private fun FolderPickerDialog(vm: MainViewModel, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val repo = vm.currentRepo ?: return
    var path by remember { mutableStateOf(vm.targetDir.trim('/')) }
    var dirs by remember { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    var newFolder by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(path, reload) {
        dirs = null
        error = ""
        val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { vm.api.listDir(repo.owner, repo.name, path, vm.branch).filter { it.isDir }.map { it.name } }
        }
        res.onSuccess { dirs = it }.onFailure {
            // A folder that doesn't exist yet is fine: it will be created by the upload.
            dirs = emptyList()
            if (path.isNotEmpty() && (it.message ?: "").contains("Not Found", true)) error = "New folder, created when you push" else error = it.message.orEmpty()
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Upload into…") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "${vm.branch} / ${path.ifEmpty { "(repo root)" }}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (error.isNotEmpty()) Text(error, style = MaterialTheme.typography.bodySmall)
                if (path.isNotEmpty()) {
                    ListItem(
                        headlineContent = { Text("..  (up one level)") },
                        leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        modifier = Modifier.clickable { path = path.substringBeforeLast('/', "") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
                val list = dirs
                if (list == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 12.dp))
                } else {
                    list.forEach { name ->
                        ListItem(
                            headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
                            modifier = Modifier.clickable { path = if (path.isEmpty()) name else "$path/$name" },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                    if (list.isEmpty()) Text("No subfolders here.", style = MaterialTheme.typography.bodySmall)
                }
                if (newFolder) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New folder name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    Row {
                        TextButton(onClick = { newFolder = false; newName = "" }) { Text("Cancel") }
                        TextButton(
                            enabled = newName.isNotBlank(),
                            onClick = {
                                val full = if (path.isEmpty()) newName.trim() else "$path/${newName.trim()}"
                                vm.createRepoFolder(full) { reload++ ; path = full }
                                newFolder = false
                                newName = ""
                            },
                        ) { Text("Create now") }
                    }
                } else {
                    TextButton(onClick = { newFolder = true }) { Text("New folder here") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(path) }) { Text("Use this folder") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}


/** Every file that would be pushed, each with a checkbox. */
@Composable
private fun PreviewDialog(vm: MainViewModel, list: List<Pair<String, Long>>) {
    AlertDialog(
        onDismissRequest = { vm.closePreview() },
        title = { Text("${list.size - vm.unticked.count { u -> list.any { it.first == u } }} of ${list.size} files") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(list, key = { it.first }, contentType = { "f" }) { (path, size) ->
                    val on = path !in vm.unticked
                    Row(
                        Modifier.fillMaxWidth().clickable { if (on) vm.unticked.add(path) else vm.unticked.remove(path) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = { if (it) vm.unticked.remove(path) else vm.unticked.add(path) })
                        Column(Modifier.weight(1f)) {
                            Text(path, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(humanSize(size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.closePreview() }) { Text("Done") } },
        dismissButton = { TextButton(onClick = { vm.unticked.clear() }) { Text("Tick all") } },
    )
}
