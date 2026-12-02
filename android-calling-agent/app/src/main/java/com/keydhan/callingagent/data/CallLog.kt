package com.keydhan.callingagent.data

/**
 * A single call activity associated with a customer.
 *
 * The app records call metadata and the user's selected outcome. It does not
 * record or store call audio.
 */
data class CallLog(
    val id: String,
    val customerId: String,
    val phoneNumber: String,
    val startedAtEpochMillis: Long,
    val endedAtEpochMillis: Long? = null,
    val durationSeconds: Long? = null,
    val simSlot: SimSlot = SimSlot.UNKNOWN,
    val outcome: CallOutcome = CallOutcome.NO_ANSWER,
    val notes: String? = null,
    val createdAtEpochMillis: Long = System.currentTimeMillis()
) {
    init {
        require(id.isNotBlank()) { "Call log id cannot be blank" }
        require(customerId.isNotBlank()) { "Customer id cannot be blank" }
        require(phoneNumber.isNotBlank()) { "Phone number cannot be blank" }
        require(startedAtEpochMillis >= 0L) { "Start time cannot be negative" }
        require(endedAtEpochMillis == null || endedAtEpochMillis >= startedAtEpochMillis) {
            "End time cannot be earlier than start time"
        }
        require(durationSeconds == null || durationSeconds >= 0L) {
            "Call duration cannot be negative"
        }
    }
}

enum class SimSlot {
    SIM_1,
    SIM_2,
    UNKNOWN
}

enum class CallOutcome {
    CONNECTED,
    NO_ANSWER,
    BUSY,
    SWITCHED_OFF,
    CALLBACK_REQUESTED,
    INTERESTED,
    NOT_INTERESTED,
    FOLLOW_UP_REQUIRED,
    WRONG_NUMBER,
    OTHER
}
