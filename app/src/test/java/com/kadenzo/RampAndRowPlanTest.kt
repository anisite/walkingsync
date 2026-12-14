package com.kadenzo

import com.kadenzo.workout.Band
import com.kadenzo.workout.BikePoint
import com.kadenzo.workout.Coach
import com.kadenzo.workout.Formats
import com.kadenzo.workout.HrMax
import com.kadenzo.workout.LogEntry
import com.kadenzo.workout.RampFailureDetector
import com.kadenzo.workout.RampLevel
import com.kadenzo.workout.RampTest
import com.kadenzo.workout.RowFormat
import com.kadenzo.workout.RowGuide
import com.kadenzo.workout.RowKind
import com.kadenzo.workout.RowPlans
import com.kadenzo.workout.SessionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RampAndRowPlanTest {
    init { TestStrings.install() }

    // ───── FC max ─────

    @Test fun tanaka_208_moins_0_7_fois_l_age() {
        assertEquals(181, HrMax.tanaka(39))   // 208 − 27,3 = 180,7 (220 − 39 donnerait aussi 181 à cet âge)
        assertEquals(194, HrMax.tanaka(20))
        assertEquals(166, HrMax.tanaka(60))   // 220 − 60 donnerait 160 : l'écart se creuse avec l'âge
    }

    // ───── Rampe ─────

    @Test fun rampe_echauffement_de_5_min_puis_marches_d_une_minute() {
        val steps = RampTest.steps(RampLevel.Standard, ftp = 150)
        assertEquals(RampTest.WARMUP_S, steps.take(5).sumOf { it.seconds })
        assertTrue(steps.take(5).all { it.label.startsWith("Échauff") })
        val ramp = steps.drop(5)
        assertTrue(ramp.all { it.seconds == 60 && it.label.startsWith("Rampe") && !it.isWork })
        // les watts (fraction × FTP) montent de 15 W par minute à partir de 70 W
        val watts = ramp.map { Math.round(it.fraction * 150).toInt() }
        assertEquals(70, watts.first())
        assertEquals(15, watts[1] - watts[0])
        assertTrue(watts.all { it <= 450 })
    }

    @Test fun rampe_les_watts_ne_dependent_pas_du_ftp_utilise_pour_l_exprimer() {
        for (ftp in listOf(60, 120, 333)) {
            val w = RampTest.steps(RampLevel.Strong, ftp).drop(5).take(3).map { Math.round(it.fraction * ftp).toInt() }
            assertEquals(listOf(100, 120, 140), w)
        }
    }

    @Test fun formats_generate_gere_la_rampe() {
        val steps = Formats.generate(30, SessionType.Ramp, ftp = 200, rampLevel = RampLevel.Gentle)
        assertEquals(50, Math.round(steps[5].fraction * 200).toInt())
    }

    private fun points(powers: List<Int?>, startElapsed: Int = RampTest.WARMUP_S, hr: Int? = null): List<BikePoint> {
        val t0 = Instant.parse("2026-12-13T10:00:00Z")
        return powers.mapIndexed { i, p -> BikePoint(t0.plusSeconds(i + 1L), startElapsed + i + 1, 0.0, 0.0, p, 85, hr) }
    }

    @Test fun ftp_est_75_pour_cent_de_la_meilleure_minute() {
        // 3 minutes à 100 W, puis 1 minute à 200 W, puis 1 minute à 120 W (l'effondrement)
        val p = List(180) { 100 } + List(60) { 200 } + List(60) { 120 }
        val r = RampTest.analyze(points(p, hr = 170))
        assertNotNull(r)
        assertEquals(200, r!!.bestMinuteW)
        assertEquals(150, r.ftp)
        assertEquals(170, r.peakHr)
    }

    @Test fun la_meilleure_minute_peut_chevaucher_deux_marches() {
        val p = List(120) { 100 } + List(30) { 150 } + List(30) { 180 } + List(60) { 90 }
        // fenêtre de 60 s la plus forte : 30 s à 150 + 30 s à 180 = 165 W
        assertEquals(165, RampTest.analyze(points(p))!!.bestMinuteW)
    }

    @Test fun l_echauffement_ne_compte_pas() {
        // 200 W pendant l'échauffement (elapsed ≤ 300) ne doit pas fausser le résultat
        val warm = points(List(300) { 300 }, startElapsed = 0)
        val ramp = points(List(200) { 100 })
        assertEquals(100, RampTest.analyze(warm + ramp)!!.bestMinuteW)
    }

    @Test fun rampe_trop_courte_ou_sans_puissance_donne_aucun_resultat() {
        assertNull(RampTest.analyze(points(List(RampTest.MIN_RAMP_S - 1) { 150 })))
        assertNull(RampTest.analyze(points(List(300) { null })))
    }

    @Test fun fin_de_rampe_detectee_apres_10_s_d_effondrement() {
        val d = RampFailureDetector()
        repeat(9) { assertTrue(!d.update(200, 80, 35.0)) }
        assertTrue(d.update(200, 80, 35.0))
    }

    @Test fun un_a_coup_de_quelques_secondes_ne_termine_pas_le_test() {
        val d = RampFailureDetector()
        repeat(5) { d.update(200, 50, 30.0) }
        assertTrue(!d.update(200, 198, 85.0))   // retour à la normale : le compteur repart de zéro
        repeat(9) { assertTrue(!d.update(200, 50, 30.0)) }
    }

    @Test fun puissance_ou_cadence_inconnues_ne_declenchent_jamais_la_fin() {
        val d = RampFailureDetector()
        repeat(60) { assertTrue(!d.update(200, null, null)) }
    }

    @Test fun le_coach_ignore_la_rampe_dans_la_rotation_des_formats() {
        val today = LocalDate.of(2026, 12, 13)
        val longAgo = today.minusDays(3).toEpochDay()
        val history = listOf(
            LogEntry(longAgo - 2, SessionType.Long, 1, false, false),
            LogEntry(longAgo, SessionType.Ramp, 1, false, false),
        )
        // après Longs (dernier format dur « normal »), la rotation continue vers Seuil
        assertEquals(SessionType.Threshold, Coach.recommend(history, today).type)
    }

    @Test fun lendemain_de_rampe_endurance_facile() {
        val today = LocalDate.of(2026, 12, 13)
        val history = listOf(LogEntry(today.minusDays(1).toEpochDay(), SessionType.Ramp, 1, false, false))
        assertEquals(SessionType.Endurance, Coach.recommend(history, today).type)
    }

    // ───── Rameur guidé ─────

    @Test fun chaque_plan_dure_exactement_le_temps_demande() {
        for (f in RowFormat.entries) for (m in f.durations) {
            val plan = RowPlans.generate(f, m)
            assertEquals("$f $m min", m * 60, plan.sumOf { it.seconds })
            assertEquals("$f commence par un échauffement", RowKind.WarmUp, plan.first().kind)
            assertEquals("$f finit par un retour au calme", RowKind.CoolDown, plan.last().kind)
            assertTrue("$f retour au calme >= 5 min", plan.last().seconds >= 300)
        }
    }

    @Test fun cadences_et_fc_cibles_coherentes() {
        for (f in RowFormat.entries) for (m in f.durations) for (st in RowPlans.generate(f, m)) {
            assertTrue("$f cadence ${st.rateLo}-${st.rateHi}", st.rateLo in 14..32 && st.rateLo <= st.rateHi)
            assertTrue("$f FC ${st.hrLo}-${st.hrHi}", st.hrLo in 0.3..1.0 && st.hrLo < st.hrHi && st.hrHi <= 1.0)
        }
    }

    @Test fun intervalles_30_min_donnent_3_efforts_et_40_min_donnent_4() {
        assertEquals(3, RowPlans.generate(RowFormat.Intervals, 30).count { it.kind == RowKind.Work })
        val p40 = RowPlans.generate(RowFormat.Intervals, 40)
        assertEquals(4, p40.count { it.kind == RowKind.Work })
        assertTrue(p40.filter { it.kind == RowKind.Work }.all { it.seconds == 240 && it.hrLo >= 0.85 })
        // une récupération entre deux efforts, pas après le dernier
        assertEquals(3, p40.count { it.kind == RowKind.Rest })
    }

    @Test fun cadence_par_paliers_monte_de_2_en_2_puis_redescend() {
        val rates = RowPlans.generate(RowFormat.StepRate, 40).filter { it.kind == RowKind.Work }.map { (it.rateLo + it.rateHi) / 2 }
        assertEquals(listOf(20, 22, 24, 26, 28, 30, 28, 26, 24, 22), rates)
        val r30 = RowPlans.generate(RowFormat.StepRate, 30).filter { it.kind == RowKind.Work }.map { (it.rateLo + it.rateHi) / 2 }
        assertEquals(listOf(20, 22, 24, 26, 28, 30), r30)
    }

    @Test fun guide_suit_le_temps_ecoule_et_s_arrete_en_pause() {
        val plan = RowPlans.generate(RowFormat.Intervals, 30)
        val start = RowGuide.state(plan, 0, null, null, 180)
        assertEquals(0, start.stepIndex)
        assertEquals(240, start.stepRemainingS)
        // à 240 s on passe au 2e palier d'échauffement
        val g = RowGuide.state(plan, 240, 20, 100, 180)
        assertEquals(1, g.stepIndex)
        assertEquals(120, g.stepRemainingS)
        // le temps écoulé de l'enregistreur ne bouge pas en pause : même état
        assertEquals(g.stepIndex, RowGuide.state(plan, 240, 20, 100, 180).stepIndex)
        val end = RowGuide.state(plan, 1800, 20, 100, 180)
        assertTrue(end.finished)
        assertEquals(0, end.stepRemainingS)
    }

    @Test fun guide_compare_cadence_et_fc_aux_cibles() {
        val plan = RowPlans.generate(RowFormat.Intervals, 30)
        val workStart = 360   // premier effort : cadence 24–28, FC 85–95 % de 180 = 153–171 bpm
        assertEquals(RowKind.Work, RowGuide.state(plan, workStart, 26, 160, 180).step.kind)
        val ok = RowGuide.state(plan, workStart, 26, 160, 180)
        assertEquals(Band.In, ok.rateBand); assertEquals(Band.In, ok.hrBand)
        assertEquals(153, ok.hrLoBpm); assertEquals(171, ok.hrHiBpm)
        assertEquals(Band.High, RowGuide.state(plan, workStart, 32, 175, 180).rateBand)
        assertEquals(Band.High, RowGuide.state(plan, workStart, 32, 175, 180).hrBand)
        assertEquals(Band.Low, RowGuide.state(plan, workStart, 20, 120, 180).rateBand)
        assertEquals(Band.Low, RowGuide.state(plan, workStart, 20, 120, 180).hrBand)
        // à l'arrêt (cadence 0) ou sans montre : inconnu, jamais une fausse alerte
        assertEquals(Band.Unknown, RowGuide.state(plan, workStart, 0, null, 180).rateBand)
        assertEquals(Band.Unknown, RowGuide.state(plan, workStart, 0, null, 180).hrBand)
    }
}
