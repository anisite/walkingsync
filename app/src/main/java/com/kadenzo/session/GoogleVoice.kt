package com.kadenzo.session

import com.kadenzo.s

import com.kadenzo.R


import android.content.Context
import android.media.AudioAttributes
import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.texttospeech.SpeechSynthesis
import com.google.mlkit.genai.texttospeech.SpeechSynthesizer
import com.google.mlkit.genai.texttospeech.SpeechSynthesizerOptions
import com.google.mlkit.genai.texttospeech.SpeechSynthesizerRequest
import com.google.mlkit.genai.texttospeech.SpeechSynthesizerResponse
import com.google.mlkit.genai.texttospeech.VoiceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

/**
 * Nouvelles voix neuronales de Google (ML Kit GenAI Text-to-Speech, **alpha**), en français canadien.
 * Disponible sur Pixel 8 et plus récents, avec l'application « Reconnaissance et synthèse vocales » à jour.
 * Chaque voix se télécharge une fois, puis fonctionne hors-ligne.
 */
class GoogleVoice(context: Context, private val scope: CoroutineScope, private val onChanged: () -> Unit) {
    private val locale = Locale("fr", "CA")
    private val client: SpeechSynthesizer? = try {
        SpeechSynthesis.getClient(SpeechSynthesizerOptions.builder(locale).setVoiceFallbackEnabled(false).build())
    } catch (t: Throwable) {
        Log.e("WS-GTTS", s(R.string.api_unavailable), t); null
    }
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** Progression du téléchargement d'une voix (null quand rien ne se télécharge). */
    data class DownloadInfo(val voice: String, val bytes: Long, val total: Long?, val state: State) {
        enum class State { Running, Done, Failed }
        val fraction: Float? get() = total?.takeIf { it > 0 }?.let { (bytes.toFloat() / it).coerceIn(0f, 1f) }
    }

    val download = MutableStateFlow<DownloadInfo?>(null)

    @Volatile var voices: List<VoiceInfo> = emptyList()
        private set
    @Volatile var failed = client == null
        private set
    private val ready = mutableSetOf<String>()

    init {
        if (client != null) scope.launch {
            try {
                voices = client.getSupportedVoices(locale)
                Log.d("WS-GTTS", "voix fr-CA : " + voices.joinToString { "${it.name}/${it.gender}" })
            } catch (t: Throwable) {
                Log.e("WS-GTTS", s(R.string.could_not_list_the_voices), t); failed = true
            }
            onChanged()
        }
    }

    /** Vrai quand le moteur vocal refuse ces voix (paquet « VoiceLM » absent) : on ne les propose plus. */
    @Volatile var unusable = false
        private set

    private val lock = Mutex()

    /**
     * Vérifie la voix, la télécharge au besoin (réseau la première fois), et dit si elle est prête.
     * [force] = true : relance le téléchargement même si l'API se dit « disponible » (le moteur vocal peut
     * annoncer « voix non installée » alors que l'API de téléchargement répond « disponible »).
     */
    private suspend fun ensure(v: VoiceInfo, force: Boolean = false): Boolean = lock.withLock {
        val c = client ?: return@withLock false
        if (!force && v.name in ready) return@withLock true
        try {
            var st = c.checkStatus(v)
            Log.d("WS-GTTS", "${v.name} : statut $st (force=$force)")
            if (force || st == FeatureStatus.DOWNLOADABLE || st == FeatureStatus.DOWNLOADING) {
                var total: Long? = null
                val name = v.name.substringAfterLast('-')
                download.value = DownloadInfo(name, 0, null, DownloadInfo.State.Running)
                c.download(v).collect { s ->
                    Log.d("WS-GTTS", "téléchargement $name : ${s::class.simpleName}")
                    when (s) {
                        is DownloadStatus.DownloadStarted -> {
                            total = s.bytesToDownload
                            download.value = DownloadInfo(name, 0, total, DownloadInfo.State.Running)
                        }
                        is DownloadStatus.DownloadProgress ->
                            download.value = DownloadInfo(name, s.totalBytesDownloaded, total, DownloadInfo.State.Running)
                        DownloadStatus.DownloadCompleted ->
                            download.value = DownloadInfo(name, total ?: 0, total, DownloadInfo.State.Done)
                        is DownloadStatus.DownloadFailed ->
                            download.value = DownloadInfo(name, 0, total, DownloadInfo.State.Failed)
                    }
                }
                st = c.checkStatus(v)
                // on laisse le message « prête » visible quelques secondes, puis on l'efface
                scope.launch { delay(5000); if (download.value?.state != DownloadInfo.State.Running) download.value = null }
            }
            if (st == FeatureStatus.AVAILABLE) ready += v.name
        } catch (t: Throwable) {
            Log.e("WS-GTTS", s(R.string.could_not_prepare, v.name), t)
        }
        v.name in ready
    }

    /** Prépare la voix à l'avance (téléchargement) pour qu'elle réponde sans délai ensuite. */
    fun prepare(v: VoiceInfo) { scope.launch { ensure(v); onChanged() } }

    fun isReady(v: VoiceInfo) = v.name in ready

    fun say(text: String, v: VoiceInfo, interrupt: Boolean) {
        val c = client ?: return
        scope.launch {
            val mode = if (interrupt) SpeechSynthesizerRequest.QueueMode.QUEUE_FLUSH else SpeechSynthesizerRequest.QueueMode.QUEUE_ADD
            for (attempt in 0..1) {
                if (!ensure(v, force = attempt > 0)) return@launch
                Log.d("WS-GTTS", "synthèse avec ${v.name} (genre déclaré : ${v.gender}, essai ${attempt + 1}) : $text")
                var notInstalled = false
                try {
                    c.synthesize(SpeechSynthesizerRequest(SpeechSynthesizerRequest.Input.Text(text, v), attrs, mode)).collect { r ->
                        if (r is SpeechSynthesizerResponse.Error) {
                            Log.w("WS-GTTS", "erreur de synthèse ${r.errorCode}")
                            if (r.errorCode == -9) notInstalled = true   // ERROR_NOT_INSTALLED_YET
                        }
                    }
                } catch (t: Throwable) {
                    Log.e("WS-GTTS", s(R.string.speech_synthesis_failed), t)
                }
                if (!notInstalled) return@launch
                ready -= v.name      // le moteur dit « non installée » : on relance le téléchargement et on réessaie
                if (attempt == 1) {
                    Log.w("WS-GTTS", s(R.string.google_voices_are_unusable_on))
                    unusable = true; onChanged()
                }
            }
        }
    }

    fun stop() { try { client?.stop() } catch (_: Throwable) { } }

    fun shutdown() { try { client?.close() } catch (_: Throwable) { } }
}
