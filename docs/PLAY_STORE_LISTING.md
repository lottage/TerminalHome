# Google Play Store & GitHub Deployment Kit — TermHome

Use the copy and assets below directly in **Google Play Console** and **GitHub Releases**. All copy complies with Google Play Developer Program metadata policies (no emojis, no ALL CAPS, no promotional buzzwords such as "Best", "#1", or "Free", and exact character limits).

---

## 1. GitHub Repository "About" Blurb (Short Pitch)

> **TermHome** is a minimalist, spatial CLI Android launcher built for developers—combining a tap-to-type command terminal, an auto-hiding Chromium browser, smart app folders, a zero-permission file workspace, and a full Cloud Gemini + local `llama.cpp` AI suite in one gesture-driven home screen.

---

## 2. Google Play Store Metadata

### App Name (Max 30 characters — 28 chars used)
```text
TermHome - CLI & AI Launcher
```

### Short Description (Max 80 characters — 80 chars used)
```text
Minimalist CLI Android launcher with Chromium browser, file tools, and AI suite.
```

### Full Description (Max 4,000 characters)
```text
TermHome turns your Android home screen into a fast, distraction-free command-line workspace built for developers, engineers, and power users.

Instead of hunting through cluttered icon pages, navigate your entire phone from a clean spatial layout:

CENTER — CLI TERMINAL & DEV WORKBENCH
• Tap anywhere on the terminal output to open the keyboard immediately.
• Launch apps instantly with fuzzy matching and custom command aliases.
• Run built-in network and device diagnostics: devinfo, ip, port <host> <port>, and curl <url>.
• Toggle an optional live Developer HUD showing Android API level, ABI, CPU cores, JVM heap, and active IPv4 address.
• Jump straight to Android Developer Options, Wi-Fi, Battery, Display, Overlay, Storage, and App Info settings.

SWIPE RIGHT — DISTRACTION-FREE CHROMIUM BROWSER
• Scroll down to smoothly hide both the address bar and top header for maximum reading space; scroll up or tap the floating BAR button to restore.
• Access full Chromium WebView controls: Desktop Site Mode, Find-in-Page, Force Dark, JavaScript and DOM Storage toggles, third-party cookie blocking, pinch-to-zoom, page text scaling (85%–130%), and 1-tap cache/cookie clearing.
• Customize your default search engine and quick bookmarks directly from the contextual settings sheet.

SWIPE LEFT — FULL CLOUD & LOCAL AI SUITE
• Switch in one tap between Cloud Gemini (powered by Firebase AI Logic with optional Google Sign-In) and Local Models.
• Connect directly to llama.cpp (llama-server), Ollama, or LM Studio on your device or local network with automatic server probing, model discovery, sampling controls (max_tokens, top_p, repeat_penalty), and .gguf launch helpers.
• Ground conversations with Shared RAG across local phone folders and Google Drive documents.
• Organize research sources with NotebookLM-style summaries and 2-host Audio Overviews.
• Sync coding workspaces across mobile and desktop with GitHub repositories, WebDAV network drives, or local SAF folders.

SWIPE UP — SMART APP DRAWER & FILE WORKSPACE
• Auto-sorted smart folders and configurable grid density keep every app within reach.
• Swipe down from the top of the app drawer to return cleanly to the CLI.
• Browse and attach files from a unified Files tab shared between Apps and Chat.

THEME ENGINE & WALLPAPER SUPPORT
• Choose from curated developer palettes including Monokai, Solarized Dark, Phosphor Green, Dracula, Nord, Gruvbox Dark, Paper Light, or build custom hex color schemes.
• Render solid themes, your live Android system wallpaper, or a custom photo via the privacy-first Android Photo Picker with adjustable readability scrim dimming.

PRIVACY FIRST
• Zero broad storage permissions: TermHome uses Android's official Photo Picker and Storage Access Framework so you grant access only to the exact files and folders you choose.
• Local API keys and server URLs remain stored privately on your device.
```

---

## 3. What's New / Release Notes (`v1.0.0`, Max 500 characters)

```text
Initial release of TermHome:
• Spatial launcher: CLI home, swipe-right Chromium browser, swipe-left AI Suite, swipe-up Apps & Files drawer.
• Tap-anywhere CLI keyboard focus, fuzzy app search, aliases, Live Dev HUD, and network tools (devinfo, ip, port, curl).
• Theme engine with Monokai, Solarized, custom hex colors, System Wallpaper, and Photo Picker wallpapers with dim scrim.
• Scroll-to-hide browser address bar with full Chromium WebView settings.
• Cloud Gemini, Shared RAG, GitHub/WebDAV sync, and local llama.cpp / Ollama / LM Studio support.
```

---

## 4. Google Play Store Graphics & Asset Checklist

All generated store graphics are pre-sized and saved in `docs/assets/`:

| Play Console Field | Required Dimensions | File Path in Repo | Status |
| --- | --- | --- | --- |
| **App Icon** | `512 x 512 px` PNG (32-bit) | `docs/assets/playstore_icon_512.png` | Ready |
| **Feature Graphic** | `1024 x 500 px` PNG / JPEG | `docs/assets/playstore_feature_graphic_1024x500.png` | Ready |
| **GitHub Hero / Social Card** | `1280 x 720 px` PNG | `docs/assets/github_hero_banner.png` | Ready |
| **Product Showcase Visual** | `1280 x 720 px` PNG | `docs/assets/termhome_demo_showcase.png` | Ready |
| **Phone Screenshots** | Min 2 screenshots (16:9 or 9:16, 1080x1920+) | Capture directly from device/emulator: CLI Home, Scroll-Hidden Chromium Web, AI Suite (`llama.cpp` + Cloud), Theme & Wallpaper Sheet | Capture on release build |

---

## 5. Google Play Console Data Safety & Permissions Summary

### Manifest Permissions
- `android.permission.INTERNET` — Web browsing, Cloud Gemini (Firebase AI Logic), GitHub/WebDAV sync, and local `llama.cpp` / Ollama HTTP servers.
- `android.permission.ACCESS_NETWORK_STATE` — Network status and developer diagnostics (`devinfo`, `ip`).
- **No storage, location, camera, microphone, contacts, or SMS permissions declared.**

### Data Safety Form Guidance
- **Account / Authentication**: Optional Google Sign-In via Android Credential Manager (Firebase Authentication). Users can use CLI, Browser, File Tools, Themes, and Local LLMs without signing in.
- **User Content (Optional)**: Prompts sent in Cloud AI mode are processed by Firebase AI Logic (Gemini). Prompts sent in Local LLM mode go only to the user-configured local or LAN server URL.
- **Encryption in Transit**: All cloud endpoints (Firebase, GitHub, Google Drive) communicate over HTTPS/TLS.
- **Data Deletion**: Users can clear local browser history/cookies, RAG index chunks, and sign out / delete synced workspace items inside the app.
