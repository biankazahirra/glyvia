package app.glyvia.ble

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

internal object MeterGattGate {
  private val mutex = Mutex()

  suspend fun <T> run(block: suspend () -> T): T = mutex.withLock { block() }
}

interface MeterLiveConnection {
  suspend fun awaitDisconnected(): Throwable?
  fun close()
}

class MeterBleClient(private val context: Context) {
  suspend fun sync(device: BluetoothDevice, fromSequence: Int?): MeterSyncResult = MeterGattGate.run {
    val live = liveConnection
    if (live != null) {
      if (live.matches(device) && live.isAlive()) return@run live.sync(fromSequence)
      liveConnection = null
      live.close()
    }
    var lastStatus: Int? = null
    for (attempt in 0 until MAX_ATTEMPTS) {
      val session = GattSession(context, device)
      try {
        return@run session.run(fromSequence)
      } catch (e: GattStatusException) {
        if (e.status != GATT_ERROR_133) {
          throw MeterSyncException("Meter GATT operation failed (${e.status})")
        }
        lastStatus = e.status
        if (attempt < MAX_ATTEMPTS - 1) delay(BACKOFF_MS shl attempt)
      } finally {
        session.close()
      }
    }
    throw MeterSyncException("Meter connection failed after retries (GATT $lastStatus)")
  }

  suspend fun openLive(
    device: BluetoothDevice,
    onReading: (MeterReading) -> Unit,
  ): MeterLiveConnection = MeterGattGate.run {
    val existing = liveConnection
    if (existing != null && existing.matches(device) && existing.isAlive()) return@run existing
    if (existing != null) {
      liveConnection = null
      existing.close()
    }
    val session = GattSession(context, device, onReading)
    try {
      session.prepare()
    } catch (e: Throwable) {
      session.close()
      throw e
    }
    LiveConnection(device.address, session).also { liveConnection = it }
  }

  suspend fun closeLive(connection: MeterLiveConnection) = MeterGattGate.run {
    if (liveConnection === connection) liveConnection = null
    connection.close()
  }

  private class LiveConnection(
    private val deviceAddress: String,
    private val session: GattSession,
  ) : MeterLiveConnection {
    fun matches(device: BluetoothDevice): Boolean = device.address == deviceAddress
    fun isAlive(): Boolean = session.isAlive()
    suspend fun sync(fromSequence: Int?): MeterSyncResult = session.sync(fromSequence)
    override suspend fun awaitDisconnected(): Throwable? = session.awaitClosed()
    override fun close() = session.close()
  }

  private class GattSession(
    private val context: Context,
    private val device: BluetoothDevice,
    onReading: ((MeterReading) -> Unit)? = null,
  ) {
    private val gattMutex = Mutex()
    private val syncMutex = Mutex()
    private val lock = Any()
    private var gatt: BluetoothGatt? = null
    private var racpCharacteristic: BluetoothGattCharacteristic? = null
    @Volatile private var closing = false

    private val connection = CompletableDeferred<Unit>()
    private val services = CompletableDeferred<Unit>()
    private val closed = CompletableDeferred<Throwable?>()
    private var pendingDescriptor: CompletableDeferred<Unit>? = null
    private var pendingRead: CompletableDeferred<ByteArray>? = null
    private var pendingWrite: CompletableDeferred<Unit>? = null
    private val notifications = MeterNotificationBuffer()
    private var meterSerial: String = device.address

    init {
      notifications.setLiveListener(onReading)
    }

    private val callback = object : BluetoothGattCallback() {
      override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        if (status != BluetoothGatt.GATT_SUCCESS) {
          failAll(GattStatusException(status))
          return
        }
        when (newState) {
          BluetoothProfile.STATE_CONNECTED -> connection.complete(Unit)
          BluetoothProfile.STATE_DISCONNECTED -> if (!closing) {
            failAll(MeterSyncException("Meter disconnected"))
          }
        }
      }

      override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
        if (status == BluetoothGatt.GATT_SUCCESS) services.complete(Unit)
        else services.completeExceptionally(GattStatusException(status))
      }

      override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
        val pending = synchronized(lock) {
          val value = pendingDescriptor
          pendingDescriptor = null
          value
        }
        if (status == BluetoothGatt.GATT_SUCCESS) pending?.complete(Unit)
        else pending?.completeExceptionally(GattStatusException(status))
      }

      override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
        val pending = synchronized(lock) {
          val value = pendingWrite
          pendingWrite = null
          value
        }
        if (status == BluetoothGatt.GATT_SUCCESS) pending?.complete(Unit)
        else pending?.completeExceptionally(GattStatusException(status))
      }

      override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        status: Int,
      ) {
        completeRead(status, value)
      }

      @Deprecated("Used on API 31-32")
      override fun onCharacteristicRead(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        status: Int,
      ) {
        @Suppress("DEPRECATION")
        completeRead(status, characteristic.value ?: ByteArray(0))
      }

      override fun onCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
      ) {
        handleNotification(characteristic.uuid, value)
      }

      @Deprecated("Used on API 31-32")
      override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        @Suppress("DEPRECATION")
        handleNotification(characteristic.uuid, characteristic.value ?: ByteArray(0))
      }
    }

    private fun completeRead(status: Int, value: ByteArray) {
      val pending = synchronized(lock) {
        val current = pendingRead
        pendingRead = null
        current
      }
      if (status == BluetoothGatt.GATT_SUCCESS) pending?.complete(value)
      else pending?.completeExceptionally(GattStatusException(status))
    }

    private fun handleNotification(uuid: java.util.UUID, value: ByteArray) {
      notifications.onNotification(uuid, value, meterSerial)
    }

    private fun failAll(error: Throwable) {
      connection.completeExceptionally(error)
      services.completeExceptionally(error)
      val descriptor = synchronized(lock) { pendingDescriptor.also { pendingDescriptor = null } }
      val read = synchronized(lock) { pendingRead.also { pendingRead = null } }
      val write = synchronized(lock) { pendingWrite.also { pendingWrite = null } }
      descriptor?.completeExceptionally(error)
      read?.completeExceptionally(error)
      write?.completeExceptionally(error)
      notifications.close(error)
      closed.complete(error)
    }

    fun isAlive(): Boolean = !closing && !closed.isCompleted

    suspend fun awaitClosed(): Throwable? = closed.await()

    suspend fun run(fromSequence: Int?): MeterSyncResult {
      prepare()
      return sync(fromSequence)
    }

    suspend fun prepare() {
      val gatt = connect()
      discoverServices(gatt)

      val service = gatt.getService(BleUuids.GLUCOSE_SERVICE)
        ?: throw MeterSyncException("Glucose service not found")
      val measurement = service.getCharacteristic(BleUuids.MEASUREMENT)
        ?: throw MeterSyncException("Glucose measurement characteristic not found")
      val contextCharacteristic = service.getCharacteristic(BleUuids.CONTEXT)
      val racp = service.getCharacteristic(BleUuids.RACP)
        ?: throw MeterSyncException("RACP characteristic not found")

      meterSerial = readSerialNumber(gatt) ?: device.address
      racpCharacteristic = racp
      enableIndications(gatt, measurement, indication = false)
      if (contextCharacteristic != null) {
        enableIndications(gatt, contextCharacteristic, indication = false)
      }
      enableIndications(gatt, racp, indication = true)
    }

    suspend fun sync(fromSequence: Int?): MeterSyncResult = syncMutex.withLock {
      val gatt = gatt ?: throw MeterSyncException("Meter not connected")
      val racp = racpCharacteristic ?: throw MeterSyncException("RACP characteristic not found")
      notifications.beginCapture()
      try {
        val command = if (fromSequence != null) Racp.reportFrom(fromSequence) else Racp.reportAll()
        writeCharacteristic(gatt, racp, command)

        val response = withTimeout(RACP_TIMEOUT_MS) { awaitTerminalResponse() }
        delay(NOTIFICATION_SETTLE_MS)
        val readings = notifications.endCapture()

        when (response) {
          RacpResponse.SUCCESS -> MeterSyncResult(meterSerial, readings, noRecords = false)
          RacpResponse.NO_RECORDS_FOUND -> MeterSyncResult(meterSerial, emptyList(), noRecords = true)
          else -> throw MeterSyncException("Meter returned ${response.name}")
        }
      } catch (e: Throwable) {
        notifications.endCapture()
        throw e
      }
    }

    private suspend fun connect(): BluetoothGatt {
      val gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        ?: throw MeterSyncException("Could not open meter connection")
      this.gatt = gatt
      try {
        withTimeout(CONNECT_TIMEOUT_MS) { connection.await() }
      } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        throw MeterSyncException("Meter connection timed out")
      }
      return gatt
    }

    private suspend fun discoverServices(gatt: BluetoothGatt) {
      if (!gatt.discoverServices()) throw MeterSyncException("Could not discover meter services")
      try {
        withTimeout(OP_TIMEOUT_MS) { services.await() }
      } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        throw MeterSyncException("Service discovery timed out")
      }
    }

    private suspend fun readSerialNumber(gatt: BluetoothGatt): String? {
      val serialCharacteristic = gatt
        .getService(BleUuids.DEVICE_INFORMATION_SERVICE)
        ?.getCharacteristic(BleUuids.SERIAL_NUMBER)
        ?: return null
      return try {
        val value = readCharacteristic(gatt, serialCharacteristic)
        value.toString(Charsets.UTF_8).trim('\u0000', ' ').takeIf { it.isNotEmpty() }
      } catch (e: CancellationException) {
        throw e
      } catch (e: GattStatusException) {
        throw e
      } catch (_: Exception) {
        null
      }
    }

    private suspend fun readCharacteristic(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic): ByteArray {
      return gattMutex.withLock {
        val deferred = CompletableDeferred<ByteArray>()
        synchronized(lock) { pendingRead = deferred }
        try {
          if (!gatt.readCharacteristic(characteristic)) {
            throw MeterSyncException("Meter read request failed")
          }
          withTimeout(OP_TIMEOUT_MS) { deferred.await() }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
          throw MeterSyncException("Meter read timed out")
        } finally {
          synchronized(lock) { if (pendingRead === deferred) pendingRead = null }
        }
      }
    }

    private suspend fun enableIndications(
      gatt: BluetoothGatt,
      characteristic: BluetoothGattCharacteristic,
      indication: Boolean,
    ) {
      val cccd = characteristic.getDescriptor(BleUuids.CCCD)
        ?: throw MeterSyncException("CCCD not found")
      gattMutex.withLock {
        if (!gatt.setCharacteristicNotification(characteristic, true)) {
          throw MeterSyncException("Could not enable meter notifications")
        }
        val deferred = CompletableDeferred<Unit>()
        synchronized(lock) { pendingDescriptor = deferred }
        val descriptorValue = if (indication) {
          BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        } else {
          BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        }
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          gatt.writeDescriptor(cccd, descriptorValue) == BluetoothStatusCodes.SUCCESS
        } else {
          @Suppress("DEPRECATION")
          cccd.value = descriptorValue
          @Suppress("DEPRECATION")
          gatt.writeDescriptor(cccd)
        }
        try {
          if (!started) throw MeterSyncException("Meter indication setup failed")
          withTimeout(OP_TIMEOUT_MS) { deferred.await() }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
          throw MeterSyncException("Meter indication setup timed out")
        } finally {
          synchronized(lock) { if (pendingDescriptor === deferred) pendingDescriptor = null }
        }
      }
    }

    private suspend fun writeCharacteristic(
      gatt: BluetoothGatt,
      characteristic: BluetoothGattCharacteristic,
      value: ByteArray,
    ) {
      gattMutex.withLock {
        val deferred = CompletableDeferred<Unit>()
        synchronized(lock) { pendingWrite = deferred }
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          gatt.writeCharacteristic(characteristic, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
            BluetoothStatusCodes.SUCCESS
        } else {
          @Suppress("DEPRECATION")
          characteristic.value = value
          @Suppress("DEPRECATION")
          characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
          @Suppress("DEPRECATION")
          gatt.writeCharacteristic(characteristic)
        }
        try {
          if (!started) throw MeterSyncException("Meter command write failed")
          withTimeout(OP_TIMEOUT_MS) { deferred.await() }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
          throw MeterSyncException("Meter command write timed out")
        } finally {
          synchronized(lock) { if (pendingWrite === deferred) pendingWrite = null }
        }
      }
    }

    private suspend fun awaitTerminalResponse(): RacpResponse {
      while (true) {
        when (val indication = notifications.nextRacpIndication()) {
          is RacpIndication.Response -> return indication.response
          is RacpIndication.RecordCount -> if (indication.count == 0) return RacpResponse.NO_RECORDS_FOUND
          RacpIndication.Invalid -> Unit
        }
      }
    }

    fun close() {
      if (closing) return
      closing = true
      val current = gatt
      gatt = null
      racpCharacteristic = null
      runCatching {
        current?.disconnect()
        current?.close()
      }
      notifications.cancel()
      closed.complete(null)
    }
  }

  private companion object {
    @Volatile private var liveConnection: LiveConnection? = null
    const val MAX_ATTEMPTS = 3
    const val BACKOFF_MS = 500L
    const val GATT_ERROR_133 = 133
    const val OP_TIMEOUT_MS = 12_000L
    const val CONNECT_TIMEOUT_MS = 15_000L
    const val RACP_TIMEOUT_MS = 30_000L
    const val NOTIFICATION_SETTLE_MS = 250L
  }
}
