package com.roomscreens.environments

import org.junit.Assert.assertEquals
import org.junit.Test

class EnvironmentContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("environments", EnvironmentContract.MODULE_NAME)
    }
}
