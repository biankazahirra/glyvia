package app.glyvia.data

import app.glyvia.ble.MeterReading

object ReadingDedupe {
  // Meter readings are immutable: an existing row always wins.
  fun merge(existing: List<MeterReading>, incoming: List<MeterReading>): List<MeterReading> {
    val byKey = LinkedHashMap<String, MeterReading>()
    existing.forEach { byKey[it.dedupeKey] = it }
    incoming.forEach { byKey.putIfAbsent(it.dedupeKey, it) }
    return byKey.values.toList()
  }
}
