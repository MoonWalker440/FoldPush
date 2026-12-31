package com.krish.pushhub.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.krish.pushhub.data.ReleaseAsset
import com.krish.pushhub.data.TextScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.krish.pushhub.MainViewModel
import com.krish.pushhub.data.NavKind
import com.krish.pushhub.data.Palette
import com.krish.pushhub.data.TabId
import com.krish.pushhub.data.ThemeMode

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val s = vm.settings
    DetailScreen(title = "Settings", onBack = { vm.back() }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionLabel("Theme", Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))
            ChipRow {
                ThemeMode.values().forEach { m ->
                    FilterChip(selected = s.theme == m, onClick = { vm.updateSettings(s.copy(theme = m)) }, label = { Text(m.label) })
                }
            }
            SectionLabel("Colours", Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))
            ChipRow {
                Palette.values().forEach { p ->
                    FilterChip(selected = s.palette == p, onClick = { vm.updateSettings(s.copy(palette = p)) }, label = { Text(p.label) })
                }
            }
            SectionLabel("Navigation", Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))
            ChipRow {
                NavKind.values().forEach { n ->
                    FilterChip(selected = s.nav == n, onClick = { vm.updateSettings(s.copy(nav = n)) }, label = { Text(n.label) })
                }
            }
            SettingSwitch("AMOLED black", "Pure black backgrounds in dark mode", s.amoled) { vm.updateSettings(s.copy(amoled = it)) }
            SettingSwitch("Compact lists", "Tighter rows to fit more on screen", s.compact) { vm.updateSettings(s.copy(compact = it)) }
            SectionLabel("Text size", Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))
            ChipRow {
                TextScale.values().forEach { t ->
                    FilterChip(selected = s.textScale == t, onClick = { vm.updateSettings(s.copy(textScale = t)) }, label = { Text(t.label) })
                }
            }

            SectionLabel("Notifications", Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp))
            val permission = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
            ) { }
            SettingSwitch("Background alerts", "Check every 15 minutes and notify about new activity and build results", s.bgNotifications) { on ->
                if (on && android.os.Build.VERSION.SDK_INT >= 33) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                vm.updateSettings(s.copy(bgNotifications = on))
            }
            Text(
                "Ignore notifications older than",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp, 8.dp, 16.dp, 4.dp),
            )
            ChipRow {
                listOf(0 to "Never", 3 to "3 days", 7 to "7 days", 14 to "14 days", 30 to "30 days").forEach { (d, label) ->
                    FilterChip(selected = s.ignoreOlderDays == d, onClick = { vm.updateSettings(s.copy(ignoreOlderDays = d)) }, label = { Text(label) })
                }
            }

            SectionLabel("Profile README", Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp))
            Text(
                "Repository whose README.md shows on your profile. Leave empty to use your own ${vm.user.orEmpty()}/${vm.user.orEmpty()} repository.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            var readmeMenu by remember { mutableStateOf(false) }
            OutlinedTextField(
                value = s.profileReadmeRepo,
                onValueChange = { vm.updateSettings(s.copy(profileReadmeRepo = it)) },
                placeholder = { Text("owner/name") },
                singleLine = true,
                trailingIcon = {
                    Box {
                        IconButton(onClick = { readmeMenu = true }) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Pick") }
                        DropdownMenu(expanded = readmeMenu, onDismissRequest = { readmeMenu = false }) {
                            DropdownMenuItem(text = { Text("Default") }, onClick = { readmeMenu = false; vm.updateSettings(s.copy(profileReadmeRepo = "")) })
                            vm.repos.take(40).forEach { r ->
                                DropdownMenuItem(text = { Text(r.fullName) }, onClick = { readmeMenu = false; vm.updateSettings(s.copy(profileReadmeRepo = r.fullName)) })
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )

            SectionLabel("Uploads", Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp))
            OutlinedTextField(
                value = s.defaultRepo,
                onValueChange = { vm.updateSettings(s.copy(defaultRepo = it)) },
                label = { Text("Share-sheet repository") },
                placeholder = { Text("owner/name") },
                supportingText = { Text("Files you share to FoldPush open this repo's Upload tab. Leave empty to choose each time.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            OutlinedTextField(
                value = s.pushExclude,
                onValueChange = { vm.updateSettings(s.copy(pushExclude = it)) },
                label = { Text("Skip when pushing") },
                placeholder = { Text("build/\n*.log\nnode_modules/") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )

            SectionLabel("Security", Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp))
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val canLock = remember {
                androidx.biometric.BiometricManager.from(ctx)
                    .canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                    androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
            }
            SettingSwitch(
                "App lock",
                if (canLock) "Ask for fingerprint or face after 30 seconds away" else "Set up a fingerprint or face on this phone first",
                s.appLock && canLock,
                enabled = canLock,
            ) { vm.updateSettings(s.copy(appLock = it)) }

            SectionLabel("Updates", Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp))
            val versionText = remember {
                runCatching {
                    val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
                    @Suppress("DEPRECATION")
                    "v${info.versionName} (version code ${info.longVersionCode})"
                }.getOrDefault("unknown")
            }
            ListItem(
                headlineContent = { Text("Installed version") },
                supportingContent = { Text("FoldPush $versionText") },
            )
            OutlinedTextField(
                value = s.updateRepo,
                onValueChange = { vm.updateSettings(s.copy(updateRepo = it)) },
                label = { Text("Repository with FoldPush releases") },
                placeholder = { Text("owner/name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            var updateAsset by remember { mutableStateOf<ReleaseAsset?>(null) }
            ListItem(
                headlineContent = { Text("Check for updates") },
                supportingContent = { Text(updateAsset?.let { "New build ready: ${it.name}. Tap to download." } ?: "Looks at the latest release of that repository") },
                modifier = Modifier.clickable {
                    val a = updateAsset
                    if (a != null) {
                        vm.downloadReleaseAsset(s.updateRepo, a)
                    } else if (s.updateRepo.contains('/')) {
                        vm.background({ vm.api.latestRelease(s.updateRepo) }) { rel ->
                            val apk = rel?.assets?.firstOrNull { it.name.endsWith(".apk", true) }
                            if (apk == null) vm.toast("No APK in the latest release") else updateAsset = apk
                        }
                    } else vm.toast("Enter owner/name first")
                },
            )

            SectionLabel("Tabs", Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp))
            Text(
                "Show, hide and reorder tabs. You always stays.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            // Visible tabs in their order first, then the hidden ones.
            val ordered = s.tabs + TabId.values().filter { it !in s.tabs }
            ordered.forEach { tab ->
                val visible = tab in s.tabs
                val index = s.tabs.indexOf(tab)
                ListItem(
                    headlineContent = { Text(tab.label) },
                    trailingContent = {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            if (visible) {
                                IconButton(
                                    enabled = index > 0,
                                    onClick = {
                                        val l = s.tabs.toMutableList()
                                        l.add(index - 1, l.removeAt(index))
                                        vm.updateSettings(s.copy(tabs = l))
                                    },
                                ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up") }
                                IconButton(
                                    enabled = index < s.tabs.lastIndex,
                                    onClick = {
                                        val l = s.tabs.toMutableList()
                                        l.add(index + 1, l.removeAt(index))
                                        vm.updateSettings(s.copy(tabs = l))
                                    },
                                ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down") }
                            }
                            Switch(
                                checked = visible,
                                enabled = tab != TabId.YOU,
                                onCheckedChange = { on ->
                                    val l = if (on) s.tabs + tab else s.tabs - tab
                                    vm.updateSettings(s.copy(tabs = l))
                                },
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, enabled = enabled, onCheckedChange = onChange) },
    )
}
