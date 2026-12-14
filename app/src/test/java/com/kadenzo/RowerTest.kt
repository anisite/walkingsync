package com.kadenzo

import com.kadenzo.ble.Classifier
import com.kadenzo.ble.FtmsCmd
import com.kadenzo.ble.FtmsRower
import com.kadenzo.ble.Kind
import com.kadenzo.ble.RowerSample
import com.kadenzo.session.PendingSession
import com.kadenzo.session.RowDescription
import com.kadenzo.session.SessionRecorder
import com.kadenzo.session.TcxWriter
import com.kadenzo.session.formatPace
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class RowerTest {
    init { TestStrings.install() }

    private fun bytes(vararg v: Int) = v.map { it.toByte() }.toByteArray()

    @Test fun trame_complete() {
        // Drapeaux 0x092C : distance, allure, puissance, énergie, temps écoulé (cadence et coups toujours là si bit 0 = 0).
        val s = FtmsRower.parse(
            bytes(
                0x2C, 0x09,
                48, 0x2A, 0x00,          // 24 coups/min, 42 coups
                0x2C, 0x01, 0x00,        // 300 m
                0x96, 0x00,              // 150 s / 500 m
                0x5F, 0x00,              // 95 W
                0x14, 0x00, 0x58, 0x02, 0x0A,   // 20 kcal
                0x78, 0x00,              // 120 s
            ),
        )!!
        assertEquals(24.0, s.strokeRate!!, 0.01)
        assertEquals(42, s.strokes)
        assertEquals(300.0, s.distanceM!!, 0.01)
        assertEquals(150, s.paceS)
        assertEquals(95, s.powerW)
        assertEquals(20, s.kcal)
        assertEquals(120, s.elapsedS)
    }

    @Test fun trames_partielles_fusionnees() {
        val first = FtmsRower.parse(bytes(0x05, 0x00, 0x2C, 0x01, 0x00))!!   // « More Data » : distance seule
        assertNull(first.strokeRate)
        val merged = FtmsRower.parse(bytes(0x00, 0x00, 50, 0x0A, 0x00))!!.over(first)
        assertEquals(25.0, merged.strokeRate!!, 0.01)
        assertEquals(300.0, merged.distanceM!!, 0.01)
    }

    @Test fun trame_tronquee_rejetee() {
        assertNull(FtmsRower.parse(bytes(0x04, 0x00, 48)))
    }

    @Test fun commande_et_plage_de_force() {
        assertArrayEquals(bytes(0x04, 80), FtmsCmd.resistance(8))
        assertArrayEquals(bytes(0x04, 160), FtmsCmd.resistance(16))
        assertEquals(1..16, FtmsCmd.resistanceRange(bytes(0x0A, 0x00, 0xA0, 0x00, 0x0A, 0x00)))
        assertNull(FtmsCmd.resistanceRange(bytes(0, 0, 0, 0)))
    }

    @Test fun le_q1s_est_reconnu_comme_rameur() {
        val ftms = listOf(UUID.fromString("00001826-0000-1000-8000-00805f9b34fb"))
        assertEquals(Kind.Rower, Classifier.classify("MERACH Q1S PRO", ftms).kind)
        assertEquals(Kind.Treadmill, Classifier.classify("Machine", ftms).kind)
    }

    private fun row(r: SessionRecorder, seconds: Int, from: Int = 0) = repeat(seconds) { i ->
        val t = from + i + 1
        r.onRower(RowerSample(strokeRate = 24.0, strokes = t * 2 / 5, distanceM = t * 3.0, paceS = 167, powerW = 100))
        r.tick()
    }

    @Test fun seance_de_rameur_enregistree() {
        val r = SessionRecorder { 95.2 }
        r.start(rowing = true)
        row(r, 600)
        val s = r.finish()
        assertTrue(s.rowing)
        assertEquals(600, s.durationS)
        assertEquals(1797.0, s.distanceM, 0.01)
        assertEquals(24, s.avgCadence)
        assertEquals(100, s.avgPower)
        assertEquals(57, s.kcal)   // 100 W pendant 10 min × 3,44 kcal/h par watt
        assertEquals("2:47", formatPace(s.avgPaceS))
    }

    @Test fun plus_de_trames_donc_plus_de_puissance() {
        val r = SessionRecorder { 95.2 }
        r.start(rowing = true)
        row(r, 10)
        repeat(20) { r.tick() }   // le rameur se tait
        assertEquals(0, r.live.value.powerW)
        assertEquals(0, r.live.value.strokeRate)
        assertEquals(27.0, r.live.value.distanceM, 0.01)
    }

    @Test fun la_pause_ne_compte_pas() {
        val r = SessionRecorder { 95.2 }
        r.start(rowing = true)
        row(r, 10)
        r.pause()
        row(r, 30, from = 10)
        r.resume()
        row(r, 10, from = 40)
        val s = r.finish()
        assertEquals(20, s.durationS)
        assertEquals(57.0, s.distanceM, 0.01)
    }

    @Test fun tcx_description_et_sauvegarde() {
        val r = SessionRecorder { 95.2 }
        r.start(rowing = true)
        row(r, 360)
        val s = r.finish()
        val xml = TcxWriter.write(s)
        assertTrue(xml.contains("<Cadence>24</Cadence>"))
        assertTrue(xml.contains("<ns3:Watts>100</ns3:Watts>"))
        assertTrue(xml.contains("xmlns:ns3="))
        assertTrue(RowDescription.of(s).contains("rameur"))
        val back = PendingSession.parse("walk-1.json", PendingSession.walkToJson(s)) as PendingSession.Walk
        assertTrue(back.summary.rowing)
        assertEquals(s.strokes, back.summary.strokes)
        assertEquals(100, back.summary.avgPower)
        assertEquals(24, back.summary.avgCadence)
    }
}
