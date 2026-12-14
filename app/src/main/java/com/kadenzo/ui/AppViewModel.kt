package com.kadenzo.ui

import com.kadenzo.s

import com.kadenzo.R

import com.kadenzo.stepName

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kadenzo.Graph
import com.kadenzo.ble.RowerSample
import com.kadenzo.ble.TreadmillSample
import com.kadenzo.session.RowDescription
import com.kadenzo.session.WalkDescription
import com.kadenzo.session.formatPace
import com.kadenzo.session.Summary
import com.kadenzo.session.TcxWriter
import com.kadenzo.session.PendingSession
import com.kadenzo.session.WalkingService
import com.kadenzo.session.CoachScript
import com.kadenzo.session.Phrase
import com.kadenzo.workout.BikeTcx
import com.kadenzo.workout.Coach
import com.kadenzo.workout.FtpAdapter
import com.kadenzo.workout.Formats
import com.kadenzo.workout.LogEntry
import com.kadenzo.workout.Recommendation
import com.kadenzo.workout.SessionLog
import com.kadenzo.workout.SessionType
import com.kadenzo.workout.Band
import com.kadenzo.workout.HrMax
import com.kadenzo.workout.Planner
import com.kadenzo.workout.RampLevel
import com.kadenzo.workout.RampResult
import com.kadenzo.workout.RampTest
import com.kadenzo.workout.RowFormat
import com.kadenzo.workout.RowGuide
import com.kadenzo.workout.RowGuideState
import com.kadenzo.workout.RowKind
import com.kadenzo.workout.RowPlans
import com.kadenzo.workout.RowStep
import com.kadenzo.workout.RideEngine
import com.kadenzo.workout.RideState
import com.kadenzo.workout.RideSummary
import com.kadenzo.workout.Sparkline
import com.kadenzo.workout.Step
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin

enum class Screen { Home, Profile, Connect, RowSetup, Session, Summary, BikeDebug, BikeSetup, BikeRide, BikeSummary }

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

    val screen = MutableStateFlow(Screen.Home)

    /** Vrai quand l'app est dans la fenêtre flottante (PiP). */
    val inPip = MutableStateFlow(false)

    /** Une séance est en cours (tapis ou vélo) : la fenêtre flottante et la notification ont un sens. */
    fun sessionActive() = screen.value == Screen.Session || screen.value == Screen.BikeRide

    /** Met à jour la notification permanente avec l'état de la séance. */
    private fun updateNotification() {
        if (!WalkingService.running) return
        val ctx = getApplication<Application>()
        when (screen.value) {
            Screen.BikeRide -> {
                val s = rideState.value
                WalkingService.update(
                    ctx, s(R.string.bike, s.stepLabel, stepName(s.stepLabel)),
                    s(R.string.target_w_you_w_hr, s.targetW, s.powerW ?: "—", s.hr ?: "—", formatDuration(s.stepRemainingS)),
                )
            }
            Screen.Session -> {
                val l = recorder.live.value
                if (l.rowing) WalkingService.update(
                    ctx, s(R.string.row_notification, formatDuration(l.elapsedS)),
                    s(R.string.row_notification_detail, l.distanceM.roundToInt(), formatPace(l.paceS), l.hr ?: "—"),
                ) else WalkingService.update(
                    ctx, s(R.string.walk, formatDuration(l.elapsedS)),
                    s(R.string.km_km_h_hr, formatKm(l.distanceM), formatSpeed(l.speedKmh), l.hr ?: "—"),
                )
            }
            else -> {}
        }
    }
    val sport = MutableStateFlow(
        Sport.entries.firstOrNull { it.key == Graph.prefs.getString("sport", null) } ?: Sport.Walk,
    )

    fun goHome() { screen.value = Screen.Home }
    fun openProfile() { screen.value = Screen.Profile }

    /** Choix du sport depuis l'accueil : mémorisé, puis ouvre l'écran de préparation correspondant. */
    fun chooseSport(s: Sport) {
        homeNotice.value = null
        sport.value = s
        Graph.prefs.edit().putString("sport", s.key).apply()
        // Seule la machine du sport choisi reste connectée.
        if (s == Sport.Walk) ble.restoreTreadmill() else ble.pauseTreadmill()
        if (s == Sport.Row) ble.restoreRower() else ble.pauseRower()
        screen.value = when (s) {
            Sport.Walk -> Screen.Connect
            Sport.Bike -> Screen.BikeSetup
            Sport.Row -> Screen.RowSetup
        }
    }

    /** Touche « retour » d'Android : revient à l'accueil, sauf pendant une séance (évite l'arrêt par erreur). */
    fun onBack() {
        when (screen.value) {
            Screen.Home, Screen.Session, Screen.BikeRide -> Unit
            Screen.BikeDebug -> closeBikeScreen()
            Screen.BikeSetup -> closeRide()
            else -> goHome()
        }
    }
    /** Envoi automatique à Strava à la fin d'une marche (sinon : bouton « Envoyer à Strava » sur le résumé). */
    val stravaAuto = MutableStateFlow(Graph.prefs.getBoolean("strava_auto", true))
    fun setStravaAuto(on: Boolean) {
        stravaAuto.value = on
        Graph.prefs.edit().putBoolean("strava_auto", on).apply()
    }

    /** Message affiché sur l'accueil (ex. séance trop courte ignorée) ; effacé au prochain choix de sport. */
    val homeNotice = MutableStateFlow<String?>(null)

    /** Séance de moins de 5 min : on la laisse tomber (pas de résumé, pas d'historique, pas d'envoi). */
    private fun dropShortSession() {
        homeNotice.value = s(R.string.short_session_ignored)
        screen.value = Screen.Home
    }

    val summary = MutableStateFlow<Summary?>(null)
    val title = MutableStateFlow(s(R.string.desk_walk))
    val upload = MutableStateFlow<UploadState>(UploadState.Idle)
    val stravaLinked = MutableStateFlow(strava.linked)
    val weightKg = MutableStateFlow(Graph.prefs.getFloat("weight_kg", 95.2f).toDouble())
    val demo = MutableStateFlow(false)
    /** Taille en cm, lue dans Health Connect (affichage seulement : elle ne sert pas au calcul des calories). */
    val heightCm = MutableStateFlow(
        Graph.prefs.getFloat("height_cm", 0f).takeIf { it > 0f }?.toDouble(),
    )

    /** Saisie manuelle de la taille (la lecture de Health Connect, si elle existe, la remplacera). */
    private var heightWriteJob: Job? = null

    fun setHeight(cm: Double) {
        heightCm.value = cm
        Graph.prefs.edit().putFloat("height_cm", cm.toFloat()).apply()
        // On attend 1,5 s sans nouvelle frappe avant d'écrire dans Health Connect.
        heightWriteJob?.cancel()
        heightWriteJob = viewModelScope.launch {
            delay(1500)
            heightNote.value = try {
                when {
                    !Graph.health.available -> null
                    !Graph.health.hasHeightWritePermission() ->
                        s(R.string.to_save_your_height_in)
                    else -> { Graph.health.writeHeightCm(cm); s(R.string.height_saved_in_google_health) }
                }
            } catch (e: Exception) { s(R.string.could_not_write_height, e.message) }
        }
    }

    /** Explication quand la taille n'a pas pu être lue (permission, absence de donnée…). */
    val heightNote = MutableStateFlow<String?>(null)

    /** Unité d'affichage du poids (le poids reste stocké en kg). */
    val weightInLbs = MutableStateFlow(Graph.prefs.getBoolean("weight_lbs", false))

    fun setWeightUnit(lbs: Boolean) {
        weightInLbs.value = lbs
        Graph.prefs.edit().putBoolean("weight_lbs", lbs).apply()
    }

    /** D'où vient le poids : « Google Health (date) », message d'erreur, ou null si saisi à la main. */
    val weightSource = MutableStateFlow<String?>(null)

    private var demoJob: Job? = null

    // ─── Séance interrompue : sauvegarde en cours de séance, récupération à la réouverture ───
    /** Séances retrouvées au démarrage (app tuée, plantage, redémarrage du téléphone) et pas encore traitées. */
    val recoveries = MutableStateFlow<List<PendingSession.Recovered>>(emptyList())
    /** Fichiers de la séance tapis / vélo en cours ou en attente d'envoi (null : rien à protéger). */
    private var walkFileId: String? = null
    private var rideFileId: String? = null
    private var saveTick = 0

    // Un seul fil pour les écritures : l'ordre est respecté (la sauvegarde finale ne peut pas être écrasée par une plus ancienne).
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val ioSerial = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1)

    private fun savePending(id: String, json: () -> String) {
        val ctx = getApplication<Application>()
        viewModelScope.launch(ioSerial) { PendingSession.save(ctx, id, json()) }
    }

    private fun deletePending(id: String?) {
        if (id == null) return
        val ctx = getApplication<Application>()
        viewModelScope.launch(ioSerial) { PendingSession.delete(ctx, id) }
    }

    /** Toutes les 15 s : sauvegarde l'état de la séance (jamais pour une séance simulée). */
    private fun autosave() {
        if (screen.value == Screen.Session && !demo.value && recorder.live.value.running && recorder.live.value.elapsedS >= PendingSession.MIN_DURATION_S) {
            val s = recorder.snapshot()
            val id = PendingSession.idFor("walk", s.start).also { walkFileId = it }
            savePending(id) { PendingSession.walkToJson(s) }
        }
        val e = engine
        if (e != null && screen.value == Screen.BikeRide && !rideIsDemo.value && !e.finished && e.points.size >= PendingSession.MIN_DURATION_S) {
            val s = e.summary()
            val type = rideType
            val id = PendingSession.idFor("bike", s.start).also { rideFileId = it }
            savePending(id) { PendingSession.bikeToJson(s, type) }
        }
    }

    /** « Ouvrir le résumé » : la séance retrouvée s'affiche comme une séance qu'on vient de finir (envoi à Strava possible). */
    fun acceptRecovery(r: PendingSession.Recovered) {
        recoveries.value = recoveries.value - r
        WalkingService.stop(getApplication())
        when (r) {
            is PendingSession.Walk -> {
                rowPlanNote = null   // la note de plan appartient à la séance en cours, pas à une séance retrouvée
                demo.value = false
                adaptTitle(r.summary.rowing)
                summary.value = r.summary
                walkFileId = r.id
                upload.value = UploadState.Idle
                screen.value = Screen.Summary
            }
            is PendingSession.Bike -> {
                rideType = r.type
                rideSummary.value = r.summary
                prepareRamp(r.summary)
                rideFileId = r.id
                ftpAfter.value = null
                rideRating.value = null
                bikeUpload.value = UploadState.Idle
                rideIsDemo.value = false
                if (r.summary.durationS >= 300) {
                    sessionLog.add(LogEntry(r.start.atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay(), r.type, -1, r.summary.safetyTriggered, r.summary.aborted))
                }
                screen.value = Screen.BikeSummary
            }
        }
    }

    fun discardRecovery(r: PendingSession.Recovered) {
        recoveries.value = recoveries.value - r
        deletePending(r.id)
    }

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { recoveries.value = PendingSession.loadAll(getApplication()) }
        viewModelScope.launch { ble.beltSpeed.collect { if (it >= 0.1) beltStarting.value = false } }
        viewModelScope.launch { ble.treadmill.collect { if (!demo.value) recorder.onTreadmill(it) } }
        viewModelScope.launch { ble.rower.collect { if (!demo.value) recorder.onRower(it) } }
        viewModelScope.launch { ble.heartRate.collect { if (!demo.value) recorder.onHeartRate(it) } }
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                recorder.tick()
                updateRowGuide()
                updateNotification()
                if (++saveTick >= 15) { saveTick = 0; autosave() }
                engine?.let {
                    it.tick(ble.heartRate.value)
                    if (it.finished && screen.value == Screen.BikeRide) endRide()
                }
            }
        }
    }

    /** Saisie manuelle : arrête la synchronisation automatique pour ne pas écraser la valeur. */
    fun setWeight(kg: Double, fromHealth: Boolean = false) {
        weightKg.value = kg
        Graph.prefs.edit().putFloat("weight_kg", kg.toFloat()).putBoolean("weight_auto", fromHealth).apply()
        if (fromHealth) return
        weightSource.value = null
        // Saisie manuelle : on l'écrit dans Health Connect après 1,5 s sans nouvelle frappe.
        weightWriteJob?.cancel()
        weightWriteJob = viewModelScope.launch {
            delay(1500)
            weightSource.value = try {
                when {
                    !Graph.health.available -> null
                    !Graph.health.hasWeightWritePermission() ->
                        s(R.string.to_save_your_weight_in)
                    else -> { Graph.health.writeWeightKg(kg); s(R.string.weight_saved_in_google_health) }
                }
            } catch (e: Exception) { s(R.string.could_not_write_weight, e.message) }
        }
    }

    private var weightWriteJob: Job? = null

    /** Lit le dernier poids dans Health Connect et l'utilise pour les calories. */
    fun syncWeightFromHealth() {
        viewModelScope.launch {
            heightNote.value = try {
                if (!Graph.health.hasHeightPermission()) {
                    s(R.string.height_permission_missing_tap_the)
                } else {
                    val h = Graph.health.latestHeightCm()
                    if (h == null) s(R.string.height_no_data_in_health)
                    else {
                        heightCm.value = Math.round(h.first * 10) / 10.0
                        Graph.prefs.edit().putFloat("height_cm", h.first.toFloat()).apply()
                        null
                    }
                }
            } catch (e: Exception) { s(R.string.height_could_not_read, e.message) }
            weightSource.value = try {
                val latest = Graph.health.latestWeight()
                if (latest == null) s(R.string.no_weight_found_in_health)
                else {
                    val kg = Math.round(latest.first * 1000) / 1000.0   // pas d'arrondi à 0,1 kg : en livres, ça fausserait l'affichage
                    setWeight(kg, fromHealth = true)
                    val day = latest.second.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                    "Google Health · $day · ${String.format(com.kadenzo.Lang.locale, "%.2f", kg)} kg"
                }
            } catch (e: Exception) {
                s(R.string.could_not_read, e.message)
            }
        }
    }

    fun autoWeightEnabled() = Graph.prefs.getBoolean("weight_auto", false)

    fun startSession(useDemo: Boolean = false) {
        demo.value = useDemo
        val rowing = sport.value == Sport.Row
        recorder.start(rowing)
        upload.value = UploadState.Idle
        screen.value = Screen.Session
        WalkingService.start(getApplication())
        if (rowing) startRowGuide() else rowPlanNote = null
        if (useDemo) { if (rowing) startRowDemo() else startDemo() }
    }

    // ─── Rameur guidé : séance par paliers avec cadence et FC cibles, voix et bip de cadence ───
    /** Format choisi pour le rameur (null : rame libre, sans consigne). */
    val rowFormat = MutableStateFlow(RowFormat.entries.firstOrNull { it.name == Graph.prefs.getString("row_format", null) })
    val rowMinutes = MutableStateFlow(Graph.prefs.getInt("row_minutes", 30))
    /** État du guide pendant la séance (null : pas de séance guidée en cours). */
    val rowGuide = MutableStateFlow<RowGuideState?>(null)
    private var rowPlan: List<RowStep>? = null
    private var rowPlanNote: String? = null
    private var rowLastStep = -1
    private var rowBadRateS = 0
    private var rowLastHintAt = -100

    fun chooseRowFormat(f: RowFormat?) {
        rowFormat.value = f
        if (f != null && rowMinutes.value !in f.durations) setRowMinutes(f.durations.minBy { kotlin.math.abs(it - rowMinutes.value) })
        Graph.prefs.edit().putString("row_format", f?.name).apply()
    }

    fun setRowMinutes(m: Int) {
        rowMinutes.value = m
        Graph.prefs.edit().putInt("row_minutes", m).apply()
    }

    /** Le plan du format choisi, pour l'aperçu de la préparation (null : rame libre). */
    fun rowPlanPreview(): List<RowStep>? = rowFormat.value?.let { RowPlans.generate(it, rowMinutes.value) }

    private fun startRowGuide() {
        val f = rowFormat.value
        val plan = f?.let { RowPlans.generate(it, rowMinutes.value) }
        rowPlan = plan
        rowGuide.value = null
        rowLastStep = -1; rowBadRateS = 0; rowLastHintAt = -100
        spoken.clear()
        rowPlanNote = if (f != null) s(R.string.row_plan_note, s(f.label), rowMinutes.value) else null
        if (plan == null) return
        // Bip de cadence : un tic par coup à la cadence cible (milieu de la plage), seulement pendant la séance guidée.
        metronome.start(
            rpm = { rowGuide.value?.let { (it.step.rateLo + it.step.rateHi) / 2 } ?: 20 },
            enabled = { soundMode.value.beeps && screen.value == Screen.Session && rowGuide.value?.finished == false && !recorder.live.value.paused },
        )
    }

    /** Appelé une fois par seconde, après l'enregistreur. */
    private fun updateRowGuide() {
        val plan = rowPlan ?: return
        val l = recorder.live.value
        if (screen.value != Screen.Session || !l.running || !l.rowing) return
        val g = RowGuide.state(plan, l.elapsedS, l.strokeRate, l.hr, hrMax())
        rowGuide.value = g
        if (!l.paused) announceRow(g, l.elapsedS)
    }

    private fun announceRow(g: RowGuideState, elapsedS: Int) {
        val mode = soundMode.value
        if (g.finished) {
            if (spoken.add("row-fin")) {
                if (mode.beeps) metronome.announce(false)
                if (mode.speaks) say(CoachScript.finished, interrupt = true)
            }
            return
        }
        if (g.stepIndex != rowLastStep) {
            val first = rowLastStep == -1
            rowLastStep = g.stepIndex
            rowBadRateS = 0
            if (mode.beeps && !first) metronome.announce(g.step.kind.hard)
            if (mode.speaks) say(Phrase(s(R.string.row_announce, g.step.name(), g.step.rateLo, g.step.rateHi), g.step.kind.hard), interrupt = true)
            return
        }
        if (!mode.speaks) return
        val rem = g.stepRemainingS
        fun once(key: String, p: Phrase) { if (spoken.add("row${g.stepIndex}|$key")) say(p, interrupt = true) }
        when {
            g.step.kind.hard && rem == 30 -> once("30", CoachScript.thirty)
            g.step.kind.hard && rem == 10 -> once("10", CoachScript.ten)
            g.step.kind.hard && rem == 3 -> once("3", CoachScript.countdown)
            g.step.kind == RowKind.Rest && rem == 10 -> once("r10", CoachScript.restSoon)
        }
        // Cadence hors de la plage pendant 12 s de suite : un rappel, au plus toutes les 40 s.
        val off = g.rateBand == Band.High || g.rateBand == Band.Low
        rowBadRateS = if (off) rowBadRateS + 1 else 0
        if (rowBadRateS >= 12 && elapsedS - rowLastHintAt >= 40 && rem > 8) {
            rowLastHintAt = elapsedS
            rowBadRateS = 0
            say(if (g.rateBand == Band.High) CoachScript.rowRateHigh else CoachScript.rowRateLow)
        }
    }

    /** Rameur simulé. */
    private fun startRowDemo() {
        demoJob?.cancel()
        demoJob = viewModelScope.launch {
            var t = 0
            var dist = 0.0
            var strokes = 0.0
            while (isActive) {
                val rate = 24 + 2 * sin(t / 20.0)
                val pace = (150 - 8 * sin(t / 20.0)).roundToInt()
                dist += 500.0 / pace
                strokes += rate / 60
                recorder.onRower(RowerSample(rate, strokes.toInt(), dist, pace, (95 + 15 * sin(t / 20.0)).roundToInt()))
                recorder.onHeartRate((118 + 10 * sin(t / 15.0)).toInt())
                t++
                delay(1000)
            }
        }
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

    /** Ce que fait le bouton principal de la séance tapis, selon l'état. « Starting » : démarrage envoyé, la bande n'a pas encore bougé. */
    enum class RunAction { Pause, Resume, Start, Starting }

    /** Vrai entre l'envoi d'un démarrage et le moment où la bande tourne vraiment (8 s au plus). */
    val beltStarting = MutableStateFlow(false)

    private fun startBelt() {
        beltStarting.value = true
        ble.treadmillStart()
        viewModelScope.launch { delay(8000); beltStarting.value = false }
    }

    /** « Démarrer » : tapis branché, bande à l'arrêt, séance pas en pause. « Reprendre » : séance en pause. Sinon « Pause ». */
    fun runAction(
        live: com.kadenzo.session.Live = recorder.live.value,
        tapis: com.kadenzo.ble.LinkState = ble.treadmillState.value,
        belt: Double = ble.beltSpeed.value,
        starting: Boolean = beltStarting.value,
    ): RunAction = when {
        // L'état vient de la vitesse RÉELLE de la bande (pas de celle enregistrée, figée pendant la pause).
        !demo.value && starting && belt < 0.1 -> RunAction.Starting
        live.paused -> RunAction.Resume
        !demo.value && tapis == com.kadenzo.ble.LinkState.Connected && belt < 0.1 -> RunAction.Start
        else -> RunAction.Pause
    }

    /** Pause / reprise : l'enregistrement ET le tapis (sinon la bande continue de tourner pendant la pause). */
    fun toggleRun() {
        when (runAction()) {
            // En mode simulé, on ne touche pas au vrai tapis.
            RunAction.Pause -> { recorder.pause(); if (!demo.value) { beltStarting.value = false; ble.treadmillStop() } }
            RunAction.Resume -> { recorder.resume(); if (!demo.value && !recorder.live.value.rowing && ble.beltSpeed.value < 0.1) startBelt() }
            RunAction.Start -> if (!demo.value) startBelt()
            RunAction.Starting -> {}
        }
    }

    fun finishSession() {
        demoJob?.cancel()
        if (rowPlan != null) { rowPlan = null; rowGuide.value = null; stopSound() }
        // « Terminer » arrête aussi la bande (sinon elle continue de tourner sans séance).
        if (!demo.value) { beltStarting.value = false; ble.treadmillStop() }
        WalkingService.stop(getApplication())
        val s = recorder.finish()
        if (!demo.value && s.durationS < PendingSession.MIN_DURATION_S) { deletePending(walkFileId); walkFileId = null; dropShortSession(); return }
        adaptTitle(s.rowing)
        summary.value = s
        if (!demo.value) {
            // Le résumé reste sauvegardé tant qu'il n'est pas envoyé à Strava ou fermé : un plantage ne le fait pas perdre.
            val id = PendingSession.idFor("walk", s.start).also { walkFileId = it }
            savePending(id) { PendingSession.walkToJson(s) }
        } else walkFileId = null
        screen.value = Screen.Summary
        // Jamais pour une séance simulée ; et seulement si l'envoi automatique est activé (sinon : bouton sur le résumé).
        if (stravaAuto.value && stravaLinked.value && !demo.value) sendToStrava()
    }

    /** Le titre par défaut suit le sport ; un titre écrit à la main est gardé. */
    private fun adaptTitle(rowing: Boolean) {
        val walk = s(R.string.desk_walk)
        val row = s(R.string.rower)
        if (rowing && title.value == walk) title.value = row
        if (!rowing && title.value == row) title.value = walk
    }

    fun sendToStrava() {
        val s = summary.value ?: return
        upload.value = UploadState.Sending
        viewModelScope.launch {
            upload.value = try {
                val url = strava.upload(
                    TcxWriter.write(s),
                    title.value.ifBlank { s(if (s.rowing) R.string.rower else R.string.treadmill_walk) },
                    sportType = if (s.rowing) "Rowing" else "Walk",
                    description = if (s.rowing) RowDescription.of(s) + (rowPlanNote?.let { "\n$it" } ?: "") else WalkDescription.of(s),
                )
                UploadState.Done(url).also { deletePending(walkFileId); walkFileId = null }
            } catch (e: Exception) {
                UploadState.Failed(e.message ?: s(R.string.upload_failed))
            }
        }
    }

    fun onStravaRedirect(uri: Uri) {
        // Un échec (code absent ou refusé) ne doit pas faire croire qu'on vient de se délier.
        viewModelScope.launch { if (strava.handleRedirect(uri)) stravaLinked.value = true }
    }

    // ─────────── Séance de vélo (intervalles) ───────────

    /** FTP estimé (W) : valeur de départ prudente, ajustée après chaque séance. */
    val ftp = MutableStateFlow(Graph.prefs.getInt("ftp_w", 120))
    /** Date de naissance saisie dans le profil ; l'âge en découle et se met à jour tout seul. */
    val birthDate = MutableStateFlow(
        Graph.prefs.getString("birth", null)?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() },
    )
    val age = MutableStateFlow(birthDate.value?.let { ageOf(it) } ?: Graph.prefs.getInt("age", 39))

    private fun ageOf(d: java.time.LocalDate) =
        java.time.temporal.ChronoUnit.YEARS.between(d, java.time.LocalDate.now()).toInt().coerceIn(10, 100)

    fun setBirthDate(d: java.time.LocalDate) {
        birthDate.value = d
        age.value = ageOf(d)
        Graph.prefs.edit().putString("birth", d.toString()).putInt("age", age.value).apply()
    }
    val rideMinutes = MutableStateFlow(30)
    val rideState = MutableStateFlow(RideState())
    val rideSummary = MutableStateFlow<RideSummary?>(null)
    /** FTP après ajustement par le ressenti (null tant que l'utilisateur n'a pas répondu). */
    val ftpAfter = MutableStateFlow<Int?>(null)
    val bikeUpload = MutableStateFlow<UploadState>(UploadState.Idle)
    private var engine: RideEngine? = null
    val rideSteps = MutableStateFlow<List<Step>>(emptyList())
    /** Puissance réellement produite, une valeur par seconde (pour le tracé sur le profil de la séance). */
    val rideTrace = MutableStateFlow<List<Int>>(emptyList())
    val rideIsDemo = MutableStateFlow(false)
    /** Fréquence cardiaque de la montre, une valeur par seconde (courbe rouge du profil de séance). */
    val rideHrTrace = MutableStateFlow<List<Int>>(emptyList())

    fun setFtp(w: Int) {
        ftp.value = w.coerceIn(40, 500)
        Graph.prefs.edit().putInt("ftp_w", ftp.value).apply()
    }

    fun setAge(a: Int) {
        age.value = a.coerceIn(10, 100)
        Graph.prefs.edit().putInt("age", age.value).apply()
    }

    /** FC max saisie par l'utilisateur (effort maximal), ou null : on utilise alors l'estimation de Tanaka. */
    val hrMaxMeasured = MutableStateFlow(Graph.prefs.getInt("hr_max_measured", 0).takeIf { it in HrMax.valid })

    fun setHrMaxMeasured(v: Int?) {
        hrMaxMeasured.value = v?.takeIf { it in HrMax.valid }
        Graph.prefs.edit().putInt("hr_max_measured", hrMaxMeasured.value ?: 0).apply()
    }

    /** FC max : la valeur mesurée si elle existe, sinon Tanaka (208 − 0,7 × âge), à ±10 bpm près. */
    fun hrMax() = hrMaxMeasured.value ?: HrMax.tanaka(age.value)

    fun hrMaxSource() = s(if (hrMaxMeasured.value != null) R.string.hr_max_src_measured else R.string.hr_max_src_tanaka)

    // ─── Formats de séance : rotation dure/facile et ajustement selon les réponses précédentes ───
    private val sessionLog by lazy { SessionLog(Graph.prefs) }
    val sessionType = MutableStateFlow(SessionType.Long)
    val recommendation = MutableStateFlow(Recommendation(SessionType.Long, 1.0, ""))
    /** Intensité des efforts (1,0 normal ; 0,95 allégé selon la recommandation). */
    private var intensityScale = 1.0

    /** Pente choisie pour le test de rampe (mémorisée). */
    val rampLevel = MutableStateFlow(
        RampLevel.entries.getOrNull(Graph.prefs.getInt("ramp_level", RampLevel.Standard.ordinal)) ?: RampLevel.Standard,
    )

    fun setRampLevel(l: RampLevel) {
        rampLevel.value = l
        Graph.prefs.edit().putInt("ramp_level", l.ordinal).apply()
    }

    /** Résultat du dernier test de rampe affiché au résumé (null : pas de test, ou test trop court). */
    val rampResult = MutableStateFlow<RampResult?>(null)
    val rampApplied = MutableStateFlow(false)
    val rampHrApplied = MutableStateFlow(false)
    /** Jour du dernier test de FTP adopté (epochDay), ou null s'il n'y en a jamais eu. */
    val ftpTestedDay = MutableStateFlow(Graph.prefs.getLong("ftp_tested_day", -1L).takeIf { it >= 0 })

    fun plan(): List<Step> =
        Formats.generate(rideMinutes.value, sessionType.value, intensityScale, ftp.value, rampLevel.value)

    /** Le résumé affiché est celui d'un test de rampe (pas d'évaluation du ressenti : le FTP vient de la mesure). */
    fun isRampSummary() = rideType == SessionType.Ramp

    private fun prepareRamp(sum: RideSummary) {
        rampApplied.value = false
        rampHrApplied.value = false
        rampResult.value = if (rideType == SessionType.Ramp) RampTest.analyze(sum.points) else null
    }

    /** « Adopter » : le FTP mesuré remplace l'estimation et la date du test est gardée. */
    fun applyRampResult() {
        val r = rampResult.value ?: return
        if (rampApplied.value) return
        setFtp(r.ftp)
        ftpAfter.value = ftp.value
        val today = java.time.LocalDate.now().toEpochDay()
        Graph.prefs.edit().putLong("ftp_tested_day", today).apply()
        ftpTestedDay.value = today
        rampApplied.value = true
    }

    /** La FC la plus haute du test devient la FC max (à l'utilisateur de décider si l'effort était vraiment maximal). */
    fun applyRampHrMax() {
        val h = rampResult.value?.peakHr ?: return
        setHrMaxMeasured(h)
        rampHrApplied.value = true
    }

    /** Choix du format par l'utilisateur : l'allègement ne s'applique que si c'est le format recommandé. */
    fun chooseType(t: SessionType) {
        sessionType.value = t
        intensityScale = if (t == recommendation.value.type) recommendation.value.scale else 1.0
    }

    fun openBikeSetup() {
        val rec = Coach.recommend(sessionLog.load())
        recommendation.value = rec
        sessionType.value = rec.type
        intensityScale = rec.scale
        screen.value = Screen.BikeSetup
    }

    // ─── Son : bips de cadence, signal de palier et voix qui annonce et motive ───
    val soundMode = MutableStateFlow(
        com.kadenzo.session.SoundMode.entries.getOrNull(Graph.prefs.getInt("sound_mode2", 1)) ?: com.kadenzo.session.SoundMode.BeepVoice,
    )
    private val metronome = com.kadenzo.session.Metronome(viewModelScope)
    /** Énergie de la voix de l'entraîneur (vitesse de parole pendant les efforts). */
    val energy = MutableStateFlow(
        com.kadenzo.session.SoundEnergy.entries.getOrNull(Graph.prefs.getInt("sound_energy", 1)) ?: com.kadenzo.session.SoundEnergy.Dynamic,
    )
    fun setEnergy(e: com.kadenzo.session.SoundEnergy) {
        energy.value = e
        Graph.prefs.edit().putInt("sound_energy", e.ordinal).apply()
    }

    val voiceLabel = MutableStateFlow(s(R.string.android_default_voice))
    private val voice by lazy {
com.kadenzo.session.Voice(            getApplication(),            { Graph.prefs.getString("tts_choice", null) },            { Graph.prefs.edit().putString("tts_choice", it).apply() },            { voiceLabel.value = it; refreshVoiceUi() },            { energy.value.speed },        )
    }

    /** Force l'initialisation de la synthèse vocale (affichage de la voix choisie dans le profil). */
    val voiceOptions = MutableStateFlow<List<com.kadenzo.session.Voice.Option>>(emptyList())
    val voiceKey = MutableStateFlow<String?>(null)
    val downloadInfo = MutableStateFlow<com.kadenzo.session.GoogleVoice.DownloadInfo?>(null)
    private var downloadWatched = false

    private fun refreshVoiceUi() {
        voiceOptions.value = voice.options()
        voiceKey.value = voice.currentKey
    }

    /** Choisit une voix dans le menu déroulant et la fait entendre. */
    fun selectVoice(key: String) {
        voice.select(key)
        sampleVoice()
    }

    fun prepareVoice() {
        voiceLabel.value = voice.describe()
        refreshVoiceUi()
        if (!downloadWatched) {
            downloadWatched = true
            voice.downloadInfo?.let { flow -> viewModelScope.launch { flow.collect { downloadInfo.value = it } } }
        }
    }

    /** Phrase d'essai : une annonce d'effort, dite avec l'énergie choisie. */
    fun sampleVoice() = say(CoachScript.work(2, 4, 108, 85), interrupt = true)

    /** Essaie la voix française suivante et la mémorise. */
    fun nextVoice() {
        voice.cycle()
        sampleVoice()
    }
    private var lastRideLabel: String? = null
    private val spoken = mutableSetOf<String>()
    private var lastMotivationAt = 0
    private var lastWarning = false

    fun toggleSound() {
        soundMode.value = soundMode.value.next()
        Graph.prefs.edit().putInt("sound_mode2", soundMode.value.ordinal).apply()
        if (soundMode.value.speaks) voice.say(s(R.string.voice_on)) else voice.stop()
    }

    private fun startMetronome() {
        lastRideLabel = null
        spoken.clear(); lastMotivationAt = 0; lastWarning = false
        metronome.start(rpm = { rideState.value.targetCadence }, enabled = { soundMode.value.beeps && screen.value == Screen.BikeRide })
    }

    private fun stopSound() {
        metronome.stop()
        if (soundMode.value.speaks) voice.stop()
    }

    private fun say(p: Phrase, interrupt: Boolean = false) = voice.say(p.text, interrupt, p.intense)

    /** Appelé une fois par seconde : bip de changement de palier, annonces vocales, compte à rebours, motivation. */
    private fun announceStepChange(st: RideState) {
        if (st.starting) return
        if (st.finished) {
            if (soundMode.value.speaks && spoken.add("fin")) say(if (st.aborted) CoachScript.aborted else CoachScript.finished, interrupt = true)
            return
        }
        val mode = soundMode.value
        val changed = lastRideLabel != null && lastRideLabel != st.stepLabel
        if (changed && mode.beeps) metronome.announce(st.isWork)
        if (lastRideLabel != st.stepLabel) {
            lastMotivationAt = st.elapsedS
            if (mode.speaks) stepAnnouncement(st)?.let { say(it, interrupt = true) }
        }
        lastRideLabel = st.stepLabel
        if (!mode.speaks) return

        val rem = st.stepRemainingS
        fun once(key: String, p: Phrase) { if (spoken.add("${st.stepLabel}|$key")) say(p, interrupt = true) }
        when {
            st.isWork && rem == 30 -> once("30", CoachScript.thirty)
            st.isWork && rem == 10 -> once("10", CoachScript.ten)
            st.isWork && rem == 3 -> once("3", CoachScript.countdown)
            !st.isWork && st.stepLabel.startsWith("Récup") && rem == 10 -> once("r10", CoachScript.restSoon)
        }

        // Avertissement de sécurité (une fois à chaque déclenchement)
        val warn = st.warning?.startsWith("FC élevée") == true
        if (warn && !lastWarning) say(CoachScript.hrHigh, interrupt = true)
        lastWarning = warn

        // Motivation : pendant un effort, au plus toutes les 40 secondes, jamais juste avant la fin
        if (st.isWork && !warn && rem > 35 && st.elapsedS - lastMotivationAt >= 40) {
            lastMotivationAt = st.elapsedS
            val onTarget = st.powerW != null && st.targetW > 0 &&
                kotlin.math.abs(st.powerW - st.targetW) <= (st.targetW * 0.05).coerceAtLeast(3.0)
            say(if (onTarget) CoachScript.onTarget else CoachScript.pool.random())
        }
    }

    private fun stepAnnouncement(st: RideState): Phrase? = when {
        st.isWork -> CoachScript.work(st.workDone, st.workTotal, st.targetW, st.targetCadence)
        st.stepLabel.startsWith("Récup") -> CoachScript.rest(st.nextWatts ?: st.targetW)
        st.stepLabel == "Rampe 1" -> CoachScript.rampStart
        st.stepLabel.startsWith("Échauff") && st.stepLabel.contains("1/") -> CoachScript.warmup
        st.stepLabel.startsWith("Retour") -> CoachScript.cooldown
        st.stepLabel.startsWith("Endurance") -> if (st.stepLabel.endsWith(" 1")) CoachScript.enduranceStart else CoachScript.endurance
        else -> null
    }

    fun startRide() {
        val bike = ble.bike.value ?: return
        val steps = plan()
        rideState.value = RideState(totalS = steps.sumOf { it.seconds })
        rideSummary.value = null
        ftpAfter.value = null
        rideRating.value = null
        rideType = sessionType.value
        bikeUpload.value = UploadState.Idle
        rideSteps.value = steps
        rideTrace.value = emptyList()
        rideHrTrace.value = emptyList()
        rideIsDemo.value = false
        rampResult.value = null
        engine = RideEngine(bike, ftp.value, steps, hrMax(), ramp = rideType == SessionType.Ramp) { st ->
            rideState.value = st
            announceStepChange(st)
            if (!st.starting && !st.finished) {
                rideTrace.value = rideTrace.value + (st.powerW ?: 0)
                rideHrTrace.value = rideHrTrace.value + (st.hr ?: rideHrTrace.value.lastOrNull() ?: 0)
            }
        }
        screen.value = Screen.BikeRide
        startMetronome()
        WalkingService.start(getApplication())
    }

    private var rideDemoJob: Job? = null

    /** Séance simulée (sans vélo) pour voir l'écran : démarre au milieu du 2e intervalle, la FC monte jusqu'à la sécurité. */
    fun startRideDemo() {
        val steps = plan()
        val total = steps.sumOf { it.seconds }
        val f = ftp.value
        screen.value = Screen.BikeRide
        rideSteps.value = steps
        rideIsDemo.value = true
        startMetronome()
        // Historique fictif des 10 premières minutes : on suit la cible, avec un peu de bruit.
        rideHrTrace.value = (1 until 620).map { 100 + it * 20 / 620 }   // montée fictive de 100 à 120 bpm
        rideTrace.value = (1 until 620).map { sec ->
            var acc = 0
            var fr = steps.last().fraction
            for (s in steps) { if (sec - 1 < acc + s.seconds) { fr = s.fraction; break }; acc += s.seconds }
            (fr * f).toInt() + (sec % 5) - 2
        }
        rideDemoJob?.cancel()
        rideDemoJob = viewModelScope.launch {
            var t = 620
            var dist = 4300.0
            var reduced = false
            while (isActive && t <= total) {
                var acc = 0; var idx = 0
                for ((i, s) in steps.withIndex()) { if (t - 1 < acc + s.seconds) { idx = i; break }; acc += s.seconds; idx = i }
                val step = steps[idx]
                val hr = (120 + (t - 620) * 0.5).toInt().coerceAtMost(175)
                if (!reduced && sessionType.value != SessionType.Ramp && hr >= (hrMax() * 0.92).toInt()) reduced = true
                val target = ((if (reduced) 0.5 else step.fraction) * f).toInt()
                val speed = 18.0 + (target - 60) * 0.05
                dist += speed / 3.6
                val next = steps.getOrNull(idx + 1)
                rideState.value = RideState(
                    starting = false, elapsedS = t, totalS = total, stepLabel = step.label,
                    stepRemainingS = acc + step.seconds - (t - 1),
                    nextLabel = next?.label, nextWatts = next?.let { (it.fraction * f).toInt() },
                    targetW = target, powerW = target + (t % 5) - 2, cadence = 78 + (t % 7), hr = hr,
                    speedKmh = speed, distanceM = dist,
                    warning = if (reduced) "FC élevée : puissance réduite par sécurité" else null,
                    workDone = steps.take(idx + 1).count { it.isWork }, workTotal = steps.count { it.isWork }, isWork = step.isWork,
                    targetCadence = step.cadence,
                )
                announceStepChange(rideState.value)
                rideTrace.value = rideTrace.value + (target + (t % 5) - 2)
                rideHrTrace.value = rideHrTrace.value + hr
                t++
                delay(1000)
            }
        }
    }

    /** Arrêt d'urgence ou fin voulue : coupe l'effort sur le vélo et passe au résumé. */
    fun stopRide() {
        if (rideDemoJob != null) {   // simulation : pas de vélo, on revient simplement à l'accueil
            rideDemoJob?.cancel(); rideDemoJob = null
            stopSound()
            screen.value = Screen.Home
            return
        }
        engine?.finish(byUser = true)
        endRide()
    }

    private fun endRide() {
        val e = engine ?: return
        stopSound()
        val sum = e.summary()
        if (!rideIsDemo.value && sum.durationS < PendingSession.MIN_DURATION_S) {
            engine = null
            WalkingService.stop(getApplication())
            ble.closeBike()
            deletePending(rideFileId); rideFileId = null
            dropShortSession()
            return
        }
        rideSummary.value = sum
        prepareRamp(sum)
        if (!rideIsDemo.value) {
            val type = rideType
            val id = PendingSession.idFor("bike", sum.start).also { rideFileId = it }
            savePending(id) { PendingSession.bikeToJson(sum, type) }
        } else rideFileId = null
        // Historique des séances (ressenti ajouté ensuite par rateRide) : alimente la recommandation suivante.
        sessionLog.add(LogEntry(java.time.LocalDate.now().toEpochDay(), rideType, -1, sum.safetyTriggered, sum.aborted))
        engine = null
        WalkingService.stop(getApplication())
        screen.value = Screen.BikeSummary
    }

    /** Format de la séance en cours ou terminée (titre Strava, historique). */
    private var rideType = SessionType.Long

    /** Ressenti donné après la séance (pour la description Strava). */
    val rideRating = MutableStateFlow<String?>(null)
    fun rateRide(r: FtpAdapter.Rating) {
        val s = rideSummary.value ?: return
        if (ftpAfter.value != null) return
        val n = FtpAdapter.next(ftp.value, r, s)
        rideRating.value = when (r) {
            FtpAdapter.Rating.Easy -> s(R.string.easy)
            FtpAdapter.Rating.Good -> s(R.string.good)
            FtpAdapter.Rating.Hard -> s(R.string.hard)
            FtpAdapter.Rating.TooHard -> s(R.string.too_hard)
        }
        ftpAfter.value = n
        setFtp(n)
        sessionLog.rateLast(r.ordinal)
    }

    /** Les sorties de vélo sont toujours envoyées comme « sortie virtuelle » (Strava n'y rattache pas de vélo par défaut). */
    private fun bikeSport() = "VirtualRide"


    fun sendRideToStrava() {
        val s = rideSummary.value ?: return
        bikeUpload.value = UploadState.Sending
        viewModelScope.launch {
            bikeUpload.value = try {
                // La description garde une trace du FTP estimé sur Strava (sauvegarde en ligne de ta progression).
                val note = if (rideType == SessionType.Ramp) RampTest.description(s, rampResult.value, ftpAfter.value)
                else Sparkline.description(s, ftpAfter.value, rideRating.value)
                UploadState.Done(strava.upload(BikeTcx.write(s), s(R.string.bike_2, rideType.label.lowercase()), sportType = bikeSport(), description = note))
                    .also { deletePending(rideFileId); rideFileId = null }
            } catch (e: Exception) {
                UploadState.Failed(e.message ?: s(R.string.upload_failed))
            }
        }
    }

    fun closeRide() {
        // Fermer le résumé sans l'envoyer = choix de l'utilisateur : on libère la sauvegarde. (« Retour » de la préparation ne touche à rien.)
        if (screen.value == Screen.BikeSummary) { deletePending(rideFileId); rideFileId = null }
        stopSound()
        ble.closeBike()
        screen.value = Screen.Home
    }

    fun openBikeScreen() { screen.value = Screen.BikeDebug }

    fun closeBikeScreen() {
        ble.closeBike()
        screen.value = Screen.Home
    }

    fun backToStart() {
        deletePending(walkFileId); walkFileId = null
        screen.value = Screen.Home
        summary.value = null
        upload.value = UploadState.Idle
    }
}
