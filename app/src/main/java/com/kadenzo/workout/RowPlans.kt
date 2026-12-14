package com.kadenzo.workout

import androidx.annotation.StringRes
import com.kadenzo.R
import com.kadenzo.s

/** Rôle d'un palier de séance de rameur. */
enum class RowKind(val hard: Boolean) { WarmUp(false), Steady(false), Work(true), Rest(false), CoolDown(false) }

/**
 * Un palier : durée, cadence de coups cible (coups/min), FC cible en fraction de la FC max.
 * [index] / [count] numérotent les paliers de même rôle (« Intervalle 2/4 ») ; [cue] est le conseil de technique à afficher.
 */
data class RowStep(
    val kind: RowKind,
    val seconds: Int,
    val rateLo: Int,
    val rateHi: Int,
    val hrLo: Double,
    val hrHi: Double,
    val index: Int = 1,
    val count: Int = 1,
    @StringRes val cue: Int? = null,
) {
    fun name(): String = when (kind) {
        RowKind.WarmUp -> s(R.string.row_step_warmup)
        RowKind.Steady -> if (count > 1) s(R.string.row_step_block, index, count) else s(R.string.row_step_steady)
        RowKind.Work -> s(R.string.row_step_work, index, count)
        RowKind.Rest -> s(R.string.step_recovery)
        RowKind.CoolDown -> s(R.string.step_cooldown)
    }
}

/**
 * Formats de séance de rameur. Repères de cadence (coups/min) et de FC (en % de la FC max) : valeurs courantes de la pratique
 * de l'aviron en salle (endurance fondamentale facile, intervalles 4 × 4 min, travail de cadence), pas des prescriptions médicales.
 */
enum class RowFormat(@StringRes val label: Int, @StringRes val blurb: Int, val durations: List<Int>) {
    Steady(R.string.row_fmt_steady, R.string.row_fmt_steady_blurb, listOf(20, 30, 45, 60)),
    Intervals(R.string.row_fmt_intervals, R.string.row_fmt_intervals_blurb, listOf(30, 40)),
    StepRate(R.string.row_fmt_steprate, R.string.row_fmt_steprate_blurb, listOf(30, 40)),
    Technique(R.string.row_fmt_technique, R.string.row_fmt_technique_blurb, listOf(20, 30, 40)),
}

object RowPlans {
    private const val WARM_S = 300
    private const val COOL_S = 300

    fun generate(format: RowFormat, minutes: Int): List<RowStep> {
        val total = minutes * 60
        return when (format) {
            RowFormat.Steady -> steady(total)
            RowFormat.Intervals -> intervals(total)
            RowFormat.StepRate -> stepRate(total)
            RowFormat.Technique -> technique(total)
        }
    }

    private fun warm(seconds: Int = WARM_S) =
        RowStep(RowKind.WarmUp, seconds, 18, 20, 0.50, 0.65, cue = R.string.row_cue_warmup)

    private fun cool(seconds: Int) =
        RowStep(RowKind.CoolDown, seconds, 16, 18, 0.40, 0.60, cue = R.string.row_cue_cooldown)

    /** Le temps qui reste après les paliers est donné au retour au calme : la séance dure exactement le temps demandé. */
    private fun List<RowStep>.withCool(total: Int): List<RowStep> =
        this + cool((total - sumOf { it.seconds }).coerceAtLeast(COOL_S))

    /** Endurance facile : cadence basse, FC 60–75 %, tu peux parler. Blocs de 10 min pour repérer la dérive de technique. */
    private fun steady(total: Int): List<RowStep> {
        val work = (total - WARM_S - COOL_S).coerceAtLeast(600)
        val blocks = ((work + 599) / 600).coerceAtLeast(1)
        val out = mutableListOf(warm())
        var left = work
        for (i in 1..blocks) {
            val len = if (i == blocks) left else 600
            out += RowStep(RowKind.Steady, len, 18, 22, 0.60, 0.75, i, blocks, R.string.row_cue_steady)
            left -= len
        }
        return out.withCool(total)
    }

    /** 4 × 4 min durs (cadence 24–28, FC 85–95 %) avec 3 min de récupération ; 2 à 4 répétitions selon la durée. */
    private fun intervals(total: Int): List<RowStep> {
        val warmS = 360
        val workS = 240
        val restS = 180
        val n = ((total - warmS - COOL_S + restS) / (workS + restS)).coerceIn(2, 4)
        val out = mutableListOf(
            RowStep(RowKind.WarmUp, 240, 18, 20, 0.50, 0.65, cue = R.string.row_cue_warmup),
            RowStep(RowKind.WarmUp, 120, 22, 24, 0.65, 0.80, cue = R.string.row_cue_pickup),
        )
        for (i in 1..n) {
            out += RowStep(RowKind.Work, workS, 24, 28, 0.85, 0.95, i, n, R.string.row_cue_hard)
            if (i < n) out += RowStep(RowKind.Rest, restS, 16, 20, 0.60, 0.70, cue = R.string.row_cue_rest)
        }
        return out.withCool(total)
    }

    /**
     * Blocs de 3 min dont la cadence monte de 2 coups/min à chaque palier (de 20 jusqu'à 30), puis redescend si la séance
     * est plus longue : garder la même longueur de coup. La FC cible suit la cadence.
     */
    private fun stepRate(total: Int): List<RowStep> {
        val blockS = 180
        val n = ((total - WARM_S - COOL_S) / blockS).coerceIn(3, 10)
        val out = mutableListOf(warm())
        for (i in 1..n) {
            val rate = if (i <= 6) 20 + 2 * (i - 1) else 30 - 2 * (i - 6)
            val lo = (0.60 + 0.05 * ((rate - 20) / 2)).coerceAtMost(0.85)
            out += RowStep(RowKind.Work, blockS, rate - 1, rate + 1, lo, lo + 0.10, i, n, R.string.row_cue_steprate)
        }
        return out.withCool(total)
    }

    /** Blocs de 3 min qui alternent cadence basse (force par coup) et cadence normale (rythme), toujours à effort modéré. */
    private fun technique(total: Int): List<RowStep> {
        val blockS = 180
        val n = ((total - WARM_S - COOL_S) / blockS).coerceAtLeast(2)
        val out = mutableListOf(warm())
        for (i in 1..n) {
            val low = i % 2 == 1
            out += if (low) RowStep(RowKind.Steady, blockS, 16, 18, 0.55, 0.70, i, n, R.string.row_cue_low_rate)
            else RowStep(RowKind.Steady, blockS, 20, 22, 0.55, 0.70, i, n, R.string.row_cue_normal_rate)
        }
        return out.withCool(total)
    }
}

/** Écart d'une mesure par rapport à sa cible. */
enum class Band { Unknown, Low, In, High }

/** Ce que l'écran et la voix ont besoin de savoir à un instant donné de la séance guidée. */
data class RowGuideState(
    val step: RowStep,
    val stepIndex: Int,
    val stepRemainingS: Int,
    val elapsedS: Int,
    val totalS: Int,
    val next: RowStep?,
    val finished: Boolean,
    val rateBand: Band,
    val hrBand: Band,
    val hrLoBpm: Int,
    val hrHiBpm: Int,
)

object RowGuide {
    /** [elapsedS] vient de l'enregistreur : il ne bouge pas en pause, donc le guide s'arrête aussi. */
    fun state(plan: List<RowStep>, elapsedS: Int, rate: Int?, hr: Int?, hrMax: Int): RowGuideState {
        val total = plan.sumOf { it.seconds }
        var acc = 0
        var idx = plan.lastIndex
        for ((i, st) in plan.withIndex()) {
            if (elapsedS < acc + st.seconds) { idx = i; break }
            acc += st.seconds
        }
        val finished = elapsedS >= total
        val step = plan[idx]
        val remaining = if (finished) 0 else acc + step.seconds - elapsedS

        fun band(v: Int?, lo: Int, hi: Int) = when {
            v == null || v <= 0 -> Band.Unknown
            v < lo -> Band.Low
            v > hi -> Band.High
            else -> Band.In
        }
        val hrLo = Math.round(step.hrLo * hrMax).toInt()
        val hrHi = Math.round(step.hrHi * hrMax).toInt()
        return RowGuideState(
            step = step, stepIndex = idx, stepRemainingS = remaining, elapsedS = elapsedS, totalS = total,
            next = plan.getOrNull(idx + 1), finished = finished,
            rateBand = band(rate, step.rateLo, step.rateHi), hrBand = band(hr, hrLo, hrHi),
            hrLoBpm = hrLo, hrHiBpm = hrHi,
        )
    }
}
