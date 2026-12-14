package com.roomscreens.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64

class ViewerProfileTest {

    @Test
    fun cameraBlockedDisablesHandInputAndForcesPanorama() {
        val blocked = ViewerPolicy.evaluateCameraCover(cameraClear = false)
        assertFalse(blocked.handTrackingAllowed)
        assertTrue(blocked.forcePanoramaEnvironment)

        val clear = ViewerPolicy.evaluateCameraCover(cameraClear = true)
        assertTrue(clear.handTrackingAllowed)
        assertFalse(clear.forcePanoramaEnvironment)
    }

    @Test
    fun parsesCardboardProtobufQrPayload() {
        // Build minimal Cardboard DeviceParams protobuf: vendor="TestCo", model="OpenVR", screenToLens=0.045m, ipd=0.064m
        val out = ByteArrayOutputStream()
        fun writeStr(fieldNum: Int, s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            out.write((fieldNum shl 3) or 2)
            out.write(b.size)
            out.write(b)
        }
        fun writeFloat(fieldNum: Int, f: Float) {
            val bits = f.toRawBits()
            out.write((fieldNum shl 3) or 5)
            out.write(bits and 0xFF)
            out.write((bits ushr 8) and 0xFF)
            out.write((bits ushr 16) and 0xFF)
            out.write((bits ushr 24) and 0xFF)
        }
        writeStr(1, "TestCo")
        writeStr(2, "OpenVR")
        writeFloat(3, 0.045f)
        writeFloat(4, 0.064f)

        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
        val parsed = CardboardProfileParser.parseQrPayload("https://g.co/cardboard?p=$encoded")
        assertNotNull(parsed)
        assertEquals("TestCo OpenVR", parsed!!.name)
        assertEquals(64.0f, parsed.interLensDistanceMm, 0.1f)
        assertEquals(45.0f, parsed.screenToLensDistanceMm, 0.1f)
        assertTrue(parsed.calibrated)
    }

    @Test
    fun physicalFitChecklistHandlesWorkedPhoneDimensions() {
        val fits = ViewerPolicy.checkPhysicalFit(phoneDiagonalInches = 6.83f, viewerMaxSlotInches = 7.0f, viewerOpenFront = true)
        assertTrue(fits.contains("fits"))
        assertTrue(fits.contains("Camera Cover Check"))

        val tooBig = ViewerPolicy.checkPhysicalFit(phoneDiagonalInches = 6.83f, viewerMaxSlotInches = 6.5f, viewerOpenFront = false)
        assertTrue(tooBig.contains("exceeds"))
        assertTrue(tooBig.contains("Closed-front"))
    }

    @Test
    fun viewerProfilePersistenceRoundTrip() {
        val p = ViewerProfile(
            id = "open-front-1",
            name = "Open Front Viewer",
            interLensDistanceMm = 65f,
            screenToLensDistanceMm = 44f,
            hasOpenFront = true,
            cameraClearConfirmed = true,
            calibrated = true,
            cameraOffsetXMm = 12f,
            cameraOffsetAssumedCenter = false,
        )
        val restored = ViewerProfilePersistence.deserialize(ViewerProfilePersistence.serialize(listOf(p)))
        assertEquals(1, restored.size)
        assertEquals("Open Front Viewer", restored[0].name)
        assertTrue(restored[0].canUseCameraPassthroughAndHands())
        assertTrue(restored[0].cameraShiftNormalized() > 0f)
    }
}
