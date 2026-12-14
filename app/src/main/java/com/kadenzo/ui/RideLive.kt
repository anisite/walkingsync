package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R

import com.kadenzo.stepName
import com.kadenzo.warningText

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadenzo.workout.RideState
import com.kadenzo.workout.Step

/** Phrase d'encouragement selon le moment de la séance (règles simples, pas d'IA). */
fun coachMessage(st: RideState): String {
    val rem = st.stepRemainingS
    val last = st.isWork && st.workDone == st.workTotal
    return when {
        st.starting -> s(R.string.get_ready_the_bike_takes)
        st.warning?.startsWith("FC élevée") == true -> s(R.string.your_heart_rate_is_high_2)
        st.isWork && rem <= 10 -> s(R.string.only_seconds_left_give_it, rem)
        last && rem > 60 -> s(R.string.last_interval_this_is_the)
        st.isWork && rem <= 60 -> s(R.string.last_minute_of_interval_hang, st.workDone, st.workTotal)
        st.isWork -> s(R.string.interval_stay_steady_breathe_from, st.workDone, st.workTotal)
        st.stepLabel.startsWith("Récup") -> s(R.string.recover_breathe_deeply_next_effort, rem, st.nextWatts?.let { " (à $it W)" } ?: "", st.nextWatts?.let { " (at $it W)" } ?: "")
        st.stepLabel.startsWith("Échauff") -> s(R.string.warm_up_raise_the_cadence)
        st.stepLabel.startsWith("Retour") -> s(R.string.cool_down_the_work_is)
        st.stepLabel.startsWith("Endurance") -> s(R.string.easy_pace_you_should_be)
        com.kadenzo.workout.RampTest.isRampStep(st.stepLabel) -> s(R.string.ramp_message, st.targetW)
        else -> s(R.string.keep_going)
    }
}

@Composable
private fun DemoBanner() {
    // Simple liseré orange : discret, mais on voit que ce sont des données fictives.
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(StravaOrange),
    )
}

/** Carte à marges réduites pour le mode paysage, où la hauteur est comptée. */
@Composable
private fun CompactCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).padding(horizontal = 14.dp, vertical = 10.dp)) { content() }
}

/** Métrique compacte pour le mode paysage. */
@Composable
private fun MetricCompact(label: String, value: String, unit: String?, modifier: Modifier = Modifier, valueColor: Color = Ink) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Card).padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(label, color = Muted, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, color = valueColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            if (unit != null) Text(unit, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun PowerContent(st: RideState, zone: Color, delta: Int?, onTarget: Boolean, compact: Boolean) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!compact) Text(s(R.string.target_power), color = Muted, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${st.targetW}", color = zone, fontSize = if (compact) 44.sp else 64.sp, fontWeight = FontWeight.Bold)
            Text(s(R.string.w_target), color = Muted, fontSize = if (compact) 14.sp else 20.sp, modifier = Modifier.padding(bottom = if (compact) 8.dp else 10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s(R.string.you_w, st.powerW ?: "—"), color = Ink, fontSize = if (compact) 16.sp else 20.sp)
            if (delta != null) Text(
                if (onTarget) s(R.string.right_on_target) else (if (delta > 0) "+$delta W" else "$delta W"),
                color = if (onTarget) Accent else Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ProfileContent(st: RideState, steps: List<Step>, trace: List<Int>, ftp: Int, chartHeight: Dp, hrTrace: List<Int>, hrMax: Int) {
    val remainingTotal = (st.totalS - st.elapsedS).coerceAtLeast(0)
    val pct = if (st.totalS == 0) 0 else st.elapsedS * 100 / st.totalS
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(s(R.string.your_workout), color = Muted, fontSize = 12.sp)
        Text(s(R.string.power), color = Ink, fontSize = 11.sp)
        Text(s(R.string.hr), color = Heart, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(s(R.string.left, formatDuration(remainingTotal), pct), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(6.dp))
    if (steps.isNotEmpty()) WorkoutProfile(steps, st.elapsedS, trace, ftp, chartHeight = chartHeight, hrTrace = hrTrace, hrMax = hrMax)
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // un point par intervalle de travail : fait, en cours, à venir
        for (i in 1..st.workTotal) {
            val done = i < st.workDone || (i == st.workDone && !st.isWork)
            val current = i == st.workDone && st.isWork
            Dot(if (done) Accent else if (current) Ink else Card2, if (current) 14.dp else 10.dp)
        }
        Spacer(Modifier.weight(1f))
        Text(
            st.nextLabel?.let { s(R.string.next_at_w, stepName(it), st.nextWatts) } ?: s(R.string.last_step),
            color = Muted, fontSize = 12.sp,
        )
    }
}

@Composable
fun BikeRideScreen(vm: AppViewModel) {
    val st by vm.rideState.collectAsState()
    val steps by vm.rideSteps.collectAsState()
    val trace by vm.rideTrace.collectAsState()
    val hrTrace by vm.rideHrTrace.collectAsState()
    val demo by vm.rideIsDemo.collectAsState()
    val ftp by vm.ftp.collectAsState()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val soundMode by vm.soundMode.collectAsState()

    // Écran toujours allumé pendant la séance (téléphone posé sur le guidon).
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Statistiques de la séance, calculées sur le tracé de puissance (une valeur par seconde).
    val avgPower = if (trace.isEmpty()) null else trace.average().toInt()
    val maxPower = trace.maxOrNull()
    val kj = (trace.sum() / 1000.0).toInt()
    val hrPct = st.hr?.let { it * 100 / vm.hrMax() }
    val delta = st.powerW?.let { it - st.targetW }
    val onTarget = delta != null && st.targetW > 0 && kotlin.math.abs(delta) <= (st.targetW * 0.05).coerceAtLeast(3.0)
    val zone = steps.firstOrNull { it.label == st.stepLabel }?.let { zoneColor(it.fraction) } ?: Accent
    val phase = when {
        st.starting -> s(R.string.get_ready)
        st.isWork -> "Effort"
        st.stepLabel.startsWith("Récup") -> s(R.string.rest)
        st.stepLabel.startsWith("Endurance") -> "Endurance"
        com.kadenzo.workout.RampTest.isRampStep(st.stepLabel) -> s(R.string.ramp_phase)
        else -> s(R.string.workout_in_progress)
    }

    if (landscape) {
        // ───── Paysage : tout tient sans défiler ─────
        Column(Modifier.fillMaxSize().background(Bg).safeDrawingPadding().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (demo) DemoBanner()
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Gauche : palier, puissance, cadence / FC, bouton d'arrêt toujours visible
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(phase, color = Muted, fontSize = 12.sp)
                            Text(stepName(st.stepLabel), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = { vm.toggleSound() }) { Text(soundMode.label, color = if (soundMode.beeps) Accent else Muted, fontSize = 12.sp) }
                        Text(formatDuration(st.stepRemainingS), color = zone, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    }
                    CompactCard { PowerContent(st, zone, delta, onTarget, compact = true) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricCompact(s(R.string.cadence_tgt, st.targetCadence), st.cadence?.toString() ?: "—", s(R.string.rpm), Modifier.weight(1f))
                        MetricCompact(hrPct?.let { s(R.string.hr_of_max, it) } ?: s(R.string.hr_2), st.hr?.toString() ?: "—", "bpm", Modifier.weight(1f), valueColor = Heart)
                    }
                    CompactCard { HrZoneBar(st.hr, vm.hrMax()) }
                }
                BigButton(s(R.string.stop_2), Modifier.fillMaxWidth().height(46.dp), primary = false) { vm.stopRide() }
            }
            // Droite : encouragement, profil de la séance, temps et distance
            Column(Modifier.weight(1.5f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactCard {
                    Text(coachMessage(st), color = if (st.warning != null) Heart else Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                CompactCard(Modifier.weight(1f)) {
                    ProfileContent(st, steps, trace, ftp, chartHeight = 90.dp, hrTrace = hrTrace, hrMax = vm.hrMax())
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCompact(s(R.string.time), formatDuration(st.elapsedS), null, Modifier.weight(1f))
                    MetricCompact("Distance", formatKm(st.distanceM), "km", Modifier.weight(1f))
                    MetricCompact(s(R.string.speed), st.speedKmh?.let { "%.1f".format(it) } ?: "—", "km/h", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCompact(s(R.string.avg_power), avgPower?.toString() ?: "—", "W", Modifier.weight(1f))
                    MetricCompact(s(R.string.max_power), maxPower?.toString() ?: "—", "W", Modifier.weight(1f))
                    MetricCompact("Calories", kj.toString(), "kcal", Modifier.weight(1f))
                }
            }
        }
        }
        return
    }

    // ───── Portrait ─────
    Page {
        if (demo) DemoBanner()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(phase, color = Muted, fontSize = 13.sp)
                Text(stepName(st.stepLabel), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = { vm.toggleSound() }) { Text(soundMode.label, color = if (soundMode.beeps) Accent else Muted, fontSize = 13.sp) }
            Text(formatDuration(st.stepRemainingS), color = zone, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardBox {
                Text(coachMessage(st), color = if (st.warning != null) Heart else Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
            CardBox(Modifier.fillMaxWidth()) { PowerContent(st, zone, delta, onTarget, compact = false) }
            CardBox { ProfileContent(st, steps, trace, ftp, chartHeight = 96.dp, hrTrace = hrTrace, hrMax = vm.hrMax()) }
            // Tuiles du bas : petites, 3 par ligne, pour tout voir sans défiler
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCompact(s(R.string.cadence_tgt, st.targetCadence), st.cadence?.toString() ?: "—", s(R.string.rpm), Modifier.weight(1f))
                MetricCompact(hrPct?.let { s(R.string.hr_3, it) } ?: s(R.string.hr_2), st.hr?.toString() ?: "—", "bpm", Modifier.weight(1f), valueColor = Heart)
                MetricCompact(s(R.string.time), formatDuration(st.elapsedS), null, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCompact("Distance", formatKm(st.distanceM), "km", Modifier.weight(1f))
                MetricCompact(s(R.string.avg_power), avgPower?.toString() ?: "—", "W", Modifier.weight(1f))
                MetricCompact("Calories", kj.toString(), "kcal", Modifier.weight(1f))
            }
            CompactCard { HrZoneBar(st.hr, vm.hrMax()) }
            st.warning?.let { Text(warningText(it), color = Heart, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }

        BigButton(s(R.string.stop_2), Modifier.fillMaxWidth(), primary = false) { vm.stopRide() }
    }
}
