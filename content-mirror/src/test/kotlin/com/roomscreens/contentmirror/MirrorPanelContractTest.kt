package com.roomscreens.contentmirror

import org.junit.Assert.assertEquals
import org.junit.Test

class MirrorPanelContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("content-mirror", MirrorPanelContract.MODULE_NAME)
    }
}
