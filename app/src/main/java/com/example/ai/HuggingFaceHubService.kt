package com.example.ai

import android.app.ActivityManager
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class HfSortOption(val label: String, val apiParam: String) {
    DOWNLOADS("Most Downloaded", "downloads"),
    LIKES("Most Liked", "likes"),
    RECENT("Recently Updated", "lastModified")
}

enum class RamFitRating(val label: String) {
    FITS("FITS RAM"),
    TIGHT("TIGHT FIT"),
    LARGE("DESKTOP / LAN")
}

data class HfModelSummary(
    val repoId: String,
    val author: String,
    val modelName: String,
    val downloads: Long,
    val likes: Int,
    val tags: List<String>,
    val lastModified: String,
    val gated: Boolean
)

data class HfGgufFile(
    val repoId: String,
    val fileName: String,
    val sizeBytes: Long,
    val quantization: String,
    val downloadUrl: String
)

data class DownloadedGgufModel(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val quantization: String,
    val modifiedMs: Long
)

data class HfDownloadProgress(
    val repoId: String,
    val fileName: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

class HuggingFaceHubService(private val context: Context) {

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getModelsDirectory(): File {
        val base = context.getExternalFilesDir("models") ?: File(context.filesDir, "models")
        if (!base.exists()) base.mkdirs()
        return base
    }

    fun readDeviceTotalRamBytes(): Long {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            info.totalMem
        }.getOrDefault(0L)
    }

    fun evaluateRamFit(sizeBytes: Long, totalRamBytes: Long = readDeviceTotalRamBytes()): RamFitRating {
        if (sizeBytes <= 0L || totalRamBytes <= 0L) return RamFitRating.TIGHT
        // GGUF weights + KV cache overhead (~1.25x file size)
        val estimatedRam = (sizeBytes * 1.25).toLong()
        val ratio = estimatedRam.toDouble() / totalRamBytes.toDouble()
        return when {
            ratio <= 0.55 -> RamFitRating.FITS
            ratio <= 0.82 -> RamFitRating.TIGHT
            else -> RamFitRating.LARGE
        }
    }

    fun listDownloadedModels(): List<DownloadedGgufModel> {
        val dir = getModelsDirectory()
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".gguf", ignoreCase = true) }
            ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }.map { file ->
            DownloadedGgufModel(
                fileName = file.name,
                absolutePath = file.absolutePath,
                sizeBytes = file.length(),
                quantization = detectQuantizationTag(file.name),
                modifiedMs = file.lastModified()
            )
        }
    }

    fun deleteDownloadedModel(absolutePath: String): Boolean {
        val dir = getModelsDirectory().canonicalFile
        val target = File(absolutePath).canonicalFile
        if (!target.path.startsWith(dir.path)) return false
        return target.delete()
    }

    suspend fun searchGgufModels(
        query: String,
        sort: HfSortOption = HfSortOption.DOWNLOADS,
        hfToken: String = "",
        limit: Int = 24
    ): Result<List<HfModelSummary>> = withContext(Dispatchers.IO) {
        try {
            val trimmed = query.trim()
            val encodedQuery = URLEncoder.encode(trimmed, "UTF-8")
            val url = buildString {
                append("https://huggingface.co/api/models?filter=gguf&sort=")
                append(sort.apiParam)
                append("&direction=-1&limit=")
                append(limit)
                if (encodedQuery.isNotEmpty()) {
                    append("&search=")
                    append(encodedQuery)
                }
            }
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "TermHome-Android/1.0")
                .apply {
                    if (hfToken.isNotBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
                }
                .get()
                .build()

            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Hugging Face HTTP ${resp.code}"))
                }
                val raw = resp.body?.string().orEmpty()
                val arr = JSONArray(raw)
                val results = ArrayList<HfModelSummary>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val repoId = obj.optString("id").ifBlank { obj.optString("modelId") }.trim()
                    if (repoId.isBlank()) continue
                    val author = repoId.substringBefore("/", missingDelimiterValue = "community")
                    val modelName = repoId.substringAfter("/", missingDelimiterValue = repoId)
                    val tagsArr = obj.optJSONArray("tags")
                    val tags = mutableListOf<String>()
                    if (tagsArr != null) {
                        for (t in 0 until minOf(tagsArr.length(), 10)) {
                            val tag = tagsArr.optString(t).trim()
                            if (tag.isNotEmpty() && !tag.startsWith("region:") && !tag.startsWith("arxiv:")) {
                                tags += tag
                            }
                        }
                    }
                    val gatedVal = obj.opt("gated")
                    val isGated = when (gatedVal) {
                        is Boolean -> gatedVal
                        is String -> gatedVal.equals("auto", true) || gatedVal.equals("manual", true)
                        else -> false
                    }
                    results += HfModelSummary(
                        repoId = repoId,
                        author = author,
                        modelName = modelName,
                        downloads = obj.optLong("downloads", 0L),
                        likes = obj.optInt("likes", 0),
                        tags = tags.take(5),
                        lastModified = obj.optString("lastModified", "").take(10),
                        gated = isGated
                    )
                }
                Result.success(results)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchGgufFiles(
        repoId: String,
        hfToken: String = ""
    ): Result<List<HfGgufFile>> = withContext(Dispatchers.IO) {
        try {
            val safeRepo = repoId.trim().trim('/')
            val url = "https://huggingface.co/api/models/$safeRepo/tree/main?recursive=true"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "TermHome-Android/1.0")
                .apply {
                    if (hfToken.isNotBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
                }
                .get()
                .build()

            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    // Fallback to model detail endpoint (?blobs=true)
                    return@withContext fetchGgufFilesFromModelInfo(safeRepo, hfToken)
                }
                val raw = resp.body?.string().orEmpty()
                val arr = JSONArray(raw)
                val files = mutableListOf<HfGgufFile>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val path = obj.optString("path").trim()
                    if (!path.endsWith(".gguf", ignoreCase = true)) continue
                    // Skip mmproj / split shards only if needed, keep visible with clear label
                    val lfsSize = obj.optJSONObject("lfs")?.optLong("size", 0L) ?: 0L
                    val directSize = obj.optLong("size", 0L)
                    val sizeBytes = if (lfsSize > 0L) lfsSize else directSize
                    val encodedPath = path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                    files += HfGgufFile(
                        repoId = safeRepo,
                        fileName = path,
                        sizeBytes = sizeBytes,
                        quantization = detectQuantizationTag(path),
                        downloadUrl = "https://huggingface.co/$safeRepo/resolve/main/$encodedPath?download=true"
                    )
                }
                val sorted = files.sortedWith(
                    compareBy<HfGgufFile> { quantSortWeight(it.quantization) }
                        .thenBy { it.sizeBytes }
                )
                Result.success(sorted)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchGgufFilesFromModelInfo(repoId: String, hfToken: String): Result<List<HfGgufFile>> {
        val url = "https://huggingface.co/api/models/$repoId?blobs=true"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "TermHome-Android/1.0")
            .apply {
                if (hfToken.isNotBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
            }
            .get()
            .build()

        downloadClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                return Result.failure(IllegalStateException("Hugging Face HTTP ${resp.code} loading files"))
            }
            val root = JSONObject(resp.body?.string().orEmpty())
            val siblings = root.optJSONArray("siblings") ?: JSONArray()
            val files = mutableListOf<HfGgufFile>()
            for (i in 0 until siblings.length()) {
                val obj = siblings.optJSONObject(i) ?: continue
                val path = obj.optString("rfilename").trim()
                if (!path.endsWith(".gguf", ignoreCase = true)) continue
                val lfsSize = obj.optJSONObject("lfs")?.optLong("size", 0L) ?: 0L
                val sizeBytes = if (lfsSize > 0L) lfsSize else obj.optLong("size", 0L)
                val encodedPath = path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                files += HfGgufFile(
                    repoId = repoId,
                    fileName = path,
                    sizeBytes = sizeBytes,
                    quantization = detectQuantizationTag(path),
                    downloadUrl = "https://huggingface.co/$repoId/resolve/main/$encodedPath?download=true"
                )
            }
            val sorted = files.sortedWith(
                compareBy<HfGgufFile> { quantSortWeight(it.quantization) }
                    .thenBy { it.sizeBytes }
            )
            return Result.success(sorted)
        }
    }

    suspend fun downloadGgufFile(
        file: HfGgufFile,
        hfToken: String = "",
        onProgress: (HfDownloadProgress) -> Unit
    ): Result<DownloadedGgufModel> = withContext(Dispatchers.IO) {
        val safeName = file.fileName.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destDir = getModelsDirectory()
        val finalFile = File(destDir, safeName)
        val partFile = File(destDir, "$safeName.part")

        try {
            val req = Request.Builder()
                .url(file.downloadUrl)
                .header("User-Agent", "TermHome-Android/1.0")
                .apply {
                    if (hfToken.isNotBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
                }
                .get()
                .build()

            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = if (resp.code == 401 || resp.code == 403) {
                        " (gated repo — add your Hugging Face token in the portal)"
                    } else ""
                    return@withContext Result.failure(IllegalStateException("Download HTTP ${resp.code}$hint"))
                }
                val body = resp.body ?: return@withContext Result.failure(IllegalStateException("Empty download body"))
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: file.sizeBytes

                val buffer = ByteArray(64 * 1024)
                var downloaded = 0L
                val startMs = System.currentTimeMillis()
                var lastReportMs = 0L

                onProgress(HfDownloadProgress(file.repoId, safeName, 0L, totalBytes, 0L))

                FileOutputStream(partFile).use { out ->
                    body.byteStream().use { input ->
                        var read = input.read(buffer)
                        while (read != -1) {
                            currentCoroutineContext().ensureActive()
                            out.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 200L) {
                                val elapsedSec = ((now - startMs).coerceAtLeast(1L)) / 1000.0
                                val speed = (downloaded / elapsedSec).toLong()
                                onProgress(HfDownloadProgress(file.repoId, safeName, downloaded, totalBytes, speed))
                                lastReportMs = now
                            }
                            read = input.read(buffer)
                        }
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
                onProgress(
                    HfDownloadProgress(
                        repoId = file.repoId,
                        fileName = safeName,
                        bytesDownloaded = finalFile.length(),
                        totalBytes = finalFile.length(),
                        speedBytesPerSec = (finalFile.length() / elapsedSec).toLong()
                    )
                )

                Result.success(
                    DownloadedGgufModel(
                        fileName = finalFile.name,
                        absolutePath = finalFile.absolutePath,
                        sizeBytes = finalFile.length(),
                        quantization = detectQuantizationTag(finalFile.name),
                        modifiedMs = finalFile.lastModified()
                    )
                )
            }
        } catch (e: CancellationException) {
            runCatching { partFile.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            Result.failure(e)
        }
    }

    companion object {
        private val QUANT_REGEX = Regex(
            "(IQ[1-4]_(?:XS|XXS|S|M|NL)|Q[2-8]_(?:K_(?:S|M|L|XL)|0|1|K)|BF16|F16|F32|MXFP4)",
            RegexOption.IGNORE_CASE
        )

        fun detectQuantizationTag(fileName: String): String {
            if (fileName.contains("mmproj", ignoreCase = true)) return "MMPROJ"
            return QUANT_REGEX.find(fileName)?.value?.uppercase(Locale.US) ?: "GGUF"
        }

        private fun quantSortWeight(quant: String): Int = when (quant.uppercase(Locale.US)) {
            "Q4_K_M" -> 0
            "Q4_K_S", "IQ4_XS", "IQ4_NL" -> 1
            "Q5_K_M", "Q5_K_S" -> 2
            "Q6_K" -> 3
            "Q8_0" -> 4
            "Q3_K_M", "Q3_K_S", "Q3_K_L" -> 5
            "Q2_K", "IQ2_XS", "IQ2_XXS" -> 6
            "F16", "BF16" -> 7
            "MMPROJ" -> 99
            else -> 10
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "Unknown"
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            if (gb >= 1.0) return String.format(Locale.US, "%.2f GB", gb)
            val mb = bytes / (1024.0 * 1024.0)
            if (mb >= 1.0) return String.format(Locale.US, "%.1f MB", mb)
            val kb = bytes / 1024.0
            return String.format(Locale.US, "%.0f KB", kb)
        }

        fun formatCount(value: Long): String = when {
            value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
            value >= 1_000L -> String.format(Locale.US, "%.1fk", value / 1_000.0)
            else -> value.toString()
        }
    }
}
