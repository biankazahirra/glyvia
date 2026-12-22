package app.glyvia.domain

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

object DoseWarnings {
  const val BOLUS_WINDOW_MINUTES = 15L

  fun duplicateWarning(
    penKind: PenKind,
    takenAt: Long,
    existing: List<DoseRecord>,
    excludeDoseId: String? = null,
    zone: ZoneId = ZoneId.systemDefault(),
  ): String? {
    val active = existing.filter { !it.voided && it.id != excludeDoseId }
    return when (penKind) {
      PenKind.BASAL -> {
        val day = Instant.ofEpochMilli(takenAt).atZone(zone).toLocalDate()
        val duplicate = active.any {
          it.penKind == PenKind.BASAL &&
            Instant.ofEpochMilli(it.takenAt).atZone(zone).toLocalDate() == day
        }
        if (duplicate) "A basal dose is already logged today." else null
      }
      PenKind.BOLUS -> {
        val duplicate = active.any {
          it.penKind == PenKind.BOLUS &&
            abs(it.takenAt - takenAt) <= BOLUS_WINDOW_MINUTES * 60_000L
        }
        if (duplicate) "A bolus dose was logged within 15 minutes." else null
      }
    }
  }
}
