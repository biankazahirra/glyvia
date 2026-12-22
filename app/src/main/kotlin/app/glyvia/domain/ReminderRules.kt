package app.glyvia.domain

object ReminderRules {
  const val CHANNEL_GLUCOSE = "glucose_reminders"
  const val CHANNEL_BASAL = "basal_reminders"
  const val CHANNEL_LOW_FLOW = "low_flow_recheck"
  const val CHANNEL_SYNC = "meter_sync"

  const val ACTION_BASAL = "app.glyvia.action.BASAL_REMINDER"
  const val ACTION_GLUCOSE = "app.glyvia.action.GLUCOSE_REMINDER"
  const val ACTION_LOW_FLOW = "app.glyvia.action.LOW_FLOW_RECHECK"

  const val ID_BASAL = 101
  const val ID_GLUCOSE = 102
  const val ID_LOW_FLOW = 103

  val INTERVAL_OPTIONS = listOf(2, 3, 4, 6)

  fun nextOccurrenceAfter(
    nowMillis: Long,
    minuteOfDay: Int,
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
  ): Long {
    val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone)
    val target = now.toLocalDate().atStartOfDay(zone).plusMinutes(minuteOfDay.toLong())
    return if (target.toInstant().toEpochMilli() > nowMillis) {
      target.toInstant().toEpochMilli()
    } else {
      target.plusDays(1).toInstant().toEpochMilli()
    }
  }

  fun basalReminderDue(
    hasBasalToday: Boolean,
    nowMillis: Long,
    scheduledMinuteOfDay: Int,
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
  ): Boolean = !hasBasalToday && nowMillis >= nextOccurrenceAfter(nowMillis - 60_000L, scheduledMinuteOfDay, zone)
}
