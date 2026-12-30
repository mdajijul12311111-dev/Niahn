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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "security_audit_logs")
data class SecurityAuditEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long = System.currentTimeMillis(),
  val source: String,
  val message: String,
  val severity: String,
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

@Database(entities = [SecurityAuditEntity::class], version = 1, exportSchema = false)
abstract class SecurityAuditDatabase : RoomDatabase() {
  abstract fun securityAuditDao(): SecurityAuditDao

  companion object {
    @Volatile private var INSTANCE: SecurityAuditDatabase? = null

    fun getInstance(context: Context): SecurityAuditDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                SecurityAuditDatabase::class.java,
                "security_audit.db",
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}

class SecurityAuditRepository(private val dao: SecurityAuditDao) {
  val allLogs: Flow<List<SecurityAuditEntity>> = dao.getAllLogs()

  suspend fun logEvent(source: String, message: String, severity: String) {
    dao.insertLog(SecurityAuditEntity(source = source, message = message, severity = severity))
  }

  suspend fun clear() {
    dao.clearLogs()
  }
}
