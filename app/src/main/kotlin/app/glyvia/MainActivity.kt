package app.glyvia

import android.bluetooth.BluetoothDevice
import android.companion.CompanionDeviceManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.glyvia.ble.MeterAssociation
import app.glyvia.ui.GlyviaAppUi
import app.glyvia.ui.GlyviaViewModel
import app.glyvia.ui.theme.GlyviaTheme

class MainActivity : ComponentActivity() {
  private val viewModel: GlyviaViewModel by viewModels { GlyviaViewModel.factory(application) }
  private val association by lazy { MeterAssociation(this) }
  private var associationHandled = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      GlyviaTheme {
        GlyviaAppUi(
          viewModel = viewModel,
          onPairMeter = ::requestAssociation,
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.refreshMeterState()
    app.glyvia.ble.MeterBackgroundService.start(applicationContext)
  }

  private fun requestAssociation() {
    associationHandled = false
    association.startAssociation(
      activity = this,
      onPending = { intentSender ->
        try {
          startIntentSenderForResult(intentSender, REQUEST_ASSOCIATE, null, 0, 0, 0)
        } catch (_: Exception) {
          viewModel.onAssociationFailed("the device picker didn't open")
        }
      },
      onFailure = { message -> viewModel.onAssociationFailed(message) },
      onCreated = { mac, id -> handleAssociated(mac, id) },
    )
  }

  private fun handleAssociated(mac: String?, id: Int?) {
    if (mac.isNullOrBlank()) {
      viewModel.onAssociationFailed("no meter selected")
      return
    }
    association.saveAssociation(mac, id)
    association.ensureObserving()
    if (!associationHandled) {
      associationHandled = true
      viewModel.onAssociated(mac, id)
    }
  }

  @Deprecated("Deprecated in Java")
  override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)
    if (requestCode != REQUEST_ASSOCIATE) return
    if (resultCode != RESULT_OK) {
      viewModel.onAssociationFailed("pairing was cancelled")
      return
    }
    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) {
      data?.getParcelableExtra(CompanionDeviceManager.EXTRA_DEVICE, BluetoothDevice::class.java)
    } else {
      @Suppress("DEPRECATION")
      data?.getParcelableExtra(CompanionDeviceManager.EXTRA_DEVICE)
    }
    if (device == null) {
      viewModel.onAssociationFailed("no meter selected")
      return
    }
    val id = association.findAssociationId(device.address) ?: association.associationId()
    handleAssociated(device.address, id)
  }

  private companion object {
    const val REQUEST_ASSOCIATE = 41
  }
}
