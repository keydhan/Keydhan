package com.keydhan.callingagent.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LeadDao {
    @Query("SELECT * FROM leads ORDER BY updatedAt DESC")
    fun observeLeads(): Flow<List<LeadEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(lead: LeadEntity)
    @Query("SELECT * FROM leads WHERE leadId = :id LIMIT 1")
    suspend fun get(id: String): LeadEntity?

    @Query("SELECT * FROM leads WHERE mobile = :mobile LIMIT 1")
    suspend fun findByMobile(mobile: String): LeadEntity?
    @Query("SELECT * FROM leads ORDER BY updatedAt DESC")
    suspend fun getAll(): List<LeadEntity>
}

@Dao
interface CallHistoryDao {
    @Query("SELECT * FROM call_history ORDER BY callAt DESC")
    fun observeCalls(): Flow<List<CallHistoryEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun append(call: CallHistoryEntity)
    @Update
    suspend fun update(call: CallHistoryEntity)
    @Query("SELECT * FROM call_history ORDER BY callAt DESC")
    suspend fun getAll(): List<CallHistoryEntity>
}

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM knowledge_entries WHERE approved = 1 ORDER BY createdAt DESC")
    fun approvedEntries(): Flow<List<KnowledgeEntryEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entry: KnowledgeEntryEntity)
    @Query("SELECT * FROM knowledge_entries ORDER BY createdAt DESC")
    suspend fun getAll(): List<KnowledgeEntryEntity>
}

@Database(entities = [LeadEntity::class, CallHistoryEntity::class, KnowledgeEntryEntity::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun leads(): LeadDao
    abstract fun calls(): CallHistoryDao
    abstract fun knowledge(): KnowledgeDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE leads ADD COLUMN customerId TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE leads ADD COLUMN address TEXT NOT NULL DEFAULT ''")
            }
        }
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE leads ADD COLUMN customFields TEXT NOT NULL DEFAULT '{}' ")
            }
        }
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE leads ADD COLUMN source TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE leads ADD COLUMN ownerId TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE leads ADD COLUMN priority TEXT NOT NULL DEFAULT 'Warm'")
                database.execSQL("ALTER TABLE leads ADD COLUMN loanAmount REAL NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE leads ADD COLUMN businessType TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE leads ADD COLUMN businessVintageMonths INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE leads ADD COLUMN city TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE leads ADD COLUMN state TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE leads ADD COLUMN pinCode TEXT NOT NULL DEFAULT ''")
                database.execSQL("ALTER TABLE leads ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                database.execSQL("UPDATE leads SET createdAt = updatedAt WHERE createdAt = 0")
            }
        }
        @Volatile private var INSTANCE: AppDatabase? = null
        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "keydhan_crm.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build().also { INSTANCE = it }
        }
    }
}
