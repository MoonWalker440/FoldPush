@file:OptIn(ExperimentalMaterial3Api::class)

package com.krish.pushhub.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.Lock
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.RepoTab
import com.krish.pushhub.Route
import com.krish.pushhub.data.NavKind
import com.krish.pushhub.data.TabId
import kotlinx.coroutines.launch

fun tabIcon(t: TabId): ImageVector = when (t) {
    TabId.INBOX -> Icons.Outlined.Inbox
    TabId.WORK -> Icons.Outlined.Work
    TabId.REPOS -> Icons.Outlined.Folder
    TabId.EXPLORE -> Icons.Outlined.Explore
    TabId.YOU -> Icons.Outlined.Person
}

// ---- root ----------------------------------------------------------------------

@Composable
fun PushHubApp(vm: MainViewModel) {
    val signedIn = vm.user != null
    val top = vm.stack.lastOrNull()
    val inRepoFile = top is Route.Repo && vm.file != null
    val atRootTab = vm.stack.isEmpty()

    BackHandler(enabled = signedIn && (!atRootTab || vm.mainTab != vm.settings.tabs.first())) {
        when {
            inRepoFile -> vm.closeFile()
            top is Route.Repo && vm.repoTab == RepoTab.CODE && vm.dirPath.isNotEmpty() -> vm.goUp()
            !atRootTab -> vm.back()
            else -> vm.selectMainTab(vm.settings.tabs.first())
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            if (!signedIn) {
                LoginScreen(vm, canCancel = false)
            } else {
                // The tabs stay composed underneath so they keep their scroll position and data.
                TabShell(vm)
                vm.stack.forEachIndexed { index, route ->
                    key(index, route) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            RouteScreen(vm, route, isTop = index == vm.stack.lastIndex)
                        }
                    }
                }
            }
            val online = rememberOnline()
            if (signedIn && !online) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                ) {
                    Text(
                        "You're offline. Showing saved data where there is any.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.statusBarsPadding().padding(vertical = 4.dp, horizontal = 16.dp).fillMaxWidth(),
                    )
                }
            }
            val barVisible = signedIn && atRootTab && vm.settings.nav == NavKind.BAR
            SnackbarHost(
                vm.snackbar,
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (barVisible) 80.dp else 0.dp),
            )
            // Drawn last so it covers everything, including the bottom bar.
            if (signedIn && vm.locked && vm.settings.appLock) LockScreen()
        }
    }
}

@Composable
private fun LockScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { (context as? MainActivity)?.promptUnlock() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text("FoldPush is locked", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(24.dp))
            Button(onClick = { (context as? MainActivity)?.promptUnlock() }) { Text("Unlock") }
        }
    }
}

@Composable
private fun RouteScreen(vm: MainViewModel, route: Route, isTop: Boolean) {
    when (route) {
        is Route.Repo -> RepoRoute(vm, route, isTop)
        is Route.Item -> ItemScreen(vm, route)
        is Route.PrFiles -> PrFilesScreen(vm, route)
        is Route.NewIssue -> NewIssueScreen(vm, route)
        is Route.UserProfile -> ProfileScreen(vm, route.login, isMe = route.login.equals(vm.user, ignoreCase = true))
        is Route.UserRepos -> UserReposScreen(vm, route)
        is Route.RunDetail -> RunDetailScreen(vm, route)
        is Route.JobLog -> JobLogScreen(vm, route)
        is Route.RepoPeople -> RepoPeopleScreen(vm, route)
        is Route.Releases -> ReleasesScreen(vm, route)
        is Route.CommitView -> CommitScreen(vm, route)
        is Route.CompareView -> CompareScreen(vm, route)
        is Route.FileHistory -> FileHistoryScreen(vm, route)
        is Route.Insights -> InsightsScreen(vm, route)
        is Route.Security -> SecurityScreen(vm, route)
        is Route.Variables -> VariablesScreen(vm, route)
        is Route.Branches -> BranchesScreen(vm, route)
        is Route.RepoSettings -> RepoSettingsScreen(vm, route)
        is Route.FindInRepo -> FindInRepoScreen(vm, route)
        is Route.Follows -> FollowsScreen(vm, route)
        is Route.Ai -> AiScreen(vm, route)
        Route.Bookmarks -> BookmarksScreen(vm)
        is Route.Blame -> BlameScreen(vm, route)
        Route.GistList -> GistListScreen(vm)
        is Route.GistView -> GistViewScreen(vm, route)
        Route.NewGist -> NewGistScreen(vm)
        Route.SettingsPage -> SettingsScreen(vm)
        Route.AddAccount -> LoginScreen(vm, canCancel = true)
    }
}

// ---- tab shell -----------------------------------------------------------------

@Composable
private fun TabIconWithBadge(vm: MainViewModel, tab: TabId) {
    val count = when (tab) {
        TabId.INBOX -> vm.unread
        TabId.REPOS -> vm.staged.size
        else -> 0
    }
    if (count > 0) {
        BadgedBox(badge = { Badge { Text(if (count > 99) "99+" else count.toString()) } }) {
            Icon(tabIcon(tab), contentDescription = tab.label)
        }
    } else {
        Icon(tabIcon(tab), contentDescription = tab.label)
    }
}

@Composable
private fun TabContent(vm: MainViewModel, tab: TabId) {
    when (tab) {
        TabId.INBOX -> InboxScreen(vm)
        TabId.WORK -> WorkScreen(vm)
        TabId.REPOS -> ReposScreen(vm)
        TabId.EXPLORE -> ExploreScreen(vm)
        TabId.YOU -> YouScreen(vm)
    }
}

@Composable
private fun TabShell(vm: MainViewModel) {
    val tabs = vm.settings.tabs
    val tab = if (vm.mainTab in tabs) vm.mainTab else tabs.first()

    when (vm.settings.nav) {
        NavKind.BAR -> Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(containerColor = if (isTrueBlack()) androidx.compose.ui.graphics.Color.Black else androidx.compose.material3.NavigationBarDefaults.containerColor) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = t == tab,
                            onClick = { vm.selectMainTab(t) },
                            icon = { TabIconWithBadge(vm, t) },
                            label = { Text(t.label) },
                        )
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad)) { TabContent(vm, tab) }
        }

        NavKind.DRAWER -> {
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet {
                        Text(
                            "FoldPush",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                        )
                        tabs.forEach { t ->
                            NavigationDrawerItem(
                                selected = t == tab,
                                onClick = {
                                    vm.selectMainTab(t)
                                    scope.launch { drawerState.close() }
                                },
                                icon = { TabIconWithBadge(vm, t) },
                                label = { Text(t.label) },
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }
                },
            ) {
                CompositionLocalProvider(LocalOpenDrawer provides { scope.launch { drawerState.open() } }) {
                    Box(Modifier.navigationBarsPadding()) { TabContent(vm, tab) }
                }
            }
        }
    }
}

// ---- login ---------------------------------------------------------------------

@Composable
fun LoginScreen(vm: MainViewModel, canCancel: Boolean) {
    var token by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    Scaffold { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(84.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(42.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "FoldPush",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (canCancel) "Add another GitHub account."
                else "A GitHub client for your phone. Push files, folders and ZIPs in one commit.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("Personal access token") },
                singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Show or hide token",
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { vm.signIn(token) },
                enabled = token.isNotBlank() && !vm.signingIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                if (vm.signingIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("Sign in")
                }
            }
            TextButton(
                onClick = {
                    uriHandler.openUri(
                        "https://github.com/settings/tokens/new?scopes=repo,workflow,notifications,read:org,user,gist" +
                            "&description=FoldPush"
                    )
                },
            ) { Text("Create a token on GitHub") }
            if (canCancel) {
                TextButton(onClick = { vm.back() }) { Text("Cancel") }
            }
            Text(
                "Scopes used: repo, workflow, notifications, read:org, user and gist. " +
                    "The token is stored encrypted on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun rememberOnline(): Boolean {
    val context = LocalContext.current
    var online by remember { mutableStateOf(true) }
    DisposableEffect(context) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                online = true
            }

            override fun onLost(network: Network) {
                online = false
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm.unregisterNetworkCallback(callback) } }
    }
    return online
}
