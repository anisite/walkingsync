package com.walkingsync.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.walkingsync.Graph
import com.walkingsync.ble.TreadmillSample
import com.walkingsync.session.Summary
import com.walkingsync.session.TcxWriter
import com.walkingsync.session.WalkingService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin

enum class Screen { Connect, Session, Summary }

sealed interface UploadState {
    data object Idle : UploadState
    data object Sending : UploadState
    data class Done(val url: String) : UploadState
    data class Failed(val message: String) : UploadState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val ble = Graph.ble
    val recorder = Graph.recorder
    val strava = Graph.strava

    val screen = MutableStateFlow(Screen.Connect)
    val summary = MutableStateFlow<Summary?>(null)
    val title = MutableStateFlow("Marche au bureau")
    val upload = MutableStateFlow<UploadState>(UploadState.Idle)
    val stravaLinked = MutableStateFlow(strava.linked)
    val weightKg = MutableStateFlow(Graph.prefs.getFloat("weight_kg", 95.2f).toDouble())
    val demo = MutableStateFlow(false)

    private var demoJob: Job? = null

    init {
        viewModelScope.launch { ble.treadmill.collect { if (!demo.value) recorder.onTreadmill(it) } }
        viewModelScope.launch { ble.heartRate.collect { if (!demo.value) recorder.onHeartRate(it) } }
        viewModelScope.launch {
            while (isActive) { delay(1000); recorder.tick() }
        }
    }

    fun setWeight(kg: Double) {
        weightKg.value = kg
        Graph.prefs.edit().putFloat("weight_kg", kg.toFloat()).apply()
    }

    fun startSession(useDemo: Boolean = false) {
        demo.value = useDemo
        recorder.start()
        upload.value = UploadState.Idle
        screen.value = Screen.Session
        WalkingService.start(getApplication())
        if (useDemo) startDemo()
    }

    /** Données simulées pour essayer l'interface sans tapis ni montre. */
    private fun startDemo() {
        demoJob?.cancel()
        demoJob = viewModelScope.launch {
            var t = 0
            var dist = 0.0
            while (isActive) {
                val speed = 3.2 + 0.2 * sin(t / 20.0)
                dist += speed / 3.6
                recorder.onTreadmill(TreadmillSample(speed, dist, t, null))
                recorder.onHeartRate((98 + 8 * sin(t / 15.0)).toInt())
                t++
                delay(1000)
            }
        }
    }

    fun togglePause() {
        if (recorder.live.value.paused) recorder.resume() else recorder.pause()
    }

    fun finishSession() {
        demoJob?.cancel()
        WalkingService.stop(getApplication())
        val s = recorder.finish()
        summary.value = s
        screen.value = Screen.Summary
        if (stravaLinked.value && s.durationS >= 30) sendToStrava()
    }

    fun sendToStrava() {
        val s = summary.value ?: return
        upload.value = UploadState.Sending
        viewModelScope.launch {
            upload.value = try {
                UploadState.Done(strava.upload(TcxWriter.write(s), title.value.ifBlank { "Marche sur tapis" }))
            } catch (e: Exception) {
                UploadState.Failed(e.message ?: "Échec de l'envoi")
            }
        }
    }

    fun onStravaRedirect(uri: Uri) {
        viewModelScope.launch { stravaLinked.value = strava.handleRedirect(uri) }
    }

    fun backToStart() {
        screen.value = Screen.Connect
        summary.value = null
        upload.value = UploadState.Idle
    }
}
