package app.glyvia.ble

import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import androidx.annotation.RequiresApi
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

class MeterPresenceService : CompanionDeviceService() {
  @Deprecated("Deprecated in Java")
  override fun onDeviceAppeared(address: String) {
    enqueueSync()
  }

  @RequiresApi(36)
  override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
    if (event.event == DevicePresenceEvent.EVENT_BLE_APPEARED ||
      event.event == DevicePresenceEvent.EVENT_BT_CONNECTED
    ) {
      enqueueSync()
    }
  }

  private fun enqueueSync() {
    MeterBackgroundService.start(applicationContext)
    WorkManager.getInstance(applicationContext).enqueueUniqueWork(
      WORK_NAME,
      ExistingWorkPolicy.KEEP,
      OneTimeWorkRequestBuilder<MeterSyncWorker>().build(),
    )
  }

  private companion object {
    const val WORK_NAME = "meter-presence-sync"
  }
}
