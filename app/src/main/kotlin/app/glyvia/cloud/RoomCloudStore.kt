package app.glyvia.cloud

import androidx.room.withTransaction
import app.glyvia.data.GlyviaDatabase
import app.glyvia.data.GlyviaRepository
import org.json.JSONObject

class RoomCloudStore(
  private val db: GlyviaDatabase,
  private val repository: GlyviaRepository,
) : CloudStore, ViewerCache {
  private val outbox = db.outboxDao()
  private val restore = db.cloudRestoreDao()

  override suspend fun pendingOutbox(entityType: String, limit: Int): List<app.glyvia.data.OutboxEntity> =
    outbox.pendingByType(entityType, limit)

  override suspend fun removeOutbox(entityType: String, entityId: String) {
    outbox.remove(entityType, entityId)
  }

  override suspend fun clearOutbox() {
    outbox.clear()
  }

  override suspend fun enqueueAllLocal(now: Long) {
    repository.enqueueAllLocal(now)
  }

  override suspend fun isUserDataEmpty(): Boolean =
    restore.meterCount() == 0 &&
      restore.manualCount() == 0 &&
      restore.doseCount() == 0 &&
      restore.eventCount() == 0

  override suspend fun replaceWith(snapshot: CloudSnapshot) {
    db.withTransaction {
      restore.clearMeterReadings()
      restore.clearManualReadings()
      restore.clearPens()
      restore.clearInsulinDoses()
      restore.clearEvents()
      restore.clearTargets()
      restore.insertPens(snapshot.pens)
      restore.insertMeterReadings(snapshot.meterReadings)
      restore.insertManualReadings(snapshot.manualReadings)
      restore.insertInsulinDoses(snapshot.insulinDoses)
      restore.insertEvents(snapshot.events)
      restore.insertTargets(snapshot.targets)
    }
  }

  override suspend fun merge(snapshot: CloudSnapshot) {
    db.withTransaction {
      val plan = CloudMerge.plan(
        localPens = db.penDao().getAll(),
        localTargets = db.targetDao().getAll(),
        remotePens = snapshot.pens,
        remoteTargets = snapshot.targets,
      )
      restore.insertPens(snapshot.pens)
      restore.insertTargets(snapshot.targets)
      restore.insertMeterReadings(snapshot.meterReadings)
      restore.insertManualReadings(snapshot.manualReadings)
      restore.insertInsulinDoses(snapshot.insulinDoses)
      restore.insertEvents(snapshot.events)
      plan.penIdRemap.forEach { (oldId, newId) ->
        restore.repointDoses(oldId, newId)
        restore.deletePen(oldId)
      }
      plan.targetIdRemap.keys.forEach { oldId -> restore.deleteTarget(oldId) }
      if (plan.penUpserts.isNotEmpty()) restore.replacePens(plan.penUpserts)
      if (plan.targetUpserts.isNotEmpty()) restore.replaceTargets(plan.targetUpserts)
    }
  }

  override suspend fun loadRow(table: CloudTable, entityId: String, ownerId: String): JSONObject? = when (table) {
    CloudTable.METER_READINGS -> db.meterReadingDao().getById(entityId)?.let { CloudWire.meterReadingToJson(it, ownerId) }
    CloudTable.MANUAL_READINGS -> db.manualReadingDao().getById(entityId)?.let { CloudWire.manualReadingToJson(it, ownerId) }
    CloudTable.PENS -> db.penDao().getById(entityId)?.let { CloudWire.penToJson(it, ownerId) }
    CloudTable.INSULIN_DOSES -> db.insulinDoseDao().getById(entityId)?.let { CloudWire.insulinDoseToJson(it, ownerId) }
    CloudTable.EVENTS -> db.eventDao().getById(entityId)?.let { CloudWire.eventToJson(it, ownerId) }
    CloudTable.TARGETS -> db.targetDao().getById(entityId)?.let { CloudWire.targetToJson(it, ownerId) }
  }

  override suspend fun markMeterSynced(id: String, syncedAt: Long) {
    db.meterReadingDao().markSynced(id, syncedAt)
  }

  override suspend fun cache(snapshot: CloudSnapshot) {
    replaceWith(snapshot)
  }

  override suspend fun clearCache() {
    replaceWith(CloudSnapshot())
    clearOutbox()
  }
}
