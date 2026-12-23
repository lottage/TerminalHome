package com.example.domain

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class GitHubRepoSummary(
    val fullName: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val description: String
)

/**
 * Validates and normalizes a relative path for remote workspace targets (GitHub, WebDAV, SAF).
 * Rejects empty paths, leading slashes, backslashes, control characters, and traversal segments.
 */
fun sanitizeRemoteRelativePath(raw: String): String {
    val trimmed = raw.trim()
    require(trimmed.isNotEmpty()) { "Path must not be empty." }
    require(!trimmed.contains('\\')) { "Backslashes are not allowed in workspace paths." }
    require(!trimmed.startsWith("/")) { "Absolute paths are not allowed; use a relative path." }
    require(trimmed.none { it.code < 32 || it == '\u007F' }) { "Control characters are not allowed in paths." }

    val segments = trimmed.split('/').filter { it.isNotEmpty() }
    require(segments.isNotEmpty()) { "Path must contain at least one file or directory name." }
    for (seg in segments) {
        require(seg != "." && seg != "..") { "Path traversal segments ('.' or '..') are not allowed." }
    }
    return segments.joinToString("/")
}

private val TEXT_EXTS = setOf(
    "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx", "json", "md", "txt",
    "xml", "yaml", "yml", "toml", "ini", "cfg", "conf", "sh", "bash", "zsh",
    "css", "scss", "html", "htm", "sql", "gradle", "properties", "csv", "log",
    "rs", "go", "c", "h", "cpp", "hpp", "rb", "php", "swift", "dart", "env",
    "gitignore", "dockerfile", "makefile"
)

private val IGNORED_DIR_PREFIXES = listOf(
    ".git/", "node_modules/", "build/", "dist/", ".gradle/", ".idea/",
    "target/", "vendor/", "__pycache__/", ".venv/", "venv/", "out/"
)

private fun isTextWorkspaceFile(path: String): Boolean {
    val name = path.substringAfterLast('/').lowercase()
    if (name in setOf("readme", "makefile", "dockerfile", "license", "procfile", "gemfile")) return true
    val ext = name.substringAfterLast('.', "")
    return ext in TEXT_EXTS
}

private fun filePriorityScore(path: String): Int {
    val lower = path.lowercase()
    val name = lower.substringAfterLast('/')
    return when {
        name.startsWith("readme") -> 0
        name in setOf("package.json", "build.gradle.kts", "build.gradle", "pyproject.toml", "cargo.toml", "go.mod", "makefile") -> 1
        lower.count { it == '/' } <= 2 -> 2
        else -> 3
    }
}

class GitHubWorkspaceClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val API_HOST = "api.github.com"
        private val REPO_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
        private val BRANCH_REGEX = Regex("^[A-Za-z0-9._/-]+$")
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    private fun validateRepoAndBranch(repo: String, branch: String): Triple<String, String, String> {
        val cleanRepo = repo.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/')
        require(REPO_REGEX.matches(cleanRepo)) { "Repository must be in 'owner/repo' format." }
        val cleanBranch = branch.trim().ifBlank { "main" }
        require(
            BRANCH_REGEX.matches(cleanBranch) &&
                !cleanBranch.contains("..") &&
                !cleanBranch.startsWith("/") &&
                !cleanBranch.endsWith("/")
        ) { "Invalid branch name." }
        val parts = cleanRepo.split('/')
        return Triple(parts[0], parts[1], cleanBranch)
    }

    private fun apiUrlBuilder(): HttpUrl.Builder = HttpUrl.Builder()
        .scheme("https")
        .host(API_HOST)

    private fun authedRequest(url: HttpUrl, token: String): Request.Builder {
        val trimmedToken = token.trim()
        require(trimmedToken.isNotEmpty()) { "GitHub Personal Access Token is required." }
        return Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "TermHome-Antigravity")
            .header("Authorization", "Bearer $trimmedToken")
    }

    suspend fun testConnection(
        token: String,
        repo: String,
        branch: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val (owner, repoName, cleanBranch) = validateRepoAndBranch(repo, branch)
            val url = apiUrlBuilder()
                .addPathSegment("repos")
                .addPathSegment(owner)
                .addPathSegment(repoName)
                .addPathSegment("branches")
                .addPathSegments(cleanBranch)
                .build()
            val req = authedRequest(url, token).get().build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = parseGitHubError(bodyStr, resp.code)
                    throw IllegalStateException(msg)
                }
                val json = JSONObject(bodyStr)
                val sha = json.optJSONObject("commit")?.optString("sha", "").orEmpty().take(7)
                "Connected to $owner/$repoName@$cleanBranch (HEAD ${sha.ifBlank { "ok" }})"
            }
        }
    }

    suspend fun listUserRepos(token: String): Result<List<GitHubRepoSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = apiUrlBuilder()
                .addPathSegment("user")
                .addPathSegment("repos")
                .addQueryParameter("sort", "updated")
                .addQueryParameter("per_page", "15")
                .build()
            val req = authedRequest(url, token).get().build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(bodyStr, resp.code))
                }
                val arr = JSONArray(bodyStr)
                val out = mutableListOf<GitHubRepoSummary>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val fullName = obj.optString("full_name", "")
                    if (fullName.isNotBlank()) {
                        out += GitHubRepoSummary(
                            fullName = fullName,
                            defaultBranch = obj.optString("default_branch", "main").ifBlank { "main" },
                            isPrivate = obj.optBoolean("private", false),
                            description = obj.optString("description", "").take(90)
                        )
                    }
                }
                out
            }
        }
    }

    suspend fun buildRepoContextSnapshot(
        token: String,
        repo: String,
        branch: String,
        maxFiles: Int = 7,
        maxCharsPerFile: Int = 1300
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val (owner, repoName, cleanBranch) = validateRepoAndBranch(repo, branch)
            val treeUrl = apiUrlBuilder()
                .addPathSegment("repos")
                .addPathSegment(owner)
                .addPathSegment(repoName)
                .addPathSegment("git")
                .addPathSegment("trees")
                .addPathSegments(cleanBranch)
                .addQueryParameter("recursive", "1")
                .build()

            val filePaths = mutableListOf<String>()
            var truncated = false

            client.newCall(authedRequest(treeUrl, token).get().build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(bodyStr, resp.code))
                }
                val json = JSONObject(bodyStr)
                truncated = json.optBoolean("truncated", false)
                val tree = json.optJSONArray("tree") ?: JSONArray()
                for (i in 0 until tree.length()) {
                    val item = tree.optJSONObject(i) ?: continue
                    if (item.optString("type") != "blob") continue
                    val path = item.optString("path", "")
                    val size = item.optLong("size", 0L)
                    if (path.isBlank() || size > 64_000L) continue
                    if (IGNORED_DIR_PREFIXES.any { path.startsWith(it) || path.contains("/$it") }) continue
                    filePaths += path
                }
            }

            if (filePaths.isEmpty()) {
                return@runCatching "GitHub Repository $owner/$repoName (branch: $cleanBranch) is currently empty."
            }

            val sb = StringBuilder()
            sb.appendLine("GitHub Repository: $owner/$repoName (branch: $cleanBranch)")
            if (truncated) {
                sb.appendLine("(Note: large repository tree truncated by GitHub API)")
            }
            sb.appendLine("Files (${filePaths.size} visible, showing up to 50):")
            filePaths.take(50).forEach { sb.appendLine("- $it") }

            val candidates = filePaths
                .filter { isTextWorkspaceFile(it) }
                .sortedWith(compareBy<String> { filePriorityScore(it) }.thenBy { it.length })
                .take(maxFiles)

            for (path in candidates) {
                val content = fetchFileText(token, owner, repoName, cleanBranch, path) ?: continue
                sb.appendLine()
                sb.appendLine("--- FILE: $path ---")
                sb.appendLine(content.take(maxCharsPerFile))
            }
            sb.toString().trim()
        }
    }

    private fun fetchFileText(
        token: String,
        owner: String,
        repoName: String,
        branch: String,
        relativePath: String
    ): String? {
        val safePath = runCatching { sanitizeRemoteRelativePath(relativePath) }.getOrNull() ?: return null
        val builder = apiUrlBuilder()
            .addPathSegment("repos")
            .addPathSegment(owner)
            .addPathSegment(repoName)
            .addPathSegment("contents")
        safePath.split('/').forEach { builder.addPathSegment(it) }
        val url = builder.addQueryParameter("ref", branch).build()

        return runCatching {
            client.newCall(authedRequest(url, token).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                if (json.optString("encoding") != "base64") return@use null
                val rawB64 = json.optString("content", "").replace("\n", "").replace("\r", "")
                if (rawB64.isBlank()) return@use ""
                val bytes = Base64.decode(rawB64, Base64.DEFAULT)
                String(bytes, StandardCharsets.UTF_8)
            }
        }.getOrNull()
    }

    suspend fun commitFile(
        token: String,
        repo: String,
        branch: String,
        relativePath: String,
        content: String,
        commitMessage: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val (owner, repoName, cleanBranch) = validateRepoAndBranch(repo, branch)
            val safePath = sanitizeRemoteRelativePath(relativePath)

            val contentUrlBuilder = apiUrlBuilder()
                .addPathSegment("repos")
                .addPathSegment(owner)
                .addPathSegment(repoName)
                .addPathSegment("contents")
            safePath.split('/').forEach { contentUrlBuilder.addPathSegment(it) }
            val getUrl = contentUrlBuilder.build().newBuilder()
                .addQueryParameter("ref", cleanBranch)
                .build()
            val putUrl = contentUrlBuilder.build()

            // Look up existing file SHA so GitHub updates cleanly instead of returning 422
            var existingSha: String? = null
            client.newCall(authedRequest(getUrl, token).get().build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val sha = json.optString("sha", "")
                    if (sha.isNotBlank()) existingSha = sha
                }
            }

            val encoded = Base64.encodeToString(
                content.toByteArray(StandardCharsets.UTF_8),
                Base64.NO_WRAP
            )
            val payload = JSONObject().apply {
                put("message", commitMessage.ifBlank { "[Antigravity] Update $safePath" })
                put("content", encoded)
                put("branch", cleanBranch)
                if (existingSha != null) {
                    put("sha", existingSha)
                }
            }

            val req = authedRequest(putUrl, token)
                .put(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(bodyStr, resp.code))
                }
                val json = JSONObject(bodyStr)
                val commitSha = json.optJSONObject("commit")?.optString("sha", "").orEmpty().take(7)
                "Committed $safePath to $owner/$repoName@$cleanBranch (${commitSha.ifBlank { "pushed" }})"
            }
        }
    }

    private fun parseGitHubError(body: String, code: Int): String {
        val msg = runCatching { JSONObject(body).optString("message", "") }.getOrDefault("")
        return when {
            code == 401 -> "GitHub auth failed (401). Check your Personal Access Token."
            code == 403 -> "GitHub permission denied (403). Ensure token has repo contents read/write scope."
            code == 404 -> "GitHub repo or branch not found (404). Verify owner/repo and branch name."
            msg.isNotBlank() -> "GitHub error ($code): $msg"
            else -> "GitHub request failed (HTTP $code)."
        }
    }
}

class WebDavDriveClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private val XML_MEDIA = "application/xml; charset=utf-8".toMediaType()
        private val TEXT_MEDIA = "text/plain; charset=utf-8".toMediaType()
        private val HREF_REGEX = Regex("<(?:[A-Za-z0-9_-]+:)?href[^>]*>([^<]+)</(?:[A-Za-z0-9_-]+:)?href>", RegexOption.IGNORE_CASE)
        private const val PROPFIND_BODY =
            """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/></d:prop></d:propfind>"""
    }

    private fun parseBaseUrl(rawUrl: String): HttpUrl {
        val trimmed = rawUrl.trim()
        require(trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            "Network drive URL must start with http:// or https://"
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid WebDAV URL format.")
        return parsed
    }

    private fun buildTargetUrl(baseUrl: HttpUrl, relativePath: String?): HttpUrl {
        val builder = baseUrl.newBuilder()
        if (!relativePath.isNullOrBlank()) {
            val safe = sanitizeRemoteRelativePath(relativePath)
            safe.split('/').forEach { builder.addPathSegment(it) }
        }
        return builder.build()
    }

    private fun requestBuilder(url: HttpUrl, username: String, password: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "TermHome-Antigravity")
        if (username.isNotBlank()) {
            builder.header("Authorization", Credentials.basic(username.trim(), password))
        }
        return builder
    }

    suspend fun testConnection(
        baseUrl: String,
        username: String,
        password: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = parseBaseUrl(baseUrl)
            val propReq = requestBuilder(base, username, password)
                .header("Depth", "1")
                .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA))
                .build()
            client.newCall(propReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code in listOf(200, 207)) {
                    val items = extractRelativeEntries(base, body)
                    return@runCatching "Connected to WebDAV (${base.host}) • ${items.size} item(s) visible"
                }
                if (resp.code == 401 || resp.code == 403) {
                    throw IllegalStateException("WebDAV auth failed (HTTP ${resp.code}). Check username/password.")
                }
                if (resp.code !in listOf(405, 501)) {
                    throw IllegalStateException("WebDAV server returned HTTP ${resp.code}.")
                }
            }
            // Fallback OPTIONS probe
            val optReq = requestBuilder(base, username, password)
                .method("OPTIONS", null)
                .build()
            client.newCall(optReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("WebDAV server returned HTTP ${resp.code}.")
                }
                "Connected to ${base.host} (HTTP ${resp.code})"
            }
        }
    }

    suspend fun buildDriveContextSnapshot(
        baseUrl: String,
        username: String,
        password: String,
        maxFiles: Int = 6,
        maxCharsPerFile: Int = 1300
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = parseBaseUrl(baseUrl)
            val propReq = requestBuilder(base, username, password)
                .header("Depth", "1")
                .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA))
                .build()

            val entries = client.newCall(propReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code !in listOf(200, 207)) {
                    throw IllegalStateException("WebDAV listing failed (HTTP ${resp.code}).")
                }
                extractRelativeEntries(base, body)
            }

            if (entries.isEmpty()) {
                return@runCatching "Network WebDAV Drive ($baseUrl) is currently empty."
            }

            val sb = StringBuilder()
            sb.appendLine("Network WebDAV Drive: $baseUrl")
            sb.appendLine("Top-level entries (${entries.size} found):")
            entries.take(40).forEach { sb.appendLine("- $it") }

            val fileCandidates = entries
                .filter { !it.endsWith("/") && isTextWorkspaceFile(it) }
                .sortedWith(compareBy<String> { filePriorityScore(it) }.thenBy { it.length })
                .take(maxFiles)

            for (rel in fileCandidates) {
                val fileUrl = runCatching { buildTargetUrl(base, rel) }.getOrNull() ?: continue
                val text = runCatching {
                    client.newCall(requestBuilder(fileUrl, username, password).get().build()).execute().use { r ->
                        if (!r.isSuccessful) return@use null
                        val contentLen = r.body?.contentLength() ?: -1L
                        if (contentLen > 64_000L) return@use null
                        r.body?.string()?.take(maxCharsPerFile)
                    }
                }.getOrNull() ?: continue
                sb.appendLine()
                sb.appendLine("--- FILE: $rel ---")
                sb.appendLine(text)
            }
            sb.toString().trim()
        }
    }

    suspend fun createDirectory(
        baseUrl: String,
        username: String,
        password: String,
        relativePath: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = parseBaseUrl(baseUrl)
            val safe = sanitizeRemoteRelativePath(relativePath)
            ensureDirectories(base, username, password, safe.split('/'))
            "Created directory '$safe' on WebDAV drive"
        }
    }

    suspend fun writeFile(
        baseUrl: String,
        username: String,
        password: String,
        relativePath: String,
        content: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = parseBaseUrl(baseUrl)
            val safe = sanitizeRemoteRelativePath(relativePath)
            val segments = safe.split('/')
            if (segments.size > 1) {
                ensureDirectories(base, username, password, segments.dropLast(1))
            }
            val fileUrl = buildTargetUrl(base, safe)
            val req = requestBuilder(fileUrl, username, password)
                .put(content.toRequestBody(TEXT_MEDIA))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code !in 200..299) {
                    throw IllegalStateException("WebDAV upload failed (HTTP ${resp.code}) for $safe.")
                }
                "Uploaded $safe to WebDAV (${base.host})"
            }
        }
    }

    private fun ensureDirectories(
        base: HttpUrl,
        username: String,
        password: String,
        segments: List<String>
    ) {
        val accum = mutableListOf<String>()
        for (seg in segments) {
            accum += seg
            val dirUrl = buildTargetUrl(base, accum.joinToString("/"))
            val req = requestBuilder(dirUrl, username, password)
                .method("MKCOL", ByteArray(0).toRequestBody(null))
                .build()
            client.newCall(req).execute().use { resp ->
                // 201 Created, 200/204 OK, 405 Already Exists, 301 Redirect are all acceptable
                if (resp.code !in listOf(200, 201, 204, 301, 405)) {
                    throw IllegalStateException("WebDAV MKCOL failed (HTTP ${resp.code}) for ${accum.joinToString("/")}.")
                }
            }
        }
    }

    private fun extractRelativeEntries(base: HttpUrl, xml: String): List<String> {
        val basePath = base.encodedPath.trimEnd('/')
        val results = linkedSetOf<String>()
        HREF_REGEX.findAll(xml).forEach { match ->
            val rawHref = match.groupValues[1].trim()
            val pathPart = rawHref.toHttpUrlOrNull()?.encodedPath ?: rawHref
            val decoded = runCatching { URLDecoder.decode(pathPart, "UTF-8") }.getOrDefault(pathPart)
            val isDir = decoded.endsWith("/")
            val trimmedDecoded = decoded.trimEnd('/')
            val baseDecoded = runCatching { URLDecoder.decode(basePath, "UTF-8") }.getOrDefault(basePath).trimEnd('/')
            if (trimmedDecoded.equals(baseDecoded, ignoreCase = true) || trimmedDecoded.isEmpty()) {
                return@forEach
            }
            val rel = if (baseDecoded.isNotEmpty() && trimmedDecoded.startsWith("$baseDecoded/")) {
                trimmedDecoded.removePrefix("$baseDecoded/")
            } else {
                trimmedDecoded.trimStart('/')
            }
            if (rel.isNotBlank() && !rel.contains("..")) {
                results += if (isDir) "$rel/" else rel
            }
        }
        return results.toList()
    }
}
