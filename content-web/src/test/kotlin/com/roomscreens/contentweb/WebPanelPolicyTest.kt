package com.roomscreens.contentweb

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
}
