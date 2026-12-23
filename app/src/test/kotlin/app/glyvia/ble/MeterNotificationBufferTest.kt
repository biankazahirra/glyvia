package app.glyvia.ble

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

  @Test
  fun dispatchesMeasurementToLiveListenerOutsideCapture() {
    val buffer = MeterNotificationBuffer()
    val received = mutableListOf<MeterReading>()
    buffer.setLiveListener { received.add(it) }

    buffer.onNotification(BleUuids.MEASUREMENT, packet(sequence = 1), "SN123")

    assertEquals(1, received.size)
    assertEquals(120, received.single().mgDl)
    assertTrue(buffer.endCapture().isEmpty())
  }

  @Test
  fun capturesMeasurementsDuringSyncAndSuppressesLiveListener() {
    val buffer = MeterNotificationBuffer()
    val live = mutableListOf<MeterReading>()
    buffer.setLiveListener { live.add(it) }
    buffer.beginCapture()

    buffer.onNotification(BleUuids.MEASUREMENT, packet(sequence = 2), "SN123")
    val captured = buffer.endCapture()

    assertEquals(1, captured.size)
    assertEquals(2, captured.single().sequence)
    assertTrue(live.isEmpty())

    buffer.onNotification(BleUuids.MEASUREMENT, packet(sequence = 3), "SN123")
    assertEquals(1, live.size)
    assertEquals(3, live.single().sequence)
  }

  private fun packet(sequence: Int): ByteArray =
    byteArrayOf(
      0x02,
      (sequence and 0xFF).toByte(),
      ((sequence ushr 8) and 0xFF).toByte(),
      0xEA.toByte(), 0x07,
      12,
      22,
      8,
      30,
      15,
      0x78,
      0xB0.toByte(),
      0x11,
    )
}
