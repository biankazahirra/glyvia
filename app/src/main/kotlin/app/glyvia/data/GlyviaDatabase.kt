package app.glyvia.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    MeterReadingEntity::class,
    ManualReadingEntity::class,
    PenEntity::class,
    InsulinDoseEntity::class,
    EventEntity::class,
    TargetEntity::class,
    AuditEntity::class,
    MeterSyncStateEntity::class,
    OutboxEntity::class,
  ],
  version = 3,
  exportSchema = true,
)
abstract class GlyviaDatabase : RoomDatabase() {
  abstract fun meterReadingDao(): MeterReadingDao
  abstract fun manualReadingDao(): ManualReadingDao
  abstract fun penDao(): PenDao
  abstract fun insulinDoseDao(): InsulinDoseDao
  abstract fun eventDao(): EventDao
  abstract fun targetDao(): TargetDao
  abstract fun auditDao(): AuditDao
  abstract fun syncStateDao(): SyncStateDao
  abstract fun outboxDao(): OutboxDao
  abstract fun cloudRestoreDao(): CloudRestoreDao

  companion object {
    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          "CREATE TABLE IF NOT EXISTS `outbox` (`entity_type` TEXT NOT NULL, `entity_id` TEXT NOT NULL, " +
            "`queued_at` INTEGER NOT NULL, PRIMARY KEY(`entity_type`, `entity_id`))",
        )
      }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          "UPDATE meter_readings SET meter_time = meter_time + time_offset_min * 60000 " +
            "WHERE time_offset_min IS NOT NULL AND time_offset_min != 0",
        )
      }
    }

    @Volatile
    private var instance: GlyviaDatabase? = null

    fun get(context: Context): GlyviaDatabase =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          GlyviaDatabase::class.java,
          "glyvia.db",
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { instance = it }
      }
  }
}
