package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R


import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadenzo.ble.LinkState
import com.kadenzo.workout.FtpAdapter
import com.kadenzo.workout.Formats
import com.kadenzo.workout.RampLevel
import com.kadenzo.workout.RampTest
import com.kadenzo.workout.SessionType

// ───────────────────────── Préparation ─────────────────────────

@Composable
fun BikeSetupScreen(vm: AppViewModel, onScan: () -> Unit) {
    val bike by vm.ble.bike.collectAsState()
    val bikeState = bike?.state?.collectAsState()?.value
    val ftp by vm.ftp.collectAsState()
    val age by vm.age.collectAsState()
    val minutes by vm.rideMinutes.collectAsState()
    val hrWatch by vm.ble.hrState.collectAsState()
    val type by vm.sessionType.collectAsState()
    val rec by vm.recommendation.collectAsState()
    val rampLevel by vm.rampLevel.collectAsState()
    val testedDay by vm.ftpTestedDay.collectAsState()
    val hrMaxMeasured by vm.hrMaxMeasured.collectAsState()
    val isRamp = type == SessionType.Ramp
    val steps = vm.plan()
    val ready = bike != null && bikeState == LinkState.Connected

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s(R.string.bike_3), color = Muted, fontSize = 13.sp)
                Text(s(R.string.interval_workout), color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { vm.closeRide() }) { Text("Retour", color = Accent) }
        }

        TwoPane(left = {
            WatchAndStravaCard(vm)
            if (!ready) {
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (bike != null) Spinner()
                        Text(
                            if (bike == null) s(R.string.connect_the_bike_first_turn)
                            else s(R.string.connecting_to_the_bike),
                            color = Muted, fontSize = 13.sp,
                        )
                    }
                }
                if (bike == null) PickBike(vm, onScan)
            } else {
                if (!isRamp) CardBox {
                    Text(s(R.string.duration), color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 35, 40, 45).forEach { m ->
                            BigButton("$m min", Modifier.weight(1f), primary = m == minutes) { vm.rideMinutes.value = m }
                        }
                    }
                }
                CardBox {
                    Text("FORMAT", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SessionType.entries.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { t ->
                                    BigButton(
                                        t.label + if (t == rec.type) " ★" else "", Modifier.weight(1f),
                                        primary = t == type,
                                    ) { vm.chooseType(t) }
                                }
                            }
                        }
                    }
                    if (rec.reason.isNotEmpty()) Text(
                        s(R.string.recommended_today, rec.reason),
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                CardBox {
                    Text(s(R.string.estimated_ftp), color = Muted, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigButton("−5", Modifier.weight(1f), primary = false) { vm.setFtp(ftp - 5) }
                        Text("$ftp W", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(2f))
                        BigButton("+5", Modifier.weight(1f), primary = false) { vm.setFtp(ftp + 5) }
                    }
                    Text(
                        s(R.string.cautious_starting_value_adjusted_after),
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }, right = {
            if (ready) {
                if (isRamp) CardBox {
                    Text(s(R.string.ramp_level_title), color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            RampLevel.Gentle to R.string.ramp_level_gentle,
                            RampLevel.Standard to R.string.ramp_level_standard,
                            RampLevel.Strong to R.string.ramp_level_strong,
                        ).forEach { (l, label) ->
                            BigButton(s(label), Modifier.weight(1f), primary = l == rampLevel) { vm.setRampLevel(l) }
                        }
                    }
                    Text(RampTest.describe(rampLevel), color = Ink, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                    Text(s(R.string.ramp_level_hint), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    Text(
                        testedDay?.let { d ->
                            val days = (java.time.LocalDate.now().toEpochDay() - d).toInt()
                            if (days <= 0) s(R.string.ramp_last_today) else s(R.string.ramp_last_days, days)
                        } ?: s(R.string.ramp_last_never),
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                } else CardBox {
                    Text(s(R.string.workout), color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(Formats.describe(steps, ftp), color = Ink, fontSize = 15.sp)
                    Text(type.blurb, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    Text(
                        s(R.string.total_duration_60_min, steps.sumOf { it.seconds } / 60),
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                }
                CardBox {
                    Text(s(R.string.safety), color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s(R.string.age_from_your_birth_date, age), color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.openProfile() }) { Text(s(R.string.profile), color = Accent) }
                    }
                    Text(
                        if (isRamp) s(R.string.ramp_warning)
                        else s(R.string.hr_max_safety, vm.hrMax(), (vm.hrMax() * 0.92).toInt(), vm.hrMaxSource()) +
                            s(R.string.power_is_reduced_to_50, (vm.hrMax() * 0.85).toInt()),
                        color = if (isRamp) Heart else Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                    if (isRamp) Text(
                        s(R.string.hr_max_info, vm.hrMax(), vm.hrMaxSource()),
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                    if (hrWatch != LinkState.Connected) Text(
                        s(R.string.the_watch_is_not_connected),
                        color = Heart, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        })
        if (isLandscape()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { vm.startRideDemo() }, modifier = Modifier.weight(1f)) { Text(s(R.string.simulated_data), color = Muted) }
                BigButton(s(R.string.start_workout), Modifier.weight(2f), primary = ready) { if (ready) vm.startRide() }
            }
        } else {
            TextButton(onClick = { vm.startRideDemo() }, modifier = Modifier.fillMaxWidth()) {
                Text(s(R.string.try_with_simulated_data), color = Muted)
            }
            BigButton(s(R.string.start_workout), Modifier.fillMaxWidth(), primary = ready) { if (ready) vm.startRide() }
        }
    }
}

/** Montre (FC) et Strava : visibles dès la préparation de la séance, pour les connecter / lier avant de partir. */
@Composable
internal fun WatchAndStravaCard(vm: AppViewModel) {
    val ble = vm.ble
    val hState by ble.hrState.collectAsState()
    val hName by ble.hrName.collectAsState()
    val linked by vm.stravaLinked.collectAsState()
    val error by ble.error.collectAsState()
    val ctx = LocalContext.current
    CardBox {
        DeviceRow(s(R.string.watch_hr), hName ?: s(R.string.no_watch), hState) { ble.disconnectHeartRate() }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Strava", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(if (linked) s(R.string.bike_send_after) else s(R.string.not_linked), color = Muted, fontSize = 13.sp)
            }
            if (!linked) TextButton(onClick = {
                if (com.kadenzo.BuildConfig.STRAVA_CLIENT_ID.isBlank())
                    ble.error.value = s(R.string.strava_create_your_app_at)
                else ctx.startActivity(vm.strava.authIntent())
            }) { Text(s(R.string.link), color = StravaOrange) }
            else StatusPill(s(R.string.linked), true)
        }
        error?.let { Text(it, color = Heart, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

// ───────────────────────── En cours ─────────────────────────


// ───────────────────────── Résumé ─────────────────────────

@Composable
fun BikeSummaryScreen(vm: AppViewModel) {
    val s by vm.rideSummary.collectAsState()
    val ftpAfter by vm.ftpAfter.collectAsState()
    val ftp by vm.ftp.collectAsState()
    val upload by vm.bikeUpload.collectAsState()
    val linked by vm.stravaLinked.collectAsState()
    val ctx = LocalContext.current
    val sum = s ?: return
    val isRamp = vm.isRampSummary()

    Page {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (sum.aborted) s(R.string.workout_stopped) else s(R.string.workout_complete), color = Muted, fontSize = 13.sp)
            Text(if (sum.aborted) s(R.string.see_you_next_time) else s(R.string.well_done), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        TwoPane(left = {
            CardBox {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat2(s(R.string.duration_2), formatDuration(sum.durationS))
                    Stat2(s(R.string.avg_power), "${sum.avgPower} W")
                    Stat2(s(R.string.max_power), "${sum.maxPower} W")
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat2(s(R.string.avg_hr), sum.avgHr?.let { "$it bpm" } ?: "—")
                    Stat2("Cadence", sum.avgCadence?.let { "$it tr/min" } ?: "—")
                    Stat2("Calories", "${sum.kj} kcal")
                }
                if (sum.safetyTriggered) Text(
                    s(R.string.the_hr_safety_kicked_in), color = Heart, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

        }, right = {
            if (isRamp) RampResultCard(vm) else CardBox {
                Text(s(R.string.how_was_it), color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                if (ftpAfter == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton(s(R.string.easy_2), Modifier.weight(1f), primary = false) { vm.rateRide(FtpAdapter.Rating.Easy) }
                        BigButton(s(R.string.good_2), Modifier.weight(1f), primary = false) { vm.rateRide(FtpAdapter.Rating.Good) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton(s(R.string.hard_2), Modifier.weight(1f), primary = false) { vm.rateRide(FtpAdapter.Rating.Hard) }
                        BigButton(s(R.string.too_hard_2), Modifier.weight(1f), primary = false) { vm.rateRide(FtpAdapter.Rating.TooHard) }
                    }
                    Text(s(R.string.your_answer_adjusts_your_estimated), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                } else {
                    Text(s(R.string.estimated_ftp_w_w, sum.ftp, ftp), color = Accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            CardBox {
                var savedMsg by remember { mutableStateOf<String?>(null) }
                BigButton(s(R.string.save_the_chart_to_photos), Modifier.fillMaxWidth(), primary = false) {
                    val uri = com.kadenzo.workout.ChartImage.saveToGallery(ctx, sum, vm.hrMax())
                    savedMsg = if (uri != null) s(R.string.image_saved_in_photos_kadenzo)
                    else s(R.string.could_not_save_the_image)
                }
                Text(
                    savedMsg ?: (s(R.string.strava_does_not_accept_photo) +
                        s(R.string.save_the_image_then_in)),
                    color = if (savedMsg != null) Accent else Muted, fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                )
                TextButton(onClick = { com.kadenzo.workout.ChartImage.share(ctx, sum, vm.hrMax()) }) {
                    Text(s(R.string.share_the_image_another_way), color = Muted)
                }
                when (val u = upload) {
                    UploadState.Idle -> Text(if (linked) s(R.string.not_sent_to_strava_yet) else s(R.string.strava_is_not_linked_2), color = Muted, fontSize = 14.sp)
                    UploadState.Sending -> Text(s(R.string.sending_to_strava), color = Muted, fontSize = 14.sp)
                    is UploadState.Done -> Text(s(R.string.sent_to_strava), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    is UploadState.Failed -> Text(u.message, color = Heart, fontSize = 14.sp)
                }
            }
        })
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton(s(R.string.close), Modifier.weight(1f), primary = false) { vm.closeRide() }
            when (val u = upload) {
                is UploadState.Done -> BigButton(s(R.string.view_on_strava), Modifier.weight(2f)) {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)))
                }
                UploadState.Sending -> BigButton(s(R.string.sending), Modifier.weight(2f)) {}
                else -> BigButton(s(R.string.send_to_strava), Modifier.weight(2f)) {
                    if (linked) vm.sendRideToStrava()
                    else vm.bikeUpload.value = UploadState.Failed(s(R.string.link_strava_from_the_connection))
                }
            }
        }
    }
}

/** Résultat du test de rampe : FTP calculé (75 % de la meilleure minute), à adopter ou non, et FC la plus haute atteinte. */
@Composable
private fun RampResultCard(vm: AppViewModel) {
    val result by vm.rampResult.collectAsState()
    val applied by vm.rampApplied.collectAsState()
    val hrApplied by vm.rampHrApplied.collectAsState()
    val ftp by vm.ftp.collectAsState()
    val r = result
    CardBox {
        Text(s(R.string.ramp_result_title), color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        if (r == null) {
            Text(s(R.string.ramp_result_none), color = Ink, fontSize = 14.sp)
        } else {
            Text(s(R.string.ramp_result_value, r.ftp), color = Accent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(s(R.string.ramp_result_detail, r.bestMinuteW), color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            if (applied) Text(s(R.string.ramp_applied, ftp), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            else BigButton(s(R.string.ramp_apply, r.ftp), Modifier.fillMaxWidth()) { vm.applyRampResult() }
            r.peakHr?.takeIf { it in com.kadenzo.workout.HrMax.valid }?.let { hr ->
                Text(s(R.string.ramp_hr_observed, hr), color = Ink, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
                if (hrApplied) Text(s(R.string.ramp_hr_used), color = Accent, fontSize = 13.sp)
                else TextButton(onClick = { vm.applyRampHrMax() }) { Text(s(R.string.ramp_use_hr), color = Accent) }
            }
        }
    }
}

@Composable
private fun Stat2(label: String, value: String) {
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(value, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}
