package com.kadenzo

import com.kadenzo.ble.Ftms
import com.kadenzo.ble.HeartRateParser
import com.kadenzo.ble.WalkingPadProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

class ProtocolsTest {

    @Test fun ftms_vitesse_distance_duree() {
        // flags 0x0404 : distance (bit 2) + temps écoulé (bit 10), vitesse présente (bit 0 à 0)
        val s = Ftms.parse(bytes(0x04, 0x04, 0x40, 0x01, 0x6A, 0x09, 0x00, 0x98, 0x0A))
        assertNotNull(s)
        assertEquals(3.2, s!!.speedKmh, 0.001)
        assertEquals(2410.0, s.distanceM!!, 0.001)
        assertEquals(2712, s.elapsedS)
    }

    @Test fun ftms_paquet_trop_court_est_ignore() {
        assertNull(Ftms.parse(bytes(0x04, 0x04, 0x40)))
        assertNull(Ftms.parse(bytes()))
    }

    @Test fun walkingpad_paquet_complet() {
        val p = WalkingPadProtocol()
        val frame = bytes(0xF8, 0xA2, 0x01, 32, 0x01, 0x00, 0x0A, 0x98, 0x00, 0x00, 0xF1, 0x00, 0x12, 0x34, 0, 0, 0, 0, 0xAA, 0xFD)
        val out = p.feed(frame)
        assertEquals(1, out.size)
        assertEquals(3.2, out[0].speedKmh, 0.001)
        assertEquals(2712, out[0].elapsedS)
        assertEquals(2410.0, out[0].distanceM!!, 0.001)   // 241 × 10 m
        assertEquals(0x1234, out[0].steps)
    }

    @Test fun walkingpad_paquet_coupe_en_deux_notifications() {
        val p = WalkingPadProtocol()
        val frame = bytes(0xF8, 0xA2, 0x01, 20, 0x01, 0x00, 0x00, 0x3C, 0x00, 0x00, 0x05, 0x00, 0x00, 0x50, 0, 0, 0, 0, 0xAA, 0xFD)
        assertEquals(0, p.feed(frame.copyOfRange(0, 11)).size)
        val out = p.feed(frame.copyOfRange(11, frame.size))
        assertEquals(1, out.size)
        assertEquals(2.0, out[0].speedKmh, 0.001)
        assertEquals(60, out[0].elapsedS)
        assertEquals(50.0, out[0].distanceM!!, 0.001)
    }

    @Test fun walkingpad_commandes() {
        assertArrayEquals(bytes(0xF7, 0xA2, 0x00, 0x00, 0xA2, 0xFD), WalkingPadProtocol.QUERY)
        assertArrayEquals(bytes(0xF7, 0xA2, 0x04, 0x01, 0xA7, 0xFD), WalkingPadProtocol.start())
        assertArrayEquals(bytes(0xF7, 0xA2, 0x02, 0x01, 0xA5, 0xFD), WalkingPadProtocol.mode(1))
        assertArrayEquals(bytes(0xF7, 0xA2, 0x01, 30, 0xC1, 0xFD), WalkingPadProtocol.speed(30))
        assertArrayEquals(bytes(0xF7, 0xA2, 0x01, 0, 0xA3, 0xFD), WalkingPadProtocol.speed(0))
    }

    @Test fun frequence_cardiaque_8_et_16_bits() {
        assertEquals(98, HeartRateParser.parse(bytes(0x00, 98)))
        assertEquals(300, HeartRateParser.parse(bytes(0x01, 0x2C, 0x01)))
        assertNull(HeartRateParser.parse(bytes(0x00)))
    }
}
