package com.keydhan.callingagent.data.local

import com.keydhan.callingagent.data.CallLog
import com.keydhan.callingagent.data.CallLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Room-backed implementation of call history storage.
 * Stores call metadata and outcomes locally; it does not record audio.
 */
class RoomCallLogRepository(
    private val callLogDao: CallLogDao
) : CallLogRepository {

    override fun observeCallLogs(): Flow<List<CallLog>> =
        callLogDao.observeAll().map { entities ->
            entities.map(CallLogEntity::toDomain)
        }

    override fun observeCallLogsForCustomer(customerId: String): Flow<List<CallLog>> =
        callLogDao.observeForCustomer(customerId).map { entities ->
            entities.map(CallLogEntity::toDomain)
        }

    override suspend fun getCallLog(callLogId: String): CallLog? =
        callLogDao.findById(callLogId)?.toDomain()

    override suspend fun saveCallLog(callLog: CallLog) {
        callLogDao.insertOrReplace(CallLogEntity.fromDomain(callLog))
    }

    override suspend fun deleteCallLog(callLogId: String) {
        callLogDao.deleteById(callLogId)
    }
}
