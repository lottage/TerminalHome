package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.AppFolderEntity
import com.example.data.db.CommandAliasEntity
import com.example.data.db.CustomShortcutEntity
import com.example.data.prefs.AppDensity
import com.example.data.prefs.AppSortMode
import com.example.data.prefs.UiLayoutConfig
import com.example.domain.AppCategory
import com.example.domain.InstalledApp
import com.example.domain.TerminalRowAction
import com.example.ui.theme.LocalTerminalPalette
import com.example.viewmodel.LauncherViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AppDrawerPane(
    apps: List<InstalledApp>,
    allApps: List<InstalledApp>,
    folders: List<AppFolderEntity>,
    aliases: List<CommandAliasEntity>,
    shortcuts: List<CustomShortcutEntity>,
    searchQuery: String,
    selectedFolderFilter: Long?,
    sortMode: AppSortMode,
    layoutConfig: UiLayoutConfig,
    onSearchQueryChange: (String) -> Unit,
    onSelectFolderFilter: (Long?) -> Unit,
    onSelectAutoCategory: (AppCategory) -> Unit,
    onSelectSortMode: (AppSortMode) -> Unit,
    onToggleGridView: () -> Unit,
    onAutoOrganizeFolders: () -> Unit,
    onLaunchApp: (String) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onTogglePinApp: (String) -> Unit,
    onSetAppInFolder: (Long, String, Boolean) -> Unit,
    onCreateFolder: (String, String) -> Unit,
    onDeleteFolder: (Long) -> Unit,
    onSaveAlias: (String, String, String) -> Unit,
    onDeleteAlias: (String) -> Unit,
    onAddShortcut: (String, String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onExecuteAction: (TerminalRowAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val isGridView = layoutConfig.appDefaultGridView

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var selectedAppForSheet by remember { mutableStateOf<InstalledApp?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showAliasesDialog by remember { mutableStateOf(false) }
    var showAddShortcutDialog by remember { mutableStateOf(false) }

    // Unified folder list: custom folders take priority; hide legacy empty seeded duplicates;
    // auto-categories fill in remaining non-empty categories without duplicating names.
    val visibleCustomFolders = remember(folders, allApps) {
        val legacySeeds = setOf("dev", "comms", "utils")
        folders.filter { folder ->
            val count = allApps.count { folder.id in it.folderIds }
            val lower = folder.name.trim().lowercase()
            count > 0 || lower !in legacySeeds
        }
    }
    val visibleCustomNames = remember(visibleCustomFolders) {
        visibleCustomFolders.map { it.name.trim().lowercase() }.toSet()
    }
    val categoryCounts = remember(allApps, visibleCustomNames) {
        AppCategory.entries
            .filter { it.folderName.lowercase() !in visibleCustomNames }
            .map { cat -> cat to allApps.count { it.autoCategory == cat } }
            .filter { it.second > 0 }
    }

    // Frequently used or pinned quick strip
    val quickAccessApps = remember(allApps) {
        val pinned = allApps.filter { it.isPinned }
        val frequent = allApps.filter { !it.isPinned && it.launchCount > 0 }
            .sortedByDescending { it.launchCount }
        (pinned + frequent).take(8)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // Search + Grid/List + Sort + New Folder controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "Find any app, alias, or folder...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Search apps",
                        tint = cs.primary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search",
                                tint = palette.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                modifier = Modifier
                    .weight(1f)
                    .testTag("drawer_search_input")
            )

            IconButton(
                onClick = onToggleGridView,
                modifier = Modifier.testTag("toggle_grid_list_button")
            ) {
                Icon(
                    imageVector = if (isGridView) Icons.AutoMirrored.Filled.FormatListBulleted else Icons.Filled.GridView,
                    contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                    tint = cs.primary
                )
            }

            Box {
                IconButton(
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier.testTag("sort_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sort applications",
                        tint = cs.secondary
                    )
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    AppSortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (mode == sortMode) "* ${mode.label}" else "  ${mode.label}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (mode == sortMode) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelectSortMode(mode)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }

            IconButton(
                onClick = { showCreateFolderDialog = true },
                modifier = Modifier.testTag("create_folder_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CreateNewFolder,
                    contentDescription = "Create custom folder",
                    tint = palette.textMuted
                )
            }
        }

        // Smart Auto-Folders + Custom Folders Filter Bar
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface.copy(alpha = 0.75f))
                .padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "filter_all") {
                FolderFilterChip(
                    label = "ALL (${allApps.size})",
                    selected = selectedFolderFilter == null && searchQuery.isBlank(),
                    onClick = {
                        onSearchQueryChange("")
                        onSelectFolderFilter(null)
                    }
                )
            }
            item(key = "filter_pinned") {
                FolderFilterChip(
                    label = "PINNED",
                    selected = selectedFolderFilter == -1L && searchQuery.isBlank(),
                    onClick = {
                        onSearchQueryChange("")
                        onSelectFolderFilter(-1L)
                    }
                )
            }
            // Unified editable folders (custom or saved via Auto-Sort)
            items(visibleCustomFolders, key = { "custom_${it.id}" }) { folder ->
                val count = allApps.count { folder.id in it.folderIds }
                FolderFilterChip(
                    label = "${folder.name}/ ($count)",
                    selected = selectedFolderFilter == folder.id && searchQuery.isBlank(),
                    onClick = {
                        onSearchQueryChange("")
                        onSelectFolderFilter(folder.id)
                    },
                    onDelete = { onDeleteFolder(folder.id) }
                )
            }
            // Remaining smart auto-categorized folders (deduplicated against custom folders)
            items(categoryCounts, key = { "auto_${it.first.name}" }) { (category, count) ->
                val catId = LauncherViewModel.autoCategoryFilterId(category)
                FolderFilterChip(
                    label = "${category.folderName}/ ($count)",
                    selected = selectedFolderFilter == catId && searchQuery.isBlank(),
                    onClick = {
                        onSearchQueryChange("")
                        onSelectAutoCategory(category)
                    }
                )
            }
            item(key = "action_auto_sort") {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.background)
                        .border(1.dp, palette.warning.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                        .clickable(onClick = onAutoOrganizeFolders)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("auto_sort_folders_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "Auto-sort into custom folders",
                        tint = palette.warning,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "AUTO-SORT",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.warning,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            item(key = "action_aliases") {
                FolderFilterChip(
                    label = "ALIASES (${aliases.size})",
                    selected = false,
                    accentSecondary = true,
                    onClick = { showAliasesDialog = true }
                )
            }
            item(key = "action_shortcut") {
                FolderFilterChip(
                    label = "+ LINK",
                    selected = false,
                    accentSecondary = true,
                    onClick = { showAddShortcutDialog = true }
                )
            }
        }

        // Subtle Status & Hint Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (searchQuery.isNotBlank()) "GLOBAL SEARCH" else "SORT: ${sortMode.label.uppercase()} • Long-press app for options",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${apps.size} APPS",
                style = MaterialTheme.typography.labelSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold
            )
        }
        HorizontalDivider(color = palette.border, thickness = 0.75.dp)

        // Main App Collection (Grid View or CLI List View)
        if (apps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = "Empty app folder",
                        tint = palette.textMuted,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No apps here yet. Tap AUTO-SORT to populate custom folders or long-press any app in ALL.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else if (isGridView) {
            val gridPadH = when (layoutConfig.appDensity) {
                AppDensity.COMPACT -> 8.dp
                AppDensity.STANDARD -> 10.dp
                AppDensity.COMFORTABLE -> 12.dp
            }
            val gridPadV = when (layoutConfig.appDensity) {
                AppDensity.COMPACT -> 6.dp
                AppDensity.STANDARD -> 10.dp
                AppDensity.COMFORTABLE -> 12.dp
            }
            val gridGapH = when (layoutConfig.appDensity) {
                AppDensity.COMPACT -> 6.dp
                AppDensity.STANDARD -> 8.dp
                AppDensity.COMFORTABLE -> 10.dp
            }
            val gridGapV = when (layoutConfig.appDensity) {
                AppDensity.COMPACT -> 6.dp
                AppDensity.STANDARD -> 10.dp
                AppDensity.COMFORTABLE -> 12.dp
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(layoutConfig.appGridColumns.coerceIn(3, 6)),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = gridPadH, vertical = gridPadV),
                horizontalArrangement = Arrangement.spacedBy(gridGapH),
                verticalArrangement = Arrangement.spacedBy(gridGapV)
            ) {
                // Quick Access Strip when browsing ALL with no search
                if (selectedFolderFilter == null && searchQuery.isBlank() && quickAccessApps.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "quick_access_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "PINNED & FREQUENT",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary,
                                fontWeight = FontWeight.Bold
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(quickAccessApps, key = { "qa_${it.packageName}" }) { app ->
                                    AppGridTile(
                                        app = app,
                                        density = layoutConfig.appDensity,
                                        showBadges = layoutConfig.showAppBadges,
                                        onLaunch = { onLaunchApp(app.packageName) },
                                        onLongPress = { selectedAppForSheet = app },
                                        modifier = Modifier.width(78.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            HorizontalDivider(color = palette.border, thickness = 0.75.dp)
                        }
                    }
                }

                // Shortcuts Row when viewing ALL
                if (shortcuts.isNotEmpty() && selectedFolderFilter == null && searchQuery.isBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "shortcuts_strip") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(shortcuts, key = { "sc_${it.id}" }) { sc ->
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.surface)
                                        .border(0.75.dp, cs.secondary.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                        .clickable {
                                            val act = when (sc.shortcutType) {
                                                "URL" -> TerminalRowAction.OpenUrl(sc.target)
                                                "APP" -> TerminalRowAction.LaunchApp(sc.target)
                                                else -> TerminalRowAction.RunCommand(sc.target)
                                            }
                                            onExecuteAction(act)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Link,
                                        contentDescription = sc.label,
                                        tint = cs.secondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = sc.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                items(apps, key = { it.packageName }) { app ->
                    AppGridTile(
                        app = app,
                        density = layoutConfig.appDensity,
                        showBadges = layoutConfig.showAppBadges,
                        onLaunch = { onLaunchApp(app.packageName) },
                        onLongPress = { selectedAppForSheet = app }
                    )
                }
            }
        } else {
            val rowSpacing = when (layoutConfig.appDensity) {
                AppDensity.COMPACT -> 4.dp
                AppDensity.STANDARD -> 6.dp
                AppDensity.COMFORTABLE -> 10.dp
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(rowSpacing)
            ) {
                items(apps, key = { it.packageName }) { app ->
                    AppDrawerRow(
                        app = app,
                        folderNames = folders.filter { it.id in app.folderIds }.map { it.name },
                        density = layoutConfig.appDensity,
                        showBadges = layoutConfig.showAppBadges,
                        onLaunch = { onLaunchApp(app.packageName) },
                        onOpenMenu = { selectedAppForSheet = app }
                    )
                }
            }
        }
    }

    // App Actions Bottom Sheet (Pin, Assign Folders, Set Alias, App Info)
    val sheetApp = selectedAppForSheet
    if (sheetApp != null) {
        val freshApp = allApps.firstOrNull { it.packageName == sheetApp.packageName } ?: sheetApp
        var aliasDraft by remember(freshApp.packageName) {
            mutableStateOf(freshApp.aliases.firstOrNull().orEmpty())
        }
        ModalBottomSheet(
            onDismissRequest = { selectedAppForSheet = null },
            containerColor = palette.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (freshApp.icon != null) {
                        Image(
                            bitmap = freshApp.icon,
                            contentDescription = freshApp.label,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = freshApp.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "${freshApp.autoCategory.folderName}/  •  ${freshApp.packageName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SheetActionPill(
                        label = if (freshApp.isPinned) "Unpin" else "Pin Home",
                        icon = Icons.Filled.PushPin,
                        onClick = { onTogglePinApp(freshApp.packageName) },
                        modifier = Modifier.weight(1f)
                    )
                    SheetActionPill(
                        label = "App Info",
                        icon = Icons.Filled.Info,
                        onClick = {
                            selectedAppForSheet = null
                            onOpenAppInfo(freshApp.packageName)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "CLI MNEMONIC ALIAS (e.g. 'browser', 'code')",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.primary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = aliasDraft,
                        onValueChange = { aliasDraft = it },
                        placeholder = { Text("alias name", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            if (aliasDraft.isNotBlank()) {
                                onSaveAlias(aliasDraft, freshApp.packageName, "APP")
                            }
                        }
                    ) {
                        Text("SAVE", color = cs.primary)
                    }
                }

                Text(
                    text = "CUSTOM FOLDERS",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.secondary
                )
                folders.forEach { folder ->
                    val checked = folder.id in freshApp.folderIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { onSetAppInFolder(folder.id, freshApp.packageName, !checked) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onSetAppInFolder(folder.id, freshApp.packageName, it) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "#${folder.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            containerColor = palette.surface,
            title = { Text("New Custom Folder", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name (e.g. ops, finance, reading)") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (folderName.isNotBlank()) {
                            onCreateFolder(folderName.trim(), "#34D399")
                            showCreateFolderDialog = false
                        }
                    }
                ) { Text("CREATE", color = cs.primary) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("CANCEL") }
            }
        )
    }

    if (showAliasesDialog) {
        var aliasName by remember { mutableStateOf("") }
        var aliasTarget by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAliasesDialog = false },
            containerColor = palette.surface,
            title = { Text("Command Aliases", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = aliasName,
                        onValueChange = { aliasName = it },
                        label = { Text("Mnemonic (e.g. code, docs)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = aliasTarget,
                        onValueChange = { aliasTarget = it },
                        label = { Text("URL, command, or package") },
                        singleLine = true
                    )
                    TextButton(
                        onClick = {
                            if (aliasName.isNotBlank() && aliasTarget.isNotBlank()) {
                                val type = when {
                                    aliasTarget.startsWith("http://") || aliasTarget.startsWith("https://") -> "URL"
                                    allApps.any { it.packageName.equals(aliasTarget.trim(), ignoreCase = true) } -> "APP"
                                    else -> "COMMAND"
                                }
                                onSaveAlias(aliasName, aliasTarget, type)
                                aliasName = ""
                                aliasTarget = ""
                            }
                        }
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add alias", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ADD ALIAS", color = cs.primary)
                    }
                    HorizontalDivider(color = palette.border)
                    aliases.forEach { a ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(a.alias, style = MaterialTheme.typography.titleSmall, color = cs.primary)
                                Text(
                                    text = "${a.target} [${a.targetType}]",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteAlias(a.alias) }) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete alias ${a.alias}",
                                    tint = palette.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAliasesDialog = false }) { Text("DONE", color = cs.primary) }
            }
        )
    }

    if (showAddShortcutDialog) {
        var scLabel by remember { mutableStateOf("") }
        var scTarget by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddShortcutDialog = false },
            containerColor = palette.surface,
            title = { Text("New Custom Shortcut", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = scLabel,
                        onValueChange = { scLabel = it },
                        label = { Text("Label (e.g. HN, Docs, Battery)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = scTarget,
                        onValueChange = { scTarget = it },
                        label = { Text("URL or CLI command") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (scLabel.isNotBlank() && scTarget.isNotBlank()) {
                            val type = if (scTarget.trim().startsWith("http")) "URL" else "COMMAND"
                            onAddShortcut(scLabel.trim(), scTarget.trim(), type)
                            showAddShortcutDialog = false
                        }
                    }
                ) { Text("SAVE", color = cs.primary) }
            },
            dismissButton = {
                TextButton(onClick = { showAddShortcutDialog = false }) { Text("CANCEL") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppGridTile(
    app: InstalledApp,
    density: AppDensity,
    showBadges: Boolean,
    onLaunch: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    val iconSize = when (density) {
        AppDensity.COMPACT -> 36.dp
        AppDensity.STANDARD -> 44.dp
        AppDensity.COMFORTABLE -> 52.dp
    }
    val verticalPad = when (density) {
        AppDensity.COMPACT -> 6.dp
        AppDensity.STANDARD -> 10.dp
        AppDensity.COMFORTABLE -> 14.dp
    }
    val horizontalPad = when (density) {
        AppDensity.COMPACT -> 4.dp
        AppDensity.STANDARD -> 6.dp
        AppDensity.COMFORTABLE -> 8.dp
    }
    val itemGap = when (density) {
        AppDensity.COMPACT -> 4.dp
        AppDensity.STANDARD -> 6.dp
        AppDensity.COMFORTABLE -> 8.dp
    }

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(
                width = if (app.isPinned) 1.dp else 0.75.dp,
                color = if (app.isPinned) cs.primary.copy(alpha = 0.6f) else palette.border,
                shape = RoundedCornerShape(10.dp)
            )
            .combinedClickable(
                onClick = onLaunch,
                onLongClick = onLongPress
            )
            .padding(horizontal = horizontalPad, vertical = verticalPad),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(itemGap)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            if (app.icon != null) {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.label,
                    modifier = Modifier
                        .size(iconSize)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(iconSize)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = app.label,
                        tint = cs.primary,
                        modifier = Modifier.size(iconSize * 0.5f)
                    )
                }
            }
            if (app.isPinned) {
                Icon(
                    imageVector = Icons.Filled.PushPin,
                    contentDescription = "Pinned",
                    tint = cs.primary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        Text(
            text = app.label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        if (showBadges) {
            val badgeText = app.aliases.firstOrNull()?.let { ":$it" } ?: "${app.autoCategory.folderName}/"
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = if (app.aliases.isNotEmpty()) palette.warning else palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FolderFilterChip(
    label: String,
    selected: Boolean,
    accentSecondary: Boolean = false,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val accent = if (accentSecondary) cs.secondary else cs.primary
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) accent.copy(alpha = 0.18f) else palette.background)
            .border(1.dp, if (selected) accent else palette.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected || accentSecondary) accent else palette.textPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
        if (selected && onDelete != null) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Delete folder $label",
                tint = palette.error,
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onDelete)
            )
        }
    }
}

@Composable
private fun AppDrawerRow(
    app: InstalledApp,
    folderNames: List<String>,
    density: AppDensity,
    showBadges: Boolean,
    onLaunch: () -> Unit,
    onOpenMenu: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    val iconSize = when (density) {
        AppDensity.COMPACT -> 30.dp
        AppDensity.STANDARD -> 36.dp
        AppDensity.COMFORTABLE -> 44.dp
    }
    val verticalPad = when (density) {
        AppDensity.COMPACT -> 4.dp
        AppDensity.STANDARD -> 8.dp
        AppDensity.COMFORTABLE -> 12.dp
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surface)
            .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onLaunch)
            .padding(start = 10.dp, top = verticalPad, bottom = verticalPad, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (app.icon != null) {
            Image(
                bitmap = app.icon,
                contentDescription = app.label,
                modifier = Modifier
                    .size(iconSize)
                    .clip(RoundedCornerShape(8.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(iconSize)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Terminal,
                    contentDescription = app.label,
                    tint = cs.primary,
                    modifier = Modifier.size(iconSize * 0.5f)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (app.isPinned) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = "Pinned",
                        tint = cs.primary,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (showBadges && app.aliases.isNotEmpty()) {
                    Text(
                        text = "[${app.aliases.joinToString(",")}]",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.warning,
                        maxLines = 1
                    )
                }
            }
            if (showBadges) {
                Text(
                    text = buildString {
                        append("${app.autoCategory.folderName}/  •  ")
                        append(app.packageName)
                        if (folderNames.isNotEmpty()) {
                            append("  |  ")
                            append(folderNames.joinToString(" ") { "#$it" })
                        }
                        if (app.launchCount > 0) {
                            append("  |  ${app.launchCount}x")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(onClick = onOpenMenu) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "Options for ${app.label}",
                tint = palette.textMuted
            )
        }
    }
}

@Composable
private fun SheetActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = cs.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
    }
}
