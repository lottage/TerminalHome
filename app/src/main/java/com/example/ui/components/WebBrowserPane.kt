package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.db.CustomShortcutEntity
import com.example.data.prefs.UiLayoutConfig
import com.example.data.prefs.WallpaperMode
import com.example.domain.WebBookmark
import com.example.ui.theme.LocalTerminalPalette

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

private data class SearchEngineSpec(
    val id: String,
    val label: String,
    val baseUrl: String
)

private val WEB_ENGINES = listOf(
    SearchEngineSpec("ddg", "DuckDuckGo", "https://duckduckgo.com/?q="),
    SearchEngineSpec("g", "Google", "https://www.google.com/search?q="),
    SearchEngineSpec("gh", "GitHub", "https://github.com/search?q="),
    SearchEngineSpec("so", "StackOverflow", "https://stackoverflow.com/search?q="),
    SearchEngineSpec("mdn", "MDN", "https://developer.mozilla.org/en-US/search?q="),
    SearchEngineSpec("wiki", "Wikipedia", "https://en.wikipedia.org/w/index.php?search=")
)

private val DEV_BOOKMARKS = listOf(
    WebBookmark("GitHub", "https://github.com", "CODE"),
    WebBookmark("Hacker News", "https://news.ycombinator.com", "NEWS"),
    WebBookmark("MDN Docs", "https://developer.mozilla.org", "DOCS"),
    WebBookmark("Stack Overflow", "https://stackoverflow.com", "Q&A"),
    WebBookmark("Android Dev", "https://developer.android.com", "SDK"),
    WebBookmark("DuckDuckGo", "https://duckduckgo.com", "WEB")
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebBrowserPane(
    activeUrl: String?,
    recentUrls: List<String>,
    urlShortcuts: List<CustomShortcutEntity>,
    defaultSearchEngine: String,
    layoutConfig: UiLayoutConfig,
    clearWebCacheToken: Long,
    onSelectSearchEngine: (String) -> Unit,
    onNavigate: (String, String) -> Unit,
    onClosePage: () -> Unit,
    onOpenExternal: (String) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onOpenWebSettings: () -> Unit,
    onBrowserChromeVisibleChanged: (Boolean) -> Unit,
    onReturnToTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalTerminalPalette.current
    val cs = MaterialTheme.colorScheme
    val hasWallpaper = layoutConfig.wallpaperMode != WallpaperMode.NONE

    var queryDraft by remember(activeUrl) { mutableStateOf(activeUrl.orEmpty()) }
    val selectedEngine = remember(defaultSearchEngine) {
        WEB_ENGINES.firstOrNull { it.id == defaultSearchEngine } ?: WEB_ENGINES.first()
    }
    var isLoadingPage by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var chromeVisible by remember { mutableStateOf(true) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findMatchSummary by remember { mutableStateOf("") }
    var lastAppliedDesktopMode by remember { mutableStateOf(layoutConfig.webDesktopMode) }
    var lastAppliedLayoutConfig by remember { mutableStateOf<UiLayoutConfig?>(null) }
    var lastLoadedUrl by remember { mutableStateOf<String?>(null) }
    var defaultUserAgent by remember { mutableStateOf<String?>(null) }
    var scrollAccumulator by remember { mutableIntStateOf(0) }
    val currentAutoHide by rememberUpdatedState(layoutConfig.webAutoHideAddressBar)
    val currentOnChromeChanged by rememberUpdatedState(onBrowserChromeVisibleChanged)

    // Always restore chrome when returning to start page or when auto-hide is turned off
    LaunchedEffect(activeUrl, layoutConfig.webAutoHideAddressBar) {
        if (activeUrl == null || !layoutConfig.webAutoHideAddressBar) {
            chromeVisible = true
            onBrowserChromeVisibleChanged(true)
        }
        if (activeUrl == null) {
            showFindBar = false
            findQuery = ""
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onBrowserChromeVisibleChanged(true)
        }
    }

    // Apply clear cache & history when requested from settings
    LaunchedEffect(clearWebCacheToken) {
        if (clearWebCacheToken > 0L) {
            webViewRef?.apply {
                clearCache(true)
                clearHistory()
                clearFormData()
            }
        }
    }

    val effectiveChromeVisible = activeUrl == null || !layoutConfig.webAutoHideAddressBar || chromeVisible || showFindBar

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (hasWallpaper && activeUrl == null) Color.Transparent else palette.background)
    ) {
        // Collapsible Address Bar & Browser Controls (hides cleanly when scrolling down!)
        AnimatedVisibility(
            visible = effectiveChromeVisible,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Address / Internet Search Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (activeUrl != null) {
                        IconButton(
                            onClick = onClosePage,
                            modifier = Modifier.testTag("web_home_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Home,
                                contentDescription = "Web start page",
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = queryDraft,
                        onValueChange = { queryDraft = it },
                        placeholder = {
                            Text(
                                text = "Search ${selectedEngine.label} or enter URL...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search web",
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (queryDraft.isNotEmpty()) {
                                IconButton(onClick = { queryDraft = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear URL",
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                if (queryDraft.isNotBlank()) {
                                    onNavigate(queryDraft, selectedEngine.baseUrl)
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("web_search_input")
                    )

                    if (activeUrl != null) {
                        IconButton(
                            onClick = onOpenWebSettings,
                            modifier = Modifier.testTag("web_chromium_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = "Chromium browser settings",
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Search Engine Strip (Start Page) OR Full Chromium Navigation Strip (Active Page)
                if (activeUrl == null) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface.copy(alpha = 0.78f))
                            .padding(vertical = 6.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(WEB_ENGINES, key = { it.id }) { engine ->
                            val selected = engine.id == selectedEngine.id
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) cs.primary.copy(alpha = 0.16f) else palette.background)
                                    .border(1.dp, if (selected) cs.primary else palette.border, RoundedCornerShape(6.dp))
                                    .clickable { onSelectSearchEngine(engine.id) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("web_engine_${engine.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${engine.id}:${engine.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) cs.primary else palette.textMuted,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surfaceElevated)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() },
                                modifier = Modifier.testTag("web_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = { if (webViewRef?.canGoForward() == true) webViewRef?.goForward() },
                                modifier = Modifier.testTag("web_forward_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (isLoadingPage) webViewRef?.stopLoading() else webViewRef?.reload()
                                },
                                modifier = Modifier.testTag("web_reload_button")
                            ) {
                                Icon(
                                    imageVector = if (isLoadingPage) Icons.Filled.Close else Icons.Filled.Refresh,
                                    contentDescription = if (isLoadingPage) "Stop loading" else "Reload",
                                    tint = cs.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val next = !showFindBar
                                    showFindBar = next
                                    if (!next) {
                                        findQuery = ""
                                        findMatchSummary = ""
                                        webViewRef?.clearMatches()
                                    }
                                },
                                modifier = Modifier.testTag("web_find_in_page_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FindInPage,
                                    contentDescription = "Find in page",
                                    tint = if (showFindBar) cs.primary else palette.textMuted,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = { onToggleDesktopMode(!layoutConfig.webDesktopMode) },
                                modifier = Modifier.testTag("web_desktop_mode_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DesktopWindows,
                                    contentDescription = "Toggle desktop site",
                                    tint = if (layoutConfig.webDesktopMode) cs.primary else palette.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val shareUrl = webViewRef?.url ?: activeUrl
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareUrl)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, "Share URL").apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        })
                                    }
                                },
                                modifier = Modifier.testTag("web_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share link",
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onOpenExternal(webViewRef?.url ?: activeUrl) },
                                modifier = Modifier.testTag("web_open_external_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open in external browser",
                                    tint = cs.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .background(cs.primary.copy(alpha = 0.14f))
                                .border(0.75.dp, cs.primary.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .clickable(onClick = onReturnToTerminal)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .testTag("web_return_cli_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "CLI ›",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Inline Find-in-Page Bar
                AnimatedVisibility(visible = showFindBar && activeUrl != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { q ->
                                findQuery = q
                                if (q.isBlank()) {
                                    webViewRef?.clearMatches()
                                    findMatchSummary = ""
                                } else {
                                    webViewRef?.findAllAsync(q)
                                }
                            },
                            placeholder = { Text("Find in page...", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("web_find_input")
                        )
                        if (findMatchSummary.isNotBlank()) {
                            Text(
                                text = findMatchSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted
                            )
                        }
                        IconButton(onClick = { webViewRef?.findNext(false) }) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match", tint = cs.primary)
                        }
                        IconButton(onClick = { webViewRef?.findNext(true) }) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match", tint = cs.primary)
                        }
                        IconButton(onClick = {
                            showFindBar = false
                            findQuery = ""
                            findMatchSummary = ""
                            webViewRef?.clearMatches()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close find bar", tint = palette.textMuted)
                        }
                    }
                }

                HorizontalDivider(color = palette.border, thickness = 0.75.dp)
            }
        }

        if (isLoadingPage && activeUrl != null) {
            LinearProgressIndicator(
                color = cs.primary,
                trackColor = palette.surface,
                modifier = Modifier.fillMaxWidth().height(2.dp)
            )
        }

        if (activeUrl == null) {
            // Utilitarian Internet Start Page: Bookmarks + Custom URL Shortcuts + Recent URLs
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = "QUICK LAUNCH // INTERNET",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        userScrollEnabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    ) {
                        items(DEV_BOOKMARKS, key = { it.url }) { bm ->
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surface.copy(alpha = if (hasWallpaper) 0.85f else 1f))
                                    .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                                    .clickable { onNavigate(bm.url, selectedEngine.baseUrl) }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = bm.label,
                                    tint = cs.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bm.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = bm.tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.primary
                                    )
                                }
                            }
                        }
                    }
                }

                if (urlShortcuts.isNotEmpty()) {
                    item {
                        Text(
                            text = "SAVED URL SHORTCUTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(urlShortcuts, key = { "web_sc_${it.id}" }) { sc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surface.copy(alpha = if (hasWallpaper) 0.85f else 1f))
                                .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                                .clickable { onNavigate(sc.target, selectedEngine.baseUrl) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sc.label, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                Text(sc.target, style = MaterialTheme.typography.bodySmall, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onOpenExternal(sc.target) }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open externally", tint = cs.secondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (recentUrls.isNotEmpty()) {
                    item {
                        Text(
                            text = "RECENT SESSIONS",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(recentUrls, key = { "rec_$it" }) { url ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.surface.copy(alpha = 0.78f))
                                .border(0.75.dp, palette.border, RoundedCornerShape(6.dp))
                                .clickable { onNavigate(url, selectedEngine.baseUrl) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = url,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        } else {
            // Safe embedded Chromium WebView with scroll-to-hide chrome + full Chromium settings
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            overScrollMode = android.view.View.OVER_SCROLL_NEVER
                            isNestedScrollingEnabled = true
                            defaultUserAgent = settings.userAgentString
                            applyChromiumSettings(this, layoutConfig, defaultUserAgent)
                            lastAppliedLayoutConfig = layoutConfig
                            lastAppliedDesktopMode = layoutConfig.webDesktopMode

                            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                                findMatchSummary = if (numberOfMatches > 0) {
                                    "${activeMatchOrdinal + 1}/$numberOfMatches"
                                } else {
                                    "0/0"
                                }
                            }

                            setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                                if (!currentAutoHide) return@setOnScrollChangeListener
                                val dy = scrollY - oldScrollY
                                if (scrollY <= 24) {
                                    scrollAccumulator = 0
                                    if (!chromeVisible) {
                                        chromeVisible = true
                                        currentOnChromeChanged(true)
                                    }
                                } else if (dy > 0) {
                                    // Scrolling down -> hide address bar & header to expand readable area
                                    scrollAccumulator = if (scrollAccumulator < 0) dy else scrollAccumulator + dy
                                    if (scrollAccumulator > 64 && chromeVisible) {
                                        chromeVisible = false
                                        currentOnChromeChanged(false)
                                        scrollAccumulator = 0
                                    }
                                } else if (dy < 0) {
                                    // Scrolling up -> bring back address bar & header
                                    scrollAccumulator = if (scrollAccumulator > 0) dy else scrollAccumulator + dy
                                    if (scrollAccumulator < -44 && !chromeVisible) {
                                        chromeVisible = true
                                        currentOnChromeChanged(true)
                                        scrollAccumulator = 0
                                    }
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    isLoadingPage = newProgress in 1..99
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val scheme = request?.url?.scheme?.lowercase()
                                    return scheme != "http" && scheme != "https"
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoadingPage = true
                                    if (!url.isNullOrBlank()) queryDraft = url
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoadingPage = false
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoadingPage = false
                                    }
                                }
                            }
                            webViewRef = this
                            lastLoadedUrl = activeUrl
                            loadUrl(activeUrl)
                        }
                    },
                    update = { view ->
                        webViewRef = view
                        val desktopChanged = lastAppliedDesktopMode != layoutConfig.webDesktopMode
                        if (lastAppliedLayoutConfig != layoutConfig) {
                            applyChromiumSettings(view, layoutConfig, defaultUserAgent)
                            lastAppliedLayoutConfig = layoutConfig
                        }
                        if (desktopChanged) {
                            lastAppliedDesktopMode = layoutConfig.webDesktopMode
                            view.reload()
                        } else if (lastLoadedUrl != activeUrl) {
                            lastLoadedUrl = activeUrl
                            view.loadUrl(activeUrl)
                        }
                    },
                    onRelease = { view ->
                        view.stopLoading()
                        view.setOnScrollChangeListener(null)
                        view.setFindListener(null)
                        view.webChromeClient = null
                        view.webViewClient = WebViewClient()
                        if (webViewRef === view) {
                            webViewRef = null
                        }
                        lastLoadedUrl = null
                        view.destroy()
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Subtle floating restore pill when address bar is auto-hidden
                androidx.compose.animation.AnimatedVisibility(
                    visible = !effectiveChromeVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.surface.copy(alpha = 0.88f))
                            .border(1.dp, cs.primary.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                            .clickable {
                                chromeVisible = true
                                onBrowserChromeVisibleChanged(true)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("web_restore_chrome_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Show address bar",
                            tint = cs.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "BAR",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
private fun applyChromiumSettings(
    webView: WebView,
    layoutConfig: UiLayoutConfig,
    defaultUserAgent: String?
) {
    val s = webView.settings
    s.javaScriptEnabled = layoutConfig.webJavaScriptEnabled
    s.domStorageEnabled = layoutConfig.webDomStorageEnabled
    s.allowFileAccess = false
    s.allowContentAccess = false
    s.setSupportZoom(layoutConfig.webSupportZoom)
    s.builtInZoomControls = layoutConfig.webSupportZoom
    s.displayZoomControls = false
    s.textZoom = layoutConfig.webTextZoom.coerceIn(70, 160)
    s.useWideViewPort = layoutConfig.webDesktopMode
    s.loadWithOverviewMode = layoutConfig.webDesktopMode
    s.userAgentString = if (layoutConfig.webDesktopMode) {
        DESKTOP_USER_AGENT
    } else {
        defaultUserAgent ?: s.userAgentString
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        s.isAlgorithmicDarkeningAllowed = layoutConfig.webForceDark
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        s.forceDark = if (layoutConfig.webForceDark) WebSettings.FORCE_DARK_ON else WebSettings.FORCE_DARK_OFF
    }
    runCatching {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, !layoutConfig.webBlockThirdPartyCookies)
    }
}
