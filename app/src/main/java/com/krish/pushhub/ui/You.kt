package com.krish.pushhub.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.Route
import com.krish.pushhub.data.Contrib
import com.krish.pushhub.data.UserProfile

/** The "You" tab: your profile, shortcuts, and account switching. */
@Composable
fun YouScreen(vm: MainViewModel) {
    val me = vm.user ?: return
    var confirmSignOut by remember { mutableStateOf(false) }

    TabScreen(
        title = "You",
        actions = {
            IconButton(onClick = { vm.navigate(Route.SettingsPage) }) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings")
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())) {
            ProfileContent(vm, me, isMe = true)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SectionLabel("Accounts", Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp))
            vm.accounts.forEach { a ->
                ListItem(
                    headlineContent = { Text(a.login) },
                    leadingContent = { Avatar("https://github.com/${a.login}.png?size=80", 36.dp) },
                    trailingContent = {
                        if (a.login.equals(me, ignoreCase = true)) {
                            Icon(Icons.Filled.Check, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    modifier = Modifier.clickable { vm.switchAccount(a.login) },
                )
            }
            ListItem(
                headlineContent = { Text("Add account") },
                leadingContent = { Icon(Icons.Filled.Add, contentDescription = null) },
                modifier = Modifier.clickable { vm.navigate(Route.AddAccount) },
            )
            ListItem(
                headlineContent = { Text("Sign out of $me") },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                modifier = Modifier.clickable { confirmSignOut = true },
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("The saved token for $me will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; vm.signOut() }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
        )
    }
}

/** A profile opened from a link, search result or mention. */
@Composable
fun ProfileScreen(vm: MainViewModel, login: String, isMe: Boolean) {
    DetailScreen(title = login, onBack = { vm.back() }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())) {
            ProfileContent(vm, login, isMe)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ProfileContent(vm: MainViewModel, login: String, isMe: Boolean) {
    val profile = rememberLoader(login, cacheKey = "profile:${vm.user}:$login") { vm.api.getProfile(login) }
    when (val s = profile.state) {
        is Ui.Loading -> EmptyHint("Loading…")
        is Ui.Err -> ErrorHint(s.message) { profile.load() }
        is Ui.Ok -> ProfileBody(vm, s.value, isMe)
    }
}

@Composable
private fun ProfileBody(vm: MainViewModel, p: UserProfile, isMe: Boolean) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.avatar, 72.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name.ifEmpty { p.login }, style = MaterialTheme.typography.titleLarge)
                if (p.name.isNotEmpty()) {
                    Text(p.login, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!isMe) FollowButton(vm, p.login)
        }
        if (p.bio.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(p.bio, style = MaterialTheme.typography.bodyMedium)
        }
        val meta = listOf(p.company, p.location, p.blog).filter { it.isNotBlank() }
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                meta.joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row {
            Text(
                "${compactCount(p.followers)} followers",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { vm.navigate(Route.Follows(p.login, true)) }.padding(vertical = 6.dp),
            )
            Text("  ·  ", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 6.dp))
            Text(
                "${compactCount(p.following)} following",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { vm.navigate(Route.Follows(p.login, false)) }.padding(vertical = 6.dp),
            )
        }
        if (p.createdAt.isNotBlank()) {
            Text(
                "Joined ${shortDate(p.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    Contributions(vm, p.login)
    ProfileReadme(vm, p.login, isMe)

    ListItem(
        headlineContent = { Text("Repositories") },
        supportingContent = { Text("${p.publicRepos} public") },
        leadingContent = { Icon(Icons.Filled.Code, contentDescription = null) },
        modifier = Modifier.clickable { vm.navigate(Route.UserRepos(p.login, starred = false)) },
    )
    ListItem(
        headlineContent = { Text("Starred") },
        leadingContent = { Icon(Icons.Filled.Star, contentDescription = null) },
        modifier = Modifier.clickable { vm.navigate(Route.UserRepos(p.login, starred = true)) },
    )
    if (isMe) {
        ListItem(
            headlineContent = { Text("AI assistant") },
            supportingContent = { Text("Claude, Codex, Cursor and OpenCode through your CloudCLI server") },
            leadingContent = { Icon(Icons.Filled.Code, contentDescription = null) },
            modifier = Modifier.clickable { vm.navigate(Route.Ai()) },
        )
        ListItem(
            headlineContent = { Text("Gists") },
            leadingContent = { Icon(Icons.Filled.Description, contentDescription = null) },
            modifier = Modifier.clickable { vm.navigate(Route.GistList) },
        )
    }
}

@Composable
private fun FollowButton(vm: MainViewModel, login: String) {
    val status = rememberLoader(login, cacheKey = null) { vm.api.isFollowing(login) }
    var override by remember(login) { mutableStateOf<Boolean?>(null) }
    val following = override ?: status.value ?: return
    val toggle = {
        val target = !following
        vm.background({ vm.api.setFollowing(login, target) }, done = { override = target })
    }
    if (following) {
        OutlinedButton(onClick = toggle) { Text("Following") }
    } else {
        Button(onClick = toggle) { Text("Follow") }
    }
}

@Composable
private fun Contributions(vm: MainViewModel, login: String) {
    val loader = rememberLoader(login, cacheKey = "contrib:${vm.user}:$login") { vm.api.getContributions(login) }
    val c = loader.value ?: return
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(
            "${c.total} contributions in the last year",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(8.dp))
        ContributionGraph(c)
    }
}

@Composable
private fun ContributionGraph(c: Contrib) {
    val cell = 11.dp
    val gap = 3.dp
    val scroll = rememberScrollState(Int.MAX_VALUE) // start at the most recent weeks
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val levels = listOf(
        empty,
        primary.copy(alpha = 0.30f),
        primary.copy(alpha = 0.55f),
        primary.copy(alpha = 0.80f),
        primary,
    )
    val density = LocalDensity.current
    val cellPx = with(density) { cell.toPx() }
    val gapPx = with(density) { gap.toPx() }
    val width = (cell + gap) * c.weeks.size
    val height = (cell + gap) * 7
    Row(Modifier.horizontalScroll(scroll).padding(horizontal = 16.dp)) {
        Canvas(Modifier.width(width).height(height)) {
            c.weeks.forEachIndexed { x, week ->
                week.forEachIndexed { y, day ->
                    drawRoundRect(
                        color = levels[day.level.coerceIn(0, 4)],
                        topLeft = Offset(x * (cellPx + gapPx), y * (cellPx + gapPx)),
                        size = Size(cellPx, cellPx),
                        cornerRadius = CornerRadius(cellPx / 4),
                    )
                }
            }
        }
    }
}

/** The README of "login/login" (or the repository chosen in Settings for your own profile). */
@Composable
private fun ProfileReadme(vm: MainViewModel, login: String, isMe: Boolean) {
    val repo = if (isMe && vm.settings.profileReadmeRepo.isNotBlank()) vm.settings.profileReadmeRepo.trim() else "$login/$login"
    var text by androidx.compose.runtime.remember(repo) { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var done by androidx.compose.runtime.remember(repo) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(repo) {
        text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { vm.api.getRepoReadme(repo) }.getOrNull()
        }
        done = true
    }
    val openLink = rememberLinkOpener(vm)
    val body = text
    if (body != null && body.isNotBlank()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            androidx.compose.material3.Card(
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        repo + " / README.md",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Markdown(
                        text = body,
                        repo = repo,
                        rawBase = "https://raw.githubusercontent.com/$repo/HEAD/",
                        onLink = openLink,
                    )
                }
            }
        }
    } else if (done && isMe) {
        Text(
            "No profile README found in $repo. Create a repository named $login with a README.md, or pick another repository in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
