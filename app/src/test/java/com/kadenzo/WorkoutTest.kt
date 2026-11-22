package com.kadenzo

import com.kadenzo.workout.BikePoint
import com.kadenzo.workout.BikeTcx
import com.kadenzo.workout.FtpAdapter
import com.kadenzo.workout.Planner
import com.kadenzo.workout.RideSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WorkoutTest {
    init { TestStrings.install() }

    @Test fun duree_totale_respectee_pour_30_35_40_45_min() {
        for (m in listOf(30, 35, 40, 45)) {
            val steps = Planner.generate(m)
            assertEquals("durée pour $m min", m * 60, steps.sumOf { it.seconds })
            assertTrue("retour au calme >= 5 min", steps.last().seconds >= 300)
        }
    }

    @Test fun seance_30_min_4_intervalles_de_3_min() {
        val work = Planner.generate(30).filter { it.isWork }
        assertEquals(4, work.size)
        assertTrue(work.all { it.seconds == 180 })
    }

    @Test fun seance_45_min_intervalles_de_4_min() {
        val work = Planner.generate(45).filter { it.isWork }
        assertEquals(6, work.size)
        assertTrue(work.all { it.seconds == 240 })
    }

    private fun summary(aborted: Boolean = false, safety: Boolean = false, duration: Int = 1800) = RideSummary(
        start = Instant.parse("2026-11-21T13:00:00Z"), durationS = duration, plannedS = 1800, distanceM = 12000.0,
        avgPower = 100, maxPower = 140, avgCadence = 75, avgHr = 130, maxHr = 150, kj = 180,
        aborted = aborted, safetyTriggered = safety, ftp = 120, points = emptyList(),
    )

    @Test fun ftp_selon_le_ressenti() {
        assertEquals(126, FtpAdapter.next(120, FtpAdapter.Rating.Easy, summary()))
        assertEquals(122, FtpAdapter.next(120, FtpAdapter.Rating.Good, summary()))
        assertEquals(120, FtpAdapter.next(120, FtpAdapter.Rating.Hard, summary()))
        assertEquals(114, FtpAdapter.next(120, FtpAdapter.Rating.TooHard, summary()))
    }

    @Test fun ftp_ne_monte_jamais_si_la_securite_fc_est_intervenue() {
        assertEquals(120, FtpAdapter.next(120, FtpAdapter.Rating.Easy, summary(safety = true)))
    }

    @Test fun ftp_baisse_si_seance_arretee_tot() {
        assertEquals(116, FtpAdapter.next(120, FtpAdapter.Rating.Easy, summary(aborted = true, duration = 300)))
    }

    @Test fun tcx_velo_contient_puissance_cadence_et_sport_biking() {
        val t = Instant.parse("2026-11-21T13:00:00Z")
        val s = summary().copy(points = listOf(BikePoint(t.plusSeconds(1), 1, 5.0, 20.0, 120, 80, 135)))
        val xml = BikeTcx.write(s)
        assertTrue(xml.contains("Sport=\"Biking\""))
        assertTrue(xml.contains("<ns3:Watts>120</ns3:Watts>"))
        assertTrue(xml.contains("<Cadence>80</Cadence>"))
        assertTrue(xml.contains("<HeartRateBpm><Value>135</Value></HeartRateBpm>"))
    }
}

class DescriptionTest {
    init { TestStrings.install() }
    @Test fun description_riche_contient_plan_resultat_et_ftp() {
        val steps = Planner.generate(30)
        val t = Instant.parse("2026-11-21T13:00:00Z")
        val pts = (1..1800).map { BikePoint(t.plusSeconds(it.toLong()), it, it * 5.0, 18.0, 100, 80, 130) }
        val s = RideSummary(
            start = t, durationS = 1800, plannedS = 1800, distanceM = 9000.0, avgPower = 100, maxPower = 140,
            avgCadence = 80, avgHr = 130, maxHr = 150, kj = 180, aborted = false, safetyTriggered = false,
            ftp = 120, points = pts, steps = steps,
        )
        val d = com.kadenzo.workout.Sparkline.description(s, ftpAfter = 126, rating = "facile")
        assertTrue(d.contains("séance d'intervalles de 30 min"))
        assertTrue(d.contains("Plan : 4 × 3 min à 108 W"))
        assertTrue(d.contains("1. 100 W"))
        assertTrue(d.contains("FTP estimé : 120 → 126 W (ressenti : facile)"))
        assertTrue(!d.any { it in "▁▂▃▄▅▆▇█" })   // pas de mini-graphique en texte
    }

    @Test fun tcx_a_un_tour_par_palier() {
        val steps = Planner.generate(30)
        val t = Instant.parse("2026-11-21T13:00:00Z")
        val pts = (1..1800).map { BikePoint(t.plusSeconds(it.toLong()), it, it * 5.0, 18.0, 100, 80, 130) }
        val s = RideSummary(t, 1800, 1800, 9000.0, 100, 140, 80, 130, 150, 180, false, false, 120, pts, steps)
        val xml = BikeTcx.write(s)
        assertEquals(steps.size, Regex("<Lap ").findAll(xml).count())
    }
}
