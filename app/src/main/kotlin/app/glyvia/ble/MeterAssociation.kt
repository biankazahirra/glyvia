package app.glyvia.ble

import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import androidx.annotation.RequiresApi
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

class MeterAssociation(context: Context) {
  private val appContext = context.applicationContext
  private val cdm = appContext.getSystemService(CompanionDeviceManager::class.java)
  private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun associatedMac(): String? = prefs.getString(KEY_MAC, null)

  fun associationId(): Int? =
    if (prefs.contains(KEY_ASSOCIATION_ID)) prefs.getInt(KEY_ASSOCIATION_ID, -1).takeIf { it >= 0 } else null

  fun saveAssociation(mac: String?, associationId: Int?) {
    if (mac.isNullOrBlank() && associationId == null) return
    val editor = prefs.edit()
    if (!mac.isNullOrBlank()) editor.putString(KEY_MAC, mac.uppercase(Locale.ROOT))
    if (associationId != null && associationId >= 0) editor.putInt(KEY_ASSOCIATION_ID, associationId)
    editor.apply()
  }

  fun associatedDevice(): BluetoothDevice? {
    val mac = associatedMac() ?: return null
    val adapter = appContext.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
    return try {
      adapter.getRemoteDevice(mac)
    } catch (_: IllegalArgumentException) {
      null
    }
  }

  fun findAssociationId(mac: String): Int? {
    val manager = cdm ?: return null
    return try {
      if (Build.VERSION.SDK_INT >= 33) CdmApi33.findAssociationId(manager, mac) else null
    } catch (_: Exception) {
      null
    }
  }

  suspend fun bondAndAwait(device: BluetoothDevice): Boolean {
    return try {
      if (device.bondState == BluetoothDevice.BOND_BONDED) return true
      var sawBonding = false
      if (!device.createBond() && device.bondState != BluetoothDevice.BOND_BONDING) return false
      val result = withTimeoutOrNull(BOND_TIMEOUT_MS) {
        while (true) {
          when (device.bondState) {
            BluetoothDevice.BOND_BONDED -> return@withTimeoutOrNull true
            BluetoothDevice.BOND_BONDING -> sawBonding = true
            BluetoothDevice.BOND_NONE -> if (sawBonding) return@withTimeoutOrNull false
          }
          delay(200)
        }
        @Suppress("UNREACHABLE_CODE")
        false
      }
      result == true
    } catch (_: Exception) {
      false
    }
  }

  fun ensureObserving() {
    val manager = cdm ?: return
    val mac = associatedMac() ?: return
    val id = associationId() ?: findAssociationId(mac)?.also { saveAssociation(mac, it) }
    try {
      if (Build.VERSION.SDK_INT >= 36 && id != null) {
        ObservingApi36.start(manager, id)
      } else {
        @Suppress("DEPRECATION")
        manager.startObservingDevicePresence(mac)
      }
    } catch (_: Exception) {
      // Best-effort background presence registration.
    }
  }

  fun startAssociation(
    activity: Activity,
    onPending: (IntentSender) -> Unit,
    onFailure: (String) -> Unit,
    onCreated: (String?, Int?) -> Unit,
  ) {
    val manager = cdm
    if (manager == null) {
      onFailure("Companion Device Manager unavailable")
      return
    }
    val filter = BluetoothLeDeviceFilter.Builder().build()
    val request = AssociationRequest.Builder()
      .addDeviceFilter(filter)
      .setSingleDevice(true)
      .build()
    try {
      if (Build.VERSION.SDK_INT >= 33) {
        CdmApi33.associate(manager, activity.mainExecutor, request, onPending, onFailure, onCreated)
      } else {
        @Suppress("DEPRECATION")
        manager.associate(
          request,
          object : CompanionDeviceManager.Callback() {
            @Deprecated("Used on API 31-32")
            override fun onDeviceFound(chooserLauncher: IntentSender) {
              onPending(chooserLauncher)
            }

            override fun onFailure(error: CharSequence?) {
              onFailure(error?.toString()?.takeIf { it.isNotBlank() } ?: "No meter found")
            }
          },
          Handler(Looper.getMainLooper()),
        )
      }
    } catch (_: Exception) {
      onFailure("Could not start pairing")
    }
  }

  @RequiresApi(33)
  private object CdmApi33 {
    fun findAssociationId(manager: CompanionDeviceManager, mac: String): Int? =
      manager.myAssociations.firstOrNull {
        it.deviceMacAddress?.toString()?.equals(mac, ignoreCase = true) == true
      }?.id

    fun associate(
      manager: CompanionDeviceManager,
      executor: java.util.concurrent.Executor,
      request: AssociationRequest,
      onPending: (IntentSender) -> Unit,
      onFailure: (String) -> Unit,
      onCreated: (String?, Int?) -> Unit,
    ) {
      manager.associate(
        request,
        executor,
        object : CompanionDeviceManager.Callback() {
          override fun onAssociationPending(intentSender: IntentSender) {
            onPending(intentSender)
          }

          override fun onAssociationCreated(associationInfo: AssociationInfo) {
            onCreated(associationInfo.deviceMacAddress?.toString(), associationInfo.id)
          }

          override fun onFailure(error: CharSequence?) {
            onFailure(error?.toString()?.takeIf { it.isNotBlank() } ?: "No meter found")
          }
        },
      )
    }
  }

  @RequiresApi(36)
  private object ObservingApi36 {
    fun start(manager: CompanionDeviceManager, associationId: Int) {
      manager.startObservingDevicePresence(
        ObservingDevicePresenceRequest.Builder().setAssociationId(associationId).build(),
      )
    }
  }

  private companion object {
    const val PREFS = "meter_association"
    const val KEY_MAC = "mac"
    const val KEY_ASSOCIATION_ID = "association_id"
    const val BOND_TIMEOUT_MS = 90_000L
  }
}
