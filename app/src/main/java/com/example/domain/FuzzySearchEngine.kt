package com.example.domain

import com.example.data.db.AppFolderEntity
import com.example.data.db.CommandAliasEntity
import com.example.data.db.CustomShortcutEntity

object FuzzySearchEngine {

    data class MatchScore(
        val score: Int,
        val matchedIndices: List<Int>
    )

    /**
     * Subsequence fuzzy matcher tuned for developer CLI launchers:
     * rewards exact matches, prefix matches, word-boundary / camelCase matches,
     * consecutive character runs, and shorter target names.
     */
    fun match(query: String, target: String): MatchScore? {
        val q = query.trim()
        if (q.isEmpty()) return MatchScore(0, emptyList())
        val qLower = q.lowercase()
        val tLower = target.lowercase()

        if (tLower == qLower) {
            return MatchScore(
                score = 1000 + q.length * 10,
                matchedIndices = target.indices.toList()
            )
        }

        // Fast substring check first for strong contiguous match scoring
        val directIdx = tLower.indexOf(qLower)
        if (directIdx >= 0) {
            val isStart = directIdx == 0
            val isWordBoundary = directIdx > 0 && isBoundaryChar(target[directIdx - 1])
            val base = when {
                isStart -> 760
                isWordBoundary -> 640
                else -> 500
            }
            val lengthPenalty = (target.length - q.length).coerceAtMost(40)
            val indices = (directIdx until directIdx + q.length).toList()
            return MatchScore(base + q.length * 8 - lengthPenalty, indices)
        }

        // General subsequence fuzzy matching
        var qi = 0
        var ti = 0
        var score = 0
        var consecutive = 0
        val matched = ArrayList<Int>(q.length)

        while (qi < qLower.length && ti < tLower.length) {
            if (qLower[qi] == tLower[ti]) {
                matched.add(ti)
                var charScore = 18
                if (ti == 0) {
                    charScore += 45
                } else if (isBoundaryChar(target[ti - 1]) || (target[ti].isUpperCase() && target[ti - 1].isLowerCase())) {
                    charScore += 36
                }
                if (consecutive > 0) {
                    charScore += 22 * consecutive.coerceAtMost(4)
                }
                score += charScore
                consecutive++
                qi++
            } else {
                consecutive = 0
            }
            ti++
        }

        if (qi < qLower.length) return null

        // Penalize large gaps and overly long targets
        val span = (matched.lastOrNull() ?: 0) - (matched.firstOrNull() ?: 0) + 1
        val gapPenalty = (span - q.length) * 3
        val lengthPenalty = (target.length - q.length).coerceAtMost(45)
        val finalScore = (score - gapPenalty - lengthPenalty).coerceAtLeast(1)
        return MatchScore(finalScore, matched)
    }

    private fun isBoundaryChar(c: Char): Boolean =
        c == ' ' || c == '-' || c == '_' || c == '.' || c == '/' || c == ':'

    fun searchAll(
        rawQuery: String,
        apps: List<InstalledApp>,
        aliases: List<CommandAliasEntity>,
        shortcuts: List<CustomShortcutEntity>,
        folders: List<AppFolderEntity>,
        currentDirEntries: List<FsEntry>,
        commands: List<CliCommandSpec>,
        defaultSearchEngine: String
    ): List<FuzzySearchResult> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return emptyList()

        val results = mutableListOf<FuzzySearchResult>()

        // 1. Custom command aliases (highest priority for engineer mnemonics like 'browser', 'code')
        for (alias in aliases) {
            val m = match(q, alias.alias)
            if (m != null) {
                val action = when (alias.targetType) {
                    "APP" -> TerminalRowAction.LaunchApp(alias.target)
                    "URL" -> TerminalRowAction.OpenUrl(alias.target)
                    else -> TerminalRowAction.RunCommand(alias.target)
                }
                val appIcon = if (alias.targetType == "APP") {
                    apps.firstOrNull { it.packageName == alias.target }?.icon
                } else null
                val resolvedTarget = if (alias.targetType == "APP") {
                    apps.firstOrNull { it.packageName == alias.target }?.label ?: alias.target
                } else alias.target
                results.add(
                    FuzzySearchResult(
                        id = "alias:${alias.alias}",
                        title = alias.alias,
                        subtitle = "-> $resolvedTarget",
                        type = FuzzyItemType.ALIAS,
                        score = m.score + 180,
                        matchedIndices = m.matchedIndices,
                        action = action,
                        icon = appIcon
                    )
                )
            }
        }

        // 2. Installed apps (match against label, package name, or assigned alias)
        for (app in apps) {
            val labelMatch = match(q, app.label)
            val pkgMatch = if (labelMatch == null) match(q, app.packageName) else null
            val best = labelMatch ?: pkgMatch
            if (best != null) {
                val usageBonus = (app.launchCount * 6).coerceAtMost(80) + if (app.isPinned) 35 else 0
                val penaltyIfPkgOnly = if (labelMatch == null) -90 else 0
                results.add(
                    FuzzySearchResult(
                        id = "app:${app.packageName}",
                        title = app.label,
                        subtitle = if (app.aliases.isNotEmpty()) {
                            "${app.packageName}  [${app.aliases.joinToString(", ")}]"
                        } else {
                            app.packageName
                        },
                        type = FuzzyItemType.APP,
                        score = best.score + usageBonus + penaltyIfPkgOnly + 60,
                        matchedIndices = if (labelMatch != null) best.matchedIndices else emptyList(),
                        action = TerminalRowAction.LaunchApp(app.packageName),
                        icon = app.icon
                    )
                )
            }
        }

        // 3. Custom shortcuts
        for (sc in shortcuts) {
            val m = match(q, sc.label) ?: match(q, sc.target)?.copy(score = 120, matchedIndices = emptyList())
            if (m != null) {
                val action = when (sc.shortcutType) {
                    "URL" -> TerminalRowAction.OpenUrl(sc.target)
                    "APP" -> TerminalRowAction.LaunchApp(sc.target)
                    else -> TerminalRowAction.RunCommand(sc.target)
                }
                results.add(
                    FuzzySearchResult(
                        id = "shortcut:${sc.id}",
                        title = sc.label,
                        subtitle = sc.target,
                        type = FuzzyItemType.SHORTCUT,
                        score = m.score + 55,
                        matchedIndices = m.matchedIndices,
                        action = action
                    )
                )
            }
        }

        // 4. Custom folders
        for (folder in folders) {
            val m = match(q, folder.name)
            if (m != null) {
                results.add(
                    FuzzySearchResult(
                        id = "folder:${folder.id}",
                        title = "${folder.name}/",
                        subtitle = "Open custom app folder",
                        type = FuzzyItemType.FOLDER,
                        score = m.score + 20,
                        matchedIndices = m.matchedIndices,
                        action = TerminalRowAction.OpenFolder(folder.id)
                    )
                )
            }
        }

        // 5. Files & directories in current path
        for (entry in currentDirEntries) {
            val m = match(q, entry.name)
            if (m != null) {
                results.add(
                    FuzzySearchResult(
                        id = "fs:${entry.id}",
                        title = if (entry.isDirectory) "${entry.name}/" else entry.name,
                        subtitle = if (entry.isDirectory) "directory" else "${formatSize(entry.sizeBytes)}  ${entry.mimeType}",
                        type = FuzzyItemType.FILE,
                        score = m.score + 15,
                        matchedIndices = m.matchedIndices,
                        action = if (entry.isDirectory) {
                            TerminalRowAction.NavigateDir(entry)
                        } else {
                            TerminalRowAction.OpenFile(entry)
                        }
                    )
                )
            }
        }

        // 6. CLI built-in commands (match first token)
        val firstToken = q.substringBefore(" ")
        for (cmd in commands) {
            val m = match(firstToken, cmd.name)
            if (m != null) {
                results.add(
                    FuzzySearchResult(
                        id = "cmd:${cmd.name}",
                        title = cmd.usage,
                        subtitle = cmd.description,
                        type = FuzzyItemType.COMMAND,
                        score = m.score + if (cmd.name == firstToken.lowercase()) 140 else -10,
                        matchedIndices = m.matchedIndices.filter { it < cmd.usage.length },
                        action = TerminalRowAction.RunCommand(if (q.contains(" ")) q else cmd.name)
                    )
                )
            }
        }

        // 7. Always offer quick web search fallback when typing non-empty text
        results.add(
            FuzzySearchResult(
                id = "web:$q",
                title = "Search web ($defaultSearchEngine): $q",
                subtitle = "Open in default browser",
                type = FuzzyItemType.WEB,
                score = 5,
                matchedIndices = emptyList(),
                action = TerminalRowAction.RunCommand("$defaultSearchEngine $q")
            )
        )

        return results
            .sortedByDescending { it.score }
            .take(10)
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "${bytes}B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1fK", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1fM", mb)
        return String.format("%.1fG", mb / 1024.0)
    }
}
