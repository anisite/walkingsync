package com.walkingsync.session

import com.walkingsync.ble.TreadmillSample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant

data class Point(val time: Instant, val elapsedS: Int, val distanceM: Double, val speedKmh: Double, val hr: Int?)

data class Live(
    val running: Boolean = false,
    val paused: Boolean = false,
    val elapsedS: Int = 0,
    val distanceM: Double = 0.0,
    val speedKmh: Double = 0.0,
    val hr: Int? = null,
    val kcal: Int = 0,
    val hrHistory: List<Int> = emptyList(),
)

data class Summary(
    val start: Instant,
    val durationS: Int,
    val distanceM: Double,
    val avgHr: Int?,
    val maxHr: Int?,
    val kcal: Int,
    val points: List<Point>,
)

class SessionRecorder(private val weightKg: () -> Double) {
    val live = MutableStateFlow(Live())

    private val points = mutableListOf<Point>()
    private var start: Instant = Instant.now()
    private var baseline: Double? = null      // compteur de distance du tapis au démarrage
    private var lastSample: TreadmillSample? = null
    private var hr: Int? = null
    private var distance = 0.0
    private var kcal = 0.0
    private var elapsed = 0

    fun start() {
        points.clear(); baseline = null; lastSample = null
        distance = 0.0; kcal = 0.0; elapsed = 0
        start = Instant.now()
        live.value = Live(running = true)
    }

    fun pause() = live.update { it.copy(paused = true) }
    fun resume() = live.update { it.copy(paused = false) }

    fun onTreadmill(s: TreadmillSample) { lastSample = s }
    fun onHeartRate(v: Int?) { hr = v }

    /** À appeler une fois par seconde. */
    fun tick() {
        val cur = live.value
        if (!cur.running || cur.paused) return
        val s = lastSample
        val speed = s?.speedKmh ?: 0.0

        val counter = s?.distanceM
        if (counter != null) {
            val b = baseline ?: counter.also { baseline = it }
            distance = (counter - b).coerceAtLeast(0.0)
        } else {
            distance += speed / 3.6   // sans compteur : on intègre la vitesse
        }

        // Estimation ACSM de la marche : VO2 (ml/kg/min) = 0,1 × vitesse (m/min) + 3,5
        if (speed > 0) {
            val vo2 = 0.1 * (speed * 1000 / 60) + 3.5
            kcal += vo2 * weightKg() / 1000.0 * 5.0 / 60.0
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

    fun finish(): Summary {
        val hrs = points.mapNotNull { it.hr }
        val summary = Summary(
            start = start,
            durationS = elapsed,
            distanceM = distance,
            avgHr = hrs.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            maxHr = hrs.maxOrNull(),
            kcal = kcal.toInt(),
            points = points.toList(),
        )
        live.value = Live()
        return summary
    }
}
