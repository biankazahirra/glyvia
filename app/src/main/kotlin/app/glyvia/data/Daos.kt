package app.glyvia.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MeterReadingDao {
  @Query("SELECT * FROM meter_readings WHERE sample_type != 10 ORDER BY meter_time DESC, sequence_number DESC LIMIT 1")
  fun observeLatest(): Flow<MeterReadingEntity?>

  @Query("SELECT * FROM meter_readings ORDER BY meter_time DESC, sequence_number DESC")
  fun observeAll(): Flow<List<MeterReadingEntity>>

  @Query("SELECT * FROM meter_readings ORDER BY meter_time DESC, sequence_number DESC")
  suspend fun getAllIncludingControl(): List<MeterReadingEntity>

  @Query("SELECT MAX(sequence_number) FROM meter_readings WHERE meter_serial = :serial")
  suspend fun maxSequence(serial: String): Int?

  @Query("SELECT COUNT(*) FROM meter_readings")
  suspend fun count(): Int

  @Query("SELECT * FROM meter_readings WHERE id = :id")
  suspend fun getById(id: String): MeterReadingEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAll(readings: List<MeterReadingEntity>): List<Long>

  @Query("UPDATE meter_readings SET synced_at = :syncedAt WHERE id = :id")
  suspend fun markSynced(id: String, syncedAt: Long): Int
}

@Dao
interface ManualReadingDao {
  @Query("SELECT * FROM manual_readings WHERE voided_at IS NULL ORDER BY measured_at DESC")
  fun observeActive(): Flow<List<ManualReadingEntity>>

  @Query("SELECT * FROM manual_readings WHERE voided_at IS NULL ORDER BY measured_at DESC")
  suspend fun getActive(): List<ManualReadingEntity>

  @Query("SELECT * FROM manual_readings ORDER BY measured_at DESC")
  suspend fun getAll(): List<ManualReadingEntity>

  @Query("SELECT * FROM manual_readings WHERE id = :id")
  suspend fun getById(id: String): ManualReadingEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(reading: ManualReadingEntity): Long

  @Query("UPDATE manual_readings SET mg_dl = :mgDl, measured_at = :measuredAt, updated_at = :updatedAt WHERE id = :id")
  suspend fun updateContent(id: String, mgDl: Int, measuredAt: Long, updatedAt: Long): Int

  @Query("UPDATE manual_readings SET voided_at = :voidedAt, updated_at = :voidedAt WHERE id = :id")
  suspend fun voidRecord(id: String, voidedAt: Long): Int
}

@Dao
interface PenDao {
  @Query("SELECT * FROM pens ORDER BY kind DESC, active DESC, archived_at IS NOT NULL, name")
  fun observeAll(): Flow<List<PenEntity>>

  @Query("SELECT * FROM pens ORDER BY kind DESC, active DESC, archived_at IS NOT NULL, name")
  suspend fun getAll(): List<PenEntity>

  @Query("SELECT * FROM pens WHERE id = :id")
  suspend fun getById(id: String): PenEntity?

  @Query("SELECT COUNT(*) FROM pens")
  suspend fun count(): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAll(pens: List<PenEntity>): List<Long>

  @Query("UPDATE pens SET active = 0, updated_at = :now WHERE kind = 'BASAL' AND active = 1")
  suspend fun deactivateBasal(now: Long): Int

  @Query("UPDATE pens SET active = 1, activated_at = :activatedAt, archived_at = NULL, updated_at = :activatedAt WHERE id = :id")
  suspend fun activatePen(id: String, activatedAt: Long): Int

  @Query("UPDATE pens SET archived_at = :now, active = 0, updated_at = :now WHERE id = :id")
  suspend fun archive(id: String, now: Long): Int

  @Query("UPDATE pens SET name = :name, step = :step, updated_at = :now WHERE id = :id")
  suspend fun updatePreset(id: String, name: String, step: Double, now: Long): Int
}

@Dao
interface InsulinDoseDao {
  @Query("SELECT * FROM insulin_doses WHERE voided_at IS NULL ORDER BY taken_at DESC")
  fun observeActive(): Flow<List<InsulinDoseEntity>>

  @Query("SELECT * FROM insulin_doses ORDER BY taken_at DESC")
  suspend fun getAll(): List<InsulinDoseEntity>

  @Query("SELECT * FROM insulin_doses WHERE id = :id")
  suspend fun getById(id: String): InsulinDoseEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(dose: InsulinDoseEntity): Long

  @Query("UPDATE insulin_doses SET pen_id = :penId, units = :units, purpose = :purpose, taken_at = :takenAt, reading_id = :readingId, updated_at = :updatedAt WHERE id = :id")
  suspend fun updateContent(id: String, penId: String, units: Double, purpose: String, takenAt: Long, readingId: String?, updatedAt: Long): Int

  @Query("UPDATE insulin_doses SET voided_at = :voidedAt, updated_at = :voidedAt WHERE id = :id")
  suspend fun voidRecord(id: String, voidedAt: Long): Int

  @Query(
    "SELECT d.* FROM insulin_doses d INNER JOIN pens p ON d.pen_id = p.id " +
      "WHERE d.voided_at IS NULL AND p.kind = :kind ORDER BY d.taken_at DESC LIMIT 1",
  )
  fun observeLastByKind(kind: String): Flow<InsulinDoseEntity?>

  @Query("SELECT * FROM insulin_doses WHERE voided_at IS NULL AND taken_at BETWEEN :from AND :to")
  suspend fun activeBetween(from: Long, to: Long): List<InsulinDoseEntity>
}

@Dao
interface EventDao {
  @Query("SELECT * FROM events WHERE voided_at IS NULL ORDER BY occurred_at DESC")
  fun observeActive(): Flow<List<EventEntity>>

  @Query("SELECT * FROM events ORDER BY occurred_at DESC")
  suspend fun getAll(): List<EventEntity>

  @Query("SELECT * FROM events WHERE id = :id")
  suspend fun getById(id: String): EventEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(event: EventEntity): Long

  @Query(
    "UPDATE events SET type = :type, value = :value, unit = :unit, tags = :tags, text = :text, " +
      "occurred_at = :occurredAt, reading_id = :readingId, shared = :shared, updated_at = :updatedAt WHERE id = :id",
  )
  suspend fun updateContent(id: String, type: String, value: Double?, unit: String?, tags: String, text: String?, occurredAt: Long, readingId: String?, shared: Boolean, updatedAt: Long): Int

  @Query("UPDATE events SET voided_at = :voidedAt, updated_at = :voidedAt WHERE id = :id")
  suspend fun voidRecord(id: String, voidedAt: Long): Int
}

@Dao
interface TargetDao {
  @Query("SELECT * FROM targets ORDER BY time_from")
  fun observeAll(): Flow<List<TargetEntity>>

  @Query("SELECT * FROM targets ORDER BY time_from")
  suspend fun getAll(): List<TargetEntity>

  @Query("SELECT * FROM targets WHERE id = :id")
  suspend fun getById(id: String): TargetEntity?

  @Query("SELECT COUNT(*) FROM targets")
  suspend fun count(): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAll(targets: List<TargetEntity>): List<Long>

  @Query("UPDATE targets SET time_from = :timeFrom, time_to = :timeTo, low = :low, high = :high, updated_at = :updatedAt WHERE id = :id")
  suspend fun update(id: String, timeFrom: Int, timeTo: Int, low: Int, high: Int, updatedAt: Long): Int
}

@Dao
interface AuditDao {
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(entry: AuditEntity): Long

  @Query("SELECT * FROM audit_log WHERE entity_id = :entityId ORDER BY created_at")
  suspend fun forEntity(entityId: String): List<AuditEntity>
}

@Dao
interface SyncStateDao {
  @Query("SELECT * FROM meter_sync_state WHERE id = 1")
  fun observe(): Flow<MeterSyncStateEntity?>

  @Query("SELECT * FROM meter_sync_state WHERE id = 1")
  suspend fun get(): MeterSyncStateEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun save(state: MeterSyncStateEntity): Long
}

@Dao
interface OutboxDao {
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun enqueue(entry: OutboxEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun enqueueAll(entries: List<OutboxEntity>)

  @Query("SELECT * FROM outbox ORDER BY queued_at, entity_type, entity_id LIMIT :limit")
  suspend fun next(limit: Int): List<OutboxEntity>

  @Query("SELECT * FROM outbox WHERE entity_type = :entityType ORDER BY queued_at, entity_id LIMIT :limit")
  suspend fun pendingByType(entityType: String, limit: Int): List<OutboxEntity>

  @Query("DELETE FROM outbox WHERE entity_type = :entityType AND entity_id = :entityId")
  suspend fun remove(entityType: String, entityId: String)

  @Query("DELETE FROM outbox")
  suspend fun clear()

  @Query("SELECT COUNT(*) FROM outbox")
  fun observeCount(): Flow<Int>

  @Query("SELECT COUNT(*) FROM outbox")
  suspend fun count(): Int
}

@Dao
interface CloudRestoreDao {
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertMeterReadings(readings: List<MeterReadingEntity>): List<Long>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertManualReadings(readings: List<ManualReadingEntity>): List<Long>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertPens(pens: List<PenEntity>): List<Long>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertInsulinDoses(doses: List<InsulinDoseEntity>): List<Long>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertEvents(events: List<EventEntity>): List<Long>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertTargets(targets: List<TargetEntity>): List<Long>

  @Query("SELECT COUNT(*) FROM meter_readings")
  suspend fun meterCount(): Int

  @Query("SELECT COUNT(*) FROM manual_readings")
  suspend fun manualCount(): Int

  @Query("SELECT COUNT(*) FROM insulin_doses")
  suspend fun doseCount(): Int

  @Query("SELECT COUNT(*) FROM events")
  suspend fun eventCount(): Int

  @Query("DELETE FROM meter_readings")
  suspend fun clearMeterReadings()

  @Query("DELETE FROM manual_readings")
  suspend fun clearManualReadings()

  @Query("DELETE FROM pens")
  suspend fun clearPens()

  @Query("DELETE FROM insulin_doses")
  suspend fun clearInsulinDoses()

  @Query("DELETE FROM events")
  suspend fun clearEvents()

  @Query("DELETE FROM targets")
  suspend fun clearTargets()

  @Query("UPDATE insulin_doses SET pen_id = :newPenId WHERE pen_id = :oldPenId")
  suspend fun repointDoses(oldPenId: String, newPenId: String): Int

  @Query("DELETE FROM pens WHERE id = :id")
  suspend fun deletePen(id: String): Int

  @Query("DELETE FROM targets WHERE id = :id")
  suspend fun deleteTarget(id: String): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun replacePens(pens: List<PenEntity>): List<Long>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun replaceTargets(targets: List<TargetEntity>): List<Long>
}



