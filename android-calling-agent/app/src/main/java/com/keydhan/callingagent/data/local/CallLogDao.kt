package com.keydhan.callingagent.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CallLogDao {

    @Query("SELECT * FROM call_logs ORDER BY startedAtEpochMillis DESC")
    fun observeAll(): Flow<List<CallLogEntity>>

    @Query(
        """
        SELECT * FROM call_logs
        WHERE customerId = :customerId
        ORDER BY startedAtEpochMillis DESC
        """
    )
    fun observeForCustomer(customerId: String): Flow<List<CallLogEntity>>

    @Query("SELECT * FROM call_logs WHERE id = :callLogId LIMIT 1")
    suspend fun findById(callLogId: String): CallLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(callLog: CallLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(callLogs: List<CallLogEntity>)

    @Query("DELETE FROM call_logs WHERE id = :callLogId")
    suspend fun deleteById(callLogId: String)

    @Query("DELETE FROM call_logs WHERE customerId = :customerId")
    suspend fun deleteForCustomer(customerId: String)

    @Query("SELECT COUNT(*) FROM call_logs")
    fun observeCount(): Flow<Int>
}
