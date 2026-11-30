package com.example.ui.screens

import androidx.compose.ui.res.imageResource
import com.example.tr
import com.example.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Switch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import com.example.ui.components.noteBackground
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.NoteEntity
import com.example.markdown.MarkdownRenderer
import com.example.model.NoteColors
import com.example.ui.components.BacklinksPanel
import com.example.ui.components.ColorPickerRow
import com.example.ui.components.EmojiPickerSheet
import com.example.ui.components.MarkdownToolbar
import com.example.ui.components.WikiLinkPickerDialog

enum class EditorTab(val label: String) {
    EDIT(tr("Edit")),
    PREVIEW(tr("Preview")),
    SPLIT(tr("Live Split"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    initialNote: NoteEntity?,
    allNotes: List<NoteEntity>,
    backlinks: List<com.example.data.BacklinkItem>,
    onSaveNote: (NoteEntity) -> Unit,
    saveStatus: com.example.data.SaveStatus = com.example.data.SaveStatus.Idle,
    onDeleteNote: (NoteEntity) -> Unit,
    onTogglePin: (NoteEntity) -> Unit,
    onToggleArchive: (NoteEntity) -> Unit,
    onWikiLinkClick: (String) -> Unit,
    onBack: () -> Unit,
    onOpenInGraph: ((Long) -> Unit)? = null,
    // Ink annotations over this note (canvas package). noteInkJson is null while the layer is
    // still loading; the annotate toggle appears only after it arrives. onSaveNoteInk persists it.
    noteInkJson: String? = null,
    onSaveNoteInk: (Long, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    BackHandler {
        onBack()
    }

    var id by remember { mutableStateOf(initialNote?.id ?: 0L) }
    var title by remember { mutableStateOf(initialNote?.title ?: "") }
    val initialSplit = remember { com.example.ui.components.NoteStyle.split(initialNote?.content ?: "") }
    var contentValue by remember {
        mutableStateOf(TextFieldValue(initialSplit.second))
    }
    var emoji by remember { mutableStateOf(initialNote?.emoji ?: "📝") }
    var colorHex by remember { mutableStateOf(initialNote?.colorHex ?: "#202124") }
    var bannerColor by remember { mutableStateOf(initialNote?.bannerColor) }
    var isPinned by remember { mutableStateOf(initialNote?.isPinned ?: false) }
    var tagsText by remember { mutableStateOf(initialNote?.tags ?: "") }

    var selectedTab by remember { mutableStateOf(EditorTab.EDIT) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showWikiLinkDialog by remember { mutableStateOf(false) }
    var showBacklinks by remember { mutableStateOf(false) }
    val uiPrefs = LocalContext.current.getSharedPreferences("omninote_ui", android.content.Context.MODE_PRIVATE)
    // Typewriter is a per-note choice: set only when the note was made with Create > Typewriter, or toggled on in this note.
    val startTypewriter = remember {
        val fresh = (initialNote?.id ?: 0L) == 0L && (initialNote?.content ?: "").isBlank()
        val flag = uiPrefs.getBoolean("typewriter_new_note", false)
        if (flag) uiPrefs.edit().remove("typewriter_new_note").apply()
        fresh && flag
    }
    var noteStyle by remember { mutableStateOf(if (startTypewriter && initialSplit.first.tw == 0) initialSplit.first.copy(tw = 1) else initialSplit.first) }
    var typewriterMode by rememberSaveable { mutableStateOf(initialSplit.first.tw > 0 || startTypewriter) }
    var typewriterMachine by rememberSaveable { mutableStateOf(uiPrefs.getBoolean("typewriter_machine", true)) }
    var typewriterDark by rememberSaveable { mutableStateOf(uiPrefs.getBoolean("typewriter_dark", false)) }
    var typewriterPaper by rememberSaveable { mutableStateOf(uiPrefs.getInt("typewriter_paper", 0)) }
    var typewriterSound by rememberSaveable { mutableStateOf(uiPrefs.getBoolean("typewriter_sound", true)) }
    // Ink annotations: drawing stays gated until the layer is loaded and never happens while stale.
    var annotateMode by rememberSaveable { mutableStateOf(false) }
    var inkContentWidthPx by remember(id) { mutableIntStateOf(0) }
    var inkBaselineFp by remember(id) { mutableStateOf<String?>(null) }
    val inkConfiguration = LocalConfiguration.current
    val inkFingerprint = remember(contentValue.text, noteStyle.font, noteStyle.size, inkContentWidthPx, inkConfiguration.fontScale) {
        noteInkFingerprint(contentValue.text, noteStyle.font, noteStyle.size, inkContentWidthPx, inkConfiguration.fontScale)
    }
    val inkTools = com.example.ui.canvas.rememberNoteInkTools()
    // Drawing mode: drop the keyboard and focus, and keep it away while the overlay is active.
    val inkFocus = androidx.compose.ui.platform.LocalFocusManager.current
    val inkKeyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(annotateMode) {
        if (annotateMode) { inkFocus.clearFocus(force = true); inkKeyboard?.hide() }
    }
    val ink = if (id != 0L && noteInkJson != null && inkContentWidthPx > 0) {
        com.example.ui.canvas.rememberNoteInkState(id, noteInkJson ?: "", inkFingerprint) { json -> onSaveNoteInk(id, json) }
    } else null
    LaunchedEffect(ink) { if (ink != null) inkBaselineFp = inkFingerprint }
    // Live drift: editing text or changing font/size/width under existing ink flags it immediately,
    // not just on reopen. Drawing and erasing stay blocked until the user keeps or clears the layer.
    val inkStaleLive = ink != null && ink.strokes.isNotEmpty() &&
        (ink.stale || (inkBaselineFp != null && inkBaselineFp != inkFingerprint))
    val inkOverlaySlot: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = ink?.let { state ->
        {
            com.example.ui.canvas.NoteInkOverlay(
                state,
                active = annotateMode && !inkStaleLive,
                tools = inkTools,
                modifier = Modifier.matchParentSize()
            )
        }
    }
    // With the keyboard open in typewriter mode, hide the tabs and switches so the paper keeps several lines.
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val twLandscape = typewriterMode && androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var twOptionsOpen by rememberSaveable { mutableStateOf(false) }
    val compactTyping = (imeOpen || twLandscape) && typewriterMode && selectedTab == EditorTab.EDIT
    // Full-screen typewriter: the paper and the machine take the whole screen; the app bar, tabs and
    // switches collapse into a tiny bar. "More" brings the normal chrome back until "Full screen" is tapped.
    var twChrome by rememberSaveable { mutableStateOf(false) }
    val twFull = typewriterMode && selectedTab == EditorTab.EDIT && !twChrome && !annotateMode

    val isDark = isSystemInDarkTheme()
    val currentSurfaceColor = NoteColors.getColorForHex(colorHex, isDark)
    val accentColor = NoteColors.getAccentForHex(colorHex)

    // Auto-save debounced or on change
    fun persistCurrentState() {
        val noteToSave = NoteEntity(
            id = id,
            title = title.ifBlank { "Untitled" },
            content = com.example.ui.components.NoteStyle.join(noteStyle, contentValue.text),
            emoji = emoji,
            colorHex = colorHex,
            bannerColor = bannerColor,
            isPinned = isPinned,
            tags = tagsText,
            updatedAt = System.currentTimeMillis()
        )
        onSaveNote(noteToSave)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(if (typewriterMode && selectedTab == EditorTab.EDIT) twPaperFor(typewriterDark, typewriterPaper).page else Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("note_editor_screen"),
        containerColor = currentSurfaceColor,
        topBar = {
            if (twFull) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).testTag("typewriter_minimal_bar")
                ) {
                    IconButton(onClick = { persistCurrentState(); onBack() }, modifier = Modifier.size(40.dp).testTag("editor_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"), tint = twPaperFor(typewriterDark, typewriterPaper).ink)
                    }
                    if (saveStatus == com.example.data.SaveStatus.Failed) {
                        Text(tr("Not saved"), color = Color(0xFFEF4444), style = MaterialTheme.typography.labelSmall, modifier = Modifier.testTag("save_status_label"))
                    }
                    Spacer(Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = { twOptionsOpen = true }, modifier = Modifier.testTag("typewriter_options_handle")) {
                        Text(tr("Options"), color = twPaperFor(typewriterDark, typewriterPaper).ink)
                    }
                    androidx.compose.material3.TextButton(onClick = { twChrome = true }, modifier = Modifier.testTag("typewriter_more_handle")) {
                        Text(tr("More"), color = twPaperFor(typewriterDark, typewriterPaper).ink)
                    }
                }
            } else Column {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(
                        onClick = {
                            persistCurrentState()
                            onBack()
                        },
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Back"),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    // Pin toggle
                    IconButton(
                        onClick = {
                            isPinned = !isPinned
                            persistCurrentState()
                        },
                        modifier = Modifier.testTag("editor_pin_button")
                    ) {
                        Icon(
                            imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (isPinned) tr("Unpin") else tr("Pin"),
                            tint = if (isPinned) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Color picker toggle
                    IconButton(
                        onClick = { showColorPicker = !showColorPicker },
                        modifier = Modifier.testTag("editor_color_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = tr("Change color"),
                            tint = accentColor
                        )
                    }
                    // Backlinks button
                    IconButton(
                        onClick = { showBacklinks = !showBacklinks },
                        modifier = Modifier.testTag("editor_backlinks_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = tr("Obsidian Backlinks"),
                            tint = if (backlinks.isNotEmpty()) Color(0xFF818CF8) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Ink annotations over this note (only once the layer finished loading)
                    if (ink != null) {
                        IconButton(
                            onClick = { annotateMode = !annotateMode },
                            modifier = Modifier.testTag("editor_annotate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Draw,
                                contentDescription = tr("Note annotations"),
                                tint = if (annotateMode) Color(0xFFB4A7D6) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    // Graph View button
                    if (onOpenInGraph != null && initialNote != null && initialNote.id != 0L) {
                        IconButton(
                            onClick = {
                                persistCurrentState()
                                onOpenInGraph(initialNote.id)
                            },
                            modifier = Modifier.testTag("editor_graph_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hub,
                                contentDescription = tr("View in Graph"),
                                tint = Color(0xFF818CF8)
                            )
                        }
                    }
                    // Delete note
                    if (initialNote != null && initialNote.id != 0L) {
                        IconButton(
                            onClick = {
                                onDeleteNote(initialNote)
                                onBack()
                            },
                            modifier = Modifier.testTag("editor_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = tr("Move to Trash"),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = currentSurfaceColor
                )
            )
            // Status sits on its own line so it stays readable next to many toolbar actions on narrow screens.
            if (!annotateMode && (!compactTyping || saveStatus == com.example.data.SaveStatus.Failed)) Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 20.dp, bottom = 4.dp)
            ) {
                val statusColor = when (saveStatus) {
                    com.example.data.SaveStatus.Failed -> Color(0xFFEF4444)
                    com.example.data.SaveStatus.Saving -> Color(0xFFF59E0B)
                    else -> Color(0xFF10B981)
                }
                Box(modifier = Modifier.size(10.dp).background(statusColor, CircleShape))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when (saveStatus) {
                        com.example.data.SaveStatus.Saved -> tr("Saved on this device")
                        com.example.data.SaveStatus.Saving -> tr("Saving...")
                        com.example.data.SaveStatus.Failed -> tr("Not saved")
                        com.example.data.SaveStatus.Idle -> tr("Local note")
                    },
                    modifier = Modifier.testTag("save_status_label"),
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
            }
            // The note changed under the ink: never show circles around possibly wrong words silently.
            if (inkStaleLive && ink != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .testTag("ink_stale_banner")
                ) {
                    Text(
                        text = tr("Text changed since these annotations were drawn."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    androidx.compose.material3.TextButton(onClick = {
                        ink.keepPositions()
                        inkBaselineFp = inkFingerprint
                    }, modifier = Modifier.testTag("ink_stale_keep")) { Text(tr("Show anyway")) }
                    androidx.compose.material3.TextButton(onClick = {
                        ink.clear()
                        inkBaselineFp = inkFingerprint
                    }, modifier = Modifier.testTag("ink_stale_clear")) { Text(tr("Clear")) }
                }
            }
            }
        },
        bottomBar = {
            Column {
            if (!annotateMode && selectedTab != EditorTab.PREVIEW && !(typewriterMode && selectedTab == EditorTab.EDIT)) {
                MarkdownToolbar(
                    onInsertText = { prefix, suffix ->
                        val text = contentValue.text
                        val selection = contentValue.selection
                        val selectedText = text.substring(selection.start, selection.end)
                        val newText = text.replaceRange(
                            selection.start,
                            selection.end,
                            "$prefix$selectedText$suffix"
                        )
                        val newCursor = selection.start + prefix.length + selectedText.length
                        contentValue = TextFieldValue(
                            text = newText,
                            selection = TextRange(newCursor)
                        )
                        persistCurrentState()
                    },
                    onOpenWikiLinkPicker = {
                        showWikiLinkDialog = true
                    }
                )
            }
            if (annotateMode && ink != null) {
                com.example.ui.canvas.NoteInkCompactToolbar(ink, inkTools)
            }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Color picker expansion row
            if (showColorPicker) {
                ColorPickerRow(
                    selectedHex = colorHex,
                    onSelectColor = {
                        colorHex = it
                        persistCurrentState()
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            }

            // Mode Tabs: Edit | Preview | Split
            if (!compactTyping && !annotateMode && !twFull) {
            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = currentSurfaceColor,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                EditorTab.values().forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = {
                            selectedTab = tab
                            persistCurrentState()
                        },
                        text = {
                            Text(
                                text = tr(tab.label),
                                fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        icon = {
                            when (tab) {
                                EditorTab.EDIT -> Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                EditorTab.PREVIEW -> Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                EditorTab.SPLIT -> Icon(Icons.Default.VerticalSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        },
                        modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Optional typewriter writing mode (normal markdown editing stays the default).
            if (selectedTab == EditorTab.EDIT) {
                if (!twLandscape && !twFull) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = tr("Typewriter paper"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                    if (typewriterMode) androidx.compose.material3.TextButton(onClick = { twChrome = false }, modifier = Modifier.testTag("typewriter_full_screen")) { Text(tr("Full screen")) }
                    Switch(
                        checked = typewriterMode,
                        onCheckedChange = {
                            typewriterMode = it
                            noteStyle = noteStyle.copy(tw = if (it) 1 else 0)
                            persistCurrentState()
                        },
                        modifier = Modifier.testTag("typewriter_toggle")
                    )
                    }
                }
                if (typewriterMode && !twLandscape && !twFull) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { twOptionsOpen = !twOptionsOpen }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("typewriter_options_header"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("Typewriter options (machine, sound, paper, lamp)"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = tr("Show"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (typewriterMode && twOptionsOpen && !twLandscape) {
                    androidx.compose.material3.ModalBottomSheet(
                        onDismissRequest = { twOptionsOpen = false },
                        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tr("Typewriter options (machine, sound, paper, lamp)"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        androidx.compose.material3.TextButton(onClick = { twOptionsOpen = false }, modifier = Modifier.testTag("typewriter_options_done")) { Text(tr("Done")) }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("Typewriter machine"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = typewriterMachine,
                            onCheckedChange = {
                                typewriterMachine = it
                                uiPrefs.edit().putBoolean("typewriter_machine", it).apply()
                            },
                            modifier = Modifier.testTag("typewriter_machine_toggle")
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("Typing sound"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = typewriterSound,
                            onCheckedChange = {
                                typewriterSound = it
                                uiPrefs.edit().putBoolean("typewriter_sound", it).apply()
                            },
                            modifier = Modifier.testTag("typewriter_sound_toggle")
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = tr("Paper"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TW_PAPERS.forEachIndexed { i, p ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(p.page)
                                    .border(if (!typewriterDark && typewriterPaper == i) 3.dp else 1.dp, if (!typewriterDark && typewriterPaper == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                    .clickable {
                                        typewriterPaper = i
                                        typewriterDark = false
                                        uiPrefs.edit().putInt("typewriter_paper", i).putBoolean("typewriter_dark", false).apply()
                                    }
                                    .semantics { contentDescription = tr("Paper ${p.name}") }
                                    .testTag("typewriter_paper_$i")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                noteStyle = noteStyle.copy(tw = if (noteStyle.tw == 2) 1 else 2)
                                persistCurrentState()
                            }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("Swinging lamp"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = noteStyle.tw == 2,
                            onCheckedChange = {
                                noteStyle = noteStyle.copy(tw = if (it) 2 else 1)
                                persistCurrentState()
                            },
                            modifier = Modifier.testTag("typewriter_lamp_toggle")
                        )
                    }
                    }
                    }
                }
            }

            }
            // Main Editor Body
            when (selectedTab) {
                EditorTab.EDIT -> {
                    if (typewriterMode) {
                        TypewriterPaperView(
                            title = title,
                            onTitleChange = { title = it; persistCurrentState() },
                            contentValue = contentValue,
                            onContentChange = { contentValue = it; persistCurrentState() },
                            machine = typewriterMachine,
                            lamp = noteStyle.tw == 2,
                            paperIdx = typewriterPaper,
                            sound = typewriterSound,
                    dark = typewriterDark,
                    onToggleDark = {
                        typewriterDark = !typewriterDark
                        uiPrefs.edit().putBoolean("typewriter_dark", typewriterDark).apply()
                    }
                        )
                    } else EditContentView(
                        title = title,
                        onTitleChange = {
                            title = it
                            persistCurrentState()
                        },
                        emoji = emoji,
                        onEmojiClick = { showEmojiPicker = true },
                        tagsText = tagsText,
                        onTagsChange = {
                            tagsText = it
                            persistCurrentState()
                        },
                        contentValue = contentValue,
                        noteStyle = noteStyle,
                        onStyleChange = { noteStyle = it; persistCurrentState() },
                        onContentChange = {
                            contentValue = it
                            persistCurrentState()
                        },
                        showBacklinks = showBacklinks,
                        backlinks = backlinks,
                        onSelectBacklink = { noteId ->
                            persistCurrentState()
                            onWikiLinkClick(allNotes.find { it.id == noteId }?.title ?: "")
                        },
                        contentOverlay = inkOverlaySlot,
                        onContentWidth = { inkContentWidthPx = it },
                        annotating = annotateMode
                    )
                }
                EditorTab.PREVIEW -> {
                    PreviewContentView(
                        title = title,
                        emoji = emoji,
                        tagsText = tagsText,
                        content = contentValue.text,
                        onToggleTask = { lineIndex ->
                            val lines = contentValue.text.lines().toMutableList()
                            if (lineIndex in lines.indices) {
                                val line = lines[lineIndex]
                                val uncheckedRegex = Regex("""^(\s*[-*+]\s+)\[\s\]\s+(.*)$""")
                                val checkedRegex = Regex("""^(\s*[-*+]\s+)\[[xX]\]\s+(.*)$""")
                                val newLine = when {
                                    uncheckedRegex.matches(line) -> {
                                        val match = uncheckedRegex.find(line)!!
                                        "${match.groupValues[1]}[x] ${match.groupValues[2]}"
                                    }
                                    checkedRegex.matches(line) -> {
                                        val match = checkedRegex.find(line)!!
                                        "${match.groupValues[1]}[ ] ${match.groupValues[2]}"
                                    }
                                    else -> line
                                }
                                lines[lineIndex] = newLine
                                contentValue = TextFieldValue(lines.joinToString("\n"))
                                persistCurrentState()
                            }
                        },
                        onWikiLinkClick = { linkTitle ->
                            persistCurrentState()
                            onWikiLinkClick(linkTitle)
                        },
                        showBacklinks = showBacklinks,
                        backlinks = backlinks,
                        onSelectBacklink = { noteId ->
                            persistCurrentState()
                            onWikiLinkClick(allNotes.find { it.id == noteId }?.title ?: "")
                        }
                    )
                }
                EditorTab.SPLIT -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f)) {
                            EditContentView(
                                title = title,
                                onTitleChange = { title = it; persistCurrentState() },
                                emoji = emoji,
                                onEmojiClick = { showEmojiPicker = true },
                                tagsText = tagsText,
                                onTagsChange = { tagsText = it; persistCurrentState() },
                                contentValue = contentValue,
                                onContentChange = { contentValue = it; persistCurrentState() },
                                showBacklinks = false,
                                backlinks = emptyList(),
                                onSelectBacklink = {},
                                contentOverlay = inkOverlaySlot,
                                onContentWidth = { inkContentWidthPx = it }
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.primary, thickness = 2.dp)
                        Box(modifier = Modifier.weight(1f)) {
                            PreviewContentView(
                                title = title,
                                emoji = emoji,
                                tagsText = tagsText,
                                content = contentValue.text,
                                onToggleTask = { lineIndex ->
                                    val lines = contentValue.text.lines().toMutableList()
                                    if (lineIndex in lines.indices) {
                                        val line = lines[lineIndex]
                                        val unchecked = Regex("""^(\s*[-*+]\s+)\[\s\]\s+(.*)$""")
                                        val checked = Regex("""^(\s*[-*+]\s+)\[[xX]\]\s+(.*)$""")
                                        val newLine = when {
                                            unchecked.matches(line) -> "${unchecked.find(line)!!.groupValues[1]}[x] ${unchecked.find(line)!!.groupValues[2]}"
                                            checked.matches(line) -> "${checked.find(line)!!.groupValues[1]}[ ] ${checked.find(line)!!.groupValues[2]}"
                                            else -> line
                                        }
                                        lines[lineIndex] = newLine
                                        contentValue = TextFieldValue(lines.joinToString("\n"))
                                        persistCurrentState()
                                    }
                                },
                                onWikiLinkClick = { linkTitle ->
                                    persistCurrentState()
                                    onWikiLinkClick(linkTitle)
                                },
                                showBacklinks = showBacklinks,
                                backlinks = backlinks,
                                onSelectBacklink = { noteId ->
                                    persistCurrentState()
                                    onWikiLinkClick(allNotes.find { it.id == noteId }?.title ?: "")
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal Emoji Picker Sheet
    if (showEmojiPicker) {
        EmojiPickerSheet(
            onSelectEmoji = {
                emoji = it
                persistCurrentState()
            },
            onDismiss = { showEmojiPicker = false }
        )
    }

    // Modal WikiLink Picker Dialog
    if (showWikiLinkDialog) {
        WikiLinkPickerDialog(
            availableNotes = allNotes,
            onSelectNoteTitle = { targetTitle ->
                val linkTag = "[[$targetTitle]]"
                val text = contentValue.text
                val sel = contentValue.selection
                val newText = text.replaceRange(sel.start, sel.end, linkTag)
                contentValue = TextFieldValue(
                    text = newText,
                    selection = TextRange(sel.start + linkTag.length)
                )
                persistCurrentState()
            },
            onDismiss = { showWikiLinkDialog = false }
        )
    }
}

@Composable
internal fun EditContentView(
    title: String,
    onTitleChange: (String) -> Unit,
    emoji: String,
    onEmojiClick: () -> Unit,
    tagsText: String,
    onTagsChange: (String) -> Unit,
    contentValue: TextFieldValue,
    onContentChange: (TextFieldValue) -> Unit,
    noteStyle: com.example.ui.components.NoteStyle = com.example.ui.components.NoteStyle(),
    onStyleChange: (com.example.ui.components.NoteStyle) -> Unit = {},
    showBacklinks: Boolean,
    backlinks: List<com.example.data.BacklinkItem>,
    onSelectBacklink: (Long) -> Unit,
    // Optional ink overlay drawn inside the content box (same scroll container as the text).
    contentOverlay: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
    onContentWidth: (Int) -> Unit = {},
    // Ink drawing mode: hide metadata and formatting rows so the text keeps its viewport.
    annotating: Boolean = false
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = if (annotating) 4.dp else 16.dp)
    ) {
        // Notion Page Icon + Title Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .testTag("editor_emoji_button")
            ) {
                IconButton(onClick = onEmojiClick) {
                    Text(text = emoji, fontSize = 24.sp)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            TextField(
                value = title,
                onValueChange = onTitleChange,
                placeholder = {
                    Text(
                        tr("Note Title..."),
                        fontWeight = FontWeight.Bold,
                        fontSize = noteStyle.titleSizeSp.sp,
                        fontFamily = noteStyle.fontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                },
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = noteStyle.titleSizeSp.sp, fontFamily = noteStyle.fontFamily ?: FontFamily.Default, textDirection = androidx.compose.ui.text.style.TextDirection.Content, textAlign = androidx.compose.ui.text.style.TextAlign.Start),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                singleLine = false,
                maxLines = 3,
                modifier = Modifier
                    .weight(1f)
                    .testTag("note_title_input")
            )
        }

        if (!annotating) {
        // Tags bar
        TextField(
            value = tagsText,
            onValueChange = onTagsChange,
            placeholder = { Text(tr("Tags (e.g. work, ideas, obsidian)"), fontSize = 13.sp) },
            textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.secondary),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .testTag("note_tags_input")
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        Spacer(modifier = Modifier.height(12.dp))
        }

        // Per-note task progress, only when this note has checkbox tasks. Shared parser: TaskStats.of.
        com.example.ui.components.TaskStats.of(contentValue.text)?.let { stats ->
            com.example.ui.components.TaskProgressCard(stats)
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (!annotating) {
        com.example.ui.components.NoteStyleEntry(style = noteStyle, onChange = onStyleChange)
        Spacer(modifier = Modifier.height(6.dp))
        }
        // Raw Markdown text editor, on the chosen page background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp)
                .clip(RoundedCornerShape(12.dp))
                .noteBackground(noteStyle.background)
                .onSizeChanged { onContentWidth(it.width) }
        ) {
        TextField(
            value = contentValue,
            onValueChange = onContentChange,
            readOnly = annotating,
            placeholder = {
                Text(
                    "Write in markdown...\nUse # for headers\n- [ ] for checklists\n[[Note Title]] for Obsidian links\n> 💡 for Notion callouts",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp
                )
            },
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = noteStyle.fontFamily ?: FontFamily.Monospace,
                lineHeight = (noteStyle.fontSizeSp * 1.5f).sp,
                textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                fontSize = noteStyle.fontSizeSp.sp,
                color = noteStyle.textColor ?: MaterialTheme.colorScheme.onSurface
            ),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxWidth()
                .testTag("note_content_input")
        )
        contentOverlay?.invoke(this)
        }

        if (showBacklinks) {
            Spacer(modifier = Modifier.height(24.dp))
            BacklinksPanel(
                currentNoteTitle = title,
                backlinks = backlinks,
                onSelectBacklink = onSelectBacklink
            )
        }
    }
}

@Composable
private fun PreviewContentView(
    title: String,
    emoji: String,
    tagsText: String,
    content: String,
    onToggleTask: (Int) -> Unit,
    onWikiLinkClick: (String) -> Unit,
    showBacklinks: Boolean,
    backlinks: List<com.example.data.BacklinkItem>,
    onSelectBacklink: (Long) -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
            .testTag("note_preview_view")
    ) {
        // Render Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Text(text = emoji, fontSize = 28.sp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title.ifBlank { "Untitled Note" },
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
            )
        }

        if (tagsText.isNotBlank()) {
            Row(modifier = Modifier.padding(bottom = 12.dp)) {
                tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.15f),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFF59E0B),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), modifier = Modifier.padding(bottom = 12.dp))

        // Render Markdown Blocks
        MarkdownRenderer(
            content = content,
            onToggleTask = onToggleTask,
            onWikiLinkClick = onWikiLinkClick,
            onTagClick = { /* tag clicked in preview */ }
        )

        if (showBacklinks) {
            Spacer(modifier = Modifier.height(28.dp))
            BacklinksPanel(
                currentNoteTitle = title,
                backlinks = backlinks,
                onSelectBacklink = onSelectBacklink
            )
        }
    }
}


/**
 * Optional typewriter writing view, modelled on the typewriter notes reference: a flat
 * pink (or dark purple) page, monospace text, and a fixed guide bar at the typing line.
 * The line being typed always sits on the bar; finished lines move up as you write, like
 * paper feeding through a platen. It edits the same plain text as the normal editor, so
 * stored notes are unchanged, and the normal system keyboard is used.
 */
@Composable
internal fun TypewriterPaperView(
    title: String,
    onTitleChange: (String) -> Unit,
    contentValue: TextFieldValue,
    onContentChange: (TextFieldValue) -> Unit,
    machine: Boolean = false,
    lamp: Boolean = false,
    paperIdx: Int = 0,
    sound: Boolean = false,
    dark: Boolean = false,
    onToggleDark: () -> Unit = {}
) {
    val paper = twPaperFor(dark, paperIdx)
    val pageColor = paper.page
    val ink = paper.ink
    val barColor = paper.bar
    val pillColor = paper.pill
    val sounds = remember { TypeSounds() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { sounds.release() } }
    val onTyped: (TextFieldValue) -> Unit = { nv ->
        if (sound && nv.text.length > contentValue.text.length) {
            when (nv.text.getOrNull(nv.selection.start - 1)) { '\n' -> sounds.ding(); ' ' -> sounds.space(); else -> sounds.click() }
        }
        onContentChange(nv)
    }
    val text = contentValue.text
    val cursor = contentValue.selection.start.coerceIn(0, text.length)
    val lineCount = text.count { it == '\n' }
    val context = LocalContext.current
    val reduceMotion = remember {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    val scrollState = rememberScrollState()
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    // Strike feel: each typed character gives the sheet a tiny downward knock that settles back (off with remove-animations).
    val strike = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(text.length) {
        if (!reduceMotion && text.isNotEmpty()) {
            strike.snapTo(1f)
            strike.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 900f))
        }
    }
    // Geometry follows the text line height (26.sp), so the guide bar stays aligned when the user scales fonts.
    val lineHeightDp = with(LocalDensity.current) { 26.sp.toDp() }
    val lineHeightPx = with(LocalDensity.current) { lineHeightDp.toPx() }

    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize().background(pageColor)) {
        // Machine share grounded in JR's reference clip: its keys/ribbon occupy ~45% of the visible
        // screen there. With the system keyboard open (adjustResize shrinks maxHeight) that lands near
        // 40% of the remaining app area; when the keyboard is closed the cap keeps more paper visible.
        // The mechanism (ribbon, typebars, basket) is about a quarter of the area, like the reference frame.
        val machineHeight = (maxHeight * 0.26f).coerceIn(84.dp, 150.dp)
        if (paper.texture) {
            // Generated paper tile (fibres, stains, grain) under the ruled grid; worn brown edges on top.
            val paperBmp = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.tw_paper)
            val paperBrush = remember(paperBmp) { androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(paperBmp, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated)) }
            Canvas(modifier = Modifier.matchParentSize()) {
                drawRect(paperBrush, alpha = 0.3f)
                drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0x558B5A2B), Color(0x00000000), Color(0x00000000), Color(0x448B5A2B))))
                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x338B5A2B), Color(0x00000000), Color(0x00000000), Color(0x22000000))))
                // Deterministic fiber texture so the aged sheet does not shimmer between frames.
                val rng = kotlin.random.Random(42)
                val fiber = Color(0xFF8B6B3A)
                // Faint ruled grid and a red margin line, as on the reference sheet (static, not per-frame random).
                val gridStep = 26.sp.toPx()
                var gy = gridStep
                while (gy < size.height) { drawLine(Color(0xFF8B6B3A).copy(alpha = 0.07f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f); gy += gridStep }
                var gx = gridStep
                while (gx < size.width) { drawLine(Color(0xFF8B6B3A).copy(alpha = 0.05f), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f); gx += gridStep }
                drawLine(Color(0xFFC0392B).copy(alpha = 0.25f), Offset(size.width * 0.12f, 0f), Offset(size.width * 0.12f, size.height), strokeWidth = 1.5f)
                repeat(110) {
                    val x = rng.nextFloat() * size.width
                    val y = rng.nextFloat() * size.height
                    val len = 6f + rng.nextFloat() * 16f
                    val a = rng.nextFloat() * 6.2832f
                    drawLine(
                        fiber.copy(alpha = 0.05f),
                        Offset(x, y),
                        Offset(x + len * Math.cos(a.toDouble()).toFloat(), y + len * Math.sin(a.toDouble()).toFloat()),
                        strokeWidth = 1f
                    )
                }
                repeat(45) {
                    drawCircle(
                        fiber.copy(alpha = 0.045f),
                        1f + rng.nextFloat() * 2.2f,
                        Offset(rng.nextFloat() * size.width, rng.nextFloat() * size.height)
                    )
                }
            }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = TW_FONT,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = ink
                    ),
                    cursorBrush = SolidColor(ink),
                    decorationBox = { inner ->
                        Box {
                            if (title.isEmpty()) {
                                Text(
                                    text = tr("TITLE"),
                                    style = TextStyle(
                                        fontFamily = TW_FONT,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        color = ink.copy(alpha = 0.35f)
                                    )
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("typewriter_title_input")
                )
                Text(
                    text = "${text.length}",
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = ink.copy(alpha = 0.6f)),
                    modifier = Modifier.padding(horizontal = 10.dp).testTag("typewriter_counter")
                )
                Text(
                    text = if (dark) tr("Light") else tr("Dark"),
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = ink),
                    modifier = Modifier
                        .background(ink.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .androidxClickable(onToggleDark)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("typewriter_theme_toggle")
                )
            }
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("typewriter_paper")
            ) {
                val boxHeight = maxHeight
                val barY = lineHeightDp * kotlin.math.floor((boxHeight * (if (boxHeight < 360.dp) 0.62f else 0.45f)) / lineHeightDp)
                val topPad = (barY - lineHeightDp).coerceAtLeast(0.dp)
                val cursorLineTop = layoutResult?.let {
                    val line = it.getLineForOffset(cursor.coerceAtMost(it.layoutInput.text.length))
                    it.getLineTop(line)
                } ?: 0f
                val targetScroll = cursorLineTop.toInt()
                LaunchedEffect(targetScroll, layoutResult) {
                    if (reduceMotion) scrollState.scrollTo(targetScroll)
                    else scrollState.animateScrollTo(targetScroll, tween(durationMillis = 140))
                }
                // Full-width guide bar with the carriage knob in the middle, just under the typing line, like the
                // reference reel. Drawn before the text so letters always pass over it and stay readable; it never scrolls.
                TypewriterCarriageBar(
                    column = cursor - (text.lastIndexOf('\n', cursor - 1) + 1),
                    lineCount = lineCount,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.padding(top = barY + 2.dp, start = 3.dp, end = 3.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationY = strike.value * 1.6f * density }
                        .verticalScroll(scrollState)
                        .padding(horizontal = 22.dp)
                ) {
                    Spacer(modifier = Modifier.height(topPad))
                    BasicTextField(
                        value = contentValue,
                        onValueChange = onTyped,
                        onTextLayout = { layoutResult = it },
                        textStyle = TextStyle(
                            fontFamily = TW_FONT,
                            fontSize = 16.sp,
                            lineHeight = 26.sp,
                            color = ink
                        ),
                        cursorBrush = SolidColor(ink),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("typewriter_input")
                    )
                    Spacer(modifier = Modifier.height((boxHeight - barY + 40.dp).coerceAtLeast(0.dp)))
                }
                // Soft fade so a line scrolled under the title is never cut in half.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(pageColor, pageColor.copy(alpha = 0f))))
                )
            }
            if (machine) {
                TypewriterMachineView(
                    charCount = text.length,
                    lastChar = if (cursor > 0) text[cursor - 1] else ' ',
                    lineCount = lineCount,
                    column = cursor - (text.lastIndexOf('\n', cursor - 1) + 1),
                    reduceMotion = reduceMotion,
                    modifier = Modifier.padding(horizontal = 6.dp),
                    height = machineHeight
                )
            }
        }
        if (lamp) TypewriterLamp(reduceMotion = reduceMotion)
    }
}

/** Paper colours for the typewriter page. The last entry of the dark set is used by the Dark switch. */
private data class TwPaper(val name: String, val page: Color, val ink: Color, val bar: Color, val pill: Color, val texture: Boolean = false)

private val TW_PAPERS = listOf(
    TwPaper("Pink", Color(0xFFF2D9E6), Color(0xFF3A2A3F), Color(0xFF2B2230), Color(0xFFF7EAF1)),
    TwPaper("Cream", Color(0xFFF6EBD0), Color(0xFF3B3020), Color(0xFF2F2619), Color(0xFFFBF3E0)),
    TwPaper("Mint", Color(0xFFD9EFE0), Color(0xFF1F3A2C), Color(0xFF1B2F25), Color(0xFFEAF8EE)),
    TwPaper("Sky", Color(0xFFD8E8F7), Color(0xFF1F3350), Color(0xFF1A2940), Color(0xFFEAF3FC)),
    TwPaper("Lavender", Color(0xFFE3D8F3), Color(0xFF30224A), Color(0xFF261C3A), Color(0xFFF1EAFB)),
    TwPaper("Aged", Color(0xFFF4E8CE), Color(0xFF3B3020), Color(0xFF2F2619), Color(0xFFFAF1DC), texture = true)
)
private val TW_DARK = TwPaper("Night", Color(0xFF211A2E), Color(0xFFE6DDF2), Color(0xFF0C0813), Color(0xFF8E7BB0))

private fun twPaperFor(dark: Boolean, idx: Int): TwPaper = if (dark) TW_DARK else TW_PAPERS[idx.coerceIn(0, TW_PAPERS.lastIndex)]

/** Real typewriter face for the paper. Glyphs it does not have (Arabic, emoji) fall back to the system font. */
private val TW_FONT = FontFamily(Font(R.font.special_elite_regular))

/** Typing sounds made in code (no audio files): a short key click and a bell for a new line. Silent if audio is unavailable. */
private class TypeSounds {
    // Three key-strike variants (pitch and weight differ), a spacebar thunk and a carriage return:
    // ratchet slide, then the bell. All generated in code, no audio files, no network.
    private val clicks = listOf(strike(150.0, 7, 0.9f), strike(185.0, 11, 0.8f), strike(130.0, 13, 1.0f)).map { build(it) }
    private val space = build(strike(95.0, 5, 1.2f, 55))
    private val ret = build(returnPcm())
    private var n = 0
    private fun strike(freq: Double, seed: Long, gain: Float, ms: Int = 38): ShortArray {
        val rate = 22050
        val len = rate * ms / 1000
        val rnd = java.util.Random(seed)
        return ShortArray(len) { i ->
            val t = i / rate.toFloat()
            val noise = (rnd.nextFloat() * 2f - 1f) * Math.exp((-t / 0.0035f).toDouble()).toFloat()
            val thump = Math.sin(2.0 * Math.PI * freq * t).toFloat() * Math.exp((-t / 0.013f).toDouble()).toFloat()
            val clack = Math.sin(2.0 * Math.PI * 1900.0 * t).toFloat() * Math.exp((-t / 0.002f).toDouble()).toFloat()
            ((noise * 0.5f + thump * 0.5f + clack * 0.25f) * gain * 20000f).toInt().coerceIn(-32000, 32000).toShort()
        }
    }
    private fun returnPcm(): ShortArray {
        val rate = 22050
        val slide = rate * 260 / 1000
        val total = slide + rate * 600 / 1000
        val rnd = java.util.Random(3)
        return ShortArray(total) { i ->
            val t = i / rate.toFloat()
            var v = 0f
            if (i < slide) {
                // Ratchet: a fast run of short ticks as the carriage slides back.
                val tick = (i % (rate / 70)) / rate.toFloat()
                v += (rnd.nextFloat() * 2f - 1f) * Math.exp((-tick / 0.0015f).toDouble()).toFloat() * 0.55f
                v += Math.sin(2.0 * Math.PI * 110.0 * t).toFloat() * 0.12f
            } else {
                val tb = (i - slide) / rate.toFloat()
                val env = Math.exp((-tb / 0.18f).toDouble()).toFloat()
                v += (Math.sin(2.0 * Math.PI * 2350.0 * tb) + 0.4 * Math.sin(2.0 * Math.PI * 4700.0 * tb)).toFloat() * env * 0.5f
            }
            (v * 18000f).toInt().coerceIn(-32000, 32000).toShort()
        }
    }
    private fun build(pcm: ShortArray): android.media.AudioTrack? = try {
        android.media.AudioTrack.Builder()
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                android.media.AudioFormat.Builder()
                    .setSampleRate(22050)
                    .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(android.media.AudioTrack.MODE_STATIC)
            .build().also { it.write(pcm, 0, pcm.size) }
    } catch (e: Throwable) { null }
    private fun play(t: android.media.AudioTrack?) {
        try { t?.let { it.stop(); it.reloadStaticData(); it.play() } } catch (e: Throwable) { }
    }
    fun click() { n = (n + 1) % clicks.size; play(clicks[n]) }
    fun space() = play(space)
    fun ding() = play(ret)
    fun release() { try { clicks.forEach { it?.release() }; space?.release(); ret?.release() } catch (e: Throwable) { } }
}

/** A lamp hanging from the top that swings gently and flickers; the warm light cone follows it. Still when animations are off. */
@Composable
private fun TypewriterLamp(reduceMotion: Boolean) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "lamp")
    val sway = t.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(3200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "sway"
    )
    val flick = t.animateFloat(
        initialValue = 0.9f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(2600, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "flick"
    )
    val angle = if (reduceMotion) 0f else sway.value * 9f
    val glow = if (reduceMotion) 0.9f else flick.value
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize().padding(top = 44.dp).testTag("typewriter_lamp")) {
        val w = size.width
        val cx = w * 0.8f
        rotate(degrees = angle, pivot = Offset(cx, 0f)) {
            val cord = 40.dp.toPx()
            val shadeY = cord + 10.dp.toPx()
            drawLine(Color(0xFF2B2230), Offset(cx, 0f), Offset(cx, cord), 2.dp.toPx())
            val cone = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx - 18.dp.toPx(), shadeY)
                lineTo(cx + 18.dp.toPx(), shadeY)
                lineTo(cx + w * 0.5f, size.height * 0.85f)
                lineTo(cx - w * 0.5f, size.height * 0.85f)
                close()
            }
            drawPath(
                cone,
                Brush.verticalGradient(
                    listOf(Color(0xFFFFD27A).copy(alpha = 0.26f * glow), Color.Transparent),
                    startY = shadeY, endY = size.height * 0.85f
                )
            )
            val shade = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx - 8.dp.toPx(), cord)
                lineTo(cx + 8.dp.toPx(), cord)
                lineTo(cx + 20.dp.toPx(), shadeY)
                lineTo(cx - 20.dp.toPx(), shadeY)
                close()
            }
            drawPath(shade, Color(0xFF3A2A3F))
            drawCircle(Color(0xFFFFE9A8).copy(alpha = glow), 5.dp.toPx(), Offset(cx, shadeY))
        }
    }
}

private fun Modifier.androidxClickable(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(onClick = onClick))

/**
 * What the ink layer of a note was drawn over: a hash of the text, the chosen font and size, the
 * content width bucket and the system font scale. Any of these changing can re-wrap the text, so the
 * stored ink turns stale until the user keeps or clears it (see NoteInkState).
 */
internal fun noteInkFingerprint(content: String, fontIndex: Int, sizeIndex: Int, contentWidthPx: Int, fontScale: Float): String {
    val digest = java.security.MessageDigest.getInstance("SHA-1").digest(content.toByteArray(Charsets.UTF_8))
    val hash = digest.joinToString("") { "%02x".format(it) }.take(16)
    val widthBucket = if (contentWidthPx <= 0) 0 else contentWidthPx / 24
    return hash + "|" + fontIndex + "|" + sizeIndex + "|" + widthBucket + "|" + "%.2f".format(java.util.Locale.US, fontScale)
}
