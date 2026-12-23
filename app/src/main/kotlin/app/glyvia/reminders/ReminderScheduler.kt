package app.glyvia.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.glyvia.MainActivity
import app.glyvia.R
import app.glyvia.domain.LowFlowRules
import app.glyvia.domain.ReminderRules
import java.time.Instant
import java.time.ZoneId

data class ReminderSettings(
  val glucoseEnabled: Boolean = false,
  val glucoseIntervalHours: Int = 4,
  val basalEnabled: Boolean = false,
  val basalMinuteOfDay: Int = 8 * 60,
  val lowRecheckAt: Long? = null,
) {
  val basalTimeLabel: String get() = "%02d:%02d".format(basalMinuteOfDay / 60, basalMinuteOfDay % 60)
}

object ReminderScheduler {
  private const val PREFS = "glyvia_reminders"
  private const val KEY_GLUCOSE_ENABLED = "glucose_enabled"
  private const val KEY_GLUCOSE_INTERVAL = "glucose_interval"
  private const val KEY_BASAL_ENABLED = "basal_enabled"
  private const val KEY_BASAL_MINUTE = "basal_minute"
  private const val KEY_LOW_RECHECK_AT = "low_recheck_at"

  private const val REQ_GLUCOSE = 201
  private const val REQ_BASAL = 202
  private const val REQ_LOW_FLOW = 203

  fun createChannels(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    manager.createNotificationChannel(
      NotificationChannel(
        ReminderRules.CHANNEL_LOW_FLOW,
        "Low glucose recheck",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply { description = "15 minute recheck timer after a low reading." },
    )
    manager.createNotificationChannel(
      NotificationChannel(
        ReminderRules.CHANNEL_GLUCOSE,
        "Glucose check reminders",
        NotificationManager.IMPORTANCE_DEFAULT,
      ),
    )
    manager.createNotificationChannel(
      NotificationChannel(
        ReminderRules.CHANNEL_BASAL,
        "Basal dose reminders",
        NotificationManager.IMPORTANCE_DEFAULT,
      ),
    )
    if (Build.VERSION.SDK_INT >= 36) {
      // Android 16+ keeps these channels visible if declared; no-op for existing channels.
    }
  }

  fun settings(context: Context): ReminderSettings {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    return ReminderSettings(
      glucoseEnabled = prefs.getBoolean(KEY_GLUCOSE_ENABLED, false),
      glucoseIntervalHours = prefs.getInt(KEY_GLUCOSE_INTERVAL, 4),
      basalEnabled = prefs.getBoolean(KEY_BASAL_ENABLED, false),
      basalMinuteOfDay = prefs.getInt(KEY_BASAL_MINUTE, 8 * 60),
      lowRecheckAt = prefs.getLong(KEY_LOW_RECHECK_AT, 0L).takeIf { it > 0L },
    )
  }

  fun updateGlucose(context: Context, enabled: Boolean, intervalHours: Int) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
      .putBoolean(KEY_GLUCOSE_ENABLED, enabled)
      .putInt(KEY_GLUCOSE_INTERVAL, intervalHours)
      .apply()
    if (enabled) scheduleGlucose(context, System.currentTimeMillis()) else cancelGlucose(context)
  }

  fun updateBasal(context: Context, enabled: Boolean, minuteOfDay: Int) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
      .putBoolean(KEY_BASAL_ENABLED, enabled)
      .putInt(KEY_BASAL_MINUTE, minuteOfDay)
      .apply()
    if (enabled) scheduleBasal(context, System.currentTimeMillis()) else cancelBasal(context)
  }

  fun reschedule(context: Context) {
    val current = settings(context)
    if (current.glucoseEnabled) scheduleGlucose(context, System.currentTimeMillis())
    if (current.basalEnabled) scheduleBasal(context, System.currentTimeMillis())
    current.lowRecheckAt?.let { if (it > System.currentTimeMillis()) scheduleLowFlow(context, it) }
  }

  fun scheduleLowFlow(context: Context, triggerAtMillis: Long) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
      .putLong(KEY_LOW_RECHECK_AT, triggerAtMillis)
      .apply()
    setAlarm(
      context,
      AlarmManager.RTC_WAKEUP,
      triggerAtMillis,
      lowFlowIntent(context),
    )
  }

  fun clearLowFlow(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
      .remove(KEY_LOW_RECHECK_AT)
      .apply()
    alarmManager(context)?.cancel(lowFlowIntent(context))
  }

  private fun scheduleGlucose(context: Context, nowMillis: Long) {
    val hours = settings(context).glucoseIntervalHours.coerceIn(1, 24)
    val triggerAt = nowMillis + hours * 60L * 60L * 1000L
    setAlarm(context, AlarmManager.RTC_WAKEUP, triggerAt, glucoseIntent(context))
  }

  private fun cancelGlucose(context: Context) {
    alarmManager(context)?.cancel(glucoseIntent(context))
  }

  private fun scheduleBasal(context: Context, nowMillis: Long) {
    val minute = settings(context).basalMinuteOfDay
    val triggerAt = ReminderRules.nextOccurrenceAfter(nowMillis, minute)
    setAlarm(context, AlarmManager.RTC_WAKEUP, triggerAt, basalIntent(context))
  }

  private fun cancelBasal(context: Context) {
    alarmManager(context)?.cancel(basalIntent(context))
  }

  private fun setAlarm(context: Context, type: Int, triggerAt: Long, pendingIntent: PendingIntent) {
    val manager = alarmManager(context) ?: return
    val canExact = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
    try {
      if (canExact) manager.setExactAndAllowWhileIdle(type, triggerAt, pendingIntent)
      else manager.setAndAllowWhileIdle(type, triggerAt, pendingIntent)
    } catch (_: SecurityException) {
      manager.setAndAllowWhileIdle(type, triggerAt, pendingIntent)
    }
  }

  private fun alarmManager(context: Context): AlarmManager? =
    context.getSystemService(AlarmManager::class.java)

  private fun glucoseIntent(context: Context): PendingIntent {
    val intent = Intent(context, ReminderReceiver::class.java).setAction(ReminderRules.ACTION_GLUCOSE)
    return PendingIntent.getBroadcast(context, REQ_GLUCOSE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  }

  private fun basalIntent(context: Context): PendingIntent {
    val intent = Intent(context, ReminderReceiver::class.java).setAction(ReminderRules.ACTION_BASAL)
    return PendingIntent.getBroadcast(context, REQ_BASAL, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  }

  private fun lowFlowIntent(context: Context): PendingIntent {
    val intent = Intent(context, ReminderReceiver::class.java).setAction(ReminderRules.ACTION_LOW_FLOW)
    return PendingIntent.getBroadcast(context, REQ_LOW_FLOW, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  }

  fun notifyLowRecheck(context: Context) {
    notify(
      context = context,
      id = ReminderRules.ID_LOW_FLOW,
      channel = ReminderRules.CHANNEL_LOW_FLOW,
      title = "Time to check your glucose again",
      text = "15 minutes have passed since a low reading. ${LowFlowRules.EMERGENCY_TEXT}",
    )
  }

  fun notifyGlucoseCheck(context: Context) {
    notify(
      context = context,
      id = ReminderRules.ID_GLUCOSE,
      channel = ReminderRules.CHANNEL_GLUCOSE,
      title = "Time to check your glucose",
      text = "Open Glyvia and log your glucose.",
    )
  }

  fun notifyBasalReminder(context: Context) {
    notify(
      context = context,
      id = ReminderRules.ID_BASAL,
      channel = ReminderRules.CHANNEL_BASAL,
      title = "Basal dose reminder",
      text = "Nothing logged for your basal dose today. Open Glyvia to log it.",
    )
  }

  private fun notify(context: Context, id: Int, channel: String, title: String, text: String) {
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
    val notification = NotificationCompat.Builder(context, channel)
      .setSmallIcon(R.drawable.ic_stat_glyvia)
      .setContentTitle(title)
      .setContentText(text)
      .setStyle(NotificationCompat.BigTextStyle().bigText(text))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
      .setContentIntent(contentIntent)
      .setAutoCancel(true)
      .build()
    NotificationManagerCompat.from(context).notify(id, notification)
  }

  fun scheduledLowRecheckAt(epochMillis: Long): Long = epochMillis

  fun lowRecheckRemaining(nowMillis: Long, recheckAt: Long?): Long =
    (recheckAt ?: 0L).let { if (it <= 0L) 0L else (it - nowMillis).coerceAtLeast(0L) }

  fun formatLocalTime(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalTime().let {
      "%02d:%02d".format(it.hour, it.minute)
    }
}
