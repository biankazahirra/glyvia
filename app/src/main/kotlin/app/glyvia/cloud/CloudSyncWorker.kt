package app.glyvia.cloud

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.glyvia.GlyviaApp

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
        container.cloudStatusStore.recordError(result.message)
        if (result.retryable) Result.retry() else Result.failure()
      }
    }
  }
}
