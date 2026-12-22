package app.glyvia

import android.app.Application
import app.glyvia.ble.MeterAssociation

class GlyviaApp : Application() {
  override fun onCreate() {
    super.onCreate()
    MeterAssociation(this).ensureObserving()
  }
}
