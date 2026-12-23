package app.glyvia.cloud

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

data class FcmConfig(
  val apiKey: String,
  val appId: String,
  val projectId: String,
  val senderId: String,
) {
  val isConfigured: Boolean
    get() = apiKey.isNotBlank() && appId.isNotBlank() && projectId.isNotBlank() && senderId.isNotBlank()
}

interface FcmTokenSource {
  suspend fun currentToken(): String?
}

class FcmClient(
  private val config: FcmConfig,
  private val app: Application,
) : FcmTokenSource {
  fun initialize() {
    if (!config.isConfigured) return
    if (FirebaseApp.getApps(app).isNotEmpty()) return
    FirebaseApp.initializeApp(
      app,
      FirebaseOptions.Builder()
        .setApplicationId(config.appId)
        .setApiKey(config.apiKey)
        .setProjectId(config.projectId)
        .setGcmSenderId(config.senderId)
        .build(),
    )
  }

  override suspend fun currentToken(): String? {
    if (!config.isConfigured || FirebaseApp.getApps(app).isEmpty()) return null
    return suspendCancellableCoroutine { continuation ->
      FirebaseMessaging.getInstance().token
        .addOnCompleteListener { task ->
          if (!continuation.isActive) return@addOnCompleteListener
          val token = runCatching { if (task.isSuccessful) task.result else null }.getOrNull()
          continuation.resume(token?.takeIf { it.isNotBlank() })
        }
    }
  }
}
