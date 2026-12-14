package com.kadenzo

import com.kadenzo.workout.Coach
import com.kadenzo.workout.Formats
import com.kadenzo.workout.LogEntry
import com.kadenzo.workout.SessionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FormatsTest {
    init { TestStrings.install() }
    @Test fun everyFormatLastsExactlyTheRequestedTime() {
        // Le test de rampe n'a pas de durée choisie : elle dépend de la pente (voir RampAndRowPlanTest).
        for (t in SessionType.entries.filter { it != SessionType.Ramp }) for (m in listOf(30, 35, 40, 45)) {
            val steps = Formats.generate(m, t)
            assertEquals("$t $m min", m * 60, steps.sumOf { it.seconds })
            assertTrue("$t $m: toutes les étapes > 0 s", steps.all { it.seconds > 0 })
        }
    }

    @Test fun shortIntervalsAreCappedAndCounted() {
        val s = Formats.generate(30, SessionType.Short, 1.2)
        assertTrue(s.filter { it.isWork }.all { it.fraction <= 1.05 && it.seconds == 60 })
        assertEquals(s.count { it.isWork }, s.count { it.label.startsWith("Intervalle") })
        assertTrue(s.count { it.isWork } in 1..8)
    }

    @Test fun thresholdHasFewLongBlocks() {
        val s = Formats.generate(45, SessionType.Threshold)
        assertEquals(10 * 60, s.first { it.isWork }.seconds)
        assertTrue(s.count { it.isWork } in 1..3)
    }

    @Test fun enduranceHasNoWorkSteps() {
        val s = Formats.generate(40, SessionType.Endurance)
        assertTrue(s.none { it.isWork })
        assertTrue(s.filter { it.label.startsWith("Endurance") }.all { it.fraction <= 0.65 })
    }

    private val today = LocalDate.of(2026, 11, 21)
    private fun e(daysAgo: Int, t: SessionType, bad: Boolean = false) =
        LogEntry(today.toEpochDay() - daysAgo, t, if (bad) 3 else 1, false, false)

    @Test fun firstSessionIsLongIntervals() {
        assertEquals(SessionType.Long, Coach.recommend(emptyList(), today).type)
    }

    @Test fun dayAfterHardSessionIsEasy() {
        assertEquals(SessionType.Endurance, Coach.recommend(listOf(e(1, SessionType.Long)), today).type)
    }

    @Test fun hardFormatsRotate() {
        assertEquals(SessionType.Threshold, Coach.recommend(listOf(e(2, SessionType.Long)), today).type)
        assertEquals(SessionType.Short, Coach.recommend(listOf(e(2, SessionType.Threshold)), today).type)
        assertEquals(SessionType.Long, Coach.recommend(listOf(e(2, SessionType.Short)), today).type)
    }

    @Test fun rotationSkipsOverEasySessions() {
        val h = listOf(e(4, SessionType.Threshold), e(3, SessionType.Endurance))
        assertEquals(SessionType.Short, Coach.recommend(h, today.plusDays(0)).type)
    }

    @Test fun twoBadSessionsLightenNextHardOne() {
        val h = listOf(e(5, SessionType.Long, bad = true), e(3, SessionType.Threshold, bad = true))
        val r = Coach.recommend(h, today)
        assertEquals(0.95, r.scale, 1e-9)
        assertTrue(r.type.hard)
    }

    @Test fun longBreakLightensNextSession() {
        assertEquals(0.95, Coach.recommend(listOf(e(10, SessionType.Short)), today).scale, 1e-9)
    }
}
