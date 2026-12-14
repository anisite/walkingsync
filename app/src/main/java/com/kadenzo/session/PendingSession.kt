package com.kadenzo.session

import android.content.Context
import com.kadenzo.workout.BikePoint
import com.kadenzo.workout.RideSummary
import com.kadenzo.workout.SessionType
import com.kadenzo.workout.Step
import com.kadenzo.workout.buildRideSummary
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

/**
 * Sauvegarde d'une séance en cours dans un petit fichier (dossier privé de l'app, hors sauvegarde cloud) :
 * si l'app est tuée, le téléphone plante ou redémarre, la séance peut être retrouvée et envoyée à Strava.
 * Un fichier par séance : « walk-<début en ms>.json » ou « bike-<début en ms>.json ».
 */
object PendingSession {
    sealed interface Recovered {
        val id: String
        val start: Instant
        val durationS: Int
        val distanceM: Double
    }

    data class Walk(override val id: String, val summary: Summary) : Recovered {
        override val start get() = summary.start
        override val durationS get() = summary.durationS
        override val distanceM get() = summary.distanceM
    }

    data class Bike(override val id: String, val summary: RideSummary, val type: SessionType) : Recovered {
        override val start get() = summary.start
        override val durationS get() = summary.durationS
        override val distanceM get() = summary.distanceM
    }

    /** Séances de moins de 5 min : ignorées (ni sauvegardées, ni récupérées, ni envoyées à Strava). */
    const val MIN_DURATION_S = 300
    private const val MAX_AGE_MS = 14L * 24 * 3600 * 1000
    private const val MAX_FILES = 3

    fun idFor(kind: String, start: Instant) = "$kind-${start.toEpochMilli()}.json"

    // ───────────── JSON ─────────────

    private fun r1(v: Double) = Math.round(v * 10) / 10.0
    private fun r2(v: Double) = Math.round(v * 100) / 100.0

    fun walkToJson(s: Summary): String {
        val pts = JSONArray()
        s.points.forEach { p ->
            val a = JSONArray().put(p.time.toEpochMilli()).put(p.elapsedS).put(r1(p.distanceM)).put(r2(p.speedKmh)).put(p.hr ?: -1)
            if (s.rowing) a.put(p.cadence ?: -1).put(p.powerW ?: -1)
            pts.put(a)
        }
        return JSONObject().put("v", 1).put("kind", "walk")
            .put("start", s.start.toEpochMilli()).put("dur", s.durationS).put("dist", r1(s.distanceM)).put("kcal", s.kcal)
            .put("rowing", s.rowing).put("strokes", s.strokes)
            .put("pts", pts).toString()
    }

    fun bikeToJson(s: RideSummary, type: SessionType): String {
        val pts = JSONArray()
        s.points.forEach { p ->
            pts.put(
                JSONArray().put(p.time.toEpochMilli()).put(p.elapsedS).put(r1(p.distanceM)).put(r2(p.speedKmh))
                    .put(p.powerW ?: -1).put(p.cadence ?: -1).put(p.hr ?: -1),
            )
        }
        val steps = JSONArray()
        s.steps.forEach { st -> steps.put(JSONArray().put(st.seconds).put(st.fraction).put(st.label).put(if (st.isWork) 1 else 0).put(st.cadence)) }
        return JSONObject().put("v", 1).put("kind", "bike").put("type", type.name)
            .put("start", s.start.toEpochMilli()).put("dur", s.durationS).put("planned", s.plannedS).put("dist", r1(s.distanceM))
            .put("safety", s.safetyTriggered).put("ftp", s.ftp).put("steps", steps).put("pts", pts).toString()
    }

    /** Relit un fichier de séance ; null si le contenu est illisible. */
    fun parse(id: String, text: String): Recovered? = try {
        val o = JSONObject(text)
        val start = Instant.ofEpochMilli(o.getLong("start"))
        val pts = o.getJSONArray("pts")
        when (o.getString("kind")) {
            "walk" -> {
                val points = (0 until pts.length()).map { i ->
                    val a = pts.getJSONArray(i)
                    Point(
                        Instant.ofEpochMilli(a.getLong(0)), a.getInt(1), a.getDouble(2), a.getDouble(3), a.getInt(4).takeIf { it >= 0 },
                        a.optInt(5, -1).takeIf { it >= 0 }, a.optInt(6, -1).takeIf { it >= 0 },
                    )
                }
                val hrs = points.mapNotNull { it.hr }
                Walk(
                    id,
                    Summary(
                        start = start, durationS = o.getInt("dur"), distanceM = o.getDouble("dist"),
                        avgHr = hrs.takeIf { it.isNotEmpty() }?.average()?.toInt(), maxHr = hrs.maxOrNull(),
                        kcal = o.getInt("kcal"), points = points,
                        rowing = o.optBoolean("rowing"), strokes = o.optInt("strokes"),
                    ),
                )
            }
            "bike" -> {
                val points = (0 until pts.length()).map { i ->
                    val a = pts.getJSONArray(i)
                    BikePoint(
                        Instant.ofEpochMilli(a.getLong(0)), a.getInt(1), a.getDouble(2), a.getDouble(3),
                        a.getInt(4).takeIf { it >= 0 }, a.getInt(5).takeIf { it >= 0 }, a.getInt(6).takeIf { it >= 0 },
                    )
                }
                val sj = o.getJSONArray("steps")
                val steps = (0 until sj.length()).map { i ->
                    val a = sj.getJSONArray(i)
                    Step(a.getInt(0), a.getDouble(1), a.getString(2), a.getInt(3) == 1, a.getInt(4))
                }
                val type = SessionType.entries.firstOrNull { it.name == o.optString("type") } ?: SessionType.Long
                // Séance interrompue : comptée comme arrêtée avant la fin si elle n'a pas atteint sa durée prévue.
                val planned = o.getInt("planned")
                val sum = buildRideSummary(
                    start = start, durationS = o.getInt("dur"), plannedS = planned, distanceM = o.getDouble("dist"),
                    points = points, aborted = o.getInt("dur") < planned, safetyTriggered = o.getBoolean("safety"),
                    ftp = o.getInt("ftp"), steps = steps,
                )
                Bike(id, sum, type)
            }
            else -> null
        }
    } catch (_: Exception) { null }

    // ───────────── Fichiers ─────────────

    private fun dir(ctx: Context) = File(ctx.filesDir, "pending").apply { mkdirs() }

    /** Écriture atomique : fichier temporaire puis renommage, pour ne jamais laisser un fichier à moitié écrit. */
    @Synchronized
    fun save(ctx: Context, id: String, json: String) {
        try {
            val tmp = File(dir(ctx), "$id.tmp")
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(File(dir(ctx), id))) { File(dir(ctx), id).delete(); tmp.renameTo(File(dir(ctx), id)) }
        } catch (_: Exception) { }
    }

    @Synchronized
    fun delete(ctx: Context, id: String?) {
        if (id == null) return
        try { File(dir(ctx), id).delete(); File(dir(ctx), "$id.tmp").delete() } catch (_: Exception) { }
    }

    /** Séances à récupérer, la plus récente d'abord. Supprime les fichiers illisibles, trop courts ou trop vieux. */
    @Synchronized
    fun loadAll(ctx: Context): List<Recovered> {
        val now = System.currentTimeMillis()
        val out = mutableListOf<Recovered>()
        dir(ctx).listFiles()?.forEach { f ->
            if (f.name.endsWith(".tmp")) { f.delete(); return@forEach }
            val r = parse(f.name, runCatching { f.readText(Charsets.UTF_8) }.getOrDefault(""))
            if (r == null || r.durationS < MIN_DURATION_S || now - r.start.toEpochMilli() > MAX_AGE_MS) f.delete() else out += r
        }
        val sorted = out.sortedByDescending { it.start }
        sorted.drop(MAX_FILES).forEach { File(dir(ctx), it.id).delete() }
        return sorted.take(MAX_FILES)
    }
}
