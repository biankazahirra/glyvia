package app.glyvia.ble

import android.content.Context
import app.glyvia.data.DebugReadingStore

class MeterSyncManager(context: Context) {
  private val appContext = context.applicationContext
  private val store = DebugReadingStore(appContext)
  private val association = MeterAssociation(appContext)
  private val client = MeterBleClient(appContext)

  suspend fun sync(forceAll: Boolean = false): SyncSummary {
    val device = association.associatedDevice() ?: throw MeterSyncException("No meter paired")
    val lastSerial = store.lastSerial()
    val lastSequence = if (forceAll || lastSerial == null) null else store.lastSequenceFor(lastSerial)
    val result = client.sync(device, lastSequence)
    val added = store.addAll(result.serial, result.readings)
    result.readings.maxOfOrNull { it.sequence }?.let { maxSequence ->
      store.recordLastSequence(maxSequence, result.serial)
    }
    return SyncSummary(
      fetched = result.readings.size,
      added = added,
      total = store.readings().size,
      noRecords = result.noRecords,
    )
  }
}
