package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R


import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun CardBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Card)
            .padding(18.dp),
    ) { content() }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    androidx.compose.foundation.layout.Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** Petit cercle qui tourne : indique qu'une connexion est en cours. */
@Composable
fun Spinner(modifier: Modifier = Modifier) {
    androidx.compose.material3.CircularProgressIndicator(
        modifier = modifier.size(18.dp),
        strokeWidth = 2.dp,
        color = Accent,
        trackColor = Card2,
    )
}

@Composable
fun StatusPill(text: String, on: Boolean) {
    Row(
        Modifier.clip(CircleShape).background(if (on) AccentDim else Card2).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Dot(if (on) Accent else Muted)
        Text(text, color = if (on) Accent else Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Metric(label: String, value: String, unit: String? = null, modifier: Modifier = Modifier, valueColor: Color = Ink) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Card).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, color = Muted, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(value, color = valueColor, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
            if (unit != null) Text(unit, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

@Composable
fun HrChart(values: List<Int>, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(64.dp)) {
        if (values.size < 2) return@Canvas
        val lo = (values.min() - 5).toFloat()
        val hi = (values.max() + 5).toFloat().coerceAtLeast(lo + 10f)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height * (1f - (v - lo) / (hi - lo))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Heart, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    }
}

fun formatDuration(s: Int): String {
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) String.format(com.kadenzo.Lang.locale, "%d:%02d:%02d", h, m, sec) else String.format(com.kadenzo.Lang.locale, "%02d:%02d", m, sec)
}

fun formatKm(m: Double): String = String.format(com.kadenzo.Lang.locale, "%.2f", m / 1000.0)
fun formatSpeed(k: Double): String = String.format(com.kadenzo.Lang.locale, "%.1f", k)

/** Barre de progression du téléchargement d'une voix (nom, Mo reçus, pourcentage). */
@Composable
fun VoiceDownloadBar(info: com.kadenzo.session.GoogleVoice.DownloadInfo?, modifier: Modifier = Modifier) {
    if (info == null) return
    val state = info.state
    val mb = { b: Long -> String.format(com.kadenzo.Lang.locale, "%.0f", b / 1_048_576.0) }
    Column(modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            when (state) {
                com.kadenzo.session.GoogleVoice.DownloadInfo.State.Running ->
                    s(R.string.downloading_voice_mb, info.voice, mb(info.bytes)) +
                        (info.total?.let { s(R.string.of_mb, mb(it)) } ?: "") +
                        (info.fraction?.let { " (${(it * 100).toInt()} %)" } ?: "")
                com.kadenzo.session.GoogleVoice.DownloadInfo.State.Done -> s(R.string.voice_ready, info.voice)
                com.kadenzo.session.GoogleVoice.DownloadInfo.State.Failed -> s(R.string.voice_download_failed_check_your, info.voice)
            },
            color = when (state) {
                com.kadenzo.session.GoogleVoice.DownloadInfo.State.Failed -> Heart
                com.kadenzo.session.GoogleVoice.DownloadInfo.State.Done -> Accent
                else -> Ink
            },
            fontSize = 13.sp,
        )
        if (state == com.kadenzo.session.GoogleVoice.DownloadInfo.State.Running) {
            val f = info.fraction
            if (f != null) androidx.compose.material3.LinearProgressIndicator(
                progress = { f }, modifier = Modifier.fillMaxWidth().height(6.dp), color = Accent, trackColor = Card2,
            ) else androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(6.dp), color = Accent, trackColor = Card2,
            )
        }
    }
}

/** Poids sans arrondi inutile : jusqu'à 2 décimales, zéros de fin retirés (206,90 → « 206,9 », 207,00 → « 207 »). */
fun fmtWeight(v: Double): String {
    val t = String.format(com.kadenzo.Lang.locale, "%.2f", v)
    val sep = if (com.kadenzo.Lang.en) '.' else ','
    return if (t.contains(sep)) t.trimEnd('0').trimEnd(sep) else t
}
