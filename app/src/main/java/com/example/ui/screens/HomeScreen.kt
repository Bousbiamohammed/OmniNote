package com.example.ui.screens

import com.example.LanguageDrawerItem
import androidx.compose.material.icons.filled.Settings
import com.example.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Badge
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.NoteEntity
import com.example.model.NoteColors
import com.example.ui.components.EnhancedSearchBar
import com.example.ui.components.KeepNoteCard
import com.example.ui.components.VaultSyncDialog
import com.example.ui.viewmodel.Screen
import com.example.ui.viewmodel.SearchScope
import com.example.ui.viewmodel.SearchSuggestion
import com.example.ui.viewmodel.ViewMode
import kotlinx.coroutines.launch

private var canvasTopScrollDone = false

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    notes: List<NoteEntity>,
    allActiveNotesCount: Int,
    archivedNotesCount: Int,
    trashedNotesCount: Int,
    pendingTasksCount: Int = 0,
    availableTags: List<String>,
    selectedTag: String?,
    selectedColor: String?,
    searchQuery: String,
    searchScope: SearchScope = SearchScope.ALL,
    suggestions: List<SearchSuggestion> = emptyList(),
    viewMode: ViewMode,
    currentScreen: Screen,
    onSelectNote: (Long) -> Unit,
    onCreateNote: () -> Unit,
    onCreateDailyNote: () -> Unit,
    onTogglePin: (NoteEntity) -> Unit,
    onToggleArchive: (NoteEntity) -> Unit,
    onDeleteNote: (NoteEntity) -> Unit,
    onSearchChange: (String) -> Unit,
    onScopeChange: (SearchScope) -> Unit = {},
    onSelectTag: (String?) -> Unit,
    onSelectColor: (String?) -> Unit,
    onClearAllFilters: () -> Unit = {},
    onToggleViewMode: () -> Unit,
    onOpenGraph: () -> Unit,
    onNavigateScreen: (Screen) -> Unit,
    canvasDocs: List<com.example.data.CanvasDocEntity> = emptyList(),
    onOpenCanvas: (com.example.data.CanvasDocEntity) -> Unit = {},
    onCreateCanvas: (String) -> Unit = {},
    onCreateFromTemplate: (String) -> Unit = {},
    onExportVault: () -> String,
    onImportVault: (String) -> Unit,
    currentUser: com.google.firebase.auth.FirebaseUser? = null,
    isSyncing: Boolean = false,
    lastSyncTime: Long? = null,
    onSignInWithGoogle: (android.app.Activity) -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showSyncDialog by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    // Split pinned vs unpinned notes
    val pinnedNotes = remember(notes) { notes.filter { it.isPinned } }
    val otherNotes = remember(notes) { notes.filter { !it.isPinned } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(300.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Spacer(modifier = Modifier.height(24.dp))
                // Drawer Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color(0xFF6366F1), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🧠", fontSize = 22.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "OmniNote",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Keep + Notion + Obsidian",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                com.example.ui.AppearancePrefs.visibleDrawer().forEach { menuId ->
                    when (menuId) {
                        "home" -> {

                NavigationDrawerItem(
                    label = { Text(tr("Active Notes ($allActiveNotesCount)")) },
                    icon = { Icon(com.example.ui.AppIcons.notes(), contentDescription = null) },
                    selected = currentScreen is Screen.Home,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onNavigateScreen(Screen.Home)
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("drawer_home")
                )
                        }
                        "todo" -> {

                NavigationDrawerItem(
                    label = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("To-Do List"))
                            if (pendingTasksCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "$pendingTasksCount",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    },
                    icon = { Icon(com.example.ui.AppIcons.tasks(), contentDescription = null, tint = Color(0xFF10B981)) },
                    selected = currentScreen is Screen.TodoList,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onNavigateScreen(Screen.TodoList)
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("drawer_todo")
                )
                        }
                        "alarms" -> {

                NavigationDrawerItem(
                    label = { Text(tr("Alarms")) },
                    icon = { Icon(com.example.ui.AppIcons.alarm(), contentDescription = null, tint = Color(0xFFF59E0B)) },
                    selected = currentScreen is Screen.Alarms,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onNavigateScreen(Screen.Alarms)
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("drawer_alarms")
                )
                        }
                        "graph" -> {

                NavigationDrawerItem(
                    label = { Text(tr("Graph View")) },
                    icon = { Icon(com.example.ui.AppIcons.hub(), contentDescription = null, tint = Color(0xFF818CF8)) },
                    selected = currentScreen is Screen.Graph,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onOpenGraph()
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("drawer_graph")
                )
                        }
                        "daily" -> {

                NavigationDrawerItem(
                    label = { Text(tr("Today's Journal (Obsidian)")) },
                    icon = { Icon(com.example.ui.AppIcons.daily(), contentDescription = null, tint = Color(0xFF10B981)) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onCreateDailyNote()
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("drawer_daily")
                )
                        }
                        "archive" -> {

                NavigationDrawerItem(
                    label = { Text(tr("Archive ($archivedNotesCount)")) },
                    icon = { Icon(com.example.ui.AppIcons.archive(), contentDescription = null) },
                    selected = currentScreen is Screen.Archive,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onNavigateScreen(Screen.Archive)
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("drawer_archive")
                )
                        }
                        "language" -> { LanguageDrawerItem() }
                        "trash" -> {

                NavigationDrawerItem(
                    label = { Text(tr("Trash ($trashedNotesCount)")) },
                    icon = { Icon(com.example.ui.AppIcons.trash(), contentDescription = null) },
                    selected = currentScreen is Screen.Trash,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onNavigateScreen(Screen.Trash)
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("drawer_trash")
                )
                        }
                        else -> {}
                    }
                }

                // Settings is always in the side menu (it cannot be hidden), so it can never get lost.
                NavigationDrawerItem(
                    label = { Text(tr("Settings")) },
                    icon = { Icon(androidx.compose.material.icons.Icons.Default.Settings, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        showSettings = true
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("drawer_settings")
                )

                Spacer(modifier = Modifier.weight(1f))

                // Vault & Google Sync status in drawer
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (currentUser != null) Color(0xFF10B981).copy(alpha = 0.15f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .clickable {
                            scope.launch { drawerState.close() }
                            showSyncDialog = true
                        }
                        .testTag("drawer_sync_status")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (currentUser != null) Icons.Default.CloudDone else Icons.Default.Sync,
                            contentDescription = null,
                            tint = if (currentUser != null) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (currentUser != null) tr("Google Synced") else tr("Offline Vault"),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (currentUser != null) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = currentUser?.displayName ?: currentUser?.email ?: tr("Tap to Sign in with Google"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    ) {
        var createMenuOpen by remember { mutableStateOf(false) }
        val twContext = androidx.compose.ui.platform.LocalContext.current
        var showTemplates by remember { mutableStateOf(false) }
        val createMenuContent: @Composable () -> Unit = {
                        DropdownMenu(expanded = createMenuOpen, onDismissRequest = { createMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Column { Text(tr("Note"), fontWeight = FontWeight.SemiBold); Text(tr("Write text, with size, colour and font"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                onClick = { createMenuOpen = false; onCreateNote() },
                                modifier = Modifier.testTag("create_note")
                            )
                            DropdownMenuItem(
                                text = { Column { Text(tr("To-do list"), fontWeight = FontWeight.SemiBold); Text(tr("Tasks you can tick off"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                                leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null) },
                                onClick = { createMenuOpen = false; onNavigateScreen(Screen.TodoList) },
                                modifier = Modifier.testTag("create_todo")
                            )
                            DropdownMenuItem(
                                text = { Column { Text(tr("Drawing / handwriting"), fontWeight = FontWeight.SemiBold); Text(tr("Draw with colours, shown on your page"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                                leadingIcon = { Icon(Icons.Default.Brush, contentDescription = null) },
                                onClick = { createMenuOpen = false; onCreateCanvas(com.example.data.CanvasDocEntity.KIND_DRAWING) },
                                modifier = Modifier.testTag("create_drawing")
                            )
                            DropdownMenuItem(
                                text = { Column { Text(tr("Mind map"), fontWeight = FontWeight.SemiBold); Text(tr("Branches and ideas, shown on your page"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                                leadingIcon = { Icon(Icons.Default.AccountTree, contentDescription = null) },
                                onClick = { createMenuOpen = false; onCreateCanvas(com.example.data.CanvasDocEntity.KIND_MINDMAP) },
                                modifier = Modifier.testTag("create_mindmap")
                            )
                            if (com.example.BuildConfig.TYPEWRITER_ENABLED) {
                            DropdownMenuItem(
                                text = { Column { Text(tr("Typewriter"), fontWeight = FontWeight.SemiBold); Text(tr("Optional page with a fixed bar and a swinging lamp"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                                leadingIcon = { Icon(Icons.Default.Keyboard, contentDescription = null) },
                                onClick = {
                                    createMenuOpen = false
                                    // New note that opens on the typewriter paper with the drawn machine.
                                    twContext.getSharedPreferences("omninote_ui", android.content.Context.MODE_PRIVATE).edit()
                                        .putBoolean("typewriter_new_note", true).putBoolean("typewriter_machine", true).apply()
                                    onCreateNote()
                                },
                                modifier = Modifier.testTag("create_typewriter")
                            )
                            }
                            DropdownMenuItem(
                                text = { Text(tr("Templates")) },
                                leadingIcon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
                                onClick = { createMenuOpen = false; showTemplates = true },
                                modifier = Modifier.testTag("create_templates")
                            )
                            DropdownMenuItem(
                                text = { Text(tr("Today's note")) },
                                leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                                onClick = { createMenuOpen = false; onCreateDailyNote() },
                                modifier = Modifier.testTag("fab_daily_note")
                            )
                        }
                        if (showTemplates) {
                            com.example.ui.screens.TemplateGalleryDialog(
                                onDismiss = { showTemplates = false },
                                onPick = { showTemplates = false; onCreateFromTemplate(it) }
                            )
                        }
        }
        Scaffold(
            modifier = modifier.fillMaxSize().testTag("home_screen"),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (currentScreen) {
                                is Screen.Archive -> tr("Archived Notes")
                                is Screen.Trash -> tr("Trash Bin")
                                else -> "OmniNote"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.testTag("menu_drawer_button")
                        ) {
                            Icon(Icons.Default.Menu, contentDescription = tr("Navigation drawer"))
                        }
                    },
                    actions = {
                        val narrowScreen = LocalConfiguration.current.screenWidthDp < 360
                        var overflowOpen by remember { mutableStateOf(false) }
                        val syncLabel = if (isSyncing) tr("Syncing...") else if (currentUser != null) tr("Synced") else tr("Sync")
                        if (!narrowScreen) {
                        // Cloud / Offline Sync indicator pill
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (currentUser != null) Color(0xFF10B981).copy(alpha = 0.15f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (currentUser != null) Color(0xFF10B981).copy(alpha = 0.3f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showSyncDialog = true }
                                .padding(end = 4.dp)
                                .testTag("top_sync_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(if (currentUser != null) Color(0xFF10B981) else Color(0xFF818CF8), CircleShape)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = if (isSyncing) tr("Syncing...") else if (currentUser != null) tr("Synced") else tr("Sync"),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (currentUser != null) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }

                        }

                        // To-Do List shortcut
                        IconButton(
                            onClick = { onNavigateScreen(Screen.TodoList) },
                            modifier = Modifier.testTag("top_todo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Checklist,
                                contentDescription = tr("To-Do List"),
                                tint = Color(0xFF10B981)
                            )
                        }

                        if (!narrowScreen) {
                        // Obsidian Graph View shortcut
                        IconButton(
                            onClick = onOpenGraph,
                            modifier = Modifier.testTag("top_graph_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hub,
                                contentDescription = tr("Obsidian Graph View"),
                                tint = Color(0xFF818CF8)
                            )
                        }

                        }

                        // Grid/list toggle. Phones under 360dp always show one column, so it is hidden there.
                        if (!narrowScreen) IconButton(
                            onClick = onToggleViewMode,
                            modifier = Modifier.testTag("toggle_view_mode")
                        ) {
                            Icon(
                                imageVector = if (viewMode == ViewMode.STAGGERED_GRID) Icons.Default.ViewAgenda else Icons.Default.GridView,
                                contentDescription = tr("Toggle Grid/List view")
                            )
                        }

                        if (narrowScreen) {
                            Box {
                                IconButton(
                                    onClick = { overflowOpen = true },
                                    modifier = Modifier.testTag("top_overflow_button")
                                ) {
                                    Icon(Icons.Default.MoreVert, contentDescription = tr("More actions"))
                                }
                                DropdownMenu(
                                    expanded = overflowOpen,
                                    onDismissRequest = { overflowOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Sync status: " + syncLabel) },
                                        onClick = {
                                            overflowOpen = false
                                            showSyncDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("Graph view")) },
                                        onClick = {
                                            overflowOpen = false
                                            onOpenGraph()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("Settings")) },
                                        onClick = {
                                            overflowOpen = false
                                            showSettings = true
                                        },
                                        modifier = Modifier.testTag("menu_settings")
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (com.example.ui.AppearancePrefs.barStyle == com.example.ui.AppearancePrefs.BAR_NOTCHED) {
                    com.example.ui.components.NotchedNavBar(
                        onHome = { },
                        onCreate = { createMenuOpen = true },
                        createMenu = createMenuContent,
                        onNewNote = onCreateNote,
                        onTasks = { onNavigateScreen(Screen.TodoList) },
                        onGraph = { onNavigateScreen(Screen.Graph()) },
                        items = com.example.ui.AppearancePrefs.visibleBar(),
                        onAlarms = { onNavigateScreen(Screen.Alarms) }
                    )
                }
            },
            floatingActionButton = {
                if (com.example.ui.AppearancePrefs.barStyle == com.example.ui.AppearancePrefs.BAR_CLASSIC) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            FloatingActionButton(
                                onClick = { createMenuOpen = true },
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.testTag("fab_more_create")
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(tr("Create"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                            createMenuContent()
                        }
                        FloatingActionButton(
                            onClick = onCreateNote,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_new_note")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = tr("Create new note"), modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                // Enhanced M3 Search Bar with live suggestions, syntax filter pills & scope menu
                EnhancedSearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchChange,
                    searchScope = searchScope,
                    onScopeChange = onScopeChange,
                    suggestions = suggestions,
                    onSelectSuggestion = onSelectNote,
                    totalResults = notes.size,
                    isFilterActive = searchQuery.isNotEmpty() || selectedTag != null || selectedColor != null || searchScope != SearchScope.ALL,
                    onClearAllFilters = onClearAllFilters
                )

                // One compact filter row: tags first, then the colour dots, so notes start higher on the screen.
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (availableTags.isNotEmpty()) {
                        item {
                            FilterTagChip(
                                label = tr("All"),
                                isSelected = selectedTag == null,
                                onClick = { onSelectTag(null) }
                            )
                        }
                        items(availableTags) { tag ->
                            FilterTagChip(
                                label = "#$tag",
                                isSelected = selectedTag == tag,
                                onClick = { onSelectTag(tag) }
                            )
                        }
                    }
                    item {
                        var colourMenuOpen by remember { mutableStateOf(false) }
                        val chosen = NoteColors.PALETTE.firstOrNull { selectedColor.equals(it.hex, ignoreCase = true) }
                        Box {
                            FilterTagChip(
                                label = if (chosen != null) tr("Colour: ${chosen.name}") else tr("Colour"),
                                isSelected = chosen != null,
                                onClick = { colourMenuOpen = true }
                            )
                            DropdownMenu(
                                expanded = colourMenuOpen,
                                onDismissRequest = { colourMenuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(tr("Any colour")) },
                                    onClick = { colourMenuOpen = false; onSelectColor(null) }
                                )
                                NoteColors.PALETTE.take(8).forEach { colorItem ->
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(colorItem.accent)
                                            )
                                        },
                                        text = { Text(tr(colorItem.name)) },
                                        onClick = { colourMenuOpen = false; onSelectColor(colorItem.hex) }
                                    )
                                }
                            }
                        }
                    }
                }

                val showCanvas = currentScreen is Screen.Home && canvasDocs.isNotEmpty() &&
                    searchQuery.isEmpty() && selectedTag == null && selectedColor == null
                // The section can arrive after the first frame. Lists keep the item the user was looking at,
                // so a section inserted above would sit off-screen. Scroll to the top when it appears.
                val gridState = rememberLazyStaggeredGridState()
                val listState = rememberLazyListState()
                LaunchedEffect(showCanvas) {
                    // Only the first time per process (the launch case), so later updates never jump the user.
                    if (showCanvas && !canvasTopScrollDone) {
                        canvasTopScrollDone = true
                        gridState.scrollToItem(0)
                        listState.scrollToItem(0)
                    }
                }
                val canvasSection: @Composable () -> Unit = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = tr("DRAWINGS AND MIND MAPS"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 4.dp)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(canvasDocs, key = { it.id }) { doc ->
                                val mind = doc.kind == com.example.data.CanvasDocEntity.KIND_MINDMAP
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .width(170.dp)
                                        .heightIn(min = 72.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpenCanvas(doc) }
                                        .testTag("canvas_card_${doc.id}")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        com.example.ui.components.CanvasPreview(
                                            kind = doc.kind,
                                            content = doc.content,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(96.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .testTag("canvas_preview_${doc.id}")
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(if (mind) tr("Mind map") else tr("Drawing"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = doc.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Notes List / Grid
                if (notes.isEmpty() && !showCanvas) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "📝", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (searchQuery.isNotEmpty()) tr("No notes match \"$searchQuery\"") else if (selectedTag != null || selectedColor != null) tr("No notes in this view") else tr("No notes yet"),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = tr("Tap + to write your first note. Everything is saved on this device."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    if (viewMode == ViewMode.STAGGERED_GRID) {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(if (LocalConfiguration.current.screenWidthDp < 360) 1 else 2),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 112.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalItemSpacing = 10.dp
                        ) {
                            if (showCanvas) item(span = StaggeredGridItemSpan.FullLine) { canvasSection() }
                            if (pinnedNotes.isNotEmpty()) {
                                item(span = StaggeredGridItemSpan.FullLine) {
                                    Text(
                                        text = tr("PINNED"),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp)
                                    )
                                }
                                items(pinnedNotes, key = { it.id }) { note ->
                                    KeepNoteCard(
                                        note = note,
                                        onClick = { onSelectNote(note.id) },
                                        onTogglePin = { onTogglePin(note) },
                                        onToggleArchive = { onToggleArchive(note) },
                                        onDelete = { onDeleteNote(note) }
                                    )
                                }
                            }

                            if (otherNotes.isNotEmpty()) {
                                if (pinnedNotes.isNotEmpty()) {
                                    item(span = StaggeredGridItemSpan.FullLine) {
                                        Text(
                                            text = tr("OTHERS"),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 1.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp)
                                        )
                                    }
                                }
                                items(otherNotes, key = { it.id }) { note ->
                                    KeepNoteCard(
                                        note = note,
                                        onClick = { onSelectNote(note.id) },
                                        onTogglePin = { onTogglePin(note) },
                                        onToggleArchive = { onToggleArchive(note) },
                                        onDelete = { onDeleteNote(note) }
                                    )
                                }
                            }
                        }
                    } else {
                        // Single Column List
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (showCanvas) item { canvasSection() }
                            if (pinnedNotes.isNotEmpty()) {
                                item {
                                    Text(
                                        text = tr("PINNED"),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                items(pinnedNotes, key = { it.id }) { note ->
                                    KeepNoteCard(
                                        note = note,
                                        onClick = { onSelectNote(note.id) },
                                        onTogglePin = { onTogglePin(note) },
                                        onToggleArchive = { onToggleArchive(note) },
                                        onDelete = { onDeleteNote(note) }
                                    )
                                }
                            }

                            if (otherNotes.isNotEmpty()) {
                                if (pinnedNotes.isNotEmpty()) {
                                    item {
                                        Text(
                                            text = tr("OTHERS"),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 1.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 8.dp)
                                        )
                                    }
                                }
                                items(otherNotes, key = { it.id }) { note ->
                                    KeepNoteCard(
                                        note = note,
                                        onClick = { onSelectNote(note.id) },
                                        onTogglePin = { onTogglePin(note) },
                                        onToggleArchive = { onToggleArchive(note) },
                                        onDelete = { onDeleteNote(note) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Vault & Cloud Sync Dialog
    if (showSyncDialog) {
        val totalLinks = remember(notes) {
            notes.sumOf { it.extractWikiLinks().size }
        }
        VaultSyncDialog(
            totalNotes = allActiveNotesCount,
            totalLinks = totalLinks,
            currentUser = currentUser,
            isSyncing = isSyncing,
            lastSyncTime = lastSyncTime,
            onSignInWithGoogle = onSignInWithGoogle,
            onSignOutGoogle = onSignOutGoogle,
            onSyncNow = onSyncNow,
            onExportVault = onExportVault,
            onImportVault = onImportVault,
            onDismiss = { showSyncDialog = false }
        )
    }

    if (showSettings) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showSettings = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            androidx.compose.material3.Surface(modifier = Modifier.fillMaxSize()) {
                SettingsScreen(
                    currentUser = currentUser,
                    isSyncing = isSyncing,
                    lastSyncTime = lastSyncTime,
                    onOpenBackupAndSync = { showSettings = false; showSyncDialog = true },
                    onBack = { showSettings = false }
                )
            }
        }
    }
}

@Composable
private fun FilterTagChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Button) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}
