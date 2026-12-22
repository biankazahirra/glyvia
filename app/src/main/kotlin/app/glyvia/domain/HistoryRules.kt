package app.glyvia.domain

import java.time.Instant
import java.time.ZoneId

data class TimeOfDayBucket(
  val label: String,
  val fromHour: Int,
  val toHour: Int,
  val count: Int,
  val average: Double?,
)

data class HistoryStats(
  val checkCount: Int,
  val lowCount: Int,
  val highCount: Int,
  val average: Double?,
  val buckets: List<TimeOfDayBucket>,
)

object HistoryRules {
  fun stats(
    entries: List<GlucoseEntry>,
    fromMillis: Long,
    toMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
  ): HistoryStats {
    val inRange = entries.filter { !it.isControl && it.measuredAt in fromMillis..toMillis }
    val numeric = inRange.filter { it.mgDl != null }
    val avg = numeric.mapNotNull { it.mgDl }.takeIf { it.isNotEmpty() }?.average()
    val low = inRange.count { it.isLow }
    val high = inRange.count { !it.isLow && (it.status == app.glyvia.ble.ReadingStatus.HIGH || (it.mgDl != null && it.mgDl >= 180)) }
    val bucketDefs = listOf("Night" to (0 to 6), "Morning" to (6 to 12), "Afternoon" to (12 to 18), "Evening" to (18 to 24))
    val buckets = bucketDefs.map { (label, hours) ->
      val bucketEntries = numeric.filter {
        val h = Instant.ofEpochMilli(it.measuredAt).atZone(zone).hour
        h >= hours.first && h < hours.second
      }
      TimeOfDayBucket(
        label = label,
        fromHour = hours.first,
        toHour = hours.second,
        count = bucketEntries.size,
        average = bucketEntries.mapNotNull { it.mgDl }.takeIf { it.isNotEmpty() }?.average(),
      )
    }
    return HistoryStats(inRange.size, low, high, avg, buckets)
  }
}
