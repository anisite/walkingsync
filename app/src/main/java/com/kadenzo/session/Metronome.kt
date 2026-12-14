package com.kadenzo.session

import android.media.AudioManager
import android.media.ToneGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Métronome de pédalage : un « tic » par tour de pédale à la cadence cible, plus marqué un tic sur quatre.
 * Le rythme est tenu sur l'horloge système (pas de dérive). Le signal de changement de palier est distinct.
 */
class Metronome(private val scope: CoroutineScope) {
    private var job: Job? = null
    private var tone: ToneGenerator? = null

    /** [rpm] et [enabled] sont relus à chaque tic : la cadence peut changer d'un palier à l'autre. */
    fun start(rpm: () -> Int, enabled: () -> Boolean) {
        stop()
        tone = try { ToneGenerator(AudioManager.STREAM_MUSIC, 85) } catch (_: RuntimeException) { null }
        job = scope.launch(Dispatchers.Default) {
            var next = System.nanoTime()
            var n = 0
            while (isActive) {
                val bpm = rpm().coerceIn(10, 140)   // 10 : cadence de coups d'un rameur lent
                if (enabled()) {
                    tone?.startTone(if (n % 4 == 0) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP, 35)
                }
                n++
                next += 60_000_000_000L / bpm
                val waitMs = (next - System.nanoTime()) / 1_000_000
                if (waitMs > 0) delay(waitMs) else next = System.nanoTime()
            }
        }
    }

    /** Signal de changement de palier : double bip pour un effort, bip simple pour un repos. */
    fun announce(isWork: Boolean) {
        tone?.startTone(if (isWork) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_PROMPT, 250)
    }

    fun stop() {
        job?.cancel(); job = null
        tone?.release(); tone = null
    }
}
