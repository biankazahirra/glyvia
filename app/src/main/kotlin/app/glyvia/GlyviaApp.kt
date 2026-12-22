package app.glyvia

import android.app.Application
import app.glyvia.ble.MeterAssociation
import app.glyvia.data.DebugReadingStore
import app.glyvia.data.GlyviaDatabase
import app.glyvia.data.GlyviaRepository
import app.glyvia.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GlyviaApp : Application() {
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val container: AppContainer by lazy { AppContainer(this) }

  override fun onCreate() {
    super.onCreate()
    container.start()
    ReminderScheduler.createChannels(this)
    ReminderScheduler.reschedule(this)
    MeterAssociation(this).ensureObserving()
  }

  private fun AppContainer.start() {
    appScope.launch {
      repository.ensureSeeded()
      val legacy = DebugReadingStore(this@GlyviaApp)
      if (database.syncStateDao().get() == null) {
        val old = legacy.readings()
        if (old.isNotEmpty()) {
          repository.importLegacyReadings(old)
          old.maxOfOrNull { it.sequence }?.let { max ->
            database.syncStateDao().save(
              app.glyvia.data.MeterSyncStateEntity(
                id = 1,
                lastSerial = legacy.lastSerial(),
                lastSequence = max,
                lastSyncAt = legacy.lastSyncAt(),
              ),
            )
          }
        }
      }
    }
  }

  companion object {
    fun from(context: android.content.Context): GlyviaApp =
      context.applicationContext as GlyviaApp
  }
}

class AppContainer(app: Application) {
  val database: GlyviaDatabase = GlyviaDatabase.get(app)
  val repository: GlyviaRepository = GlyviaRepository(database)
}
