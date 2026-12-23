package app.glyvia

import android.app.Application
import app.glyvia.ble.MeterAssociation
import app.glyvia.cloud.CloudAuthClient
import app.glyvia.cloud.CloudConfig
import app.glyvia.cloud.CloudRestClient
import app.glyvia.cloud.CloudSharingClient
import app.glyvia.cloud.CloudStatusStore
import app.glyvia.cloud.CloudSyncManager
import app.glyvia.cloud.CloudSyncScheduler
import app.glyvia.cloud.EncryptedSessionStore
import app.glyvia.cloud.FcmClient
import app.glyvia.cloud.FcmConfig
import app.glyvia.cloud.RoomCloudStore
import app.glyvia.cloud.SharingStore
import app.glyvia.cloud.UrlConnectionCloudHttp
import app.glyvia.cloud.ViewerPushRegistrar
import app.glyvia.cloud.ViewerSyncManager
import app.glyvia.data.DebugReadingStore
import app.glyvia.data.GlyviaDatabase
import app.glyvia.data.GlyviaRepository
import app.glyvia.reminders.AlertNotifier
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
    container.fcmClient.initialize()
    container.start()
    ReminderScheduler.createChannels(this)
    AlertNotifier.createChannels(this)
    ReminderScheduler.reschedule(this)
    MeterAssociation(this).ensureObserving()
    app.glyvia.ble.MeterBackgroundService.start(this)
  }

  private fun AppContainer.start() {
    appScope.launch {
      if (sharingStore.viewerOwnerId() == null) {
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
      if (
        container.cloudConfig.isConfigured &&
        container.cloudSessionStore.load() != null &&
        container.sharingStore.viewerOwnerId() == null
      ) {
        CloudSyncScheduler.scheduleUpload(this@GlyviaApp)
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
  val repository: GlyviaRepository = GlyviaRepository(database) { CloudSyncScheduler.scheduleUpload(app) }
  val cloudConfig: CloudConfig = CloudConfig(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY)
  val cloudHttp = UrlConnectionCloudHttp()
  val cloudSessionStore = EncryptedSessionStore(app)
  val cloudAuth = CloudAuthClient(cloudConfig, cloudHttp, cloudSessionStore)
  val cloudRest = CloudRestClient(cloudConfig, cloudHttp)
  val cloudSharing = CloudSharingClient(cloudConfig, cloudHttp)
  val cloudStatusStore = CloudStatusStore(app)
  val sharingStore = SharingStore(app)
  val fcmConfig = FcmConfig(
    BuildConfig.FIREBASE_API_KEY,
    BuildConfig.FIREBASE_APP_ID,
    BuildConfig.FIREBASE_PROJECT_ID,
    BuildConfig.FIREBASE_GCM_SENDER_ID,
  )
  val fcmClient = FcmClient(fcmConfig, app)
  val viewerPushRegistrar = ViewerPushRegistrar(
    tokenSource = fcmClient,
    sharing = cloudSharing,
    sessionProvider = { cloudAuth.ensureFreshSession() },
    viewerOwnerProvider = { sharingStore.viewerOwnerId() },
  )
  private val cloudStore = RoomCloudStore(database, repository)
  val cloudSyncManager: CloudSyncManager = CloudSyncManager(
    store = cloudStore,
    rest = cloudRest,
    sessionProvider = { cloudAuth.ensureFreshSession() },
  )
  val viewerSyncManager: ViewerSyncManager = ViewerSyncManager(
    rest = cloudRest,
    sharing = cloudSharing,
    cache = cloudStore,
    sessionProvider = { cloudAuth.ensureFreshSession() },
  )
}
