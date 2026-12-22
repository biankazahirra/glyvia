package app.glyvia.data

import android.content.Context
import app.glyvia.ble.MeterReading
import app.glyvia.ble.ReadingStatus
import app.glyvia.ble.SampleType
import java.time.Instant
import java.time.LocalDateTime
import org.json.JSONArray
import org.json.JSONObject

class DebugReadingStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun readings(): List<MeterReading> {
    val raw = prefs.getString(KEY_READINGS, null) ?: return emptyList()
    return runCatching {
      val array = JSONArray(raw)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.getJSONObject(i)
          add(
            MeterReading(
              meterSerial = obj.getString("serial"),
              sequence = obj.getInt("seq"),
              meterTime = LocalDateTime.parse(obj.getString("time")),
              timeOffsetMin = if (obj.has("offset")) obj.getInt("offset") else null,
              mgDl = if (obj.has("mg")) obj.getInt("mg") else null,
              status = ReadingStatus.valueOf(obj.getString("status")),
              sampleType = SampleType.fromCode(obj.optInt("sampleType", 0)),
              contextFollows = obj.optBoolean("context", false),
              rawHex = obj.optString("raw"),
              syncedAt = Instant.ofEpochMilli(obj.optLong("syncedAt")),
              timezone = obj.optString("timezone"),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  fun addAll(serial: String, incoming: List<MeterReading>): Int {
    val existing = readings()
    val merged = ReadingDedupe.merge(existing, incoming.map { it.copy(meterSerial = serial) })
    val added = merged.size - existing.size
    if (added > 0) {
      prefs.edit().putString(KEY_READINGS, encode(merged)).apply()
    }
    prefs.edit()
      .putString(KEY_LAST_SERIAL, serial)
      .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
      .apply()
    return added
  }

  fun lastSerial(): String? = prefs.getString(KEY_LAST_SERIAL, null)

  fun lastSequence(): Int? = if (prefs.contains(KEY_LAST_SEQUENCE)) prefs.getInt(KEY_LAST_SEQUENCE, 0) else null

  fun recordLastSequence(sequence: Int, serial: String) {
    prefs.edit()
      .putInt(KEY_LAST_SEQUENCE, sequence)
      .putString(KEY_LAST_SEQUENCE_SERIAL, serial)
      .apply()
  }

  fun lastSequenceFor(serial: String): Int? =
    if (prefs.getString(KEY_LAST_SEQUENCE_SERIAL, null) == serial) lastSequence() else null

  fun lastSyncAt(): Long? =
    if (prefs.contains(KEY_LAST_SYNC)) prefs.getLong(KEY_LAST_SYNC, 0L) else null

  private fun encode(readings: List<MeterReading>): String {
    val array = JSONArray()
    readings.forEach { reading ->
      val obj = JSONObject()
        .put("serial", reading.meterSerial)
        .put("seq", reading.sequence)
        .put("time", reading.meterTime.toString())
        .put("status", reading.status.name)
        .put("sampleType", reading.sampleType.code)
        .put("context", reading.contextFollows)
        .put("raw", reading.rawHex)
        .put("syncedAt", reading.syncedAt.toEpochMilli())
        .put("timezone", reading.timezone)
      reading.timeOffsetMin?.let { obj.put("offset", it) }
      reading.mgDl?.let { obj.put("mg", it) }
      array.put(obj)
    }
    return array.toString()
  }

  private companion object {
    const val PREFS = "meter_debug"
    const val KEY_READINGS = "readings_v1"
    const val KEY_LAST_SERIAL = "last_serial"
    const val KEY_LAST_SEQUENCE = "last_sequence"
    const val KEY_LAST_SEQUENCE_SERIAL = "last_sequence_serial"
    const val KEY_LAST_SYNC = "last_sync"
  }
}
