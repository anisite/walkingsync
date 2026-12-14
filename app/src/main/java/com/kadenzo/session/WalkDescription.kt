package com.kadenzo.session

import com.kadenzo.Lang
import com.kadenzo.R
import com.kadenzo.s

/** Allure au 500 m (« 2:35 »), ou « — » si inconnue. */
fun formatPace(s: Int?): String = if (s == null || s <= 0 || s >= 3600) "—" else "%d:%02d".format(s / 60, s % 60)

/** Description de l'activité Strava pour une séance de rameur. */
object RowDescription {
    fun of(sum: Summary): String = buildString {
        append(s(R.string.kadenzo_row_title, sum.durationS / 60))
        append(s(R.string.nresult_row_pace, formatPace(sum.avgPaceS)))
        sum.avgCadence?.let { append(s(R.string.row_stroke_rate, it)) }
        sum.avgPower?.let { append(s(R.string.row_power, it)) }
        sum.avgHr?.let { append(s(R.string.average_hr, it)) }
        sum.maxHr?.let { append(" (max $it)") }
        append(" · ${sum.kcal} kcal")
    }
}

/** Description de l'activité Strava pour une marche : même forme que celle du vélo (titre de l'app, résultat, FC, kcal). */
object WalkDescription {
    fun of(sum: Summary): String = buildString {
        append(s(R.string.kadenzo_walk_title, sum.durationS / 60))
        val kmh = if (sum.durationS > 0) sum.distanceM / sum.durationS * 3.6 else 0.0
        append(s(R.string.nresult_walk_speed, String.format(Lang.locale, "%.1f", kmh)))
        sum.avgHr?.let { append(s(R.string.average_hr, it)) }
        sum.maxHr?.let { append(" (max $it)") }
        append(" · ${sum.kcal} kcal")
    }
}
