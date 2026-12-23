package com.example.domain

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.data.db.RagChunkEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import kotlin.math.ln

data class ExtractedRagDocument(
    val title: String,
    val originType: String, // "DRIVE", "PHONE", "FOLDER", "WORKSPACE"
    val uriOrPath: String,
    val mimeType: String,
    val text: String
)

data class RetrievedRagChunk(
    val chunk: RagChunkEntity,
    val score: Double
)

data class RagRetrievalResult(
    val matches: List<RetrievedRagChunk>,
    val citedTitles: List<String>,
    val formattedContext: String
)

object SharedRagEngine {

    private const val MAX_FILE_READ_BYTES = 180 * 1024
    private const val MAX_ZIP_ENTRY_BYTES = 256 * 1024
    private const val CHUNK_TARGET_CHARS = 680
    private const val CHUNK_OVERLAP_CHARS = 100
    private const val MAX_CHUNKS_PER_DOC = 60

    private val STOP_WORDS = setOf(
        "the", "and", "for", "that", "this", "with", "from", "your", "have", "are",
        "was", "were", "will", "would", "could", "should", "what", "when", "where",
        "which", "about", "into", "their", "there", "these", "those", "them", "then",
        "than", "also", "just", "some", "more", "most", "very", "such", "only", "over",
        "can", "how", "why", "who", "all", "any", "not", "but", "our", "out", "use"
    )

    private val TOKEN_REGEX = Regex("[a-z0-9_+#.-]{2,}")

    suspend fun extractFromUri(
        context: Context,
        uri: Uri,
        forcedOrigin: String? = null
    ): Result<ExtractedRagDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "document.txt"
            var mimeType = resolver.getType(uri).orEmpty()

            runCatching {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            val name = cursor.getString(nameIdx)
                            if (!name.isNullOrBlank()) displayName = name
                        }
                        val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                        if (mimeIdx >= 0 && mimeType.isBlank()) {
                            mimeType = cursor.getString(mimeIdx).orEmpty()
                        }
                    }
                }
            }

            val authority = uri.authority.orEmpty().lowercase()
            val originType = forcedOrigin ?: when {
                "google.android.apps.docs" in authority || "drive" in authority -> "DRIVE"
                else -> "PHONE"
            }

            val rawText = extractReadableText(context, uri, displayName, mimeType)
            val cleaned = normalizeText(rawText)
            require(cleaned.isNotBlank()) {
                "No readable text extracted from '$displayName'. Supported: Google Docs, .txt, .md, .docx, .odt, .csv, .json, .html, code files, and text PDFs."
            }

            ExtractedRagDocument(
                title = displayName,
                originType = originType,
                uriOrPath = uri.toString(),
                mimeType = mimeType.ifBlank { "text/plain" },
                text = cleaned
            )
        }
    }

    private fun extractReadableText(
        context: Context,
        uri: Uri,
        displayName: String,
        mimeType: String
    ): String {
        val resolver = context.contentResolver
        val lowerName = displayName.lowercase()
        val lowerMime = mimeType.lowercase()

        // 1. Virtual Google Docs / Sheets / Drive typed streams (auto-export as text/plain or text/csv)
        if (lowerMime.startsWith("application/vnd.google-apps.")) {
            val streamTypes = runCatching { resolver.getStreamTypes(uri, "text/*") }.getOrNull().orEmpty()
            val preferredType = streamTypes.firstOrNull { it.contains("plain") || it.contains("csv") }
                ?: streamTypes.firstOrNull()
                ?: "text/plain"
            runCatching {
                resolver.openTypedAssetFileDescriptor(uri, preferredType, null)?.use { afd ->
                    afd.createInputStream().use { input ->
                        val bytes = readBoundedBytes(input, MAX_FILE_READ_BYTES)
                        val text = String(bytes, StandardCharsets.UTF_8)
                        if (text.isNotBlank()) return text
                    }
                }
            }
            // Secondary fallback: export Google Doc as .docx if supported by Drive provider
            runCatching {
                resolver.openTypedAssetFileDescriptor(
                    uri,
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    null
                )?.use { afd ->
                    afd.createInputStream().use { input ->
                        val bytes = readBoundedBytes(input, MAX_ZIP_ENTRY_BYTES)
                        val docText = extractXmlFromZipDocument(bytes, setOf("word/document.xml"))
                        if (docText.isNotBlank()) return docText
                    }
                }
            }
        }

        val bytes = resolver.openInputStream(uri)?.use { input ->
            readBoundedBytes(input, MAX_ZIP_ENTRY_BYTES)
        } ?: throw IllegalStateException("Unable to open file stream for '$displayName'.")

        // 2. Office / OpenDocument XML archives (.docx, .odt)
        if (lowerName.endsWith(".docx") ||
            lowerMime.contains("wordprocessingml") ||
            lowerName.endsWith(".odt") ||
            lowerMime.contains("opendocument.text")
        ) {
            return extractXmlFromZipDocument(bytes, setOf("word/document.xml", "content.xml"))
        }

        // 3. Lightweight text extraction for uncompressed PDFs
        if (lowerName.endsWith(".pdf") || lowerMime == "application/pdf") {
            val pdfText = extractSimplePdfText(bytes)
            if (pdfText.length >= 24) return pdfText
            throw IllegalStateException("'$displayName' appears to be a compressed or scanned PDF. Export it as Google Doc, .docx, .md, or .txt for indexing.")
        }

        // 4. HTML / HTM
        val utf8 = String(bytes.copyOf(bytes.size.coerceAtMost(MAX_FILE_READ_BYTES)), StandardCharsets.UTF_8)
        if (lowerName.endsWith(".html") || lowerName.endsWith(".htm") || lowerMime == "text/html") {
            return stripHtml(utf8)
        }

        // 5. Reject clearly binary payloads (high density of NUL bytes)
        val sampleLen = minOf(bytes.size, 2048)
        val nulCount = (0 until sampleLen).count { bytes[it] == 0.toByte() }
        if (sampleLen > 0 && nulCount > sampleLen / 20) {
            throw IllegalStateException("'$displayName' is a binary file and cannot be indexed as text.")
        }

        return utf8
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun extractXmlFromZipDocument(zipBytes: ByteArray, targetEntries: Set<String>): String {
        val sb = StringBuilder()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.lowercase() in targetEntries) {
                    val xmlBytes = readBoundedBytes(zis, MAX_ZIP_ENTRY_BYTES)
                    val xml = String(xmlBytes, StandardCharsets.UTF_8)
                    val text = xml
                        .replace(Regex("</w:p>|</text:p>|<w:br[^>]*/?>|<text:line-break[^>]*/?>"), "\n")
                        .replace(Regex("<[^>]+>"), " ")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&quot;", "\"")
                        .replace("&apos;", "'")
                    sb.append(text).append("\n")
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return sb.toString()
    }

    private fun extractSimplePdfText(bytes: ByteArray): String {
        val raw = String(bytes, StandardCharsets.ISO_8859_1)
        val sb = StringBuilder()
        val literalRegex = Regex("\\(([^()\\\\]{3,200})\\)\\s*Tj")
        literalRegex.findAll(raw).take(600).forEach { m ->
            val piece = m.groupValues[1].trim()
            if (piece.count { it.isLetterOrDigit() || it == ' ' } >= piece.length * 0.7) {
                sb.append(piece).append(' ')
            }
        }
        return sb.toString()
    }

    private fun stripHtml(html: String): String = html
        .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("</(p|div|li|h[1-6]|tr|br)[^>]*>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")

    fun normalizeText(raw: String): String = raw
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()

    fun chunkDocument(
        documentId: String,
        documentTitle: String,
        rawText: String,
        targetChars: Int = CHUNK_TARGET_CHARS,
        overlapChars: Int = CHUNK_OVERLAP_CHARS,
        maxChunks: Int = MAX_CHUNKS_PER_DOC
    ): List<RagChunkEntity> {
        val text = normalizeText(rawText)
        if (text.isEmpty()) return emptyList()
        if (text.length <= targetChars) {
            return listOf(
                RagChunkEntity(
                    documentId = documentId,
                    chunkIndex = 0,
                    documentTitle = documentTitle,
                    content = text
                )
            )
        }

        val chunks = mutableListOf<RagChunkEntity>()
        var start = 0
        var idx = 0
        while (start < text.length && idx < maxChunks) {
            val hardEnd = (start + targetChars).coerceAtMost(text.length)
            var end = hardEnd
            if (hardEnd < text.length) {
                val windowStart = (start + (targetChars * 0.6).toInt()).coerceAtMost(hardEnd)
                val paraBreak = text.lastIndexOf("\n\n", hardEnd).takeIf { it >= windowStart }
                val lineBreak = text.lastIndexOf('\n', hardEnd).takeIf { it >= windowStart }
                val sentenceBreak = text.lastIndexOf(". ", hardEnd).takeIf { it >= windowStart }?.plus(1)
                val spaceBreak = text.lastIndexOf(' ', hardEnd).takeIf { it >= windowStart }
                end = paraBreak ?: lineBreak ?: sentenceBreak ?: spaceBreak ?: hardEnd
            }
            val slice = text.substring(start, end).trim()
            if (slice.isNotEmpty()) {
                chunks += RagChunkEntity(
                    documentId = documentId,
                    chunkIndex = idx,
                    documentTitle = documentTitle,
                    content = slice
                )
                idx++
            }
            if (end >= text.length) break
            val nextStart = (end - overlapChars).coerceAtLeast(start + 1)
            start = nextStart
        }
        return chunks
    }

    fun retrieveTopChunks(
        query: String,
        allEnabledChunks: List<RagChunkEntity>,
        topK: Int = 5,
        maxTotalChars: Int = 4200
    ): RagRetrievalResult {
        if (allEnabledChunks.isEmpty()) {
            return RagRetrievalResult(emptyList(), emptyList(), "")
        }

        val queryLower = query.trim().lowercase()
        val queryTokens = tokenize(queryLower)
        val n = allEnabledChunks.size.toDouble()

        val tokenizedChunks = allEnabledChunks.map { chunk ->
            val tokens = tokenize(chunk.content)
            val titleTokens = tokenize(chunk.documentTitle)
            Triple(chunk, tokens, titleTokens)
        }

        val avgDocLen = tokenizedChunks.map { it.second.size }.average().coerceAtLeast(1.0)
        val docFreq = mutableMapOf<String, Int>()
        for (q in queryTokens.distinct()) {
            docFreq[q] = tokenizedChunks.count { (_, bodyTokens, titleTokens) ->
                q in bodyTokens || q in titleTokens
            }
        }

        val k1 = 1.5
        val b = 0.75

        val scored = tokenizedChunks.map { (chunk, bodyTokens, titleTokens) ->
            var score = 0.0
            if (queryTokens.isNotEmpty()) {
                val freqMap = bodyTokens.groupingBy { it }.eachCount()
                val docLen = bodyTokens.size.toDouble().coerceAtLeast(1.0)
                for (term in queryTokens.distinct()) {
                    val tf = freqMap[term]?.toDouble() ?: 0.0
                    val df = docFreq[term]?.toDouble() ?: 0.0
                    if (tf > 0.0) {
                        val idf = ln(((n - df + 0.5) / (df + 0.5)) + 1.0)
                        val denom = tf + k1 * (1.0 - b + b * (docLen / avgDocLen))
                        score += idf * ((tf * (k1 + 1.0)) / denom)
                    }
                    if (term in titleTokens) {
                        score += 1.6
                    }
                }
                // Phrase boost for exact multi-word queries
                if (queryLower.length >= 6 && chunk.content.lowercase().contains(queryLower)) {
                    score += 3.5
                }
            }
            RetrievedRagChunk(chunk = chunk, score = score)
        }

        val positiveMatches = scored
            .filter { it.score > 0.0 }
            .sortedByDescending { it.score }
            .take(topK)

        // Fallback for broad prompts like "summarize my files" where lexical overlap may be zero
        val selected = if (positiveMatches.isNotEmpty()) {
            positiveMatches
        } else {
            allEnabledChunks
                .groupBy { it.documentId }
                .values
                .mapNotNull { it.firstOrNull() }
                .take(topK.coerceAtMost(4))
                .map { RetrievedRagChunk(it, 0.1) }
        }

        val sb = StringBuilder()
        val used = mutableListOf<RetrievedRagChunk>()
        var charBudget = maxTotalChars
        for (item in selected) {
            val block = "[KB: ${item.chunk.documentTitle} #${item.chunk.chunkIndex + 1}]\n${item.chunk.content}\n\n"
            if (block.length > charBudget && used.isNotEmpty()) break
            sb.append(block.take(charBudget))
            charBudget -= block.length.coerceAtMost(charBudget)
            used += item
        }

        val citedTitles = used.map { it.chunk.documentTitle }.distinct()
        return RagRetrievalResult(
            matches = used,
            citedTitles = citedTitles,
            formattedContext = sb.toString().trim()
        )
    }

    private fun tokenize(text: String): List<String> = TOKEN_REGEX
        .findAll(text.lowercase())
        .map { it.value }
        .filter { it.length >= 2 && it !in STOP_WORDS }
        .toList()
}
