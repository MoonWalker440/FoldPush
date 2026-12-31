package com.krish.pushhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.CommitItem

@Composable
fun CommitScreen(vm: MainViewModel, route: Route.CommitView) {
    val loader = rememberLoader(route.repo, route.sha, cacheKey = "commit:${vm.user}:${route.repo}:${route.sha}") {
        vm.api.getCommit(route.repo, route.sha)
    }
    val colors = LocalStateColors.current
    var open by remember(loader.value) {
        val files = loader.value?.files.orEmpty()
        mutableStateOf(if (files.size <= 3) files.map { it.filename }.toSet() else emptySet())
    }
    DetailScreen(title = route.sha.take(7), subtitle = route.repo, onBack = { vm.back() }) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { c ->
                DiffList(
                    files = c.files,
                    open = open,
                    header = {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(c.message, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${c.author} · ${timeAgo(c.date)} ago",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(c.sha.take(10), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelLarge)
                                Text("+${c.additions}", color = colors.open, style = MaterialTheme.typography.labelLarge)
                                Text("−${c.deletions}", color = colors.closed, style = MaterialTheme.typography.labelLarge)
                                Text("${c.files.size} files", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    },
                ) { name -> open = if (name in open) open - name else open + name }
            }
        }
    }
}

@Composable
fun CompareScreen(vm: MainViewModel, route: Route.CompareView) {
    val loader = rememberLoader(route.repo, route.base, route.head, cacheKey = "compare:${vm.user}:${route.repo}:${route.base}:${route.head}") {
        vm.api.compare(route.repo, route.base, route.head)
    }
    var open by remember(loader.value) {
        val files = loader.value?.files.orEmpty()
        mutableStateOf(if (files.size <= 3) files.map { it.filename }.toSet() else emptySet())
    }
    DetailScreen(title = "Compare", subtitle = "${route.base} … ${route.head}", onBack = { vm.back() }) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { c ->
                DiffList(
                    files = c.files,
                    open = open,
                    header = {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                when (c.status) {
                                    "identical" -> "These branches are identical."
                                    "ahead" -> "${route.head} is ${c.ahead} commit(s) ahead of ${route.base}."
                                    "behind" -> "${route.head} is ${c.behind} commit(s) behind ${route.base}."
                                    else -> "${route.head} is ${c.ahead} ahead and ${c.behind} behind ${route.base}."
                                },
                                style = MaterialTheme.typography.titleSmall,
                            )
                            c.commits.takeLast(30).reversed().forEach { commit ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { vm.navigate(Route.CommitView(route.repo, commit.sha)) }
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(commit.sha.take(7), fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                                    Text(commit.message.lineSequence().first(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    },
                ) { name -> open = if (name in open) open - name else open + name }
            }
        }
    }
}

@Composable
fun FileHistoryScreen(vm: MainViewModel, route: Route.FileHistory) {
    val loader = rememberLoader(route.repo, route.path, route.branch, cacheKey = null) {
        vm.api.listFileHistory(route.repo, route.path, route.branch)
    }
    var restore by remember { mutableStateOf<CommitItem?>(null) }

    DetailScreen(title = "History", subtitle = route.path, onBack = { vm.back() }) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) item { EmptyHint("No history found for this file.") }
                    items(list, key = { it.sha }, contentType = { "commit" }) { c ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { vm.navigate(Route.CommitView(route.repo, c.sha)) }
                                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(c.message.lineSequence().first(), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(
                                    "${c.sha.take(7)} · ${c.author} · ${timeAgo(c.date)} ago",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { restore = c }) { Text("Restore") }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    restore?.let { c ->
        AlertDialog(
            onDismissRequest = { restore = null },
            title = { Text("Restore this version?") },
            text = { Text("The file on ${route.branch} will be replaced by its content at ${c.sha.take(7)}, as a new commit. History is kept.") },
            confirmButton = {
                TextButton(onClick = {
                    restore = null
                    val owner = route.repo.substringBefore('/')
                    val name = route.repo.substringAfter('/')
                    vm.background({
                        val old = vm.api.getFile(owner, name, route.path, c.sha)
                        val text = old.text ?: throw IllegalStateException("That version is binary or too large to restore here")
                        val current = vm.api.getFile(owner, name, route.path, route.branch)
                        vm.api.putFile(owner, name, route.path, route.branch, "Restore ${route.path.substringAfterLast('/')} from ${c.sha.take(7)}", text.toByteArray(), current.sha)
                    }, done = {
                        vm.toast("Restored")
                        loader.load(silent = true)
                    })
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restore = null }) { Text("Cancel") } },
        )
    }
}
