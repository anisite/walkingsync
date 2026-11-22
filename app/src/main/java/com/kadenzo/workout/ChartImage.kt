package com.kadenzo.workout

import com.kadenzo.s

import com.kadenzo.R


import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.roundToInt

/**
 * Image du graphique de la séance (paliers en barres, puissance en blanc, FC en rouge), à partager par la feuille
 * de partage d'Android (par exemple vers Strava pour l'ajouter à une activité).
 */
object ChartImage {
    private fun zone(f: Double) = when {
        f < 0.60 -> 0xFF38BDF8.toInt()
        f < 0.85 -> 0xFF4ADE80.toInt()
        f <= 1.0 -> 0xFFFACC15.toInt()
        else -> 0xFFFF6B5E.toInt()
    }

    fun render(s: RideSummary, hrMax: Int): Bitmap {
        val w = 1200
        val h = 700
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF0F0F11.toInt())

        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4F4F5.toInt(); textSize = 44f; isFakeBoldText = true }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9B9BA3.toInt(); textSize = 30f }

        c.drawText(s(R.string.interval_workout_min, s.plannedS / 60), 60f, 80f, text)
        val stats = buildString {
            append(s(R.string.avg_power_w_max_w, s.avgPower, s.maxPower))
            s.avgHr?.let { append(s(R.string.avg_hr_2, it)) }
            append(" · ${s.kj} kcal")
        }
        c.drawText(stats, 60f, 130f, muted)

        val left = 60f
        val right = w - 60f
        val top = 190f
        val bottom = h - 120f
        val total = s.steps.sumOf { it.seconds }.coerceAtLeast(1)
        val maxFraction = (s.steps.maxOfOrNull { it.fraction } ?: 1.0).coerceAtLeast(1.0) + 0.1
        val ch = bottom - top
        val cw = right - left

        // paliers en barres
        var x = left
        val bar = Paint(Paint.ANTI_ALIAS_FLAG)
        for (st in s.steps) {
            val bw = cw * st.seconds / total
            val bh = (ch * st.fraction / maxFraction).toFloat()
            bar.color = zone(st.fraction)
            bar.alpha = 200
            c.drawRoundRect(RectF(x + 2, bottom - bh, x + bw - 2, bottom), 8f, 8f, bar)
            x += bw
        }

        fun line(values: List<Float?>, color: Int) {
            val p = Path()
            var started = false
            values.forEachIndexed { i, v ->
                if (v == null) return@forEachIndexed
                val px = left + cw * (i + 1) / total
                val py = bottom - ch * v.coerceIn(0f, 1f)
                if (!started) { p.moveTo(px, py); started = true } else p.lineTo(px, py)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 4f; this.color = color; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
            }
            c.drawPath(p, paint)
        }
        // puissance (échelle : FTP × maxFraction) et FC (de 50 % à 100 % de la FC max)
        line(s.points.map { p -> p.powerW?.let { (it / (s.ftp * maxFraction)).toFloat() } }, Color.WHITE)
        line(s.points.map { p -> p.hr?.takeIf { it > 0 }?.let { ((it - 0.5f * hrMax) / (0.5f * hrMax)) } }, 0xFFFF6B5E.toInt())

        // légende
        val leg = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 28f }
        leg.color = Color.WHITE; c.drawText(s(R.string.power_2), left, h - 60f, leg)
        leg.color = 0xFFFF6B5E.toInt(); c.drawText(s(R.string.heart_rate_2), left + 260f, h - 60f, leg)
        muted.textSize = 26f
        c.drawText(s(R.string.estimated_ftp_w_bars_target, s.ftp), right - 520f, h - 60f, muted)
        return bmp
    }


    /**
     * Enregistre le graphique dans la galerie (Photos > Pictures/Kadenzo), pour pouvoir l'ajouter ensuite
     * à l'activité depuis l'app Strava (modifier l'activité → ajouter des photos). Renvoie l'adresse de l'image, ou null.
     */
    fun saveToGallery(context: Context, s: RideSummary, hrMax: Int): android.net.Uri? {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "seance-velo-${s.start.epochSecond}.png")
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Kadenzo")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { render(s, hrMax).compress(Bitmap.CompressFormat.PNG, 100, it) }
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null); null
        }
    }
    /** Enregistre l'image dans le cache de l'app et ouvre la feuille de partage d'Android. */
    fun share(context: Context, s: RideSummary, hrMax: Int) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "seance-velo.png")
        file.outputStream().use { render(s, hrMax).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, s(R.string.interval_workout_average_power_w, s.avgPower))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        // D'abord directement dans l'app Strava (un seul geste pour l'ajouter à l'activité), sinon la feuille de partage.
        try {
            context.startActivity(Intent(send).setPackage("com.strava").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            context.startActivity(Intent.createChooser(send, s(R.string.share_the_chart)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
