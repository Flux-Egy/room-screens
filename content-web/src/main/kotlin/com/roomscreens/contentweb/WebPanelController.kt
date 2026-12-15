package com.roomscreens.contentweb

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.browser.customtabs.CustomTabsIntent

data class WebPanelStatus(
    val currentUrl: String,
    val title: String,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val errorMessage: String? = null,
    val isDrmNotice: Boolean = false,
    val isOAuthRedirected: Boolean = false,
)

/**
 * Pure policy classifier for web URLs (OAuth Custom Tab fallback & DRM notice).
 */
object WebPanelPolicy {
    private val oauthHosts = listOf(
        "accounts.google.com",
        "appleid.apple.com",
        "login.microsoftonline.com",
        "github.com/login/oauth",
    )

    private val drmHints = listOf(
        "netflix.com",
        "disneyplus.com",
        "primevideo.com",
        "max.com",
        "widevine",
        "drm",
    )

    fun requiresCustomTabOAuth(url: String): Boolean {
        val lower = url.lowercase()
        return oauthHosts.any { lower.contains(it) } || lower.contains("disallowed_useragent")
    }

    fun looksLikeDrmProtected(url: String): Boolean {
        val lower = url.lowercase()
        return drmHints.any { lower.contains(it) }
    }

    fun normalizeUserUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://example.org"
        if (trimmed.startsWith("http://") ||
            trimmed.startsWith("https://") ||
            trimmed.startsWith("file:///android_asset/") ||
            trimmed.startsWith("data:")
        ) {
            return trimmed
        }
        return if (trimmed.contains(".") && !trimmed.contains(" ")) {
            "https://$trimmed"
        } else {
            "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        }
    }

    fun honestUserAgent(baseUa: String, versionName: String): String =
        "$baseUa RoomScreens/$versionName (Android WebView)"

    private const val LOCAL_ACTION_PREFIX = "https://roomscreens.local/action/"

    fun extractLocalAction(url: String): String? {
        if (!url.startsWith(LOCAL_ACTION_PREFIX)) return null
        val action = url.removePrefix(LOCAL_ACTION_PREFIX).substringBefore("?").substringBefore("#").trim()
        return action.ifEmpty { null }
    }
}

/**
 * Isolated per-panel WebView controller (section 9.1, R-21, R-34).
 * - One WebView per panel, per-panel WebViewClient, cookies enabled, no JS bridge exposing device data.
 * - Honest user agent (never impersonates desktop browser).
 * - OAuth flows routed to Custom Tabs.
 * - DRM protected media flagged with a plain explanation + "Open in phone browser" action.
 * - Render process crash isolated to this panel only.
 */
class WebPanelController(
    private val context: Context,
    private val versionName: String,
    private val onStatusChanged: (WebPanelStatus) -> Unit,
    private val onSpecialAction: ((String) -> Unit)? = null,
) {
    val webView: WebView = WebView(context)
    private var lastUrl: String = ""

    init {
        configureWebView()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        val settings = webView.settings
        // Standard web interactivity required for public pages (section 9.1); no JS bridge is added.
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.textZoom = 100
        settings.setSupportZoom(true)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.userAgentString = WebPanelPolicy.honestUserAgent(settings.userAgentString, versionName)
        // Overview + wide viewport with initialScale(0) auto-fits explicit viewport widths
        // cleanly into 3D OES surfaces on high-DPI phones without 2.5x density zoom bloat.
        webView.setInitialScale(0)
        webView.setBackgroundColor(android.graphics.Color.rgb(20, 23, 32))
        webView.overScrollMode = android.view.View.OVER_SCROLL_NEVER
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        webView.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                val localAction = WebPanelPolicy.extractLocalAction(url)
                if (localAction != null) {
                    onSpecialAction?.invoke(localAction)
                    return true
                }
                if (WebPanelPolicy.requiresCustomTabOAuth(url)) {
                    openInCustomTab(url)
                    onStatusChanged(
                        currentStatus(
                            errorMessage = "OAuth sign-in is blocked inside WebView by the provider. Opened in Custom Tab.",
                            isOAuthRedirected = true,
                        ),
                    )
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView, url: String) {
                lastUrl = url
                val drm = WebPanelPolicy.looksLikeDrmProtected(url)
                onStatusChanged(
                    currentStatus(
                        errorMessage = if (drm) {
                            "Protected (DRM) video may render black inside a browser panel. Open in phone browser to play."
                        } else {
                            null
                        },
                        isDrmNotice = drm,
                    ),
                )
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (request.isForMainFrame) {
                    val msg = "${error.description} — This panel is a browser view and the site may not work here."
                    onStatusChanged(currentStatus(errorMessage = msg))
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                onStatusChanged(
                    currentStatus(
                        errorMessage = "Web panel process stopped unexpectedly. Reload this panel or open in phone browser.",
                    ),
                )
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                if (request.resources.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) {
                    request.deny()
                    onStatusChanged(
                        currentStatus(
                            errorMessage = "Protected (DRM) media is not supported inside a spatial WebView panel. Open in phone browser.",
                            isDrmNotice = true,
                        ),
                    )
                } else {
                    request.deny()
                }
            }
        }
    }

    fun loadUrl(rawInput: String) {
        val url = WebPanelPolicy.normalizeUserUrl(rawInput)
        lastUrl = url
        if (WebPanelPolicy.requiresCustomTabOAuth(url)) {
            openInCustomTab(url)
            onStatusChanged(
                currentStatus(
                    errorMessage = "Sign-in page opened in Custom Tab because WebView OAuth is blocked.",
                    isOAuthRedirected = true,
                ),
            )
            return
        }
        webView.loadUrl(url)
    }

    fun loadHtml(html: String, baseUrl: String = "https://roomscreens.local/") {
        lastUrl = baseUrl
        webView.loadDataWithBaseURL(baseUrl, html, "text/html", "UTF-8", null)
        onStatusChanged(currentStatus())
    }

    fun goBack() {
        if (webView.canGoBack()) webView.goBack()
    }

    fun goForward() {
        if (webView.canGoForward()) webView.goForward()
    }

    fun reload() {
        webView.reload()
    }

    fun openInCustomTab(url: String = lastUrl) {
        if (url.isBlank()) return
        runCatching {
            val intent = CustomTabsIntent.Builder().build()
            intent.launchUrl(context, Uri.parse(url))
        }.onFailure {
            openInExternalBrowser(url)
        }
    }

    fun openInExternalBrowser(url: String = lastUrl) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun destroy() {
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.clearHistory()
        webView.destroy()
    }

    private fun currentStatus(
        errorMessage: String? = null,
        isDrmNotice: Boolean = false,
        isOAuthRedirected: Boolean = false,
    ): WebPanelStatus = WebPanelStatus(
        currentUrl = webView.url ?: lastUrl,
        title = webView.title ?: lastUrl,
        canGoBack = webView.canGoBack(),
        canGoForward = webView.canGoForward(),
        errorMessage = errorMessage,
        isDrmNotice = isDrmNotice,
        isOAuthRedirected = isOAuthRedirected,
    )
}
