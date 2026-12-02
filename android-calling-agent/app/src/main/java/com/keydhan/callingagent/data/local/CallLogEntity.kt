package com.keydhan.callingagent.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.keydhan.callingagent.data.CallLog
import com.keydhan.callingagent.data.CallOutcome
import com.keydhan.callingagent.data.SimSlot

/**
 * Room table for local call metadata.
 *
 * This stores call details and outcomes only. It does not store call audio.
 */
@Entity(
    tableName = "call_logs",
    indices = [
        Index(value = ["customerId"]),
        Index(value = ["startedAtEpochMillis"])
    ]
)
data class CallLogEntity(
    @PrimaryKey
    val id: String,
    val customerId: String,
    val phoneNumber: String,
    val startedAtEpochMillis: Long,
    val endedAtEpochMillis: Long?,
    val durationSeconds: Long?,
    val simSlot: String,
    val outcome: String,
    val notes: String?,
    val createdAtEpochMillis: Long
) {
    fun toDomain(): CallLog = CallLog(
        id = id,
        customerId = customerId,
        phoneNumber = phoneNumber,
        startedAtEpochMillis = startedAtEpochMillis,
        endedAtEpochMillis = endedAtEpochMillis,
        durationSeconds = durationSeconds,
        simSlot = runCatching { SimSlot.valueOf(simSlot) }
            .getOrDefault(SimSlot.UNKNOWN),
        outcome = runCatching { CallOutcome.valueOf(outcome) }
            .getOrDefault(CallOutcome.OTHER),
        notes = notes,
        createdAtEpochMillis = createdAtEpochMillis
    )

    companion object {
        fun fromDomain(callLog: CallLog): CallLogEntity = CallLogEntity(
            id = callLog.id,
            customerId = callLog.customerId,
            phoneNumber = callLog.phoneNumber,
            startedAtEpochMillis = callLog.startedAtEpochMillis,
            endedAtEpochMillis = callLog.endedAtEpochMillis,
            durationSeconds = callLog.durationSeconds,
            simSlot = callLog.simSlot.name,
            outcome = callLog.outcome.name,
            notes = callLog.notes,
            createdAtEpochMillis = callLog.createdAtEpochMillis
        )
    }
}
