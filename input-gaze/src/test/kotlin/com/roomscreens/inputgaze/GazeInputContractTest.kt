package com.roomscreens.inputgaze

import org.junit.Assert.assertEquals
import org.junit.Test

class GazeInputContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("input-gaze", GazeInputContract.MODULE_NAME)
    }
}
