package com.roomscreens.testharness

import org.junit.Assert.assertEquals
import org.junit.Test

class HarnessContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("test-harness", HarnessContract.MODULE_NAME)
    }
}
