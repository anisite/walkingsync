package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R


import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadenzo.ble.BikeDebug
import com.kadenzo.ble.Kind
import com.kadenzo.ble.LinkState

/** Écran de debug du vélo : connexion, mesures en direct, commandes de résistance / puissance, journal. */
@Composable
fun BikeScreen(vm: AppViewModel, onScan: () -> Unit) {
    val ble = vm.ble
    val bike by ble.bike.collectAsState()

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Debug", color = Muted, fontSize = 13.sp)
                Text(s(R.string.bike_3), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { vm.closeBikeScreen() }) { Text("Retour", color = Accent) }
        }
        val b = bike
        if (b == null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PickBike(vm, onScan)
            }
        } else BikePanel(b, onDisconnect = { ble.closeBike() })
    }
}

@Composable
internal fun PickBike(vm: AppViewModel, onScan: () -> Unit) {
    val ble = vm.ble
    val found by ble.found.collectAsState()
    val scanning by ble.scanning.collectAsState()
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s(R.string.nearby_devices), color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onScan, enabled = !scanning) { Text(if (scanning) s(R.string.searching) else s(R.string.search), color = Accent) }
        }
        Text(
            "Allume le vélo et donne un coup de pédale, puis recherche. Le vélo (ex. « RQ002 ») est en tête de liste.",
            color = Muted, fontSize = 13.sp,
        )
        // Appareils de sport d'abord, puis le reste ; ordre stable (pas de tri par signal, qui bouge sans arrêt).
        found.sortedBy { if (it.kind == Kind.Machine) 0 else 1 }.take(12).forEach { f ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("${f.reason} · ${f.rssi} dBm", color = Muted, fontSize = 12.sp)
                }
                if (f.kind == Kind.HeartRate) TextButton(onClick = { ble.connectHeartRate(f.address, f.name) }) { Text(s(R.string.hr_2), color = Heart) }
                else TextButton(onClick = { ble.openBike(f.address) }) { Text("Connecter", color = Accent) }
            }
        }
    }
}

@Composable
private fun ColumnScope.BikePanel(b: BikeDebug, onDisconnect: () -> Unit) {
    val state by b.state.collectAsState()
    val live by b.live.collectAsState()
    val caps by b.capabilities.collectAsState()
    val lines by b.journal.collectAsState()
    val resRange by b.resistanceRange.collectAsState()
    val powRange by b.powerRange.collectAsState()
    val clipboard = LocalClipboardManager.current
    var resistance by remember { mutableIntStateOf(5) }
    var power by remember { mutableIntStateOf(100) }

    TwoPane(left = {
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state == LinkState.Connecting) Spinner()
            Text(
                when (state) { LinkState.Connected -> s(R.string.connected); LinkState.Connecting -> s(R.string.connecting); LinkState.Off -> s(R.string.not_connected) },
                color = if (state == LinkState.Connected) Accent else Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDisconnect) { Text("Déconnecter", color = Muted) }
        }
    }

    // Mesures en direct
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Metric("Puissance", live.powerW?.toString() ?: "—", "W", Modifier.weight(1f), valueColor = Accent)
        Metric("Cadence", live.cadenceRpm?.let { "%.0f".format(it) } ?: "—", s(R.string.rpm), Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Metric(s(R.string.speed), live.speedKmh?.let { "%.1f".format(it) } ?: "—", "km/h", Modifier.weight(1f))
        Metric("Résistance", live.resistance?.toString() ?: "—", null, Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Metric(s(R.string.heart_rate), live.hr?.toString() ?: "—", "bpm", Modifier.weight(1f), valueColor = Heart)
        Metric("Paquets reçus", live.packets.toString(), null, Modifier.weight(1f))
    }
    if (live.raw.isNotEmpty()) Text("dernier paquet : ${live.raw}", color = Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)

    if (caps.isNotEmpty()) CardBox {
        Text("CAPACITÉS", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        Text(caps, color = Ink, fontSize = 13.sp)
        resRange?.let { Text("Résistance : ${it.first / 10.0} à ${it.second / 10.0}", color = Muted, fontSize = 12.sp) }
        powRange?.let { Text("Puissance : ${it.first} à ${it.second} W", color = Muted, fontSize = 12.sp) }
    }

    }, right = {
    // Commandes
    CardBox {
        Text("COMMANDES", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Contrôle", Modifier.weight(1f), primary = false) { b.requestControl() }
            BigButton(s(R.string.start), Modifier.weight(1f)) { b.start() }
            BigButton(s(R.string.stop), Modifier.weight(1f), primary = false) { b.stop() }
        }
        Spacer(Modifier.height(14.dp))
        Text("Résistance cible : $resistance", color = Ink, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("−", Modifier.weight(1f), primary = false) { resistance = (resistance - 1).coerceAtLeast(0) }
            BigButton("+", Modifier.weight(1f), primary = false) { resistance += 1 }
            BigButton("Envoyer", Modifier.weight(2f)) { b.setResistance(resistance) }
        }
        Spacer(Modifier.height(14.dp))
        Text("Puissance cible : $power W", color = Ink, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("−10", Modifier.weight(1f), primary = false) { power = (power - 10).coerceAtLeast(0) }
            BigButton("+10", Modifier.weight(1f), primary = false) { power += 10 }
            BigButton("Envoyer", Modifier.weight(2f)) { b.setPower(power) }
        }
        Text(
            "Ordre conseillé : Contrôle → Démarrer → Envoyer. Les réponses de la machine apparaissent dans le journal.",
            color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp),
        )
    }

    // Journal
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("JOURNAL", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { clipboard.setText(AnnotatedString(lines.joinToString("\n"))) }) { Text("Copier", color = Accent) }
        }
        Text(
            lines.takeLast(80).joinToString("\n"),
            color = Ink, fontSize = 10.sp, lineHeight = 14.sp, fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    })
}
