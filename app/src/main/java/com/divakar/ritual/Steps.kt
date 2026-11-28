package com.divakar.ritual

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.AggregateRecordsRequest
import android.health.connect.AggregateRecordsResponse
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.StepsRecord
import android.os.OutcomeReceiver
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

const val READ_STEPS = "android.permission.health.READ_STEPS"

fun hasSteps(c: Context) = c.checkSelfPermission(READ_STEPS) == PackageManager.PERMISSION_GRANTED

/** Today's steps from Android's own Health Connect; null result is simply not reported. */
fun readSteps(c: Context, onResult: (Long) -> Unit) {
    if (!hasSteps(c)) return
    runCatching {
        val manager = c.getSystemService(HealthConnectManager::class.java) ?: return
        val range = TimeInstantRangeFilter.Builder()
            .setStartTime(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant())
            .setEndTime(Instant.now()).build()
        val request = AggregateRecordsRequest.Builder<Long>(range)
            .addAggregationType(StepsRecord.STEPS_COUNT_TOTAL).build()
        manager.aggregate(request, c.mainExecutor,
            object : OutcomeReceiver<AggregateRecordsResponse<Long>, HealthConnectException> {
                override fun onResult(r: AggregateRecordsResponse<Long>) {
                    r.get(StepsRecord.STEPS_COUNT_TOTAL)?.let(onResult)
                }
                override fun onError(e: HealthConnectException) {}
            })
    }
}
