package com.roomscreens.contentweb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPanelPolicyTest {

    @Test
    fun detectsGoogleOAuthForCustomTabFallback() {
        assertTrue(WebPanelPolicy.requiresCustomTabOAuth("https://accounts.google.com/o/oauth2/v2/auth"))
        assertTrue(WebPanelPolicy.requiresCustomTabOAuth("https://example.com?error=disallowed_useragent"))
        assertFalse(WebPanelPolicy.requiresCustomTabOAuth("https://m.youtube.com/watch?v=test"))
    }

    @Test
    fun detectsCommonDrmServices() {
        assertTrue(WebPanelPolicy.looksLikeDrmProtected("https://www.netflix.com/watch/123"))
        assertFalse(WebPanelPolicy.looksLikeDrmProtected("https://example.org"))
    }

    @Test
    fun honestUserAgentIdentifiesRoomScreens() {
        val ua = WebPanelPolicy.honestUserAgent("Mozilla/5.0 Android", "0.3.0")
        assertTrue(ua.contains("RoomScreens/0.3.0"))
        assertTrue(ua.contains("Android WebView"))
    }

    @Test
    fun normalizeUserUrlPreservesDataAndAssetSchemes() {
        val dataUrl = "data:text/html;charset=utf-8,hello"
        assertEquals(dataUrl, WebPanelPolicy.normalizeUserUrl(dataUrl))
        assertEquals("https://example.org", WebPanelPolicy.normalizeUserUrl("example.org"))
        assertEquals("file:///android_asset/demo.html", WebPanelPolicy.normalizeUserUrl("file:///android_asset/demo.html"))
    }

    @Test
    fun extractsLocalActionLinksSafely() {
        assertEquals("gallery", WebPanelPolicy.extractLocalAction("https://roomscreens.local/action/gallery"))
        assertEquals("media_play", WebPanelPolicy.extractLocalAction("https://roomscreens.local/action/media_play?src=hub"))
        assertEquals(null, WebPanelPolicy.extractLocalAction("https://roomscreens.local/action/"))
        assertEquals(null, WebPanelPolicy.extractLocalAction("https://duckduckgo.com/?q=test"))
    }
}
