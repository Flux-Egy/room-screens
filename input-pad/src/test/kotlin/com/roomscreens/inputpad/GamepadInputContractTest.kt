package com.roomscreens.inputpad

import org.junit.Assert.assertEquals
import org.junit.Test

class GamepadInputContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("input-pad", GamepadInputContract.MODULE_NAME)
    }
}
