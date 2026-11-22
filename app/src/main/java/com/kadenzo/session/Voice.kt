package com.kadenzo.session

import com.kadenzo.s

import com.kadenzo.R


import android.content.Context
import com.kadenzo.Lang
import android.speech.tts.TextToSpeech
import com.google.mlkit.genai.texttospeech.VoiceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Voix de l'entraîneur. Deux sources, dans un seul sélecteur (« Voix suivante ») :
 *  1. **Voix Google neuronales** (ML Kit GenAI Text-to-Speech, alpha) : les plus naturelles, sur les Pixel récents ;
 *  2. **Voix d'Android** (moteur de synthèse du système), en dernier recours.
 * Si la voix choisie n'est pas prête, on se replie sur la voix d'Android.
 */
class Voice(
    context: Context,
    private val savedChoice: () -> String?,
    private val onChoice: (String) -> Unit,
    private val onVoiceChanged: (String) -> Unit = {},
    /** Vitesse de parole des phrases « intenses » (efforts), selon l'énergie choisie. */
    private val intenseSpeed: () -> Float = { 1.12f },
) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private sealed interface Choice {
        val key: String
        data class Google(val v: VoiceInfo) : Choice { override val key = "google:${v.name}" }
        data class Android(val v: android.speech.tts.Voice) : Choice { override val key = "android:${v.name}" }
    }

    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var ttsReady = false
    private val pending = mutableListOf<String>()
    private var androidVoices: List<android.speech.tts.Voice> = emptyList()

    private val google: GoogleVoice? = try {
        GoogleVoice(appContext, scope) { rebuild() }
    } catch (_: Throwable) { null }

    private var choices: List<Choice> = emptyList()
    private var current: Choice? = null
    private var userPicked = savedChoice() != null

    /** Reconstruit la liste des voix disponibles (appelé chaque fois qu'une source devient prête). */
    private fun rebuild() {
        scope.launch {
            val list = mutableListOf<Choice>()
            if (!Lang.en && google?.unusable != true) google?.voices?.forEach { list += Choice.Google(it) }
            androidVoices.forEach { list += Choice.Android(it) }
            choices = list
            // Tant que l'utilisateur n'a rien choisi, on prend la première (la plus naturelle) quand elle apparaît.
            val wanted = if (userPicked) (current?.key ?: savedChoice()) else null
            current = list.firstOrNull { it.key == wanted } ?: list.firstOrNull()
            applyCurrent()
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val engine = tts ?: return
        engine.setPitch(1.0f)
        androidVoices = (engine.voices ?: emptySet())
            .filter { it.locale.language == (if (Lang.en) "en" else "fr") && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
            .sortedWith(
                compareByDescending<android.speech.tts.Voice> { it.quality }
                    .thenBy { if (it.locale.country == "CA") 0 else 1 }
                    .thenBy { it.name },
            )
        ttsReady = true
        pending.forEach { sayAndroid(it, false, false) }
        pending.clear()
        rebuild()
    }

    private fun applyCurrent() {
        when (val c = current) {
            is Choice.Android -> tts?.voice = c.v
            is Choice.Google -> google?.prepare(c.v)
            null -> {}
        }
        onVoiceChanged(describe())
    }

    /** Description lisible de la voix courante. */
    fun describe(): String {
        val c = current ?: return s(R.string.voice_loading)
        val pos = "${choices.indexOf(c) + 1}/${choices.size}"
        return when (c) {
            is Choice.Google -> {
                val g = when (c.v.gender) {
                    VoiceInfo.Gender.FEMALE -> s(R.string.female)
                    VoiceInfo.Gender.MALE -> s(R.string.male)
                    else -> s(R.string.gender_not_specified)
                }
                s(R.string.google_neural_voice_new_generation, c.v.name, g, pos) +
                    if (google?.isReady(c.v) == true) "" else s(R.string.downloads_on_first_use)
            }
            is Choice.Android -> {
                val q = when {
                    c.v.quality >= 500 -> s(R.string.very_high_quality)
                    c.v.quality >= 400 -> s(R.string.high_quality)
                    c.v.quality >= 300 -> s(R.string.normal_quality)
                    else -> s(R.string.low_quality)
                }
                s(R.string.android_voice, c.v.locale.getDisplayName(Lang.locale), q, pos)
            }
        }
    }

    /** Une entrée du menu de choix de voix. */
    data class Option(val key: String, val label: String)

    /** Progression du téléchargement d'une voix Google (null quand rien ne se télécharge). */
    val downloadInfo get() = google?.download

    val currentKey: String? get() = current?.key

    fun options(): List<Option> = choices.map { Option(it.key, shortLabel(it)) }

    private fun shortLabel(c: Choice) = when (c) {
        is Choice.Google -> "Google · ${c.v.name.substringAfterLast('-')} (${when (c.v.gender) { VoiceInfo.Gender.FEMALE -> s(R.string.woman); VoiceInfo.Gender.MALE -> s(R.string.man); else -> "?" }})"
        is Choice.Android -> "Android · ${c.v.name}"
    }

    /** Choisit une voix dans le menu. */
    fun select(key: String) {
        val c = choices.firstOrNull { it.key == key } ?: return
        current = c
        userPicked = true
        onChoice(c.key)
        applyCurrent()
    }

    /** Passe à la voix suivante, dans l'ordre : Google, Android, puis on recommence. */
    fun cycle() {
        if (choices.isEmpty()) return
        val next = choices[(choices.indexOf(current) + 1).mod(choices.size)]
        current = next
        userPicked = true
        onChoice(next.key)
        applyCurrent()
    }

    private fun speedFor(intense: Boolean) = if (intense) intenseSpeed() else 1.0f

    /** [interrupt] = true : coupe ce qui est en cours (utile pour un compte à rebours urgent). */
    fun say(rawText: String, interrupt: Boolean = false, intense: Boolean = false) {
        val text = if (Lang.en) rawText else FrenchText.normalize(rawText)   // « 108 » → « cent huit » : les voix lisent mal les chiffres
        when (val c = current) {
            is Choice.Google -> {
                // Même voix, mais via le moteur d'Android quand elle y est installée : on peut alors régler la vitesse
                // (l'énergie « Dynamique / Explosive »), ce que l'API ML Kit ne permet pas.
                val av = androidVoiceFor(c.v)
                if (av != null && ttsReady) {
                    google?.stop()
                    val r = tts?.setVoice(av)
                    if (r == TextToSpeech.SUCCESS) { sayAndroid(text, interrupt, intense); return }
                    android.util.Log.w("WS-TTS", "setVoice(${av.name}) refusé ($r) : repli sur ML Kit")
                }
                if (google != null && !google.failed && !google.unusable) {
                    if (interrupt) tts?.stop()
                    google.say(text, c.v, interrupt); return
                }
            }
            else -> {}
        }
        sayAndroid(text, interrupt, intense)   // repli
    }

/** La voix Google ML Kit correspondante dans le moteur d'Android (ex. « fr-ca-x-star04 » → « fr-ca-x-star04-local »). */    private fun androidVoiceFor(g: VoiceInfo): android.speech.tts.Voice? =        (tts?.voices ?: emptySet()).firstOrNull {            it.name == "${g.name}-local" && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)        }
    private fun sayAndroid(text: String, interrupt: Boolean, intense: Boolean) {
        if (!ttsReady) { if (pending.size < 3) pending += text; return }
        tts?.setSpeechRate(speedFor(intense))
        tts?.setPitch(if (intense) 1.06f else 1.0f)   // un peu plus aigu quand c'est intense : voix plus tonique
        tts?.speak(text, if (interrupt) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "ws-${System.nanoTime()}")
    }

    fun stop() { google?.stop(); tts?.stop() }

    fun shutdown() {
        google?.shutdown()
        tts?.stop(); tts?.shutdown(); tts = null; ttsReady = false
    }
}

enum class SoundMode(val label: String) {
    Beep(s(R.string.sound_beep)),
    BeepVoice(s(R.string.sound_beep_voice)),
    VoiceOnly(s(R.string.sound_voice_only)),
    Off(s(R.string.sound_off));

    fun next() = entries[(ordinal + 1) % entries.size]
    val beeps get() = this == Beep || this == BeepVoice
    val speaks get() = this == BeepVoice || this == VoiceOnly
}
