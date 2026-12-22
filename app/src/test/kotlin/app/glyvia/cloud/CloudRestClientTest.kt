package app.glyvia.cloud

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CloudRestClientTest {
  private data class Captured(val method: String, val path: String, val query: String?, val headers: Map<String, String>, val body: String)

  private lateinit var server: HttpServer
  private val captured = CopyOnWriteArrayList<Captured>()
  private var responder: (String, String?, String) -> Pair<Int, String> = { _, _, _ -> 200 to "[]" }
  private lateinit var client: CloudRestClient

  @Before
  fun setUp() {
    server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/") { exchange -> handle(exchange) }
    server.start()
    val config = CloudConfig("http://127.0.0.1:${server.address.port}", "sb_publishable_test")
    client = CloudRestClient(config, UrlConnectionCloudHttp(), fetchPageSize = 2)
  }

  private fun handle(exchange: HttpExchange) {
    val body = exchange.requestBody.bufferedReader().use { it.readText() }
    val headers = exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") }
    captured += Captured(exchange.requestMethod, exchange.requestURI.path, exchange.requestURI.query, headers, body)
    val (status, response) = responder(exchange.requestMethod, exchange.requestURI.query, body)
    val bytes = response.toByteArray()
    exchange.responseHeaders.add("Content-Type", "application/json")
    exchange.sendResponseHeaders(status, bytes.size.toLong())
    exchange.responseBody.use { it.write(bytes) }
    exchange.close()
  }

  @After
  fun tearDown() {
    server.stop(0)
  }

  @Test
  fun upsertMeterReadingsUsesIgnoreDuplicatesAndUniqueConflict() = runBlocking {
    responder = { _, _, _ -> 201 to "" }
    val row = JSONObject().put("id", "m1").put("owner_id", "owner-1")

    client.upsert(CloudTable.METER_READINGS, listOf(row), "token-1")

    val request = captured.single()
    assertEquals("POST", request.method)
    assertEquals("/rest/v1/meter_readings", request.path)
    assertEquals("on_conflict=owner_id,meter_serial,sequence_number,meter_time", request.query)
    assertEquals("resolution=ignore-duplicates,return=minimal", request.headers["prefer"])
    assertEquals("Bearer token-1", request.headers["authorization"])
    assertEquals("sb_publishable_test", request.headers["apikey"])
    val body = JSONArray(request.body)
    assertEquals(1, body.length())
    assertEquals("m1", body.getJSONObject(0).getString("id"))
  }

  @Test
  fun upsertMutableRowsMergesById() = runBlocking {
    responder = { _, _, _ -> 201 to "" }

    client.upsert(CloudTable.EVENTS, listOf(JSONObject().put("id", "e1")), "token-1")

    val request = captured.single()
    assertEquals("/rest/v1/events", request.path)
    assertEquals("on_conflict=id", request.query)
    assertEquals("resolution=merge-duplicates,return=minimal", request.headers["prefer"])
  }

  @Test
  fun fetchPaginatesUntilShortPage() = runBlocking {
    responder = { _, query, _ ->
      val offset = query!!.substringAfter("offset=").substringBefore("&").toInt()
      if (offset == 0) {
        200 to """[{"id":"a"},{"id":"b"}]"""
      } else {
        200 to """[{"id":"c"}]"""
      }
    }

    val rows = client.fetch(CloudTable.TARGETS, "token-2")

    assertEquals(listOf("a", "b", "c"), rows.map { it.getString("id") })
    assertEquals(2, captured.size)
    assertEquals("GET", captured[0].method)
    assertEquals("select=*&order=id.asc&limit=2&offset=0", captured[0].query)
    assertEquals("select=*&order=id.asc&limit=2&offset=2", captured[1].query)
    assertTrue(captured.all { it.headers["authorization"] == "Bearer token-2" })
  }

  @Test
  fun errorResponseThrowsRestExceptionWithStatusAndMessage() = runBlocking {
    responder = { _, _, _ -> 401 to """{"message":"JWT expired"}""" }

    val error = runCatching { client.fetch(CloudTable.PENS, "bad-token") }.exceptionOrNull()

    assertTrue(error is CloudRestException)
    assertEquals(401, (error as CloudRestException).statusCode)
    assertEquals("JWT expired", error.message)
  }
}
