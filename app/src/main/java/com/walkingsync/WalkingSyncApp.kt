package com.walkingsync

import android.app.Application
import android.content.Context
import com.walkingsync.ble.BleManager
import com.walkingsync.session.SessionRecorder
import com.walkingsync.strava.StravaClient

/** Objets partagés (un seul tapis, une seule séance à la fois). */
object Graph {
    lateinit var ble: BleManager
    lateinit var recorder: SessionRecorder
    lateinit var strava: StravaClient
    lateinit var prefs: android.content.SharedPreferences

    fun init(app: Application) {
        prefs = app.getSharedPreferences("walkingsync", Context.MODE_PRIVATE)
        ble = BleManager(app)
        recorder = SessionRecorder { prefs.getFloat("weight_kg", 95.2f).toDouble() }
        strava = StravaClient(app)
    }
}

class WalkingSyncApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }
}
