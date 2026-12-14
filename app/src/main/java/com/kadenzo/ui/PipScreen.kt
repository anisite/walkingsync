package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R

import com.kadenzo.stepName

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Fenêtre flottante (PiP) : l'essentiel de la séance en gros, lisible en tout petit. */
@Composable
fun PipScreen(vm: AppViewModel) {
    val screen by vm.screen.collectAsState()
    val ride by vm.rideState.collectAsState()
    val steps by vm.rideSteps.collectAsState()
    val live by vm.recorder.live.collectAsState()
    val belt by vm.ble.beltSpeed.collectAsState()
    val demo by vm.demo.collectAsState()

    Box(Modifier.fillMaxSize().background(Bg).padding(8.dp), contentAlignment = Alignment.Center) {
        when (screen) {
            Screen.BikeRide -> {
                val zone = steps.firstOrNull { it.label == ride.stepLabel }?.let { zoneColor(it.fraction) } ?: Accent
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stepName(ride.stepLabel), color = Muted, fontSize = 12.sp, maxLines = 1)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${ride.targetW}", color = zone, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                        Text(" W", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Text(s(R.string.you_w_hr, ride.powerW ?: "—", ride.hr ?: "—"), color = Ink, fontSize = 14.sp, maxLines = 1)
                    Text(formatDuration(ride.stepRemainingS), color = zone, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Screen.Session -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(if (live.rowing) com.kadenzo.session.formatPace(live.paceS) else formatKm(live.distanceM), color = Ink, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                    Text(if (live.rowing) " /500 m" else " km", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
                Text(
                    if (live.rowing) s(R.string.row_pip, live.distanceM.toInt(), live.strokeRate ?: "—", live.hr ?: "—")
                    else s(R.string.km_h_hr, formatSpeed(if (demo) live.speedKmh else belt), live.hr ?: "—"),
                    color = Ink, fontSize = 14.sp, maxLines = 1,
                )
                Text(
                    if (live.paused) s(R.string.paused) else formatDuration(live.elapsedS),
                    color = if (live.paused) Heart else Accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            else -> Text("Kadenzo", color = Ink, fontSize = 16.sp)
        }
    }
}
