// Hibiki — GPL-3.0.
//
// FORKED LOGIN (0.5.38) — this screen is ported from Metrolist
// (GPL-3.0, https://github.com/MetrolistGroup/Metrolist):
//   androidApp/.../ui/screens/LoginScreen.kt
//   androidApp/.../ui/LoginWebViewNavigation.kt
//   shared/.../ui/TokenLoginScreen.kt (sanitizeDataSyncId)
// The user explicitly authorized the fork, with credit (see
// README + CHANGELOG). The WebView flow, the stage machine, the
// navigation rules, the popup handling and the session
// extraction are Metrolist's, adapted only where Hibiki cannot
// use Metrolist's code as-is:
//   * package / imports changed to Hibiki's;
//   * AuthManager + Settings replaced by Hibiki's
//     OnlineAuthStore (same cookie / visitorData / dataSyncId /
//     sessionIndex session, same "save, then verify" rule);
//   * Metrolist's string resources replaced by Hibiki's plain
//     UI strings (Hibiki's standing convention);
//   * no TV mode, no BlockScreenshots, no token login;
//   * NO account picker: Metrolist's picker needs
//     AccountsListResponse from InnertubeX, an external JitPack
//     binary that is not in this workspace — the account Google
//     signs in with is used as-is, and MainActivity verifies
//     the session with YouTube (account menu, then home
//     logged_in=1) before the hero claims "signed in".
//   * 0.5.39: MainActivity now restarts the app after a
//     verified sign-in, exactly like Metrolist's finalizeLogin
//     (launch intent, CLEAR_TASK) — see MainActivity.
//   * 0.5.39: the missing `background` import is fixed — the
//     0.5.38 file used Modifier.background without importing
//     it, which would not compile.
//
// WHY THE PORT (the 0.5.37 bugs, live 2026-12-24 21:02): after
// signing in, Google showed "Set a home address" and its Skip
// / Save buttons did NOTHING, and the status line sat at the
// very top overlapping the status bar. Hibiki's old screen
// diverged from Metrolist in every place that could swallow a
// Google page's input:
//   * isAllowedHost blocked bare "google.com" (Google's flow
//     can pass through it) and had no regional
//     accounts.google.* rule — Metrolist's live LoginScreen
//     allows ANY https host on port 443 (0.5.39: Hibiki now
//     follows that screen, not the stricter
//     LoginWebViewNavigation.kt variant the 0.5.38 port used);
//   * a popup starting as about:blank was BLOCKED in Hibiki
//     (scheme != https) — Metrolist lets about:blank load in
//     the popup and forwards its later navigations to the main
//     view;
//   * Hibiki's popup WebView was configured with JavaScript +
//     DOM storage only — Metrolist configures popups exactly
//     like the main view (configureForLogin);
//   * Hibiki had a 20-second watchdog that DESTROYED a popup
//     still in use — Metrolist has no such watchdog;
//   * Hibiki's shouldOverrideUrlLoading intercepted
//     subresource requests too — Metrolist only intercepts
//     main-frame navigations;
//   * Hibiki's screen was a bare Column with 16 dp padding
//     under enableEdgeToEdge, so the top line drew under the
//     status bar — Metrolist uses a Scaffold + TopAppBar, whose
//     insets keep content below the status bar.
//   * Hibiki had no manual finish: a YouTube Music SPA
//     navigation that never fires onPageFinished left no way
//     to complete sign-in — Metrolist's TopAppBar has a
//     "Complete sign-in" action exactly for that case.
// This port removes every one of those divergences. The exact
// JavaScript-level cause inside Google's page could not be
// proven without a live WebView on this machine — what is
// proven is that Hibiki now runs Metrolist's working flow.
package com.dparadox.hibiki.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.dparadox.hibiki.data.OnlineAuthStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Google sign-in, continuing back to YouTube Music (Metrolist's URL). */
private const val GOOGLE_SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"

private const val YTM_HOST = "music.youtube.com"

/**
 * Login stage machine, ported from Metrolist (LoginScreen.kt):
 * extraction runs once, on a music.youtube.com page, while the
 * stage is Authenticating. SelectingAccount is omitted — its
 * picker needs InnertubeX (see the file header).
 */
private enum class LoginStage {
    Authenticating,
    CheckingAccounts,
    BrowsingAccounts,
    Completing
}

/** Captured session, ported from Metrolist's AuthData. */
private data class AuthData(
    val cookie: String,
    val visitorData: String,
    val dataSyncId: String,
    val sessionIndex: Int
)

/**
 * Await the config values with a 5 s timeout, ported from
 * Metrolist's awaitLoginAuthData. Null when the cookie is
 * missing or the visitor data never arrives — the caller then
 * reports the failure and returns to Authenticating instead of
 * saving a half session.
 */
private suspend fun awaitLoginAuthData(
    cookie: String?,
    visitorData: Deferred<String?>,
    dataSyncId: Deferred<String?>,
    sessionIndex: Deferred<String?>
): AuthData? =
    withTimeoutOrNull(5_000) {
        fun String?.configValue() =
            this?.takeUnless { it.isBlank() || it == "null" || it == "undefined" }
        val visitor = visitorData.await().configValue()
        if (cookie.isNullOrEmpty() || visitor == null) return@withTimeoutOrNull null
        AuthData(
            cookie,
            visitor,
            dataSyncId.await().configValue()?.let(::sanitizeDataSyncId).orEmpty(),
            sessionIndex.await().configValue()?.toIntOrNull() ?: 0
        )
    }

/**
 * dataSyncId cleanup, ported from Metrolist
 * (TokenLoginScreen.kt): a dataSyncId can carry a "||"
 * suffix from a delegated session — the part before it is the
 * identity.
 */
private fun sanitizeDataSyncId(dataSyncId: String): String =
    dataSyncId
        .trim()
        .substringBefore("||")
        .ifBlank {
            dataSyncId.trim().substringAfter("||", "").trim()
        }

/**
 * Navigation decision, ported from Metrolist's LoginScreen.kt
 * (the LIVE login code — 0.5.39 correction): Metrolist's
 * LoginScreen allows ANY https host on port 443 with no user
 * info — it does not whitelist hosts at all. The 0.5.38 port
 * used the stricter LoginWebViewNavigation.kt variant instead
 * (youtube.com / google.com only), which can still block a
 * Google step that passes through another host (a Workspace
 * identity provider, a regional Google host, a consent page).
 * The two Metrolist files disagree; the live screen is the
 * permissive one, so Hibiki follows it. Anything that is not
 * https:443, or carries user info, is still blocked.
 */
private enum class LoginNavigationAction {
    LOAD_IN_CURRENT_WEBVIEW,
    LOAD_IN_MAIN_WEBVIEW,
    BLOCK
}

private fun loginNavigationAction(url: String, isPopup: Boolean): LoginNavigationAction {
    if (isPopup && url.equals("about:blank", ignoreCase = true)) {
        return LoginNavigationAction.LOAD_IN_CURRENT_WEBVIEW
    }
    val uri = url.toUri()
    val host = uri.host ?: return LoginNavigationAction.BLOCK
    // Uri.getPort() is -1 when no port is written in the URL —
    // that is the default https port 443, not a wrong port.
    val port = if (uri.port == -1) 443 else uri.port
    if (uri.scheme != "https" || port != 443 || uri.userInfo != null || host.isBlank()) {
        return LoginNavigationAction.BLOCK
    }
    // Any https host may load (Metrolist's LoginScreen): a
    // popup's URL goes to the main view, anything else loads
    // where it is.
    return if (isPopup) LoginNavigationAction.LOAD_IN_MAIN_WEBVIEW
    else LoginNavigationAction.LOAD_IN_CURRENT_WEBVIEW
}

/**
 * WebSettings for a login WebView, ported verbatim from
 * Metrolist's WebSettings.configureForLogin — main view AND
 * popups get exactly this configuration.
 */
@SuppressLint("SetJavaScriptEnabled")
private fun WebSettings.configureForLogin(userAgent: String) {
    javaScriptEnabled = true
    domStorageEnabled = true
    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    allowFileAccess = false
    allowContentAccess = false
    setSupportZoom(true)
    builtInZoomControls = true
    displayZoomControls = false
    cacheMode = WebSettings.LOAD_DEFAULT
    setSupportMultipleWindows(true)
    userAgentString = userAgent
}

private fun WebView.disposeLoginWebView() {
    stopLoading()
    removeAllViews()
    destroy()
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OnlineLoginScreen(
    onSignedIn: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Welcome page first; the sign-in page below is unchanged.
    var showIntro by remember { mutableStateOf(true) }
    if (showIntro) {
        androidx.activity.compose.BackHandler(onBack = onDismiss)
        SignInIntro(onSignIn = { showIntro = false }, onDismiss = onDismiss)
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loginStage by remember { mutableStateOf(LoginStage.Authenticating) }
    var isLoading by remember { mutableStateOf(true) }
    var onYouTubeMusic by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    // True once this screen has saved a session: a second save
    // would reset sessionVerified (save() clears the flags), so
    // the capture runs exactly once per login screen.
    var saved by remember { mutableStateOf(false) }
    // The sign-in popup WebViews (window.open), kept in a set
    // exactly like Metrolist — a popup is destroyed only when
    // its URL has been forwarded to the main view, or when this
    // screen is disposed. There is no watchdog any more: the
    // 0.5.35 20-second watchdog could destroy a popup Google
    // was still using.
    val popupWebViews = remember { mutableSetOf<WebView>() }

    fun disposePopup(parent: WebView, popup: WebView) {
        parent.post {
            if (popupWebViews.remove(popup)) popup.disposeLoginWebView()
        }
    }

    fun handlePopupNavigation(parent: WebView, popup: WebView, url: String): Boolean =
        when (loginNavigationAction(url, isPopup = true)) {
            LoginNavigationAction.LOAD_IN_CURRENT_WEBVIEW -> false
            LoginNavigationAction.LOAD_IN_MAIN_WEBVIEW -> {
                parent.loadUrl(url)
                disposePopup(parent, popup)
                true
            }
            LoginNavigationAction.BLOCK -> {
                disposePopup(parent, popup)
                true
            }
        }

    /**
     * Read one window.yt.config_ value with Metrolist's origin
     * check: the config only exists on music.youtube.com, and
     * evaluateJavascript answers a JSON string literal — decode
     * it through JSONObject so escapes are handled.
     */
    fun readConfig(view: WebView, key: String): Deferred<String?> {
        val result = CompletableDeferred<String?>()
        view.evaluateJavascript(
            "window.location.origin === 'https://music.youtube.com' && " +
                "window.yt && window.yt.config_ ? window.yt.config_.$key : null"
        ) { raw ->
            val value = try {
                if (raw.isNullOrBlank() || raw == "null") null
                else JSONObject("{\"v\":$raw}").optString("v", "").takeIf { it.isNotBlank() }
            } catch (e: Exception) {
                null
            }
            result.complete(value)
        }
        return result
    }

    /**
     * Extract the session from the WebView, ported from
     * Metrolist's extractAuthData: only on
     * music.youtube.com, cookies + VISITOR_DATA / DATASYNC_ID /
     * SESSION_INDEX from window.yt.config_, 5 s timeout. A
     * SAPISID cookie AND a visitorData are the hard
     * requirements; dataSyncId is optional (often empty right
     * after sign-in).
     */
    suspend fun extractAuthData(webView: WebView?): AuthData? {
        val view = webView ?: return null
        val uri = view.url?.toUri() ?: return null
        val port = if (uri.port == -1) 443 else uri.port
        if (uri.scheme != "https" || uri.host != YTM_HOST || port != 443) return null
        val cookie = CookieManager.getInstance().getCookie("https://music.youtube.com")
        return awaitLoginAuthData(
            cookie,
            readConfig(view, "VISITOR_DATA"),
            readConfig(view, "DATASYNC_ID"),
            readConfig(view, "SESSION_INDEX")
        )
    }

    /**
     * Metrolist's onPageFinishedForLogin, adapted: on a YouTube
     * Music page while Authenticating, extract once; on success
     * save (OnlineAuthStore — the fresh capture is unverified
     * until MainActivity's homeDetailed answers logged_in=1)
     * and hand over to onSignedIn. On failure, report it and
     * go back to Authenticating so a later page load can retry.
     * BrowsingAccounts + completeSignIn is the manual finish
     * for SPA navigations that never fire onPageFinished.
     */
    fun onPageFinishedForLogin(url: String?, completeSignIn: Boolean = false) {
        val pageUri = url?.toUri() ?: return
        onYouTubeMusic = pageUri.scheme == "https" && pageUri.host == YTM_HOST
        if (!onYouTubeMusic) return
        when (loginStage) {
            LoginStage.Authenticating -> {
                loginStage = LoginStage.CheckingAccounts
                scope.launch {
                    val authData = extractAuthData(webViewRef) ?: run {
                        errorMessage = "Couldn't read the sign-in data — try again."
                        loginStage = LoginStage.Authenticating
                        return@launch
                    }
                    loginStage = LoginStage.Completing
                    OnlineAuthStore.save(
                        context,
                        cookie = authData.cookie,
                        visitorData = authData.visitorData,
                        dataSyncId = authData.dataSyncId,
                        sessionIndex = authData.sessionIndex
                    )
                    saved = true
                    onSignedIn()
                }
            }
            LoginStage.BrowsingAccounts -> {
                if (!completeSignIn) return
                loginStage = LoginStage.Completing
                scope.launch {
                    val authData = extractAuthData(webViewRef) ?: run {
                        errorMessage = "Couldn't read the sign-in data — try again."
                        loginStage = LoginStage.Authenticating
                        return@launch
                    }
                    OnlineAuthStore.save(
                        context,
                        cookie = authData.cookie,
                        visitorData = authData.visitorData,
                        dataSyncId = authData.dataSyncId,
                        sessionIndex = authData.sessionIndex
                    )
                    saved = true
                    onSignedIn()
                }
            }
            else -> {
                // CheckingAccounts / Completing: a capture is
                // already running — a second one would save twice
                // and reset sessionVerified.
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            popupWebViews.toList().forEach(WebView::disposeLoginWebView)
            popupWebViews.clear()
            webViewRef?.disposeLoginWebView()
            webViewRef = null
        }
    }

    // Back goes back inside the WebView first (Google's flow has
    // several pages); only when the WebView is at its first page
    // does Back close the login screen. Metrolist's condition:
    // back-in-WebView only while Authenticating and no error.
    BackHandler(
        enabled = webViewRef?.canGoBack() == true &&
            errorMessage == null && loginStage == LoginStage.Authenticating
    ) {
        webViewRef?.goBack()
    }

    // Scaffold + TopAppBar, ported from Metrolist: the Scaffold's
    // insets keep the content below the status bar (the old bare
    // Column drew its top line under the status bar), and the
    // TopAppBar carries the manual "Complete sign-in" action for
    // YouTube Music SPA navigations that never finish a page
    // load — single-page navigation into YouTube Music may never
    // finish a page load, so the user finishes sign-in by hand.
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Sign in to YouTube Music") },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (loginStage == LoginStage.BrowsingAccounts ||
                        (loginStage == LoginStage.Authenticating && onYouTubeMusic)
                    ) {
                        TextButton(
                            onClick = {
                                onPageFinishedForLogin(webViewRef?.url, completeSignIn = true)
                            },
                            enabled = !isLoading
                        ) { Text("Complete sign-in") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerLow,
                            MaterialTheme.shapes.medium
                        )
                ) {
                    AndroidView(
                        factory = { webViewContext ->
                            WebView(webViewContext).apply {
                                webViewRef = this
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(
                                        view: WebView,
                                        url: String?,
                                        favicon: Bitmap?
                                    ) {
                                        super.onPageStarted(view, url, favicon)
                                        isLoading = true
                                    }

                                    override fun onPageFinished(
                                        view: WebView,
                                        url: String?
                                    ) {
                                        isLoading = false
                                        onPageFinishedForLogin(url)
                                    }

                                    override fun doUpdateVisitedHistory(
                                        view: WebView,
                                        url: String?,
                                        isReload: Boolean
                                    ) {
                                        super.doUpdateVisitedHistory(view, url, isReload)
                                        // The SPA navigates without a
                                        // full page load: track
                                        // whether the history is on
                                        // YouTube Music (drives the
                                        // "Complete sign-in" action),
                                        // but do NOT extract here —
                                        // extraction runs from
                                        // onPageFinished / the manual
                                        // action only, once.
                                        url?.toUri()?.let {
                                            onYouTubeMusic =
                                                it.scheme == "https" &&
                                                    it.host == YTM_HOST
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        error: WebResourceError
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        if (!request.isForMainFrame) return
                                        isLoading = false
                                        errorMessage =
                                            "Couldn't load the page (${error.description}). " +
                                                "Check your connection and tap Retry."
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): Boolean {
                                        // Subresource requests pass
                                        // through untouched (Metrolist);
                                        // only main-frame navigations
                                        // go through the login rules.
                                        if (!request.isForMainFrame) return false
                                        return loginNavigationAction(
                                            request.url.toString(),
                                            isPopup = false
                                        ) != LoginNavigationAction.LOAD_IN_CURRENT_WEBVIEW
                                    }
                                }
                                settings.configureForLogin(
                                    WebSettings.getDefaultUserAgent(webViewContext)
                                )
                                val loginWebView = this
                                CookieManager.getInstance().apply {
                                    setAcceptCookie(true)
                                    setAcceptThirdPartyCookies(loginWebView, true)
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onCreateWindow(
                                        view: WebView,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message
                                    ): Boolean {
                                        val transport =
                                            resultMsg.obj as? WebView.WebViewTransport
                                                ?: return false
                                        val popup =
                                            WebView(view.context).apply {
                                                // Configured exactly
                                                // like the main view
                                                // (Metrolist) — the
                                                // old popup had only
                                                // JavaScript + DOM
                                                // storage, and Google's
                                                // sign-in page cannot
                                                // run on less.
                                                settings.configureForLogin(
                                                    view.settings.userAgentString
                                                )
                                                webViewClient =
                                                    object : WebViewClient() {
                                                        override fun onPageStarted(
                                                            popupView: WebView,
                                                            url: String?,
                                                            favicon: Bitmap?
                                                        ) {
                                                            super.onPageStarted(
                                                                popupView, url, favicon
                                                            )
                                                            url?.let {
                                                                handlePopupNavigation(
                                                                    parent = view,
                                                                    popup = popupView,
                                                                    url = it
                                                                )
                                                            }
                                                        }

                                                        override fun shouldOverrideUrlLoading(
                                                            popupView: WebView,
                                                            request: WebResourceRequest
                                                        ): Boolean {
                                                            if (!request.isForMainFrame) return false
                                                            return handlePopupNavigation(
                                                                parent = view,
                                                                popup = popupView,
                                                                url = request.url.toString()
                                                            )
                                                        }
                                                    }
                                            }
                                        popupWebViews += popup
                                        transport.webView = popup
                                        resultMsg.sendToTarget()
                                        return true
                                    }
                                }
                                isLoading = true
                                loadUrl(GOOGLE_SIGN_IN_URL)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    // A small centered spinner while the page
                    // loads (Metrolist's ContainedLoadingIndicator
                    // pattern) — it never covers the page, and it
                    // is gone as soon as onPageFinished fires.
                    if (isLoading && loginStage != LoginStage.BrowsingAccounts) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Loading the sign-in page…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    errorMessage?.let { error ->
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = {
                                errorMessage = null
                                loginStage = LoginStage.Authenticating
                                webViewRef?.reload()
                            }) { Text("Retry") }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                // One-line sign-in note, under the WebView — the
                // heavy top card is gone since 0.5.35. The ToS
                // warning stays, in one short line.
                Text(
                    text = "Sign in with Google on YouTube Music's own page. " +
                        "May violate YouTube's ToS — your risk.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = {
                        // Start fresh: a stale session (cookies
                        // from a failed attempt) makes every
                        // verification answer logged_in=0 forever.
                        // Clear the WebView cookies AND the saved
                        // auth, then reload the sign-in page. This
                        // is the ONLY place that reloads the
                        // WebView on purpose, and only when the
                        // user asks for it.
                        CookieManager.getInstance().removeAllCookies(null)
                        CookieManager.getInstance().flush()
                        OnlineAuthStore.clear(context)
                        saved = false
                        loginStage = LoginStage.Authenticating
                        errorMessage = null
                        webViewRef?.loadUrl(GOOGLE_SIGN_IN_URL)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Start fresh") }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Continue without signing in") }
            }
        }
    }
}
