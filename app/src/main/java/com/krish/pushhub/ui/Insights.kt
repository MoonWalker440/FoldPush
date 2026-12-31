package com.krish.pushhub.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.TrafficDay

private val LANGUAGE_COLORS = mapOf(
    "Kotlin" to 0xFFA97BFF, "Java" to 0xFFB07219, "Python" to 0xFF3572A5, "JavaScript" to 0xFFF1E05A,
    "TypeScript" to 0xFF3178C6, "HTML" to 0xFFE34C26, "CSS" to 0xFF563D7C, "Shell" to 0xFF89E051,
    "C" to 0xFF555555, "C++" to 0xFFF34B7D, "C#" to 0xFF178600, "Go" to 0xFF00ADD8, "Rust" to 0xFFDEA584,
    "Swift" to 0xFFF05138, "Dart" to 0xFF00B4AB, "Ruby" to 0xFF701516, "PHP" to 0xFF4F5D95,
    "Lua" to 0xFF000080, "Vue" to 0xFF41B883, "Jupyter Notebook" to 0xFFDA5B0B, "Dockerfile" to 0xFF384D54,
    "Batchfile" to 0xFFC1F12E, "Makefile" to 0xFF427819, "SCSS" to 0xFFC6538C,
)

/** The usual GitHub colour for a language, or a stable colour made from its name. */
fun languageColor(name: String): Color {
    LANGUAGE_COLORS[name]?.let { return Color(it) }
    val hue = (name.hashCode().toLong() and 0x7fffffff) % 360
    return Color.hsv(hue.toFloat(), 0.45f, 0.75f)
}

@Composable
fun InsightsScreen(vm: MainViewModel, route: Route.Insights) {
    val languages = rememberLoader(route.repo, "lang", cacheKey = "lang:${route.repo}") { vm.api.getLanguages(route.repo) }
    val people = rememberLoader(route.repo, "people", cacheKey = "contrib:list:${route.repo}") { vm.api.listContributors(route.repo) }
    val traffic = rememberLoader(route.repo, "traffic", cacheKey = null) { vm.api.getTraffic(route.repo) }
    var stars by remember { mutableStateOf(false) }

    DetailScreen(title = "Insights", subtitle = route.repo, onBack = { vm.back() }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Section("Languages") {
                LoadView(languages) { list ->
                    val total = list.sumOf { it.second }.coerceAtLeast(1L).toFloat()
                    if (list.isEmpty()) {
                        Text("No code detected.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Row(Modifier.fillMaxWidth().height(10.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(5.dp))) {
                            list.forEach { (name, bytes) ->
                                Box(Modifier.weight((bytes / total).coerceAtLeast(0.01f)).fillMaxSize().background(languageColor(name)))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        list.take(8).forEach { (name, bytes) ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                                Box(Modifier.size(10.dp).background(languageColor(name), CircleShape))
                                Spacer(Modifier.width(8.dp))
                                Text(name, Modifier.weight(1f))
                                Text("${"%.1f".format(bytes / total * 100)}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            Section("Traffic, last 14 days") {
                when (val s = traffic.state) {
                    is Ui.Loading -> Text("Loading…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    is Ui.Err -> Text(
                        "Traffic is only visible to people with push access. (${s.message})",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    is Ui.Ok -> {
                        Bars("Views", s.value.views)
                        Spacer(Modifier.height(12.dp))
                        Bars("Clones", s.value.clones)
                    }
                }
            }

            Section("Star history") {
                if (!stars) {
                    OutlinedButton(onClick = { stars = true }) { Text("Load star history") }
                } else {
                    val dates = rememberLoader(route.repo, "stars", cacheKey = "stars:${route.repo}") { vm.api.starDates(route.repo) }
                    LoadView(dates) { list -> StarChart(list) }
                }
            }

            Section("Contributors") {
                LoadView(people) { list ->
                    if (list.isEmpty()) Text("No contributors yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    list.forEach { c ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.navigate(Route.UserProfile(c.login)) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(c.avatar, 32.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(c.login, Modifier.weight(1f))
                            Text("${c.commits} commits", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        SectionLabel(title)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun Bars(label: String, days: List<TrafficDay>) {
    val shown = days.takeLast(14)
    val total = shown.sumOf { it.count }
    val uniques = shown.sumOf { it.uniques }
    val color = MaterialTheme.colorScheme.primary
    Text("$label: $total total, $uniques unique", style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(6.dp))
    if (shown.isEmpty()) {
        Text("No data yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        return
    }
    val peak = shown.maxOf { it.count }.coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        val slot = size.width / shown.size
        shown.forEachIndexed { i, d ->
            val h = size.height * d.count / peak
            drawRoundRect(
                color = color,
                topLeft = Offset(i * slot + slot * 0.15f, size.height - h),
                size = Size(slot * 0.7f, h.coerceAtLeast(2f)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f),
            )
        }
    }
}

@Composable
private fun StarChart(dates: List<String>) {
    if (dates.isEmpty()) {
        Text("No stars yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val color = MaterialTheme.colorScheme.primary
    val sorted = dates.sorted()
    // One point per star, so a busy week climbs steeply.
    Text("${sorted.size} stars since ${sorted.first()}", style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(6.dp))
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val path = Path()
        val n = sorted.size
        for (i in 0 until n) {
            val x = if (n == 1) 0f else size.width * i / (n - 1)
            val y = size.height - size.height * (i + 1) / n
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 4f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(sorted.first(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(sorted.last(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SecurityScreen(vm: MainViewModel, route: Route.Security) {
    val loader = rememberLoader(route.repo, cacheKey = null) { vm.api.listAlerts(route.repo) }
    DetailScreen(title = "Security alerts", subtitle = route.repo, onBack = { vm.back() }) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { list ->
                LazyColumn(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) {
                        item { EmptyHint("No open alerts. (Dependabot and secret scanning must be on for this repository to report any.)") }
                    }
                    items(list.size, key = { it }) { i ->
                        val a = list[i]
                        ListItem(
                            headlineContent = { Text(a.title.ifEmpty { "Alert" }, maxLines = 2) },
                            supportingContent = { Text(timeAgo(a.createdAt) + " ago") },
                            overlineContent = { Text(a.kind + if (a.severity.isNotEmpty()) " · " + a.severity else "") },
                            trailingContent = {
                                if (a.severity == "critical" || a.severity == "high") {
                                    AssistChip(onClick = {}, label = { Text(a.severity) })
                                }
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}
