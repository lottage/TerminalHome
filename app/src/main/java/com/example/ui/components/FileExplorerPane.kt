package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFolderUpload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.MountedDirEntity
import com.example.domain.FilePreviewState
import com.example.domain.FsEntry
import com.example.domain.FsLocation
import com.example.domain.FuzzySearchEngine
import com.example.ui.theme.LocalTerminalPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerPane(
    currentLocation: FsLocation,
    entries: List<FsEntry>,
    mountedDirs: List<MountedDirEntity>,
    filePreview: FilePreviewState?,
    onNavigateInto: (FsEntry) -> Unit,
    onNavigateUp: () -> Unit,
    onSwitchToWorkspace: () -> Unit,
    onSwitchToSystemRoot: () -> Unit,
    onSwitchToModelsDir: () -> Unit,
    onSwitchToMounted: (MountedDirEntity) -> Unit,
    onUnmountDir: (String) -> Unit,
    onRequestMountFolder: () -> Unit,
    onRequestPickFile: () -> Unit,
    onCreateFile: (String, String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteLocalEntry: (FsEntry) -> Unit,
    onOpenWithSystemHandler: (FsEntry) -> Unit,
    onSavePreviewEdits: (String) -> Unit,
    onDismissPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val dateFmt = remember { SimpleDateFormat("MMM dd HH:mm", Locale.US) }

    var showNewFileDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }

    val isWorkspace = currentLocation is FsLocation.LocalWorkspace
    val isSystemRoot = currentLocation is FsLocation.SystemRoot
    val isModelsDir = currentLocation is FsLocation.SystemRoot && currentLocation.absolutePath.endsWith("/models")
    val canGoUp = when (currentLocation) {
        is FsLocation.LocalWorkspace -> currentLocation.relativePath.isNotBlank()
        is FsLocation.SystemRoot -> currentLocation.absolutePath.trimEnd('/').isNotEmpty()
        is FsLocation.SafTree -> currentLocation.breadcrumb.isNotEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // Mounted Roots & SAF Controls Strip
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(vertical = 8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                MountChip(
                    label = "~/workspace",
                    selected = isWorkspace,
                    onClick = onSwitchToWorkspace
                )
            }
            item {
                MountChip(
                    label = "/",
                    selected = isSystemRoot && !isModelsDir,
                    onClick = onSwitchToSystemRoot
                )
            }
            item {
                MountChip(
                    label = "~/models",
                    selected = isModelsDir,
                    onClick = onSwitchToModelsDir
                )
            }
            items(mountedDirs, key = { it.uriString }) { mount ->
                val selected = currentLocation is FsLocation.SafTree &&
                    currentLocation.treeUriString == mount.uriString
                MountChip(
                    label = "/mnt/${mount.displayName}",
                    selected = selected,
                    onClick = { onSwitchToMounted(mount) },
                    onRemove = { onUnmountDir(mount.uriString) }
                )
            }
            item {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(cs.primary.copy(alpha = 0.14f))
                        .border(1.dp, cs.primary, RoundedCornerShape(6.dp))
                        .clickable(onClick = onRequestMountFolder)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("mount_folder_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DriveFolderUpload,
                        contentDescription = "Mount folder",
                        tint = cs.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "+ MOUNT DIR",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.background)
                        .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                        .clickable(onClick = onRequestPickFile)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("pick_file_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = "Open any device file",
                        tint = cs.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "OPEN FILE",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.secondary
                    )
                }
            }
        }

        // Current Path Breadcrumb & Workspace Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceElevated)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canGoUp) {
                IconButton(
                    onClick = onNavigateUp,
                    modifier = Modifier.testTag("fs_up_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Parent directory",
                        tint = cs.primary
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
            }

            Text(
                text = currentLocation.displayPath(),
                style = MaterialTheme.typography.titleSmall,
                color = cs.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (isWorkspace) {
                IconButton(
                    onClick = { showNewFileDialog = true },
                    modifier = Modifier.testTag("fs_new_file_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.NoteAdd,
                        contentDescription = "Create new file",
                        tint = cs.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { showNewFolderDialog = true },
                    modifier = Modifier.testTag("fs_new_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CreateNewFolder,
                        contentDescription = "Create new directory",
                        tint = cs.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = palette.border, thickness = 0.75.dp)

        // File List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (canGoUp) {
                item(key = "fs_parent_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface.copy(alpha = 0.7f))
                            .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                            .clickable(onClick = onNavigateUp)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = "Go up",
                            tint = palette.warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "..  (parent directory)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.warning,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (entries.isEmpty()) {
                item(key = "fs_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isSystemRoot) {
                                "This directory is empty or restricted by Android Scoped Storage / SELinux. Tap '+ MOUNT DIR' once to grant native in-tab access to Downloads, Documents, or any phone folder."
                            } else {
                                "Directory is empty. Use + icons above or CLI `touch` / `mkdir` / `mount`."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textMuted
                        )
                        if (isSystemRoot) {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(cs.primary.copy(alpha = 0.14f))
                                    .border(1.dp, cs.primary, RoundedCornerShape(8.dp))
                                    .clickable(onClick = onRequestMountFolder)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DriveFolderUpload,
                                    contentDescription = "Mount phone folder",
                                    tint = cs.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "+ MOUNT PHONE FOLDER IN TAB",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                items(entries, key = { it.id }) { entry ->
                    FileEntryRow(
                        entry = entry,
                        formattedDate = if (entry.lastModifiedMs > 0) dateFmt.format(Date(entry.lastModifiedMs)) else "",
                        onClick = { onNavigateInto(entry) },
                        onOpenExternal = if (!entry.isDirectory) ({ onOpenWithSystemHandler(entry) }) else null,
                        onDelete = if (entry.localPath != null) ({ onDeleteLocalEntry(entry) }) else null
                    )
                }
            }
        }
    }

    // File Preview & Editor Bottom Sheet
    if (filePreview != null) {
        var isEditing by remember(filePreview.entry.id) { mutableStateOf(false) }
        var editDraft by remember(filePreview.entry.id, filePreview.content) {
            mutableStateOf(filePreview.content)
        }
        ModalBottomSheet(
            onDismissRequest = onDismissPreview,
            containerColor = palette.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = filePreview.entry.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${FuzzySearchEngine.formatSize(filePreview.entry.sizeBytes)}  |  ${filePreview.entry.mimeType}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                    if (!filePreview.isBinary) {
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(filePreview.content)) }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy file contents",
                                tint = palette.textMuted
                            )
                        }
                    }
                    if (filePreview.isEditable) {
                        IconButton(
                            onClick = {
                                if (isEditing) {
                                    onSavePreviewEdits(editDraft)
                                    isEditing = false
                                } else {
                                    isEditing = true
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isEditing) Icons.Filled.Save else Icons.Filled.Edit,
                                contentDescription = if (isEditing) "Save edits" else "Edit file",
                                tint = cs.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = { onOpenWithSystemHandler(filePreview.entry) },
                        modifier = Modifier.testTag("open_system_handler_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open with default system handler",
                            tint = cs.secondary
                        )
                    }
                }

                HorizontalDivider(color = palette.border)

                if (isEditing) {
                    OutlinedTextField(
                        value = editDraft,
                        onValueChange = { editDraft = it },
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 380.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 380.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.background)
                            .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = filePreview.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { onOpenWithSystemHandler(filePreview.entry) }) {
                        Text("OPEN WITH SYSTEM APP", color = cs.secondary)
                    }
                    TextButton(onClick = onDismissPreview) {
                        Text("CLOSE", color = cs.primary)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showNewFileDialog) {
        var fileName by remember { mutableStateOf("") }
        var fileBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            containerColor = palette.surface,
            title = { Text("Create Workspace File", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        label = { Text("Filename (e.g. todo.md)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = fileBody,
                        onValueChange = { fileBody = it },
                        label = { Text("Initial content (optional)") },
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (fileName.isNotBlank()) {
                            onCreateFile(fileName.trim(), fileBody)
                            showNewFileDialog = false
                        }
                    }
                ) { Text("CREATE", color = cs.primary) }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("CANCEL") }
            }
        )
    }

    if (showNewFolderDialog) {
        var dirName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = palette.surface,
            title = { Text("Create Workspace Directory", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = dirName,
                    onValueChange = { dirName = it },
                    label = { Text("Directory name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (dirName.isNotBlank()) {
                            onCreateFolder(dirName.trim())
                            showNewFolderDialog = false
                        }
                    }
                ) { Text("MKDIR", color = cs.primary) }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("CANCEL") }
            }
        )
    }
}

@Composable
private fun MountChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) cs.primary.copy(alpha = 0.16f) else palette.background)
            .border(1.dp, if (selected) cs.primary else palette.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) cs.primary else palette.textPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
        if (onRemove != null && selected) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Unmount $label",
                tint = palette.error,
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onRemove)
            )
        }
    }
}

@Composable
private fun FileEntryRow(
    entry: FsEntry,
    formattedDate: String,
    onClick: () -> Unit,
    onOpenExternal: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surface)
            .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
            contentDescription = if (entry.isDirectory) "Directory" else "File",
            tint = if (entry.isDirectory) cs.secondary else cs.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (entry.isDirectory) "${entry.name}/" else entry.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (entry.isDirectory) cs.secondary else palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (entry.isDirectory) {
                    "dir  |  $formattedDate"
                } else {
                    "${FuzzySearchEngine.formatSize(entry.sizeBytes)}  |  $formattedDate"
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
                maxLines = 1
            )
        }
        if (onOpenExternal != null) {
            IconButton(onClick = onOpenExternal) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open ${entry.name} with default app",
                    tint = cs.secondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete ${entry.name}",
                    tint = palette.error.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
