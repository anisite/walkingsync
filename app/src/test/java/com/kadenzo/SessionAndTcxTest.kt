package com.kadenzo

import com.kadenzo.ble.TreadmillSample
import com.kadenzo.session.Point
import com.kadenzo.session.SessionRecorder
import com.kadenzo.session.Summary
import com.kadenzo.session.TcxWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import kotlin.math.sin

class SessionAndTcxTest {

    @Test fun recorder_distance_relative_au_compteur_du_tapis() {
        val r = SessionRecorder { 95.2 }
        r.start()
        // Le compteur du tapis démarre à 5 000 m (séances précédentes) : on ne compte que le nouveau trajet.
        repeat(60) { i ->
            r.onTreadmill(TreadmillSample(3.6, 5000.0 + i + 1, i + 1, null))
            r.onHeartRate(100)
            r.tick()
        }
        val s = r.finish()
        assertEquals(60, s.durationS)
        assertEquals(59.0, s.distanceM, 1.0)
        assertEquals(100, s.avgHr)
        assertTrue(s.kcal >= 0)
    }

    @Test fun recorder_calories_nettes_sans_repos() {
        // 95,2 kg à 3,2 km/h pendant 45 min : 0,1 × 53,33 m/min × 95,2 kg × 5 / 1000 = 2,54 kcal/min ≈ 114 kcal
        val r = SessionRecorder { 95.2 }
        r.start()
        r.onTreadmill(TreadmillSample(3.2, null, null, null))
        repeat(45 * 60) { r.tick() }
        assertEquals(114.0, r.finish().kcal.toDouble(), 2.0)
    }

    @Test fun recorder_pause_ne_compte_pas() {
        val r = SessionRecorder { 95.2 }
        r.start()
        r.onTreadmill(TreadmillSample(3.0, null, null, null))
        repeat(10) { r.tick() }
        r.pause()
        repeat(10) { r.tick() }
        assertEquals(10, r.finish().durationS)
    }

    @Test fun tcx_contient_les_champs_attendus_par_strava() {
        val start = Instant.parse("2026-11-21T13:00:00Z")
        val pts = (1..3).map { Point(start.plusSeconds(it.toLong()), it, it * 1.0, 3.6, 90 + it) }
        val xml = TcxWriter.write(Summary(start, 3, 3.0, 91, 93, 1, pts))
        assertTrue(xml.contains("<TotalTimeSeconds>3</TotalTimeSeconds>"))
        assertTrue(xml.contains("<DistanceMeters>3.0</DistanceMeters>"))
        assertTrue(xml.contains("<AverageHeartRateBpm><Value>91</Value></AverageHeartRateBpm>"))
        assertEquals(3, Regex("<Trackpoint>").findAll(xml).count())
        assertFalse(xml.contains("<Position>"))   // pas de GPS : activité sur tapis
    }

    /** Écrit des fichiers d'exemple dans ../samples (à envoyer sur strava.com/upload pour voir le rendu). */
    @Test fun genere_les_fichiers_d_exemple() {
        val dir = File("../samples").also { it.mkdirs() }
        val t0 = Instant.parse("2026-11-21T13:00:00Z")

        fun build(name: String, seconds: Int, hr: ((Int) -> Int?)?, speed: (Int) -> Double): Summary {
            var dist = 0.0
            val pts = (1..seconds).map { i ->
                val v = speed(i)
                dist += v / 3.6
                Point(t0.plusSeconds(i.toLong()), i, dist, v, hr?.invoke(i))
            }
            val hrs = pts.mapNotNull { it.hr }
            var kcal = 0.0
            pts.forEach { kcal += (0.1 * (it.speedKmh * 1000 / 60)) * 95.2 / 1000.0 * 5.0 / 60.0 }   // calories nettes
            val s = Summary(t0, seconds, dist, hrs.takeIf { it.isNotEmpty() }?.average()?.toInt(), hrs.maxOrNull(), kcal.toInt(), pts)
            File(dir, name).writeText(TcxWriter.write(s))
            println("SAMPLE $name: ${"%.2f".format(dist / 1000)} km, ${seconds / 60} min, FC moy=${s.avgHr} max=${s.maxHr}, ${s.kcal} kcal")
            return s
        }

        build("1-marche-45min-avec-fc.tcx", 45 * 60, { i -> (98 + 8 * sin(i / 90.0)).toInt() }) { i -> 3.2 + 0.1 * sin(i / 200.0) }
        build("2-marche-30min-sans-fc.tcx", 30 * 60, null) { _ -> 3.0 }
        build("3-marche-1h-vitesse-variable.tcx", 60 * 60, { i -> (92 + 22 * (i / 3600.0) + 5 * sin(i / 60.0)).toInt() }) { i ->
            when { i < 600 -> 2.0; i < 2400 -> 3.5; i < 3000 -> 4.5; else -> 3.0 }
        }
        build("4-courte-5min.tcx", 5 * 60, { _ -> 88 }) { _ -> 2.5 }
    }
}
