package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cycle_periods")
data class CyclePeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startEpochDay: Long,
    val endEpochDay: Long,
)

@Entity(tableName = "daily_logs")
data class DailyLogEntity(
    @PrimaryKey val epochDay: Long,
    val isPeriodDay: Boolean = false,
    val moodCodesCsv: String = "",
    val symptomCodesCsv: String = "",
    val note: String = "",
    val flowCode: String = "none",
    val waterGlasses: Int = 0,
    val sleepHours: Int = 0,
    val basalTempCelsius: Float? = null,
    val painLevel: Int = 0,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "partner_snapshots")
data class PartnerSnapshotEntity(
    @PrimaryKey val pairCode: String,
    val ownerName: String,
    val cycleDay: Int,
    val cycleLength: Int,
    val periodLength: Int,
    val phaseName: String,
    val daysUntilNextPeriod: Int,
    val daysUntilOvulation: Int,
    val nextPeriodDateLabel: String,
    val moodCodesCsv: String,
    val symptomCodesCsv: String,
    val note: String,
    val lastPeriodAlertAtMillis: Long,
    val syncedAtMillis: Long,
    val painLevel: Int = 0,
)

@Dao
interface CycleDao {
    @Query("SELECT * FROM cycle_periods ORDER BY startEpochDay DESC")
    fun observePeriods(): Flow<List<CyclePeriodEntity>>

    @Query("SELECT * FROM cycle_periods ORDER BY startEpochDay DESC")
    suspend fun getPeriodsOnce(): List<CyclePeriodEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeriod(period: CyclePeriodEntity): Long

    @Query("DELETE FROM cycle_periods WHERE id = :id")
    suspend fun deletePeriodById(id: Long)

    @Query("DELETE FROM cycle_periods")
    suspend fun clearAllPeriods()

    @Query("SELECT * FROM daily_logs ORDER BY epochDay DESC")
    fun observeDailyLogs(): Flow<List<DailyLogEntity>>

    @Query("SELECT * FROM daily_logs WHERE epochDay = :epochDay LIMIT 1")
    suspend fun getDailyLog(epochDay: Long): DailyLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyLog(log: DailyLogEntity)

    @Query("SELECT * FROM partner_snapshots ORDER BY syncedAtMillis DESC LIMIT 1")
    fun observeLatestPartnerSnapshot(): Flow<PartnerSnapshotEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPartnerSnapshot(snapshot: PartnerSnapshotEntity)

    @Query("DELETE FROM partner_snapshots")
    suspend fun clearPartnerSnapshots()
}

@Database(
    entities = [CyclePeriodEntity::class, DailyLogEntity::class, PartnerSnapshotEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class LunaDatabase : RoomDatabase() {
    abstract fun cycleDao(): CycleDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_logs ADD COLUMN flowCode TEXT NOT NULL DEFAULT 'none'")
                db.execSQL("ALTER TABLE daily_logs ADD COLUMN waterGlasses INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_logs ADD COLUMN sleepHours INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_logs ADD COLUMN basalTempCelsius REAL")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_logs ADD COLUMN painLevel INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE partner_snapshots ADD COLUMN painLevel INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
