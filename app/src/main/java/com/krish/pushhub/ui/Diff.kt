@file:OptIn(ExperimentalMaterial3Api::class)

package com.krish.pushhub.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.sp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.PrFile

private fun statusLetter(status: String): String = when (status) {
    "added" -> "A"
    "removed" -> "D"
    "renamed" -> "R"
    else -> "M"
}

@Composable
fun PrFilesScreen(vm: MainViewModel, route: Route.PrFiles) {
    val loader = rememberLoader(route.repo, route.number, cacheKey = "files:${vm.user}:${route.repo}#${route.number}") {
        vm.api.listPrFiles(route.repo, route.number)
    }
    var open by remember(loader.value) {
        val files = loader.value.orEmpty()
        mutableStateOf(if (files.size <= 3) files.map { it.filename }.toSet() else emptySet())
    }

    DetailScreen(
        title = "Files changed",
        subtitle = "${route.repo} #${route.number}",
        onBack = { vm.back() },
        actions = {
            val files = loader.value.orEmpty()
            if (files.size > 3) {
                TextButton(onClick = {
                    open = if (open.size == files.size) emptySet() else files.map { it.filename }.toSet()
                }) { Text(if (open.size == files.size) "Collapse all" else "Expand all") }
            }
        },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { files ->
                DiffList(files, open) { name -> open = if (name in open) open - name else open + name }
            }
        }
    }
}

/** Changed files with collapsible, colour-coded diffs. Shared by pull requests, commits and compare. */
@Composable
fun DiffList(
    files: List<PrFile>,
    open: Set<String>,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    onToggle: (String) -> Unit,
) {
    val colors = LocalStateColors.current
    val lines = remember(files) { files.associate { it.filename to it.patch.split('\n') } }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (header != null) item(key = "header") { header() }
        if (files.isEmpty()) item { EmptyHint("No changed files.") }
        files.forEach { f ->
            item(key = "h:${f.filename}") {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(f.filename) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            statusLetter(f.status),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = when (f.status) {
                                "added" -> colors.open
                                "removed" -> colors.closed
                                else -> MaterialTheme.colorScheme.primary
                            },
                        )
                        Text(
                            f.filename,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text("+${f.additions}", color = colors.open, style = MaterialTheme.typography.labelMedium)
                        Text("−${f.deletions}", color = colors.closed, style = MaterialTheme.typography.labelMedium)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (f.filename in open) {
                if (f.patch.isEmpty()) {
                    item(key = "e:${f.filename}") {
                        Text(
                            "No text diff available (binary file or too large).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    val rows = lines[f.filename].orEmpty()
                    items(rows.size, key = { "l:${f.filename}:$it" }) { idx ->
                        val line = rows[idx]
                        val bg = when {
                            line.startsWith("+") -> colors.open.copy(alpha = 0.16f)
                            line.startsWith("-") -> colors.closed.copy(alpha = 0.16f)
                            line.startsWith("@@") -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            else -> MaterialTheme.colorScheme.surface
                        }
                        Text(
                            line.ifEmpty { " " },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg)
                                .padding(horizontal = 8.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}
