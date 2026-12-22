package app.glyvia.ble

import java.util.UUID
import kotlinx.coroutines.channels.Channel

internal class MeterNotificationBuffer {
  private val lock = Any()
  private val racpIndications = Channel<RacpIndication>(Channel.BUFFERED)
  private val measurements = mutableListOf<MeterReading>()

  fun onNotification(uuid: UUID, value: ByteArray, meterSerial: String) {
    when (uuid) {
      BleUuids.MEASUREMENT -> {
        val reading = GlucoseMeasurementParser.parse(value, meterSerial)
        if (reading != null) synchronized(lock) { measurements.add(reading) }
      }
      BleUuids.RACP -> {
        racpIndications.trySend(Racp.parseIndication(value))
      }
    }
  }

  suspend fun nextRacpIndication(): RacpIndication = racpIndications.receive()

  fun readings(): List<MeterReading> = synchronized(lock) { measurements.toList() }

  fun close(error: Throwable?) {
    racpIndications.close(error)
  }

  fun cancel() {
    racpIndications.cancel()
  }
}
