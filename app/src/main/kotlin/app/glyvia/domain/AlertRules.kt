package app.glyvia.domain

object AlertRules {
  const val LOW_THRESHOLD = 70
  const val DEFAULT_VERY_HIGH = 250
  const val MIN_VERY_HIGH = 100
  const val MAX_VERY_HIGH = 600
  const val STALE_AFTER_MS = 30 * 60 * 1000L

  fun isValidVeryHigh(value: Int): Boolean = value in MIN_VERY_HIGH..MAX_VERY_HIGH

  fun clampVeryHigh(value: Int): Int =
    if (isValidVeryHigh(value)) value else DEFAULT_VERY_HIGH

  fun alertLevel(raw: String?): String? = when (raw) {
    "low", "normal", "very_high" -> raw
    else -> null
  }

  fun readingLevel(mgDl: Int?, status: String?, veryHigh: Int = DEFAULT_VERY_HIGH): String? {
    val cleanStatus = status?.lowercase()
    when (cleanStatus) {
      "lo", "low" -> return "low"
      "hi", "high" -> return "very_high"
      null, "ok" -> Unit
      else -> return null
    }
    val value = mgDl?.takeIf { it > 0 } ?: return null
    return when {
      value < LOW_THRESHOLD -> "low"
      value > clampVeryHigh(veryHigh) -> "very_high"
      else -> "normal"
    }
  }

  fun isFresh(eventAt: Long, nowMillis: Long = System.currentTimeMillis()): Boolean =
    eventAt > 0 && nowMillis - eventAt <= STALE_AFTER_MS

  fun readingSource(raw: String?): String = when (raw?.lowercase()) {
    "meter" -> "Meter"
    "manual" -> "Manual"
    else -> "Glucose"
  }

  fun readingValueLabel(mgDl: Int?, status: String?): String? {
    when (status?.lowercase()) {
      "lo", "low" -> return "LO"
      "hi", "high" -> return "HI"
    }
    return mgDl?.takeIf { it > 0 }?.let { "$it mg/dL" }
  }

  fun alertTitle(level: String): String = when (level) {
    "low" -> "Low glucose alert"
    "very_high" -> "Very high glucose alert"
    else -> "New glucose reading"
  }

  fun alertBody(level: String, mgDl: Int?, status: String?, source: String?): String? {
    if (alertLevel(level) == null) return null
    val value = readingValueLabel(mgDl, status) ?: return null
    return "${readingSource(source)} reading: $value"
  }

  fun alertNotificationId(readingId: String?): Int =
    (readingId?.hashCode() ?: 0).let { if (it == 0) 239 else it }
}
