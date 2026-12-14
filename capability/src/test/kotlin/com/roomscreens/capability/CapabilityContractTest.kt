package com.roomscreens.capability

import org.junit.Assert.assertEquals
import org.junit.Test

class CapabilityContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("capability", CapabilityContract.MODULE_NAME)
    }
}
