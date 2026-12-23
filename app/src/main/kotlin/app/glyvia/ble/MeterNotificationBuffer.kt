package app.glyvia.ble

import java.util.UUID
import kotlinx.coroutines.channels.Channel

internal class MeterNotificationBuffer {
  private val lock = Any()
  private val racpIndications = Channel<RacpIndication>(Channel.BUFFERED)
  private val measurements = mutableListOf<MeterReading>()
  private var capturing = false
  private var liveListener: ((MeterReading) -> Unit)? = null

  fun setLiveListener(listener: ((MeterReading) -> Unit)?) {
    synchronized(lock) { liveListener = listener }
  }

  fun beginCapture() {
    synchronized(lock) {
      measurements.clear()
      capturing = true
    }
  }

  fun endCapture(): List<MeterReading> = synchronized(lock) {
    capturing = false
    measurements.toList().also { measurements.clear() }
  }

  fun onNotification(uuid: UUID, value: ByteArray, meterSerial: String) {
    when (uuid) {
      BleUuids.MEASUREMENT -> {
        val reading = GlucoseMeasurementParser.parse(value, meterSerial)
        if (reading != null) {
          val listener = synchronized(lock) {
            if (capturing) {
              measurements.add(reading)
              null
            } else {
              liveListener
            }
          }
          listener?.invoke(reading)
        }
      }
      BleUuids.RACP -> {
        racpIndications.trySend(Racp.parseIndication(value))
      }
    }
  }

  suspend fun nextRacpIndication(): RacpIndication = racpIndications.receive()

  fun close(error: Throwable?) {
    racpIndications.close(error)
  }

  fun cancel() {
    racpIndications.cancel()
  }
}
