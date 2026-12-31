package com.krish.pushhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.BlameRange

@Composable
fun BookmarksScreen(vm: MainViewModel) {
    DetailScreen(title = "Bookmarks", onBack = { vm.back() }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (vm.bookmarks.isEmpty()) item { EmptyHint("No bookmarks yet. Tap the star while viewing a file.") }
            items(vm.bookmarks.toList(), key = { it.repo + "|" + it.path }) { b ->
                ListItem(
                    headlineContent = { Text(b.path.substringAfterLast('/'), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("${b.repo} · ${b.path}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingContent = {
                        IconButton(onClick = { vm.toggleBookmark(b.repo, b.branch, b.path) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove bookmark")
                        }
                    },
                    modifier = Modifier.clickable { vm.openBookmark(b) },
                )
            }
        }
    }
}

private class BlameData(val lines: List<String>, val ranges: List<BlameRange>)

@Composable
fun BlameScreen(vm: MainViewModel, route: Route.Blame) {
    val loader = rememberLoader(route.repo, route.branch, route.path) {
        val owner = route.repo.substringBefore('/')
        val name = route.repo.substringAfter('/')
        val text = vm.api.getFile(owner, name, route.path, route.branch).text.orEmpty()
        BlameData(text.split('\n'), vm.api.blame(route.repo, route.branch, route.path))
    }
    DetailScreen(
        title = "Blame · ${route.path.substringAfterLast('/')}",
        subtitle = "${route.repo} · ${route.branch}",
        onBack = { vm.back() },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { d ->
                LazyColumn(Modifier.fillMaxSize()) {
                    if (d.ranges.isEmpty()) item { EmptyHint("No blame information for this file.") }
                    items(d.ranges, key = { it.start }) { r ->
                        Column(Modifier.fillMaxWidth()) {
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(
                                    "${r.author} · ${r.oid.take(7)} · ${r.message.lineSequence().firstOrNull().orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { if (r.oid.isNotBlank()) vm.navigate(Route.CommitView(route.repo, r.oid)) }
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }
                            val from = (r.start - 1).coerceAtLeast(0)
                            val to = r.end.coerceAtMost(d.lines.size)
                            for (i in from until to) {
                                Text(
                                    "${i + 1}  ${d.lines[i]}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
