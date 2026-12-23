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
    AlertNotifier.notifyAlert(applicationContext, data["level"], data["reading_id"])
  }
}
