package app.glyvia.cloud

import android.content.Context

class SharingStore(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun viewerOwnerId(): String? = prefs.getString(KEY_VIEWER_OWNER, null)?.takeIf { it.isNotBlank() }

  fun setViewer(ownerId: String) {
    prefs.edit().putString(KEY_VIEWER_OWNER, ownerId).apply()
  }

  fun clearViewer() {
    prefs.edit().remove(KEY_VIEWER_OWNER).apply()
  }

  private companion object {
    const val PREFS = "glyvia_sharing"
    const val KEY_VIEWER_OWNER = "viewer_owner_id"
  }
}
