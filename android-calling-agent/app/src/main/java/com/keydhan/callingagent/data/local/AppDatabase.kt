package com.keydhan.callingagent.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * On-device database for the KeyDhan Calling Agent CRM.
 *
 * Customer and call activity data remain local by default. If entities change,
 * add an explicit Room migration before releasing an upgraded app.
 */
@Database(
    entities = [
        CustomerEntity::class,
        CallLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun customerDao(): CustomerDao

    abstract fun callLogDao(): CallLogDao
}
