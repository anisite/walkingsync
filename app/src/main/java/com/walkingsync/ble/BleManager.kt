package com.walkingsync.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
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

enum class Kind { Treadmill, HeartRate, Other }

data class Found(val address: String, val name: String, val rssi: Int, val kind: Kind)

@SuppressLint("MissingPermission")
class BleManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val adapter get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    val found = MutableStateFlow<List<Found>>(emptyList())
    val scanning = MutableStateFlow(false)
    val treadmillState = MutableStateFlow(LinkState.Off)
    val treadmillName = MutableStateFlow<String?>(null)
    val hrState = MutableStateFlow(LinkState.Off)
    val hrName = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)

    val treadmill = MutableSharedFlow<TreadmillSample>(extraBufferCapacity = 16)
    val heartRate = MutableStateFlow<Int?>(null)

    private var treadmillLink: GattLink? = null
    private var hrLink: GattLink? = null
    private var pollJob: Job? = null

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, r: ScanResult) {
            val name = r.scanRecord?.deviceName ?: r.device.name ?: return
            val uuids = r.scanRecord?.serviceUuids?.map { it.uuid } ?: emptyList()
            val lower = name.lowercase()
            val kind = when {
                Uuids.FTMS_SERVICE in uuids || Uuids.KS_SERVICE in uuids ||
                    "walkingpad" in lower || lower.startsWith("ks-") || lower.startsWith("kingsmith") -> Kind.Treadmill
                Uuids.HR_SERVICE in uuids || "huawei" in lower || "band" in lower -> Kind.HeartRate
                else -> Kind.Other
            }
            val item = Found(r.device.address, name, r.rssi, kind)
            found.update { list -> (list.filter { it.address != item.address } + item).sortedByDescending { it.rssi } }
        }

        override fun onScanFailed(errorCode: Int) {
            error.value = "Scan Bluetooth impossible (code $errorCode)"
            scanning.value = false
        }
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) { error.value = "Bluetooth désactivé"; return }
        found.value = emptyList()
        scanning.value = true
        scanner.startScan(scanCallback)
        scope.launch { delay(15_000); stopScan() }
    }

    fun stopScan() {
        if (!scanning.value) return
        adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        scanning.value = false
    }

    fun connectTreadmill(address: String, name: String) {
        stopScan()
        treadmillLink?.close()
        val device = adapter.getRemoteDevice(address)
        treadmillName.value = name
        val ks = WalkingPadProtocol()
        var usesKs = false
        treadmillLink = GattLink(
            context, device,
            choose = { services ->
                when {
                    Uuids.FTMS_SERVICE in services -> listOf(Uuids.FTMS_SERVICE to Uuids.FTMS_TREADMILL_DATA)
                    Uuids.KS_SERVICE in services -> { usesKs = true; listOf(Uuids.KS_SERVICE to Uuids.KS_NOTIFY) }
                    else -> { error.value = "Protocole du tapis inconnu : services ${services.joinToString()}"; emptyList() }
                }
            },
            onData = { _, data ->
                if (usesKs) ks.feed(data).forEach { treadmill.tryEmit(it) }
                else Ftms.parse(data)?.let { treadmill.tryEmit(it) }
            },
            onState = { treadmillState.value = it; if (it == LinkState.Off) pollJob?.cancel() },
            onReady = { link, _ ->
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

    fun connectHeartRate(address: String, name: String) {
        stopScan()
        hrLink?.close()
        val device = adapter.getRemoteDevice(address)
        hrName.value = name
        hrLink = GattLink(
            context, device,
            choose = { services ->
                if (Uuids.HR_SERVICE in services) listOf(Uuids.HR_SERVICE to Uuids.HR_MEASUREMENT)
                else { error.value = "Cet appareil ne diffuse pas la FC (active « Diffusion FC » sur la montre)"; emptyList() }
            },
            onData = { _, data -> heartRate.value = HeartRateParser.parse(data) },
            onState = { hrState.value = it; if (it == LinkState.Off) heartRate.value = null },
        ).also { it.connect() }
    }

    fun disconnectTreadmill() { treadmillLink?.close(); treadmillLink = null; treadmillName.value = null }
    fun disconnectHeartRate() { hrLink?.close(); hrLink = null; hrName.value = null }
}
