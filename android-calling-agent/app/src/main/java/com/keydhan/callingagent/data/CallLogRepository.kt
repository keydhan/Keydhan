package com.keydhan.callingagent.data

import kotlinx.coroutines.flow.Flow

/**
 * Data access contract for call activity history.
 *
 * Implementations should store call metadata locally and must not capture
 * call audio unless a separate, explicit and legally compliant feature is
 * designed and enabled by the user.
 */
interface CallLogRepository {

    /** Observe all call entries, newest first. */
    fun observeCallLogs(): Flow<List<CallLog>>

    /** Observe call entries for a specific customer, newest first. */
    fun observeCallLogsForCustomer(customerId: String): Flow<List<CallLog>>

    /** Find a call entry by its stable local ID. */
    suspend fun getCallLog(callLogId: String): CallLog?

    /** Save a new call entry or update an existing entry. */
    suspend fun saveCallLog(callLog: CallLog)

    /** Remove a call entry by ID. */
    suspend fun deleteCallLog(callLogId: String)
}
