package app.glyvia.ble

import android.content.Context
import app.glyvia.GlyviaApp

class MeterSyncManager(context: Context) {
  private val appContext = context.applicationContext
  private val repository = GlyviaApp.from(appContext).container.repository
  private val association = MeterAssociation(appContext)
  private val client = MeterBleClient(appContext)

  suspend fun sync(forceAll: Boolean = false): SyncSummary {
    val device = association.associatedDevice() ?: throw MeterSyncException("No meter paired")
    val state = repository.getSyncState()
    val lastSequence = if (forceAll) null else state?.lastSequence
    val result = client.sync(device, lastSequence)
    val maxSequence = result.readings.maxOfOrNull { it.sequence } ?: lastSequence
    val added = repository.recordMeterSync(result.serial, result.readings, maxSequence)
    val total = repository.getEntries().count { !it.isControl }
    return SyncSummary(
      fetched = result.readings.size,
      added = added,
      total = total,
      noRecords = result.noRecords,
    )
  }
}
