package app.glyvia.ble

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.content.Context
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

data class ScannedService(
  val uuid: UUID,
  val characteristics: List<ScannedCharacteristic>,
)

data class ScannedCharacteristic(
  val uuid: UUID,
  val properties: List<String>,
)

fun formatScannedServices(services: List<ScannedService>): List<String> = buildList {
  for (service in services) {
    add("Service ${formatUuid(service.uuid)}")
    for (characteristic in service.characteristics) {
      val properties = if (characteristic.properties.isEmpty()) {
        ""
      } else {
        " [${characteristic.properties.joinToString(", ")}]"
      }
      add("  ${formatUuid(characteristic.uuid)}$properties")
    }
  }
}

fun propertyLabels(properties: Int): List<String> = buildList {
  if (properties and 0x01 != 0) add("BROADCAST")
  if (properties and 0x02 != 0) add("READ")
  if (properties and 0x04 != 0) add("WRITE_NO_RESPONSE")
  if (properties and 0x08 != 0) add("WRITE")
  if (properties and 0x10 != 0) add("NOTIFY")
  if (properties and 0x20 != 0) add("INDICATE")
  if (properties and 0x40 != 0) add("SIGNED_WRITE")
  if (properties and 0x80 != 0) add("EXTENDED_PROPERTIES")
}

private const val BASE_UUID_SUFFIX = "-0000-1000-8000-00805F9B34FB"

private fun formatUuid(uuid: UUID): String {
  val text = uuid.toString().uppercase()
  return if (text.startsWith("0000") && text.endsWith(BASE_UUID_SUFFIX)) {
    "0x${text.substring(4, 8)}"
  } else {
    uuid.toString()
  }
}

class GattServiceScanner(private val context: Context) {
  suspend fun scan(device: BluetoothDevice): List<String> = MeterGattGate.run {
    val connected = CompletableDeferred<Unit>()
    val discovered = CompletableDeferred<Unit>()
    val callback = object : BluetoothGattCallback() {
      override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        when {
          status != BluetoothGatt.GATT_SUCCESS ->
            connected.completeExceptionally(MeterSyncException("Meter connection failed (GATT $status)"))
          newState == BluetoothProfile.STATE_CONNECTED -> connected.complete(Unit)
          newState == BluetoothProfile.STATE_DISCONNECTED ->
            connected.completeExceptionally(MeterSyncException("Meter disconnected"))
        }
      }

      override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        if (status == BluetoothGatt.GATT_SUCCESS) {
          discovered.complete(Unit)
        } else {
          discovered.completeExceptionally(MeterSyncException("Service discovery failed (GATT $status)"))
        }
      }
    }
    val gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
      ?: throw MeterSyncException("Could not open meter connection")
    try {
      try {
        withTimeout(CONNECT_TIMEOUT_MS) { connected.await() }
      } catch (_: TimeoutCancellationException) {
        throw MeterSyncException("Meter connection timed out")
      }
      if (!gatt.discoverServices()) throw MeterSyncException("Could not discover meter services")
      try {
        withTimeout(OP_TIMEOUT_MS) { discovered.await() }
      } catch (_: TimeoutCancellationException) {
        throw MeterSyncException("Service discovery timed out")
      }
      return@run formatScannedServices(
        gatt.services.map { service ->
          ScannedService(
            uuid = service.uuid,
            characteristics = service.characteristics.map { characteristic ->
              ScannedCharacteristic(characteristic.uuid, propertyLabels(characteristic.properties))
            },
          )
        },
      )
    } finally {
      runCatching {
        gatt.disconnect()
        gatt.close()
      }
    }
  }

  private companion object {
    const val CONNECT_TIMEOUT_MS = 15_000L
    const val OP_TIMEOUT_MS = 12_000L
  }
}
