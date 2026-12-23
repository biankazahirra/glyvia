package app.glyvia.ble

import android.content.Context
import app.glyvia.GlyviaApp
import app.glyvia.data.MeterReadingEntity
import app.glyvia.reminders.AlertNotifier

class MeterSyncManager(context: Context) {
  private val appContext = context.applicationContext
  private val app = GlyviaApp.from(appContext)
  private val repository = app.container.repository
  private val association = MeterAssociation(appContext)
  private val client = MeterBleClient(appContext)

  suspend fun sync(forceAll: Boolean = false): SyncSummary {
    val device = association.associatedDevice() ?: throw MeterSyncException("No meter paired")
    val state = repository.getSyncState()
    val lastSequence = if (forceAll) null else state?.lastSequence
    val result = client.sync(device, lastSequence)
    val maxSequence = result.readings.maxOfOrNull { it.sequence } ?: lastSequence
    val added = repository.recordMeterSync(result.serial, result.readings, maxSequence)
    notifyAdded(added)
    val total = repository.getEntries().count { !it.isControl }
    return SyncSummary(
      fetched = result.readings.size,
      added = added.size,
      total = total,
      noRecords = result.noRecords,
    )
  }

  suspend fun recordIncoming(reading: MeterReading): Int {
    val state = repository.getSyncState()
    val lastSequence = maxOf(state?.lastSequence ?: 0, reading.sequence)
    val added = repository.recordMeterSync(reading.meterSerial, listOf(reading), lastSequence)
    notifyAdded(added)
    return added.size
  }

  private fun notifyAdded(entities: List<MeterReadingEntity>) {
    if (entities.isEmpty() || app.container.sharingStore.viewerOwnerId() != null) return
    entities.filter { it.sampleType != 10 }.forEach { entity ->
      AlertNotifier.notifyReading(
        context = appContext,
        readingId = entity.id,
        mgDl = entity.mgDl,
        status = entity.status,
        source = "meter",
        measuredAt = entity.meterTime,
      )
    }
  }
}
