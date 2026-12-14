package com.roomscreens.contentremote

import org.junit.Assert.assertEquals
import org.junit.Test

class RemotePcContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("content-remote", RemotePcContract.MODULE_NAME)
    }
}
