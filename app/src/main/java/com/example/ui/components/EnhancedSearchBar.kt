package com.example.ui.components

import com.example.tr
import com.example.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.viewmodel.SearchScope
import com.example.ui.viewmodel.SearchSuggestion

@Composable
fun EnhancedSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    searchScope: SearchScope,
    onScopeChange: (SearchScope) -> Unit,
    suggestions: List<SearchSuggestion>,
    onSelectSuggestion: (Long) -> Unit,
    totalResults: Int,
    isFilterActive: Boolean,
    onClearAllFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    var showScopeMenu by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("omninote_ui", android.content.Context.MODE_PRIVATE) }
    var recents by remember { mutableStateOf((prefs.getString("recent_searches", "") ?: "").split("\n").filter { it.isNotBlank() }) }
    fun rememberSearch(q: String) {
        val t = q.trim()
        if (t.length < 2) return
        recents = (listOf(t) + recents.filter { !it.equals(t, ignoreCase = true) }).take(5)
        prefs.edit().putString("recent_searches", recents.joinToString("\n")).apply()
    }

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        // One compact pill, shared with the To-Do page (CompactSearchField), so both screens look the same.
        CompactSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = when (searchScope) {
                SearchScope.ALL -> tr("Search notes...")
                SearchScope.TITLE_ONLY -> tr("Search titles...")
                SearchScope.CHECKLISTS -> tr("Search checklists...")
                SearchScope.WIKILINKS -> tr("Search links...")
                SearchScope.CODE_BLOCKS -> tr("Search code...")
            },
            inputTag = "home_search_input",
            clearTag = "clear_search_query",
            onFocusChange = { isFocused = it; if (!it) rememberSearch(query) },
            trailing = {
                // Scope Selector Menu Button
                Box {
                    IconButton(
                        onClick = { showScopeMenu = true },
                        modifier = Modifier.size(40.dp).testTag("search_scope_menu_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (searchScope != SearchScope.ALL) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Color.Transparent,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = tr("Filter Scope"),
                                    tint = if (searchScope != SearchScope.ALL) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showScopeMenu,
                        onDismissRequest = { showScopeMenu = false }
                    ) {
                        SearchScope.values().forEach { scope ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(scope.iconEmoji, fontSize = 16.sp, modifier = Modifier.padding(end = 8.dp))
                                        Text(
                                            text = tr(scope.label),
                                            fontWeight = if (searchScope == scope) FontWeight.Bold else FontWeight.Normal,
                                            color = if (searchScope == scope) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                },
                                onClick = {
                                    onScopeChange(scope)
                                    showScopeMenu = false
                                }
                            )
                        }
                    }
                }
            }
        )

        // Recent searches: only while the field is focused and empty. Tap one to search again.
        if (com.example.ui.AppearancePrefs.recentSearches && isFocused && query.isEmpty() && recents.isNotEmpty()) Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("recent_searches")) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Recent"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { recents = emptyList(); prefs.edit().remove("recent_searches").apply() }) { Text(tr("Clear")) }
            }
            recents.forEach { r ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onQueryChange(r) }.padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(r, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Shown only while searching, so the home screen keeps its space for notes.
        if (isFocused || query.isNotEmpty() || isFilterActive) Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Checklists shortcut
            SyntaxFilterPill(
                icon = "☑️",
                label = tr("To-Dos"),
                isActive = searchScope == SearchScope.CHECKLISTS || query.startsWith("todo:"),
                onClick = {
                    if (searchScope == SearchScope.CHECKLISTS) onScopeChange(SearchScope.ALL)
                    else onScopeChange(SearchScope.CHECKLISTS)
                }
            )

            // WikiLinks shortcut
            SyntaxFilterPill(
                icon = "🔗",
                label = tr("[[Links]]"),
                isActive = searchScope == SearchScope.WIKILINKS || query.startsWith("[["),
                onClick = {
                    if (query.startsWith("[[")) onQueryChange("")
                    else onQueryChange("[[")
                }
            )

            // Tags shortcut
            SyntaxFilterPill(
                icon = "#",
                label = tr("Hashtags"),
                isActive = query.startsWith("#"),
                onClick = {
                    if (query.startsWith("#")) onQueryChange("")
                    else onQueryChange("#")
                }
            )

            // Code blocks shortcut
            SyntaxFilterPill(
                icon = "</>",
                label = tr("Code"),
                isActive = searchScope == SearchScope.CODE_BLOCKS || query.startsWith("code:"),
                onClick = {
                    if (searchScope == SearchScope.CODE_BLOCKS) onScopeChange(SearchScope.ALL)
                    else onScopeChange(SearchScope.CODE_BLOCKS)
                }
            )

            // Titles shortcut
            SyntaxFilterPill(
                icon = "🔤",
                label = tr("Titles"),
                isActive = searchScope == SearchScope.TITLE_ONLY,
                onClick = {
                    if (searchScope == SearchScope.TITLE_ONLY) onScopeChange(SearchScope.ALL)
                    else onScopeChange(SearchScope.TITLE_ONLY)
                }
            )
        }

        // Live Suggestions Overlay Card
        AnimatedVisibility(
            visible = isFocused && suggestions.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp)
                    .testTag("search_suggestions_card")
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Matching Notes"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = tr("Tap to open"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }

                    suggestions.forEach { suggestion ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    focusManager.clearFocus()
                                    onSelectSuggestion(suggestion.noteId)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("suggestion_item_${suggestion.noteId}")
                        ) {
                            Text(text = suggestion.emoji, fontSize = 20.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = suggestion.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (suggestion.matchedSnippet.isNotEmpty()) {
                                    Text(
                                        text = suggestion.matchedSnippet,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Results indicator when search or filters are active
        if (isFilterActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr(if (totalResults != 1) "Found $totalResults notes" else "Found $totalResults note"),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(
                    onClick = onClearAllFilters,
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = tr("Reset Search"),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun SyntaxFilterPill(
    icon: String,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else Color.Transparent
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = icon, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}


/**
 * The one search field of the app: a 44 dp pill with a soft fill, no shadow and no outline until it is focused.
 * Used on the home screen (with a filter button in [trailing]) and on the To-Do page (without), so both match.
 */
@Composable
fun CompactSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    inputTag: String,
    modifier: Modifier = Modifier,
    clearTag: String? = null,
    onFocusChange: (Boolean) -> Unit = {},
    trailing: (@Composable () -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val style = com.example.ui.AppearancePrefs.searchStyle
    // Light: soft grey pill (glass edge in dark theme). Glass: translucent pill with a thin edge in both themes.
    // Glow: soft tint, and a coloured glow around the pill while typing. No blur or shaders.
    val fill = when {
        style == com.example.ui.AppearancePrefs.SEARCH_GLASS -> if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.75f)
        style == com.example.ui.AppearancePrefs.SEARCH_GLOW -> scheme.primary.copy(alpha = if (dark) 0.14f else 0.08f)
        dark -> Color.White.copy(alpha = 0.08f)
        else -> scheme.surfaceContainerHigh
    }
    val edge = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)
    val glowMod = if (style == com.example.ui.AppearancePrefs.SEARCH_GLOW && focused)
        Modifier.shadow(14.dp, RoundedCornerShape(24.dp), ambientColor = scheme.primary, spotColor = scheme.primary) else Modifier
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = fill,
        border = androidx.compose.foundation.BorderStroke(
            width = if (focused) 1.5.dp else if (dark || style == com.example.ui.AppearancePrefs.SEARCH_GLASS) 1.dp else 0.dp,
            color = if (focused) scheme.primary else if (dark || style == com.example.ui.AppearancePrefs.SEARCH_GLASS) edge else Color.Transparent
        ),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier.then(glowMod).fillMaxWidth().height(44.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = tr("Search"),
                tint = if (focused || value.isNotEmpty()) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 14.dp, end = 10.dp).size(20.dp)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused; onFocusChange(it.isFocused) }
                        .semantics { contentDescription = placeholder }
                        .testTag(inputTag)
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(36.dp).let { if (clearTag != null) it.testTag(clearTag) else it }
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = tr("Clear search"),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (trailing != null) trailing() else Spacer(Modifier.width(8.dp))
        }
    }
}
