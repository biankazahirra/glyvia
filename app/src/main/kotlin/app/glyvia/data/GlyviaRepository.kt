package app.glyvia.data

import androidx.room.withTransaction
import app.glyvia.ble.MeterReading
import app.glyvia.cloud.CloudTable
import app.glyvia.domain.DosePurpose
import app.glyvia.domain.DoseRecord
import app.glyvia.domain.EventType
import app.glyvia.domain.GlucoseEntry
import app.glyvia.domain.PenKind
import app.glyvia.domain.TargetSlot
import app.glyvia.domain.basalLoggedToday
import app.glyvia.domain.localDayRange
import app.glyvia.domain.toEntry
import app.glyvia.domain.toKind
import app.glyvia.domain.toPurpose
import app.glyvia.domain.toRecord
import app.glyvia.domain.toSlot
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class GlyviaRepository(
  private val db: GlyviaDatabase,
  private val onOutboxChanged: () -> Unit = {},
) {
  private val meterReadings = db.meterReadingDao()
  private val manualReadings = db.manualReadingDao()
  private val pens = db.penDao()
  private val doses = db.insulinDoseDao()
  private val events = db.eventDao()
  private val targets = db.targetDao()
  private val audit = db.auditDao()
  private val syncState = db.syncStateDao()
  private val outbox = db.outboxDao()

  private suspend fun enqueue(type: CloudTable, entityId: String, now: Long) {
    outbox.enqueue(OutboxEntity(type.tableName, entityId, now))
  }

  suspend fun enqueueAllLocal(now: Long = System.currentTimeMillis()) {
    val entries = buildList {
      meterReadings.getAllIncludingControl().forEach { add(OutboxEntity(CloudTable.METER_READINGS.tableName, it.id, now)) }
      manualReadings.getAll().forEach { add(OutboxEntity(CloudTable.MANUAL_READINGS.tableName, it.id, now)) }
      pens.getAll().forEach { add(OutboxEntity(CloudTable.PENS.tableName, it.id, now)) }
      doses.getAll().forEach { add(OutboxEntity(CloudTable.INSULIN_DOSES.tableName, it.id, now)) }
      events.getAll().forEach { add(OutboxEntity(CloudTable.EVENTS.tableName, it.id, now)) }
      targets.getAll().forEach { add(OutboxEntity(CloudTable.TARGETS.tableName, it.id, now)) }
    }
    if (entries.isNotEmpty()) {
      db.withTransaction { outbox.enqueueAll(entries) }
      onOutboxChanged()
    }
  }

  fun observeOutboxCount(): Flow<Int> = outbox.observeCount()

  suspend fun pendingOutboxCount(): Int = outbox.count()

  suspend fun ensureSeeded() {
    db.withTransaction {
      val now = System.currentTimeMillis()
      if (pens.count() == 0) {
        pens.insertAll(
          listOf(
            PenEntity(
              id = UUID.randomUUID().toString(),
              createdAt = now,
              updatedAt = now,
              name = "Levemir",
              kind = PenKind.BASAL.name,
              step = 1.0,
              active = true,
              activatedAt = now,
              discontinuedAt = LocalDate.of(2026, 12, 31).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            ),
            PenEntity(
              id = UUID.randomUUID().toString(),
              createdAt = now,
              updatedAt = now,
              name = "Sansulin Log-G",
              kind = PenKind.BASAL.name,
              step = 1.0,
              active = false,
            ),
            PenEntity(
              id = UUID.randomUUID().toString(),
              createdAt = now,
              updatedAt = now,
              name = "Sansulin Rapid",
              kind = PenKind.BOLUS.name,
              step = 0.5,
              active = true,
              activatedAt = now,
            ),
          ),
        )
      }
      if (targets.count() == 0) {
        targets.insertAll(
          listOf(
            TargetEntity(UUID.randomUUID().toString(), createdAt = now, updatedAt = now, timeFrom = 0, timeTo = 420, low = 80, high = 130),
            TargetEntity(UUID.randomUUID().toString(), createdAt = now, updatedAt = now, timeFrom = 420, timeTo = 660, low = 80, high = 130),
            TargetEntity(UUID.randomUUID().toString(), createdAt = now, updatedAt = now, timeFrom = 660, timeTo = 1320, low = 80, high = 180),
            TargetEntity(UUID.randomUUID().toString(), createdAt = now, updatedAt = now, timeFrom = 1320, timeTo = 1440, low = 80, high = 130),
          ),
        )
      }
    }
  }

  fun observeEntries(): Flow<List<GlucoseEntry>> =
    combine(meterReadings.observeAll(), manualReadings.observeActive()) { meter, manual ->
      (meter.map { it.toEntry() } + manual.map { it.toEntry() }).sortedByDescending { it.measuredAt }
    }

  fun observeLatestEntry(): Flow<GlucoseEntry?> =
    observeEntries().map { entries -> entries.firstOrNull { !it.isControl } }

  fun observePens(): Flow<List<PenEntity>> = pens.observeAll()

  fun observeDoses(): Flow<List<InsulinDoseEntity>> = doses.observeActive()

  fun observeDoseRecords(): Flow<List<DoseRecord>> =
    combine(pens.observeAll(), doses.observeActive()) { penList, doseList ->
      val kinds = penList.associate { it.id to it.toKind() }
      doseList.map { it.toRecord(kinds[it.penId] ?: PenKind.BASAL) }
    }

  fun observeEvents(): Flow<List<EventEntity>> = events.observeActive()

  fun observeTargets(): Flow<List<TargetSlot>> =
    targets.observeAll().map { list -> list.map { it.toSlot() } }

  fun observeSyncState(): Flow<MeterSyncStateEntity?> = syncState.observe()

  suspend fun getEntries(): List<GlucoseEntry> =
    (meterReadings.getAllIncludingControl().map { it.toEntry() } +
      manualReadings.getActive().map { it.toEntry() })
      .sortedByDescending { it.measuredAt }

  suspend fun getDoseRecords(): List<DoseRecord> {
    val kinds = pens.getAll().associate { it.id to it.toKind() }
    return doses.getAll().map { it.toRecord(kinds[it.penId] ?: PenKind.BASAL) }
  }

  suspend fun getDoses(): List<InsulinDoseEntity> = doses.getAll()

  suspend fun getEvents(): List<EventEntity> = events.getAll()

  suspend fun getPens(): List<PenEntity> = pens.getAll()

  suspend fun getTargets(): List<TargetEntity> = targets.getAll()

  suspend fun getAudit(entityId: String): List<AuditEntity> = audit.forEntity(entityId)

  suspend fun hasBasalLoggedToday(nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val (start, end) = localDayRange(nowMillis, zone)
    val kinds = pens.getAll().associate { it.id to it.toKind() }
    val todayDoses = doses.activeBetween(start, end).map { it.toRecord(kinds[it.penId] ?: PenKind.BASAL) }
    return basalLoggedToday(todayDoses, nowMillis, zone)
  }

  suspend fun getSyncState(): MeterSyncStateEntity? = syncState.get()

  suspend fun recordMeterSync(
    serial: String,
    incoming: List<MeterReading>,
    lastSequence: Int?,
    nowMillis: Long = System.currentTimeMillis(),
  ): List<MeterReadingEntity> {
    val added = db.withTransaction {
      val entities = incoming.map { reading ->
        MeterReadingEntity(
          id = UUID.randomUUID().toString(),
          createdAt = nowMillis,
          updatedAt = nowMillis,
          meterSerial = reading.meterSerial.ifBlank { serial },
          sequenceNumber = reading.sequence,
          meterTime = reading.meterTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
          timeOffsetMin = reading.timeOffsetMin,
          timezone = reading.timezone,
          mgDl = reading.mgDl,
          status = reading.status.name,
          sampleType = reading.sampleType.code,
          rawBytes = reading.rawHex,
          syncedAt = null,
        )
      }
      val rowIds = meterReadings.insertAll(entities)
      val inserted = entities.filterIndexed { index, entity ->
        (rowIds[index] != -1L).also { isNew ->
          if (isNew) enqueue(CloudTable.METER_READINGS, entity.id, nowMillis)
        }
      }
      syncState.save(
        MeterSyncStateEntity(
          id = 1,
          lastSerial = serial,
          lastSequence = lastSequence,
          lastSyncAt = nowMillis,
        ),
      )
      inserted
    }
    if (added.isNotEmpty()) onOutboxChanged()
    return added
  }

  suspend fun importLegacyReadings(readings: List<MeterReading>): Int {
    if (readings.isEmpty()) return 0
    val added = db.withTransaction {
      val now = System.currentTimeMillis()
      val entities = readings.map { reading ->
        MeterReadingEntity(
          id = UUID.randomUUID().toString(),
          createdAt = now,
          updatedAt = now,
          meterSerial = reading.meterSerial,
          sequenceNumber = reading.sequence,
          meterTime = reading.meterTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
          timeOffsetMin = reading.timeOffsetMin,
          timezone = reading.timezone,
          mgDl = reading.mgDl,
          status = reading.status.name,
          sampleType = reading.sampleType.code,
          rawBytes = reading.rawHex,
          syncedAt = null,
        )
      }
      val rowIds = meterReadings.insertAll(entities)
      entities.forEachIndexed { index, entity ->
        if (rowIds[index] != -1L) enqueue(CloudTable.METER_READINGS, entity.id, now)
      }
      rowIds.count { it != -1L }
    }
    if (added > 0) onOutboxChanged()
    return added
  }

  suspend fun logManualReading(mgDl: Int, measuredAt: Long): String {
    require(mgDl > 0) { "Glucose value must be positive" }
    val id = UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    db.withTransaction {
      manualReadings.insert(ManualReadingEntity(id, createdAt = now, updatedAt = now, measuredAt = measuredAt, mgDl = mgDl))
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "manual_readings", entityId = id, action = "create", details = "mgDl=$mgDl measuredAt=$measuredAt"))
      enqueue(CloudTable.MANUAL_READINGS, id, now)
    }
    onOutboxChanged()
    return id
  }

  suspend fun editManualReading(id: String, mgDl: Int, measuredAt: Long) {
    require(mgDl > 0) { "Glucose value must be positive" }
    val now = System.currentTimeMillis()
    db.withTransaction {
      val old = manualReadings.getById(id) ?: error("Reading not found")
      manualReadings.updateContent(id, mgDl, measuredAt, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "manual_readings", entityId = id, action = "edit", details = "old=${old.mgDl}@${old.measuredAt}; new=$mgDl@$measuredAt"))
      enqueue(CloudTable.MANUAL_READINGS, id, now)
    }
    onOutboxChanged()
  }

  suspend fun voidManualReading(id: String) {
    val now = System.currentTimeMillis()
    db.withTransaction {
      manualReadings.voidRecord(id, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "manual_readings", entityId = id, action = "void", details = "voided_at=$now"))
      enqueue(CloudTable.MANUAL_READINGS, id, now)
    }
    onOutboxChanged()
  }

  suspend fun logInsulin(penId: String, units: Double, purpose: DosePurpose, takenAt: Long, readingId: String?): String {
    require(units > 0) { "Units must be positive" }
    val id = UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    db.withTransaction {
      doses.insert(InsulinDoseEntity(id, createdAt = now, updatedAt = now, penId = penId, units = units, purpose = purpose.name, takenAt = takenAt, readingId = readingId))
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "insulin_doses", entityId = id, action = "create", details = "pen=$penId units=$units purpose=${purpose.name} takenAt=$takenAt"))
      enqueue(CloudTable.INSULIN_DOSES, id, now)
    }
    onOutboxChanged()
    return id
  }

  suspend fun editInsulin(id: String, penId: String, units: Double, purpose: DosePurpose, takenAt: Long, readingId: String?) {
    require(units > 0) { "Units must be positive" }
    val now = System.currentTimeMillis()
    db.withTransaction {
      val old = doses.getById(id) ?: error("Dose not found")
      doses.updateContent(id, penId, units, purpose.name, takenAt, readingId, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "insulin_doses", entityId = id, action = "edit", details = "old=${old.penId},${old.units},${old.purpose}@${old.takenAt}; new=$penId,$units,${purpose.name}@$takenAt"))
      enqueue(CloudTable.INSULIN_DOSES, id, now)
    }
    onOutboxChanged()
  }

  suspend fun voidInsulin(id: String) {
    val now = System.currentTimeMillis()
    db.withTransaction {
      doses.voidRecord(id, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "insulin_doses", entityId = id, action = "void", details = "voided_at=$now"))
      enqueue(CloudTable.INSULIN_DOSES, id, now)
    }
    onOutboxChanged()
  }

  suspend fun logEvent(
    type: EventType,
    value: Double?,
    unit: String?,
    tags: List<String>,
    text: String?,
    occurredAt: Long,
    readingId: String?,
    shared: Boolean,
  ): String {
    val id = UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    db.withTransaction {
      events.insert(
        EventEntity(
          id = id,
          createdAt = now,
          updatedAt = now,
          type = type.name,
          value = value,
          unit = unit,
          tags = tags.joinToString(","),
          text = text,
          occurredAt = occurredAt,
          readingId = readingId,
          shared = shared,
        ),
      )
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "events", entityId = id, action = "create", details = "type=${type.name} value=$value tags=${tags.joinToString(",")}"))
      enqueue(CloudTable.EVENTS, id, now)
    }
    onOutboxChanged()
    return id
  }

  suspend fun editEvent(
    id: String,
    type: EventType,
    value: Double?,
    unit: String?,
    tags: List<String>,
    text: String?,
    occurredAt: Long,
    readingId: String?,
    shared: Boolean,
  ) {
    val now = System.currentTimeMillis()
    db.withTransaction {
      val old = events.getById(id) ?: error("Event not found")
      events.updateContent(id, type.name, value, unit, tags.joinToString(","), text, occurredAt, readingId, shared, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "events", entityId = id, action = "edit", details = "old=${old.type},${old.value},${old.tags}; new=${type.name},$value,${tags.joinToString(",")}"))
      enqueue(CloudTable.EVENTS, id, now)
    }
    onOutboxChanged()
  }

  suspend fun voidEvent(id: String) {
    val now = System.currentTimeMillis()
    db.withTransaction {
      events.voidRecord(id, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "events", entityId = id, action = "void", details = "voided_at=$now"))
      enqueue(CloudTable.EVENTS, id, now)
    }
    onOutboxChanged()
  }

  suspend fun setActiveBasal(penId: String) {
    val now = System.currentTimeMillis()
    db.withTransaction {
      val pen = pens.getById(penId) ?: error("Pen not found")
      require(pen.kind == PenKind.BASAL.name) { "Only a basal pen can be active basal" }
      val previouslyActive = pens.getAll().filter { it.kind == PenKind.BASAL.name && it.active }.map { it.id }
      pens.deactivateBasal(now)
      pens.activatePen(penId, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "pens", entityId = penId, action = "activate_basal", details = "date=$now"))
      (previouslyActive + penId).distinct().forEach { enqueue(CloudTable.PENS, it, now) }
    }
    onOutboxChanged()
  }

  suspend fun archivePen(penId: String) {
    val now = System.currentTimeMillis()
    db.withTransaction {
      val pen = pens.getById(penId) ?: error("Pen not found")
      pens.archive(penId, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "pens", entityId = penId, action = "archive", details = "name=${pen.name} date=$now"))
      enqueue(CloudTable.PENS, penId, now)
    }
    onOutboxChanged()
  }

  suspend fun updatePenPreset(penId: String, name: String, step: Double) {
    require(name.isNotBlank()) { "Pen name is required" }
    require(step == 1.0 || step == 0.5) { "Step must be 1 or 0.5" }
    val now = System.currentTimeMillis()
    db.withTransaction {
      val old = pens.getById(penId) ?: error("Pen not found")
      pens.updatePreset(penId, name.trim(), step, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "pens", entityId = penId, action = "edit", details = "old=${old.name},${old.step}; new=${name.trim()},$step"))
      enqueue(CloudTable.PENS, penId, now)
    }
    onOutboxChanged()
  }

  suspend fun updateTarget(id: String, timeFrom: Int, timeTo: Int, low: Int, high: Int) {
    require(low in 20..400 && high in 20..400 && low < high) { "Enter a valid target range" }
    require(timeFrom in 0..1439 && timeTo in 1..1440 && timeFrom < timeTo) { "Enter a valid time range" }
    val now = System.currentTimeMillis()
    db.withTransaction {
      targets.update(id, timeFrom, timeTo, low, high, now)
      audit.insert(AuditEntity(UUID.randomUUID().toString(), createdAt = now, entityType = "targets", entityId = id, action = "edit", details = "from=$timeFrom to=$timeTo low=$low high=$high"))
      enqueue(CloudTable.TARGETS, id, now)
    }
    onOutboxChanged()
  }
}

