package com.roomscreens.spatial

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugOverlayPolicyTest {

    @Test
    fun releaseBuildAlwaysHidesDebugOverlaysEvenWhenFlagSet() {
        assertFalse(DebugOverlayPolicy.shouldShowDebugOverlays(isDebugBuild = false, userFlagEnabled = false))
        assertFalse(DebugOverlayPolicy.shouldShowDebugOverlays(isDebugBuild = false, userFlagEnabled = true))
    }

    @Test
    fun debugBuildShowsOverlaysOnlyWhenExplicitlyEnabled() {
        assertFalse(DebugOverlayPolicy.shouldShowDebugOverlays(isDebugBuild = true, userFlagEnabled = false))
        assertTrue(DebugOverlayPolicy.shouldShowDebugOverlays(isDebugBuild = true, userFlagEnabled = true))
    }
}
