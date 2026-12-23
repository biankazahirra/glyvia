package app.glyvia.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertRulesTest {
  @Test
  fun thresholdValidationAndClampUseDefault() {
    assertTrue(AlertRules.isValidVeryHigh(100))
    assertTrue(AlertRules.isValidVeryHigh(600))
    assertFalse(AlertRules.isValidVeryHigh(99))
    assertFalse(AlertRules.isValidVeryHigh(601))
    assertEquals(250, AlertRules.clampVeryHigh(0))
    assertEquals(300, AlertRules.clampVeryHigh(300))
  }

  @Test
  fun lockScreenAlertTextShowsNoGlucoseValue() {
    for (level in listOf("low", "very_high")) {
      val title = AlertRules.alertTitle(level)
      val body = AlertRules.alertBody()
      assertFalse(title.any { it.isDigit() })
      assertFalse(body.any { it.isDigit() })
    }
  }

  @Test
  fun alertLevelRejectsUnknownPayload() {
    assertNull(AlertRules.alertLevel("normal"))
    assertNull(AlertRules.alertLevel(null))
    assertEquals("low", AlertRules.alertLevel("low"))
    assertEquals("very_high", AlertRules.alertLevel("very_high"))
  }

  @Test
  fun notificationIdIsStableForReading() {
    assertEquals(
      AlertRules.alertNotificationId("reading-1"),
      AlertRules.alertNotificationId("reading-1"),
    )
    assertEquals(239, AlertRules.alertNotificationId(null))
  }
}
