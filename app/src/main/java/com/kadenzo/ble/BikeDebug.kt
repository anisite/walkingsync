package com.kadenzo.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.LocalTime
import java.util.UUID

private fun id16(v: Int) = UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", v))

data class BikeLive(
    val speedKmh: Double? = null,
    val cadenceRpm: Double? = null,
    val powerW: Int? = null,
    val resistance: Int? = null,
    val hr: Int? = null,
    val elapsedS: Int? = null,
    val distanceM: Int? = null,
    val packets: Int = 0,
    val raw: String = "",
)

/**
 * Connexion de diagnostic à un vélo (protocole FTMS) : mesures en direct, capacités, commandes
 * (prise de contrôle, résistance, puissance cible, démarrer / arrêter) et journal complet.
 * Le journal est aussi écrit dans filesDir/bike-log.txt pour pouvoir être relu ensuite.
 */
@SuppressLint("MissingPermission")
class BikeDebug(context: Context, private val device: BluetoothDevice) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var closed = false
    private val ops = ArrayDeque<() -> Unit>()
    private val logFile = File(appContext.filesDir, "bike-log.txt")

    val state = MutableStateFlow(LinkState.Off)
    val live = MutableStateFlow(BikeLive())
    val capabilities = MutableStateFlow("")
    val journal = MutableStateFlow<List<String>>(emptyList())
    /** Plages lues dans l'appareil : résistance (en dixièmes) et puissance (W). */
    val resistanceRange = MutableStateFlow<Pair<Int, Int>?>(null)
    val powerRange = MutableStateFlow<Pair<Int, Int>?>(null)

    private val ftms = id16(0x1826)
    private val dis = id16(0x180A)
    private val cFeature = id16(0x2ACC)
    private val cBike = id16(0x2AD2)
    private val cTraining = id16(0x2AD3)
    private val cResRange = id16(0x2AD6)
    private val cPowRange = id16(0x2AD8)
    private val cControl = id16(0x2AD9)
    private val cStatus = id16(0x2ADA)
    private val cModel = id16(0x2A24)
    private val cFirmware = id16(0x2A26)

    private fun log(s: String) {
        val line = "${LocalTime.now().withNano(0)} $s"
        Log.d("WS-BIKE", s)
        journal.update { (it + line).takeLast(300) }
        runCatching { logFile.appendText(line + "\n") }
    }

    fun connect() {
        runCatching { logFile.writeText("") }
        log("Connexion à ${device.address}…")
        state.value = LinkState.Connecting
        gatt = device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    fun close() {
        closed = true
        handler.removeCallbacksAndMessages(null)
        gatt?.let { it.disconnect(); it.close() }
        gatt = null
        state.value = LinkState.Off
    }

    // ─────────── Commandes (Fitness Machine Control Point) ───────────

    private fun hex(d: ByteArray) = d.joinToString(" ") { "%02x".format(it) }

    private fun sendControl(label: String, data: ByteArray) {
        val g = gatt ?: run { log("✗ pas connecté : $label"); return }
        val c = g.getService(ftms)?.getCharacteristic(cControl) ?: run { log("✗ pas de point de contrôle (2AD9)"); return }
        log("→ $label  [${hex(data)}]")
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            run { c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; c.value = data; g.writeCharacteristic(c) }
        }
        if (!ok) log("✗ écriture refusée par Android (opération déjà en cours ?)")
    }

    fun requestControl() = sendControl("prendre le contrôle", byteArrayOf(0x00))
    fun start() = sendControl("démarrer / reprendre", byteArrayOf(0x07))
    fun stop() = sendControl("arrêter", byteArrayOf(0x08, 0x01))
    fun pause() = sendControl("pause", byteArrayOf(0x08, 0x02))

    /** Résistance cible : niveau « affiché » (la machine reçoit des dixièmes). */
    fun setResistance(level: Int) {
        val v = (level * 10).coerceIn(0, 255)
        sendControl("résistance cible = $level", byteArrayOf(0x04, v.toByte()))
    }

    fun setPower(watts: Int) {
        val w = watts.coerceIn(0, 2000)
        sendControl("puissance cible = $w W", byteArrayOf(0x05, (w and 0xFF).toByte(), ((w shr 8) and 0xFF).toByte()))
    }

    // ─────────── Connexion, services, abonnements ───────────

    private fun next() {
        if (closed) return
        ops.removeFirstOrNull()?.invoke()
    }

    private fun readOp(service: UUID, ch: UUID): () -> Unit = {
        val c = gatt?.getService(service)?.getCharacteristic(ch)
        if (c == null || gatt?.readCharacteristic(c) != true) next()
    }

    private fun subscribeOp(service: UUID, ch: UUID): () -> Unit = {
        val g = gatt
        val c = g?.getService(service)?.getCharacteristic(ch)
        val cccd = c?.getDescriptor(Uuids.CCCD)
        if (g == null || c == null || cccd == null) {
            log("(absent : ${ch.toString().substring(4, 8).uppercase()})"); next()
        } else {
            val indicate = c.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
            val value = if (indicate) BluetoothGattDescriptor.ENABLE_INDICATION_VALUE else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            g.setCharacteristicNotification(c, true)
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(cccd, value)
            else {
                @Suppress("DEPRECATION")
                run { cccd.value = value; g.writeDescriptor(cccd) }
            }
        }
    }

    private fun propsOf(p: Int) = buildString {
        if (p and BluetoothGattCharacteristic.PROPERTY_READ != 0) append("lire ")
        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) append("écrire ")
        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) append("écrire-sans-réponse ")
        if (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) append("notifier ")
        if (p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) append("indiquer ")
    }.trim()

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (closed) return
            if (newState == BluetoothProfile.STATE_CONNECTED) { log("Connecté, lecture des services…"); g.discoverServices() }
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                log("Déconnecté (code $status)"); g.close(); gatt = null; state.value = LinkState.Off
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (closed) return
            log("SERVICES")
            for (s in g.services) {
                log("• ${s.uuid.toString().substring(4, 8).uppercase()}${if (s.uuid.toString().startsWith("0000") && s.uuid.toString().endsWith("-0000-1000-8000-00805f9b34fb")) "" else " (${s.uuid})"}")
                for (c in s.characteristics) log("    ${c.uuid.toString().substring(4, 8).uppercase()}  ${propsOf(c.properties)}")
            }
            if (g.getService(ftms) == null) log("⚠ pas de service FTMS (1826) : cet appareil n'est peut-être pas un vélo standard.")
            ops += readOp(ftms, cFeature)
            ops += readOp(ftms, cResRange)
            ops += readOp(ftms, cPowRange)
            ops += readOp(dis, cModel)
            ops += readOp(dis, cFirmware)
            ops += subscribeOp(ftms, cBike)
            ops += subscribeOp(ftms, cControl)
            ops += subscribeOp(ftms, cStatus)
            ops += subscribeOp(ftms, cTraining)
            ops += { state.value = LinkState.Connected; log("Prêt. Pédale pour voir les mesures."); }
            next()
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (closed) return
            next()
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            if (closed) return
            if (status == BluetoothGatt.GATT_SUCCESS) handleRead(c.uuid, value)
            next()
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (closed) return
            @Suppress("DEPRECATION")
            if (status == BluetoothGatt.GATT_SUCCESS) c.value?.let { handleRead(c.uuid, it) }
            next()
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (!closed) handleChanged(c.uuid, value)
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            if (!closed) c.value?.let { handleChanged(c.uuid, it) }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (!closed && status != BluetoothGatt.GATT_SUCCESS) log("✗ écriture : statut GATT $status")
        }
    }

    // ─────────── Décodage ───────────

    private fun u8(d: ByteArray, i: Int) = d[i].toInt() and 0xFF
    private fun u16(d: ByteArray, i: Int) = u8(d, i) or (u8(d, i + 1) shl 8)
    private fun s16(d: ByteArray, i: Int) = u16(d, i).toShort().toInt()
    private fun u32(d: ByteArray, i: Int) = u16(d, i).toLong() or (u16(d, i + 2).toLong() shl 16)

    private fun handleRead(uuid: UUID, d: ByteArray) {
        when (uuid) {
            cFeature -> if (d.size >= 8) {
                val f = u32(d, 0); val t = u32(d, 4)
                fun yes(bit: Int, v: Long) = if (v and (1L shl bit) != 0L) "oui" else "non"
                capabilities.value = buildString {
                    appendLine("Mesure la cadence : ${yes(1, f)}")
                    appendLine("Niveau de résistance : ${yes(7, f)}")
                    appendLine("Mesure la puissance : ${yes(14, f)}")
                    appendLine("Fréquence cardiaque : ${yes(10, f)}")
                    appendLine("Résistance cible réglable : ${yes(2, t)}")
                    append("Puissance cible réglable : ${yes(3, t)}")
                }
                log("CAPACITÉS  ${capabilities.value.replace("\n", " · ")}  [${hex(d)}]")
            }
            cResRange -> if (d.size >= 6) {
                resistanceRange.value = s16(d, 0) to s16(d, 2)
                log("Plage de résistance : ${s16(d, 0) / 10.0} à ${s16(d, 2) / 10.0} (pas ${u16(d, 4) / 10.0})")
            }
            cPowRange -> if (d.size >= 6) {
                powerRange.value = s16(d, 0) to s16(d, 2)
                log("Plage de puissance réglable : ${s16(d, 0)} à ${s16(d, 2)} W (pas ${u16(d, 4)} W)")
            }
            cModel -> log("Modèle : ${String(d, Charsets.UTF_8).trim { it <= ' ' }}")
            cFirmware -> log("Firmware : ${String(d, Charsets.UTF_8).trim { it <= ' ' }}")
        }
    }

    private fun handleChanged(uuid: UUID, d: ByteArray) {
        when (uuid) {
            cBike -> decodeBike(d)
            cControl -> {
                if (d.size >= 3 && u8(d, 0) == 0x80) {
                    val result = when (u8(d, 2)) {
                        1 -> "OK"; 2 -> "NON SUPPORTÉ"; 3 -> "PARAMÈTRE INVALIDE"; 4 -> "ÉCHEC"; 5 -> "NON AUTORISÉ (prends d'abord le contrôle)"
                        else -> "code ${u8(d, 2)}"
                    }
                    log("← réponse à la commande %02x : $result  [${hex(d)}]".format(u8(d, 1)))
                } else log("← contrôle  [${hex(d)}]")
            }
            cStatus -> log("État machine  [${hex(d)}]")
            cTraining -> log("État entraînement  [${hex(d)}]")
        }
    }

    /** Indoor Bike Data (0x2AD2). La résistance est lue sur 2 octets ; on journalise aussi l'autre hypothèse (1 octet). */
    private fun decodeBike(d: ByteArray) {
        if (d.size < 2) return
        val flags = u16(d, 0)
        var i = 2
        fun has(n: Int) = i + n <= d.size
        var speed: Double? = null; var cadence: Double? = null; var distance: Int? = null
        var resistance: Int? = null; var power: Int? = null; var powerAlt: Int? = null
        var hr: Int? = null; var elapsed: Int? = null

        if (flags and 0x0001 == 0) { if (has(2)) speed = u16(d, i) * 0.01; i += 2 }
        if (flags and 0x0002 != 0) i += 2
        if (flags and 0x0004 != 0) { if (has(2)) cadence = u16(d, i) * 0.5; i += 2 }
        if (flags and 0x0008 != 0) i += 2
        if (flags and 0x0010 != 0) { if (has(3)) distance = u16(d, i) or (u8(d, i + 2) shl 16); i += 3 }
        if (flags and 0x0020 != 0) {
            if (has(2)) resistance = s16(d, i)
            if (flags and 0x0040 != 0 && has(3)) powerAlt = s16(d, i + 1)
            i += 2
        }
        if (flags and 0x0040 != 0) { if (has(2)) power = s16(d, i); i += 2 }
        if (flags and 0x0080 != 0) i += 2
        if (flags and 0x0100 != 0) i += 5
        if (flags and 0x0200 != 0) { if (has(1)) hr = u8(d, i); i += 1 }
        if (flags and 0x0400 != 0) i += 1
        if (flags and 0x0800 != 0) { if (has(2)) elapsed = u16(d, i); i += 2 }

        val n = live.value.packets + 1
        live.value = BikeLive(speed, cadence, power, resistance, hr, elapsed, distance, n, hex(d))
        if (n <= 5 || n % 30 == 0) {
            log(
                "#$n v=${speed?.let { "%.1f".format(it) } ?: "—"} km/h  cad=${cadence?.let { "%.0f".format(it) } ?: "—"}  " +
                    "P=${power ?: "—"} W${if (powerAlt != null && powerAlt != power) " (ou $powerAlt)" else ""}  rés=${resistance ?: "—"}  [${hex(d)}]",
            )
        }
    }
}
