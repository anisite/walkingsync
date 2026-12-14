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
import android.util.Log
import java.util.UUID

enum class LinkState { Off, Connecting, Connected }

/**
 * Une connexion GATT : se connecte, découvre les services, s'abonne aux notifications
 * choisies par [choose], lit le nom complet / modèle de l'appareil, puis remonte les données.
 */
@SuppressLint("MissingPermission")
class GattLink(
    context: Context,
    private val device: BluetoothDevice,
    /** Reçoit les services trouvés, renvoie les (service, caractéristique) à écouter. */
    private val choose: (List<UUID>) -> List<Pair<UUID, UUID>>,
    private val onData: (UUID, ByteArray) -> Unit,
    private val onState: (LinkState) -> Unit,
    private val onReady: (GattLink, List<UUID>) -> Unit = { _, _ -> },
    private val onMessage: (String) -> Unit = {},
    /** Valeur lue (nom complet, modèle, fabricant). */
    private val onRead: (UUID, ByteArray) -> Unit = { _, _ -> },
) {
    private val appContext = context.applicationContext
    private var gatt: BluetoothGatt? = null
    private var closed = false
    private val pending = ArrayDeque<Pair<UUID, UUID>>()
    private val reads = ArrayDeque<Pair<UUID, UUID>>()
    private var services: List<UUID> = emptyList()

    fun connect() {
        onState(LinkState.Connecting)
        gatt = device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    /** [notify] = false quand on remplace simplement cette connexion par une autre. */
    fun close(notify: Boolean = true) {
        closed = true
        gatt?.let { it.disconnect(); it.close() }
        gatt = null
        if (notify) onState(LinkState.Off)
    }

    fun write(service: UUID, characteristic: UUID, data: ByteArray, withResponse: Boolean = false) {
        val g = gatt ?: return
        val c = g.getService(service)?.getCharacteristic(characteristic) ?: return
        val type = if (withResponse) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, data, type)
        } else {
            @Suppress("DEPRECATION")
            run {
                c.writeType = type
                c.value = data
                g.writeCharacteristic(c)
            }
        }
    }

    private fun subscribeNext(g: BluetoothGatt) {
        val next = pending.removeFirstOrNull()
        if (next == null) {
            reads.clear()
            reads.add(Uuids.GAP_SERVICE to Uuids.DEVICE_NAME)
            reads.add(Uuids.DIS_SERVICE to Uuids.MODEL_NUMBER)
            reads.add(Uuids.DIS_SERVICE to Uuids.MANUFACTURER)
            reads.add(Uuids.FTMS_SERVICE to Uuids.FTMS_RESISTANCE_RANGE)
            reads.add(Uuids.FTMS_SERVICE to Uuids.FTMS_FEATURE)
            // Autres champs « Device Information » : numéro de série, révisions matérielle / logicielle…
            for (id in listOf(0x2A23, 0x2A25, 0x2A26, 0x2A27, 0x2A28)) {
                reads.add(Uuids.DIS_SERVICE to UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", id)))
            }
            readNext(g)
            return
        }
        val c = g.getService(next.first)?.getCharacteristic(next.second)
        val cccd = c?.getDescriptor(Uuids.CCCD)
        if (c == null || cccd == null) { subscribeNext(g); return }
        g.setCharacteristicNotification(c, true)
        // Certaines caractéristiques (le point de contrôle FTMS) répondent par « indication » et non par « notification ».
        val indicate = c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY == 0 &&
            c.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
        val enable = if (indicate) BluetoothGattDescriptor.ENABLE_INDICATION_VALUE else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(cccd, enable)
        } else {
            @Suppress("DEPRECATION")
            run {
                cccd.value = enable
                g.writeDescriptor(cccd)
            }
        }
    }

    private fun readNext(g: BluetoothGatt) {
        val next = reads.removeFirstOrNull()
        if (next == null) {
            onState(LinkState.Connected)
            onReady(this, services)
            return
        }
        val c = g.getService(next.first)?.getCharacteristic(next.second)
        if (c == null || !g.readCharacteristic(c)) readNext(g)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (closed) return
            Log.d("WS-BLE", "${device.address} state=$newState status=$status")
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (status != 0) onMessage("Connexion impossible ou perdue (code $status)")
                g.close()
                if (gatt === g) gatt = null
                onState(LinkState.Off)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (closed) return
            services = g.services.map { it.uuid }
            Log.d("WS-BLE", "${device.address} services=$services")
            pending.clear()
            pending.addAll(choose(services))
            if (pending.isEmpty()) { close(); return }
            subscribeNext(g)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (closed) return
            subscribeNext(g)
        }

        // API 33+
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            if (closed) return
            if (status == BluetoothGatt.GATT_SUCCESS) onRead(c.uuid, value)
            readNext(g)
        }

        // API < 33
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (closed) return
            @Suppress("DEPRECATION")
            if (status == BluetoothGatt.GATT_SUCCESS) c.value?.let { onRead(c.uuid, it) }
            readNext(g)
        }

        // API 33+
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (closed) return
            onData(c.uuid, value)
        }

        // API < 33
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (closed) return
            @Suppress("DEPRECATION")
            c.value?.let { onData(c.uuid, it) }
        }
    }
}
