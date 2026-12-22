package app.glyvia.ui

import android.app.Application
import android.bluetooth.BluetoothDevice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.glyvia.ble.GattServiceScanner
import app.glyvia.ble.MeterAssociation
import app.glyvia.ble.MeterReading
import app.glyvia.ble.MeterSyncManager
import app.glyvia.data.DebugReadingStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class MeterDebugUiState(
  val readings: List<MeterReading> = emptyList(),
  val paired: Boolean = false,
  val syncing: Boolean = false,
  val bonding: Boolean = false,
  val scanning: Boolean = false,
  val services: List<String> = emptyList(),
  val status: String? = null,
  val lastSyncAt: Long? = null,
)

class MeterDebugViewModel(application: Application) : AndroidViewModel(application) {
  private val store = DebugReadingStore(application)
  private val association = MeterAssociation(application)
  private val syncManager = MeterSyncManager(application)
  private val scanner = GattServiceScanner(application)
  private var bondJob: Job? = null

  var uiState by mutableStateOf(loadState())
    private set

  private fun loadState(): MeterDebugUiState = MeterDebugUiState(
    readings = store.readings().sortedNewestFirst(),
    paired = association.associatedMac() != null,
    lastSyncAt = store.lastSyncAt(),
  )

  fun refresh() {
    uiState = uiState.copy(
      readings = store.readings().sortedNewestFirst(),
      paired = association.associatedMac() != null,
      lastSyncAt = store.lastSyncAt(),
    )
  }

  fun onAssociationFailed(message: String) {
    uiState = uiState.copy(status = "Pairing failed: $message")
  }

  fun onPermissionsDenied() {
    uiState = uiState.copy(status = "Bluetooth permissions are required to pair and sync.")
  }

  fun onDeviceAssociated() {
    refresh()
    val device: BluetoothDevice = association.associatedDevice() ?: run {
      uiState = uiState.copy(status = "Pairing failed: no meter selected")
      return
    }
    val alreadyBonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
    if (alreadyBonded) {
      association.ensureObserving()
      uiState = uiState.copy(bonding = false, paired = true, status = "Meter paired. Ready to sync.")
      return
    }
    if (bondJob?.isActive == true) return
    bondJob = viewModelScope.launch {
      uiState = uiState.copy(bonding = true, status = "Pairing with meter. Enter the meter PIN in the system dialog.")
      val bonded = association.bondAndAwait(device)
      association.ensureObserving()
      refresh()
      uiState = uiState.copy(
        bonding = false,
        status = if (bonded) "Meter paired. Ready to sync." else "Pairing failed or cancelled.",
      )
    }
  }

  fun scanServices() {
    if (uiState.scanning) return
    val device = association.associatedDevice() ?: run {
      uiState = uiState.copy(status = "Pair the meter before scanning services.")
      return
    }
    uiState = uiState.copy(scanning = true, services = emptyList(), status = "Listing GATT services...")
    viewModelScope.launch {
      try {
        val services = scanner.scan(device)
        uiState = uiState.copy(scanning = false, services = services, status = "GATT services listed.")
      } catch (_: SecurityException) {
        uiState = uiState.copy(scanning = false, status = "Scan failed: Bluetooth permission missing.")
      } catch (e: Exception) {
        uiState = uiState.copy(scanning = false, status = "Scan failed: ${e.message ?: "unknown error"}")
      }
    }
  }

  fun sync(forceAll: Boolean = false) {
    if (uiState.syncing) return
    uiState = uiState.copy(
      syncing = true,
      services = emptyList(),
      status = if (forceAll) "Fetching all meter records..." else "Syncing with meter...",
    )
    viewModelScope.launch {
      try {
        val summary = syncManager.sync(forceAll)
        val message = when {
          summary.noRecords -> "No records found on the meter."
          summary.fetched == 0 -> "No new records."
          else -> "Fetched ${summary.fetched}, added ${summary.added}. Total ${summary.total}."
        }
        uiState = uiState.copy(
          syncing = false,
          status = message,
          readings = store.readings().sortedNewestFirst(),
          paired = association.associatedMac() != null,
          lastSyncAt = store.lastSyncAt(),
        )
      } catch (_: SecurityException) {
        uiState = uiState.copy(syncing = false, status = "Sync failed: Bluetooth permission missing.")
      } catch (e: Exception) {
        uiState = uiState.copy(syncing = false, status = "Sync failed: ${e.message ?: "unknown error"}")
      }
    }
  }

  companion object {
    fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T = MeterDebugViewModel(application) as T
    }
  }
}

private fun List<MeterReading>.sortedNewestFirst(): List<MeterReading> =
  sortedWith(compareByDescending<MeterReading> { it.meterTime }.thenByDescending { it.sequence })
