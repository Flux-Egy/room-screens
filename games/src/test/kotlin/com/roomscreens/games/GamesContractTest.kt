package com.roomscreens.games

import org.junit.Assert.assertEquals
import org.junit.Test

class GamesContractTest {
    @Test
    fun moduleNameMatches() {
        assertEquals("games", GamesContract.MODULE_NAME)
    }
}
