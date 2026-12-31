@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.krish.pushhub.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.RepoTab
import com.krish.pushhub.Route
import com.krish.pushhub.data.Comment
import com.krish.pushhub.data.ItemState
import com.krish.pushhub.data.PullInfo
import com.krish.pushhub.data.Repo
import com.krish.pushhub.data.Review
import com.krish.pushhub.data.WorkItem

// ---- lists --------------------------------------------------------------------

/** Issues or pull requests matching [baseQuery] (GitHub search syntax), with an Open / Closed switch. */
@Composable
fun WorkList(
    vm: MainViewModel,
    baseQuery: String,
    isPr: Boolean,
    showRepo: Boolean,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(true) }
    val kind = if (isPr) "pr" else "issue"
    val query = "$baseQuery is:$kind is:${if (open) "open" else "closed"} archived:false"
    val loader = rememberLoader(query, cacheKey = "work:${vm.user}:$query") { vm.api.searchItems(query) }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = open, onClick = { open = true }, label = { Text("Open") })
            FilterChip(selected = !open, onClick = { open = false }, label = { Text("Closed") })
        }
        Refreshable(loader, Modifier.weight(1f)) {
            LoadView(loader) { list ->
                LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    if (list.isEmpty()) item { EmptyHint("Nothing here.") }
                    items(list, key = { "${it.repo}#${it.number}" }, contentType = { "item" }) { item ->
                        Column(Modifier.animateItem()) {
                            WorkItemRow(item, showRepo) { vm.navigate(Route.Item(item.repo, item.number, item.isPr)) }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

private class Scope(val label: String, val query: String, val prOnly: Boolean = false)

private val SCOPES = listOf(
    Scope("Assigned", "assignee:@me"),
    Scope("Created", "author:@me"),
    Scope("Mentioned", "mentions:@me"),
    Scope("Review requested", "review-requested:@me", prOnly = true),
    Scope("Involved", "involves:@me"),
)

/** The Work tab: everything on GitHub that involves you. */
@Composable
fun WorkScreen(vm: MainViewModel) {
    var isPr by remember { mutableStateOf(false) }
    var scopeIndex by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf(false) }

    val scopes = SCOPES.filter { isPr || !it.prOnly }
    val scope = scopes[scopeIndex.coerceIn(0, scopes.lastIndex)]

    TabScreen(
        title = "Work",
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { picking = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New issue") },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = !isPr, onClick = { isPr = false }, label = { Text("Issues") })
                FilterChip(selected = isPr, onClick = { isPr = true }, label = { Text("Pull requests") })
            }
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                scopes.forEachIndexed { index, s ->
                    AssistChip(
                        onClick = { scopeIndex = index },
                        label = {
                            Text(
                                s.label,
                                fontWeight = if (s === scope) FontWeight.Bold else FontWeight.Normal,
                                color = if (s === scope) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        },
                    )
                }
            }
            WorkList(vm, scope.query, isPr, showRepo = true, modifier = Modifier.weight(1f))
        }
    }

    if (picking) {
        RepoPickerDialog(
            vm = vm,
            title = "New issue in…",
            onPick = {
                picking = false
                vm.navigate(Route.NewIssue(it.fullName))
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
fun RepoPickerDialog(vm: MainViewModel, title: String, onPick: (Repo) -> Unit, onDismiss: () -> Unit) {
    var filter by remember { mutableStateOf("") }
    val shown = vm.repos.filter { it.fullName.contains(filter, ignoreCase = true) }.take(50)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Filter repositories") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.fullName }) { r ->
                        Text(
                            r.fullName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(r) }
                                .padding(vertical = 12.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- detail --------------------------------------------------------------------

private fun reviewLabel(state: String): String = when (state) {
    "APPROVED" -> "approved these changes"
    "CHANGES_REQUESTED" -> "requested changes"
    "COMMENTED" -> "reviewed"
    "DISMISSED" -> "review dismissed"
    else -> state.lowercase()
}

@Composable
fun ItemScreen(vm: MainViewModel, route: Route.Item) {
    val loader = rememberLoader(route.repo, route.number, cacheKey = "item:${vm.user}:${route.repo}#${route.number}") {
        vm.api.getItemDetail(route.repo, route.number)
    }
    val openLink = rememberLinkOpener(vm)
    val uriHandler = LocalUriHandler.current
    var menu by remember { mutableStateOf(false) }
    val draftKey = "${route.repo}#${route.number}"
    var comment by remember { mutableStateOf(vm.draft(draftKey)) }
    var sending by remember { mutableStateOf(false) }
    var mergeDialog by remember { mutableStateOf(false) }
    var reviewDialog by remember { mutableStateOf(false) }
    var reviewersDialog by remember { mutableStateOf(false) }
    var checks by remember { mutableStateOf(emptyList<com.krish.pushhub.data.CheckRun>()) }
    val headSha = loader.value?.pull?.headSha.orEmpty()
    androidx.compose.runtime.LaunchedEffect(headSha) {
        if (headSha.isNotBlank()) {
            checks = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { vm.api.listCheckRuns(route.repo, headSha) }.getOrDefault(emptyList())
            }
        }
    }

    val detail = loader.value
    val item = detail?.item
    val isOpen = item != null && (item.state == ItemState.OPEN || item.state == ItemState.DRAFT)

    fun setOpen(open: Boolean) {
        val current = loader.value ?: return
        val before = current.item.state
        val after = if (open) ItemState.OPEN else ItemState.CLOSED
        loader.update { it.copy(item = it.item.copy(state = after)) }
        vm.undoable(
            message = if (open) "Reopened" else "Closed",
            onUndo = { loader.update { it.copy(item = it.item.copy(state = before)) } },
            onDone = { loader.load(silent = true) },
            commit = { vm.api.setItemState(route.repo, route.number, open) },
        )
    }

    DetailScreen(
        title = "#${route.number}",
        subtitle = route.repo,
        onBack = { vm.back() },
        actions = {
            if (item != null) {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Open on GitHub") },
                            onClick = {
                                menu = false
                                uriHandler.openUri(item.htmlUrl)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Open repository") },
                            onClick = {
                                menu = false
                                vm.navigate(Route.Repo(route.repo))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (isOpen) "Close ${if (item.isPr) "pull request" else "issue"}" else "Reopen") },
                            enabled = item.state != ItemState.MERGED,
                            onClick = {
                                menu = false
                                setOpen(!isOpen)
                            },
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (item != null) {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = comment,
                            onValueChange = { comment = it; vm.saveDraft(draftKey, it) },
                            placeholder = { Text("Add a comment") },
                            maxLines = 5,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                val text = comment.trim()
                                sending = true
                                vm.background({ vm.api.addComment(route.repo, route.number, text) }) {
                                    comment = ""
                                    vm.saveDraft(draftKey, "")
                                    sending = false
                                    loader.load(silent = true)
                                }
                            },
                            enabled = comment.isNotBlank() && !sending,
                        ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send") }
                    }
                }
            }
        },
    ) { pad ->
        Refreshable(loader, Modifier.padding(pad)) {
            LoadView(loader) { d ->
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item { ItemHeader(d.item) }
                    d.pull?.let { p ->
                        item {
                            PullCard(
                                p = p,
                                item = d.item,
                                onFiles = { vm.navigate(Route.PrFiles(route.repo, route.number)) },
                                onMerge = { mergeDialog = true },
                                onReview = { reviewDialog = true },
                                checks = checks,
                                onUpdateBranch = {
                                    vm.background({ vm.api.updatePullBranch(route.repo, route.number) }) {
                                        vm.toast("Branch update requested")
                                        loader.load(silent = true)
                                    }
                                },
                                onReady = {
                                    vm.background({ vm.api.markReadyForReview(p.nodeId) }) {
                                        vm.toast("Marked ready for review")
                                        loader.load(silent = true)
                                    }
                                },
                                onReviewers = { reviewersDialog = true },
                            )
                        }
                    }
                    item {
                        CommentCard(
                            author = d.item.author,
                            avatar = d.item.avatar,
                            time = d.item.createdAt,
                            association = "Author",
                            body = d.item.body.ifBlank { "_No description provided._" },
                            repo = route.repo,
                            onLink = openLink,
                            onAuthor = { vm.navigate(Route.UserProfile(d.item.author)) },
                        )
                    }
                    items(d.reviews.filter { it.state != "COMMENTED" || it.body.isNotBlank() }, key = { "r${it.id}" }) { r ->
                        ReviewCard(r, route.repo, openLink) { vm.navigate(Route.UserProfile(r.author)) }
                    }
                    items(d.comments, key = { "c${it.id}" }) { c ->
                        CommentCard(
                            author = c.author,
                            avatar = c.avatar,
                            time = c.createdAt,
                            association = when (c.association) {
                                "OWNER" -> "Owner"
                                "MEMBER" -> "Member"
                                "COLLABORATOR" -> "Collaborator"
                                else -> ""
                            },
                            body = c.body,
                            repo = route.repo,
                            onLink = openLink,
                            onAuthor = { vm.navigate(Route.UserProfile(c.author)) },
                            reactions = c.reactions,
                            onReact = { content ->
                                vm.background({ vm.api.addReaction(route.repo, c.id, content) }) {
                                    loader.load(silent = true)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (mergeDialog) {
        val pr = loader.value?.pull
        MergeDialog(
            canDeleteBranch = pr != null && pr.headRepo == route.repo && pr.headRef != pr.baseRef,
            onDismiss = { mergeDialog = false },
            onMerge = { method, deleteBranch ->
                mergeDialog = false
                vm.background({
                    vm.api.mergePull(route.repo, route.number, method)
                    if (deleteBranch && pr != null) runCatching { vm.api.deleteBranch(route.repo, pr.headRef) }
                }) {
                    vm.toast("Pull request merged")
                    loader.load(silent = true)
                }
            },
        )
    }
    if (reviewersDialog) {
        var names by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reviewersDialog = false },
            title = { Text("Request reviewers") },
            text = {
                OutlinedTextField(
                    value = names,
                    onValueChange = { names = it },
                    label = { Text("GitHub usernames, comma separated") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val list = names.split(',', ' ').map { it.trim().removePrefix("@") }.filter { it.isNotEmpty() }
                    reviewersDialog = false
                    if (list.isNotEmpty()) vm.background({ vm.api.requestReviewers(route.repo, route.number, list) }) {
                        vm.toast("Review requested")
                        loader.load(silent = true)
                    }
                }) { Text("Request") }
            },
            dismissButton = { TextButton(onClick = { reviewersDialog = false }) { Text("Cancel") } },
        )
    }
    if (reviewDialog) {
        ReviewDialog(
            onDismiss = { reviewDialog = false },
            onSubmit = { event, body ->
                reviewDialog = false
                vm.background({ vm.api.submitReview(route.repo, route.number, event, body) }) {
                    vm.toast("Review submitted")
                    loader.load(silent = true)
                }
            },
        )
    }
}

@Composable
private fun ItemHeader(item: WorkItem) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatePill(item)
            Text(
                "${item.author} opened ${timeAgo(item.createdAt)} ago",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (item.labels.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item.labels.forEach { LabelChip(it) }
            }
        }
        if (item.assignees.isNotEmpty()) {
            Text(
                "Assigned to ${item.assignees.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PullCard(
    p: PullInfo,
    item: WorkItem,
    onFiles: () -> Unit,
    onMerge: () -> Unit,
    onReview: () -> Unit,
    checks: List<com.krish.pushhub.data.CheckRun> = emptyList(),
    onUpdateBranch: () -> Unit = {},
    onReady: () -> Unit = {},
    onReviewers: () -> Unit = {},
) {
    val colors = LocalStateColors.current
    val active = item.state == ItemState.OPEN || item.state == ItemState.DRAFT
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(GhIcons.Branch, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    "${p.headRef}  →  ${p.baseRef}",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("+${p.additions}", color = colors.open, style = MaterialTheme.typography.labelLarge)
                Text("−${p.deletions}", color = colors.closed, style = MaterialTheme.typography.labelLarge)
                Text(
                    "${p.changedFiles} files · ${p.commits} commits",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (active) {
                val status = when {
                    p.draft -> "This pull request is a draft."
                    p.mergeable == false -> "Conflicts must be resolved before merging."
                    p.mergeable == true -> "No conflicts. Ready to merge."
                    else -> "GitHub is still checking whether this can merge."
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (checks.isNotEmpty()) {
                val bad = checks.count { it.conclusion in setOf("failure", "timed_out", "cancelled", "action_required") }
                val running = checks.count { it.status != "completed" }
                Text(
                    when {
                        bad > 0 -> "$bad of ${checks.size} checks failed"
                        running > 0 -> "$running of ${checks.size} checks running"
                        else -> "All ${checks.size} checks passed"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (bad > 0) colors.closed else if (running > 0) MaterialTheme.colorScheme.onSurfaceVariant else colors.open,
                )
                checks.take(8).forEach { c ->
                    val ok = c.conclusion == "success" || c.conclusion == "skipped" || c.conclusion == "neutral"
                    val pending = c.status != "completed"
                    Text(
                        (if (pending) "◌ " else if (ok) "✓ " else "✗ ") + c.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (pending) MaterialTheme.colorScheme.onSurfaceVariant else if (ok) colors.open else colors.closed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onFiles) { Text("Files changed") }
                if (active) {
                    if (p.draft && p.nodeId.isNotBlank()) FilledTonalButton(onClick = onReady) { Text("Ready for review") }
                    if (p.mergeableState == "behind") FilledTonalButton(onClick = onUpdateBranch) { Text("Update branch") }
                    OutlinedButton(onClick = onReviewers) { Text("Reviewers") }
                    OutlinedButton(onClick = onReview) { Text("Review") }
                    if (!p.draft && p.mergeable != false) Button(onClick = onMerge) { Text("Merge") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommentCard(
    author: String,
    avatar: String,
    time: String,
    association: String,
    body: String,
    repo: String,
    onLink: (String) -> Unit,
    onAuthor: () -> Unit,
    reactions: Map<String, Int> = emptyMap(),
    onReact: ((String) -> Unit)? = null,
) {
    var picker by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.clickable(onClick = onAuthor),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Avatar(avatar, 28.dp)
                Column(Modifier.weight(1f)) {
                    Text(author, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        timeAgo(time) + " ago",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (association.isNotEmpty()) {
                    Text(association, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Markdown(body, repo = repo, breaks = true, onLink = onLink)
            if (reactions.isNotEmpty() || onReact != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    reactions.forEach { (k, n) ->
                        Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.tap { onReact?.invoke(k) },
                        ) {
                            Text("${reactionEmoji(k)} $n", Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (onReact != null) {
                        Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.tap { picker = !picker },
                        ) {
                            Text(if (picker) "✕" else "☺ +", Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (picker && onReact != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        REACTION_KEYS.forEach { k ->
                            Text(
                                reactionEmoji(k),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.tap { picker = false; onReact(k) }.padding(6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val REACTION_KEYS = listOf("+1", "-1", "laugh", "hooray", "confused", "heart", "rocket", "eyes")

private fun reactionEmoji(k: String) = when (k) {
    "+1" -> "👍"
    "-1" -> "👎"
    "laugh" -> "😄"
    "hooray" -> "🎉"
    "confused" -> "😕"
    "heart" -> "❤️"
    "rocket" -> "🚀"
    "eyes" -> "👀"
    else -> k
}

@Composable
private fun ReviewCard(r: Review, repo: String, onLink: (String) -> Unit, onAuthor: () -> Unit) {
    val colors = LocalStateColors.current
    val tint = when (r.state) {
        "APPROVED" -> colors.open
        "CHANGES_REQUESTED" -> colors.closed
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.clickable(onClick = onAuthor),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Avatar(r.avatar, 28.dp)
                Text(
                    "${r.author} ${reviewLabel(r.state)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = tint,
                    modifier = Modifier.weight(1f),
                )
                Text(timeAgo(r.submittedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (r.body.isNotBlank()) Markdown(r.body, repo = repo, breaks = true, onLink = onLink)
        }
    }
}

@Composable
private fun MergeDialog(canDeleteBranch: Boolean, onDismiss: () -> Unit, onMerge: (String, Boolean) -> Unit) {
    var method by remember { mutableStateOf("merge") }
    var deleteBranch by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge pull request") },
        text = {
            Column {
                listOf(
                    "merge" to "Create a merge commit",
                    "squash" to "Squash and merge",
                    "rebase" to "Rebase and merge",
                ).forEach { (value, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { method = value },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = method == value, onClick = { method = value })
                        Text(label)
                    }
                }
                if (canDeleteBranch) {
                    Row(
                        Modifier.fillMaxWidth().clickable { deleteBranch = !deleteBranch },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(checked = deleteBranch, onCheckedChange = { deleteBranch = it })
                        Text("Delete branch after merge")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onMerge(method, deleteBranch) }) { Text("Merge") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ReviewDialog(onDismiss: () -> Unit, onSubmit: (String, String) -> Unit) {
    var event by remember { mutableStateOf("COMMENT") }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit review") },
        text = {
            Column {
                listOf(
                    "COMMENT" to "Comment",
                    "APPROVE" to "Approve",
                    "REQUEST_CHANGES" to "Request changes",
                ).forEach { (value, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { event = value },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = event == value, onClick = { event = value })
                        Text(label)
                    }
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Review comment") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(event, body) },
                enabled = event == "APPROVE" || body.isNotBlank(),
            ) { Text("Submit") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- new issue -------------------------------------------------------------------

private class IssueMeta(
    val templates: List<Pair<String, String>>,
    val labels: List<String>,
    val assignees: List<String>,
    val milestones: List<Pair<Int, String>>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewIssueScreen(vm: MainViewModel, route: Route.NewIssue) {
    val key = "new:${route.repo}"
    var title by remember { mutableStateOf(vm.draft("$key:title")) }
    var body by remember { mutableStateOf(vm.draft("$key:body")) }
    val chosenLabels = remember { mutableStateListOf<String>() }
    val chosenAssignees = remember { mutableStateListOf<String>() }
    var milestone by remember { mutableStateOf<Int?>(null) }
    val meta = rememberLoader(route.repo) {
        fun <T> safe(block: () -> List<T>): List<T> = try { block() } catch (e: Exception) { emptyList() }
        IssueMeta(
            safe { vm.api.listIssueTemplates(route.repo, "HEAD") },
            safe { vm.api.listLabels(route.repo) },
            safe { vm.api.listAssignees(route.repo) },
            safe { vm.api.listMilestones(route.repo) },
        )
    }
    DetailScreen(
        title = "New issue",
        subtitle = route.repo,
        onBack = { vm.back() },
        actions = {
            TextButton(
                onClick = {
                    if (title.isBlank()) return@TextButton
                    vm.background({
                        vm.api.createIssueFull(route.repo, title.trim(), body, chosenLabels.toList(), chosenAssignees.toList(), milestone)
                    }) { n ->
                        vm.saveDraft("$key:title", "")
                        vm.saveDraft("$key:body", "")
                        vm.replaceTop(Route.Item(route.repo, n, false))
                    }
                },
                enabled = title.isNotBlank(),
            ) { Text("Create") }
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val m = (meta.state as? Ui.Ok)?.value
            if (m != null && m.templates.isNotEmpty()) {
                Text("Template", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    m.templates.forEach { (name, text) ->
                        FilterChip(
                            selected = false,
                            onClick = { body = text; vm.saveDraft("$key:body", text) },
                            label = { Text(name) },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; vm.saveDraft("$key:title", it) },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it; vm.saveDraft("$key:body", it) },
                label = { Text("Description (Markdown)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp),
            )
            if (m != null && m.labels.isNotEmpty()) {
                Text("Labels", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    m.labels.forEach { l ->
                        FilterChip(
                            selected = l in chosenLabels,
                            onClick = { if (!chosenLabels.remove(l)) chosenLabels.add(l) },
                            label = { Text(l) },
                        )
                    }
                }
            }
            if (m != null && m.assignees.isNotEmpty()) {
                Text("Assignees", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    m.assignees.forEach { a ->
                        FilterChip(
                            selected = a in chosenAssignees,
                            onClick = { if (!chosenAssignees.remove(a)) chosenAssignees.add(a) },
                            label = { Text(a) },
                        )
                    }
                }
            }
            if (m != null && m.milestones.isNotEmpty()) {
                Text("Milestone", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    m.milestones.forEach { (n, t) ->
                        FilterChip(
                            selected = milestone == n,
                            onClick = { milestone = if (milestone == n) null else n },
                            label = { Text(t) },
                        )
                    }
                }
            }
        }
    }
}
