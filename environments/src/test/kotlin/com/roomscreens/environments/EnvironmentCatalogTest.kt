package com.roomscreens.environments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvironmentCatalogTest {

    @Test
    fun tenNamedScenesSplitIntoSixDefaultAndFourExtended() {
        assertEquals(10, EnvironmentScene.entries.size)
        assertEquals(6, EnvironmentScene.defaultSet().size)
        assertEquals(4, EnvironmentScene.extendedSet().size)
        assertEquals(9, EnvironmentScene.virtualScenes().size)
        assertTrue(EnvironmentScene.YOUR_ROOM.usesCamera)
        assertFalse(EnvironmentScene.BEACH.usesCamera)
    }

    @Test
    fun everyVirtualSceneDeclaresUniquePanoramaAndThumbnailAssets() {
        assertNull(EnvironmentScene.YOUR_ROOM.assetFileName)
        assertNull(EnvironmentScene.YOUR_ROOM.thumbnailFileName)
        assertNull(EnvironmentAssetLoader.panoramaAssetPath(EnvironmentScene.YOUR_ROOM))
        assertNull(EnvironmentAssetLoader.thumbnailAssetPath(EnvironmentScene.YOUR_ROOM))

        val virtualScenes = EnvironmentScene.virtualScenes()
        assertEquals(9, virtualScenes.size)
        val seenPanos = mutableSetOf<String>()
        val seenThumbs = mutableSetOf<String>()
        for (scene in virtualScenes) {
            val asset = scene.assetFileName
            val thumb = scene.thumbnailFileName
            assertNotNull("Missing assetFileName for ${scene.name}", asset)
            assertNotNull("Missing thumbnailFileName for ${scene.name}", thumb)
            assertEquals("${scene.id}.jpg", asset)
            assertEquals("thumb_${scene.id}.jpg", thumb)
            assertEquals("environments/${scene.id}.jpg", EnvironmentAssetLoader.panoramaAssetPath(scene))
            assertEquals("environments/thumb_${scene.id}.jpg", EnvironmentAssetLoader.thumbnailAssetPath(scene))
            assertTrue("Duplicate panorama asset $asset", seenPanos.add(asset!!))
            assertTrue("Duplicate thumbnail asset $thumb", seenThumbs.add(thumb!!))
        }
    }

    @Test
    fun proceduralAmbientAudioGeneratesNonSilentSamples() {
        val pcm = AmbientAudioController.synthesizeLoop(EnvironmentScene.BEACH, 1600, 16000)
        assertEquals(1600, pcm.size)
        assertTrue(pcm.any { it != 0.toShort() })
    }
}
