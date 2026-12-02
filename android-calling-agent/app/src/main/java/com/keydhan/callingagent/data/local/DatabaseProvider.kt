package com.keydhan.callingagent.data.local

import android.content.Context
import androidx.room.Room
import com.keydhan.callingagent.data.CallLogRepository
import com.keydhan.callingagent.data.CustomerRepository

/**
 * Creates and exposes the app's local database and repository instances.
 *
 * The singleton is process-local. Room handles database access safely across
 * app components; callers should perform suspend operations off the main thread.
 */
class DatabaseProvider private constructor(context: Context) {

    private val database: AppDatabase = Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        DATABASE_NAME
    ).build()

    val customerRepository: CustomerRepository =
        RoomCustomerRepository(database.customerDao())

    val callLogRepository: CallLogRepository =
        RoomCallLogRepository(database.callLogDao())

    companion object {
        private const val DATABASE_NAME = "keydhan_calling_agent.db"

        @Volatile
        private var instance: DatabaseProvider? = null

        fun getInstance(context: Context): DatabaseProvider =
            instance ?: synchronized(this) {
                instance ?: DatabaseProvider(context).also { instance = it }
            }
    }
}
