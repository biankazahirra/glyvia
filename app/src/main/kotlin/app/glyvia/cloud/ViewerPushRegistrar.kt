package app.glyvia.cloud

class ViewerPushRegistrar(
  private val tokenSource: FcmTokenSource,
  private val sharing: CloudSharingClient,
  private val sessionProvider: suspend () -> CloudSession?,
  private val viewerOwnerProvider: () -> String?,
  private val clock: () -> Long = System::currentTimeMillis,
) {
  suspend fun registerCurrentToken(): Boolean {
    if (viewerOwnerProvider() == null) return false
    val token = tokenSource.currentToken() ?: return false
    return registerToken(token)
  }

  suspend fun registerToken(token: String): Boolean {
    val cleanToken = token.trim()
    if (cleanToken.isEmpty() || viewerOwnerProvider() == null) return false
    val session = sessionProvider() ?: return false
    sharing.registerDeviceToken(session, cleanToken, clock())
    return true
  }

  suspend fun unregisterCurrentToken() {
    val session = sessionProvider() ?: return
    val token = tokenSource.currentToken() ?: return
    runCatching { sharing.removeDeviceToken(session, token) }
  }
}
