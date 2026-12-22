package app.glyvia.ble

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

val BLE_PERMISSIONS = arrayOf(
  Manifest.permission.BLUETOOTH_SCAN,
  Manifest.permission.BLUETOOTH_CONNECT,
)

fun hasBlePermissions(context: Context): Boolean = BLE_PERMISSIONS.all {
  ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}
