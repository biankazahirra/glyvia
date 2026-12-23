package app.glyvia.cloud

import android.content.Context

class CloudStatusStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  val lastSyncAt: Long?
    get() = prefs.getLong(KEY_SYNC, 0L).takeIf { it > 0L }

  val lastError: String?
    get() = prefs.getString(KEY_ERROR, null)

  fun recordSuccess(syncedAt: Long) {
    prefs.edit().putLong(KEY_SYNC, syncedAt).remove(KEY_ERROR).apply()
  }

  fun recordError(message: String): Boolean {
    val changed = prefs.getString(KEY_ERROR, null) != message
    prefs.edit().putString(KEY_ERROR, message).apply()
    return changed
  }

  private companion object {
    const val PREFS = "glyvia_cloud_status"
    const val KEY_SYNC = "last_sync_at"
    const val KEY_ERROR = "last_error"
  }
}
