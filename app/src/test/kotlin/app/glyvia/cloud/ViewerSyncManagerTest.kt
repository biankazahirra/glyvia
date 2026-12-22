package app.glyvia.cloud

import app.glyvia.data.MeterReadingEntity
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ViewerSyncManagerTest {
  private data class Captured(val method: String, val path: String, val query: String?)

  private lateinit var server: HttpServer
  private val captured = CopyOnWriteArrayList<Captured>()
  private var sharesBody = "[]"
  private var sharesStatus = 200
  private var tables: (String) -> String = { "[]" }
  private val session = CloudSession("viewer-1", "viewer@example.com", "access-1", "refresh-1", 9_999_999_999_999L)
  private lateinit var cache: FakeViewerCache
  private lateinit var manager: ViewerSyncManager

  @Before
  fun setUp() {
    server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/") { exchange -> handle(exchange) }
    server.start()
    val config = CloudConfig("http://127.0.0.1:${server.address.port}", "sb_publishable_test")
    val http = UrlConnectionCloudHttp()
    cache = FakeViewerCache()
    manager = ViewerSyncManager(
      rest = CloudRestClient(config, http, fetchPageSize = 50),
      sharing = CloudSharingClient(config, http),
      cache = cache,
      sessionProvider = { session },
    )
  }

  private fun handle(exchange: HttpExchange) {
    exchange.requestBody.bufferedReader().use { it.readText() }
    val path = exchange.requestURI.path
    captured += Captured(exchange.requestMethod, path, exchange.requestURI.query)
    val response = if (path.endsWith("/shares")) sharesBody else tables(path.substringAfterLast("/"))
    val status = if (path.endsWith("/shares")) sharesStatus else 200
    val bytes = response.toByteArray()
    exchange.responseHeaders.add("Content-Type", "application/json")
    exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
    if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
    exchange.close()
  }

  @After
  fun tearDown() {
    server.stop(0)
  }

  @Test
  fun refreshCachesSharedDataWithoutUploading() = runBlocking {
    sharesBody = """[{"owner_id":"owner-1"}]"""
    val meter = CloudWire.meterReadingToJson(
      MeterReadingEntity(
        id = "m1", createdAt = 1, updatedAt = 1, meterSerial = "SN", sequenceNumber = 1, meterTime = 100,
        timeOffsetMin = 0, timezone = "UTC", mgDl = 120, status = "OK", sampleType = 0, rawBytes = "AB", syncedAt = null,
      ),
      "owner-1",
    )
    tables = { table -> if (table == "meter_readings") JSONArray().put(meter).toString() else "[]" }

    val result = manager.refresh()

    assertEquals(ViewerSyncResult.Success(1), result)
    assertEquals(listOf("m1"), cache.saved?.meterReadings?.map { it.id })
    assertFalse(cache.cleared)
    assertTrue(captured.all { it.method == "GET" })
    assertTrue(captured.none { it.path.startsWith("/rest/v1/pens") && it.query?.contains("limit=1") == true })
  }

  @Test
  fun refreshClearsCacheWhenShareIsRevoked() = runBlocking {
    sharesBody = "[]"

    val result = manager.refresh()

    assertEquals(ViewerSyncResult.Revoked, result)
    assertTrue(cache.cleared)
    assertNull(cache.saved)
    assertEquals(listOf("/rest/v1/shares"), captured.map { it.path })
  }

  @Test
  fun refreshKeepsCacheOnServerFailure() = runBlocking {
    sharesStatus = 500
    sharesBody = """{"message":"temporary outage"}"""

    val result = manager.refresh()

    assertEquals(ViewerSyncResult.Failed("temporary outage", retryable = true), result)
    assertFalse(cache.cleared)
    assertNull(cache.saved)
  }

  @Test
  fun refreshReturnsSignedOutWithoutRequests() = runBlocking {
    val signedOut = ViewerSyncManager(
      rest = CloudRestClient(CloudConfig("http://127.0.0.1:${server.address.port}", "key"), UrlConnectionCloudHttp()),
      sharing = CloudSharingClient(CloudConfig("http://127.0.0.1:${server.address.port}", "key"), UrlConnectionCloudHttp()),
      cache = cache,
      sessionProvider = { null },
    )

    assertEquals(ViewerSyncResult.SignedOut, signedOut.refresh())
    assertTrue(captured.isEmpty())
  }

  private class FakeViewerCache : ViewerCache {
    var saved: CloudSnapshot? = null
    var cleared = false

    override suspend fun cache(snapshot: CloudSnapshot) {
      saved = snapshot
      cleared = false
    }

    override suspend fun clearCache() {
      saved = null
      cleared = true
    }
  }
}
