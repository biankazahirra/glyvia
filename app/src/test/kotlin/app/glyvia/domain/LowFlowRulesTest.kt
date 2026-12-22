package app.glyvia.domain

import app.glyvia.ble.ReadingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LowFlowRulesTest {
  private fun entry(mgDl: Int?, status: ReadingStatus = ReadingStatus.OK, manual: Boolean = false, control: Boolean = false) =
    GlucoseEntry(
      id = "e",
      measuredAt = 1_000L,
      mgDl = mgDl,
      status = status,
      isManual = manual,
      sourceLabel = if (manual) "Manual" else "Meter",
      isControl = control,
    )

  @Test
  fun below70IsLow() {
    assertTrue(LowFlowRules.isLow(69, ReadingStatus.OK))
    assertFalse(LowFlowRules.isLow(70, ReadingStatus.OK))
    assertTrue(LowFlowRules.isLow(null, ReadingStatus.LOW))
  }

  @Test
  fun controlSolutionDoesNotStartLowFlow() {
    assertFalse(LowFlowRules.shouldStartFlow(entry(65, control = true)))
    assertTrue(LowFlowRules.shouldStartFlow(entry(65)))
    assertTrue(LowFlowRules.shouldStartFlow(entry(65, manual = true)))
  }

  @Test
  fun emergencyTextIsExact() {
    assertEquals(
      "If the person cannot swallow or is unconscious, give nothing by mouth. Use glucagon and call emergency services.",
      LowFlowRules.EMERGENCY_TEXT,
    )
    assertEquals(15, LowFlowRules.RECHECK_MINUTES)
    assertEquals(15, LowFlowRules.FAST_CARBS_GRAMS)
  }
}
