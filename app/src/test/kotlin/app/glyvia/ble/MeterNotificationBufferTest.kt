package app.glyvia.ble

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class MeterNotificationBufferTest {
  @Test
  fun routesRacpIndicationToResponseChannel() = runBlocking {
    val buffer = MeterNotificationBuffer()

    buffer.onNotification(BleUuids.RACP, byteArrayOf(0x06, 0x00, 0x01, 0x01), "SN123")

    assertEquals(
      RacpIndication.Response(1, RacpResponse.SUCCESS),
      buffer.nextRacpIndication(),
    )
  }
}
