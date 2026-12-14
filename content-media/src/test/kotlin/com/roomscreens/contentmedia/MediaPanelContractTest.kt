package com.roomscreens.contentmedia

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPanelContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("content-media", MediaPanelContract.MODULE_NAME)
    }
}
