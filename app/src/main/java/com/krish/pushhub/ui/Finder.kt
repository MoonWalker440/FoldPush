package com.krish.pushhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.Entry

/** Find a file by name, or search the code of one repository. */
@Composable
fun FindInRepoScreen(vm: MainViewModel, route: Route.FindInRepo) {
    var input by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var byName by remember { mutableStateOf(true) }

    fun openPath(path: String) {
        vm.back()
        vm.openFile(Entry(path.substringAfterLast('/'), path, false, 0))
    }

    DetailScreen(title = "Find in repository", subtitle = "${route.repo} · ${route.branch}", onBack = { vm.back() }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text(if (byName) "Part of a file name or path" else "Text to look for in the code") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submitted = input.trim() }),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = byName, onClick = { byName = true }, label = { Text("File names") })
                FilterChip(selected = !byName, onClick = { byName = false }, label = { Text("Code") })
            }
            if (byName) {
                val tree = rememberLoader(route.repo, route.branch, cacheKey = "tree:${route.repo}:${route.branch}") {
                    vm.api.listTreePaths(route.repo, route.branch)
                }
                LoadView(tree) { paths ->
                    val tokens = input.lowercase().split(' ').filter { it.isNotBlank() }
                    val matches = remember(paths, input) {
                        if (tokens.isEmpty()) emptyList()
                        else paths.filter { p -> val l = p.lowercase(); tokens.all { it in l } }.take(100)
                    }
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (tokens.isEmpty()) item { EmptyHint("${paths.size} files on this branch. Start typing to filter.") }
                        else if (matches.isEmpty()) item { EmptyHint("No file matches.") }
                        items(matches, key = { it }, contentType = { "path" }) { path ->
                            ListItem(
                                headlineContent = { Text(path.substringAfterLast('/')) },
                                supportingContent = {
                                    if (path.contains('/')) Text(path.substringBeforeLast('/'), fontFamily = FontFamily.Monospace)
                                },
                                modifier = Modifier.clickable { openPath(path) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            } else if (submitted.isBlank()) {
                EmptyHint("Type something and press search. Code search covers the default branch.")
            } else {
                val hits = rememberLoader(route.repo, submitted, cacheKey = "rs:${route.repo}:$submitted") {
                    vm.api.searchCode("$submitted repo:${route.repo}")
                }
                LoadView(hits) { list ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (list.isEmpty()) item { EmptyHint("No code found.") }
                        items(list, key = { it.path }, contentType = { "hit" }) { hit ->
                            ListItem(
                                headlineContent = { Text(hit.name) },
                                supportingContent = { Text(hit.path, fontFamily = FontFamily.Monospace) },
                                modifier = Modifier.clickable { openPath(hit.path) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}
