package app.glyvia.cloud

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.glyvia.GlyviaApp
import app.glyvia.reminders.AlertNotifier

class CloudSyncWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
  override suspend fun doWork(): Result {
    val container = GlyviaApp.from(applicationContext).container
    if (!container.cloudConfig.isConfigured) return Result.success()
    if (container.sharingStore.viewerOwnerId() != null) return Result.success()
    return when (val result = container.cloudSyncManager.uploadPending()) {
      is UploadResult.Success -> {
        container.cloudStatusStore.recordSuccess(System.currentTimeMillis())
        Result.success()
      }
      UploadResult.SignedOut -> Result.success()
      is UploadResult.Failed -> {
        if (container.cloudStatusStore.recordError(result.message)) {
          AlertNotifier.notifySyncFailed(applicationContext)
        }
        if (result.retryable) Result.retry() else Result.failure()
      }
    }
  }
}
