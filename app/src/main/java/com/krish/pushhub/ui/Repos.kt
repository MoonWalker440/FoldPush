@file:OptIn(ExperimentalMaterial3Api::class)

package com.krish.pushhub.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route

private enum class RepoFilter(val label: String) { ALL("All"), PRIVATE("Private"), PUBLIC("Public"), FORKS("Forks") }

/** The Repos tab: your repositories, plus a reminder when files are waiting to be pushed. */
@Composable
fun ReposScreen(vm: MainViewModel) {
    var showCreate by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(RepoFilter.ALL) }
    val pins = vm.settings.pinned
    val shown = vm.repos
        .filter { it.fullName.contains(vm.repoQuery, ignoreCase = true) }
        .filter {
            when (filter) {
                RepoFilter.ALL -> true
                RepoFilter.PRIVATE -> it.isPrivate
                RepoFilter.PUBLIC -> !it.isPrivate
                RepoFilter.FORKS -> it.isFork
            }
        }
        .sortedByDescending { it.fullName in pins }

    TabScreen(
        title = "Repos",
        actions = {
            IconButton(onClick = { vm.loadRepos() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New repo") },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (vm.staged.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(
                        Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "${vm.staged.size} item(s) ready to push. Pick a repository.",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { vm.staged.clear() }) { Text("Clear") }
                    }
                }
            }

            OutlinedTextField(
                value = vm.repoQuery,
                onValueChange = { vm.repoQuery = it },
                placeholder = { Text("Search your repositories") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RepoFilter.values().forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                }
            }

            if (vm.reposLoading) LinearProgressIndicator(Modifier.fillMaxWidth())

            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(shown, key = { it.fullName }, contentType = { "repo" }) { repo ->
                    val pinned = repo.fullName in pins
                    Column(Modifier.animateItem()) {
                        RepoRow(
                            repo,
                            pinned = pinned,
                            onTogglePin = {
                                val n = if (pinned) pins - repo.fullName else pins + repo.fullName
                                vm.updateSettings(vm.settings.copy(pinned = n))
                            },
                        ) { vm.navigate(Route.Repo(repo.fullName)) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                if (shown.isEmpty() && !vm.reposLoading) {
                    item { EmptyHint("No repositories found.") }
                }
            }
        }
    }

    if (showCreate) {
        CreateRepoDialog(
            onDismiss = { showCreate = false },
            repos = vm.repos.map { it.fullName },
            vm = vm,
            onCreate = { name, desc, priv, gi, lic, tpl ->
                showCreate = false
                vm.createRepo(name, desc, priv, gi, lic, tpl)
            },
        )
    }
}

@Composable
private fun CreateRepoDialog(
    onDismiss: () -> Unit,
    repos: List<String>,
    vm: MainViewModel,
    onCreate: (String, String, Boolean, String, String, String) -> Unit,
) {
    var gitignore by remember { mutableStateOf("") }
    var license by remember { mutableStateOf("") }
    var template by remember { mutableStateOf("") }
    var gitignores by remember { mutableStateOf(emptyList<String>()) }
    var licenses by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    val api = vm.api
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            gitignores = runCatching { api.listGitignores() }.getOrNull().orEmpty()
            licenses = runCatching { api.listLicenses() }.getOrNull().orEmpty()
        }
    }
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var priv by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New repository") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Private", modifier = Modifier.weight(1f))
                    Switch(checked = priv, onCheckedChange = { priv = it })
                }
                if (template.isBlank()) {
                    PickField("Add .gitignore", gitignore, listOf("" to "None") + gitignores.map { it to it }) { gitignore = it }
                    PickField("Add license", license, listOf("" to "None") + licenses.map { it.first to it.second }) { license = it }
                }
                PickField("Template repository", template, listOf("" to "None") + repos.map { it to it }) { template = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name, desc, priv, gitignore, license, template) }, enabled = name.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PickField(label: String, value: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                "$label: " + (options.firstOrNull { it.first == value }?.second ?: "None"),
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (k, v) ->
                DropdownMenuItem(text = { Text(v) }, onClick = { open = false; onPick(k) })
            }
        }
    }
}

/** Repositories of any user, or the ones they starred. */
@Composable
fun UserReposScreen(vm: MainViewModel, route: Route.UserRepos) {
    val loader = rememberLoader(route.login, route.starred, cacheKey = "repos:${vm.user}:${route.login}:${route.starred}") {
        when {
            route.starred -> vm.api.listStarred(route.login)
            route.login.equals(vm.user, ignoreCase = true) -> vm.api.listRepos()
            else -> vm.api.listUserRepos(route.login)
        }
    }
    DetailScreen(
        title = if (route.starred) "Starred" else "Repositories",
        subtitle = route.login,
        onBack = { vm.back() },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) item { EmptyHint(if (route.starred) "No starred repositories." else "No repositories.") }
                    items(list, key = { it.fullName }, contentType = { "repo" }) { repo ->
                        Column(Modifier.animateItem()) {
                            RepoRow(repo) { vm.navigate(Route.Repo(repo.fullName)) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}
