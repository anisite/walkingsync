package com.kadenzo

import android.app.Application
import android.content.Context
import com.kadenzo.ble.BleManager
import com.kadenzo.session.SessionRecorder
import com.kadenzo.strava.StravaClient

/** Objets partagés (un seul tapis, une seule séance à la fois). */
object Graph {
    lateinit var app: Application
    lateinit var ble: BleManager
    lateinit var recorder: SessionRecorder
    lateinit var strava: StravaClient
    lateinit var health: com.kadenzo.health.HealthWeight
    lateinit var prefs: android.content.SharedPreferences

    fun init(app: Application) {
        this.app = app
        prefs = app.getSharedPreferences("kadenzo", Context.MODE_PRIVATE)
        ble = BleManager(app)
        recorder = SessionRecorder { prefs.getFloat("weight_kg", 95.2f).toDouble() }
        strava = StravaClient(app)
        health = com.kadenzo.health.HealthWeight(app)
        // Anciennes versions : le modèle de voix embarqué (≈ 140 Mo) avait été copié ici. On libère la place.
        Thread { java.io.File(app.filesDir, "tts").deleteRecursively() }.start()
    }
}

class KadenzoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }
}
