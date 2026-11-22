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
import java.util.UUID

private fun u16(v: Int) = UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", v))

/**
 * Outil de diagnostic : se connecte à un appareil de sport (vélo, par exemple), liste ses services,
 * lit ses capacités FTMS et affiche la puissance reçue pendant 20 secondes.
 * Sert à savoir ce que l'appareil sait faire avant de bâtir des séances dessus.
 */
@SuppressLint("MissingPermission")
class GattInspector(
    context: Context,
    private val device: BluetoothDevice,
    private val onReport: (String) -> Unit,
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val sb = StringBuilder()
    private var gatt: BluetoothGatt? = null
    private var closed = false
    private val ops = ArrayDeque<() -> Unit>()
    private var samples = 0
    private var endScheduled = false

    private val ftms = u16(0x1826)
    private val dis = u16(0x180A)
    private val feature = u16(0x2ACC)
    private val bikeData = u16(0x2AD2)
    private val resistanceRange = u16(0x2AD6)
    private val powerRange = u16(0x2AD8)
    private val model = u16(0x2A24)
    private val firmware = u16(0x2A26)

    private fun line(s: String) {
        sb.appendLine(s)
        Log.d("WS-INSPECT", s)
        handler.post { onReport(sb.toString()) }
    }

    fun start() {
        line("Connexion à ${device.address}…")
        gatt = device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    fun stop() {
        closed = true
        handler.removeCallbacksAndMessages(null)
        gatt?.let { it.disconnect(); it.close() }
        gatt = null
    }

    private fun short(u: UUID): String {
        val s = u.toString()
        return if (s.endsWith("-0000-1000-8000-00805f9b34fb") && s.startsWith("0000")) s.substring(4, 8).uppercase() else s
    }

    private fun props(p: Int): String = buildString {
        if (p and BluetoothGattCharacteristic.PROPERTY_READ != 0) append("lire ")
        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) append("écrire ")
        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) append("écrire-sans-réponse ")
        if (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) append("notifier ")
        if (p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) append("indiquer ")
    }.trim()

    private fun next() {
        if (closed) return
        val op = ops.removeFirstOrNull()
        if (op != null) { op(); return }
        if (!endScheduled) {
            endScheduled = true
            handler.postDelayed({ line("— Fin du relevé. —"); stop() }, 20_000)
        }
    }

    private fun readOp(service: UUID, ch: UUID, mandatory: Boolean) = {
        val c = gatt?.getService(service)?.getCharacteristic(ch)
        if (c == null || gatt?.readCharacteristic(c) != true) {
            if (mandatory) line("(absent) ${short(ch)}")
            next()
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (closed) return
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                line("Connecté, lecture des services…"); g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                line("Déconnecté (code $status)."); g.close(); gatt = null; closed = true
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (closed) return
            line("")
            line("SERVICES")
            for (s in g.services) {
                line("• ${short(s.uuid)}")
                for (c in s.characteristics) line("    ${short(c.uuid)}  ${props(c.properties)}")
            }
            line("")
            ops += readOp(ftms, feature, true)
            ops += readOp(ftms, resistanceRange, false)
            ops += readOp(ftms, powerRange, false)
            ops += readOp(dis, model, false)
            ops += readOp(dis, firmware, false)
            ops += {
                line("")
                line("PÉDALE MAINTENANT : relevé de la puissance pendant 20 s")
                val c = g.getService(ftms)?.getCharacteristic(bikeData)
                val cccd = c?.getDescriptor(Uuids.CCCD)
                if (c == null || cccd == null) { line("(pas de données de vélo FTMS 2AD2)"); next() }
                else {
                    g.setCharacteristicNotification(c, true)
                    if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    else {
                        @Suppress("DEPRECATION")
                        run { cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(cccd) }
                    }
                }
            }
            next()
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (closed) return
            next()
        }

        // API 33+
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            if (closed) return
            if (status == BluetoothGatt.GATT_SUCCESS) handleRead(c.uuid, value)
            next()
        }

        // API < 33
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (closed) return
            @Suppress("DEPRECATION")
            if (status == BluetoothGatt.GATT_SUCCESS) c.value?.let { handleRead(c.uuid, it) }
            next()
        }

        // API 33+
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (!closed && c.uuid == bikeData) decodeBike(value)
        }

        // API < 33
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            if (!closed && c.uuid == bikeData) c.value?.let { decodeBike(it) }
        }
    }

    private fun u8(d: ByteArray, i: Int) = d[i].toInt() and 0xFF
    private fun u16(d: ByteArray, i: Int) = u8(d, i) or (u8(d, i + 1) shl 8)
    private fun s16(d: ByteArray, i: Int) = u16(d, i).toShort().toInt()
    private fun u32(d: ByteArray, i: Int) = u16(d, i).toLong() or (u16(d, i + 2).toLong() shl 16)
    private fun hex(d: ByteArray) = d.joinToString(" ") { "%02x".format(it) }

    private fun handleRead(uuid: UUID, d: ByteArray) {
        when (uuid) {
            feature -> if (d.size >= 8) {
                val f = u32(d, 0); val t = u32(d, 4)
                fun yes(mask: Long, bits: Long) = if (bits and mask != 0L) "oui" else "non"
                line("CAPACITÉS (FTMS)")
                line("  Mesure la cadence : ${yes(1L shl 1, f)}")
                line("  Niveau de résistance : ${yes(1L shl 7, f)}")
                line("  Mesure la puissance : ${yes(1L shl 14, f)}")
                line("  Fréquence cardiaque : ${yes(1L shl 10, f)}")
                line("  Réglage de la résistance cible : ${yes(1L shl 2, t)}")
                line("  Réglage de la puissance cible : ${yes(1L shl 3, t)}")
                line("  brut: ${hex(d)}")
            }
            resistanceRange -> if (d.size >= 6)
                line("Plage de résistance : ${s16(d, 0) / 10.0} à ${s16(d, 2) / 10.0} (pas ${u16(d, 4) / 10.0})")
            powerRange -> if (d.size >= 6)
                line("Plage de puissance réglable : ${s16(d, 0)} à ${s16(d, 2)} W (pas ${u16(d, 4)} W)")
            model -> line("Modèle : ${String(d, Charsets.UTF_8).trim { it <= ' ' }}")
            firmware -> line("Firmware : ${String(d, Charsets.UTF_8).trim { it <= ' ' }}")
        }
    }

    /** Décode « Indoor Bike Data » (0x2AD2). La taille du champ de résistance est incertaine : on affiche les deux lectures. */
    private fun decodeBike(d: ByteArray) {
        if (d.size < 2) return
        samples++
        if (samples > 12 && samples % 5 != 0) return
        val flags = u16(d, 0)
        var i = 2
        var speed: Double? = null
        var cadence: Double? = null
        if (flags and 0x0001 == 0) { if (d.size >= i + 2) speed = u16(d, i) * 0.01; i += 2 }
        if (flags and 0x0002 != 0) i += 2
        if (flags and 0x0004 != 0) { if (d.size >= i + 2) cadence = u16(d, i) * 0.5; i += 2 }
        if (flags and 0x0008 != 0) i += 2
        if (flags and 0x0010 != 0) i += 3
        val hasRes = flags and 0x0020 != 0
        val hasPower = flags and 0x0040 != 0
        fun powerAt(pos: Int) = if (hasPower && d.size >= pos + 2) "${s16(d, pos)} W" else "—"
        val powerA = powerAt(if (hasRes) i + 2 else i)      // résistance sur 2 octets
        val powerB = powerAt(if (hasRes) i + 1 else i)      // résistance sur 1 octet
        line(
            "v=${speed?.let { "%.1f km/h".format(it) } ?: "—"}  cadence=${cadence?.let { "%.0f tr/min".format(it) } ?: "—"}  " +
                "puissance=$powerA" + (if (hasRes && powerA != powerB) " (ou $powerB)" else "") + "   [${hex(d)}]",
        )
    }
}
