package com.kadenzo.ble

import com.kadenzo.s

import com.kadenzo.R


import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class Found(val address: String, val name: String, val rssi: Int, val kind: Kind, val reason: String)

@SuppressLint("MissingPermission")
class BleManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val adapter get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private val saved = context.getSharedPreferences("devices", Context.MODE_PRIVATE)

    val found = MutableStateFlow<List<Found>>(emptyList())
    val scanning = MutableStateFlow(false)
    val treadmillState = MutableStateFlow(LinkState.Off)
    val treadmillName = MutableStateFlow<String?>(null)
    /** Référence du module Bluetooth du tapis, lue après connexion (par ex. « WLT8266M »). */
    val treadmillModel = MutableStateFlow<String?>(null)
    val hrState = MutableStateFlow(LinkState.Off)
    val hrName = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)

    val treadmill = MutableSharedFlow<TreadmillSample>(extraBufferCapacity = 16)
    val heartRate = MutableStateFlow<Int?>(null)

    private var treadmillLink: GattLink? = null
    private var hrLink: GattLink? = null
    private var pollJob: Job? = null
    private var treadmillRetry: Job? = null
    private var hrRetry: Job? = null

    /** Appareils « voulus » : on les reconnecte automatiquement s'ils se coupent. */
    private var treadmillWanted: Pair<String, String>? = null
    private var hrWanted: Pair<String, String>? = null

    // ─────────── Scan ───────────

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, r: ScanResult) {
            val real = r.scanRecord?.deviceName ?: r.device.name
            val name = real ?: s(R.string.no_name, r.device.address.takeLast(5))
            val uuids = r.scanRecord?.serviceUuids?.map { it.uuid } ?: emptyList()
            if (Uuids.KS_SERVICE in uuids) {
                Log.d("WS-BLE", "annonce tapis ${r.device.address}: " + r.scanRecord?.bytes?.joinToString("") { "%02x".format(it) })
            }
            val guess = Classifier.classify(real, uuids)
            found.update { list ->
                val old = list.firstOrNull { it.address == r.device.address }
                // Toutes les annonces ne portent pas le nom ni les services : on garde ce qu'on a déjà appris.
                val keepOld = old != null && real == null && guess.kind == Kind.Other
                val item = Found(
                    r.device.address,
                    if (keepOld) old!!.name else name,
                    // Signal lissé pour que la valeur affichée ne saute pas.
                    if (old == null) r.rssi else (old.rssi * 0.7 + r.rssi * 0.3).toInt(),
                    if (keepOld) old!!.kind else guess.kind,
                    if (keepOld) old!!.reason else guess.reason,
                )
                // Ordre stable : un appareil garde sa place (ordre d'apparition). Seul son type peut le faire changer de groupe :
                // tapis et montres d'abord, puis le reste. Surtout pas de tri par signal, qui bouge à chaque annonce.
                val next = if (old == null) list + item else list.map { if (it.address == item.address) item else it }
                next.sortedBy { it.kind.ordinal }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            error.value = s(R.string.bluetooth_scan_failed_code, errorCode)
            scanning.value = false
        }
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) { error.value = s(R.string.bluetooth_is_off); return }
        found.value = emptyList()
        scanning.value = true
        error.value = null
        scanner.startScan(scanCallback)
        scope.launch { delay(30_000); stopScan() }
    }

    fun stopScan() {
        if (!scanning.value) return
        adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        scanning.value = false
    }

    // ─────────── Écran de debug vélo ───────────

    val bike = MutableStateFlow<BikeDebug?>(null)

    fun openBike(address: String) {
        stopScan()
        bike.value?.close()
        val bt = adapter ?: run { error.value = s(R.string.bluetooth_unavailable); return }
        bike.value = BikeDebug(context, bt.getRemoteDevice(address)).also { it.connect() }
    }

    fun closeBike() {
        bike.value?.close()
        bike.value = null
    }

    // ─────────── Inspection d'un appareil (vélo, etc.) ───────────

    val inspectReport = MutableStateFlow<String?>(null)
    private var inspector: GattInspector? = null

    fun inspect(address: String) {
        stopScan()
        inspector?.stop()
        val bt = adapter ?: run { error.value = s(R.string.bluetooth_unavailable); return }
        inspectReport.value = s(R.string.getting_ready)
        inspector = GattInspector(context, bt.getRemoteDevice(address)) { inspectReport.value = it }.also { it.start() }
    }

    fun closeInspector() {
        inspector?.stop(); inspector = null
        inspectReport.value = null
    }

    // ─────────── Mémoire des derniers appareils ───────────

    fun hasSaved() = saved.contains("t_addr") || saved.contains("r_addr") || saved.contains("h_addr")

    /** Reconnecte les derniers appareils utilisés (appelé à l'ouverture de l'app) : la montre, et la machine du sport choisi. */
    fun restoreLast(withTreadmill: Boolean, withRower: Boolean) {
        if (withTreadmill) restoreTreadmill()
        if (withRower) restoreRower()
        if (hrWanted == null) saved.getString("h_addr", null)?.let { addr ->
            hrWanted = addr to (saved.getString("h_name", null) ?: s(R.string.watch))
            openHeartRate()
        }
    }

    private fun decodeName(bytes: ByteArray) = String(bytes, Charsets.UTF_8).trim { it <= ' ' }

    // ─────────── Commandes du tapis ───────────

    /** Vitesse cible (km/h) pour « Démarrer » et les boutons − / +. */
    val targetSpeed = MutableStateFlow(2.0)
    private var usesKsProtocol = false
    private var lastSpeedKmh = 0.0
    /** Vitesse réelle de la bande (km/h), lue sur le tapis même quand la séance est en pause. */
    val beltSpeed = MutableStateFlow(0.0)
    private var lastCommandAt = 0L

    /** Chaque trame du tapis : vitesse réelle, et la cible suit le tapis si on a changé la vitesse sur sa télécommande. */
    private fun onBeltSpeed(kmh: Double) {
        lastSpeedKmh = kmh
        beltSpeed.value = kmh
        // Pendant les secondes qui suivent une commande de l'app, le tapis accélère / ralentit : on ne s'aligne pas dessus.
        if (kmh >= 0.5 && android.os.SystemClock.elapsedRealtime() - lastCommandAt > 6000) {
            val r = Math.round(kmh * 10) / 10.0
            if (kotlin.math.abs(r - targetSpeed.value) >= 0.1) targetSpeed.value = r.coerceIn(0.5, 6.0)
        }
    }
    /** Dernier mode annoncé par le tapis (protocole KingSmith) : 0 auto, 1 manuel, 2 veille ; -1 = inconnu. */
    private var lastKsMode = -1

    private fun sendKs(bytes: ByteArray) = treadmillLink?.write(Uuids.KS_SERVICE, Uuids.KS_WRITE, bytes)
    private fun sendFtms(bytes: ByteArray) =
        treadmillLink?.write(Uuids.FTMS_SERVICE, Uuids.FTMS_CONTROL, bytes, withResponse = true)

    private fun sendSpeed(kmh: Double) {
        if (usesKsProtocol) sendKs(WalkingPadProtocol.speed((kmh * 10).toInt()))
        else sendFtms(FtmsCmd.speed(kmh))
    }

    fun treadmillStart() {
        if (treadmillLink == null) return
        lastCommandAt = android.os.SystemClock.elapsedRealtime()
        val speed = targetSpeed.value
        scope.launch {
            if (usesKsProtocol) {
                // Le tapis bipe à chaque commande acceptée : on n'envoie le mode manuel que s'il n'y est pas déjà.
                if (lastKsMode != 1) { Log.d("WS-BLE", "cmd : mode manuel (mode actuel $lastKsMode)"); sendKs(WalkingPadProtocol.mode(1)); delay(400) }
                Log.d("WS-BLE", "cmd : démarrer"); sendKs(WalkingPadProtocol.start()); delay(800)
            } else {
                sendFtms(FtmsCmd.REQUEST_CONTROL); delay(400)
                sendFtms(FtmsCmd.START); delay(800)
            }
            Log.d("WS-BLE", "cmd : vitesse $speed"); sendSpeed(speed)
        }
    }

    fun treadmillStop() {
        if (treadmillLink == null) return
        lastCommandAt = android.os.SystemClock.elapsedRealtime()
        if (usesKsProtocol) sendKs(WalkingPadProtocol.speed(0)) else sendFtms(FtmsCmd.STOP)
    }

    /** Change la vitesse cible (0,5 → 6 km/h) et l'applique tout de suite si la bande tourne. */
    fun changeTargetSpeed(deltaKmh: Double) {
        lastCommandAt = android.os.SystemClock.elapsedRealtime()
        val next = ((targetSpeed.value + deltaKmh) * 10).toInt() / 10.0
        targetSpeed.value = next.coerceIn(0.5, 6.0)
        if (lastSpeedKmh > 0.0) sendSpeed(targetSpeed.value)
    }

    // ─────────── Tapis ───────────

    fun connectTreadmill(address: String, name: String) {
        stopScan()
        treadmillWanted = address to name
        openTreadmill()
    }

    private fun openTreadmill() {
        val (address, name) = treadmillWanted ?: return
        val bt = adapter ?: run { error.value = s(R.string.bluetooth_unavailable); return }
        treadmillRetry?.cancel(); pollJob?.cancel()
        treadmillLink?.close(notify = false)
        val device = try { bt.getRemoteDevice(address) } catch (e: IllegalArgumentException) { treadmillWanted = null; return }
        treadmillName.value = name
        val ks = WalkingPadProtocol()
        var usesKs = false
        treadmillLink = GattLink(
            context, device,
            choose = { services ->
                when {
                    Uuids.FTMS_SERVICE in services -> { usesKsProtocol = false; listOf(Uuids.FTMS_SERVICE to Uuids.FTMS_TREADMILL_DATA) }
                    Uuids.KS_SERVICE in services -> { usesKs = true; usesKsProtocol = true; listOf(Uuids.KS_SERVICE to Uuids.KS_NOTIFY) }
                    else -> {
                        treadmillWanted = null   // inutile de réessayer : protocole inconnu
                        error.value = s(R.string.unknown_treadmill_protocol_services, services.joinToString())
                        emptyList()
                    }
                }
            },
            onData = { _, data ->
                Log.d("WS-BLE", "tapis data: " + data.joinToString(" ") { "%02x".format(it) })
                // Trame d'état KingSmith : F8 A2 <état bande> <vitesse> <mode> … ; on retient le mode (0 auto, 1 manuel, 2 veille).
                if (usesKs && data.size >= 5 && data[0] == 0xF8.toByte() && data[1] == 0xA2.toByte()) lastKsMode = data[4].toInt() and 0xFF
                if (usesKs) ks.feed(data).forEach { onBeltSpeed(it.speedKmh); treadmill.tryEmit(it) }
                else Ftms.parse(data)?.let { onBeltSpeed(it.speedKmh); treadmill.tryEmit(it) }
            },
            onState = { st ->
                treadmillState.value = st
                if (st == LinkState.Connected) {
                    saved.edit().putString("t_addr", address).putString("t_name", treadmillName.value ?: name).apply()
                }
                if (st == LinkState.Off) { beltSpeed.value = 0.0; pollJob?.cancel(); scheduleTreadmillRetry() }
            },
            onMessage = { error.value = s(R.string.treadmill_2, it) },
            onRead = { uuid, bytes ->
                Log.d("WS-BLE", "tapis lu ${uuid.toString().substring(4, 8)}: '${decodeName(bytes)}' hex=" +
                    bytes.joinToString("") { "%02x".format(it) })
                when (uuid) {
                    Uuids.DEVICE_NAME -> decodeName(bytes).takeIf { it.isNotEmpty() }?.let { full ->
                        Log.d("WS-BLE", "tapis nom complet: $full")
                        treadmillName.value = full
                        treadmillWanted = address to full
                    }
                    Uuids.MODEL_NUMBER -> {
                        Log.d("WS-BLE", "tapis modèle: ${decodeName(bytes)}")
                        treadmillModel.value = decodeName(bytes).takeIf { it.isNotEmpty() }
                    }
                    Uuids.MANUFACTURER -> Log.d("WS-BLE", "tapis fabricant: ${decodeName(bytes)}")
                }
            },
            onReady = { link, _ ->
                treadmillName.value?.let { saved.edit().putString("t_name", it).apply() }
                if (usesKs) {
                    pollJob?.cancel()
                    pollJob = scope.launch {
                        while (isActive) {
                            link.write(Uuids.KS_SERVICE, Uuids.KS_WRITE, WalkingPadProtocol.QUERY)
                            delay(1000)
                        }
                    }
                }
            },
        ).also { it.connect() }
    }

    private fun scheduleTreadmillRetry() {
        if (treadmillWanted == null) return
        treadmillRetry?.cancel()
        treadmillRetry = scope.launch {
            delay(4000)
            if (treadmillWanted != null && treadmillState.value == LinkState.Off) openTreadmill()
        }
    }

    private fun mayConnect() = android.os.Build.VERSION.SDK_INT < 31 ||
        context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Reconnecte le dernier tapis utilisé, s'il y en a un et si le Bluetooth est autorisé. */
    fun restoreTreadmill() {
        if (!mayConnect()) return
        if (treadmillWanted == null) saved.getString("t_addr", null)?.let { addr ->
            treadmillWanted = addr to (saved.getString("t_name", null) ?: s(R.string.treadmill))
            openTreadmill()
        }
    }

    /** Autre sport : coupe le tapis et arrête de le chercher, sans l'oublier (ses erreurs s'afficheraient sur les autres écrans). */
    fun pauseTreadmill() {
        treadmillWanted = null
        treadmillRetry?.cancel(); pollJob?.cancel()
        treadmillLink?.close(notify = false)
        treadmillLink = null
        treadmillState.value = LinkState.Off
        beltSpeed.value = 0.0
        error.value = null
    }

    fun disconnectTreadmill() {
        treadmillWanted = null
        treadmillRetry?.cancel(); pollJob?.cancel()
        treadmillLink?.close()
        treadmillLink = null
        treadmillName.value = null
        treadmillModel.value = null
        saved.edit().remove("t_addr").remove("t_name").apply()
    }

    // ─────────── Rameur (FTMS « Rower Data ») ───────────

    val rowerState = MutableStateFlow(LinkState.Off)
    val rowerName = MutableStateFlow<String?>(null)
    /** Mesures du rameur, une valeur par notification reçue (trames partielles déjà fusionnées). */
    val rower = MutableSharedFlow<RowerSample>(extraBufferCapacity = 16)

    /** Niveaux de force acceptés : lus dans le rameur, 1 à 16 à défaut. */
    val rowerRange = MutableStateFlow(1..16)
    /** Niveau de force actuel ; null tant qu'on ne le connaît pas. */
    val rowerLevel = MutableStateFlow<Int?>(null)
    private var rowerHasControl = false
    private var levelJob: Job? = null
    private var levelSentAt = 0L
    private var levelAnswered = false

    private var rowerLink: GattLink? = null
    private var rowerRetry: Job? = null
    private var rowerWanted: Pair<String, String>? = null

    fun connectRower(address: String, name: String) {
        stopScan()
        error.value = null
        rowerWanted = address to name
        openRower()
    }

    /** Reconnecte le dernier rameur utilisé, s'il y en a un et si le Bluetooth est autorisé. */
    fun restoreRower() {
        if (!mayConnect()) return
        if (rowerWanted == null) saved.getString("r_addr", null)?.let { addr ->
            rowerWanted = addr to (saved.getString("r_name", null) ?: s(R.string.rower))
            openRower()
        }
    }

    private fun openRower() {
        val (address, name) = rowerWanted ?: return
        val bt = adapter ?: run { error.value = s(R.string.bluetooth_unavailable); return }
        rowerRetry?.cancel()
        rowerLink?.close(notify = false)
        val device = try { bt.getRemoteDevice(address) } catch (e: IllegalArgumentException) { rowerWanted = null; return }
        rowerName.value = name
        rowerHasControl = false
        rowerLevel.value = null
        var last: RowerSample? = null
        rowerLink = GattLink(
            context, device,
            choose = { services ->
                if (Uuids.FTMS_SERVICE in services) {
                    listOf(Uuids.FTMS_SERVICE to Uuids.FTMS_ROWER_DATA, Uuids.FTMS_SERVICE to Uuids.FTMS_CONTROL)
                } else {
                    rowerWanted = null   // inutile de réessayer : protocole inconnu
                    error.value = s(R.string.unknown_rower_protocol, services.joinToString())
                    emptyList()
                }
            },
            onData = { uuid, data ->
                Log.d("WS-ROW", "${uuid.toString().substring(4, 8)}: " + data.joinToString(" ") { "%02x".format(it) })
                if (uuid == Uuids.FTMS_CONTROL) onRowerReply(data)
                else FtmsRower.parse(data)?.let { sample ->
                    onRowerLevel(sample.resistance)
                    val merged = sample.over(last); last = merged; rower.tryEmit(merged)
                }
            },
            onState = { st ->
                rowerState.value = st
                if (st == LinkState.Connected) saved.edit().putString("r_addr", address).putString("r_name", rowerName.value ?: name).apply()
                if (st == LinkState.Off) scheduleRowerRetry()
            },
            onMessage = { error.value = s(R.string.rower_error, it) },
            onRead = { uuid, bytes ->
                // Tout ce qui est lu est noté (capacités 2acc, plage de force 2ad6, modèle…) pour pouvoir diagnostiquer.
                Log.d("WS-ROW", "lu ${uuid.toString().substring(4, 8)}: " + bytes.joinToString(" ") { "%02x".format(it) })
                if (uuid == Uuids.FTMS_RESISTANCE_RANGE) FtmsCmd.resistanceRange(bytes)?.let { rowerRange.value = it }
                if (uuid == Uuids.DEVICE_NAME) decodeName(bytes).takeIf { it.isNotEmpty() }?.let { full ->
                    Log.d("WS-ROW", "nom complet: $full")
                    rowerName.value = full
                    rowerWanted = address to full
                }
            },
            onReady = { _, _ -> rowerName.value?.let { saved.edit().putString("r_name", it).apply() } },
        ).also { it.connect() }
    }

    /** Change la force du rameur d'un cran. */
    fun changeRowerResistance(delta: Int) {
        val range = rowerRange.value
        val next = ((rowerLevel.value ?: range.first) + delta).coerceIn(range.first, range.last)
        rowerLevel.value = next
        error.value = null
        levelSentAt = android.os.SystemClock.elapsedRealtime()
        levelJob?.cancel()
        levelJob = scope.launch {
            delay(300)   // plusieurs appuis rapprochés : on n'envoie que le dernier
            val link = rowerLink ?: return@launch
            if (!rowerHasControl) {
                link.write(Uuids.FTMS_SERVICE, Uuids.FTMS_CONTROL, FtmsCmd.REQUEST_CONTROL, withResponse = true)
                rowerHasControl = true
                delay(400)
            }
            Log.d("WS-ROW", "cmd : force $next")
            levelAnswered = false
            link.write(Uuids.FTMS_SERVICE, Uuids.FTMS_CONTROL, FtmsCmd.resistance(next), withResponse = true)
            delay(3000)
            if (!levelAnswered && rowerState.value == LinkState.Connected) {
                rowerHasControl = false
                error.value = s(R.string.rower_no_reply)
            }
        }
    }

    /** Force annoncée par le rameur (réglée sur la machine) : l'affichage la suit, sauf juste après une commande. */
    private fun onRowerLevel(level: Int?) {
        if (level != null && level in rowerRange.value && android.os.SystemClock.elapsedRealtime() - levelSentAt > 5000) rowerLevel.value = level
    }

    /** Réponse du rameur à une commande : 80 <commande> <résultat> (1 = acceptée). */
    private fun onRowerReply(d: ByteArray) {
        if (d.size < 3 || d[0] != 0x80.toByte()) return
        if (d[1] == 0x04.toByte()) levelAnswered = true
        if (d[2] == 1.toByte()) return
        rowerHasControl = false
        if (d[1] == 0x04.toByte()) {
            rowerLevel.value = null
            error.value = s(R.string.rower_refused_level, d[2].toInt())
        }
    }

    private fun scheduleRowerRetry() {
        if (rowerWanted == null) return
        rowerRetry?.cancel()
        rowerRetry = scope.launch {
            delay(4000)
            if (rowerWanted != null && rowerState.value == LinkState.Off) openRower()
        }
    }

    /** Autre sport : coupe le rameur et arrête de le chercher, sans l'oublier. */
    fun pauseRower() {
        rowerWanted = null
        rowerRetry?.cancel()
        rowerLink?.close(notify = false)
        rowerLink = null
        rowerState.value = LinkState.Off
        error.value = null
    }

    fun disconnectRower() {
        pauseRower()
        rowerName.value = null
        saved.edit().remove("r_addr").remove("r_name").apply()
    }

    // ─────────── Montre (fréquence cardiaque) ───────────

    fun connectHeartRate(address: String, name: String) {
        stopScan()
        hrWanted = address to name
        openHeartRate()
    }

    private fun openHeartRate() {
        val (address, name) = hrWanted ?: return
        val bt = adapter ?: run { error.value = s(R.string.bluetooth_unavailable); return }
        hrRetry?.cancel()
        hrLink?.close(notify = false)
        val device = try { bt.getRemoteDevice(address) } catch (e: IllegalArgumentException) { hrWanted = null; return }
        hrName.value = name
        hrLink = GattLink(
            context, device,
            choose = { services ->
                if (Uuids.HR_SERVICE in services) listOf(Uuids.HR_SERVICE to Uuids.HR_MEASUREMENT)
                else {
                    hrWanted = null
                    error.value = s(R.string.this_device_does_not_broadcast)
                    emptyList()
                }
            },
            onData = { _, data -> heartRate.value = HeartRateParser.parse(data) },
            onState = { st ->
                hrState.value = st
                if (st == LinkState.Connected) {
                    saved.edit().putString("h_addr", address).putString("h_name", hrName.value ?: name).apply()
                }
                if (st == LinkState.Off) { heartRate.value = null; scheduleHrRetry() }
            },
            onMessage = { error.value = s(R.string.watch_2, it) },
            onRead = { uuid, bytes ->
                if (uuid == Uuids.DEVICE_NAME) decodeName(bytes).takeIf { it.isNotEmpty() }?.let { full ->
                    Log.d("WS-BLE", "montre nom complet: $full")
                    hrName.value = full
                    hrWanted = address to full
                }
            },
            onReady = { _, _ -> hrName.value?.let { saved.edit().putString("h_name", it).apply() } },
        ).also { it.connect() }
    }

    private fun scheduleHrRetry() {
        if (hrWanted == null) return
        hrRetry?.cancel()
        hrRetry = scope.launch {
            delay(4000)
            if (hrWanted != null && hrState.value == LinkState.Off) openHeartRate()
        }
    }

    fun disconnectHeartRate() {
        hrWanted = null
        hrRetry?.cancel()
        hrLink?.close()
        hrLink = null
        hrName.value = null
        saved.edit().remove("h_addr").remove("h_name").apply()
    }
}
