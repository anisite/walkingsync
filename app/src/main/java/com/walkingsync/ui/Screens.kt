package com.walkingsync.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.walkingsync.ble.Kind
import com.walkingsync.ble.LinkState
import java.util.Locale

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) { content() }
}

@Composable
private fun BigButton(text: String, modifier: Modifier = Modifier, primary: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) Accent else Card2,
            contentColor = if (primary) Bg else Ink,
        ),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

// ───────────────────────── 1. Connexion ─────────────────────────

@Composable
fun ConnectScreen(vm: AppViewModel, onScan: () -> Unit) {
    val ble = vm.ble
    val found by ble.found.collectAsState()
    val scanning by ble.scanning.collectAsState()
    val tState by ble.treadmillState.collectAsState()
    val hState by ble.hrState.collectAsState()
    val tName by ble.treadmillName.collectAsState()
    val hName by ble.hrName.collectAsState()
    val error by ble.error.collectAsState()
    val linked by vm.stravaLinked.collectAsState()
    val weight by vm.weightKg.collectAsState()
    val ctx = LocalContext.current
    var weightText by remember(weight) { mutableStateOf(String.format(Locale.FRANCE, "%.1f", weight)) }

    Page {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("WalkingSync", color = Muted, fontSize = 13.sp)
                Text("Connecte tes appareils", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }

            CardBox {
                DeviceRow("Tapis", tName ?: "Aucun tapis", tState) { ble.disconnectTreadmill() }
                Spacer(Modifier.height(12.dp))
                DeviceRow("Montre (FC)", hName ?: "Aucune montre", hState) { ble.disconnectHeartRate() }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Strava", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (linked) "Envoi automatique en fin de séance" else "Non lié", color = Muted, fontSize = 13.sp)
                    }
                    if (!linked) TextButton(onClick = { ctx.startActivity(vm.strava.authIntent()) }) { Text("Lier", color = StravaOrange) }
                    else StatusPill("Lié", true)
                }
            }

            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("APPAREILS À PROXIMITÉ", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onScan, enabled = !scanning) { Text(if (scanning) "Recherche…" else "Rechercher", color = Accent) }
                }
                if (found.isEmpty()) Text(
                    "Allume le tapis, active « Diffusion FC » sur la montre, puis lance la recherche.",
                    color = Muted, fontSize = 13.sp,
                )
                found.forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(
                                when (f.kind) { Kind.Treadmill -> "Tapis probable"; Kind.HeartRate -> "Montre probable"; Kind.Other -> "Autre" } + " · ${f.rssi} dBm",
                                color = Muted, fontSize = 12.sp,
                            )
                        }
                        TextButton(onClick = { ble.connectTreadmill(f.address, f.name) }) { Text("Tapis", color = Accent) }
                        TextButton(onClick = { ble.connectHeartRate(f.address, f.name) }) { Text("FC", color = Heart) }
                    }
                }
                error?.let { Text(it, color = Heart, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }

            CardBox {
                Text("PROFIL", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { t ->
                        weightText = t
                        t.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..300.0 }?.let(vm::setWeight)
                    },
                    label = { Text("Poids (kg)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Sert à estimer les calories. Garde le même poids que dans ton profil Strava.",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        BigButton("Démarrer la marche", Modifier.fillMaxWidth()) { vm.startSession(useDemo = false) }
        TextButton(onClick = { vm.startSession(useDemo = true) }, modifier = Modifier.fillMaxWidth()) {
            Text("Essayer avec des données simulées", color = Muted)
        }
    }
}

@Composable
private fun DeviceRow(label: String, name: String, state: LinkState, onDisconnect: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(name, color = Muted, fontSize = 13.sp)
        }
        when (state) {
            LinkState.Connected -> { StatusPill("Connecté", true); TextButton(onClick = onDisconnect) { Text("✕", color = Muted) } }
            LinkState.Connecting -> StatusPill("Connexion…", false)
            LinkState.Off -> StatusPill("Non connecté", false)
        }
    }
}

// ───────────────────────── 2. Séance ─────────────────────────

@Composable
fun SessionScreen(vm: AppViewModel) {
    val live by vm.recorder.live.collectAsState()
    val tState by vm.ble.treadmillState.collectAsState()
    val hState by vm.ble.hrState.collectAsState()
    val demo by vm.demo.collectAsState()

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Marche · tapis", color = Muted, fontSize = 13.sp)
                Text(if (live.paused) "En pause" else "Séance en cours", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            StatusPill("Tapis", demo || tState == LinkState.Connected)
            Spacer(Modifier.padding(3.dp))
            StatusPill("Montre", demo || hState == LinkState.Connected)
        }

        CardBox(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("DISTANCE", color = Muted, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatKm(live.distanceM), color = Ink, fontSize = 76.sp, fontWeight = FontWeight.Bold)
                    Text(" km", color = Muted, fontSize = 22.sp, modifier = Modifier.padding(bottom = 12.dp))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("Durée", formatDuration(live.elapsedS), modifier = Modifier.weight(1f))
            Metric("Vitesse", formatSpeed(live.speedKmh), "km/h", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("Fréquence cardiaque", live.hr?.toString() ?: "—", "bpm", Modifier.weight(1f))
            Metric("Calories (estim.)", live.kcal.toString(), "kcal", Modifier.weight(1f))
        }

        CardBox {
            Text("Fréquence cardiaque", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            HrChart(live.hrHistory)
        }

        Spacer(Modifier.weight(1f))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton(if (live.paused) "Reprendre" else "Pause", Modifier.weight(1f), primary = false) { vm.togglePause() }
            BigButton("Terminer", Modifier.weight(2f)) { vm.finishSession() }
        }
    }
}

// ───────────────────────── 3. Résumé ─────────────────────────

@Composable
fun SummaryScreen(vm: AppViewModel) {
    val s by vm.summary.collectAsState()
    val upload by vm.upload.collectAsState()
    val title by vm.title.collectAsState()
    val linked by vm.stravaLinked.collectAsState()
    val ctx = LocalContext.current
    val sum = s ?: return

    Page {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Séance terminée", color = Muted, fontSize = 13.sp)
            Text("Bien joué!", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }

        CardBox {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatKm(sum.distanceM), color = Ink, fontSize = 64.sp, fontWeight = FontWeight.Bold)
                Text(" km", color = Muted, fontSize = 20.sp, modifier = Modifier.padding(bottom = 10.dp))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Durée", formatDuration(sum.durationS))
                Stat("FC moy.", sum.avgHr?.let { "$it bpm" } ?: "—")
                Stat("Calories", sum.kcal.toString())
            }
            Spacer(Modifier.height(12.dp))
            HrChart(sum.points.mapNotNull { it.hr })
        }

        CardBox {
            OutlinedTextField(
                value = title, onValueChange = { vm.title.value = it },
                label = { Text("Titre de l'activité") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            when (val u = upload) {
                UploadState.Idle -> Text(if (linked) "Pas encore envoyé." else "Strava n'est pas lié.", color = Muted, fontSize = 14.sp)
                UploadState.Sending -> Text("Envoi à Strava…", color = Muted, fontSize = 14.sp)
                is UploadState.Done -> Text("Envoyé à Strava ✓", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                is UploadState.Failed -> Text(u.message, color = Heart, fontSize = 14.sp)
            }
        }

        Spacer(Modifier.weight(1f))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Fermer", Modifier.weight(1f), primary = false) { vm.backToStart() }
            when (val u = upload) {
                is UploadState.Done -> BigButton("Voir sur Strava", Modifier.weight(2f)) {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)))
                }
                UploadState.Sending -> BigButton("Envoi…", Modifier.weight(2f)) {}
                else -> BigButton("Envoyer à Strava", Modifier.weight(2f)) {
                    if (linked) vm.sendToStrava() else ctx.startActivity(vm.strava.authIntent())
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(value, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
}
