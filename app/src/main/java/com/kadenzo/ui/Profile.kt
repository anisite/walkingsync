package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R


import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** Page Profil : corps (poids, taille), forme (âge, FTP) et compte Strava. */
@Composable
fun ProfileScreen(vm: AppViewModel, onHealth: () -> Unit) {
    val weightSource by vm.weightSource.collectAsState()
    val heightCm by vm.heightCm.collectAsState()
    val heightNote by vm.heightNote.collectAsState()
    val weight by vm.weightKg.collectAsState()
    val lbs by vm.weightInLbs.collectAsState()
    val ftp by vm.ftp.collectAsState()
    val age by vm.age.collectAsState()
    val birth by vm.birthDate.collectAsState()
    val voiceLabel by vm.voiceLabel.collectAsState()
    val energy by vm.energy.collectAsState()
    val voiceOptions by vm.voiceOptions.collectAsState()
    val voiceKey by vm.voiceKey.collectAsState()
    val downloadInfo by vm.downloadInfo.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.prepareVoice() }
    val linked by vm.stravaLinked.collectAsState()
    val stravaAuto by vm.stravaAuto.collectAsState()
    val ctx = LocalContext.current
    val kgPerLb = 0.45359237

    val hrMaxMeasured by vm.hrMaxMeasured.collectAsState()
    var hrMaxText by remember(hrMaxMeasured) { mutableStateOf(hrMaxMeasured?.toString() ?: "") }

    var heightText by remember(heightCm, lbs) {
        mutableStateOf(heightCm?.let { String.format(com.kadenzo.Lang.locale, "%.0f", if (lbs) it / 2.54 else it) } ?: "")
    }
    var weightText by remember(weight, lbs) {
        mutableStateOf(
            // Valeur exacte, jusqu'à 2 décimales, sans zéros inutiles (93,85 kg ↔ 206,9 lb).
            fmtWeight(if (lbs) weight / kgPerLb else weight),
        )
    }

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Kadenzo", color = Muted, fontSize = 13.sp)
                Text(s(R.string.profile), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { vm.goHome() }) { Text("Retour", color = Accent) }
        }

        TwoPane(left = {

            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s(R.string.body), color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.setWeightUnit(false) }) {
                        Text("kg", color = if (!lbs) Accent else Muted, fontWeight = if (!lbs) FontWeight.Bold else FontWeight.Normal)
                    }
                    TextButton(onClick = { vm.setWeightUnit(true) }) {
                        Text("lb", color = if (lbs) Accent else Muted, fontWeight = if (lbs) FontWeight.Bold else FontWeight.Normal)
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { t ->
                        weightText = t
                        t.replace(',', '.').toDoubleOrNull()
                            ?.let { if (lbs) it * kgPerLb else it }
                            ?.takeIf { it in 30.0..300.0 }
                            ?.let { vm.setWeight(it) }
                    },
                    label = { Text(if (lbs) s(R.string.weight_lb) else s(R.string.weight_kg)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { t ->
                        heightText = t
                        t.replace(',', '.').toDoubleOrNull()
                            ?.let { if (lbs) it * 2.54 else it }       // en mode lb, la taille se saisit en pouces
                            ?.takeIf { it in 100.0..250.0 }
                            ?.let { vm.setHeight(it) }
                    },
                    label = { Text(if (lbs) s(R.string.height_inches) else s(R.string.height_cm)) },
                    supportingText = heightCm?.let { cm ->
                        {
                            val totalIn = cm / 2.54
                            Text(
                                if (lbs) s(R.string.ft_in, totalIn.toInt() / 12, Math.round(totalIn % 12).toInt().let { if (it == 12) 0 else it })
                                else String.format(com.kadenzo.Lang.locale, "%.0f cm", cm),
                            )
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                weightSource?.let { Text(it, color = Accent, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                heightNote?.let {
                    Text(it, color = if ((it.startsWith("Taille enregistrée") || it.startsWith("Height saved"))) Accent else Heart, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                TextButton(onClick = onHealth) { Text(s(R.string.sync_with_google_health), color = Accent) }
                Text(
                    s(R.string.weight_is_used_to_estimate),
                    color = Muted, fontSize = 12.sp,
                )
            }

            CardBox {
                Text(s(R.string.fitness), color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s(R.string.age, age), color = Ink, fontSize = 16.sp)
                        Text(
                            birth?.let { s(R.string.born_on, it) } ?: s(R.string.birth_date_not_set),
                            color = Muted, fontSize = 12.sp,
                        )
                    }
                    TextButton(onClick = {
                        val d = birth ?: java.time.LocalDate.now().minusYears(age.toLong())
                        android.app.DatePickerDialog(
                            ctx,
                            { _, y, m, day -> vm.setBirthDate(java.time.LocalDate.of(y, m + 1, day)) },
                            d.year, d.monthValue - 1, d.dayOfMonth,
                        ).also { it.datePicker.maxDate = System.currentTimeMillis() }.show()
                    }) { Text(if (birth == null) s(R.string.enter) else s(R.string.edit), color = Accent) }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = hrMaxText,
                    onValueChange = { t ->
                        val digits = t.filter { it.isDigit() }.take(3)
                        hrMaxText = digits
                        if (digits.isEmpty()) vm.setHrMaxMeasured(null)
                        else digits.toIntOrNull()?.takeIf { it in com.kadenzo.workout.HrMax.valid }?.let { vm.setHrMaxMeasured(it) }
                    },
                    label = { Text(s(R.string.hr_max_measured_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    s(R.string.hr_max_info, vm.hrMax(), vm.hrMaxSource()),
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
                Text(s(R.string.hr_max_measured_hint), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("−5", Modifier.weight(1f), primary = false) { vm.setFtp(ftp - 5) }
                    Text("FTP $ftp W", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(2f))
                    BigButton("+5", Modifier.weight(1f), primary = false) { vm.setFtp(ftp + 5) }
                }
                Text(
                    s(R.string.estimated_ftp_not_measured_adjusted),
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }

        }, right = {
            CardBox {
                Text(s(R.string.coach_voice), color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Text(voiceLabel, color = Ink, fontSize = 14.sp)
                // Menu déroulant : toutes les voix (Google, embarquées, Android)
                var menuOpen by remember { mutableStateOf(false) }
                val currentLabel = voiceOptions.firstOrNull { it.key == voiceKey }?.label ?: s(R.string.choose_a_voice)
                androidx.compose.foundation.layout.Box {
                    TextButton(onClick = { menuOpen = true }) { Text("$currentLabel  ▾", color = Accent) }
                    androidx.compose.material3.DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        voiceOptions.forEach { o ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(o.label, color = if (o.key == voiceKey) Accent else Ink) },
                                onClick = { menuOpen = false; vm.selectVoice(o.key) },
                            )
                        }
                    }
                }
                VoiceDownloadBar(downloadInfo)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { vm.sampleVoice() }) { Text(s(R.string.listen), color = Accent) }
                    TextButton(onClick = { vm.nextVoice() }) { Text(s(R.string.next_voice), color = Accent) }
                }
                Text(s(R.string.coach_energy_speaking_speed_during), color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    com.kadenzo.session.SoundEnergy.entries.forEach { e ->
                        TextButton(onClick = { vm.setEnergy(e); vm.sampleVoice() }) {
                            Text(
                                e.label, color = if (e == energy) Accent else Muted,
                                fontWeight = if (e == energy) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Text(
                    s(R.string.voices_note),
                    color = Muted, fontSize = 12.sp,
                )
            }

            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(com.kadenzo.R.drawable.ic_strava),
                        contentDescription = "Logo Strava",
                        modifier = Modifier.size(34.dp).padding(end = 10.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text("Strava", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (!linked) s(R.string.not_linked)
                            else if (stravaAuto) s(R.string.linked_workouts_are_sent_when) else s(R.string.linked_manual_send),
                            color = Muted, fontSize = 13.sp,
                        )
                    }
                    if (!linked) TextButton(onClick = {
                        if (com.kadenzo.BuildConfig.STRAVA_CLIENT_ID.isBlank())
                            vm.ble.error.value = s(R.string.strava_set_strava_clientid_strava)
                        else ctx.startActivity(vm.strava.authIntent())
                    }) { Text(s(R.string.link), color = StravaOrange) }
                    else TextButton(onClick = { vm.strava.unlink(); vm.stravaLinked.value = false }) { Text(s(R.string.unlink), color = Muted) }
                }
                if (linked) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(s(R.string.strava_auto_label), color = Ink, fontSize = 14.sp)
                        Text(s(R.string.strava_auto_hint), color = Muted, fontSize = 12.sp)
                    }
                    androidx.compose.material3.Switch(checked = stravaAuto, onCheckedChange = { vm.setStravaAuto(it) })
                }
            }

            CardBox {
                Text(s(R.string.backup), color = Muted, fontSize = 12.sp)
                Text(
                    s(R.string.your_workouts_are_on_strava) +
                        s(R.string.the_strava_link_is_not),
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
        })
    }
}
