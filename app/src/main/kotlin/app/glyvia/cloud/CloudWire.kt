package app.glyvia.cloud

import app.glyvia.data.EventEntity
import app.glyvia.data.InsulinDoseEntity
import app.glyvia.data.ManualReadingEntity
import app.glyvia.data.MeterReadingEntity
import app.glyvia.data.PenEntity
import app.glyvia.data.TargetEntity
import org.json.JSONObject

object CloudWire {
  fun meterReadingToJson(entity: MeterReadingEntity, ownerId: String): JSONObject = JSONObject().apply {
    put("id", entity.id)
    put("owner_id", ownerId)
    put("created_at", entity.createdAt)
    put("updated_at", entity.updatedAt)
    put("meter_serial", entity.meterSerial)
    put("sequence_number", entity.sequenceNumber)
    put("meter_time", entity.meterTime)
    putNullable("time_offset_min", entity.timeOffsetMin)
    put("timezone", entity.timezone)
    putNullable("mg_dl", entity.mgDl)
    put("status", when (entity.status.uppercase()) { "HIGH" -> "hi"; "LOW" -> "lo"; else -> "ok" })
    put("sample_type", entity.sampleType)
    put("raw_bytes", entity.rawBytes)
    putNullable("synced_at", entity.syncedAt)
  }

  fun meterReadingFromJson(json: JSONObject): MeterReadingEntity = MeterReadingEntity(
    id = json.getString("id"),
    createdAt = json.getLong("created_at"),
    updatedAt = json.getLong("updated_at"),
    meterSerial = json.getString("meter_serial"),
    sequenceNumber = json.getInt("sequence_number"),
    meterTime = json.getLong("meter_time"),
    timeOffsetMin = json.intOrNull("time_offset_min"),
    timezone = json.getString("timezone"),
    mgDl = json.intOrNull("mg_dl"),
    status = when (json.optString("status").lowercase()) { "hi" -> "HIGH"; "lo" -> "LOW"; else -> "OK" },
    sampleType = json.getInt("sample_type"),
    rawBytes = json.getString("raw_bytes"),
    syncedAt = json.longOrNull("synced_at"),
  )

  fun manualReadingToJson(entity: ManualReadingEntity, ownerId: String): JSONObject = JSONObject().apply {
    put("id", entity.id)
    put("owner_id", ownerId)
    put("created_at", entity.createdAt)
    put("updated_at", entity.updatedAt)
    put("measured_at", entity.measuredAt)
    put("mg_dl", entity.mgDl)
    putNullable("voided_at", entity.voidedAt)
  }

  fun manualReadingFromJson(json: JSONObject): ManualReadingEntity = ManualReadingEntity(
    id = json.getString("id"),
    createdAt = json.getLong("created_at"),
    updatedAt = json.getLong("updated_at"),
    measuredAt = json.getLong("measured_at"),
    mgDl = json.getInt("mg_dl"),
    voidedAt = json.longOrNull("voided_at"),
  )

  fun penToJson(entity: PenEntity, ownerId: String): JSONObject = JSONObject().apply {
    put("id", entity.id)
    put("owner_id", ownerId)
    put("created_at", entity.createdAt)
    put("updated_at", entity.updatedAt)
    put("name", entity.name)
    put("kind", if (entity.kind == "BOLUS") "bolus" else "basal")
    put("step", entity.step)
    put("active", entity.active)
    putNullable("activated_at", entity.activatedAt)
    putNullable("archived_at", entity.archivedAt)
    putNullable("discontinued_at", entity.discontinuedAt)
  }

  fun penFromJson(json: JSONObject): PenEntity = PenEntity(
    id = json.getString("id"),
    createdAt = json.getLong("created_at"),
    updatedAt = json.getLong("updated_at"),
    name = json.getString("name"),
    kind = if (json.optString("kind").lowercase() == "bolus") "BOLUS" else "BASAL",
    step = json.getDouble("step"),
    active = json.getBoolean("active"),
    activatedAt = json.longOrNull("activated_at"),
    archivedAt = json.longOrNull("archived_at"),
    discontinuedAt = json.longOrNull("discontinued_at"),
  )

  fun insulinDoseToJson(entity: InsulinDoseEntity, ownerId: String): JSONObject = JSONObject().apply {
    put("id", entity.id)
    put("owner_id", ownerId)
    put("created_at", entity.createdAt)
    put("updated_at", entity.updatedAt)
    put("pen_id", entity.penId)
    put("units", entity.units)
    put("purpose", entity.purpose.lowercase())
    put("taken_at", entity.takenAt)
    putNullable("reading_id", entity.readingId)
    putNullable("voided_at", entity.voidedAt)
  }

  fun insulinDoseFromJson(json: JSONObject): InsulinDoseEntity = InsulinDoseEntity(
    id = json.getString("id"),
    createdAt = json.getLong("created_at"),
    updatedAt = json.getLong("updated_at"),
    penId = json.getString("pen_id"),
    units = json.getDouble("units"),
    purpose = json.getString("purpose").uppercase(),
    takenAt = json.getLong("taken_at"),
    readingId = json.stringOrNull("reading_id"),
    voidedAt = json.longOrNull("voided_at"),
  )

  fun eventToJson(entity: EventEntity, ownerId: String): JSONObject = JSONObject().apply {
    put("id", entity.id)
    put("owner_id", ownerId)
    put("created_at", entity.createdAt)
    put("updated_at", entity.updatedAt)
    put("type", entity.type.lowercase())
    putNullable("value", entity.value)
    putNullable("unit", entity.unit)
    put("tags", entity.tags)
    putNullable("text", entity.text)
    put("occurred_at", entity.occurredAt)
    putNullable("reading_id", entity.readingId)
    put("shared", entity.shared)
    putNullable("voided_at", entity.voidedAt)
  }

  fun eventFromJson(json: JSONObject): EventEntity = EventEntity(
    id = json.getString("id"),
    createdAt = json.getLong("created_at"),
    updatedAt = json.getLong("updated_at"),
    type = json.getString("type").uppercase(),
    value = json.doubleOrNull("value"),
    unit = json.stringOrNull("unit"),
    tags = json.optString("tags"),
    text = json.stringOrNull("text"),
    occurredAt = json.getLong("occurred_at"),
    readingId = json.stringOrNull("reading_id"),
    shared = json.optBoolean("shared"),
    voidedAt = json.longOrNull("voided_at"),
  )

  fun targetToJson(entity: TargetEntity, ownerId: String): JSONObject = JSONObject().apply {
    put("id", entity.id)
    put("owner_id", ownerId)
    put("created_at", entity.createdAt)
    put("updated_at", entity.updatedAt)
    put("time_from", entity.timeFrom)
    put("time_to", entity.timeTo)
    put("low", entity.low)
    put("high", entity.high)
  }

  fun targetFromJson(json: JSONObject): TargetEntity = TargetEntity(
    id = json.getString("id"),
    createdAt = json.getLong("created_at"),
    updatedAt = json.getLong("updated_at"),
    timeFrom = json.getInt("time_from"),
    timeTo = json.getInt("time_to"),
    low = json.getInt("low"),
    high = json.getInt("high"),
  )

  private fun JSONObject.putNullable(key: String, value: Any?) {
    put(key, value ?: JSONObject.NULL)
  }

  private fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else optString(key)
  private fun JSONObject.longOrNull(key: String): Long? = if (isNull(key)) null else optLong(key)
  private fun JSONObject.intOrNull(key: String): Int? = if (isNull(key)) null else optInt(key)
  private fun JSONObject.doubleOrNull(key: String): Double? = if (isNull(key)) null else optDouble(key)
}
