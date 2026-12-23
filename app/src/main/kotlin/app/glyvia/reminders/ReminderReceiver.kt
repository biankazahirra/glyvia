package app.glyvia.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.glyvia.GlyviaApp
import app.glyvia.ble.MeterBackgroundService
import app.glyvia.cloud.CloudSyncScheduler
import app.glyvia.domain.ReminderRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      ReminderRules.ACTION_LOW_FLOW -> {
        ReminderScheduler.notifyLowRecheck(context)
        ReminderScheduler.clearLowFlow(context)
      }
      ReminderRules.ACTION_GLUCOSE -> {
        ReminderScheduler.notifyGlucoseCheck(context)
        val settings = ReminderScheduler.settings(context)
        if (settings.glucoseEnabled) {
          ReminderScheduler.updateGlucose(context, true, settings.glucoseIntervalHours)
        }
      }
      ReminderRules.ACTION_BASAL -> {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
          try {
            val app = context.applicationContext as GlyviaApp
            val logged = app.container.repository.hasBasalLoggedToday()
            if (!logged) ReminderScheduler.notifyBasalReminder(context)
            val settings = ReminderScheduler.settings(context)
            if (settings.basalEnabled) {
              val nextMinute = settings.basalMinuteOfDay
              ReminderScheduler.updateBasal(context, true, nextMinute)
            }
          } finally {
            pendingResult.finish()
          }
        }
      }
    }
  }
}

class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
      ReminderScheduler.createChannels(context)
      AlertNotifier.createChannels(context)
      ReminderScheduler.reschedule(context)
      MeterBackgroundService.start(context)
      val container = GlyviaApp.from(context).container
      if (
        container.cloudConfig.isConfigured &&
        container.sharingStore.viewerOwnerId() == null &&
        container.cloudSessionStore.load() != null
      ) {
        CloudSyncScheduler.scheduleUpload(context)
      }
    }
  }
}
