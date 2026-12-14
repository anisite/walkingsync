package com.kadenzo.workout

import com.kadenzo.s

import com.kadenzo.R


import com.kadenzo.ble.BikeDebug
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToInt

/** Un palier de la séance : [fraction] du FTP pendant [seconds] secondes. */
data class Step(
    val seconds: Int, val fraction: Double, val label: String, val isWork: Boolean = false,
    /** Cadence conseillée (tr/min) : sert au métronome. En mode ERG, les watts sont tenus par le vélo, la cadence reste ton choix. */
    val cadence: Int = 80,
)

object Planner {
    /**
     * Séance d'intervalles de [minutes] minutes : échauffement progressif (5 min), intervalles de 3 min (≤ 35 min)
     * ou 4 min, récupérations de 2 min, retour au calme (≥ 5 min) qui absorbe le temps restant.
     */
    fun generate(minutes: Int, workFraction: Double = 0.90): List<Step> {
        val total = minutes * 60
        val warmFractions = listOf(0.45, 0.50, 0.55, 0.60, 0.65)
        val workS = if (minutes <= 35) 180 else 240
        val restS = 120
        val n = ((total - 600 + restS) / (workS + restS)).coerceAtLeast(1)

        val steps = mutableListOf<Step>()
        warmFractions.forEachIndexed { i, f -> steps += Step(60, f, "Échauffement ${i + 1}/5", cadence = 70 + 2 * i) }
        for (i in 1..n) {
            steps += Step(workS, workFraction, "Intervalle $i/$n", isWork = true, cadence = 85)
            if (i < n) steps += Step(restS, 0.50, "Récupération", cadence = 70)
        }
        val used = steps.sumOf { it.seconds }
        steps += Step(max(300, total - used), 0.45, "Retour au calme", cadence = 65)
        return steps
    }

    fun describe(steps: List<Step>, ftp: Int): String {
        val work = steps.filter { it.isWork }
        val w = work.firstOrNull() ?: return ""
        return s(R.string.n5_min_warm_up_min, work.size, w.seconds / 60, (ftp * w.fraction).roundToInt()) +
            s(R.string.recovery_2_min_at_w, (ftp * 0.5).roundToInt(), steps.last().seconds / 60)
    }
}

data class BikePoint(
    val time: Instant,
    val elapsedS: Int,
    val distanceM: Double,
    val speedKmh: Double,
    val powerW: Int?,
    val cadence: Int?,
    val hr: Int?,
)

data class RideState(
    val starting: Boolean = true,
    val finished: Boolean = false,
    val aborted: Boolean = false,
    val elapsedS: Int = 0,
    val totalS: Int = 0,
    val stepLabel: String = s(R.string.getting_ready),
    val stepRemainingS: Int = 0,
    val nextLabel: String? = null,
    val nextWatts: Int? = null,
    val targetW: Int = 0,
    val powerW: Int? = null,
    val cadence: Int? = null,
    val hr: Int? = null,
    val speedKmh: Double? = null,
    val distanceM: Double = 0.0,
    val warning: String? = null,
    /** Palier de travail en cours (ou dernier terminé), et nombre total d'intervalles de travail. */
    val workDone: Int = 0,
    val workTotal: Int = 0,
    val isWork: Boolean = false,
    val targetCadence: Int = 80,
)

data class RideSummary(
    val start: Instant,
    val durationS: Int,
    val plannedS: Int,
    val distanceM: Double,
    val avgPower: Int,
    val maxPower: Int,
    val avgCadence: Int?,
    val avgHr: Int?,
    val maxHr: Int?,
    val kj: Int,
    val aborted: Boolean,
    val safetyTriggered: Boolean,
    val ftp: Int,
    val points: List<BikePoint>,
    /** Les paliers de la séance (pour découper en tours et dessiner le graphique). */
    val steps: List<Step> = emptyList(),
)

/**
 * Déroule la séance : impose la puissance cible au vélo (mode ERG), la change à chaque palier,
 * réduit la puissance si la fréquence cardiaque dépasse la limite, et enregistre une mesure par seconde.
 * À appeler une fois par seconde avec la FC de la montre (ou null).
 */
class RideEngine(
    private val bike: BikeDebug,
    val ftp: Int,
    val steps: List<Step>,
    private val hrMax: Int,
    /** Test de rampe : pas de réduction de puissance par la FC, et la séance s'arrête quand le pédalage s'effondre. */
    private val ramp: Boolean = false,
    private val onState: (RideState) -> Unit,
) {
    private val total = steps.sumOf { it.seconds }
    private var ticks = 0
    private var elapsed = 0
    private var lastSent = -1
    private var sinceSend = 0
    private var reduced = false
    private var rampStages = 0
    private val rampDetector = RampFailureDetector()
    private var dist = 0.0
    private val start: Instant = Instant.now()

    var safetyTriggered = false; private set
    var aborted = false; private set
    var finished = false; private set
    val points = mutableListOf<BikePoint>()

    private fun target(step: Step) = ((if (reduced) 0.5 else step.fraction) * ftp).roundToInt()

    fun tick(hr: Int?) {
        if (finished) return
        ticks++
        if (ticks == 1) { bike.requestControl(); onState(RideState(totalS = total)); return }
        if (ticks == 2) { bike.start(); return }

        elapsed++
        if (elapsed > total) { finish(false); return }

        // Palier courant
        var acc = 0
        var idx = 0
        for ((i, s) in steps.withIndex()) {
            if (elapsed - 1 < acc + s.seconds) { idx = i; break }
            acc += s.seconds
            idx = i
        }
        val step = steps[idx]
        val remaining = acc + step.seconds - (elapsed - 1)

        // Sécurité : FC trop haute → puissance réduite
        if (hr != null && !ramp) {
            if (!reduced && hr >= (hrMax * 0.92).roundToInt()) { reduced = true; safetyTriggered = true }
            else if (reduced && hr <= (hrMax * 0.85).roundToInt()) reduced = false
        }
        val targetW = target(step)
        if (targetW != lastSent || ++sinceSend >= 15) {
            bike.setPower(targetW); lastSent = targetW; sinceSend = 0
        }

        val live = bike.live.value
        val inRamp = ramp && RampTest.isRampStep(step.label)
        if (inRamp) rampStages = maxOf(rampStages, steps.take(idx + 1).count { RampTest.isRampStep(it.label) })
        val speed = live.speedKmh ?: 0.0
        dist += speed / 3.6
        points += BikePoint(Instant.now(), elapsed, dist, speed, live.powerW, live.cadenceRpm?.roundToInt(), hr)

        val next = steps.getOrNull(idx + 1)
        val warning = when {
            reduced -> "FC élevée : puissance réduite par sécurité"
            hr == null -> s(R.string.watch_hr_unavailable_no_monitoring)
            else -> null
        }
        onState(
            RideState(
                starting = false, elapsedS = elapsed, totalS = total, stepLabel = step.label, stepRemainingS = remaining,
                nextLabel = next?.label, nextWatts = next?.let { (it.fraction * ftp).roundToInt() },
                targetW = targetW, powerW = live.powerW, cadence = live.cadenceRpm?.roundToInt(), hr = hr,
                speedKmh = live.speedKmh, distanceM = dist, warning = warning,
                workDone = steps.take(idx + 1).count { it.isWork }, workTotal = steps.count { it.isWork }, isWork = step.isWork,
                targetCadence = step.cadence,
            ),
        )
        if (elapsed >= total) finish(false)
        else if (inRamp && rampDetector.update(targetW, live.powerW, live.cadenceRpm)) finish(false)
    }

    /** Arrêt (d'urgence ou fin de séance). */
    fun finish(byUser: Boolean) {
        if (finished) return
        finished = true
        // Une rampe se termine toujours en s'arrêtant : ce n'est un abandon que si on n'est jamais arrivé à la rampe.
        aborted = byUser && !(ramp && rampStages > 0)
        bike.stop()
        onState(RideState(starting = false, finished = true, aborted = byUser, elapsedS = elapsed, totalS = total, distanceM = dist))
    }

    fun summary(): RideSummary = buildRideSummary(
        start = start, durationS = elapsed, plannedS = total, distanceM = dist, points = points.toList(),
        aborted = aborted, safetyTriggered = safetyTriggered, ftp = ftp, steps = steps,
    )
}

/** Construit le résumé d'une séance à partir de ses mesures (aussi utilisé pour retrouver une séance interrompue). */
fun buildRideSummary(
    start: Instant, durationS: Int, plannedS: Int, distanceM: Double, points: List<BikePoint>,
    aborted: Boolean, safetyTriggered: Boolean, ftp: Int, steps: List<Step>,
): RideSummary {
    val p = points.mapNotNull { it.powerW }
    val c = points.mapNotNull { it.cadence }.filter { it > 0 }
    val h = points.mapNotNull { it.hr }
    return RideSummary(
        start = start, durationS = durationS, plannedS = plannedS, distanceM = distanceM,
        avgPower = if (p.isEmpty()) 0 else p.average().roundToInt(), maxPower = p.maxOrNull() ?: 0,
        avgCadence = c.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
        avgHr = h.takeIf { it.isNotEmpty() }?.average()?.roundToInt(), maxHr = h.maxOrNull(),
        kj = (p.sum() / 1000.0).roundToInt(), aborted = aborted, safetyTriggered = safetyTriggered,
        ftp = ftp, points = points, steps = steps,
    )
}

/** Ajuste le FTP estimé d'après le ressenti de l'utilisateur et le déroulement de la séance. */
object FtpAdapter {
    enum class Rating { Easy, Good, Hard, TooHard }

    fun next(current: Int, rating: Rating, s: RideSummary): Int {
        if (s.aborted && s.durationS < s.plannedS / 2) return (current * 0.97).roundToInt()   // arrêtée tôt : on baisse un peu
        val factor = when (rating) {
            Rating.Easy -> 1.05
            Rating.Good -> 1.02
            Rating.Hard -> 1.0
            Rating.TooHard -> 0.95
        }
        // Si la sécurité FC est intervenue, on ne monte jamais.
        val f = if (s.safetyTriggered && factor > 1.0) 1.0 else factor
        return (current * f).roundToInt()
    }
}

/** Petit graphique en caractères pour la description Strava : une barre par minute, selon la puissance cible. */
object Sparkline {
    private val blocks = "▁▂▃▄▅▆▇█"

    fun of(steps: List<Step>): String {
        if (steps.isEmpty()) return ""
        val sb = StringBuilder()
        for (s in steps) {
            val minutes = (s.seconds / 60).coerceAtLeast(1)
            // de 40 % à 100 % du FTP sur l'échelle des 8 niveaux
            val level = (((s.fraction - 0.4) / 0.6) * 7).toInt().coerceIn(0, 7)
            repeat(minutes) { sb.append(blocks[level]) }
        }
        return sb.toString()
    }

    /**
     * Description complète de l'activité Strava : aperçu des paliers, plan, résultats, détail de chaque intervalle,
     * et FTP estimé (avec le ressenti si l'utilisateur l'a donné).
     */
    fun description(s: RideSummary, ftpAfter: Int? = null, rating: String? = null): String {
        val work = s.steps.filter { it.isWork }
        val rest = s.steps.firstOrNull { !it.isWork && it.label.startsWith("Récup") }
        return buildString {
            append(s(R.string.kadenzo_min_interval_workout, s.plannedS / 60))
            if (s.aborted) append(s(R.string.stopped_at_min, s.durationS / 60))

            work.firstOrNull()?.let { w ->
                append(s(R.string.n_nplan_min_at_w, work.size, w.seconds / 60, (s.ftp * w.fraction).roundToInt()))
                rest?.let { append(s(R.string.recovery_min_at_w_2, it.seconds / 60, (s.ftp * it.fraction).roundToInt())) }
            }

            append(s(R.string.nresult_average_power_w_max, s.avgPower, s.maxPower))
            s.avgHr?.let { append(s(R.string.average_hr, it)) }
            s.maxHr?.let { append(" (max $it)") }
            s.avgCadence?.let { append(s(R.string.cadence_rpm, it)) }
            append(" · ${s.kj} kcal")

            // détail de chaque intervalle de travail
            var acc = 0
            var k = 0
            val lines = mutableListOf<String>()
            for (st in s.steps) {
                val a = acc
                acc += st.seconds
                if (!st.isWork) continue
                k++
                val pts = s.points.filter { it.elapsedS > a && it.elapsedS <= acc }
                if (pts.isEmpty()) continue
                val p = pts.mapNotNull { it.powerW }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
                val hr = pts.mapNotNull { it.hr }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
                lines += "$k. ${p ?: "—"} W" + (hr?.let { s(R.string.hr_4, it) } ?: "") +
                    s(R.string.target_w, (s.ftp * st.fraction).roundToInt())
            }
            if (lines.isNotEmpty()) append(s(R.string.n_nintervals_n)).append(lines.joinToString("\n"))

            append(s(R.string.n_nestimated_ftp))
            if (ftpAfter != null && ftpAfter != s.ftp) append("${s.ftp} → $ftpAfter W") else append("${s.ftp} W")
            rating?.let { append(s(R.string.felt, it)) }
            if (s.safetyTriggered) append(s(R.string.nthe_hr_safety_kicked_in))
        }
    }
}

/** TCX de sortie de vélo : un tour par palier de la séance, avec puissance (Watts), cadence, FC et distance. */
object BikeTcx {
    private fun trackpoints(sb: StringBuilder, pts: List<BikePoint>) {
        for (p in pts) {
            sb.append("<Trackpoint><Time>").append(p.time.truncatedTo(ChronoUnit.SECONDS)).append("</Time>")
            sb.append("<DistanceMeters>").append("%.1f".format(java.util.Locale.US, p.distanceM)).append("</DistanceMeters>")
            p.hr?.let { sb.append("<HeartRateBpm><Value>").append(it).append("</Value></HeartRateBpm>") }
            p.cadence?.let { sb.append("<Cadence>").append(it.coerceIn(0, 254)).append("</Cadence>") }
            p.powerW?.let {
                sb.append("<Extensions><ns3:TPX><ns3:Watts>").append(it.coerceAtLeast(0)).append("</ns3:Watts></ns3:TPX></Extensions>")
            }
            sb.append("</Trackpoint>")
        }
    }

    fun write(s: RideSummary): String {
        val startIso = s.start.truncatedTo(ChronoUnit.SECONDS).toString()
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<TrainingCenterDatabase xmlns="http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2" xmlns:ns3="http://www.garmin.com/xmlschemas/ActivityExtension/v2">""").append('\n')
        sb.append("<Activities><Activity Sport=\"Biking\"><Id>").append(startIso).append("</Id>")

        // Un tour par palier (échauffement, intervalle, récupération…) ; un seul tour si on ne connaît pas les paliers.
        var acc = 0
        val bounds = if (s.steps.isEmpty()) listOf(0 to s.durationS)
        else s.steps.map { st -> val a = acc; acc += st.seconds; a to minOf(acc, s.durationS) }
        for ((a, b) in bounds) {
            if (b <= a) continue
            val pts = s.points.filter { it.elapsedS > a && it.elapsedS <= b }
            if (pts.isEmpty()) continue
            val dist0 = s.points.lastOrNull { it.elapsedS <= a }?.distanceM ?: 0.0
            val hrs = pts.mapNotNull { it.hr }
            val kj = (pts.sumOf { it.powerW ?: 0 } / 1000.0).roundToInt()
            sb.append("<Lap StartTime=\"").append(s.start.plusSeconds(a.toLong()).truncatedTo(ChronoUnit.SECONDS)).append("\">")
            sb.append("<TotalTimeSeconds>").append(b - a).append("</TotalTimeSeconds>")
            sb.append("<DistanceMeters>").append("%.1f".format(java.util.Locale.US, pts.last().distanceM - dist0)).append("</DistanceMeters>")
            sb.append("<Calories>").append(kj).append("</Calories>")   // ≈ 1 kcal par kJ de travail mécanique
            if (hrs.isNotEmpty()) {
                sb.append("<AverageHeartRateBpm><Value>").append(hrs.average().roundToInt()).append("</Value></AverageHeartRateBpm>")
                sb.append("<MaximumHeartRateBpm><Value>").append(hrs.max()).append("</Value></MaximumHeartRateBpm>")
            }
            sb.append("<Intensity>Active</Intensity><TriggerMethod>Manual</TriggerMethod><Track>")
            trackpoints(sb, pts)
            sb.append("</Track></Lap>")
        }
        sb.append("</Activity></Activities></TrainingCenterDatabase>\n")
        return sb.toString()
    }
}
