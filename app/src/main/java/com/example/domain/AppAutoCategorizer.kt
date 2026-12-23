package com.example.domain

import android.content.pm.ApplicationInfo
import android.os.Build

enum class AppCategory(val folderName: String, val displayLabel: String) {
    DEV("dev", "Dev & Code"),
    WEB("web", "Internet"),
    COMMS("comms", "Comms"),
    PROD("prod", "Productivity"),
    MEDIA("media", "Media"),
    NAV("nav", "Maps & Travel"),
    SYS("sys", "System"),
    GAMES("games", "Games"),
    OTHER("other", "Other")
}

object AppAutoCategorizer {

    fun classify(packageName: String, label: String, appInfo: ApplicationInfo?): AppCategory {
        val pkg = packageName.lowercase()
        val lbl = label.lowercase()

        // 1. Developer & Engineering tools first (highest priority for software engineers)
        if (matchesAny(
                pkg, lbl,
                "termux", "github", "gitlab", "bitbucket", "vscode", "code", "ssh",
                "juicessh", "connectbot", "terminal", "shell", "console", "acode",
                "droidedit", "postman", "http", "wireshark", "adb", "logcat",
                "regex", "json", "dev", "docker", "kube", "aws", "gcloud", "cursor",
                "claude", "chatgpt", "openai", "gemini", "copilot", "perplexity", "ollama"
            )
        ) {
            return AppCategory.DEV
        }

        // 2. Browsers & Web
        if (matchesAny(
                pkg, lbl,
                "chrome", "firefox", "mozilla", "brave", "opera", "vivaldi",
                "duckduckgo", "edge", "browser", "torproject", "kiwi", "bromite"
            )
        ) {
            return AppCategory.WEB
        }

        // 3. Communications
        if (matchesAny(
                pkg, lbl,
                "messaging", "mms", "sms", "dialer", "phone", "contacts", "gmail",
                "mail", "outlook", "protonmail", "slack", "discord", "telegram",
                "whatsapp", "signal", "teams", "zoom", "meet", "messenger", "skype",
                "reddit", "twitter", "bluesky", "mastodon", "linkedin"
            )
        ) {
            return AppCategory.COMMS
        }

        // 4. System & Settings
        if (matchesAny(
                pkg, lbl,
                "com.android.settings", "vending", "play store", "packageinstaller",
                "documentsui", "files", "filemanager", "backup", "security",
                "authenticator", "1password", "bitwarden", "keepass", "vpn", "wireguard", "tailscale"
            )
        ) {
            return AppCategory.SYS
        }

        // 5. Productivity & Utilities
        if (matchesAny(
                pkg, lbl,
                "calendar", "notes", "keep", "notion", "obsidian", "todo", "tasks",
                "docs", "sheets", "slides", "drive", "dropbox", "calculator",
                "deskclock", "clock", "alarm", "timer", "translate", "scanner", "pdf"
            )
        ) {
            return AppCategory.PROD
        }

        // 6. Media & Camera
        if (matchesAny(
                pkg, lbl,
                "camera", "photos", "gallery", "youtube", "spotify", "music",
                "podcast", "vlc", "plex", "netflix", "twitch", "recorder", "audio", "video"
            )
        ) {
            return AppCategory.MEDIA
        }

        // 7. Maps & Navigation
        if (matchesAny(
                pkg, lbl,
                "maps", "waze", "uber", "lyft", "transit", "weather", "compass", "gps", "osmand"
            )
        ) {
            return AppCategory.NAV
        }

        // 8. Official Android O+ ApplicationInfo.category fallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            when (appInfo.category) {
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.GAMES
                ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.COMMS
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> return AppCategory.PROD
                ApplicationInfo.CATEGORY_AUDIO,
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_IMAGE -> return AppCategory.MEDIA
                ApplicationInfo.CATEGORY_MAPS -> return AppCategory.NAV
                ApplicationInfo.CATEGORY_NEWS -> return AppCategory.WEB
            }
        }

        if (matchesAny(pkg, lbl, "game", "chess", "sudoku", "minecraft", "steam")) {
            return AppCategory.GAMES
        }

        return AppCategory.OTHER
    }

    private fun matchesAny(pkg: String, lbl: String, vararg keywords: String): Boolean {
        return keywords.any { kw -> pkg.contains(kw) || lbl.contains(kw) }
    }
}
