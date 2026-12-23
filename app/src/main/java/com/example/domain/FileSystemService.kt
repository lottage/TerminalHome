package com.example.domain

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class FileSystemService(private val context: Context) {

    private val workspaceRoot: File by lazy {
        File(context.filesDir, "workspace").apply {
            if (!exists()) mkdirs()
        }
    }

    suspend fun ensureSeededWorkspace() = withContext(Dispatchers.IO) {
        if (!workspaceRoot.exists()) workspaceRoot.mkdirs()
        val readme = File(workspaceRoot, "README.md")
        if (!readme.exists()) {
            readme.writeText(
                """
                # TermHome Workspace (~/workspace)

                Welcome to your local CLI sandbox & file navigator.

                ## Quick Commands
                - `ls` / `ll`             List files in current directory
                - `cd <dir>` / `cd ..`    Change directory
                - `cat README.md`         Preview file in terminal
                - `touch notes/todo.md`   Create a file
                - `mkdir projects`        Create a folder
                - `open README.md`        Open with system handler or preview
                - `mount`                 Mount any Android folder via Storage Access Framework
                - `alias code=<app>`      Create instant mnemonic alias
                - `theme monokai`         Switch terminal color scheme
                - `ai <prompt>`           Ask Gemini or your Local LLM
                """.trimIndent()
            )
        }
        val notesDir = File(workspaceRoot, "notes").apply { if (!exists()) mkdirs() }
        val scratch = File(notesDir, "scratch.md")
        if (!scratch.exists()) {
            scratch.writeText(
                """
                # Engineering Scratchpad

                - [x] Configure TermHome aliases (`alias browser=...`)
                - [ ] Mount Downloads or Projects folder via SAF (`mount`)
                - [ ] Test local Ollama/LM Studio endpoint in AI tab
                """.trimIndent()
            )
        }
        val scriptsDir = File(workspaceRoot, "scripts").apply { if (!exists()) mkdirs() }
        val cheatsheet = File(scriptsDir, "git_cheatsheet.txt")
        if (!cheatsheet.exists()) {
            cheatsheet.writeText(
                """
                git log --oneline --graph --decorate -n 20
                git rebase -i HEAD~5
                git diff --stat main...HEAD
                git bisect start && git bisect bad && git bisect good <rev>
                """.trimIndent()
            )
        }
    }

    suspend fun listDirectory(location: FsLocation): Result<List<FsEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            when (location) {
                is FsLocation.LocalWorkspace -> listLocalDirectory(location.relativePath)
                is FsLocation.SystemRoot -> listSystemDirectory(location.absolutePath)
                is FsLocation.SafTree -> listSafDirectory(location.treeUriString, location.documentId)
            }
        }
    }

    fun getModelsDirectoryPath(): String {
        val dir = context.getExternalFilesDir("models") ?: File(context.filesDir, "models")
        if (!dir.exists()) dir.mkdirs()
        return dir.absolutePath
    }

    private fun listSystemDirectory(absolutePath: String): List<FsEntry> {
        val normalized = absolutePath.ifBlank { "/" }
        val dir = File(normalized)
        val rawFiles = dir.listFiles()
        if (rawFiles == null) {
            if (normalized == "/") {
                // On Android 11+ SELinux hides direct `/` listing for untrusted apps; expose real browsable mount points
                val knownRoots = listOf(
                    "/system",
                    "/vendor",
                    "/product",
                    "/etc",
                    "/proc",
                    "/storage/emulated/0",
                    getModelsDirectoryPath(),
                    context.filesDir.absolutePath
                ).distinct()
                return knownRoots.mapNotNull { path ->
                    val f = File(path)
                    if (!f.exists()) return@mapNotNull null
                    FsEntry(
                        id = "sys:$path",
                        name = if (path == getModelsDirectoryPath()) "models (GGUF)" else path.removePrefix("/"),
                        isDirectory = f.isDirectory,
                        sizeBytes = runCatching { f.listFiles()?.size?.toLong() ?: 0L }.getOrDefault(0L),
                        lastModifiedMs = f.lastModified(),
                        mimeType = "inode/directory",
                        absolutePath = path
                    )
                }
            }
            throw IllegalAccessException(
                "Android Scoped Storage / SELinux restricts direct listing of $normalized. Use '+ MOUNT DIR' once to browse user folders natively inside this tab."
            )
        }
        return rawFiles
            .map { file ->
                FsEntry(
                    id = "sys:${file.absolutePath}",
                    name = file.name,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isDirectory) runCatching { file.listFiles()?.size?.toLong() ?: 0L }.getOrDefault(0L) else file.length(),
                    lastModifiedMs = file.lastModified(),
                    mimeType = if (file.isDirectory) "inode/directory" else guessMimeType(file.name),
                    absolutePath = file.absolutePath
                )
            }
            .sortedWith(compareBy<FsEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun listLocalDirectory(relativePath: String): List<FsEntry> {
        val targetDir = resolveLocalFile(relativePath)
        if (!targetDir.exists() || !targetDir.isDirectory) {
            throw IllegalArgumentException("Directory not found: ~/workspace/$relativePath")
        }
        val files = targetDir.listFiles().orEmpty()
        return files
            .map { file ->
                val rel = file.relativeTo(workspaceRoot).path
                FsEntry(
                    id = "local:$rel",
                    name = file.name,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isDirectory) file.listFiles()?.size?.toLong() ?: 0L else file.length(),
                    lastModifiedMs = file.lastModified(),
                    mimeType = if (file.isDirectory) "inode/directory" else guessMimeType(file.name),
                    localPath = rel
                )
            }
            .sortedWith(compareBy<FsEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun listSafDirectory(treeUriString: String, parentDocumentId: String): List<FsEntry> {
        val treeUri = Uri.parse(treeUriString)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val entries = mutableListOf<FsEntry>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val docId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else continue
                val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else docId
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "application/octet-stream"
                val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                val mod = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                entries.add(
                    FsEntry(
                        id = "saf:$treeUriString::$docId",
                        name = name,
                        isDirectory = isDir,
                        sizeBytes = size,
                        lastModifiedMs = mod,
                        mimeType = mime,
                        safTreeUri = treeUriString,
                        safDocumentId = docId
                    )
                )
            }
        }
        return entries.sortedWith(compareBy<FsEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun buildRootLocationForSafTree(treeUri: Uri): FsLocation.SafTree {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val label = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "mounted" }
        return FsLocation.SafTree(
            treeUriString = treeUri.toString(),
            treeName = label,
            documentId = docId,
            breadcrumb = emptyList()
        )
    }

    fun navigateUp(location: FsLocation): FsLocation? = when (location) {
        is FsLocation.LocalWorkspace -> {
            if (location.relativePath.isBlank()) null
            else {
                val parent = location.relativePath.substringBeforeLast('/', "")
                FsLocation.LocalWorkspace(parent)
            }
        }
        is FsLocation.SystemRoot -> {
            val clean = location.absolutePath.trimEnd('/')
            if (clean.isEmpty()) null
            else {
                val parent = File(clean).parent ?: "/"
                FsLocation.SystemRoot(parent)
            }
        }
        is FsLocation.SafTree -> {
            if (location.breadcrumb.isEmpty()) null
            else {
                val newCrumbs = location.breadcrumb.dropLast(1)
                val parentDocId = newCrumbs.lastOrNull()?.second
                    ?: DocumentsContract.getTreeDocumentId(Uri.parse(location.treeUriString))
                location.copy(documentId = parentDocId, breadcrumb = newCrumbs)
            }
        }
    }

    fun enterDirectory(current: FsLocation, entry: FsEntry): FsLocation {
        return when {
            entry.localPath != null -> FsLocation.LocalWorkspace(entry.localPath)
            entry.absolutePath != null -> FsLocation.SystemRoot(entry.absolutePath)
            entry.safTreeUri != null && entry.safDocumentId != null && current is FsLocation.SafTree -> {
                current.copy(
                    documentId = entry.safDocumentId,
                    breadcrumb = current.breadcrumb + (entry.name to entry.safDocumentId)
                )
            }
            else -> current
        }
    }

    suspend fun readFilePreview(entry: FsEntry, maxBytes: Int = 64 * 1024): Result<FilePreviewState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val isTextLike = isLikelyText(entry.name, entry.mimeType)
                if (!isTextLike) {
                    return@runCatching FilePreviewState(
                        entry = entry,
                        content = "Binary file (${FuzzySearchEngine.formatSize(entry.sizeBytes)}, ${entry.mimeType}). Use 'Open with System App' to view.",
                        isEditable = false,
                        isBinary = true
                    )
                }

                val bytes = when {
                    entry.localPath != null -> {
                        val file = resolveLocalFile(entry.localPath)
                        file.inputStream().use { it.readUpToBytes(maxBytes) }
                    }
                    entry.absolutePath != null -> {
                        val file = File(entry.absolutePath)
                        file.inputStream().use { it.readUpToBytes(maxBytes) }
                    }
                    entry.safTreeUri != null && entry.safDocumentId != null -> {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(
                            Uri.parse(entry.safTreeUri),
                            entry.safDocumentId
                        )
                        context.contentResolver.openInputStream(docUri)?.use { it.readUpToBytes(maxBytes) }
                            ?: throw IllegalStateException("Cannot read SAF file stream")
                    }
                    else -> throw IllegalArgumentException("Unsupported file location")
                }

                val truncated = entry.sizeBytes > maxBytes
                val text = String(bytes, Charsets.UTF_8) + if (truncated) "\n\n--- [truncated at 64KB] ---" else ""
                FilePreviewState(
                    entry = entry,
                    content = text,
                    isEditable = entry.localPath != null && !truncated,
                    isBinary = false
                )
            }
        }

    suspend fun writeLocalFile(location: FsLocation.LocalWorkspace, fileName: String, content: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeRel = combineRelativePath(location.relativePath, fileName)
                val target = resolveLocalFile(safeRel)
                target.parentFile?.mkdirs()
                target.writeText(content)
                safeRel
            }
        }

    suspend fun saveEditedLocalFile(localPath: String, newContent: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = resolveLocalFile(localPath)
                file.writeText(newContent)
            }
        }

    suspend fun createLocalDirectory(location: FsLocation.LocalWorkspace, dirName: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeRel = combineRelativePath(location.relativePath, dirName)
                val target = resolveLocalFile(safeRel)
                if (!target.exists() && !target.mkdirs()) {
                    throw IllegalStateException("Failed to create directory $safeRel")
                }
                safeRel
            }
        }

    suspend fun deleteLocalEntry(localPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveLocalFile(localPath)
            if (!file.exists()) throw IllegalArgumentException("Not found: $localPath")
            if (!file.deleteRecursively()) throw IllegalStateException("Failed to delete $localPath")
        }
    }

    suspend fun searchLocalFiles(query: String): List<FsEntry> = withContext(Dispatchers.IO) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return@withContext emptyList()
        workspaceRoot.walkTopDown()
            .filter { it != workspaceRoot && it.name.lowercase().contains(q) }
            .take(30)
            .map { file ->
                val rel = file.relativeTo(workspaceRoot).path
                FsEntry(
                    id = "local:$rel",
                    name = rel,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isDirectory) 0L else file.length(),
                    lastModifiedMs = file.lastModified(),
                    mimeType = if (file.isDirectory) "inode/directory" else guessMimeType(file.name),
                    localPath = rel
                )
            }
            .toList()
    }

    fun openWithSystemHandler(entry: FsEntry): Result<Unit> = runCatching {
        val (uri, mime) = when {
            entry.localPath != null -> {
                val file = resolveLocalFile(entry.localPath)
                val providerUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                providerUri to guessMimeType(file.name)
            }
            entry.safTreeUri != null && entry.safDocumentId != null -> {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(
                    Uri.parse(entry.safTreeUri),
                    entry.safDocumentId
                )
                docUri to entry.mimeType.ifBlank { "*/*" }
            }
            else -> throw IllegalArgumentException("Unsupported entry")
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open ${entry.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun openArbitraryUriWithSystemHandler(uri: Uri): Result<Unit> = runCatching {
        val mime = context.contentResolver.getType(uri) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open file").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    suspend fun buildWorkspaceContextSnapshot(
        maxFiles: Int = 10,
        maxCharsPerFile: Int = 1400
    ): String = withContext(Dispatchers.IO) {
        if (!workspaceRoot.exists()) return@withContext "(~/workspace is empty)"
        val allEntries = workspaceRoot.walkTopDown()
            .filter { it != workspaceRoot }
            .sortedBy { it.relativeTo(workspaceRoot).path }
            .toList()
        buildString {
            append("Tree (~/workspace):\n")
            allEntries.take(40).forEach { file ->
                val rel = file.relativeTo(workspaceRoot).path
                append(if (file.isDirectory) "  $rel/\n" else "  $rel (${file.length()} B)\n")
            }
            val textFiles = allEntries.filter { !it.isDirectory && isLikelyText(it.name, guessMimeType(it.name)) }
            textFiles.take(maxFiles).forEach { file ->
                val rel = file.relativeTo(workspaceRoot).path
                val snippet = runCatching {
                    file.inputStream().use { String(it.readUpToBytes(maxCharsPerFile * 2), Charsets.UTF_8) }
                }.getOrDefault("").take(maxCharsPerFile)
                if (snippet.isNotBlank()) {
                    append("\n--- FILE: $rel ---\n")
                    append(snippet)
                    append("\n")
                }
            }
        }
    }

    suspend fun buildSafContextSnapshot(
        treeUriString: String,
        displayName: String,
        maxFiles: Int = 6,
        maxCharsPerFile: Int = 1300
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(treeUriString.isNotBlank()) { "No mounted SAF drive selected." }
            val treeUri = Uri.parse(treeUriString)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val label = displayName.ifBlank { "mounted" }

            val discovered = mutableListOf<Pair<String, FsEntry>>()
            val topEntries = listSafDirectory(treeUriString, rootDocId)
            for (entry in topEntries) {
                discovered += entry.name to entry
                if (entry.isDirectory && entry.safDocumentId != null && discovered.size < 45) {
                    val subEntries = runCatching {
                        listSafDirectory(treeUriString, entry.safDocumentId)
                    }.getOrDefault(emptyList())
                    for (sub in subEntries.take(15)) {
                        discovered += "${entry.name}/${sub.name}" to sub
                    }
                }
            }

            if (discovered.isEmpty()) {
                return@runCatching "Mounted SAF Drive (/mnt/$label) is currently empty."
            }

            buildString {
                append("Mounted SAF Drive (/mnt/$label):\n")
                discovered.take(45).forEach { (rel, entry) ->
                    append(if (entry.isDirectory) "  $rel/\n" else "  $rel (${entry.sizeBytes} B)\n")
                }
                val textEntries = discovered.filter { (_, e) ->
                    !e.isDirectory && e.sizeBytes <= 64_000L && isLikelyText(e.name, e.mimeType)
                }
                for ((rel, entry) in textEntries.take(maxFiles)) {
                    val docId = entry.safDocumentId ?: continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val snippet = runCatching {
                        context.contentResolver.openInputStream(docUri)?.use {
                            String(it.readUpToBytes(maxCharsPerFile * 2), Charsets.UTF_8)
                        }
                    }.getOrNull().orEmpty().take(maxCharsPerFile)
                    if (snippet.isNotBlank()) {
                        append("\n--- FILE: $rel ---\n")
                        append(snippet)
                        append("\n")
                    }
                }
            }
        }
    }

    suspend fun createSafDirectory(
        treeUriString: String,
        relativePath: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(treeUriString.isNotBlank()) { "No mounted SAF drive selected." }
            val safePath = sanitizeRemoteRelativePath(relativePath)
            val treeUri = Uri.parse(treeUriString)
            ensureSafDirectoryPath(treeUri, treeUriString, safePath.split('/'))
            "Created folder '$safePath' on mounted drive"
        }
    }

    suspend fun writeSafFile(
        treeUriString: String,
        relativePath: String,
        content: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(treeUriString.isNotBlank()) { "No mounted SAF drive selected." }
            val safePath = sanitizeRemoteRelativePath(relativePath)
            val segments = safePath.split('/')
            val fileName = segments.last()
            val treeUri = Uri.parse(treeUriString)

            val parentDocId = if (segments.size > 1) {
                ensureSafDirectoryPath(treeUri, treeUriString, segments.dropLast(1))
            } else {
                DocumentsContract.getTreeDocumentId(treeUri)
            }

            val existing = listSafDirectory(treeUriString, parentDocId)
                .firstOrNull { !it.isDirectory && it.name == fileName }

            val targetDocUri = if (existing?.safDocumentId != null) {
                DocumentsContract.buildDocumentUriUsingTree(treeUri, existing.safDocumentId)
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val mime = guessMimeType(fileName)
                DocumentsContract.createDocument(context.contentResolver, parentUri, mime, fileName)
                    ?: throw IllegalStateException("Unable to create '$fileName' on mounted SAF drive.")
            }

            val stream = context.contentResolver.openOutputStream(targetDocUri, "wt")
                ?: context.contentResolver.openOutputStream(targetDocUri, "w")
                ?: throw IllegalStateException("Unable to open output stream for '$safePath'.")
            stream.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            "Saved $safePath to mounted drive"
        }
    }

    private fun ensureSafDirectoryPath(
        treeUri: Uri,
        treeUriString: String,
        segments: List<String>
    ): String {
        var currentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        for (segment in segments) {
            val existing = listSafDirectory(treeUriString, currentDocId)
                .firstOrNull { it.isDirectory && it.name == segment }
            if (existing?.safDocumentId != null) {
                currentDocId = existing.safDocumentId
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId)
                val createdUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    segment
                ) ?: throw IllegalStateException("Unable to create directory '$segment' on mounted SAF drive.")
                currentDocId = DocumentsContract.getDocumentId(createdUri)
            }
        }
        return currentDocId
    }

    suspend fun listAllWorkspaceTextFiles(): List<FsEntry> = withContext(Dispatchers.IO) {
        if (!workspaceRoot.exists()) return@withContext emptyList()
        workspaceRoot.walkTopDown()
            .filter { it != workspaceRoot && !it.isDirectory && isLikelyText(it.name, guessMimeType(it.name)) }
            .map { file ->
                val rel = file.relativeTo(workspaceRoot).path
                FsEntry(
                    id = "local:$rel",
                    name = rel,
                    isDirectory = false,
                    sizeBytes = file.length(),
                    lastModifiedMs = file.lastModified(),
                    mimeType = guessMimeType(file.name),
                    localPath = rel
                )
            }
            .sortedBy { it.name.lowercase() }
            .toList()
    }

    suspend fun readUriAsText(uri: Uri, maxBytes: Int = 48 * 1024): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "document.txt"
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) displayName = name
                    }
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readUpToBytes(maxBytes) }
                    ?: throw IllegalStateException("Cannot read document stream")
                val text = String(bytes, Charsets.UTF_8)
                displayName to text
            }
        }

    suspend fun decodeBitmapFromUri(uri: Uri, maxDim: Int = 1024): Result<Pair<String, Bitmap>> =
        withContext(Dispatchers.IO) {
            runCatching {
                var displayName = "photo.jpg"
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) displayName = name
                    }
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                val largest = maxOf(bounds.outWidth, bounds.outHeight)
                while (largest / sample > maxDim) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: throw IllegalStateException("Unable to decode image")
                displayName to bmp
            }
        }

    suspend fun saveBitmapToWorkspace(bitmap: Bitmap, relativePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeRel = relativePath.trim().trimStart('/')
                val target = resolveLocalFile(safeRel)
                target.parentFile?.mkdirs()
                FileOutputStream(target).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                safeRel
            }
        }

    private val customWallpaperFile: File
        get() = File(context.filesDir, "custom_wallpaper.jpg")

    suspend fun saveCustomWallpaperFromUri(uri: Uri, maxDim: Int = 1920): Result<Bitmap> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (_, bmp) = decodeBitmapFromUri(uri, maxDim = maxDim).getOrThrow()
                FileOutputStream(customWallpaperFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                bmp
            }
        }

    suspend fun loadCustomWallpaperBitmap(): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val file = customWallpaperFile
            if (!file.exists()) return@runCatching null
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    suspend fun clearCustomWallpaper() = withContext(Dispatchers.IO) {
        runCatching { customWallpaperFile.delete() }
    }

    suspend fun inspectDocumentMeta(uri: Uri): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "model.gguf"
            var sizeBytes = 0L
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (c.moveToFirst()) {
                    if (nameIdx >= 0) {
                        val n = c.getString(nameIdx)
                        if (!n.isNullOrBlank()) displayName = n
                    }
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                        sizeBytes = c.getLong(sizeIdx)
                    }
                }
            }
            displayName to sizeBytes
        }
    }

    private fun resolveLocalFile(relativePath: String): File {
        val cleaned = relativePath.trim().trimStart('/')
        val candidate = if (cleaned.isEmpty()) workspaceRoot else File(workspaceRoot, cleaned)
        val canonicalRoot = workspaceRoot.canonicalPath
        val canonicalCandidate = candidate.canonicalPath
        if (canonicalCandidate != canonicalRoot && !canonicalCandidate.startsWith("$canonicalRoot${File.separator}")) {
            throw SecurityException("Path traversal outside ~/workspace is not allowed")
        }
        return candidate
    }

    private fun combineRelativePath(base: String, child: String): String {
        val cleanChild = child.trim().trimStart('/')
        return if (base.isBlank()) cleanChild else "$base/$cleanChild"
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "md", "txt", "kt", "kts", "java", "py", "js", "ts", "tsx", "json", "xml",
            "yaml", "yml", "toml", "sh", "bash", "zsh", "c", "cpp", "h", "rs", "go",
            "sql", "log", "csv", "ini", "conf", "gradle", "properties" -> "text/plain"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }

    private fun isLikelyText(name: String, mime: String): Boolean {
        if (mime.startsWith("text/") || mime == "application/json" || mime == "application/xml") return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf(
            "md", "txt", "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "json", "xml",
            "yaml", "yml", "toml", "sh", "bash", "zsh", "c", "cpp", "h", "hpp", "rs", "go",
            "sql", "log", "csv", "ini", "conf", "cfg", "env", "gradle", "properties", "html", "css"
        )
    }

    private fun InputStream.readUpToBytes(maxBytes: Int): ByteArray {
        if (maxBytes <= 0) return ByteArray(0)
        val out = ByteArrayOutputStream(minOf(maxBytes, 8192))
        val buffer = ByteArray(minOf(maxBytes, 8192))
        var remaining = maxBytes
        while (remaining > 0) {
            val readCount = read(buffer, 0, minOf(buffer.size, remaining))
            if (readCount <= 0) break
            out.write(buffer, 0, readCount)
            remaining -= readCount
        }
        return out.toByteArray()
    }
}
