package com.roomscreens.contentweb

import org.junit.Assert.assertEquals
import org.junit.Test

class WebPanelContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("content-web", WebPanelContract.MODULE_NAME)
    }
}
