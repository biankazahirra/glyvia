package app.glyvia.export

import app.glyvia.ble.ReadingStatus
import app.glyvia.data.EventEntity
import app.glyvia.data.PenEntity
import app.glyvia.domain.DosePurpose
import app.glyvia.domain.DoseRecord
import app.glyvia.domain.EventType
import app.glyvia.domain.GlucoseEntry
import app.glyvia.domain.PenKind
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportExportTest {
  private val zone = ZoneId.of("UTC")

  @Test
  fun csvContainsSectionsAndEscapesCommasAndQuotes() {
    val entry = GlucoseEntry("e1", 0L, 142, ReadingStatus.OK, isManual = true, sourceLabel = "Manual")
    val dose = DoseRecord("d1", PenKind.BOLUS, 4.5, DosePurpose.MEAL, 0L, "p1")
    val event = EventEntity(
      id = "ev1",
      createdAt = 0,
      updatedAt = 0,
      type = EventType.NOTE.name,
      text = "ate \"rice\", beans",
      occurredAt = 0,
    )
    val pen = PenEntity(
      id = "p1",
      createdAt = 0,
      updatedAt = 0,
      name = "Sansulin Rapid",
      kind = PenKind.BOLUS.name,
      step = 0.5,
      active = true,
    )
    val csv = ReportExport.csv(listOf(entry), listOf(dose), listOf(event), listOf(pen), zone)
    val lines = csv.trim().lines()
    assertEquals("section,timestamp,value,unit,status,source,detail", lines[0])
    assertTrue(lines.any { it.startsWith("reading,1970-01-01T00:00:00Z,142,mg/dL,In range,Manual,") })
    assertTrue(lines.any { it.startsWith("insulin,1970-01-01T00:00:00Z,4.5,U,BOLUS,Sansulin Rapid,MEAL") })
    assertTrue(lines.any { it.contains("\"ate \"\"rice\"\", beans\"") })
  }

  @Test
  fun csvSkipsVoidedDosesAndEventsButKeepsControlOutOfReadings() {
    val control = GlucoseEntry("e1", 0L, 120, ReadingStatus.OK, isManual = false, sourceLabel = "Meter", isControl = true)
    val dose = DoseRecord("d1", PenKind.BOLUS, 4.0, DosePurpose.MEAL, 0L, "p1", voided = true)
    val event = EventEntity("ev1", createdAt = 0, updatedAt = 0, type = EventType.CARBS.name, value = 30.0, occurredAt = 0, voidedAt = 1L)
    val csv = ReportExport.csv(listOf(control), listOf(dose), listOf(event), emptyList(), zone)
    val lines = csv.trim().lines()
    assertEquals(1, lines.size)
    assertFalse(csv.contains("control"))
  }
}

