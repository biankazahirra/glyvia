package app.glyvia.ble

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class MeterSyncWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
  override suspend fun doWork(): Result {
    return try {
      MeterSyncManager(applicationContext).sync()
      Result.success()
    } catch (_: MeterSyncException) {
      if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
    } catch (_: SecurityException) {
      Result.failure()
    } catch (_: Exception) {
      if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
    }
  }

  private companion object {
    const val MAX_ATTEMPTS = 3
  }
}
