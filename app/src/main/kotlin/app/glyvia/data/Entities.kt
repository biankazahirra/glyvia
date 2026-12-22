package app.glyvia.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

const val LOCAL_OWNER = "local-owner"

@Entity(
  tableName = "meter_readings",
  indices = [Index(value = ["owner_id", "meter_serial", "sequence_number", "meter_time"], unique = true)],
)
data class MeterReadingEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "owner_id") val ownerId: String = LOCAL_OWNER,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
  @ColumnInfo(name = "meter_serial") val meterSerial: String,
  @ColumnInfo(name = "sequence_number") val sequenceNumber: Int,
  @ColumnInfo(name = "meter_time") val meterTime: Long,
  @ColumnInfo(name = "time_offset_min") val timeOffsetMin: Int?,
  @ColumnInfo(name = "timezone") val timezone: String,
  @ColumnInfo(name = "mg_dl") val mgDl: Int?,
  @ColumnInfo(name = "status") val status: String,
  @ColumnInfo(name = "sample_type") val sampleType: Int,
  @ColumnInfo(name = "raw_bytes") val rawBytes: String,
  @ColumnInfo(name = "synced_at") val syncedAt: Long?,
)

@Entity(tableName = "manual_readings")
data class ManualReadingEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "owner_id") val ownerId: String = LOCAL_OWNER,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
  @ColumnInfo(name = "measured_at") val measuredAt: Long,
  @ColumnInfo(name = "mg_dl") val mgDl: Int,
  @ColumnInfo(name = "voided_at") val voidedAt: Long? = null,
)

@Entity(tableName = "pens")
data class PenEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "owner_id") val ownerId: String = LOCAL_OWNER,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
  val name: String,
  val kind: String,
  val step: Double,
  val active: Boolean,
  @ColumnInfo(name = "activated_at") val activatedAt: Long? = null,
  @ColumnInfo(name = "archived_at") val archivedAt: Long? = null,
  @ColumnInfo(name = "discontinued_at") val discontinuedAt: Long? = null,
)

@Entity(tableName = "insulin_doses")
data class InsulinDoseEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "owner_id") val ownerId: String = LOCAL_OWNER,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
  @ColumnInfo(name = "pen_id") val penId: String,
  val units: Double,
  val purpose: String,
  @ColumnInfo(name = "taken_at") val takenAt: Long,
  @ColumnInfo(name = "reading_id") val readingId: String? = null,
  @ColumnInfo(name = "voided_at") val voidedAt: Long? = null,
)

@Entity(tableName = "events")
data class EventEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "owner_id") val ownerId: String = LOCAL_OWNER,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
  val type: String,
  val value: Double? = null,
  val unit: String? = null,
  val tags: String = "",
  val text: String? = null,
  @ColumnInfo(name = "occurred_at") val occurredAt: Long,
  @ColumnInfo(name = "reading_id") val readingId: String? = null,
  val shared: Boolean = false,
  @ColumnInfo(name = "voided_at") val voidedAt: Long? = null,
)

@Entity(tableName = "targets")
data class TargetEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "owner_id") val ownerId: String = LOCAL_OWNER,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
  @ColumnInfo(name = "time_from") val timeFrom: Int,
  @ColumnInfo(name = "time_to") val timeTo: Int,
  val low: Int,
  val high: Int,
)

@Entity(tableName = "audit_log")
data class AuditEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "owner_id") val ownerId: String = LOCAL_OWNER,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "entity_type") val entityType: String,
  @ColumnInfo(name = "entity_id") val entityId: String,
  val action: String,
  val details: String,
)

@Entity(tableName = "meter_sync_state")
data class MeterSyncStateEntity(
  @PrimaryKey val id: Int = 1,
  @ColumnInfo(name = "last_serial") val lastSerial: String? = null,
  @ColumnInfo(name = "last_sequence") val lastSequence: Int? = null,
  @ColumnInfo(name = "last_sync_at") val lastSyncAt: Long? = null,
)

@Entity(tableName = "outbox", primaryKeys = ["entity_type", "entity_id"])
data class OutboxEntity(
  @ColumnInfo(name = "entity_type") val entityType: String,
  @ColumnInfo(name = "entity_id") val entityId: String,
  @ColumnInfo(name = "queued_at") val queuedAt: Long,
)
