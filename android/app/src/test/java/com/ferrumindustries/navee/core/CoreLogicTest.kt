package com.ferrumindustries.navee.core

import com.ferrumindustries.navee.data.Privacy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoreLogicTest {

    @Test
    fun hexRoundTrip() {
        val bytes = byteArrayOf(0x55, 0xAA.toByte(), 0x00, 0x74, 0x73)
        assertEquals("55aa007473", Hex.encode(bytes))
        assertEquals(bytes.toList(), Hex.decode("55 aa 00 74 73")!!.toList())
    }

    @Test
    fun oddOrEmptyHexIsRejected() {
        assertNull(Hex.decode(""))
        assertNull(Hex.decode("5"))
        assertNull(Hex.decode("zz"))
    }

    @Test
    fun addressIsMaskedToTheLastThreeBytes() {
        assertEquals("••:••:••:DD:EE:FF", Privacy.maskAddress("AA:BB:CC:DD:EE:FF"))
        assertEquals("••", Privacy.maskAddress(null))
        assertEquals("••", Privacy.maskAddress("not-an-address"))
    }

    @Test
    fun badDateFallsBackToTheRawText() {
        assertEquals("Unbekannt", Privacy.formatDate(null))
        assertEquals("kein datum", Privacy.formatDate("kein datum"))
    }

    @Test
    fun hashPreviewIsShortened() {
        assertEquals("0123456789ab…", Privacy.shortHash("0123456789abcdef"))
        assertNull(Privacy.shortHash(null))
    }
}
