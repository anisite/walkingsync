package com.kadenzo.workout

import com.kadenzo.R
import com.kadenzo.s
import kotlin.math.roundToInt

/** FC max : Tanaka (208 − 0,7 × âge), plus juste que 220 − âge, mais à ±10 bpm près pour un individu. */
object HrMax {
    fun tanaka(age: Int): Int = (208 - 0.7 * age).roundToInt()

    /** Plage acceptée pour une FC max saisie ou observée. */
    val valid = 120..230
}

/** Pente de la rampe : puissance de départ et hausse à chaque minute. */
enum class RampLevel(val startW: Int, val stepW: Int) {
    Gentle(50, 10),
    Standard(70, 15),
    Strong(100, 20),
}

/** Résultat d'un test de rampe : meilleure minute mesurée, FTP qui en découle, FC la plus haute atteinte. */
data class RampResult(val bestMinuteW: Int, val ftp: Int, val rampSeconds: Int, val peakHr: Int?)

/**
 * Test de rampe : échauffement de 5 min, puis la puissance monte d'un cran chaque minute (mode ERG)
 * jusqu'à ce que tu ne puisses plus suivre. FTP = 75 % de la meilleure minute (méthode usuelle des tests de rampe).
 * La FC ne réduit pas la puissance pendant ce test : l'arrêt est volontaire, ou détecté quand la cadence s'effondre.
 */
object RampTest {
    const val WARMUP_S = 300
    private const val STAGE_S = 60
    private const val MAX_STAGES = 30
    private const val MAX_WATTS = 450
    const val FTP_FRACTION = 0.75
    /** Durée minimale de rampe (hors échauffement) pour qu'un résultat ait un sens. */
    const val MIN_RAMP_S = 180

    private fun round5(w: Double) = ((w / 5).roundToInt() * 5).coerceAtLeast(20)

    /** [ftp] sert seulement à exprimer les watts en fraction du FTP (le moteur de séance raisonne ainsi). */
    fun steps(level: RampLevel, ftp: Int): List<Step> {
        val f = ftp.coerceAtLeast(1).toDouble()
        val out = mutableListOf<Step>()
        listOf(0.5, 0.6, 0.7, 0.8, 0.9).forEachIndexed { i, k ->
            val w = round5(level.startW * k)
            out += Step(STAGE_S, w / f, "Échauffement ${i + 1}/5", cadence = 80 + i)
        }
        var k = 1
        while (k <= MAX_STAGES) {
            val w = level.startW + level.stepW * (k - 1)
            if (w > MAX_WATTS) break
            out += Step(STAGE_S, w / f, "Rampe $k", cadence = 85)
            k++
        }
        return out
    }

    fun isRampStep(label: String) = label.startsWith("Rampe")

    fun describe(level: RampLevel): String =
        s(R.string.ramp_describe, level.startW, level.stepW)

    /**
     * Meilleure minute de puissance mesurée pendant la rampe → FTP. Renvoie null si la rampe a duré moins de
     * [MIN_RAMP_S] ou si la puissance n'a pas été mesurée.
     */
    fun analyze(points: List<BikePoint>): RampResult? {
        val ramp = points.filter { it.elapsedS > WARMUP_S }
        if (ramp.size < MIN_RAMP_S) return null
        val power = ramp.map { it.powerW }
        var best = 0.0
        var sum = 0
        var valid = 0
        for (i in power.indices) {
            power[i]?.let { sum += it; valid++ }
            if (i >= STAGE_S) power[i - STAGE_S]?.let { sum -= it; valid-- }
            if (i >= STAGE_S - 1 && valid == STAGE_S) best = maxOf(best, sum.toDouble() / STAGE_S)
        }
        if (best <= 0) return null
        val bestW = best.roundToInt()
        return RampResult(bestW, (bestW * FTP_FRACTION).roundToInt(), ramp.size, ramp.mapNotNull { it.hr }.maxOrNull())
    }

    fun description(sum: RideSummary, result: RampResult?, ftpAfter: Int?): String = buildString {
        append(s(R.string.ramp_strava_title, sum.durationS / 60))
        if (result != null) {
            append(s(R.string.ramp_strava_result, result.bestMinuteW, result.ftp))
            result.peakHr?.let { append(s(R.string.ramp_strava_hr, it)) }
            if (ftpAfter != null && ftpAfter != sum.ftp) append(s(R.string.ramp_strava_ftp, sum.ftp, ftpAfter))
        } else append(s(R.string.ramp_strava_no_result))
        append(" · ${sum.kj} kcal")
    }
}

/**
 * Détecte la fin d'une rampe : la machine tient la cible (mode ERG), donc quand le pédalage s'effondre,
 * la puissance mesurée tombe sous la cible ou la cadence sous 40 tr/min. Il faut [needed] secondes de suite
 * pour éviter qu'un à-coup ne termine le test.
 */
class RampFailureDetector(private val needed: Int = 10) {
    private var run = 0

    fun update(targetW: Int, powerW: Int?, cadenceRpm: Double?): Boolean {
        val failing = (powerW != null && powerW < targetW * 0.8) || (cadenceRpm != null && cadenceRpm < 40)
        run = if (failing) run + 1 else 0
        return run >= needed
    }
}
