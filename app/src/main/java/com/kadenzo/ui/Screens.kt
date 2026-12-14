package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R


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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.safeDrawingPadding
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
import com.kadenzo.ble.Kind
import com.kadenzo.ble.LinkState
import java.util.Locale

@Composable
internal fun isLandscape() =
    androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

/** Page : marges réduites en paysage, et zones sûres (barres système, encoche de l'écran) respectées. */
@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) {
    val land = isLandscape()
    Column(
        Modifier.fillMaxSize().background(Bg)
            .androidx_safeDrawing()
            .padding(horizontal = if (land) 14.dp else 22.dp, vertical = if (land) 8.dp else 20.dp),
        verticalArrangement = Arrangement.spacedBy(if (land) 8.dp else 18.dp),
    ) { content() }
}

private fun Modifier.androidx_safeDrawing(): Modifier = this.then(Modifier.safeDrawingPadding())

/**
 * Contenu défilant : deux colonnes côte à côte en paysage (chacune défile), une seule colonne en portrait.
 * À utiliser dans une [Page] ; occupe tout l'espace restant.
 */
@Composable
internal fun ColumnScope.TwoPane(
    spacing: androidx.compose.ui.unit.Dp = 14.dp,
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit,
) {
    if (isLandscape()) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing)) { left() }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing)) { right() }
        }
    } else {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing)) {
            left(); right()
        }
    }
}

@Composable
internal fun BigButton(text: String, modifier: Modifier = Modifier, primary: Boolean = true, onClick: () -> Unit) {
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
fun ConnectScreen(vm: AppViewModel, onScan: () -> Unit, onHealth: () -> Unit) {
    val weightSource by vm.weightSource.collectAsState()
    val tModel by vm.ble.treadmillModel.collectAsState()
    var showAll by remember { mutableStateOf(false) }
    val heightCm by vm.heightCm.collectAsState()
    val heightNote by vm.heightNote.collectAsState()
    val report by vm.ble.inspectReport.collectAsState()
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
    val lbs by vm.weightInLbs.collectAsState()
    val kgPerLb = 0.45359237
    var heightText by remember(heightCm, lbs) {
        mutableStateOf(
            heightCm?.let { String.format(com.kadenzo.Lang.locale, "%.0f", if (lbs) it / 2.54 else it) } ?: "",
        )
    }
    var weightText by remember(weight, lbs) {
        mutableStateOf(
            // Valeur exacte, jusqu'à 2 décimales, sans zéros inutiles (93,85 kg ↔ 206,9 lb).
            fmtWeight(if (lbs) weight / kgPerLb else weight),
        )
    }

    Page {
        TwoPane(left = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(s(R.string.treadmill_walk), color = Muted, fontSize = 13.sp)
                    Text(s(R.string.connect_your_devices), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { vm.goHome() }) { Text("Retour", color = Accent) }
            }

            CardBox {
                DeviceRow(s(R.string.treadmill), listOfNotNull(tName ?: s(R.string.no_treadmill), tModel).joinToString(" · "), tState) { ble.disconnectTreadmill() }
                Spacer(Modifier.height(12.dp))
                DeviceRow(s(R.string.watch_hr), hName ?: s(R.string.no_watch), hState) { ble.disconnectHeartRate() }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Strava", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (!linked) s(R.string.not_linked) else if (vm.stravaAuto.collectAsState().value) s(R.string.automatic_upload_at_the_end) else s(R.string.linked_manual_send), color = Muted, fontSize = 13.sp)
                    }
                    if (!linked) TextButton(onClick = {
                        if (com.kadenzo.BuildConfig.STRAVA_CLIENT_ID.isBlank())
                            ble.error.value = s(R.string.strava_create_your_app_at)
                        else ctx.startActivity(vm.strava.authIntent())
                    }) { Text(s(R.string.link), color = StravaOrange) }
                    else StatusPill(s(R.string.linked), true)
                }
            }

        }, right = {
            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s(R.string.nearby_devices), color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onScan, enabled = !scanning) { Text(if (scanning) s(R.string.searching) else s(R.string.search), color = Accent) }
                }
                val relevant = found.filter { it.kind == Kind.Treadmill || it.kind == Kind.HeartRate }
                val shown = if (showAll) found else relevant
                val hidden = found.size - relevant.size
                if (relevant.isEmpty() && !showAll) Text(
                    if (found.isEmpty()) s(R.string.turn_on_the_treadmill_enable)
                    else s(R.string.no_treadmill_or_watch_recognized),
                    color = Muted, fontSize = 13.sp,
                )
                shown.forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("${f.reason} · ${f.rssi} dBm", color = Muted, fontSize = 12.sp)
                        }
                        // Pour un type reconnu on ne propose que le bon bouton ; sinon les deux (à toi de juger).
                        if (f.kind == Kind.Treadmill || f.kind == Kind.Other) TextButton(onClick = { ble.connectTreadmill(f.address, f.name) }) { Text(s(R.string.treadmill), color = Accent) }
                        if (f.kind == Kind.HeartRate || f.kind == Kind.Other) TextButton(onClick = { ble.connectHeartRate(f.address, f.name) }) { Text(s(R.string.hr_2), color = Heart) }
                        if (f.kind == Kind.Machine) TextButton(onClick = { ble.openBike(f.address); vm.openBikeScreen() }) { Text(s(R.string.bike_3), color = Accent) }
                        if (f.kind == Kind.Machine || f.kind == Kind.Other) TextButton(onClick = { ble.inspect(f.address) }) { Text(s(R.string.inspect), color = Muted) }
                    }
                }
                if (hidden > 0 || showAll) TextButton(onClick = { showAll = !showAll }) {
                    Text(if (showAll) s(R.string.hide_other_devices) else s(R.string.show_the_other_devices, hidden), color = Muted)
                }
                error?.let { Text(it, color = Heart, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }

            report?.let { text ->
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s(R.string.device_report), color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { ble.closeInspector() }) { Text(s(R.string.close), color = Accent) }
                    }
                    Text(
                        text, color = Ink, fontSize = 11.sp, lineHeight = 15.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            TextButton(onClick = { vm.openProfile() }) {
                Text(s(R.string.weight_height_age_ftp_see), color = Muted)
            }
        })

        if (isLandscape()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { vm.startSession(useDemo = true) }, modifier = Modifier.weight(1f)) {
                    Text(s(R.string.simulated_data), color = Muted)
                }
                BigButton(s(R.string.start_walking), Modifier.weight(2f)) { vm.startSession(useDemo = false) }
            }
        } else {
            TextButton(onClick = { vm.startSession(useDemo = true) }, modifier = Modifier.fillMaxWidth()) {
                Text(s(R.string.try_with_simulated_data), color = Muted)
            }
            BigButton(s(R.string.start_walking), Modifier.fillMaxWidth()) { vm.startSession(useDemo = false) }
        }
    }
}

@Composable
internal fun DeviceRow(label: String, name: String, state: LinkState, onDisconnect: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(name, color = Muted, fontSize = 13.sp)
        }
        when (state) {
            LinkState.Connected -> { StatusPill(s(R.string.connected), true); TextButton(onClick = onDisconnect) { Text("✕", color = Muted) } }
            LinkState.Connecting -> { Spinner(); Spacer(Modifier.padding(4.dp)); StatusPill(s(R.string.connecting), false) }
            LinkState.Off -> StatusPill(s(R.string.not_connected), false)
        }
    }
}

// ───────────────────────── 2. Séance ─────────────────────────

@Composable
fun SessionScreen(vm: AppViewModel) {
    val live by vm.recorder.live.collectAsState()
    if (live.rowing) { RowSessionScreen(vm); return }
    val tState by vm.ble.treadmillState.collectAsState()
    val hState by vm.ble.hrState.collectAsState()
    val demo by vm.demo.collectAsState()
    val target by vm.ble.targetSpeed.collectAsState()
    val belt by vm.ble.beltSpeed.collectAsState()
    val starting by vm.beltStarting.collectAsState()
    // Vitesse affichée = vitesse réelle de la bande (elle suit aussi la télécommande du tapis, et la pause).
    val shownSpeed = if (demo) live.speedKmh else belt

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s(R.string.walk_treadmill), color = Muted, fontSize = 13.sp)
                Text(if (live.paused) s(R.string.paused) else s(R.string.workout_in_progress), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            StatusPill(s(R.string.treadmill), demo || tState == LinkState.Connected)
            Spacer(Modifier.padding(3.dp))
            StatusPill(s(R.string.watch), demo || hState == LinkState.Connected)
        }

        TwoPane(left = {
        CardBox(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("DISTANCE", color = Muted, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatKm(live.distanceM), color = Ink, fontSize = if (isLandscape()) 76.sp else 60.sp, fontWeight = FontWeight.Bold)
                    Text(" km", color = Muted, fontSize = 22.sp, modifier = Modifier.padding(bottom = 10.dp))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric(s(R.string.duration_2), formatDuration(live.elapsedS), modifier = Modifier.weight(1f))
            Metric(s(R.string.speed), formatSpeed(shownSpeed), "km/h", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric(s(R.string.heart_rate), live.hr?.toString() ?: "—", "bpm", Modifier.weight(1f))
            Metric(s(R.string.calories_burned), live.kcal.toString(), "kcal", Modifier.weight(1f))
        }

        }, right = {
        // Vitesse du tapis juste sous les chiffres : visible sans défiler.
        if (!demo && tState == LinkState.Connected) {
            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("−", Modifier.weight(1f), primary = false) { vm.ble.changeTargetSpeed(-0.5) }
                    Text(
                        "${formatSpeed(target)} km/h", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(2f),
                    )
                    BigButton("+", Modifier.weight(1f), primary = false) { vm.ble.changeTargetSpeed(0.5) }
                }
            }
        }

        CardBox {
            Text(s(R.string.heart_rate_zone), color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            HrZoneBar(live.hr, vm.hrMax())
            Spacer(Modifier.height(14.dp))
            Text(s(R.string.heart_rate), color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            HrChart(live.hrHistory)
        }
        })

        // Boutons toujours visibles, hors de la zone défilante. « Pause » arrête aussi le tapis.
        val action = vm.runAction(live, tState, belt, starting)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton(
                when (action) {
                    AppViewModel.RunAction.Pause -> s(R.string.pause)
                    AppViewModel.RunAction.Resume -> s(R.string.resume)
                    AppViewModel.RunAction.Start -> s(R.string.start)
                    AppViewModel.RunAction.Starting -> s(R.string.starting)
                },
                Modifier.weight(1f), primary = action != AppViewModel.RunAction.Pause,
            ) { vm.toggleRun() }
            BigButton(s(R.string.finish), Modifier.weight(1f), primary = false) { vm.finishSession() }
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
            Text(s(R.string.workout_complete), color = Muted, fontSize = 13.sp)
            Text(s(R.string.well_done), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }

        TwoPane(left = {
        CardBox {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatKm(sum.distanceM), color = Ink, fontSize = 64.sp, fontWeight = FontWeight.Bold)
                Text(" km", color = Muted, fontSize = 20.sp, modifier = Modifier.padding(bottom = 10.dp))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat(s(R.string.duration_2), formatDuration(sum.durationS))
                Stat(s(R.string.avg_hr), sum.avgHr?.let { "$it bpm" } ?: "—")
                Stat("Calories", sum.kcal.toString())
            }
            if (sum.rowing) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat(s(R.string.avg_pace), com.kadenzo.session.formatPace(sum.avgPaceS))
                    Stat(s(R.string.stroke_rate), sum.avgCadence?.toString() ?: "—")
                    Stat(s(R.string.avg_power), sum.avgPower?.let { "$it W" } ?: "—")
                }
            }
            Spacer(Modifier.height(12.dp))
            HrChart(sum.points.mapNotNull { it.hr })
        }

        }, right = {
        CardBox {
            OutlinedTextField(
                value = title, onValueChange = { vm.title.value = it },
                label = { Text(s(R.string.activity_title)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            when (val u = upload) {
                UploadState.Idle -> Text(if (linked) s(R.string.not_sent_yet) else s(R.string.strava_is_not_linked_2), color = Muted, fontSize = 14.sp)
                UploadState.Sending -> Text(s(R.string.sending_to_strava), color = Muted, fontSize = 14.sp)
                is UploadState.Done -> Text(s(R.string.sent_to_strava), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                is UploadState.Failed -> Text(u.message, color = Heart, fontSize = 14.sp)
            }
        }

        })

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton(s(R.string.close), Modifier.weight(1f), primary = false) { vm.backToStart() }
            when (val u = upload) {
                is UploadState.Done -> BigButton(s(R.string.view_on_strava), Modifier.weight(2f)) {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)))
                }
                UploadState.Sending -> BigButton(s(R.string.sending), Modifier.weight(2f)) {}
                else -> BigButton(s(R.string.send_to_strava), Modifier.weight(2f)) {
                    if (linked) vm.sendToStrava()
                    else if (com.kadenzo.BuildConfig.STRAVA_CLIENT_ID.isBlank()) vm.upload.value = UploadState.Failed(s(R.string.strava_is_not_set_up))
                    else ctx.startActivity(vm.strava.authIntent())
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
