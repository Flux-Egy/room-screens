package com.roomscreens.contentremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RemotePcPairingTest {

    @Test
    fun parsesQrJsonAndManualFallback() {
        val qr = """{"v":1,"host":"192.168.1.42","port":48291,"token":"abc123","proto":"room-screens-lan-mjpeg-v1"}"""
        val parsed = RemotePcPairingInfo.parseQrOrManual(qr)
        assertNotNull(parsed)
        assertEquals("192.168.1.42", parsed!!.host)
        assertEquals(48291, parsed.port)
        assertEquals("abc123", parsed.token)

        val manual = RemotePcPairingInfo.parseQrOrManual("10.0.0.5:48291:tok99")
        assertNotNull(manual)
        assertEquals("10.0.0.5", manual!!.host)

        assertNull(RemotePcPairingInfo.parseQrOrManual("not-valid"))
    }
}
