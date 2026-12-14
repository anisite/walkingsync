package com.kadenzo.workout

import com.kadenzo.s

import com.kadenzo.R


import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Les formats de séance. Les trois premiers sont « durs », l'endurance est la séance facile. */
enum class SessionType(val label: String, val hard: Boolean, val blurb: String) {
    Long(s(R.string.long_intervals), true, s(R.string.n3_to_4_min_at)),
    Threshold(s(R.string.threshold_sweet_spot), true, s(R.string.n2_long_blocks_of_8)),
    Short(s(R.string.short_intervals), true, s(R.string.n1_min_at_100_of)),
    Endurance(s(R.string.easy_endurance), false, s(R.string.comfortable_pace_55_to_65)),
    /** Test de FTP en rampe (ajouté en dernier : l'historique stocke le nom, mais garde l'ordre pour les anciennes entrées). */
    Ramp(s(R.string.ramp_test), true, s(R.string.ramp_blurb));

    /** Le prochain format dur dans la rotation Longs → Seuil → Courts → Longs (un test de rampe n'en fait pas partie). */
    fun nextHard(): SessionType = when (this) { Long -> Threshold; Threshold -> Short; Short -> Long; Endurance -> Long; Ramp -> Long }
}

/** Générateurs de séances pour chaque format. Toutes durent exactement le temps demandé. */
object Formats {
    private val warmFractions = listOf(0.45, 0.50, 0.55, 0.60, 0.65)

    private fun warmup(): MutableList<Step> =
        warmFractions.mapIndexed { i, f -> Step(60, f, "Échauffement ${i + 1}/5", cadence = 70 + 2 * i) }.toMutableList()

    /** [scale] ajuste l'intensité des efforts (par ex. 0,95 pour une séance allégée). */
    fun generate(
        minutes: Int, type: SessionType, scale: Double = 1.0,
        /** Seulement pour la rampe : ses paliers sont en watts absolus, exprimés ici en fraction du FTP. */
        ftp: Int = 100, rampLevel: RampLevel = RampLevel.Standard,
    ): List<Step> = when (type) {
        SessionType.Long -> Planner.generate(minutes, 0.90 * scale)
        SessionType.Threshold -> threshold(minutes, 0.82 * scale)
        SessionType.Short -> short(minutes, (1.00 * scale).coerceAtMost(1.05))
        SessionType.Endurance -> endurance(minutes)
        SessionType.Ramp -> RampTest.steps(rampLevel, ftp)
    }

    private fun threshold(minutes: Int, fraction: Double): List<Step> {
        val total = minutes * 60
        val block = if (minutes >= 45) 600 else 480
        val rest = 180
        val n = ((total - 600 + rest) / (block + rest)).coerceIn(1, 3)
        val steps = warmup()
        for (i in 1..n) {
            steps += Step(block, fraction, "Intervalle $i/$n", isWork = true, cadence = 85)
            if (i < n) steps += Step(rest, 0.50, "Récupération", cadence = 70)
        }
        steps += Step(max(300, total - steps.sumOf { it.seconds }), 0.45, "Retour au calme", cadence = 65)
        return steps
    }

    private fun short(minutes: Int, fraction: Double): List<Step> {
        val total = minutes * 60
        val n = ((total - 600 + 60) / 120).coerceIn(1, 8)
        val steps = warmup()
        for (i in 1..n) {
            steps += Step(60, fraction, "Intervalle $i/$n", isWork = true, cadence = 90)
            if (i < n) steps += Step(60, 0.50, "Récupération", cadence = 70)
        }
        steps += Step(max(300, total - steps.sumOf { it.seconds }), 0.45, "Retour au calme", cadence = 65)
        return steps
    }

    /** Endurance : blocs de 5 min qui alternent doucement 58 % et 65 % du FTP pour éviter la monotonie. */
    private fun endurance(minutes: Int): List<Step> {
        val total = minutes * 60
        val steps = warmup()
        var remaining = total - 600
        var k = 1
        while (remaining > 0) {
            val len = min(300, remaining)
            val high = k % 2 == 0
            steps += Step(len, if (high) 0.65 else 0.58, "Endurance $k", cadence = if (high) 85 else 80)
            remaining -= len
            k++
        }
        steps += Step(300, 0.45, "Retour au calme", cadence = 65)
        return steps
    }

    /** Résumé en une ligne d'une séance, pour l'écran de préparation. */
    fun describe(steps: List<Step>, ftp: Int): String {
        val work = steps.filter { it.isWork }
        val cool = steps.lastOrNull()?.seconds?.div(60) ?: 5
        if (work.isEmpty()) {
            val easy = steps.filter { it.label.startsWith("Endurance") }
            val lo = easy.minOfOrNull { (it.fraction * ftp).roundToInt() } ?: 0
            val hi = easy.maxOfOrNull { (it.fraction * ftp).roundToInt() } ?: 0
            return s(R.string.n5_min_warm_up_60, easy.sumOf { it.seconds } / 60, lo, hi, cool)
        }
        val w = work.first()
        val rest = steps.firstOrNull { !it.isWork && it.label.startsWith("Récup") }
        val len = if (w.seconds % 60 == 0) "${w.seconds / 60} min" else "${w.seconds} s"
        return s(R.string.n5_min_warm_up_at, work.size, len, (ftp * w.fraction).roundToInt()) +
            (rest?.let { s(R.string.recovery_min_at_w, it.seconds / 60, (ftp * it.fraction).roundToInt()) } ?: "") +
            s(R.string.min_cool_down, cool)
    }
}
