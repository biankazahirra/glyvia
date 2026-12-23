package app.glyvia.cloud

import app.glyvia.data.EventEntity
import app.glyvia.data.InsulinDoseEntity
import app.glyvia.data.ManualReadingEntity
import app.glyvia.data.MeterReadingEntity
import app.glyvia.data.OutboxEntity
import app.glyvia.data.PenEntity
import app.glyvia.data.TargetEntity
import org.json.JSONException
import org.json.JSONObject

data class CloudSnapshot(
  val meterReadings: List<MeterReadingEntity> = emptyList(),
  val manualReadings: List<ManualReadingEntity> = emptyList(),
  val pens: List<PenEntity> = emptyList(),
  val insulinDoses: List<InsulinDoseEntity> = emptyList(),
  val events: List<EventEntity> = emptyList(),
  val targets: List<TargetEntity> = emptyList(),
) {
  fun isEmpty(): Boolean = itemCount() == 0

  fun itemCount(): Int =
    meterReadings.size +
      manualReadings.size +
      pens.size +
      insulinDoses.size +
      events.size +
      targets.size
}

interface CloudStore {
  suspend fun pendingOutbox(entityType: String, limit: Int): List<OutboxEntity>
  suspend fun removeOutbox(entityType: String, entityId: String)
  suspend fun clearOutbox()
  suspend fun enqueueAllLocal(now: Long)
  suspend fun isUserDataEmpty(): Boolean
  suspend fun replaceWith(snapshot: CloudSnapshot)
  suspend fun merge(snapshot: CloudSnapshot)
  suspend fun loadRow(table: CloudTable, entityId: String, ownerId: String): JSONObject?
  suspend fun markMeterSynced(id: String, syncedAt: Long)
}

sealed interface UploadResult {
  data class Success(val uploaded: Int) : UploadResult
  data object SignedOut : UploadResult
  data class Failed(val message: String, val retryable: Boolean) : UploadResult
}

class CloudSyncManager(
  private val store: CloudStore,
  private val rest: CloudRestClient,
  private val sessionProvider: suspend () -> CloudSession?,
  private val clock: () -> Long = System::currentTimeMillis,
) {
  suspend fun uploadPending(): UploadResult {
    val session = try {
      sessionProvider()
    } catch (e: CloudNetworkException) {
      return UploadResult.Failed(e.message ?: "Couldn't reach the cloud. Check your connection.", retryable = true)
    } catch (e: CloudAuthException) {
      return UploadResult.Failed(e.message ?: "Couldn't sign in.", retryable = e.isRetryable())
    } ?: return UploadResult.SignedOut
    return uploadWithSession(session)
  }

  suspend fun reconcileAfterSignIn(): UploadResult {
    val session = try {
      sessionProvider()
    } catch (e: CloudNetworkException) {
      return UploadResult.Failed(e.message ?: "Couldn't reach the cloud. Check your connection.", retryable = true)
    } catch (e: CloudAuthException) {
      return UploadResult.Failed(e.message ?: "Couldn't sign in.", retryable = e.isRetryable())
    } ?: return UploadResult.SignedOut
    return try {
      val snapshot = rest.fetchSnapshot(session.accessToken)
      if (store.isUserDataEmpty() && !snapshot.isEmpty()) {
        store.replaceWith(snapshot)
        store.clearOutbox()
        UploadResult.Success(0)
      } else {
        store.merge(snapshot)
        store.enqueueAllLocal(clock())
        uploadWithSession(session)
      }
    } catch (e: CloudRestException) {
      restFailure(e)
    } catch (e: CloudNetworkException) {
      UploadResult.Failed(e.message ?: "Couldn't reach the cloud. Check your connection.", retryable = true)
    } catch (e: CloudAuthException) {
      UploadResult.Failed(e.message ?: "Couldn't sign in.", retryable = e.isRetryable())
    } catch (_: JSONException) {
      UploadResult.Failed("The cloud sent an unexpected response.", retryable = false)
    }
  }

  private suspend fun uploadWithSession(session: CloudSession): UploadResult {
    var uploaded = 0
    var firstFailure: UploadResult.Failed? = null
    for (table in CloudTable.entries.sortedBy { it.uploadOrder }) {
      try {
        uploaded += uploadTable(table, session)
      } catch (e: CloudRestException) {
        val failure = restFailure(e)
        if (e.statusCode == 401 || e.statusCode == 403 || failure.retryable) return failure
        firstFailure = firstFailure ?: failure
      } catch (e: CloudNetworkException) {
        return UploadResult.Failed(e.message ?: "Couldn't reach the cloud. Check your connection.", retryable = true)
      } catch (e: CloudAuthException) {
        return UploadResult.Failed(e.message ?: "Couldn't sign in.", retryable = e.isRetryable())
      }
    }
    return firstFailure ?: UploadResult.Success(uploaded)
  }

  private suspend fun uploadTable(table: CloudTable, session: CloudSession): Int {
    var uploaded = 0
    while (true) {
      val items = store.pendingOutbox(table.tableName, BATCH_SIZE)
      if (items.isEmpty()) break
      val rows = items.mapNotNull { item -> store.loadRow(table, item.entityId, session.userId) }
      if (rows.isNotEmpty()) rest.upsert(table, rows, session.accessToken)
      val now = clock()
      items.forEach { item ->
        store.removeOutbox(item.entityType, item.entityId)
        if (table == CloudTable.METER_READINGS) store.markMeterSynced(item.entityId, now)
      }
      uploaded += rows.size
    }
    return uploaded
  }

  private fun restFailure(e: CloudRestException): UploadResult.Failed = UploadResult.Failed(
    e.message ?: "Something went wrong with the cloud sync.",
    retryable = e.statusCode >= 500 || e.statusCode == 408 || e.statusCode == 429,
  )

  private fun CloudAuthException.isRetryable(): Boolean =
    statusCode == null || statusCode >= 500 || statusCode == 408 || statusCode == 429

  private companion object {
    const val BATCH_SIZE = 100
  }
}

internal suspend fun CloudRestClient.fetchSnapshot(accessToken: String): CloudSnapshot = CloudSnapshot(
  meterReadings = fetch(CloudTable.METER_READINGS, accessToken).map(CloudWire::meterReadingFromJson),
  manualReadings = fetch(CloudTable.MANUAL_READINGS, accessToken).map(CloudWire::manualReadingFromJson),
  pens = fetch(CloudTable.PENS, accessToken).map(CloudWire::penFromJson),
  insulinDoses = fetch(CloudTable.INSULIN_DOSES, accessToken).map(CloudWire::insulinDoseFromJson),
  events = fetch(CloudTable.EVENTS, accessToken).map(CloudWire::eventFromJson),
  targets = fetch(CloudTable.TARGETS, accessToken).map(CloudWire::targetFromJson),
)
