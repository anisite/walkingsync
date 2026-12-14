package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R


import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** [key] : valeur mémorisée dans les préférences. */
enum class Sport(val key: String) { Walk("walk"), Bike("bike"), Row("row") }

/** Accueil : choix du sport, accès au profil. */
@Composable
fun HomeScreen(vm: AppViewModel) {
    val sport by vm.sport.collectAsState()
    val ftp by vm.ftp.collectAsState()
    val weight by vm.weightKg.collectAsState()
    val lbs by vm.weightInLbs.collectAsState()
    val recoveries by vm.recoveries.collectAsState()
    val notice by vm.homeNotice.collectAsState()

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Kadenzo", color = Muted, fontSize = 13.sp)
                Text(s(R.string.which_sport_today), color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { vm.openProfile() }) { Text(s(R.string.profile), color = Accent) }
        }

        Spacer(Modifier.height(4.dp))

        notice?.let { Text(it, color = Muted, fontSize = 13.sp) }
        recoveries.forEach { r -> RecoveryCard(r, onOpen = { vm.acceptRecovery(r) }, onDiscard = { vm.discardRecovery(r) }) }

        val walkCard: @Composable (Modifier) -> Unit = { m ->
            SportCard(
                title = s(R.string.treadmill_walk),
                detail = s(R.string.treadmill_watch_calories_burned_strava),
                selected = sport == Sport.Walk, modifier = m,
            ) { vm.chooseSport(Sport.Walk) }
        }
        val bikeCard: @Composable (Modifier) -> Unit = { m ->
            SportCard(
                title = s(R.string.bike_intervals),
                detail = s(R.string.n30_to_45_min_workouts, ftp),
                selected = sport == Sport.Bike, modifier = m,
            ) { vm.chooseSport(Sport.Bike) }
        }
        val rowCard: @Composable (Modifier) -> Unit = { m ->
            SportCard(
                title = s(R.string.rower),
                detail = s(R.string.rower_watch_strava),
                selected = sport == Sport.Row, modifier = m,
            ) { vm.chooseSport(Sport.Row) }
        }
        if (isLandscape()) {
            // en paysage, les sports côte à côte
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                walkCard(Modifier.weight(1f))
                bikeCard(Modifier.weight(1f))
                rowCard(Modifier.weight(1f))
            }
        } else {
            walkCard(Modifier)
            bikeCard(Modifier)
            rowCard(Modifier)
            Spacer(Modifier.weight(1f))
        }

        Text(
            s(R.string.weight) + if (lbs) String.format(com.kadenzo.Lang.locale, "%.1f lb", weight / 0.45359237)
            else String.format(com.kadenzo.Lang.locale, "%.1f kg", weight),
            color = Muted, fontSize = 13.sp,
        )
        TextButton(onClick = { vm.openBikeScreen() }, modifier = Modifier.fillMaxWidth()) {
            Text(s(R.string.bike_debug), color = Muted)
        }
    }
}

@Composable
private fun SportCard(title: String, detail: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    CardBox(modifier.clickable(onClick = onClick)) {
        Text(title, color = if (selected) Accent else Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(detail, color = Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        if (selected) Text(s(R.string.last_choice), color = Accent, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Séance retrouvée après un arrêt inattendu de l'app : on propose d'ouvrir son résumé (envoi à Strava) ou de la supprimer. */
@Composable
private fun RecoveryCard(r: com.kadenzo.session.PendingSession.Recovered, onOpen: () -> Unit, onDiscard: () -> Unit) {
    var confirm by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val kind = when (r) {
        is com.kadenzo.session.PendingSession.Walk -> s(if (r.summary.rowing) R.string.rower else R.string.treadmill_walk)
        is com.kadenzo.session.PendingSession.Bike -> s(R.string.bike_2, r.type.label.lowercase())
    }
    val date = java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT)
        .withLocale(com.kadenzo.Lang.locale).format(r.start.atZone(java.time.ZoneId.systemDefault()))
    CardBox {
        Text(s(R.string.recovery_title), color = Heart, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(kind, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        Text("$date · ${formatDuration(r.durationS)} · ${formatKm(r.distanceM)} km", color = Muted, fontSize = 13.sp)
        Text(s(R.string.recovery_hint), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            BigButton(s(R.string.recovery_open), Modifier.weight(3f)) { onOpen() }
            BigButton(if (confirm) s(R.string.recovery_confirm) else s(R.string.recovery_discard), Modifier.weight(2f), primary = false) {
                if (confirm) onDiscard() else confirm = true
            }
        }
    }
}
