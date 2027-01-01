@file:OptIn(ExperimentalMaterial3Api::class)

package com.krish.pushhub.ui

import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.ContentCopy
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.roundToInt
import com.krish.pushhub.PeopleKind
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
import android.net.Uri
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.RepoTab
import com.krish.pushhub.Route
import com.krish.pushhub.data.Repo

/** A repository opened from anywhere in the app. Loads the repo, then shows the file editor or the tabbed repo view. */
@Composable
fun RepoRoute(vm: MainViewModel, route: Route.Repo, isTop: Boolean) {
    var applied by remember { mutableStateOf(false) }

    // Only the screen on top may switch the active repository, otherwise stacked repo screens would fight over it.
    LaunchedEffect(route, isTop, vm.currentRepo?.fullName) {
        if (isTop) {
            vm.ensureRepo(route.fullName, if (applied) null else route.initialTab)
            applied = true
        }
    }

    val repo = vm.currentRepo
    if (repo == null || !repo.fullName.equals(route.fullName, ignoreCase = true)) {
        DetailScreen(title = route.fullName.substringAfter('/'), subtitle = route.fullName.substringBefore('/'), onBack = { vm.back() }) { pad ->
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                val err = vm.repoError
                if (err != null) ErrorHint(err) { vm.ensureRepo(route.fullName, null) } else CircularProgressIndicator()
            }
        }
        return
    }
    if (vm.file != null) {
        FileScreen(vm, repo, isTop)
    } else {
        RepoScreen(vm, repo)
    }
}

@Composable
private fun RepoScreen(vm: MainViewModel, repo: Repo) {
    var menu by remember { mutableStateOf(false) }
    var branchMenu by remember { mutableStateOf(false) }
    var newBranch by remember { mutableStateOf(false) }
    var newPull by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val canPush = repo.canPush ?: repo.owner.equals(vm.user, ignoreCase = true)
    val tabs = RepoTab.values().filter { canPush || it != RepoTab.UPLOAD }
    LaunchedEffect(canPush, vm.repoTab) {
        if (!canPush && vm.repoTab == RepoTab.UPLOAD) vm.selectRepoTab(RepoTab.CODE)
    }

    DetailScreen(
        title = repo.name,
        subtitle = repo.owner,
        onBack = { vm.back() },
        actions = {
            if (vm.repoTab == RepoTab.CODE && canPush) {
                IconButton(onClick = { vm.startNewFile() }) {
                    Icon(Icons.Filled.Add, contentDescription = "New file")
                }
            }
            IconButton(onClick = { vm.toggleStar() }) {
                Icon(
                    if (vm.starred == true) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = "Star",
                    tint = if (vm.starred == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Open on GitHub") },
                        onClick = {
                            menu = false
                            uriHandler.openUri(repo.htmlUrl.ifEmpty { "https://github.com/${repo.fullName}" })
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("New issue") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.NewIssue(repo.fullName))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("New pull request") },
                        onClick = {
                            menu = false
                            newPull = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Fork") },
                        onClick = {
                            menu = false
                            vm.forkRepo()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Stargazers") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.RepoPeople(repo.fullName, PeopleKind.STARGAZERS))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Watchers") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.RepoPeople(repo.fullName, PeopleKind.WATCHERS))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Forks") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.RepoPeople(repo.fullName, PeopleKind.FORKS))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (vm.zipDownloading) "Downloading ZIP…" else "Download as ZIP") },
                        enabled = !vm.zipDownloading,
                        onClick = {
                            menu = false
                            vm.downloadRepoZip()
                        },
                    )
                    if (!canPush) {
                        DropdownMenuItem(text = { Text("Fork this repository") }, onClick = { menu = false; vm.forkCurrentRepo() })
                    }
                    if (repo.isFork) {
                        DropdownMenuItem(text = { Text("Sync fork with upstream") }, onClick = { menu = false; vm.syncFork() })
                    }
                    DropdownMenuItem(
                        text = { Text("Bookmarks") },
                        onClick = { menu = false; vm.navigate(Route.Bookmarks) },
                    )
                    DropdownMenuItem(
                        text = { Text("Releases") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.Releases(repo.fullName))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Insights") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.Insights(repo.fullName))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Security alerts") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.Security(repo.fullName))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Branches and tags") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.Branches(repo.fullName))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Actions variables") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.Variables(repo.fullName))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Ask AI about this repo") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.Ai(repo.fullName))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Find in repository") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.FindInRepo(repo.fullName, vm.branch))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Repository settings") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.RepoSettings(repo.fullName))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Owner profile") },
                        onClick = {
                            menu = false
                            vm.navigate(Route.UserProfile(repo.owner))
                        },
                    )
                }
            }
        },
        floatingActionButton = {
            when (vm.repoTab) {
                RepoTab.ISSUES -> ExtendedFloatingActionButton(
                    onClick = { vm.navigate(Route.NewIssue(repo.fullName)) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("New issue") },
                )
                else -> Unit
            }
        },
    ) { pad ->
        // The description and branch row slide away while you scroll a tab, the tab row stays put.
        val headerHeight = remember { FloatArray(1) }
        var headerOffset by remember { mutableFloatStateOf(0f) }
        var descExpanded by remember { mutableStateOf(false) }
        val connection = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    val next = (headerOffset + available.y).coerceIn(-headerHeight[0], 0f)
                    val used = next - headerOffset
                    headerOffset = next
                    return Offset(0f, used)
                }
            }
        }
        LaunchedEffect(vm.repoTab) { headerOffset = 0f }

        Column(Modifier.padding(pad).fillMaxSize().nestedScroll(connection)) {
            Column(
                Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints)
                        headerHeight[0] = p.height.toFloat()
                        val h = (p.height + headerOffset).roundToInt().coerceAtLeast(0)
                        layout(p.width, h) { p.placeRelative(0, headerOffset.roundToInt()) }
                    },
            ) {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (repo.description.isNotEmpty()) {
                        Text(
                            repo.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (descExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { descExpanded = !descExpanded },
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box {
                            AssistChip(
                                onClick = { branchMenu = true },
                                label = { Text(vm.branch, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(GhIcons.Branch, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            )
                            DropdownMenu(expanded = branchMenu, onDismissRequest = { branchMenu = false }) {
                                vm.branches.forEach { b ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(b, fontWeight = if (b == vm.branch) FontWeight.Bold else FontWeight.Normal)
                                        },
                                        onClick = {
                                            branchMenu = false
                                            vm.selectBranch(b)
                                        },
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("New branch…") },
                                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                    onClick = {
                                        branchMenu = false
                                        newBranch = true
                                    },
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { vm.navigate(Route.RepoPeople(repo.fullName, PeopleKind.STARGAZERS)) }
                                .padding(vertical = 8.dp),
                        ) {
                            Icon(Icons.Filled.Star, contentDescription = "Stars", modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(compactCount(repo.stars), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { vm.navigate(Route.RepoPeople(repo.fullName, PeopleKind.FORKS)) }
                                .padding(vertical = 8.dp),
                        ) {
                            Icon(GhIcons.Branch, contentDescription = "Forks", modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(compactCount(repo.forks), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            val pager = androidx.compose.foundation.pager.rememberPagerState(
                initialPage = tabs.indexOf(vm.repoTab).coerceAtLeast(0),
            ) { tabs.size }
            val tabScope = androidx.compose.runtime.rememberCoroutineScope()
            ScrollableTabRow(selectedTabIndex = pager.currentPage.coerceIn(0, tabs.lastIndex), edgePadding = 8.dp) {
                tabs.forEach { t ->
                    Tab(
                        selected = tabs.getOrNull(pager.currentPage) == t,
                        onClick = { tabScope.launch { pager.animateScrollToPage(tabs.indexOf(t)) } },
                        text = {
                            val label = if (t == RepoTab.UPLOAD && vm.staged.isNotEmpty()) "Upload (${vm.staged.size})" else t.label
                            Text(label, maxLines = 1)
                        },
                    )
                }
            }

            // Swipe sideways to move between Code, Issues, Pull requests, Commits and Actions.
            // The pager is the source of truth: the selected tab follows it once a page has settled.
            LaunchedEffect(pager.settledPage) {
                val t = tabs.getOrNull(pager.settledPage)
                if (t != null && t != vm.repoTab) vm.selectRepoTab(t)
            }
            // Something else changed the tab (for example going up a folder): jump there without animating.
            LaunchedEffect(vm.repoTab) {
                val idx = tabs.indexOf(vm.repoTab)
                if (idx >= 0 && !pager.isScrollInProgress && idx != pager.settledPage) pager.scrollToPage(idx)
            }
            androidx.compose.foundation.pager.HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                key = { tabs[it].name },
            ) { page ->
                Box(Modifier.fillMaxSize()) {
                    when (tabs[page]) {
                        RepoTab.CODE -> CodeTab(vm, repo)
                        RepoTab.ISSUES -> WorkList(vm, "repo:${repo.fullName}", isPr = false, showRepo = false)
                        RepoTab.PULLS -> WorkList(vm, "repo:${repo.fullName}", isPr = true, showRepo = false)
                        RepoTab.COMMITS -> CommitsTab(vm, repo)
                        RepoTab.ACTIONS -> ActionsTab(vm)
                        RepoTab.UPLOAD -> UploadTab(vm)
                    }
                }
            }
        }
    }

    if (newBranch) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newBranch = false },
            title = { Text("New branch from ${vm.branch}") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Branch name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        newBranch = false
                        vm.createBranch(name)
                    },
                    enabled = name.isNotBlank(),
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { newBranch = false }) { Text("Cancel") } },
        )
    }
    if (newPull) NewPullDialog(vm, repo) { newPull = false }
}

@Composable
private fun NewPullDialog(vm: MainViewModel, repo: Repo, onDismiss: () -> Unit) {
    val candidates = vm.branches.filter { it != vm.branch }
    var base by remember {
        mutableStateOf(
            if (repo.defaultBranch != vm.branch) repo.defaultBranch else candidates.firstOrNull().orEmpty()
        )
    }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var baseMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New pull request") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(vm.branch, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    Text("→", style = MaterialTheme.typography.bodyMedium)
                    Box {
                        AssistChip(onClick = { baseMenu = true }, label = { Text(base.ifEmpty { "choose base" }) })
                        DropdownMenu(expanded = baseMenu, onDismissRequest = { baseMenu = false }) {
                            candidates.forEach { b ->
                                DropdownMenuItem(
                                    text = { Text(b) },
                                    onClick = {
                                        base = b
                                        baseMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
                if (candidates.isEmpty()) {
                    Text(
                        "Create another branch first. A pull request needs two different branches.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    vm.createPull(repo.fullName, title, body, vm.branch, base)
                },
                enabled = title.isNotBlank() && base.isNotEmpty(),
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- Code ----------------------------------------------------------------------------

@Composable
private fun CodeTab(vm: MainViewModel, repo: Repo) {
    val openLink = rememberLinkOpener(vm)
    val canPush = repo.canPush ?: repo.owner.equals(vm.user, ignoreCase = true)
    var moveDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var moveText by remember { mutableStateOf("") }
    // A selection belongs to one folder: leaving it clears the selection.
    LaunchedEffect(vm.dirPath, vm.branch) { vm.clearSelection() }
    if (moveDialog) {
        AlertDialog(
            onDismissRequest = { moveDialog = false },
            title = { Text(if (vm.selected.size == 1) "Rename or move" else "Move ${vm.selected.size} items") },
            text = {
                OutlinedTextField(
                    value = moveText,
                    onValueChange = { moveText = it },
                    label = { Text(if (vm.selected.size == 1) "New path" else "Move into folder") },
                    supportingText = { Text("Everything inside a folder moves with it. Leave a folder name empty for the repo root.") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = { TextButton(onClick = { moveDialog = false; vm.moveSelected(moveText) }) { Text("Move") } },
            dismissButton = { TextButton(onClick = { moveDialog = false }) { Text("Cancel") } },
        )
    }
    if (deleteDialog) {
        AlertDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text("Delete ${vm.selected.size} item(s)?") },
            text = { Text("Folders are deleted with everything inside. This makes one commit on ${vm.branch}.") },
            confirmButton = { TextButton(onClick = { deleteDialog = false; vm.deleteSelected() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text("Cancel") } },
        )
    }
    val readme = rememberLoader(repo.fullName, vm.branch, vm.dirPath, cacheKey = "readme:${repo.fullName}:${vm.branch}:${vm.dirPath}") {
        vm.api.getReadme(repo.owner, repo.name, vm.branch, vm.dirPath)
    }
    val dirPrefix = if (vm.dirPath.isEmpty()) "" else vm.dirPath + "/"

    Column(Modifier.fillMaxSize()) {
        if (vm.codeLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (vm.selected.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.clearSelection() }) { Icon(Icons.Filled.Close, contentDescription = "Clear selection") }
                    Text("${vm.selected.size} selected", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = {
                        moveText = if (vm.selected.size == 1) vm.selected[0] else vm.dirPath
                        moveDialog = true
                    }) { Text("Move") }
                    TextButton(onClick = { deleteDialog = true }) { Text("Delete") }
                }
            }
        }
        Text(
            if (vm.dirPath.isEmpty()) "/" else "/${vm.dirPath}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            if (vm.dirPath.isNotEmpty()) {
                item {
                    ListItem(
                        headlineContent = { Text("..") },
                        leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        modifier = Modifier.clickable { vm.goUp() },
                    )
                }
            }
            items(vm.entries, key = { it.path }, contentType = { "entry" }) { e ->
                val isSel = e.path in vm.selected
                ListItem(
                    headlineContent = { Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { if (!e.isDir) Text(humanSize(e.size)) },
                    leadingContent = {
                        Icon(
                            if (e.isDir) Icons.Filled.Folder else Icons.Filled.Description,
                            contentDescription = null,
                            tint = if (e.isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = if (isSel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    ),
                    modifier = Modifier.animateItem().tap(
                        onLongClick = if (canPush) ({ vm.toggleSelect(e.path) }) else null,
                    ) {
                        if (vm.selected.isNotEmpty()) vm.toggleSelect(e.path)
                        else if (e.isDir) vm.loadDir(e.path) else vm.openFile(e)
                    },
                )
            }
            if (vm.entries.isEmpty() && !vm.codeLoading) {
                item { EmptyHint("Nothing here yet. Use the Upload tab to push files, or tap New file.") }
            }
            val text = readme.value
            if (!text.isNullOrBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("README", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Markdown(
                                text,
                                repo = repo.fullName,
                                rawBase = "https://raw.githubusercontent.com/${repo.fullName}/${vm.branch}/$dirPrefix",
                                onLink = openLink,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---- Commits -------------------------------------------------------------------------

@Composable
private fun CommitsTab(vm: MainViewModel, repo: Repo) {
    Column(Modifier.fillMaxSize()) {
        if (vm.commitsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn {
            items(vm.commits, key = { it.sha }, contentType = { "commit" }) { c ->
                ListItem(
                    headlineContent = {
                        Text(c.message.lineSequence().first(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    },
                    supportingContent = { Text("${c.author} · ${shortDate(c.date)}") },
                    modifier = Modifier.clickable { vm.navigate(Route.CommitView(repo.fullName, c.sha)) },
                    trailingContent = {
                        Text(
                            c.sha.take(7),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                )
                HorizontalDivider()
            }
            if (vm.commits.isEmpty() && !vm.commitsLoading) {
                item { EmptyHint("No commits on ${vm.branch} yet.") }
            }
        }
    }
}

// ---- File viewer / editor ---------------------------------------------------------------

@Composable
private fun FileScreen(vm: MainViewModel, repo: Repo, isTop: Boolean) {
    val f = vm.file ?: return
    val canEdit = repo.canPush ?: repo.owner.equals(vm.user, ignoreCase = true)
    val isNew = vm.newFileMode
    val openLink = rememberLinkOpener(vm)
    var name by remember(f.path, isNew) { mutableStateOf("") }
    var text by remember(f.path, isNew) { mutableStateOf(f.text ?: "") }
    val ext = f.path.substringAfterLast('.', "").lowercase()
    var editing by remember(f.path, isNew) { mutableStateOf(isNew) }
    // Markdown opens rendered; everything else opens as read-only highlighted code.
    var preview by remember(f.path, isNew) { mutableStateOf(!isNew && ext in setOf("md", "markdown")) }
    var commitDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var discardDialog by remember { mutableStateOf(false) }

    val fileName = f.path.substringAfterLast('/')
    val isMarkdown = (if (isNew) name else fileName).endsWith(".md", ignoreCase = true)
    val dirty = if (isNew) {
        text.isNotEmpty() && name.isNotBlank()
    } else {
        f.text != null && text != f.text
    }

    BackHandler(enabled = isTop) {
        if (dirty) discardDialog = true else vm.closeFile()
    }

    DetailScreen(
        title = if (isNew) "New file" else fileName,
        subtitle = repo.fullName,
        onBack = { if (dirty) discardDialog = true else vm.closeFile() },
        actions = {
            var more by remember { mutableStateOf(false) }
            val clip = androidx.compose.ui.platform.LocalClipboardManager.current
            if (isMarkdown && (f.text != null || isNew)) {
                IconButton(onClick = { preview = !preview }) {
                    Icon(
                        if (preview) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (preview) "Edit" else "Preview",
                    )
                }
            }
            if (!isNew && !editing && f.text != null && canEdit) {
                IconButton(onClick = { editing = true; preview = false }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit")
                }
            }
            IconButton(onClick = { commitDialog = true }, enabled = dirty && !vm.fileBusy) {
                Icon(Icons.Filled.Save, contentDescription = "Commit changes")
            }
            if (!isNew) {
                Box {
                    IconButton(onClick = { more = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                        val marked = vm.isBookmarked(repo.fullName, f.path)
                        DropdownMenuItem(
                            text = { Text(if (marked) "Remove bookmark" else "Bookmark") },
                            onClick = { more = false; vm.toggleBookmark(repo.fullName, vm.branch, f.path) },
                        )
                        DropdownMenuItem(text = { Text("Blame") }, onClick = { more = false; vm.navigate(Route.Blame(repo.fullName, vm.branch, f.path)) })
                        DropdownMenuItem(text = { Text("History") }, onClick = { more = false; vm.navigate(Route.FileHistory(repo.fullName, f.path, vm.branch)) })
                        if (f.text != null) {
                            DropdownMenuItem(
                                text = { Text("Ask AI") },
                                onClick = {
                                    more = false
                                    vm.navigate(Route.Ai(repo.fullName, "Explain this file (${f.path}) and point out any bugs:\n\n" + f.text.take(6000)))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Copy file") },
                                onClick = {
                                    more = false
                                    clip.setText(androidx.compose.ui.text.AnnotatedString(f.text))
                                    vm.toast("File copied")
                                },
                            )
                        }
                        if (canEdit) {
                            DropdownMenuItem(text = { Text("Delete file") }, enabled = !vm.fileBusy, onClick = { more = false; deleteDialog = true })
                        }
                    }
                }
            }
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
            if (vm.fileBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (isNew) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("File name in /${vm.dirPath}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    f.path,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                f.text == null && !isNew -> {
                    if (ext in IMAGE_EXT) ImageFile(vm, repo, f.path)
                    Card(Modifier.fillMaxWidth()) {
                        Text(
                            if (ext in IMAGE_EXT) {
                                "Image, ${humanSize(f.size)}. Tap it to open full screen. You can still delete the file."
                            } else {
                                "This file is binary or larger than 1 MB (${humanSize(f.size)}), so it can't be previewed here. You can still delete it."
                            },
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                preview -> Markdown(
                    text,
                    repo = repo.fullName,
                    rawBase = "https://raw.githubusercontent.com/${repo.fullName}/${vm.branch}/" +
                        (if (f.path.contains('/')) f.path.substringBeforeLast('/') + "/" else ""),
                    onLink = openLink,
                )
                !editing -> CodeView(text, ext)
                else -> OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Content") },
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp),
                )
            }
        }
    }

    if (commitDialog) {
        CommitDialog(
            title = if (isNew) "Create file" else "Commit changes",
            initial = if (isNew) "Create ${name.trim()}" else "Update $fileName",
            confirmLabel = "Commit to ${vm.branch}",
            onConfirm = { msg ->
                commitDialog = false
                vm.saveFile(name, text, msg)
            },
            onDismiss = { commitDialog = false },
        )
    }
    if (deleteDialog) {
        CommitDialog(
            title = "Delete $fileName",
            initial = "Delete $fileName",
            confirmLabel = "Delete",
            onConfirm = { msg ->
                deleteDialog = false
                vm.deleteFile(msg)
            },
            onDismiss = { deleteDialog = false },
        )
    }
    if (discardDialog) {
        AlertDialog(
            onDismissRequest = { discardDialog = false },
            title = { Text("Discard changes?") },
            text = { Text("Your edits to this file haven't been committed.") },
            confirmButton = {
                TextButton(onClick = {
                    discardDialog = false
                    vm.closeFile()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { discardDialog = false }) { Text("Keep editing") } },
        )
    }
}

private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg")

/** Read-only code with line numbers and light syntax colours. */
@Composable
private fun CodeView(text: String, ext: String) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = if (dark) CodeColors.Dark else CodeColors.Light
    val code = remember(text, ext, dark) { highlight(text, ext, colors) }
    val lineCount = remember(text) { text.count { it == '\n' } + 1 }
    val numbers = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val style = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)
    if (text.isEmpty()) {
        Text("This file is empty.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    SelectionContainer {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Text(
                numbers,
                style = style.copy(textAlign = androidx.compose.ui.text.style.TextAlign.End),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(end = 12.dp),
            )
            Text(code, style = style, softWrap = false)
        }
    }
}

/** An image file from the repo. It goes through the API with the token, so private repositories work too. */
@Composable
private fun ImageFile(vm: MainViewModel, repo: Repo, path: String) {
    val context = LocalContext.current
    val loader = MdLoader.get(context)
    var open by remember { mutableStateOf(false) }
    val request = remember(repo.fullName, path, vm.branch, vm.user) {
        ImageRequest.Builder(context)
            .data("https://api.github.com/repos/${repo.fullName}/contents/${Uri.encode(path, "/")}?ref=${Uri.encode(vm.branch)}")
            .addHeader("Accept", "application/vnd.github.raw")
            .apply { vm.api.token?.let { addHeader("Authorization", "Bearer $it") } }
            .build()
    }
    AsyncImage(
        model = request,
        imageLoader = loader,
        contentDescription = path,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).clickable { open = true },
    )
    if (open) ImageViewer(listOf(request), 0, loader) { open = false }
}
