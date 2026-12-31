package com.krish.pushhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import java.time.LocalDate

private enum class Kind(val label: String) {
    REPOS("Repositories"),
    CODE("Code"),
    ISSUES("Issues"),
    PULLS("Pull requests"),
    PEOPLE("People"),
}

private val periods = listOf("Today" to 1L, "This week" to 7L, "This month" to 30L)
private val languages = listOf("Any", "Kotlin", "Java", "Python", "JavaScript", "TypeScript", "Go", "Rust", "C++")

@Composable
fun ExploreScreen(vm: MainViewModel) {
    var input by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(Kind.REPOS) }

    TabScreen(title = "Explore") { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    if (it.isBlank()) submitted = ""
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("Search GitHub") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (input.isNotEmpty()) {
                        IconButton(onClick = { input = ""; submitted = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submitted = input.trim() }),
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Kind.values().forEach { k ->
                    FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) })
                }
            }
            if (submitted.isBlank()) {
                Trending(vm)
            } else {
                Results(vm, submitted, kind)
            }
        }
    }
}

@Composable
private fun Trending(vm: MainViewModel) {
    var period by remember { mutableStateOf(1) }
    var language by remember { mutableStateOf(0) }
    val days = periods[period].second
    val lang = languages[language]
    val loader = rememberLoader(days, lang, cacheKey = "trending:$days:$lang") {
        val since = LocalDate.now().minusDays(days)
        val langPart = if (lang == "Any") "" else " language:\"$lang\""
        vm.api.searchRepos("created:>$since$langPart", "stars")
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ListItem(
                headlineContent = { Text("Your starred repositories") },
                leadingContent = { Icon(Icons.Filled.Star, contentDescription = null) },
                modifier = Modifier.clickable { vm.user?.let { vm.navigate(Route.UserRepos(it, starred = true)) } },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SectionLabel("Trending", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                periods.forEachIndexed { i, p ->
                    FilterChip(selected = period == i, onClick = { period = i }, label = { Text(p.first) })
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                languages.forEachIndexed { i, l ->
                    FilterChip(selected = language == i, onClick = { language = i }, label = { Text(l) })
                }
            }
        }
        when (val s = loader.state) {
            is Ui.Loading -> item { EmptyHint("Loading…") }
            is Ui.Err -> item { EmptyHint(s.message) }
            is Ui.Ok -> {
                if (s.value.isEmpty()) item { EmptyHint("Nothing trending for this filter.") }
                items(s.value, key = { it.fullName }) { repo ->
                    RepoRow(repo) { vm.navigate(Route.Repo(repo.fullName)) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun Results(vm: MainViewModel, query: String, kind: Kind) {
    when (kind) {
        Kind.REPOS -> {
            val loader = rememberLoader(query, kind, cacheKey = "s:repo:$query") { vm.api.searchRepos(query) }
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) item { EmptyHint("No repositories found.") }
                    items(list, key = { it.fullName }) { repo ->
                        RepoRow(repo) { vm.navigate(Route.Repo(repo.fullName)) }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        Kind.CODE -> {
            // GitHub code search refuses queries without a scope, so default to the user's own code.
            val scoped = if (query.contains(':')) query else "$query user:${vm.user}"
            val loader = rememberLoader(scoped, kind, cacheKey = "s:code:$scoped") { vm.api.searchCode(scoped) }
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        if (!query.contains(':')) {
                            Text(
                                "Searching your own repositories. Add repo:owner/name or org:name to look elsewhere.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp, 8.dp),
                            )
                        }
                    }
                    if (list.isEmpty()) item { EmptyHint("No code found.") }
                    items(list, key = { it.repo + it.path }) { hit ->
                        ListItem(
                            headlineContent = { Text(hit.name) },
                            supportingContent = {
                                Text(hit.repo + " · " + hit.path, fontFamily = FontFamily.Monospace, maxLines = 2)
                            },
                            modifier = Modifier.clickable { vm.navigate(Route.Repo(hit.repo)) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        Kind.ISSUES, Kind.PULLS -> {
            val isPr = kind == Kind.PULLS
            val q = "$query is:${if (isPr) "pr" else "issue"}"
            val loader = rememberLoader(q, cacheKey = "s:item:$q") { vm.api.searchItems(q) }
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) item { EmptyHint("Nothing found.") }
                    items(list, key = { it.repo + "#" + it.number }) { item ->
                        WorkItemRow(item, showRepo = true) {
                            vm.navigate(Route.Item(item.repo, item.number, item.isPr))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        Kind.PEOPLE -> {
            val loader = rememberLoader(query, kind, cacheKey = "s:user:$query") { vm.api.searchUsers(query) }
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) item { EmptyHint("No people found.") }
                    items(list, key = { it.login }) { u ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.navigate(Route.UserProfile(u.login)) }.padding(16.dp, 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(u.avatar, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(u.login, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    u.type,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}
