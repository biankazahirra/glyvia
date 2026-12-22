package app.glyvia.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
  ],
  version = 1,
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

  companion object {
    @Volatile
    private var instance: GlyviaDatabase? = null

    fun get(context: Context): GlyviaDatabase =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          GlyviaDatabase::class.java,
          "glyvia.db",
        ).build().also { instance = it }
      }
  }
}
