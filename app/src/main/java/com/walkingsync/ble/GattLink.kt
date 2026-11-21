package com.walkingsync.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import java.util.UUID

enum class LinkState { Off, Connecting, Connected }

/**
 * Une connexion GATT : se connecte, découvre les services, s'abonne aux notifications
 * choisies par [choose], et remonte les données brutes.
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
) {
    private val appContext = context.applicationContext
    private var gatt: BluetoothGatt? = null
    private val pending = ArrayDeque<Pair<UUID, UUID>>()
    private var services: List<UUID> = emptyList()

    fun connect() {
        onState(LinkState.Connecting)
        gatt = device.connectGatt(appContext, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    fun close() {
        gatt?.let { it.disconnect(); it.close() }
        gatt = null
        onState(LinkState.Off)
    }

    fun write(service: UUID, characteristic: UUID, data: ByteArray) {
        val g = gatt ?: return
        val c = g.getService(service)?.getCharacteristic(characteristic) ?: return
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, data, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
        } else {
            @Suppress("DEPRECATION")
            run {
                c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                c.value = data
                g.writeCharacteristic(c)
            }
        }
    }

    private fun subscribeNext(g: BluetoothGatt) {
        val next = pending.removeFirstOrNull()
        if (next == null) {
            onState(LinkState.Connected)
            onReady(this, services)
            return
        }
        val c = g.getService(next.first)?.getCharacteristic(next.second)
        val cccd = c?.getDescriptor(Uuids.CCCD)
        if (c == null || cccd == null) { subscribeNext(g); return }
        g.setCharacteristicNotification(c, true)
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            @Suppress("DEPRECATION")
            run {
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                g.writeDescriptor(cccd)
            }
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                g.close()
                if (gatt === g) gatt = null
                onState(LinkState.Off)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            services = g.services.map { it.uuid }
            pending.clear()
            pending.addAll(choose(services))
            if (pending.isEmpty()) { close(); return }
            subscribeNext(g)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            subscribeNext(g)
        }

        // API 33+
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            onData(c.uuid, value)
        }

        // API < 33
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            c.value?.let { onData(c.uuid, it) }
        }
    }
}
