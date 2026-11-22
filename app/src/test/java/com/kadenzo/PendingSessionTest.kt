package com.kadenzo

import com.kadenzo.session.PendingSession
import com.kadenzo.session.Point
import com.kadenzo.session.Summary
import com.kadenzo.workout.BikePoint
import com.kadenzo.workout.SessionType
import com.kadenzo.workout.Step
import com.kadenzo.workout.buildRideSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PendingSessionTest {
    private val t0 = Instant.parse("2026-11-22T13:00:00Z")

    @Test fun walkSurvivesRoundTrip() {
        val pts = (1..120).map { Point(t0.plusSeconds(it.toLong()), it, it * 1.2, 3.4, if (it % 10 == 0) null else 100 + it % 20) }
        val s = Summary(t0, 120, 144.0, 105, 119, 14, pts)
        val r = PendingSession.parse("walk-1.json", PendingSession.walkToJson(s)) as PendingSession.Walk
        assertEquals(120, r.summary.durationS)
        assertEquals(144.0, r.summary.distanceM, 0.1)
        assertEquals(14, r.summary.kcal)
        assertEquals(120, r.summary.points.size)
        assertNull(r.summary.points[9].hr)               // « pas de FC » conservé
        assertEquals(t0, r.summary.start)
        assertEquals(t0.plusSeconds(5), r.summary.points[4].time)
        assertEquals(s.maxHr, r.summary.maxHr)
    }

    @Test fun bikeSurvivesRoundTripAndKeepsSteps() {
        val steps = listOf(Step(60, 0.45, "Échauffement 1/5", cadence = 70), Step(180, 0.9, "Intervalle 1/2", isWork = true, cadence = 85))
        val pts = (1..200).map { BikePoint(t0.plusSeconds(it.toLong()), it, it * 5.0, 22.0, 100 + it % 30, if (it < 5) null else 80, 120) }
        val sum = buildRideSummary(t0, 200, 1800, 1000.0, pts, aborted = true, safetyTriggered = true, ftp = 120, steps = steps)
        val r = PendingSession.parse("bike-1.json", PendingSession.bikeToJson(sum, SessionType.Threshold)) as PendingSession.Bike
        assertEquals(SessionType.Threshold, r.type)
        assertEquals(sum.avgPower, r.summary.avgPower)
        assertEquals(sum.kj, r.summary.kj)
        assertEquals(sum.avgCadence, r.summary.avgCadence)
        assertTrue(r.summary.safetyTriggered)
        assertTrue(r.summary.aborted)                    // 200 s sur 1800 prévues : arrêtée avant la fin
        assertEquals(steps, r.summary.steps)
        assertNull(r.summary.points[0].cadence)
    }

    @Test fun corruptedFileIsIgnored() {
        assertNull(PendingSession.parse("walk-2.json", "{\"v\":1,\"kind\":\"walk\",\"sta"))   // fichier coupé net
        assertNull(PendingSession.parse("walk-3.json", ""))
    }
}
