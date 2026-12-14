package com.kadenzo.workout

import com.kadenzo.s

import com.kadenzo.R


import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Une séance de vélo passée, gardée pour décider de la suivante. */
data class LogEntry(
    val epochDay: Long,
    val type: SessionType,
    /** Ressenti : 0 facile, 1 bien, 2 dur, 3 trop dur, -1 pas de réponse. */
    val rating: Int,
    val safety: Boolean,
    val aborted: Boolean,
) {
    /** Séance « mauvaise » : trop dure, sécurité FC déclenchée, ou arrêtée avant la fin. */
    val bad get() = rating == 3 || safety || aborted
}

data class Recommendation(val type: SessionType, val scale: Double, val reason: String)

/**
 * Choisit la séance du jour d'après l'historique. Règles (hypothèses raisonnables, pas des vérités établies) :
 *  - jamais deux séances dures de suite : la veille d'une séance dure, on fait de l'endurance facile ;
 *  - après une séance « mauvaise » (trop dure, sécurité FC, arrêtée), on allège ;
 *  - deux mauvaises séances de suite, ou une longue pause : la prochaine séance dure est allégée (décharge selon la réponse,
 *    pas selon le calendrier) ;
 *  - les formats durs tournent : longs, seuil, courts.
 */
object Coach {
    fun recommend(history: List<LogEntry>, today: LocalDate = LocalDate.now()): Recommendation {
        val last = history.lastOrNull()
            ?: return Recommendation(SessionType.Long, 1.0, s(R.string.first_workout_long_intervals_the))

        val days = today.toEpochDay() - last.epochDay
        // Un test de rampe compte comme une séance dure (lendemain facile) mais ne fait pas avancer la rotation des formats.
        val lastHard = history.lastOrNull { it.type.hard && it.type != SessionType.Ramp }?.type
        val nextHard = (lastHard ?: SessionType.Endurance).nextHard()
        val twoBad = history.size >= 2 && history.takeLast(2).all { it.bad }

        return when {
            last.bad && days <= 1 ->
                Recommendation(SessionType.Endurance, 1.0, s(R.string.your_last_workout_was_too))
            last.type.hard && days <= 1 ->
                Recommendation(SessionType.Endurance, 1.0, s(R.string.day_after_a_hard_workout))
            days >= 7 ->
                Recommendation(nextHard, 0.95, s(R.string.back_after_days_easing_back, days))
            twoBad ->
                Recommendation(nextHard, 0.95, s(R.string.two_hard_workouts_in_a))
            else ->
                Recommendation(nextHard, 1.0, s(R.string.hard_workout_of_the_day, nextHard.label.lowercase()))
        }
    }
}

/** Historique des séances de vélo, gardé dans les préférences (les 40 dernières). */
class SessionLog(private val prefs: SharedPreferences) {
    fun load(): List<LogEntry> = try {
        val arr = JSONArray(prefs.getString(KEY, "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LogEntry(
                o.getLong("d"), SessionType.entries.getOrElse(o.getInt("t")) { SessionType.Long },
                o.getInt("r"), o.getBoolean("s"), o.getBoolean("a"),
            )
        }
    } catch (_: Exception) { emptyList() }

    private fun save(list: List<LogEntry>) {
        val arr = JSONArray()
        list.takeLast(40).forEach {
            arr.put(JSONObject().put("d", it.epochDay).put("t", it.type.ordinal).put("r", it.rating).put("s", it.safety).put("a", it.aborted))
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    fun add(entry: LogEntry) = save(load() + entry)

    /** Met à jour le ressenti de la dernière séance enregistrée. */
    fun rateLast(rating: Int) {
        val list = load()
        if (list.isEmpty()) return
        save(list.dropLast(1) + list.last().copy(rating = rating))
    }

    private companion object { const val KEY = "ride_log_v1" }
}
