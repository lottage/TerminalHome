<p align="center">
  <img src="docs/assets/github_hero_banner.png" alt="TermHome — CLI, Chromium Browser & AI Suite Launcher" width="100%" />
</p>

<h1 align="center">TermHome</h1>

<p align="center">
  <strong>A spatial, command-line Android home launcher with an embedded Chromium browser, curated app drawer, file workspace, and full Cloud + Local AI suite.</strong>
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/Android-API%2026%2B-34D399?style=flat-square&logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-38BDF8?style=flat-square&logo=kotlin&logoColor=white" />
  <img alt="Material 3" src="https://img.shields.io/badge/Design-Material%203-A78BFA?style=flat-square" />
  <img alt="Privacy" src="https://img.shields.io/badge/Storage-Zero%20Broad%20Permissions-10B981?style=flat-square" />
</p>

---

## Product Overview

**TermHome** replaces cluttered icon grids with a fast, keyboard-first developer workspace designed for one-handed speed and deep focus. Launch apps with fuzzy CLI matching, inspect network diagnostics, browse distraction-free with an auto-hiding Chromium address bar, and switch seamlessly between **Cloud Gemini** (Firebase AI Logic + Google Sign-In), **NotebookLM-style Audio Overviews**, **Antigravity autonomous coding sync**, **Shared RAG** over phone & Google Drive files, and local **`llama.cpp` / Ollama / LM Studio** models.

<p align="center">
  <img src="docs/assets/termhome_demo_showcase.png" alt="TermHome Spatial Layout: Web, CLI, and AI Suite" width="100%" />
</p>

---

## Spatial Navigation Map

```text
          ┌──────────────────────────────────────────┐
          │         Telemetry & Dev HUD Bar          │
          ├──────────────┬────────────┬──────────────┤
          │   ← WEB      │    CLI     │    CHAT →    │
          │  Chromium    │  Terminal  │   AI Suite   │
          │  Auto-Hide   │  Tap-Type  │  Cloud/Local │
          │  Full Ctrls  │  Dev Tools │  RAG + Sync  │
          └──────────────┴─────▲──────┴──────────────┘
                               │ Swipe Up
                   ┌───────────┴───────────┐
                   │   APP DRAWER & FILES  │
                   │  Smart Folders / Grid │
                   │  SAF Explorer & RAG   │
                   └───────────────────────┘
```

- **Center (`CLI`)**: Tap anywhere on the terminal output to bring up the keyboard. Run fuzzy app launches, aliases, system settings shortcuts, and live network diagnostics.
- **Swipe Right (`WEB`)**: Full-bleed Chromium WebView with scroll-to-hide address bar and top header, floating restore pill, Desktop Site Mode, Find-in-Page, Force Dark, and per-feature privacy/rendering controls.
- **Swipe Left (`CHAT`)**: Full AI Suite combining Gemini chat, NotebookLM sources + 2-host Audio Overview, Antigravity coding sync (GitHub / WebDAV / SAF), Shared RAG context injection, and 1-tap `CLOUD`/`LOCAL` model switching.
- **Swipe Up (`APPS & FILES`)**: Auto-sorted smart app folders, customizable grid density, and a tab-synced file explorer accessible from both Apps and Chat. Swipe down at the top of the drawer to collapse cleanly.

---

## Key Features

### 1. CLI Home & Developer Workbench
- **Tap-Anywhere Keyboard**: Tap the middle of the terminal output buffer to focus the prompt immediately.
- **Fuzzy App Launching & Aliases**: Type partial names (`ch` -> Chrome) or define persistent shortcuts (`alias g=com.github.android`).
- **Built-In Dev Commands**:
  - `devinfo` — Android version, API level, primary ABI, CPU core count, JVM heap usage, and local network addresses.
  - `ip` — Active IPv4 network interfaces.
  - `port <host> <port>` — Live TCP socket reachability check with latency in milliseconds.
  - `curl <url>` — Quick HTTP status and header/body probe.
  - `wallpaper [solid|system|photo]` — Switch background modes directly from the prompt.
  - `settings [dev|wifi|battery|overlay|display|storage|usage|app]` — Jump straight to Android developer & system panels.
- **Live Dev HUD**: Optional compact telemetry strip displaying API level, ABI, CPU cores, heap memory, and active IPv4 address.

### 2. Theme Engine & Wallpaper Support
- **Built-in Color Schemes**: Monokai, Solarized Dark, Phosphor Green, Dracula, Nord, Gruvbox Dark, Paper Light, plus custom hex color pickers for background, foreground, prompt, and accent colors.
- **Wallpaper Modes**:
  - **Solid Theme**: Pure distraction-free OLED/color background.
  - **System Wallpaper**: Renders your live or static Android system wallpaper natively behind the terminal (`FLAG_SHOW_WALLPAPER`).
  - **Custom Photo**: Pick any photo via the zero-permission Android Photo Picker (`PickVisualMedia`).
- **Configurable Scrim Opacity**: Tune readability dim levels (`45%`, `65%`, `80%`, `92%`) so terminal text always remains crisp.

### 3. Embedded Chromium Browser
- **Scroll-to-Hide Chrome**: Scrolling down smoothly hides both the browser address bar and the top telemetry header to maximize reading space; scroll up or tap the floating `BAR` pill to restore.
- **Full Chromium WebView Controls**:
  - Toolbar actions: Back, Forward, Reload/Stop, inline Find-in-Page (`Prev`/`Next` match navigation), Desktop Site Mode toggle, Share URL, Open in External Browser, and Contextual Settings.
  - Contextual Web Settings: Search engine selection (DuckDuckGo, Google, Brave, GitHub, StackOverflow), custom quick bookmarks, Auto-Hide Bar toggle, Desktop Site Mode, Force Dark / Algorithmic Darkening, JavaScript toggle, DOM Storage toggle, Block Third-Party Cookies, Pinch-to-Zoom, Page Text Scale (`85%`–`130%`), and 1-tap Clear Cache / Cookies / History.

### 4. Full AI Suite (Cloud + Local `llama.cpp`)
- **Cloud Gemini & Google SSO**: Powered by Firebase AI Logic with optional Google Sign-In via Jetpack Credential Manager to sync per-user workspace settings and track personal daily prompt quotas.
- **NotebookLM Workflow**: Attach text, PDF, or workspace files as grounded sources, generate summaries, and synthesize 2-host podcast-style Audio Overviews via Android TTS.
- **Antigravity Workspace Sync**: Continue coding across mobile and desktop via GitHub Repositories (branch/file read & commit push), WebDAV / Nextcloud network drives, or local SAF project folders.
- **Shared RAG Engine**: Index phone files (via SAF) and Google Drive documents into a local Room + keyword/chunk index and inject relevant snippets automatically into chats.
- **Local `llama.cpp`, Ollama & LM Studio**:
  - First-class `llama.cpp` server protocol (`LLAMA_CPP_SERVER`) with automatic `/health`, `/props`, and `/v1/models` probing.
  - 1-tap endpoint presets: `llama.cpp Phone (:8080)`, `llama.cpp LAN (:8080)`, `Ollama (:11434)`, and `LM Studio (:1234)`.
  - Tunable sampling controls (`max_tokens`, `top_p`, `repeat_penalty`), discovered model selector chips, and a `.gguf` file metadata inspector with a copyable `llama-server` launch command.

---

## Quick Start: Running Local Models with `llama.cpp`

TermHome connects over HTTP to `llama-server` (never bundling or dynamically loading unsafe native `.so` binaries), making it fully Google Play compliant while working seamlessly with Termux on-device or a desktop/LAN workstation:

```bash
# On-device via Termux or on your laptop/workstation:
llama-server -m /path/to/model.gguf --host 127.0.0.1 --port 8080 -c 4096
```

1. Open **CHAT** → tap the contextual **Settings** icon (top right) → **Local API**.
2. Tap **`llama.cpp Phone :8080`** (or **`llama.cpp LAN :8080`** for desktop/Tailscale).
3. Tap **Test & Discover Models** to auto-detect loaded `.gguf` weights, then toggle the chat header pill to **`LOCAL`**.

---

## Privacy & Google Play Policy Compliance

| Capability | Implementation | Android Permission Needed |
| --- | --- | --- |
| Custom Wallpaper | Android Photo Picker (`PickVisualMedia`) | None (Zero storage permissions) |
| Files, SAF Sync & `.gguf` Inspection | Storage Access Framework (`OpenDocument` / `OpenDocumentTree`) | None (User-scoped URI access) |
| Web Browser, Cloud AI, GitHub, Local LLM | Android WebView, Firebase AI Logic, OkHttp/HttpURLConnection | `INTERNET`, `ACCESS_NETWORK_STATE` |
| Cloud Workspace & Sign-In | Firebase Auth (Google Sign-In via Credential Manager) & Firestore | None |

- **Zero broad storage permissions** (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `MANAGE_EXTERNAL_STORAGE` are never requested).
- **No Dynamic Code Loading (DCL)**: Local LLMs communicate via standard HTTP APIs (`llama.cpp` server, Ollama, LM Studio).

---

## Tech Stack

- **UI**: Kotlin, Jetpack Compose, Material Design 3, Edge-to-Edge WindowInsets
- **Architecture**: MVVM, Kotlin Coroutines & `StateFlow`, Room (local RAG chunks/index), DataStore Preferences
- **Cloud & AI**: Firebase AI Logic (`Firebase.ai`), Firebase Firestore, Jetpack Credential Manager (Google Sign-In), `llama.cpp` / OpenAI-compatible SSE streaming
- **Browser**: Embedded Android Chromium `WebView` with dynamic scroll-to-hide chrome & WebSettings controls

---

## Building from Source

1. Clone this repository and open it in **Android Studio** (or build via Gradle):
   ```bash
   ./gradlew :app:assembleDebug
   ```
2. For Cloud Gemini / Firestore features, provide your Firebase project's `app/google-services.json`.
3. See [`docs/PLAY_STORE_LISTING.md`](docs/PLAY_STORE_LISTING.md) for Google Play Store metadata, store graphics checklist, and release assets, and [`docs/COMMIT_MESSAGE.txt`](docs/COMMIT_MESSAGE.txt) for the release commit template.
