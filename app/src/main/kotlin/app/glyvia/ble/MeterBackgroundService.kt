package app.glyvia.ble

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.glyvia.GlyviaApp
import app.glyvia.MainActivity
import app.glyvia.R
import app.glyvia.reminders.AlertNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal suspend fun disconnectedWithin(live: MeterLiveConnection, timeoutMs: Long): Boolean =
  withTimeoutOrNull(timeoutMs) {
    live.awaitDisconnected()
    Unit
  } != null

class MeterBackgroundService : Service() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val association by lazy { MeterAssociation(this) }
  private val client by lazy { MeterBleClient(this) }
  private val incoming = Channel<MeterReading>(Channel.UNLIMITED)
  private var loopJob: Job? = null
  @Volatile private var activeLive: MeterLiveConnection? = null

  override fun onCreate() {
    super.onCreate()
    AlertNotifier.createChannels(this)
    try {
      startForeground(
        NOTIFICATION_ID,
        buildServiceNotification(),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
      )
    } catch (_: Exception) {
      stopSelf()
      return
    }
    scope.launch {
      for (reading in incoming) {
        try {
          MeterSyncManager(applicationContext).recordIncoming(reading)
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
          // Keep the live connection; the next reading or reconnect can retry.
        }
      }
    }
    if (canRun()) {
      loopJob = scope.launch { runLoop() }
    } else {
      stopSelf()
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (!canRun()) {
      stopSelf()
      return START_NOT_STICKY
    }
    if (loopJob?.isActive != true) {
      loopJob = scope.launch { runLoop() }
    }
    return START_STICKY
  }

  override fun onDestroy() {
    activeLive?.let { runCatching { it.close() } }
    activeLive = null
    scope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private suspend fun runLoop() {
    var backoff = INITIAL_BACKOFF_MS
    while (currentCoroutineContext().isActive && canRun()) {
      val device = association.associatedDevice() ?: break
      var live: MeterLiveConnection? = null
      try {
        live = client.openLive(device) { reading -> incoming.trySend(reading) }
        activeLive = live
        backoff = INITIAL_BACKOFF_MS
        while (currentCoroutineContext().isActive) {
          try {
            MeterSyncManager(applicationContext).sync()
          } catch (e: CancellationException) {
            throw e
          } catch (_: Exception) {
            // Force a reconnect when catch-up fails on a stale or silent link.
            break
          }
          if (disconnectedWithin(live, POLL_INTERVAL_MS)) break
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: SecurityException) {
        break
      } catch (_: Exception) {
        // Reconnect with backoff.
      } finally {
        if (live != null) {
          withContext(NonCancellable) { runCatching { client.closeLive(live) } }
          if (activeLive === live) activeLive = null
        }
      }
      if (!currentCoroutineContext().isActive || !canRun()) break
      delay(backoff)
      backoff = (backoff * 2).coerceAtMost(MAX_BACKOFF_MS)
    }
    stopSelf()
  }

  private fun canRun(): Boolean {
    val app = applicationContext as? GlyviaApp ?: return false
    if (app.container.sharingStore.viewerOwnerId() != null) return false
    if (association.associatedMac() == null) return false
    return ContextCompat.checkSelfPermission(
      this,
      Manifest.permission.BLUETOOTH_CONNECT,
    ) == PackageManager.PERMISSION_GRANTED
  }

  private fun buildServiceNotification(): Notification {
    val intent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentIntent = PendingIntent.getActivity(
      this,
      NOTIFICATION_ID,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    return NotificationCompat.Builder(this, AlertNotifier.CHANNEL_METER_SERVICE)
      .setSmallIcon(R.drawable.ic_stat_glyvia)
      .setContentTitle("Meter sync active")
      .setContentText("Keeping your paired meter connected in the background.")
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
      .setContentIntent(contentIntent)
      .setOngoing(true)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .build()
  }

  companion object {
    private const val NOTIFICATION_ID = 250
    private const val INITIAL_BACKOFF_MS = 15_000L
    private const val MAX_BACKOFF_MS = 60_000L
    private const val POLL_INTERVAL_MS = 30_000L

    fun start(context: Context) {
      val app = context.applicationContext as? GlyviaApp ?: return
      if (app.container.sharingStore.viewerOwnerId() != null) return
      if (MeterAssociation(context).associatedMac() == null) return
      if (ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.BLUETOOTH_CONNECT,
        ) != PackageManager.PERMISSION_GRANTED
      ) {
        return
      }
      try {
        ContextCompat.startForegroundService(
          context,
          Intent(context, MeterBackgroundService::class.java),
        )
      } catch (_: Exception) {
        // Android can block background starts; the next app open or boot retries.
      }
    }
  }
}
