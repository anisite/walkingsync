package com.kadenzo.strava

import com.kadenzo.s

import com.kadenzo.R


import android.content.Context
import android.content.Intent
import android.net.Uri
import com.kadenzo.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Connexion à Strava (OAuth2) et envoi d'une activité TCX.
 * Usage personnel : l'identifiant et le secret de ton application Strava sont lus dans
 * local.properties (voir README). Les jetons sont gardés dans les préférences de l'app.
 */
class StravaClient(context: Context) {
    private val prefs = context.getSharedPreferences("strava", Context.MODE_PRIVATE)
    private val http = OkHttpClient()

    val linked: Boolean get() = prefs.getString("refresh", null) != null

    fun authIntent(): Intent {
        val uri = Uri.parse("https://www.strava.com/oauth/mobile/authorize").buildUpon()
            .appendQueryParameter("client_id", BuildConfig.STRAVA_CLIENT_ID)
            .appendQueryParameter("redirect_uri", REDIRECT)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("approval_prompt", "auto")
            .appendQueryParameter("scope", "activity:write,read")
            .build()
        return Intent(Intent.ACTION_VIEW, uri)
    }

    /** Appelé au retour de l'autorisation (kadenzo://walkingsync.app/callback?code=...). */
    suspend fun handleRedirect(uri: Uri): Boolean {
        val code = uri.getQueryParameter("code") ?: return false
        return withContext(Dispatchers.IO) {
            val body = FormBody.Builder()
                .add("client_id", BuildConfig.STRAVA_CLIENT_ID)
                .add("client_secret", BuildConfig.STRAVA_CLIENT_SECRET)
                .add("code", code)
                .add("grant_type", "authorization_code")
                .build()
            tokenRequest(body)
        }
    }

    private fun tokenRequest(body: FormBody): Boolean {
        val req = Request.Builder().url("https://www.strava.com/oauth/token").post(body).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return false
            val j = JSONObject(r.body!!.string())
            prefs.edit()
                .putString("access", j.getString("access_token"))
                .putString("refresh", j.getString("refresh_token"))
                .putLong("expires", j.getLong("expires_at"))
                .apply()
            return true
        }
    }

    private fun accessToken(): String? {
        val expires = prefs.getLong("expires", 0)
        if (System.currentTimeMillis() / 1000 > expires - 60) {
            val refresh = prefs.getString("refresh", null) ?: return null
            val body = FormBody.Builder()
                .add("client_id", BuildConfig.STRAVA_CLIENT_ID)
                .add("client_secret", BuildConfig.STRAVA_CLIENT_SECRET)
                .add("grant_type", "refresh_token")
                .add("refresh_token", refresh)
                .build()
            if (!tokenRequest(body)) return null
        }
        return prefs.getString("access", null)
    }

    fun unlink() = prefs.edit().clear().apply()

    /** Envoie le TCX. Renvoie l'adresse de l'activité, ou lève une exception avec la raison. */
    suspend fun upload(tcx: String, name: String, sportType: String = "Walk", description: String? = null): String = withContext(Dispatchers.IO) {
        val token = accessToken() ?: error(s(R.string.strava_is_not_linked))
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", "walk.tcx", tcx.toRequestBody("application/xml".toMediaType()))
            .addFormDataPart("data_type", "tcx")
            .addFormDataPart("name", name)
            .addFormDataPart("sport_type", sportType)
            .apply { if (description != null) addFormDataPart("description", description) }
            .addFormDataPart("trainer", "1")
            .build()
        val req = Request.Builder().url("https://www.strava.com/api/v3/uploads")
            .header("Authorization", "Bearer $token").post(body).build()
        val id = http.newCall(req).execute().use { r ->
            val text = r.body!!.string()
            if (!r.isSuccessful) error(s(R.string.strava_rejected_the_upload, r.code, text))
            JSONObject(text).getLong("id")
        }
        // Strava traite le fichier en différé : on attend l'identifiant de l'activité.
        repeat(15) {
            delay(2000)
            val poll = Request.Builder().url("https://www.strava.com/api/v3/uploads/$id")
                .header("Authorization", "Bearer $token").build()
            http.newCall(poll).execute().use { r ->
                val j = JSONObject(r.body!!.string())
                val err = j.optString("error", "")
                if (err.isNotEmpty() && err != "null") error(s(R.string.strava, err))
                val activity = j.optLong("activity_id", 0)
if (activity != 0L) return@withContext "https://www.strava.com/activities/$activity"
            }
        }
        error(s(R.string.strava_is_still_processing_the))
    }

    companion object {
        const val REDIRECT = "kadenzo://kadenzo.infologique.net/callback"
    }
}
