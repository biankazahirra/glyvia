package app.glyvia.domain

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DoseWarningsTest {
  private val zone = ZoneId.of("UTC")
  private val morning = ZonedDateTime.of(2026, 12, 22, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
  private val minute = 60_000L

  private fun dose(
    id: String,
    kind: PenKind,
    at: Long,
    voided: Boolean = false,
  ) = DoseRecord(id, kind, 4.0, DosePurpose.MEAL, at, "pen", null, voided)

  @Test
  fun basalWarnsWhenAlreadyLoggedToday() {
    val existing = listOf(dose("a", PenKind.BASAL, morning))
    assertEquals(
      "A basal dose is already logged today.",
      DoseWarnings.duplicateWarning(PenKind.BASAL, morning + 2 * 60 * minute, existing, zone = zone),
    )
    assertNull(DoseWarnings.duplicateWarning(PenKind.BASAL, morning + 24 * 60 * minute, existing, zone = zone))
  }

  @Test
  fun bolusWarnsWithin15MinutesIncludingBoundary() {
    val existing = listOf(dose("b", PenKind.BOLUS, morning))
    assertEquals(
      "A bolus dose was logged within 15 minutes.",
      DoseWarnings.duplicateWarning(PenKind.BOLUS, morning + 15 * minute, existing, zone = zone),
    )
    assertNull(DoseWarnings.duplicateWarning(PenKind.BOLUS, morning + 16 * minute, existing, zone = zone))
  }

  @Test
  fun voidedAndEditedCurrentDoseAreIgnored() {
    val existing = listOf(
      dose("voided", PenKind.BASAL, morning, voided = true),
      dose("current", PenKind.BASAL, morning),
    )
    assertNull(DoseWarnings.duplicateWarning(PenKind.BASAL, morning + minute, existing, excludeDoseId = "current", zone = zone))
    assertEquals(
      "A basal dose is already logged today.",
      DoseWarnings.duplicateWarning(PenKind.BASAL, morning + minute, existing, zone = zone),
    )
  }
}
