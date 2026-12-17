package com.platelog.offline.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "plates", indices = [Index("createdAt")])
data class PlateRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Two leading digits, ASCII digits. */
    val plateFirstDigits: String,
    /** One Persian plate letter (e.g. "ب", "الف"). */
    val plateLetter: String,
    /** Three digits, ASCII digits. */
    val plateLastDigits: String,
    /** Two-digit region / city code, ASCII digits. */
    val regionCode: String,
    val vehicleModel: String?,
    val vehicleColor: String?,
    val originalImagePath: String?,
    val croppedPlateImagePath: String?,
    /** Display text, Persian digits, e.g. "۱۲ ب ۳۴۵ ایران ۳۸". */
    val recognizedPlateText: String,
    /** "Manual", "Automatic" or "Voice". */
    val registrationMethod: String,
    /** Epoch millis (device clock). */
    val createdAt: Long,
    /** Jalali date "YYYY/MM/DD" in ASCII digits (converted to Persian digits on display). */
    val createdAtJalali: String,
    /** Voice recording (WAV, private storage) or null. */
    val audioPath: String? = null,
    /** True while the plate still has to be checked by the user (incomplete or uncertain voice result). */
    @ColumnInfo(defaultValue = "0") val needsReview: Boolean = false,
    /** What the speech recogniser heard (for review), or null. */
    val heardText: String? = null
)

@Dao
interface PlateDao {
    @Insert
    suspend fun insert(record: PlateRecord): Long

    @Update
    suspend fun update(record: PlateRecord)

    @Delete
    suspend fun delete(record: PlateRecord)

    @Query("SELECT * FROM plates ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PlateRecord>>

    @Query("SELECT * FROM plates WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PlateRecord?

    @Query("SELECT * FROM plates ORDER BY createdAt ASC")
    suspend fun getAllOnce(): List<PlateRecord>

    @Query("SELECT * FROM plates WHERE createdAt BETWEEN :from AND :to ORDER BY createdAt ASC")
    suspend fun getRange(from: Long, to: Long): List<PlateRecord>

    @Query("SELECT COUNT(*) FROM plates")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM plates WHERE createdAt BETWEEN :from AND :to")
    suspend fun countRange(from: Long, to: Long): Int

    @Query("DELETE FROM plates WHERE createdAt BETWEEN :from AND :to")
    suspend fun deleteRange(from: Long, to: Long): Int

    @Query("DELETE FROM plates")
    suspend fun deleteAll(): Int
}

@Database(entities = [PlateRecord::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun plateDao(): PlateDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /** v1 -> v2: voice recordings and the "needs review" flag. Existing records are kept. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plates ADD COLUMN audioPath TEXT")
                db.execSQL("ALTER TABLE plates ADD COLUMN needsReview INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE plates ADD COLUMN heardText TEXT")
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "plates.db"
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
