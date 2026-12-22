package app.glyvia.ble

import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class MeterGattGateTest {
  @Test
  fun serializesConcurrentMeterOperations() = runBlocking {
    var active = 0
    var maxActive = 0
    val jobs = (1..3).map {
      launch {
        MeterGattGate.run {
          active++
          maxActive = maxOf(maxActive, active)
          delay(20)
          active--
        }
      }
    }
    jobs.joinAll()

    assertEquals(1, maxActive)
  }
}
