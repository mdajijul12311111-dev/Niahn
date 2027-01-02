package com.example.multiagent.security

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "security_audit_logs")
data class SecurityAuditEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long = System.currentTimeMillis(),
  val source: String,
  val message: String,
  val severity: String,
  val personaTag: String? = null,
)

@Entity(tableName = "telemetry_samples")
data class TelemetrySampleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long = System.currentTimeMillis(),
  val latencyMs: Long,
  val succeeded: Boolean,
  val source: String,
  val isLoopTrigger: Boolean = false,
)

@Dao
interface SecurityAuditDao {
  @Query("SELECT * FROM security_audit_logs ORDER BY timestampMs DESC")
  fun getAllLogs(): Flow<List<SecurityAuditEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLog(log: SecurityAuditEntity)

  @Query("DELETE FROM security_audit_logs")
  suspend fun clearLogs()
}

@Dao
interface TelemetrySampleDao {
  @Query("SELECT * FROM telemetry_samples ORDER BY timestampMs DESC LIMIT :limit")
  suspend fun getRecentSamples(limit: Int = 200): List<TelemetrySampleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSample(sample: TelemetrySampleEntity)

  @Query(
    "DELETE FROM telemetry_samples WHERE id NOT IN " +
      "(SELECT id FROM telemetry_samples ORDER BY timestampMs DESC LIMIT :keepCount)"
  )
  suspend fun pruneOldSamples(keepCount: Int = 200)

  @Query("DELETE FROM telemetry_samples")
  suspend fun clearSamples()
}

@Database(
  entities = [SecurityAuditEntity::class, TelemetrySampleEntity::class],
  version = 2,
  exportSchema = false,
)
abstract class SecurityAuditDatabase : RoomDatabase() {
  abstract fun securityAuditDao(): SecurityAuditDao
  abstract fun telemetrySampleDao(): TelemetrySampleDao

  companion object {
    @Volatile private var INSTANCE: SecurityAuditDatabase? = null

    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE security_audit_logs ADD COLUMN personaTag TEXT")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS telemetry_samples (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              timestampMs INTEGER NOT NULL,
              latencyMs INTEGER NOT NULL,
              succeeded INTEGER NOT NULL,
              source TEXT NOT NULL,
              isLoopTrigger INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    fun getInstance(context: Context): SecurityAuditDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                SecurityAuditDatabase::class.java,
                "security_audit.db",
              )
              .addMigrations(MIGRATION_1_2)
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}

class SecurityAuditRepository(private val dao: SecurityAuditDao) {
  val allLogs: Flow<List<SecurityAuditEntity>> = dao.getAllLogs()

  suspend fun logEvent(
    source: String,
    message: String,
    severity: String,
    personaTag: String? = null,
  ) {
    dao.insertLog(
      SecurityAuditEntity(
        source = source,
        message = message,
        severity = severity,
        personaTag = personaTag,
      )
    )
  }

  suspend fun clear() {
    dao.clearLogs()
  }
}
