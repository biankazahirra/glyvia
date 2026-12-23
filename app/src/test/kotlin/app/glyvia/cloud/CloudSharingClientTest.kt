package app.glyvia.cloud

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CloudSharingClientTest {
  private data class Captured(val method: String, val path: String, val query: String?, val headers: Map<String, String>, val body: String)

  private lateinit var server: HttpServer
  private val captured = CopyOnWriteArrayList<Captured>()
  private var responder: (String, String, String?) -> Pair<Int, String> = { _, _, _ -> 200 to "[]" }
  private lateinit var client: CloudSharingClient
  private val session = CloudSession("user-1", "viewer@example.com", "access-1", "refresh-1", 9_999_999_999_999L)

  @Before
  fun setUp() {
    server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/") { exchange -> handle(exchange) }
    server.start()
    val config = CloudConfig("http://127.0.0.1:${server.address.port}", "sb_publishable_test")
    client = CloudSharingClient(config, UrlConnectionCloudHttp(), clock = { 5_000L }, codeGenerator = { "TESTCODE99" })
  }

  private fun handle(exchange: HttpExchange) {
    val body = exchange.requestBody.bufferedReader().use { it.readText() }
    val headers = exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") }
    captured += Captured(exchange.requestMethod, exchange.requestURI.path, exchange.requestURI.query, headers, body)
    val (status, response) = responder(exchange.requestMethod, exchange.requestURI.path, exchange.requestURI.query)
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
  fun createInviteCallsAtomicRpc() = runBlocking {
    responder = { _, _, _ -> 200 to "\"TESTCODE99\"" }

    val code = client.createInvite(session)

    assertEquals("TESTCODE99", code)
    val post = captured.single()
    assertEquals("POST", post.method)
    assertEquals("/rest/v1/rpc/create_invite", post.path)
    val body = JSONObject(post.body)
    assertTrue(body.getString("p_id").isNotBlank())
    assertEquals("TESTCODE99", body.getString("p_code"))
    assertEquals(5_000L, body.getLong("p_created_at"))
    assertEquals("Bearer access-1", post.headers["authorization"])
  }

  @Test
  fun fetchOwnerSharingReadsActiveShareAndPendingCode() = runBlocking {
    responder = { _, path, _ ->
      if (path.endsWith("/shares")) {
        200 to """[{"id":"s1","status":"active","revoked_at":null},{"id":"s2","status":"revoked","revoked_at":100}]"""
      } else {
        200 to """[{"code":"ABC12345"}]"""
      }
    }

    val state = client.fetchOwnerSharing(session)

    assertEquals("ABC12345", state.pendingInviteCode)
    assertEquals("s1", state.activeShareId)
    assertTrue(state.hasRevokedShare)
    assertEquals("/rest/v1/shares", captured[0].path)
    assertEquals("owner_id=eq.user-1&select=id,status,revoked_at&order=created_at.desc", captured[0].query)
    assertEquals("/rest/v1/invite_codes", captured[1].path)
    assertEquals(
      "owner_id=eq.user-1&used_at=is.null&revoked_at=is.null&select=code&order=created_at.desc&limit=1",
      captured[1].query,
    )
  }

  @Test
  fun activeViewerOwnerReturnsSharedOwnerOrNull() = runBlocking {
    responder = { _, _, _ -> 200 to """[{"owner_id":"owner-9"}]""" }

    assertEquals("owner-9", client.activeViewerOwner(session))
    assertEquals("/rest/v1/shares", captured.single().path)
    assertEquals(
      "viewer_id=eq.user-1&status=eq.active&revoked_at=is.null&select=owner_id&order=created_at.asc",
      captured.single().query,
    )

    captured.clear()
    responder = { _, _, _ -> 200 to "[]" }
    assertNull(client.activeViewerOwner(session))
  }

  @Test
  fun redeemInviteCallsRpcAndReturnsOwnerId() = runBlocking {
    responder = { _, _, _ -> 200 to "\"00000000-0000-0000-0000-000000000009\"" }

    val ownerId = client.redeemInvite(session, "  abcd1234  ")

    assertEquals("00000000-0000-0000-0000-000000000009", ownerId)
    val request = captured.single()
    assertEquals("POST", request.method)
    assertEquals("/rest/v1/rpc/redeem_invite", request.path)
    assertEquals("abcd1234", JSONObject(request.body).getString("p_code"))
    assertEquals("Bearer access-1", request.headers["authorization"])
  }

  @Test
  fun redeemInviteSurfacesServerMessage() = runBlocking {
    responder = { _, _, _ -> 400 to """{"code":"P0001","message":"Invalid or used invite code"}""" }

    val error = runCatching { client.redeemInvite(session, "BADCODE99") }.exceptionOrNull()

    assertTrue(error is CloudRestException)
    assertEquals(400, (error as CloudRestException).statusCode)
    assertEquals("Invalid or used invite code", error.message)
  }

  @Test
  fun revokeShareCallsAtomicRpc() = runBlocking {
    responder = { _, _, _ -> 200 to "" }

    client.revokeShare(session, "share-1")

    val request = captured.single()
    assertEquals("POST", request.method)
    assertEquals("/rest/v1/rpc/revoke_share", request.path)
    val body = JSONObject(request.body)
    assertEquals("share-1", body.getString("p_share_id"))
    assertEquals(5_000L, body.getLong("p_now"))
  }

  @Test
  fun alertThresholdReadsAndSavesOwnerSetting() = runBlocking {
    responder = { _, _, _ -> 200 to """[{"very_high":280}]""" }

    assertEquals(280, client.fetchAlertVeryHigh(session))
    assertEquals("/rest/v1/alert_settings", captured.single().path)
    assertEquals("owner_id=eq.user-1&select=very_high&limit=1", captured.single().query)

    captured.clear()
    responder = { _, _, _ -> 200 to "" }
    client.saveAlertVeryHigh(session, 260)

    val request = captured.single()
    assertEquals("POST", request.method)
    assertEquals("/rest/v1/alert_settings", request.path)
    assertEquals("on_conflict=owner_id", request.query)
    assertEquals("resolution=merge-duplicates,return=minimal", request.headers["prefer"])
    val body = JSONObject(request.body)
    assertEquals("user-1", body.getString("owner_id"))
    assertEquals(260, body.getInt("very_high"))
    assertEquals(5_000L, body.getLong("updated_at"))

    captured.clear()
    responder = { _, _, _ -> 200 to "[]" }
    assertNull(client.fetchAlertVeryHigh(session))
  }

  @Test
  fun deviceTokenRegistersAndRemovesForCurrentUser() = runBlocking {
    responder = { _, _, _ -> 200 to "" }

    client.registerDeviceToken(session, "token-abc", now = 7_000L)
    var request = captured.single()
    assertEquals("POST", request.method)
    assertEquals("/rest/v1/device_tokens", request.path)
    assertEquals("on_conflict=user_id,fcm_token", request.query)
    assertEquals("resolution=ignore-duplicates,return=minimal", request.headers["prefer"])
    val body = JSONObject(request.body)
    assertEquals("user-1", body.getString("user_id"))
    assertEquals("token-abc", body.getString("fcm_token"))
    assertEquals(7_000L, body.getLong("created_at"))

    captured.clear()
    client.removeDeviceToken(session, "token abc/1")
    request = captured.single()
    assertEquals("DELETE", request.method)
    assertEquals("/rest/v1/device_tokens", request.path)
    assertEquals("user_id=eq.user-1&fcm_token=eq.token+abc/1", request.query)
  }

  @Test
  fun generatedInviteCodeUsesUnambiguousTenChars() {
    val code = InviteCodes.generate()

    assertEquals(10, code.length)
    assertTrue(code.all { it in "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" })
  }
}
