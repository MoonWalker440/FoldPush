package com.krish.pushhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.Gist
import com.krish.pushhub.data.GistFile

@Composable
fun GistListScreen(vm: MainViewModel) {
    val loader = rememberLoader(cacheKey = "gists:${vm.user}") { vm.api.listGists(null) }
    DetailScreen(
        title = "Gists",
        onBack = { vm.back() },
        floatingActionButton = {
            FloatingActionButton(onClick = { vm.navigate(Route.NewGist) }) {
                Icon(Icons.Filled.Add, contentDescription = "New gist")
            }
        },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) item { EmptyHint("No gists yet.") }
                    items(list, key = { it.id }) { g ->
                        val title = g.description.ifBlank { g.files.firstOrNull()?.name ?: g.id }
                        ListItem(
                            headlineContent = { Text(title, maxLines = 2) },
                            supportingContent = {
                                Text(
                                    (if (g.isPublic) "Public" else "Secret") + " · " +
                                        "${g.files.size} file${if (g.files.size == 1) "" else "s"} · " + timeAgo(g.updatedAt),
                                )
                            },
                            modifier = Modifier.clickable { vm.navigate(Route.GistView(g.id)) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun GistViewScreen(vm: MainViewModel, route: Route.GistView) {
    val loader = rememberLoader(route.id, cacheKey = null) { vm.api.getGist(route.id) }
    var editing by remember { mutableStateOf<GistFile?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val gist = loader.value

    DetailScreen(
        title = gist?.let { it.description.ifBlank { it.files.firstOrNull()?.name ?: "Gist" } } ?: "Gist",
        subtitle = gist?.let { (if (it.isPublic) "Public" else "Secret") + " · " + it.owner },
        onBack = { vm.back() },
        actions = {
            if (gist != null && gist.owner.equals(vm.user, ignoreCase = true)) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete gist")
                }
            }
        },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { g ->
                val mine = g.owner.equals(vm.user, ignoreCase = true)
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(g.files, key = { it.name }) { f ->
                        Card(
                            Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(f.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                if (mine) {
                                    IconButton(onClick = { editing = f }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit ${f.name}")
                                    }
                                }
                            }
                            SelectionContainer {
                                Text(
                                    f.content,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { f ->
        var text by remember(f.name) { mutableStateOf(f.content) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(f.name) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 400.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = f.name
                    val body = text
                    editing = null
                    vm.background({ vm.api.updateGistFile(route.id, name, body) }, done = {
                        vm.toast("Gist updated")
                        loader.load(silent = true)
                    })
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this gist?") },
            text = { Text("This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.background({ vm.api.deleteGist(route.id) }, done = {
                        LoaderCache.clear()
                        vm.toast("Gist deleted")
                        vm.back()
                    })
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun NewGistScreen(vm: MainViewModel) {
    var description by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("snippet.txt") }
    var content by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    DetailScreen(
        title = "New gist",
        onBack = { vm.back() },
        actions = {
            TextButton(
                enabled = !busy && fileName.isNotBlank() && content.isNotBlank(),
                onClick = {
                    busy = true
                    vm.background({ vm.api.createGist(description.trim(), isPublic, fileName.trim(), content) }, done = { g ->
                        LoaderCache.clear()
                        vm.replaceTop(Route.GistView(g.id))
                    })
                },
            ) { Text(if (busy) "Creating…" else "Create") }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = description, onValueChange = { description = it },
                label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedTextField(
                value = fileName, onValueChange = { fileName = it },
                label = { Text("File name") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedTextField(
                value = content, onValueChange = { content = it },
                label = { Text("Content") },
                modifier = Modifier.fillMaxWidth().weight(1f),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (isPublic) "Public gist" else "Secret gist", Modifier.weight(1f))
                Switch(checked = isPublic, onCheckedChange = { isPublic = it })
            }
        }
    }
}
