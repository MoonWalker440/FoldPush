@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.krish.pushhub.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import android.content.Intent
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.data.ItemState
import com.krish.pushhub.data.Label
import com.krish.pushhub.data.Repo
import com.krish.pushhub.data.WorkItem
import com.krish.pushhub.parseGitHubLink
import java.util.Locale

// ---- formatting ---------------------------------------------------------------

fun humanSize(bytes: Long): String {
    if (bytes < 0) return ""
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun shortDate(iso: String): String = iso.take(10)

/** "5m", "3h", "2d", or the date for anything older than a month. */
fun timeAgo(iso: String): String {
    if (iso.isEmpty()) return ""
    return try {
        val t = java.time.Instant.parse(iso).toEpochMilli()
        val s = (System.currentTimeMillis() - t) / 1000
        when {
            s < 60 -> "now"
            s < 3600 -> "${s / 60}m"
            s < 86400 -> "${s / 3600}h"
            s < 86400L * 30 -> "${s / 86400}d"
            else -> iso.take(10)
        }
    } catch (e: Exception) {
        iso.take(10)
    }
}

fun compactCount(n: Int): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
    n >= 1000 -> String.format(Locale.US, "%.1fk", n / 1000.0)
    else -> n.toString()
}

fun parseHex(hex: String, fallback: Color = Color.Gray): Color = try {
    Color(android.graphics.Color.parseColor("#" + hex.removePrefix("#")))
} catch (e: Exception) {
    fallback
}

// ---- scaffolds ----------------------------------------------------------------

/** Set by the shell when the drawer layout is on, so tab screens can show a menu button. */
val LocalOpenDrawer = staticCompositionLocalOf<(() -> Unit)?> { null }

/** A tab root: large title that collapses as you scroll. */
@Composable
fun TabScreen(
    title: String,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val openDrawer = LocalOpenDrawer.current
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (openDrawer != null) {
                        IconButton(onClick = openDrawer) { Icon(Icons.Filled.Menu, contentDescription = "Menu") }
                    }
                },
                actions = actions,
                scrollBehavior = scroll,
                colors = largeAppBarColors(),
            )
        },
        floatingActionButton = floatingActionButton,
        content = content,
    )
}

/** A screen above the tabs: compact top bar with a back arrow. */
@Composable
fun DetailScreen(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = actions,
                scrollBehavior = scroll,
                colors = appBarColors(),
            )
        },
        floatingActionButton = floatingActionButton,
        bottomBar = bottomBar,
        content = content,
    )
}

// ---- small pieces ----------------------------------------------------------------

@Composable
fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
fun Avatar(url: String, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    if (url.isEmpty()) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = modifier.size(size),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(size / 2),
                )
            }
        }
    } else {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape),
        )
    }
}

@Composable
fun LabelChip(label: Label) {
    val c = parseHex(label.color)
    Surface(shape = CircleShape, color = c.copy(alpha = 0.22f)) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = c, modifier = Modifier.size(8.dp)) {}
            Spacer(Modifier.width(5.dp))
            Text(label.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun StatePill(item: WorkItem) {
    val colors = LocalStateColors.current
    val color = if (!item.isPr && item.state == ItemState.CLOSED) colors.merged else colors.of(item.state)
    val text = when (item.state) {
        ItemState.OPEN -> "Open"
        ItemState.MERGED -> "Merged"
        ItemState.CLOSED -> "Closed"
        ItemState.DRAFT -> "Draft"
        ItemState.NOT_PLANNED -> "Not planned"
    }
    Surface(shape = CircleShape, color = color) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = if (color.luminance() > 0.5f) Color.Black else Color.White,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** One issue or pull request in a list. */
@Composable
fun WorkItemRow(item: WorkItem, showRepo: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tap(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (LocalCompact.current) 6.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ItemStateIcon(item, modifier = Modifier.padding(top = 2.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val where = if (showRepo) "${item.repo} #${item.number}" else "#${item.number}"
            Text(
                "$where · ${item.author} · ${timeAgo(item.updatedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.labels.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item.labels.take(4).forEach { LabelChip(it) }
                }
            }
        }
        if (item.comments > 0) {
            Text(
                "💬 ${item.comments}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One repository in a list. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RepoRow(repo: Repo, showOwner: Boolean = true, pinned: Boolean = false, onTogglePin: (() -> Unit)? = null, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val url = repo.htmlUrl.ifEmpty { "https://github.com/${repo.fullName}" }
    Box {
    Column(
        Modifier
            .fillMaxWidth()
            .tap(
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menu = true
                },
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = if (LocalCompact.current) 6.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (showOwner) repo.fullName else repo.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (pinned) {
                Spacer(Modifier.width(8.dp))
                Text("📌", style = MaterialTheme.typography.labelSmall)
            }
            if (repo.isPrivate) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = "Private",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (repo.description.isNotEmpty()) {
            Text(
                repo.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    compactCount(repo.stars),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (repo.language.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(10.dp).background(languageColor(repo.language), androidx.compose.foundation.shape.CircleShape),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(repo.language, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (repo.pushedAt.isNotEmpty()) {
                Text(
                    "Updated ${timeAgo(repo.pushedAt)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (onTogglePin != null) {
                DropdownMenuItem(
                    text = { Text(if (pinned) "Unpin" else "Pin to top") },
                    onClick = { menu = false; onTogglePin() },
                )
            }
            DropdownMenuItem(
                text = { Text("Copy link") },
                onClick = {
                    menu = false
                    clipboard.setText(AnnotatedString(url))
                },
            )
            DropdownMenuItem(
                text = { Text("Share") },
                onClick = {
                    menu = false
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
                    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
            )
            DropdownMenuItem(
                text = { Text("Open on GitHub") },
                onClick = {
                    menu = false
                    uriHandler.openUri(url)
                },
            )
        }
    }
}

/** Dialog that asks for a commit message and returns it on confirm. */
@Composable
fun CommitDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var msg by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = msg,
                onValueChange = { msg = it },
                label = { Text("Commit message") },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(msg.ifBlank { initial }) }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Opens a link: github.com links that the app understands open in-app, everything else goes to the browser.
 */
@Composable
fun rememberLinkOpener(vm: MainViewModel): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    return remember(vm, uriHandler) {
        { url: String ->
            val route = parseGitHubLink(url)
            if (route != null) {
                vm.navigate(route)
            } else {
                try {
                    uriHandler.openUri(url)
                } catch (e: Exception) {
                    vm.toast("Can't open that link")
                }
            }
        }
    }
}
