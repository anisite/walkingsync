package com.kadenzo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.kadenzo.workout.Step

private val ZoneEasy = Color(0xFF38BDF8)     // récupération, échauffement
private val ZoneSteady = Color(0xFF4ADE80)   // allure soutenue
private val ZoneHard = Color(0xFFFACC15)     // intervalle dur
private val ZoneMax = Color(0xFFFF6B5E)      // au-dessus du FTP

fun zoneColor(fraction: Double): Color = when {
    fraction < 0.60 -> ZoneEasy
    fraction < 0.85 -> ZoneSteady
    fraction <= 1.0 -> ZoneHard
    else -> ZoneMax
}

/**
 * Profil de la séance : une barre par palier (largeur = durée, hauteur = puissance cible),
 * ce qui est fait en couleur vive, ce qui reste en couleur atténuée, un curseur sur le moment présent
 * et, par-dessus, la puissance réellement produite.
 */
@Composable
fun WorkoutProfile(
    steps: List<Step>, elapsedS: Int, trace: List<Int>, ftp: Int,
    modifier: Modifier = Modifier, chartHeight: androidx.compose.ui.unit.Dp = 130.dp,
    hrTrace: List<Int> = emptyList(), hrMax: Int = 180,
) {
    val total = steps.sumOf { it.seconds }.coerceAtLeast(1)
    val maxFraction = (steps.maxOfOrNull { it.fraction } ?: 1.0).coerceAtLeast(1.0) + 0.1

    Canvas(modifier.fillMaxWidth().height(chartHeight)) {
        val w = size.width
        val h = size.height
        val gap = 2.dp.toPx()
        var x0 = 0f
        for (s in steps) {
            val bw = w * s.seconds / total
            val bh = h * (s.fraction / maxFraction).toFloat()
            val start = steps.takeWhile { it !== s }.sumOf { it.seconds }
            val doneFraction = ((elapsedS - start).toFloat() / s.seconds).coerceIn(0f, 1f)
            val color = zoneColor(s.fraction)
            val top = h - bh
            // fond atténué (ce qui reste à faire)
            drawRoundRect(color.copy(alpha = 0.28f), Offset(x0 + gap / 2, top), Size((bw - gap).coerceAtLeast(1f), bh), CornerRadius(4.dp.toPx()))
            // partie déjà faite, en couleur vive
            if (doneFraction > 0f) {
                drawRoundRect(color, Offset(x0 + gap / 2, top), Size(((bw - gap) * doneFraction).coerceAtLeast(1f), bh), CornerRadius(4.dp.toPx()))
            }
            x0 += bw
        }

        // puissance réellement produite
        if (trace.size >= 2 && ftp > 0) {
            val path = Path()
            trace.forEachIndexed { i, p ->
                val x = w * (i + 1) / total
                val y = h - h * (p / (ftp * maxFraction)).toFloat().coerceIn(0f, 1f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Color.White, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }

        // fréquence cardiaque en rouge : de 50 % à 100 % de la FC max sur toute la hauteur
        if (hrTrace.size >= 2 && hrMax > 0) {
            val path = Path()
            var started = false
            hrTrace.forEachIndexed { i, hr ->
                if (hr <= 0) return@forEachIndexed
                val x = w * (i + 1) / total
                val y = h - h * ((hr - 0.5f * hrMax) / (0.5f * hrMax)).coerceIn(0f, 1f)
                if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
            }
            drawPath(path, Color(0xFFFF6B5E), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }

        // curseur « maintenant »
        val cx = w * elapsedS / total
        drawLine(Color.White, Offset(cx, 0f), Offset(cx, h), strokeWidth = 2.dp.toPx())
    }
}
