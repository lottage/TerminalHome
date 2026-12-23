package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.sp
import com.example.data.db.CustomShortcutEntity
import com.example.data.prefs.UiLayoutConfig
import com.example.data.prefs.WallpaperMode
import com.example.domain.FuzzyItemType
import com.example.domain.FuzzySearchResult
import com.example.domain.InstalledApp
import com.example.domain.TerminalLine
import com.example.domain.TerminalLineKind
import com.example.domain.TerminalRowAction
import com.example.ui.theme.LocalTerminalPalette

@Composable
fun TerminalHomePane(
    cwdPath: String,
    layoutConfig: UiLayoutConfig,
    pinnedApps: List<InstalledApp>,
    pinnedShortcuts: List<CustomShortcutEntity>,
    terminalLines: List<TerminalLine>,
    commandInput: String,
    fuzzyResults: List<FuzzySearchResult>,
    onCommandInputChange: (String) -> Unit,
    onSubmitCommand: () -> Unit,
    onAutocompleteTab: () -> Unit,
    onHistoryUp: () -> Unit,
    onHistoryDown: () -> Unit,
    onExecuteAction: (TerminalRowAction) -> Unit,
    onQuickCommand: (String) -> Unit,
    onSwipeUpOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val hasWallpaper = layoutConfig.wallpaperMode != WallpaperMode.NONE

    val focusCliAndShowKeyboard: () -> Unit = {
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    LaunchedEffect(terminalLines.size) {
        if (terminalLines.isNotEmpty()) {
            listState.animateScrollToItem(terminalLines.lastIndex)
        }
    }

    // Open App Drawer smoothly when user drags or flings upward past the bottom of the terminal
    val swipeUpNestedConnection = remember(onSwipeUpOpenDrawer) {
        var accumulatedOverScrollUp = 0f
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f) {
                    accumulatedOverScrollUp += -available.y
                    if (accumulatedOverScrollUp > 120f) {
                        accumulatedOverScrollUp = 0f
                        onSwipeUpOpenDrawer()
                    }
                } else {
                    accumulatedOverScrollUp = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y < -900f) {
                    onSwipeUpOpenDrawer()
                }
                accumulatedOverScrollUp = 0f
                return Velocity.Zero
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (hasWallpaper) Color.Transparent else palette.background)
            .nestedScroll(swipeUpNestedConnection)
    ) {
        // Pinned Quick-Launch Dock Strip
        if (layoutConfig.showPinnedDock && (pinnedApps.isNotEmpty() || pinnedShortcuts.isNotEmpty())) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface.copy(alpha = if (hasWallpaper) 0.72f else 0.65f))
                    .padding(vertical = 6.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(pinnedApps, key = { "pin_app_${it.packageName}" }) { app ->
                    PinnedDockChip(
                        label = app.aliases.firstOrNull() ?: app.label,
                        prefix = "APP",
                        icon = app.icon,
                        onClick = { onExecuteAction(TerminalRowAction.LaunchApp(app.packageName)) }
                    )
                }
                items(pinnedShortcuts, key = { "pin_sc_${it.id}" }) { sc ->
                    PinnedDockChip(
                        label = sc.label,
                        prefix = if (sc.shortcutType == "URL") "URL" else "CMD",
                        icon = null,
                        onClick = {
                            val act = when (sc.shortcutType) {
                                "URL" -> TerminalRowAction.OpenUrl(sc.target)
                                "APP" -> TerminalRowAction.LaunchApp(sc.target)
                                else -> TerminalRowAction.RunCommand(sc.target)
                            }
                            onExecuteAction(act)
                        }
                    )
                }
            }
            HorizontalDivider(color = palette.border, thickness = 0.75.dp)
        }

        // Scrollable CLI Output Buffer — tapping anywhere on empty space or non-action rows focuses input & opens keyboard
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = focusCliAndShowKeyboard
                )
                .testTag("cli_output_tap_area")
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(terminalLines, key = { it.id }) { line ->
                    TerminalOutputRow(
                        line = line,
                        fontSizeSp = layoutConfig.terminalFontSize.sp,
                        onActionClick = onExecuteAction,
                        onEmptyTap = focusCliAndShowKeyboard
                    )
                }
            }
        }

        // Real-Time Fuzzy Search Results Overlay (appears whenever typing)
        if (commandInput.isNotBlank() && fuzzyResults.isNotEmpty()) {
            Surface(
                color = palette.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, cs.primary.copy(alpha = 0.4f))
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(fuzzyResults, key = { it.id }) { result ->
                        FuzzyMatchRow(
                            result = result,
                            onClick = {
                                onCommandInputChange("")
                                onExecuteAction(result.action)
                            }
                        )
                    }
                }
            }
        }

        // Quick CLI Accessory Keys Strip
        if (layoutConfig.showAccessoryKeys) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .border(0.75.dp, palette.border)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccessoryKeyButton("TAB", "key_tab", onAutocompleteTab)
                AccessoryKeyButton("↑", "key_hist_up", onHistoryUp)
                AccessoryKeyButton("↓", "key_hist_down", onHistoryDown)
                AccessoryKeyButton("ls", "key_ls") { onQuickCommand("ls") }
                AccessoryKeyButton("cd ..", "key_cdup") { onQuickCommand("cd ..") }
                AccessoryKeyButton("alias", "key_alias") { onQuickCommand("alias") }
                AccessoryKeyButton("sysinfo", "key_sysinfo") { onQuickCommand("sysinfo") }
                AccessoryKeyButton("help", "key_help") { onQuickCommand("help") }
                AccessoryKeyButton("clear", "key_clear") { onQuickCommand("clear") }
            }
        }

        // Interactive Command Line Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (hasWallpaper) palette.surfaceElevated.copy(alpha = 0.9f) else palette.surfaceElevated)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = focusCliAndShowKeyboard
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${cwdPath.substringAfterLast('/').ifBlank { "~" }} $",
                style = MaterialTheme.typography.titleSmall,
                color = cs.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (commandInput.isEmpty()) {
                    Text(
                        text = "tap anywhere to type: apps, alias, devinfo, ?ai...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textMuted.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = commandInput,
                    onValueChange = onCommandInputChange,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                    singleLine = true,
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onSubmitCommand() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .padding(vertical = 10.dp)
                        .testTag("cli_input")
                )
            }
            if (commandInput.isNotEmpty()) {
                IconButton(
                    onClick = { onCommandInputChange("") },
                    modifier = Modifier.testTag("cli_clear_input_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear command input",
                        tint = palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = onSubmitCommand,
                modifier = Modifier.testTag("cli_submit_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                    contentDescription = "Execute command",
                    tint = cs.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Swipe-Up Handle Strip to Open App Drawer (supports upward drag OR tap)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .background(palette.surface)
                .border(0.75.dp, palette.border)
                .pointerInput(onSwipeUpOpenDrawer) {
                    var dragUp = 0f
                    detectVerticalDragGestures(
                        onDragEnd = { dragUp = 0f },
                        onDragCancel = { dragUp = 0f }
                    ) { _, dragAmount ->
                        if (dragAmount < 0f) {
                            dragUp += -dragAmount
                            if (dragUp > 45f) {
                                dragUp = 0f
                                onSwipeUpOpenDrawer()
                            }
                        }
                    }
                }
                .clickable(onClick = onSwipeUpOpenDrawer)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("swipe_up_apps_handle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = "Swipe up for apps and files",
                tint = cs.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "SWIPE UP FOR APPS & FILES",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun PinnedDockChip(
    label: String,
    prefix: String,
    icon: androidx.compose.ui.graphics.ImageBitmap?,
    onClick: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(palette.background)
            .border(1.dp, palette.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = label,
                modifier = Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        } else {
            Icon(
                imageVector = Icons.Filled.PushPin,
                contentDescription = prefix,
                tint = cs.secondary,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun TerminalOutputRow(
    line: TerminalLine,
    fontSizeSp: Float,
    onActionClick: (TerminalRowAction) -> Unit,
    onEmptyTap: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    val textColor = when (line.kind) {
        TerminalLineKind.COMMAND -> cs.primary
        TerminalLineKind.OUTPUT -> palette.textPrimary
        TerminalLineKind.SUCCESS -> palette.accentPrimary
        TerminalLineKind.ACCENT -> palette.accentSecondary
        TerminalLineKind.INFO -> palette.textMuted
        TerminalLineKind.WARNING -> palette.warning
        TerminalLineKind.ERROR -> palette.error
        TerminalLineKind.AI_RESPONSE -> palette.textPrimary
    }

    val rowMod = if (line.action != null) {
        Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surface.copy(alpha = 0.76f))
            .border(0.75.dp, palette.border, RoundedCornerShape(6.dp))
            .clickable { onActionClick(line.action) }
            .padding(horizontal = 8.dp, vertical = 8.dp)
    } else if (line.kind == TerminalLineKind.AI_RESPONSE) {
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surface.copy(alpha = 0.88f))
            .border(1.dp, cs.secondary.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onEmptyTap
            )
            .padding(10.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onEmptyTap
            )
            .padding(vertical = 1.dp)
    }

    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!line.badge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(textColor.copy(alpha = 0.16f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = line.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = line.text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp + 6f).sp
            ),
            color = textColor,
            fontWeight = if (line.kind == TerminalLineKind.COMMAND) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FuzzyMatchRow(
    result: FuzzySearchResult,
    onClick: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val tagColor = when (result.type) {
        FuzzyItemType.ALIAS -> palette.warning
        FuzzyItemType.APP -> cs.primary
        FuzzyItemType.SHORTCUT -> cs.secondary
        FuzzyItemType.FOLDER -> palette.accentSecondary
        FuzzyItemType.FILE -> palette.textPrimary
        FuzzyItemType.COMMAND -> cs.primary
        FuzzyItemType.WEB -> palette.textMuted
    }

    val highlightedTitle = buildAnnotatedString {
        val indexSet = result.matchedIndices.toHashSet()
        result.title.forEachIndexed { idx, ch ->
            if (idx in indexSet) {
                withStyle(SpanStyle(color = cs.primary, fontWeight = FontWeight.Bold)) {
                    append(ch)
                }
            } else {
                withStyle(SpanStyle(color = palette.textPrimary)) {
                    append(ch)
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (result.icon != null) {
            Image(
                bitmap = result.icon,
                contentDescription = result.title,
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(tagColor.copy(alpha = 0.16f))
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = result.type.tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = tagColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = highlightedTitle,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = result.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (result.icon != null) {
            Text(
                text = result.type.tag,
                style = MaterialTheme.typography.labelSmall,
                color = tagColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun AccessoryKeyButton(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalTerminalPalette.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(5.dp))
            .background(palette.background)
            .border(0.75.dp, palette.border, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary
        )
    }
}
