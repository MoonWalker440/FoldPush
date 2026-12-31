package com.krish.pushhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.PeopleKind
import com.krish.pushhub.Route

/** Who starred or watches a repository, or the forks of it. Shows the first page (up to 60 people, 40 forks). */
@Composable
fun RepoPeopleScreen(vm: MainViewModel, route: Route.RepoPeople) {
    DetailScreen(title = route.kind.title, subtitle = route.repo, onBack = { vm.back() }) { pad ->
        if (route.kind == PeopleKind.FORKS) {
            val loader = rememberLoader(route.repo, cacheKey = "forks:${route.repo}") { vm.api.listForks(route.repo) }
            Refreshable(loader, Modifier.padding(pad)) {
                LoadView(loader) { list ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (list.isEmpty()) item { EmptyHint("Nobody has forked this repository yet.") }
                        items(list, key = { it.fullName }) { repo ->
                            RepoRow(repo) { vm.navigate(Route.Repo(repo.fullName)) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        } else {
            val stars = route.kind == PeopleKind.STARGAZERS
            val loader = rememberLoader(route.repo, route.kind, cacheKey = "people:${route.repo}:${route.kind}") {
                if (stars) vm.api.listStargazers(route.repo) else vm.api.listWatchers(route.repo)
            }
            Refreshable(loader, Modifier.padding(pad)) {
                LoadView(loader) { list ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (list.isEmpty()) item { EmptyHint(if (stars) "No stars yet." else "No watchers.") }
                        items(list, key = { it.login }) { u ->
                            Row(
                                Modifier.fillMaxWidth().clickable { vm.navigate(Route.UserProfile(u.login)) }.padding(16.dp, 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Avatar(u.avatar, 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(u.login, style = MaterialTheme.typography.titleSmall)
                                    if (u.type.isNotEmpty() && u.type != "User") {
                                        Text(
                                            u.type,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

/** Followers or following of any user, including yourself. */
@Composable
fun FollowsScreen(vm: MainViewModel, route: Route.Follows) {
    val title = if (route.followers) "Followers" else "Following"
    val loader = rememberLoader(route.login, route.followers, cacheKey = "follows:${route.login}:${route.followers}") {
        vm.api.listFollows(route.login, route.followers)
    }
    DetailScreen(title = title, subtitle = route.login, onBack = { vm.back() }) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) item { EmptyHint(if (route.followers) "No followers yet." else "Not following anyone.") }
                    items(list, key = { it.login }, contentType = { "user" }) { u ->
                        Row(
                            Modifier.animateItem().fillMaxWidth().tap { vm.navigate(Route.UserProfile(u.login)) }.padding(16.dp, 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(u.avatar, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(u.login, style = MaterialTheme.typography.titleMedium)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}
