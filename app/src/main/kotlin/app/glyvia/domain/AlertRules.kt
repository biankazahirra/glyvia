package app.glyvia.domain

object AlertRules {
  const val LOW_THRESHOLD = 70
  const val DEFAULT_VERY_HIGH = 250
  const val MIN_VERY_HIGH = 100
  const val MAX_VERY_HIGH = 600

  fun isValidVeryHigh(value: Int): Boolean = value in MIN_VERY_HIGH..MAX_VERY_HIGH

  fun clampVeryHigh(value: Int): Int =
    if (isValidVeryHigh(value)) value else DEFAULT_VERY_HIGH

  fun alertLevel(raw: String?): String? = when (raw) {
    "low", "very_high" -> raw
    else -> null
  }

  fun alertTitle(level: String): String = when (level) {
    "low" -> "Low glucose alert"
    else -> "Very high glucose alert"
  }

  fun alertBody(): String = "A new reading needs attention. Open Glyvia to view."

  fun alertNotificationId(readingId: String?): Int =
    (readingId?.hashCode() ?: 0).let { if (it == 0) 239 else it }
}
