package app.glyvia.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ChartPointsTest {
  @Test
  fun normalizesTimeAndValue() {
    val points = normalizeChartPoints(listOf(1_000L to 100, 3_000L to 140, 5_000L to 120))

    assertEquals(0f, points[0].first, 0.0001f)
    assertEquals(0.5f, points[1].first, 0.0001f)
    assertEquals(1f, points[2].first, 0.0001f)
    assertEquals(100f, points[0].second, 0.0001f)
  }

  @Test
  fun spreadsEqualTimestampsInsteadOfProducingNaN() {
    val points = normalizeChartPoints(listOf(1_000L to 100, 1_000L to 120, 1_000L to 140))

    assertEquals(listOf(0f, 0.5f, 1f), points.map { it.first })
    assertEquals(120f, points[1].second, 0.0001f)
  }
}
