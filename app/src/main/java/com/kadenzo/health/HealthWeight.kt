package com.kadenzo.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant

/** Lit le dernier poids et la dernière taille enregistrés dans Health Connect (la base de santé que Google Health utilise). */
class HealthWeight(private val context: Context) {
    private val weightPermission = HealthPermission.getReadPermission(WeightRecord::class)
    private val heightPermission = HealthPermission.getReadPermission(HeightRecord::class)
    private val heightWritePermission = HealthPermission.getWritePermission(HeightRecord::class)
    private val weightWritePermission = HealthPermission.getWritePermission(WeightRecord::class)
    val permissions = setOf(weightPermission, heightPermission, heightWritePermission, weightWritePermission)

    val available: Boolean get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    private suspend fun granted(): Set<String> =
        if (available) client.permissionController.getGrantedPermissions() else emptySet()

    suspend fun hasWeightPermission() = weightPermission in granted()
    suspend fun hasHeightPermission() = heightPermission in granted()
    suspend fun hasHeightWritePermission() = heightWritePermission in granted()
    suspend fun hasWeightWritePermission() = weightWritePermission in granted()

    /** Enregistre une nouvelle mesure de poids (kg) dans Health Connect. */
    suspend fun writeWeightKg(kg: Double) {
        val now = Instant.now()
        client.insertRecords(
            listOf(
                WeightRecord(
                    time = now,
                    zoneOffset = java.time.ZoneId.systemDefault().rules.getOffset(now),
                    weight = androidx.health.connect.client.units.Mass.kilograms(kg),
                ),
            ),
        )
    }
    suspend fun hasAllPermissions() = granted().containsAll(permissions)

    /** Enregistre une nouvelle mesure de taille (cm) dans Health Connect. */
    suspend fun writeHeightCm(cm: Double) {
        val now = Instant.now()
        client.insertRecords(
            listOf(
                HeightRecord(
                    time = now,
                    zoneOffset = java.time.ZoneId.systemDefault().rules.getOffset(now),
                    height = androidx.health.connect.client.units.Length.meters(cm / 100.0),
                ),
            ),
        )
    }

    /** Dernier poids (kg) et sa date, ou null s'il n'y en a pas. */
    suspend fun latestWeight(): Pair<Double, Instant>? {
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = WeightRecord::class,
                timeRangeFilter = TimeRangeFilter.before(Instant.now().plusSeconds(3600)),
                ascendingOrder = false,
                pageSize = 1,
            ),
        )
        val rec = response.records.firstOrNull() ?: return null
        return rec.weight.inKilograms to rec.time
    }

    /** Dernière taille (cm) et sa date, ou null s'il n'y en a pas. */
    suspend fun latestHeightCm(): Pair<Double, Instant>? {
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = HeightRecord::class,
                timeRangeFilter = TimeRangeFilter.before(Instant.now().plusSeconds(3600)),
                ascendingOrder = false,
                pageSize = 1,
            ),
        )
        val rec = response.records.firstOrNull() ?: return null
        return rec.height.inMeters * 100.0 to rec.time
    }
}
