package com.roomscreens.environments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvironmentCatalogTest {

    @Test
    fun tenNamedScenesSplitIntoSixDefaultAndFourExtended() {
        assertEquals(10, EnvironmentScene.entries.size)
        assertEquals(6, EnvironmentScene.defaultSet().size)
        assertEquals(4, EnvironmentScene.extendedSet().size)
        assertTrue(EnvironmentScene.YOUR_ROOM.usesCamera)
        assertFalse(EnvironmentScene.BEACH.usesCamera)
    }

    @Test
    fun proceduralAmbientAudioGeneratesNonSilentSamples() {
        val pcm = AmbientAudioController.synthesizeLoop(EnvironmentScene.BEACH, 1600, 16000)
        assertEquals(1600, pcm.size)
        assertTrue(pcm.any { it != 0.toShort() })
    }
}
