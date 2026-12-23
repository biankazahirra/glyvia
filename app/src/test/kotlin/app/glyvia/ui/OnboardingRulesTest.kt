package app.glyvia.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingRulesTest {
  @Test
  fun showsOnFreshInstall() {
    assertTrue(shouldShowOnboarding(seen = false, paired = false, viewer = false, hasEntries = false))
  }

  @Test
  fun hidesAfterSeen() {
    assertFalse(shouldShowOnboarding(seen = true, paired = false, viewer = false, hasEntries = false))
  }

  @Test
  fun hidesForExistingOwnerData() {
    assertFalse(shouldShowOnboarding(seen = false, paired = true, viewer = false, hasEntries = false))
    assertFalse(shouldShowOnboarding(seen = false, paired = false, viewer = false, hasEntries = true))
  }

  @Test
  fun hidesForViewer() {
    assertFalse(shouldShowOnboarding(seen = false, paired = false, viewer = true, hasEntries = false))
  }
}
