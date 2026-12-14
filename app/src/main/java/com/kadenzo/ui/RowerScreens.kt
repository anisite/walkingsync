package com.kadenzo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadenzo.R
import com.kadenzo.ble.Kind
import com.kadenzo.ble.LinkState
import com.kadenzo.s
import com.kadenzo.session.formatPace

// ───────────────────────── Préparation ─────────────────────────

@Composable
fun RowSetupScreen(vm: AppViewModel, onScan: () -> Unit) {
    val ble = vm.ble
    val found by ble.found.collectAsState()
    val scanning by ble.scanning.collectAsState()
    val rState by ble.rowerState.collectAsState()
    val rName by ble.rowerName.collectAsState()
    var showAll by remember { mutableStateOf(false) }

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(s(R.string.rower), color = Muted, fontSize = 13.sp)
                Text(s(R.string.connect_your_devices), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { vm.goHome() }) { Text("Retour", color = Accent) }
        }

        TwoPane(left = {
            CardBox {
                DeviceRow(s(R.string.rower), rName ?: s(R.string.no_rower), rState) { ble.disconnectRower() }
            }
            RowResistanceCard(vm, enabled = rState == LinkState.Connected)
            WatchAndStravaCard(vm)
        }, right = {
            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s(R.string.nearby_devices), color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onScan, enabled = !scanning) { Text(if (scanning) s(R.string.searching) else s(R.string.search), color = Accent) }
                }
                // Un rameur au nom inconnu s'annonce comme un « tapis » (même service Bluetooth) : on le propose aussi.
                val relevant = found.filter { it.kind != Kind.Other }.sortedBy { if (it.kind == Kind.Rower) 0 else 1 }
                val shown = if (showAll) found else relevant
                val hidden = found.size - relevant.size
                if (relevant.isEmpty() && !showAll) Text(
                    if (found.isEmpty()) s(R.string.turn_on_the_rower) else s(R.string.no_rower_or_watch_recognized),
                    color = Muted, fontSize = 13.sp,
                )
                shown.forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("${f.rssi} dBm", color = Muted, fontSize = 12.sp)
                        }
                        if (f.kind != Kind.HeartRate) TextButton(onClick = { ble.connectRower(f.address, f.name) }) { Text(s(R.string.rower), color = Accent) }
                        if (f.kind == Kind.HeartRate || f.kind == Kind.Other) TextButton(onClick = { ble.connectHeartRate(f.address, f.name) }) { Text(s(R.string.hr_2), color = Heart) }
                    }
                }
                if (hidden > 0 || showAll) TextButton(onClick = { showAll = !showAll }) {
                    Text(if (showAll) s(R.string.hide_other_devices) else s(R.string.show_the_other_devices, hidden), color = Muted)
                }
            }
        })

        if (isLandscape()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { vm.startSession(useDemo = true) }, modifier = Modifier.weight(1f)) {
                    Text(s(R.string.simulated_data), color = Muted)
                }
                BigButton(s(R.string.start_rowing), Modifier.weight(2f)) { vm.startSession(useDemo = false) }
            }
        } else {
            TextButton(onClick = { vm.startSession(useDemo = true) }, modifier = Modifier.fillMaxWidth()) {
                Text(s(R.string.try_with_simulated_data), color = Muted)
            }
            BigButton(s(R.string.start_rowing), Modifier.fillMaxWidth()) { vm.startSession(useDemo = false) }
        }
    }
}

/** Réglage de la force du rameur depuis l'app. Toujours visible ; [enabled] faux tant que le rameur n'est pas connecté. */
@Composable
private fun RowResistanceCard(vm: AppViewModel, enabled: Boolean) {
    val level by vm.ble.rowerLevel.collectAsState()
    val range by vm.ble.rowerRange.collectAsState()
    StepperCard(
        value = level?.toString() ?: "—",
        caption = if (enabled) s(R.string.rower_level, range.first, range.last) else s(R.string.rower_connect_for_level),
        enabled = enabled,
    ) { vm.ble.changeRowerResistance(it) }
}

// ───────────────────────── Séance ─────────────────────────

@Composable
fun RowSessionScreen(vm: AppViewModel) {
    val live by vm.recorder.live.collectAsState()
    val rState by vm.ble.rowerState.collectAsState()
    val hState by vm.ble.hrState.collectAsState()
    val error by vm.ble.error.collectAsState()
    val demo by vm.demo.collectAsState()
    val connected = demo || rState == LinkState.Connected

    SessionLayout(
        sport = s(R.string.rower),
        status = if (live.paused) s(R.string.paused) else s(R.string.workout_in_progress),
        pills = {
            StatusPill(s(R.string.rower), connected)
            StatusPill(s(R.string.watch), demo || hState == LinkState.Connected)
        },
        distance = Tile("DISTANCE", "${live.distanceM.toInt()}", "m"),
        tiles = listOf(
            Tile(s(R.string.duration_2), formatDuration(live.elapsedS)),
            Tile(s(R.string.pace_500), formatPace(live.paceS)),
            Tile(s(R.string.stroke_rate), live.strokeRate?.toString() ?: "—", s(R.string.strokes_per_min)),
            Tile(s(R.string.power_label), live.powerW?.toString() ?: "—", "W"),
            Tile(s(R.string.heart_rate), live.hr?.toString() ?: "—", "bpm"),
            Tile(s(R.string.calories_burned), live.kcal.toString(), "kcal"),
        ),
        control = { RowResistanceCard(vm, enabled = connected) },
        hr = live.hr, hrMax = vm.hrMax(), hrHistory = live.hrHistory,
        message = if (demo) null else error ?: if (connected) null else s(R.string.rower_not_connected),
    ) {
        BigButton(
            if (live.paused) s(R.string.resume) else s(R.string.pause),
            Modifier.weight(1f), primary = live.paused,
        ) { vm.toggleRun() }
        BigButton(s(R.string.finish), Modifier.weight(1f), primary = false) { vm.finishSession() }
    }
}
