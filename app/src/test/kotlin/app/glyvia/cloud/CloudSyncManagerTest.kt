package app.glyvia.cloud

import app.glyvia.data.EventEntity
import app.glyvia.data.InsulinDoseEntity
import app.glyvia.data.ManualReadingEntity
import app.glyvia.data.MeterReadingEntity
import app.glyvia.data.OutboxEntity
import app.glyvia.data.PenEntity
import app.glyvia.data.TargetEntity
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CloudSyncManagerTest {
  private data class Captured(val method: String, val path: String, val query: String?, val body: String)

  private lateinit var server: HttpServer
  private val captured = CopyOnWriteArrayList<Captured>()
  private var remote: (String) -> String = { "[]" }
  private var postStatus = 201
  private var postBody = ""
  private var postHandler: (String) -> Pair<Int, String> = { postStatus to postBody }
  private val owner = "user-1"
  private val session = CloudSession(owner, "bian@example.com", "access-1", "refresh-1", 9_999_999_999_999L)
  private lateinit var store: FakeStore
  private lateinit var manager: CloudSyncManager

  @Before
  fun setUp() {
    server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/") { exchange -> handle(exchange) }
    server.start()
    val config = CloudConfig("http://127.0.0.1:${server.address.port}", "sb_publishable_test")
    store = FakeStore()
    manager = CloudSyncManager(
      store = store,
      rest = CloudRestClient(config, UrlConnectionCloudHttp(), fetchPageSize = 50),
      sessionProvider = { session },
      clock = { 5_000L },
    )
  }

  private fun handle(exchange: HttpExchange) {
    val body = exchange.requestBody.bufferedReader().use { it.readText() }
    captured += Captured(exchange.requestMethod, exchange.requestURI.path, exchange.requestURI.query, body)
    if (exchange.requestMethod == "POST") {
      val (status, responseBody) = postHandler(exchange.requestURI.path)
      val bytes = responseBody.toByteArray()
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(status, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    } else {
      val table = exchange.requestURI.path.substringAfterLast("/")
      val query = exchange.requestURI.query ?: ""
      val offset = query.substringAfter("offset=", "0").substringBefore("&").toIntOrNull() ?: 0
      val all = JSONArray(remote(table))
      val pageSize = query.substringAfter("limit=", "1000").substringBefore("&").toIntOrNull() ?: 1000
      val page = JSONArray()
      for (i in offset until minOf(offset + pageSize, all.length())) page.put(all.get(i))
      val bytes = page.toString().toByteArray()
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(200, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    }
    exchange.close()
  }

  @After
  fun tearDown() {
    server.stop(0)
  }

  @Test
  fun uploadReturnsSignedOutWithoutSession() = runBlocking {
    val signedOut = CloudSyncManager(store, CloudRestClient(CloudConfig("http://127.0.0.1:${server.address.port}", "key"), UrlConnectionCloudHttp()), { null })

    assertEquals(UploadResult.SignedOut, signedOut.uploadPending())
    assertTrue(captured.isEmpty())
  }

  @Test
  fun uploadSendsPensBeforeDosesAndRemovesOutbox() = runBlocking {
    store.localRows[CloudTable.INSULIN_DOSES to "d1"] = JSONObject().put("id", "d1").put("owner_id", owner)
    store.localRows[CloudTable.PENS to "p1"] = JSONObject().put("id", "p1").put("owner_id", owner)
    store.outbox += OutboxEntity("insulin_doses", "d1", 1)
    store.outbox += OutboxEntity("pens", "p1", 2)

    val result = manager.uploadPending()

    assertEquals(UploadResult.Success(2), result)
    assertEquals(listOf("/rest/v1/pens", "/rest/v1/insulin_doses"), captured.map { it.path })
    assertTrue(store.outbox.isEmpty())
    assertTrue(store.syncedMeters.isEmpty())
  }

  @Test
  fun uploadMarksMeterReadingSynced() = runBlocking {
    store.localRows[CloudTable.METER_READINGS to "m1"] = JSONObject().put("id", "m1").put("owner_id", owner)
    store.outbox += OutboxEntity("meter_readings", "m1", 1)

    val result = manager.uploadPending()

    assertEquals(UploadResult.Success(1), result)
    assertEquals(listOf("m1"), store.syncedMeters)
    assertEquals(listOf(5_000L), store.meterSyncedAt)
    assertEquals(listOf("/rest/v1/meter_readings"), captured.map { it.path })
  }

  @Test
  fun uploadFailureLeavesOutboxForRetry() = runBlocking {
    store.localRows[CloudTable.PENS to "p1"] = JSONObject().put("id", "p1").put("owner_id", owner)
    store.outbox += OutboxEntity("pens", "p1", 1)
    postStatus = 500
    postBody = """{"message":"temporary outage"}"""

    val result = manager.uploadPending()

    assertEquals(UploadResult.Failed("temporary outage", retryable = true), result)
    assertEquals(1, store.outbox.size)
  }

  @Test
  fun nonRetryableTableFailureDoesNotBlockLaterTables() = runBlocking {
    store.localRows[CloudTable.PENS to "p1"] = JSONObject().put("id", "p1").put("owner_id", owner)
    store.localRows[CloudTable.TARGETS to "t1"] = JSONObject().put("id", "t1").put("owner_id", owner)
    store.outbox += OutboxEntity("pens", "p1", 1)
    store.outbox += OutboxEntity("targets", "t1", 2)
    postHandler = { path ->
      if (path.endsWith("/pens")) 400 to """{"message":"invalid pen"}""" else 201 to ""
    }

    val result = manager.uploadPending()

    assertEquals(UploadResult.Failed("invalid pen", retryable = false), result)
    assertEquals(listOf("pens"), store.outbox.map { it.entityType })
    assertTrue(captured.any { it.method == "POST" && it.path == "/rest/v1/targets" })
  }

  @Test
  fun rateLimitedSessionIsRetryable() = runBlocking {
    val limited = CloudSyncManager(
      store,
      CloudRestClient(CloudConfig("http://127.0.0.1:${server.address.port}", "key"), UrlConnectionCloudHttp()),
      { throw CloudAuthException("Too many requests", 429) },
    )

    assertEquals(UploadResult.Failed("Too many requests", retryable = true), limited.uploadPending())
  }

  @Test
  fun reconcileOnFreshInstallReplacesSeedsWithRemoteData() = runBlocking {
    store.userDataEmpty = true
    val remotePen = CloudWire.penToJson(
      PenEntity(id = "p1", createdAt = 1, updatedAt = 1, name = "Remote", kind = "BASAL", step = 1.0, active = true),
      owner,
    )
    val remoteMeter = CloudWire.meterReadingToJson(
      MeterReadingEntity(
        id = "m1", createdAt = 1, updatedAt = 1, meterSerial = "SN", sequenceNumber = 1, meterTime = 100,
        timeOffsetMin = 0, timezone = "UTC", mgDl = 120, status = "OK", sampleType = 0, rawBytes = "AB", syncedAt = null,
      ),
      owner,
    )
    remote = { table ->
      when (table) {
        "pens" -> JSONArray().put(remotePen).toString()
        "meter_readings" -> JSONArray().put(remoteMeter).toString()
        else -> "[]"
      }
    }

    val result = manager.reconcileAfterSignIn()

    assertEquals(UploadResult.Success(0), result)
    assertNotNull(store.replaced)
    assertEquals(listOf("p1"), store.replaced?.pens?.map { it.id })
    assertEquals(listOf("m1"), store.replaced?.meterReadings?.map { it.id })
    assertNull(store.merged)
    assertTrue(store.outbox.isEmpty())
    assertTrue(captured.none { it.method == "POST" })
  }

  @Test
  fun reconcileWithLocalDataMergesRemoteThenUploadsLocalRows() = runBlocking {
    store.userDataEmpty = false
    val localManual = ManualReadingEntity(id = "r1", createdAt = 1, updatedAt = 2, measuredAt = 100, mgDl = 110)
    store.localRows[CloudTable.MANUAL_READINGS to "r1"] = CloudWire.manualReadingToJson(localManual, owner)
    val remotePen = CloudWire.penToJson(
      PenEntity(id = "p1", createdAt = 1, updatedAt = 1, name = "Remote", kind = "BASAL", step = 1.0, active = true),
      owner,
    )
    remote = { table -> if (table == "pens") JSONArray().put(remotePen).toString() else "[]" }

    val result = manager.reconcileAfterSignIn()

    assertEquals(UploadResult.Success(1), result)
    assertNotNull(store.merged)
    assertEquals(listOf("p1"), store.merged?.pens?.map { it.id })
    assertNull(store.replaced)
    assertTrue(captured.any { it.method == "POST" && it.path == "/rest/v1/manual_readings" })
    assertTrue(store.outbox.isEmpty())
  }

  @Test
  fun reconcileWithEmptyCloudUploadsLocalSeeds() = runBlocking {
    store.userDataEmpty = true
    store.localRows[CloudTable.PENS to "seed-pen"] = JSONObject().put("id", "seed-pen").put("owner_id", owner)
    remote = { "[]" }

    val result = manager.reconcileAfterSignIn()

    assertEquals(UploadResult.Success(1), result)
    assertNull(store.replaced)
    assertNotNull(store.merged)
    assertTrue(captured.any { it.method == "POST" && it.path == "/rest/v1/pens" })
    assertTrue(store.outbox.isEmpty())
  }

  private class FakeStore : CloudStore {
    var userDataEmpty = false
    val outbox = mutableListOf<OutboxEntity>()
    val localRows = mutableMapOf<Pair<CloudTable, String>, JSONObject>()
    var replaced: CloudSnapshot? = null
    var merged: CloudSnapshot? = null
    val syncedMeters = mutableListOf<String>()
    val meterSyncedAt = mutableListOf<Long>()

    override suspend fun pendingOutbox(entityType: String, limit: Int): List<OutboxEntity> =
      outbox.filter { it.entityType == entityType }.sortedBy { it.queuedAt }.take(limit)

    override suspend fun removeOutbox(entityType: String, entityId: String) {
      outbox.removeAll { it.entityType == entityType && it.entityId == entityId }
    }

    override suspend fun clearOutbox() {
      outbox.clear()
    }

    override suspend fun enqueueAllLocal(now: Long) {
      localRows.keys.forEach { (table, id) ->
        outbox += OutboxEntity(table.tableName, id, now)
      }
    }

    override suspend fun isUserDataEmpty(): Boolean = userDataEmpty

    override suspend fun replaceWith(snapshot: CloudSnapshot) {
      replaced = snapshot
      userDataEmpty = false
    }

    override suspend fun merge(snapshot: CloudSnapshot) {
      merged = snapshot
    }

    override suspend fun loadRow(table: CloudTable, entityId: String, ownerId: String): JSONObject? =
      localRows[table to entityId]?.let { JSONObject(it.toString()).put("owner_id", ownerId) }

    override suspend fun markMeterSynced(id: String, syncedAt: Long) {
      syncedMeters += id
      meterSyncedAt += syncedAt
    }
  }
}
