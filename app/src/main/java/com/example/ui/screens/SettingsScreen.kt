package com.example.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.example.ui.AppearancePrefs
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import com.example.BuildConfig
import com.example.LanguageDrawerItem
import com.example.tr
import com.example.ui.components.ImportTrashSection
import com.google.firebase.auth.FirebaseUser

/**
 * App settings in one place: language, cloud backup (Google sign-in sync), import and trash, about.
 * It reuses the existing pieces, so what each control does is unchanged. Nothing here runs a sync by itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentUser: FirebaseUser?,
    isSyncing: Boolean,
    lastSyncTime: Long?,
    onOpenBackupAndSync: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        modifier = Modifier.testTag("settings_screen"),
        topBar = {
            TopAppBar(
                title = { Text(tr("Settings"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"))
                    }
                }
            )
        }
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SettingsCard(tr("Dark mode")) {
                    ThemeSelector(AppearancePrefs.themeMode) { AppearancePrefs.chooseThemeMode(it) }
                }
            }
            item {
                SettingsCard(tr("Language")) {
                    Text(tr("Only the app's own text changes. Your notes are never translated."), style = MaterialTheme.typography.bodySmall)
                    LanguageDrawerItem()
                }
            }
            item {
                SettingsCard(tr("Customize menus")) {
                    Text(tr("Side menu: choose what shows and the order."), style = MaterialTheme.typography.labelLarge)
                    MenuEditor(
                        ids = AppearancePrefs.drawerOrder,
                        labels = mapOf(
                            "home" to tr("Active notes"), "todo" to tr("To-Do List"), "alarms" to tr("Alarms"),
                            "graph" to tr("Graph View"), "daily" to tr("Today's Journal"), "archive" to tr("Archive"),
                            "language" to tr("Language"), "trash" to tr("Trash")
                        ),
                        hidden = AppearancePrefs.drawerHidden,
                        tagPrefix = "menu_drawer",
                        onMove = { id, d -> AppearancePrefs.moveDrawerItem(id, d) },
                        onToggle = { AppearancePrefs.toggleDrawerItem(it) }
                    )
                    Text(tr("Bottom bar: keeps at least two items. Applies to the Curved bar."), style = MaterialTheme.typography.labelLarge)
                    MenuEditor(
                        ids = AppearancePrefs.barOrder,
                        labels = mapOf(
                            "home" to tr("Home"), "create" to tr("Create"), "tasks" to tr("Tasks"),
                            "graph" to tr("Graph"), "alarms" to tr("Alarms")
                        ),
                        hidden = AppearancePrefs.barHidden,
                        tagPrefix = "menu_bar",
                        onMove = { id, d -> AppearancePrefs.moveBarItem(id, d) },
                        onToggle = { AppearancePrefs.toggleBarItem(it) }
                    )
                }
            }
            item {
                SettingsCard(tr("Font size")) {
                    ChoiceRow(
                        options = listOf(tr("Small"), tr("Normal"), tr("Large"), tr("Extra large")),
                        selected = AppearancePrefs.fontSize,
                        tags = listOf("font_small", "font_normal", "font_large", "font_xlarge")
                    ) { AppearancePrefs.chooseFontSize(it) }
                    Text(tr("Changes the size of all text in the app."), style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                SettingsCard(tr("Icon style")) {
                    ChoiceRow(
                        options = listOf(tr("Outlined"), tr("Filled"), tr("Rounded")),
                        selected = AppearancePrefs.iconStyle,
                        tags = listOf("icons_outlined", "icons_filled", "icons_rounded")
                    ) { AppearancePrefs.chooseIconStyle(it) }
                    Text(tr("Applies to the side menu and the bottom bar."), style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                SettingsCard(tr("Custom bar")) {
                    Text(tr("Bottom bar"), style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(
                        options = listOf(tr("Curved"), tr("Classic")),
                        selected = AppearancePrefs.barStyle,
                        tags = listOf("bar_notched", "bar_classic")
                    ) { AppearancePrefs.chooseBarStyle(it) }
                    Text(tr("Curved: a bar with a round + button in the middle. Classic: the Create button and the + button."), style = MaterialTheme.typography.bodySmall)
                    Text(tr("Search style"), style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(
                        options = listOf(tr("Light"), tr("Glass"), tr("Glow")),
                        selected = AppearancePrefs.searchStyle,
                        tags = listOf("search_light", "search_glass", "search_glow")
                    ) { AppearancePrefs.chooseSearchStyle(it) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Recent searches"), modifier = Modifier.weight(1f))
                        Switch(
                            checked = AppearancePrefs.recentSearches,
                            onCheckedChange = { AppearancePrefs.chooseRecentSearches(it) },
                            modifier = Modifier.testTag("recent_searches_switch")
                        )
                    }
                }
            }
            item {
                SettingsCard(tr("Sync")) {
                    val state = when {
                        currentUser == null -> tr("Not signed in. Notes stay on this phone only.")
                        isSyncing -> tr("Syncing now")
                        lastSyncTime != null -> tr("Signed in. A sync finished earlier; see the details for the time and result.")
                        else -> tr("Signed in. No sync has finished yet.")
                    }
                    Text(state, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("settings_sync_state"))
                    Text(
                        tr("This backup is stored in this app's own cloud space, tied to the Google account you sign in with. It is not Google Drive."),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        tr("Cloud sync covers notes only. Tasks, drawings and mind maps stay on this phone. The backup file includes them."),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("settings_sync_scope")
                    )
                    Button(onClick = onOpenBackupAndSync, modifier = Modifier.fillMaxWidth().testTag("settings_open_sync")) {
                        Text(tr("Account, sync and backup file"))
                    }
                }
            }
            item {
                SettingsCard(tr("Import and trash")) {
                    ImportTrashSection(currentUser)
                }
            }
            item {
                SettingsCard(tr("About us")) {
                    Text("OmniNote ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        tr("OmniNote is a notes app for notes, to-do lists, drawings, mind maps and alarms. Your notes stay on your phone. Cloud backup is optional and only runs if you sign in with Google."),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("settings_about_text")
                    )
                    Text(tr("Made by OmniNote Studio."), style = MaterialTheme.typography.bodySmall)
                    val aboutCtx = androidx.compose.ui.platform.LocalContext.current
                    Button(
                        onClick = {
                            try {
                                aboutCtx.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://bousbiamohammed.github.io/OmniNote/docs/privacy.html"))
                                )
                            } catch (e: Exception) {
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("settings_privacy")
                    ) { Text(tr("Privacy policy")) }
                }
            }
            item {
                SettingsCard(tr("Contact")) {
                    Text(tr("Questions, problems or ideas? Write to us:"), style = MaterialTheme.typography.bodySmall)
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    Button(
                        onClick = {
                            try {
                                ctx.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:mohammedbousbiajob@gmail.com"))
                                        .putExtra(android.content.Intent.EXTRA_SUBJECT, "OmniNote")
                                )
                            } catch (e: Exception) {
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("settings_contact")
                    ) { Text("mohammedbousbiajob@gmail.com") }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            content()
        }
    }
}

@Composable
private fun ChoiceRow(options: List<String>, selected: Int, tags: List<String>, onPick: (Int) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            AnimatedPill(label, selected == i, Modifier.testTag(tags[i])) { onPick(i) }
        }
    }
}

/** An option that fades to the accent colour, bounces a little and shows a tick when picked. */
@Composable
private fun AnimatedPill(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) scheme.primary else scheme.surfaceVariant, tween(250), label = "pillBg")
    val fg by animateColorAsState(if (on) scheme.onPrimary else scheme.onSurfaceVariant, tween(250), label = "pillFg")
    val scale by animateFloatAsState(1f, spring(dampingRatio = 0.4f, stiffness = 380f), label = "pillScale")
    Row(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedVisibility(visible = on) { Text("\u2713 ", color = fg, fontWeight = FontWeight.Bold) }
        Text(label, color = fg, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
    }
}

/** Dark mode as three big tiles: System, Light, Dark. The picked tile animates and a line explains it. */
@Composable
private fun ThemeSelector(selected: Int, onPick: (Int) -> Unit) {
    val icons = listOf("\u2699\uFE0F", "\u2600\uFE0F", "\uD83C\uDF19")
    val labels = listOf(tr("System"), tr("Light"), tr("Dark"))
    val tags = listOf("theme_system", "theme_light", "theme_dark")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            ThemeTile(icons[i], label, selected == i, Modifier.weight(1f).testTag(tags[i])) { onPick(i) }
        }
    }
    Crossfade(targetState = selected, animationSpec = tween(300), label = "themeNote") { s ->
        Text(
            when (s) {
                1 -> tr("Always light, whatever the phone uses.")
                2 -> tr("Always dark, whatever the phone uses.")
                else -> tr("Follows the phone's dark mode setting.")
            },
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun ThemeTile(icon: String, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) scheme.primaryContainer else scheme.surface, tween(300), label = "tileBg")
    val edge by animateColorAsState(if (on) scheme.primary else scheme.outlineVariant, tween(300), label = "tileEdge")
    val scale by animateFloatAsState(1f, spring(dampingRatio = 0.4f, stiffness = 380f), label = "tileScale")
    Column(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(BorderStroke(if (on) 2.dp else 1.dp, edge), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(icon, fontSize = 26.sp)
        Text(label, textAlign = TextAlign.Center, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun MenuEditor(
    ids: List<String>,
    labels: Map<String, String>,
    hidden: Set<String>,
    tagPrefix: String,
    onMove: (String, Int) -> Unit,
    onToggle: (String) -> Unit
) {
    ids.forEachIndexed { i, id ->
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = id !in hidden,
                onCheckedChange = { onToggle(id) },
                modifier = Modifier.testTag(tagPrefix + "_show_" + id)
            )
            Text(labels[id] ?: id, modifier = Modifier.weight(1f).padding(start = 12.dp))
            IconButton(onClick = { onMove(id, -1) }, enabled = i > 0, modifier = Modifier.testTag(tagPrefix + "_up_" + id)) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = tr("Move up"))
            }
            IconButton(onClick = { onMove(id, 1) }, enabled = i < ids.size - 1, modifier = Modifier.testTag(tagPrefix + "_down_" + id)) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = tr("Move down"))
            }
        }
    }
}
