package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R


import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class HrZone(val index: Int, val name: String, val color: Color)

/**
 * Zones de fréquence cardiaque en % de la FC max (5 zones, comme la plupart des montres).
 * Les noms sont des repères généraux : la vraie zone de « brûlage de graisse » varie d'une personne à l'autre.
 */
object HrZones {
    val all = listOf(
        HrZone(1, s(R.string.warm_up), Color(0xFF38BDF8)),
        HrZone(2, s(R.string.fat_burn), Color(0xFF4ADE80)),
        HrZone(3, s(R.string.aerobic), Color(0xFFFACC15)),
        HrZone(4, s(R.string.anaerobic), Color(0xFFFB923C)),
        HrZone(5, "Maximum", Color(0xFFFF6B5E)),
    )

    /** Zone d'une FC, ou null si elle est sous 50 % du max (repos). */
    fun of(hr: Int, hrMax: Int): HrZone? {
        val p = hr * 100.0 / hrMax
        return when {
            p < 50 -> null
            p < 60 -> all[0]
            p < 70 -> all[1]
            p < 80 -> all[2]
            p < 90 -> all[3]
            else -> all[4]
        }
    }
}

/** Barre des 5 zones avec un repère à la FC actuelle, et le nom de la zone en cours. */
@Composable
fun HrZoneBar(hr: Int?, hrMax: Int, modifier: Modifier = Modifier) {
    val zone = hr?.let { HrZones.of(it, hrMax) }
    val pct = hr?.let { it * 100 / hrMax }
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                when {
                    hr == null -> s(R.string.heart_rate_zone_hr_unavailable)
                    zone == null -> s(R.string.rest_below_zone_1)
                    else -> "Zone ${zone.index} · ${zone.name}"
                },
                color = zone?.color ?: Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (pct != null) Text(s(R.string.of_max, pct), color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            val gap = 4.dp.toPx()
            val segW = (size.width - gap * 4) / 5
            HrZones.all.forEachIndexed { i, z ->
                val current = zone?.index == z.index
                drawRoundRect(
                    z.color.copy(alpha = if (current) 1f else 0.3f),
                    Offset(i * (segW + gap), if (current) 0f else size.height * 0.25f),
                    Size(segW, if (current) size.height else size.height * 0.5f),
                    CornerRadius(4.dp.toPx()),
                )
            }
            // repère de la FC : de 50 % à 100 % du max sur toute la largeur
            if (pct != null) {
                val x = (((pct - 50) / 50f).coerceIn(0f, 1f)) * size.width
                drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3.dp.toPx())
            }
        }
    }
}
