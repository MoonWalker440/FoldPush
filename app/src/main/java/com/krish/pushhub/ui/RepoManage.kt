package com.krish.pushhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.Repo
import com.krish.pushhub.data.Tag
import com.krish.pushhub.data.Variable

// ---- branches and tags -----------------------------------------------------------------

private data class BranchData(val branches: List<String>, val default: String, val tags: List<Tag>)

@Composable
fun BranchesScreen(vm: MainViewModel, route: Route.Branches) {
    val owner = route.repo.substringBefore('/')
    val name = route.repo.substringAfter('/')
    val loader = rememberLoader(route.repo, cacheKey = null) {
        BranchData(vm.api.listBranches(owner, name), vm.api.getRepo(route.repo).defaultBranch, vm.api.listTags(route.repo))
    }
    var rename by remember { mutableStateOf<String?>(null) }
    var delete by remember { mutableStateOf<String?>(null) }
    var newTag by remember { mutableStateOf(false) }
    var deleteTag by remember { mutableStateOf<String?>(null) }

    fun changed(message: String) {
        vm.toast(message)
        LoaderCache.clear()
        loader.load(silent = true)
        if (vm.currentRepo?.fullName.equals(route.repo, ignoreCase = true)) vm.reloadBranches()
    }

    DetailScreen(
        title = "Branches and tags",
        subtitle = route.repo,
        onBack = { vm.back() },
        floatingActionButton = {
            FloatingActionButton(onClick = { newTag = true }) { Icon(Icons.Filled.Add, contentDescription = "New tag") }
        },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { data ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                    item { SectionLabel("Branches", Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp)) }
                    items(data.branches.size, key = { "b:" + data.branches[it] }) { i ->
                        val b = data.branches[i]
                        var menu by remember { mutableStateOf(false) }
                        ListItem(
                            headlineContent = { Text(b, fontFamily = FontFamily.Monospace) },
                            leadingContent = { Icon(GhIcons.Branch, contentDescription = null) },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (b == data.default) AssistChip(onClick = {}, label = { Text("default") })
                                    Box {
                                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Branch actions") }
                                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                            if (b != data.default) {
                                                DropdownMenuItem(text = { Text("Compare with ${data.default}") }, onClick = {
                                                    menu = false
                                                    vm.navigate(Route.CompareView(route.repo, data.default, b))
                                                })
                                                DropdownMenuItem(text = { Text("Make default") }, onClick = {
                                                    menu = false
                                                    vm.background({ vm.api.updateRepo(route.repo, defaultBranch = b) }) { changed("$b is now the default branch") }
                                                })
                                            }
                                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; rename = b })
                                            if (b != data.default) {
                                                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; delete = b })
                                            }
                                        }
                                    }
                                }
                            },
                        )
                    }
                    item { SectionLabel("Tags", Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp)) }
                    if (data.tags.isEmpty()) item { EmptyHint("No tags. Tap + to tag the tip of a branch.") }
                    items(data.tags.size, key = { "t:" + data.tags[it].name }) { i ->
                        val t = data.tags[i]
                        ListItem(
                            headlineContent = { Text(t.name, fontFamily = FontFamily.Monospace) },
                            supportingContent = { Text(t.sha.take(7), fontFamily = FontFamily.Monospace) },
                            trailingContent = { TextButton(onClick = { deleteTag = t.name }) { Text("Delete") } },
                            modifier = Modifier.clickable { vm.navigate(Route.CommitView(route.repo, t.sha)) },
                        )
                    }
                }
                rename?.let { old ->
                    var text by remember(old) { mutableStateOf(old) }
                    AlertDialog(
                        onDismissRequest = { rename = null },
                        title = { Text("Rename $old") },
                        text = { OutlinedTextField(text, { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
                        confirmButton = {
                            TextButton(enabled = text.isNotBlank() && text != old, onClick = {
                                rename = null
                                vm.background({ vm.api.renameBranch(route.repo, old, text.trim()) }) { changed("Renamed to ${text.trim()}") }
                            }) { Text("Rename") }
                        },
                        dismissButton = { TextButton(onClick = { rename = null }) { Text("Cancel") } },
                    )
                }
                delete?.let { b ->
                    AlertDialog(
                        onDismissRequest = { delete = null },
                        title = { Text("Delete branch $b?") },
                        text = { Text("Commits that are only on this branch become hard to find.") },
                        confirmButton = {
                            TextButton(onClick = {
                                delete = null
                                vm.background({ vm.api.deleteBranch(route.repo, b) }) { changed("Deleted $b") }
                            }) { Text("Delete") }
                        },
                        dismissButton = { TextButton(onClick = { delete = null }) { Text("Cancel") } },
                    )
                }
                deleteTag?.let { t ->
                    AlertDialog(
                        onDismissRequest = { deleteTag = null },
                        title = { Text("Delete tag $t?") },
                        confirmButton = {
                            TextButton(onClick = {
                                deleteTag = null
                                vm.background({ vm.api.deleteTag(route.repo, t) }) { changed("Deleted $t") }
                            }) { Text("Delete") }
                        },
                        dismissButton = { TextButton(onClick = { deleteTag = null }) { Text("Cancel") } },
                    )
                }
                if (newTag) {
                    var tagName by remember { mutableStateOf("") }
                    var from by remember { mutableStateOf(data.default) }
                    AlertDialog(
                        onDismissRequest = { newTag = false },
                        title = { Text("New tag") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(tagName, { tagName = it }, label = { Text("Tag name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(from, { from = it }, label = { Text("On the tip of branch") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            }
                        },
                        confirmButton = {
                            TextButton(enabled = tagName.isNotBlank() && from.isNotBlank(), onClick = {
                                newTag = false
                                vm.background({
                                    val sha = vm.api.branchSha(route.repo, from.trim())
                                    vm.api.createTag(route.repo, tagName.trim(), sha)
                                }) { changed("Tagged ${tagName.trim()}") }
                            }) { Text("Create") }
                        },
                        dismissButton = { TextButton(onClick = { newTag = false }) { Text("Cancel") } },
                    )
                }
            }
        }
    }
}

// ---- repository settings -----------------------------------------------------------------

private data class SettingsData(val repo: Repo, val topics: List<String>)

@Composable
fun RepoSettingsScreen(vm: MainViewModel, route: Route.RepoSettings) {
    val loader = rememberLoader(route.repo, cacheKey = null) { SettingsData(vm.api.getRepo(route.repo), vm.api.getTopics(route.repo)) }
    DetailScreen(title = "Repository settings", subtitle = route.repo, onBack = { vm.back() }) { pad ->
        Box(Modifier.padding(pad)) {
            LoadView(loader) { data -> SettingsForm(vm, route, data) }
        }
    }
}

@Composable
private fun SettingsForm(vm: MainViewModel, route: Route.RepoSettings, data: SettingsData) {
    var description by remember { mutableStateOf(data.repo.description) }
    var topics by remember { mutableStateOf(data.topics.joinToString(" ")) }
    var priv by remember { mutableStateOf(data.repo.isPrivate) }
    var archived by remember { mutableStateOf(data.repo.archived) }
    var confirmDelete by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        OutlinedTextField(description, { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            topics, { topics = it },
            label = { Text("Topics (separated by spaces)") },
            supportingText = { Text("Lowercase letters, numbers and hyphens") },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Private")
                Text("Only you and people you add can see it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(priv, { priv = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Archived")
                Text("Read-only: no pushes, issues or comments", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(archived, { archived = it })
        }
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val names = topics.lowercase().split(' ', ',').map { it.trim().replace(Regex("[^a-z0-9-]"), "") }.filter { it.isNotEmpty() }.distinct()
                vm.background({
                    vm.api.updateRepo(route.repo, description = description.trim(), isPrivate = priv, archived = archived)
                    vm.api.setTopics(route.repo, names)
                }) {
                    LoaderCache.clear()
                    vm.loadRepos()
                    vm.toast("Settings saved")
                }
            },
        ) { Text("Save changes") }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("Danger zone", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
        Button(
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            onClick = { confirmDelete = true },
        ) { Text("Delete this repository") }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDelete) {
        val shortName = route.repo.substringAfter('/')
        AlertDialog(
            onDismissRequest = { confirmDelete = false; typed = "" },
            title = { Text("Delete ${route.repo}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This permanently deletes the repository, its issues and its history. Type $shortName to confirm. Your token needs the delete_repo scope.")
                    OutlinedTextField(typed, { typed = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = typed == shortName, onClick = {
                    confirmDelete = false
                    vm.background({ vm.api.deleteRepo(route.repo) }) {
                        LoaderCache.clear()
                        vm.loadRepos()
                        vm.toast("Deleted ${route.repo}")
                        // Close settings and the repository underneath it.
                        vm.back()
                        vm.back()
                    }
                }) { Text("Delete forever") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false; typed = "" }) { Text("Cancel") } },
        )
    }
}

// ---- Actions variables -----------------------------------------------------------------------

@Composable
fun VariablesScreen(vm: MainViewModel, route: Route.Variables) {
    val loader = rememberLoader(route.repo, cacheKey = null) { vm.api.listVariables(route.repo) }
    var editing by remember { mutableStateOf<Variable?>(null) }
    var adding by remember { mutableStateOf(false) }

    DetailScreen(
        title = "Actions variables",
        subtitle = route.repo,
        onBack = { vm.back() },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, contentDescription = "Add variable") }
        },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                    item {
                        Text(
                            "Variables are plain text visible to workflows as vars.NAME. Secrets can't be edited from the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    if (list.isEmpty()) item { EmptyHint("No variables yet.") }
                    items(list.size, key = { list[it].name }) { i ->
                        val v = list[i]
                        ListItem(
                            headlineContent = { Text(v.name, fontFamily = FontFamily.Monospace) },
                            supportingContent = { Text(v.value, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.clickable { editing = v },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    if (adding || editing != null) {
        val existing = editing
        var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
        var value by remember(existing) { mutableStateOf(existing?.value.orEmpty()) }
        val close = { adding = false; editing = null }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(if (existing == null) "New variable" else "Edit ${existing.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        name, { name = it.uppercase().replace(' ', '_') },
                        label = { Text("Name") }, singleLine = true, enabled = existing == null, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(value, { value = it }, label = { Text("Value") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    close()
                    vm.background({ vm.api.saveVariable(route.repo, name.trim(), value, isNew = existing == null) }) {
                        vm.toast("Saved $name")
                        loader.load(silent = true)
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (existing != null) {
                        TextButton(onClick = {
                            close()
                            vm.background({ vm.api.deleteVariable(route.repo, existing.name) }) {
                                vm.toast("Deleted ${existing.name}")
                                loader.load(silent = true)
                            }
                        }) { Text("Delete") }
                    }
                    TextButton(onClick = close) { Text("Cancel") }
                }
            },
        )
    }
}
