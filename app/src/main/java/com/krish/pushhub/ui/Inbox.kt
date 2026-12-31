@file:OptIn(ExperimentalMaterial3Api::class)

package com.krish.pushhub.ui

import com.krish.pushhub.data.isOlderThan
import com.krish.pushhub.data.parseCiTitle
import com.krish.pushhub.data.CiOutcome
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.RepoTab
import com.krish.pushhub.Route
import com.krish.pushhub.data.Notification

private val NEEDS_YOU = setOf(
    "review_requested", "assign", "mention", "team_mention", "approval_requested", "security_alert",
)

private fun reasonLabel(reason: String): String = when (reason) {
    "assign" -> "Assigned to you"
    "review_requested" -> "Review requested"
    "mention" -> "You were mentioned"
    "team_mention" -> "Your team was mentioned"
    "author" -> "You created this"
    "comment" -> "New comment"
    "subscribed" -> "You're watching"
    "state_change" -> "State changed"
    "ci_activity" -> "CI activity"
    "security_alert" -> "Security alert"
    "approval_requested" -> "Approval needed"
    "manual" -> "You subscribed"
    else -> reason.replace('_', ' ')
}

@Composable
fun InboxScreen(vm: MainViewModel) {
    var showAll by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    val loader = rememberLoader(vm.user, showAll, cacheKey = "inbox:${vm.user}:$showAll") {
        vm.api.listNotifications(showAll)
    }
    val visible = loader.value?.filter { it.id !in hidden }

    // Keep the tab badge in step with what is on screen.
    LaunchedEffect(visible, showAll) {
        if (!showAll && visible != null) vm.updateUnread(visible.count { it.unread })
    }

    fun open(n: Notification) {
        if (n.unread) {
            loader.update { list -> list.map { if (it.id == n.id) it.copy(unread = false) else it } }
            vm.background({ vm.api.markThreadRead(n.id) })
        }
        val number = n.number
        when {
            number != null -> vm.navigate(Route.Item(n.repo, number, n.type == "PullRequest"))
            n.type == "CheckSuite" -> vm.navigate(Route.Repo(n.repo, RepoTab.ACTIONS))
            else -> vm.navigate(Route.Repo(n.repo))
        }
    }

    fun done(n: Notification) {
        hidden = hidden + n.id
        vm.undoable("Marked done", onUndo = { hidden = hidden - n.id }, commit = { vm.api.markThreadDone(n.id) })
    }

    fun read(n: Notification) {
        if (showAll) {
            loader.update { list -> list.map { if (it.id == n.id) it.copy(unread = false) else it } }
            vm.background({ vm.api.markThreadRead(n.id) })
        } else {
            hidden = hidden + n.id
            vm.undoable("Marked read", onUndo = { hidden = hidden - n.id }, commit = { vm.api.markThreadRead(n.id) })
        }
    }

    TabScreen(
        title = "Inbox",
        actions = {
            IconButton(onClick = {
                vm.background({ vm.api.markAllRead() }) {
                    vm.updateUnread(0)
                    vm.toast("Everything marked as read")
                    loader.load(silent = true)
                }
            }) { Icon(Icons.Filled.DoneAll, contentDescription = "Mark all as read") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = !showAll, onClick = { showAll = false }, label = { Text("Unread") })
                FilterChip(selected = showAll, onClick = { showAll = true }, label = { Text("All") })
            }
            Refreshable(loader, Modifier.weight(1f)) {
                LoadView(loader) { all ->
                    val ignoreDays = vm.settings.ignoreOlderDays
                    val list = all.filter { it.id !in hidden && !it.isOlderThan(ignoreDays) }
                    val needs = list.filter { it.reason in NEEDS_YOU && it.unread }
                    val rest = list.filter { it !in needs }
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        if (list.isEmpty()) {
                            item { EmptyHint(if (showAll) "No notifications." else "You're all caught up.") }
                        }
                        if (needs.isNotEmpty()) {
                            item { SectionLabel("Needs you") }
                            items(needs, key = { it.id }, contentType = { "n" }) { n -> Box(Modifier.animateItem()) { NotificationRow(n, { open(n) }, { done(n) }, { read(n) }) } }
                        }
                        if (rest.isNotEmpty()) {
                            if (needs.isNotEmpty()) item { SectionLabel("Everything else") }
                            items(rest, key = { it.id }, contentType = { "n" }) { n -> Box(Modifier.animateItem()) { NotificationRow(n, { open(n) }, { done(n) }, { read(n) }) } }
                        }
                    }
                }
            }
        }
    }
}

private fun typeIcon(type: String): ImageVector? = when (type) {
    "Issue" -> GhIcons.IssueOpen
    "PullRequest" -> GhIcons.PullRequest
    "CheckSuite" -> Icons.Filled.PlayArrow
    else -> Icons.Filled.Notifications
}

@Composable
private fun NotificationRow(n: Notification, onOpen: () -> Unit, onDone: () -> Unit, onRead: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    onDone()
                    true
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    onRead()
                    true
                }
                else -> false
            }
        },
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (toRight) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (toRight) "Read" else "Done", style = MaterialTheme.typography.labelLarge)
                }
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .tap(onClick = onOpen)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val ci = if (n.type == "CheckSuite") parseCiTitle(n.title) else null
            val sc = LocalStateColors.current
            if (ci != null) {
                val (ic, col) = when (ci.outcome) {
                    CiOutcome.SUCCESS -> Icons.Filled.CheckCircle to sc.open
                    CiOutcome.FAILED -> Icons.Filled.Cancel to sc.closed
                    else -> Icons.Filled.Remove to sc.neutral
                }
                Icon(ic, contentDescription = ci.outcome.name, modifier = Modifier.size(24.dp), tint = col)
            } else {
                val icon = typeIcon(n.type)
                if (icon != null) {
                    Icon(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp),
                        tint = if (n.unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    if (ci != null && ci.workflow.isNotBlank()) "${ci.workflow}${if (ci.branch.isNotBlank()) " · ${ci.branch}" else ""}: ${ci.outcome.name.lowercase()}" else n.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (n.unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${n.repo}${n.number?.let { " #$it" } ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${reasonLabel(n.reason)} · ${timeAgo(n.updatedAt)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (n.reason in NEEDS_YOU) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (n.unread) {
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .size(8.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            }
        }
    }
}
