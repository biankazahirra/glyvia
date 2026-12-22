package app.glyvia.cloud

interface ViewerCache {
  suspend fun cache(snapshot: CloudSnapshot)
  suspend fun clearCache()
}

sealed interface ViewerSyncResult {
  data class Success(val items: Int) : ViewerSyncResult
  data object SignedOut : ViewerSyncResult
  data object Revoked : ViewerSyncResult
  data class Failed(val message: String, val retryable: Boolean) : ViewerSyncResult
}

class ViewerSyncManager(
  private val rest: CloudRestClient,
  private val sharing: CloudSharingClient,
  private val cache: ViewerCache,
  private val sessionProvider: suspend () -> CloudSession?,
) {
  suspend fun refresh(): ViewerSyncResult {
    val session = try {
      sessionProvider()
    } catch (e: CloudNetworkException) {
      return ViewerSyncResult.Failed(e.message ?: "Could not reach cloud", retryable = true)
    } catch (e: CloudAuthException) {
      return ViewerSyncResult.Failed(e.message ?: "Sign in failed", retryable = e.isRetryable())
    } ?: return ViewerSyncResult.SignedOut

    return try {
      val ownerId = sharing.activeViewerOwner(session)
      if (ownerId == null) {
        cache.clearCache()
        ViewerSyncResult.Revoked
      } else {
        val snapshot = rest.fetchSnapshot(session.accessToken)
        cache.cache(snapshot)
        ViewerSyncResult.Success(snapshot.itemCount())
      }
    } catch (e: CloudRestException) {
      ViewerSyncResult.Failed(e.message ?: "Cloud request failed", retryable = e.isRetryable())
    } catch (e: CloudNetworkException) {
      ViewerSyncResult.Failed(e.message ?: "Could not reach cloud", retryable = true)
    } catch (e: CloudAuthException) {
      ViewerSyncResult.Failed(e.message ?: "Sign in failed", retryable = e.isRetryable())
    }
  }

  suspend fun clearCache() {
    cache.clearCache()
  }

  private fun CloudRestException.isRetryable(): Boolean =
    statusCode >= 500 || statusCode == 408 || statusCode == 429

  private fun CloudAuthException.isRetryable(): Boolean =
    statusCode == null || statusCode >= 500 || statusCode == 408 || statusCode == 429
}
