package app.glyvia.reminders

import android.Manifest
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
  const val CHANNEL_ALERTS = "glyvia_alerts"
  const val CHANNEL_SYNC = "glyvia_sync_failures"
  private const val ID_SYNC = 240

  fun createChannels(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_ALERTS,
        "Glucose alerts",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Urgent alerts for low and very high readings shared by the Owner."
        lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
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
  }

  fun notifyAlert(context: Context, level: String?, readingId: String?) {
    val cleanLevel = AlertRules.alertLevel(level) ?: return
    notify(
      context = context,
      id = AlertRules.alertNotificationId(readingId),
      channel = CHANNEL_ALERTS,
      title = AlertRules.alertTitle(cleanLevel),
      text = AlertRules.alertBody(),
      highPriority = true,
    )
  }

  fun notifySyncFailed(context: Context) {
    notify(
      context = context,
      id = ID_SYNC,
      channel = CHANNEL_SYNC,
      title = "Cloud sync failed",
      text = "Your changes stay on this phone. Open Glyvia and tap Sync now to retry.",
      highPriority = false,
    )
  }

  private fun notify(
    context: Context,
    id: Int,
    channel: String,
    title: String,
    text: String,
    highPriority: Boolean,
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
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
      .setContentIntent(contentIntent)
      .setAutoCancel(true)
    if (highPriority) builder.setCategory(NotificationCompat.CATEGORY_MESSAGE)
    NotificationManagerCompat.from(context).notify(id, builder.build())
  }
}
