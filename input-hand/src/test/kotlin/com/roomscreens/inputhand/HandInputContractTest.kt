package com.roomscreens.inputhand

import org.junit.Assert.assertEquals
import org.junit.Test

class HandInputContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("input-hand", HandInputContract.MODULE_NAME)
    }
}
