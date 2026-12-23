package app.glyvia.cloud

import app.glyvia.GlyviaApp
import app.glyvia.reminders.AlertNotifier
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GlyviaMessagingService : FirebaseMessagingService() {
  override fun onNewToken(token: String) {
    val app = applicationContext as? GlyviaApp ?: return
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      runCatching { app.container.viewerPushRegistrar.registerToken(token) }
    }
  }

  override fun onMessageReceived(message: RemoteMessage) {
    val data = message.data
    if (data["type"] != "glyvia_alert") return
    val now = System.currentTimeMillis()
    AlertNotifier.notifyReading(
      context = applicationContext,
      readingId = data["reading_id"],
      mgDl = data["mg_dl"]?.toIntOrNull(),
      status = data["status"],
      source = data["source"],
      measuredAt = data["reading_at"]?.toLongOrNull() ?: now,
      nowMillis = now,
    )
  }
}
