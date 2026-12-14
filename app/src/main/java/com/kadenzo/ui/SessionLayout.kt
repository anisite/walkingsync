package com.kadenzo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Une mesure affichée en tuile pendant la séance. */
class Tile(val label: String, val value: String, val unit: String? = null)

/**
 * Écran de séance qui tient toujours dans une page, sans défilement : les tuiles se partagent la hauteur disponible.
 * En portrait tout est empilé ; en paysage, les chiffres sont à gauche, les réglages et les boutons à droite.
 */
@Composable
fun SessionLayout(
    sport: String,
    status: String,
    pills: @Composable () -> Unit,
    distance: Tile,
    tiles: List<Tile>,
    control: (@Composable () -> Unit)?,
    hr: Int?,
    hrMax: Int,
    hrHistory: List<Int>,
    message: String?,
    /** Carte de guidage d'une séance structurée (cible, minuteur, écart) ; absente en séance libre. */
    guide: (@Composable () -> Unit)? = null,
    buttons: @Composable RowScope.() -> Unit,
) {
    val land = isLandscape()
    val gap = if (land) 6.dp else 10.dp

    val numbers: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(gap)) {
            FitTile(distance, Modifier.weight(1.4f).fillMaxWidth(), big = true)
            tiles.chunked(2).forEach { pair ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    pair.forEach { FitTile(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
    val heart: @Composable (Modifier) -> Unit = { m ->
        Column(
            m.clip(RoundedCornerShape(18.dp)).background(Card).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HrZoneBar(hr, hrMax)
            HrChart(hrHistory, Modifier.weight(1f))
        }
    }
    val footer: @Composable () -> Unit = {
        if (message != null) Text(message, color = Heart, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { buttons() }
    }

    Column(
        Modifier.fillMaxSize().background(Bg).safeDrawingPadding()
            .padding(horizontal = if (land) 12.dp else 16.dp, vertical = if (land) 6.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                if (!land) Text(sport, color = Muted, fontSize = 12.sp, maxLines = 1)
                Text(
                    if (land) "$sport · $status" else status,
                    color = Ink, fontSize = if (land) 15.sp else 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            }
            pills()
        }

        if (land) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                numbers(Modifier.weight(1.2f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    guide?.invoke()
                    control?.invoke()
                    heart(Modifier.weight(1f).fillMaxWidth())
                    footer()
                }
            }
        } else {
            guide?.invoke()
            numbers(Modifier.weight(1f).fillMaxWidth())
            control?.invoke()
            heart(Modifier.height(104.dp).fillMaxWidth())
            footer()
        }
    }
}

/** Tuile dont les chiffres grandissent avec la place disponible. */
@Composable
private fun FitTile(t: Tile, modifier: Modifier, big: Boolean = false) {
    BoxWithConstraints(
        modifier.clip(RoundedCornerShape(18.dp)).background(Card).padding(horizontal = 14.dp),
        contentAlignment = if (big) Alignment.Center else Alignment.CenterStart,
    ) {
        val size = (maxHeight.value * if (big) 0.52f else 0.42f).coerceIn(18f, if (big) 80f else 40f)
        Column(horizontalAlignment = if (big) Alignment.CenterHorizontally else Alignment.Start) {
            Text(t.label, color = Muted, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t.value, color = Ink, fontSize = size.sp, lineHeight = (size * 1.15f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (t.unit != null) Text(t.unit, color = Muted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(bottom = (size * 0.12f).dp))
            }
        }
    }
}

/** Réglage compact « − valeur + » (force du rameur, vitesse du tapis). [onChange] reçoit -1 ou +1. */
@Composable
fun StepperCard(value: String, caption: String, enabled: Boolean = true, onChange: (Int) -> Unit) {
    val fade = Modifier.alpha(if (enabled) 1f else 0.4f)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BigButton("−", Modifier.weight(1f).then(fade), primary = false) { if (enabled) onChange(-1) }
        Column(Modifier.weight(2f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = Ink, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(caption, color = Muted, fontSize = 11.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
        BigButton("+", Modifier.weight(1f).then(fade), primary = false) { if (enabled) onChange(1) }
    }
}
