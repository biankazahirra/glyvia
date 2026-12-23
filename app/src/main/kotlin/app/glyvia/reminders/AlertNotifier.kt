package app.glyvia.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.glyvia.MainActivity
import app.glyvia.R
import app.glyvia.domain.AlertRules

object AlertNotifier {
  const val CHANNEL_ALERTS = "glyvia_alerts_v2"
  const val CHANNEL_READINGS = "glyvia_readings"
  const val CHANNEL_SYNC = "glyvia_sync_failures"
  const val CHANNEL_METER_SERVICE = "glyvia_meter_service"
  private const val ID_SYNC = 240
  private const val PREFS = "glyvia_alert_settings"
  private const val KEY_VERY_HIGH = "very_high"

  fun createChannels(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_ALERTS,
        "Glucose alerts",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Urgent notifications for low and very high readings."
        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
      },
    )
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_READINGS,
        "Glucose readings",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Notifications for every new normal glucose reading."
        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
      },
    )
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_SYNC,
        "Sync failures",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Tells the Owner when cloud sync fails and changes stay on the phone."
      },
    )
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_METER_SERVICE,
        "Meter sync",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Persistent notification while Glyvia keeps the paired meter connected."
        lockscreenVisibility = Notification.VISIBILITY_PRIVATE
      },
    )
  }

  fun saveVeryHighThreshold(context: Context, value: Int) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
      .putInt(KEY_VERY_HIGH, AlertRules.clampVeryHigh(value))
      .apply()
  }

  fun veryHighThreshold(context: Context): Int {
    val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .getInt(KEY_VERY_HIGH, AlertRules.DEFAULT_VERY_HIGH)
    return AlertRules.clampVeryHigh(stored)
  }

  fun notifyReading(
    context: Context,
    readingId: String?,
    mgDl: Int?,
    status: String?,
    source: String?,
    measuredAt: Long,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    if (!AlertRules.isFresh(measuredAt, nowMillis)) return
    val level = AlertRules.readingLevel(mgDl, status, veryHighThreshold(context)) ?: return
    val body = AlertRules.alertBody(level, mgDl, status, source) ?: return
    val urgent = level != "normal"
    notify(
      context = context,
      id = AlertRules.alertNotificationId(readingId),
      channel = if (urgent) CHANNEL_ALERTS else CHANNEL_READINGS,
      title = AlertRules.alertTitle(level),
      text = body,
      highPriority = urgent,
      public = true,
    )
  }

  fun notifySyncFailed(context: Context) {
    notify(
      context = context,
      id = ID_SYNC,
      channel = CHANNEL_SYNC,
      title = "Couldn't sync your data",
      text = "Your changes are still on this phone. Open Glyvia and tap Sync now to try again.",
      highPriority = false,
      public = false,
    )
  }

  private fun notify(
    context: Context,
    id: Int,
    channel: String,
    title: String,
    text: String,
    highPriority: Boolean,
    public: Boolean,
  ) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentIntent = PendingIntent.getActivity(
      context,
      id,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val builder = NotificationCompat.Builder(context, channel)
      .setSmallIcon(R.drawable.ic_stat_glyvia)
      .setContentTitle(title)
      .setContentText(text)
      .setStyle(NotificationCompat.BigTextStyle().bigText(text))
      .setPriority(if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
      .setVisibility(if (public) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_PRIVATE)
      .setContentIntent(contentIntent)
      .setAutoCancel(true)
    if (highPriority) builder.setCategory(NotificationCompat.CATEGORY_MESSAGE)
    NotificationManagerCompat.from(context).notify(id, builder.build())
  }
}
