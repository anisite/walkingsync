package com.kadenzo.session

import com.kadenzo.ble.RowerSample
import com.kadenzo.ble.TreadmillSample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import kotlin.math.roundToInt

/** [cadence] (coups/min) et [powerW] ne sont remplis qu'au rameur. */
data class Point(
    val time: Instant, val elapsedS: Int, val distanceM: Double, val speedKmh: Double, val hr: Int?,
    val cadence: Int? = null, val powerW: Int? = null,
)

data class Live(
    val running: Boolean = false,
    val paused: Boolean = false,
    val elapsedS: Int = 0,
    val distanceM: Double = 0.0,
    val speedKmh: Double = 0.0,
    val hr: Int? = null,
    val kcal: Int = 0,
    val hrHistory: List<Int> = emptyList(),
    val rowing: Boolean = false,
    val strokeRate: Int? = null,
    val powerW: Int? = null,
    val paceS: Int? = null,   // secondes pour 500 m
    val strokes: Int = 0,
)

data class Summary(
    val start: Instant,
    val durationS: Int,
    val distanceM: Double,
    val avgHr: Int?,
    val maxHr: Int?,
    val kcal: Int,
    val points: List<Point>,
    val rowing: Boolean = false,
    val strokes: Int = 0,
) {
    /** Moyennes sur les moments où on rame vraiment (null si le rameur n'a rien fourni). */
    val avgCadence: Int? get() = points.mapNotNull { it.cadence }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    val avgPower: Int? get() = points.mapNotNull { it.powerW }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    /** Allure moyenne en secondes pour 500 m. */
    val avgPaceS: Int? get() = if (distanceM >= 1) (durationS * 500 / distanceM).roundToInt() else null
}

class SessionRecorder(private val weightKg: () -> Double) {
    val live = MutableStateFlow(Live())

    private val points = mutableListOf<Point>()
    private var start: Instant = Instant.now()
    private var lastCounter: Double? = null   // dernier compteur de distance du tapis vu (m)
    private var lastSample: TreadmillSample? = null
    private var hr: Int? = null
    private var distance = 0.0
    private var kcal = 0.0
    private var elapsed = 0

    // Rameur
    private var rowing = false
    private var rower: RowerSample? = null
    private var rowerAge = 0                   // secondes depuis la dernière trame
    private var lastStrokes: Int? = null
    private var lastEnergy: Int? = null
    private var strokes = 0

    fun start(rowing: Boolean = false) {
        points.clear(); lastCounter = null; lastSample = null
        distance = 0.0; kcal = 0.0; elapsed = 0
        this.rowing = rowing
        rower = null; rowerAge = 0; lastStrokes = null; lastEnergy = null; strokes = 0
        start = Instant.now()
        live.value = Live(running = true, rowing = rowing)
    }

    fun pause() = live.update { it.copy(paused = true) }
    fun resume() = live.update { it.copy(paused = false) }

    fun onTreadmill(s: TreadmillSample) { lastSample = s }
    fun onRower(s: RowerSample) { rower = s; rowerAge = 0 }
    fun onHeartRate(v: Int?) { hr = v }

    /** À appeler une fois par seconde. */
    fun tick() {
        val cur = live.value
        if (!cur.running) return
        if (rowing) { tickRowing(cur); return }
        if (cur.paused) {
            // En pause on ne compte rien, mais on suit le compteur du tapis (la bande ralentit encore un instant).
            lastSample?.distanceM?.let { lastCounter = it }
            return
        }
        val s = lastSample
        val speed = s?.speedKmh ?: 0.0

        val counter = s?.distanceM
        if (counter != null) {
            val last = lastCounter
            if (last != null) {
                // Le tapis remet son compteur à zéro quand la bande redémarre (reprise après une pause) :
                // on additionne les écarts successifs, et après une remise à zéro on repart de la nouvelle valeur.
                val delta = counter - last
                distance += if (delta >= 0) delta else counter
            }
            lastCounter = counter
        } else {
            distance += speed / 3.6   // sans compteur : on intègre la vitesse
        }

        // Calories NETTES de la marche (sans le métabolisme de repos), équation ACSM sur terrain plat :
        // VO2 net (ml/kg/min) = 0,1 × vitesse (m/min). 1 litre d'O2 ≈ 5 kcal.
        // Estimation : l'équation vaut surtout pour 3 à 6 km/h.
        if (speed > 0) {
            val netVo2 = 0.1 * (speed * 1000 / 60)
            kcal += netVo2 * weightKg() / 1000.0 * 5.0 / 60.0
        }
        elapsed += 1
        points += Point(Instant.now(), elapsed, distance, speed, hr)

        live.value = cur.copy(
            elapsedS = elapsed,
            distanceM = distance,
            speedKmh = speed,
            hr = hr,
            kcal = kcal.toInt(),
            hrHistory = hr?.let { (cur.hrHistory + it).takeLast(300) } ?: cur.hrHistory,
        )
    }

    private fun tickRowing(cur: Live) {
        val s = rower
        if (cur.paused) {
            // En pause on ne compte rien, mais on suit les compteurs du rameur.
            s?.distanceM?.let { lastCounter = it }
            s?.strokes?.let { lastStrokes = it }
            s?.kcal?.let { lastEnergy = it }
            return
        }
        // Sans nouvelle trame depuis quelques secondes, ou à 0 coup/min, on considère qu'on ne rame plus.
        val moving = s != null && rowerAge < ROWER_STALE_S && s.strokeRate != 0.0
        rowerAge++
        val rate = if (moving) s?.strokeRate?.roundToInt() else 0
        val power = s?.powerW?.let { if (moving) it.coerceAtLeast(0) else 0 }
        val pace = s?.paceS?.takeIf { moving && it > 0 }
        val speed = pace?.let { 1800.0 / it } ?: 0.0   // 500 m en [pace] secondes, en km/h

        val counter = s?.distanceM
        if (counter != null) {
            distance += gained(lastCounter, counter)
            lastCounter = counter
        } else {
            distance += speed / 3.6
        }
        s?.strokes?.let { strokes += gained(lastStrokes?.toDouble(), it.toDouble()).toInt(); lastStrokes = it }

        // Calories NETTES : avec la puissance, formule Concept2 sans la part au repos (3,44 kcal/h par watt).
        // Sans puissance, on reprend le compteur du rameur.
        val energy = s?.kcal
        if (power != null) kcal += power * 3.44 / 3600.0
        else if (energy != null) kcal += gained(lastEnergy?.toDouble(), energy.toDouble())
        energy?.let { lastEnergy = it }

        elapsed += 1
        points += Point(Instant.now(), elapsed, distance, speed, hr, rate, power)
        live.value = cur.copy(
            elapsedS = elapsed, distanceM = distance, speedKmh = speed, hr = hr, kcal = kcal.toInt(),
            hrHistory = hr?.let { (cur.hrHistory + it).takeLast(300) } ?: cur.hrHistory,
            strokeRate = rate, powerW = power, paceS = pace, strokes = strokes,
        )
    }

    /** Ce qu'un compteur de la machine a gagné depuis la dernière lecture (il peut repartir de zéro). */
    private fun gained(last: Double?, now: Double) = when {
        last == null -> 0.0
        now >= last -> now - last
        else -> now
    }

    /** État actuel de la séance (sans l'arrêter) : sert à la sauvegarde en cours de séance. */
    fun snapshot(): Summary {
        val hrs = points.mapNotNull { it.hr }
        return Summary(
            start = start,
            durationS = elapsed,
            distanceM = distance,
            avgHr = hrs.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            maxHr = hrs.maxOrNull(),
            kcal = kcal.toInt(),
            points = points.toList(),
            rowing = rowing,
            strokes = strokes,
        )
    }

    fun finish(): Summary {
        val summary = snapshot()
        live.value = Live()
        return summary
    }

    private companion object {
        const val ROWER_STALE_S = 5
    }
}
