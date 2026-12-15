package com.roomscreens.spatial

/**
 * Ensures numeric diagnostic overlays (angles, deltas, activation counters, thermal step)
 * are strictly disabled in release builds and off by default in debug builds.
 */
object DebugOverlayPolicy {
    fun shouldShowDebugOverlays(isDebugBuild: Boolean, userFlagEnabled: Boolean): Boolean =
        isDebugBuild && userFlagEnabled
}
