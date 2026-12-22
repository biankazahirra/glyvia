package app.glyvia.cloud

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CloudAuthClientTest {
  private data class Captured(val method: String, val path: String, val query: String?, val headers: Map<String, String>, val body: String)

  private lateinit var server: HttpServer
  private val captured = CopyOnWriteArrayList<Captured>()
  private var responder: (HttpExchange, String) -> Pair<Int, String> = { _, _ -> 500 to "" }
  private val store = MemorySessionStore()
  private var now = 1_000_000L
  private lateinit var client: CloudAuthClient

  @Before
  fun setUp() {
    server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/") { exchange ->
      val body = exchange.requestBody.bufferedReader().use { it.readText() }
      val headers = exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") }
      captured += Captured(exchange.requestMethod, exchange.requestURI.path, exchange.requestURI.query, headers, body)
      val (status, response) = responder(exchange, body)
      val bytes = response.toByteArray()
      exchange.responseHeaders.add("Content-Type", "application/json")
      exchange.sendResponseHeaders(status, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
      exchange.close()
    }
    server.start()
    val config = CloudConfig("http://127.0.0.1:${server.address.port}", "sb_publishable_test")
    client = CloudAuthClient(config, UrlConnectionCloudHttp(), store) { now }
  }

  @After
  fun tearDown() {
    server.stop(0)
  }

  @Test
  fun signInStoresSessionAndSendsExpectedRequest() = runBlocking {
    responder = { _, _ ->
      200 to """
        {"access_token":"access-1","refresh_token":"refresh-1","expires_at":3000,"expires_in":3600,
         "user":{"id":"user-1","email":"bian@example.com"}}
      """.trimIndent()
    }

    val session = client.signIn(" bian@example.com ", "secret-pw")

    assertEquals("user-1", session.userId)
    assertEquals("bian@example.com", session.email)
    assertEquals("access-1", session.accessToken)
    assertEquals("refresh-1", session.refreshToken)
    assertEquals(3_000_000L, session.expiresAtMillis)
    assertEquals(session, store.load())

    val request = captured.single()
    assertEquals("POST", request.method)
    assertEquals("/auth/v1/token", request.path)
    assertEquals("grant_type=password", request.query)
    assertEquals("sb_publishable_test", request.headers["apikey"])
    assertEquals("Bearer sb_publishable_test", request.headers["authorization"])
    val body = JSONObject(request.body)
    assertEquals("bian@example.com", body.getString("email"))
    assertEquals("secret-pw", body.getString("password"))
  }

  @Test
  fun signUpReturnsConfirmationRequiredWhenNoSession() = runBlocking {
    responder = { _, _ -> 200 to """{"id":"user-1","email":"bian@example.com"}""" }

    val outcome = client.signUp("bian@example.com", "secret-pw")

    assertTrue(outcome is SignUpOutcome.ConfirmationRequired)
    assertNull(store.load())
    assertEquals("/auth/v1/signup", captured.single().path)
  }

  @Test
  fun signUpStoresSessionWhenReturned() = runBlocking {
    responder = { _, _ ->
      200 to """
        {"access_token":"access-1","refresh_token":"refresh-1","expires_in":3600,
         "user":{"id":"user-1","email":"bian@example.com"}}
      """.trimIndent()
    }

    val outcome = client.signUp("bian@example.com", "secret-pw")

    assertTrue(outcome is SignUpOutcome.SignedIn)
    val session = (outcome as SignUpOutcome.SignedIn).session
    assertEquals("access-1", session.accessToken)
    assertEquals(now + 3_600_000L, session.expiresAtMillis)
    assertEquals(session, store.load())
  }

  @Test
  fun signInErrorThrowsServerMessage() = runBlocking {
    responder = { _, _ -> 400 to """{"error_description":"Invalid login credentials"}""" }

    val error = runCatching { client.signIn("bian@example.com", "wrong") }.exceptionOrNull()

    assertTrue(error is CloudAuthException)
    assertEquals("Invalid login credentials", error?.message)
    assertNull(store.load())
  }

  @Test
  fun signInRejectsResponseWithoutToken() = runBlocking {
    responder = { _, _ -> 200 to """{"user":{"id":"user-1","email":"bian@example.com"}}""" }

    val error = runCatching { client.signIn("bian@example.com", "secret-pw") }.exceptionOrNull()

    assertTrue(error is CloudAuthException)
    assertNull(store.load())
  }

  @Test
  fun ensureFreshSessionReturnsCurrentWhenNotExpired() = runBlocking {
    val session = CloudSession("user-1", "bian@example.com", "access-1", "refresh-1", now + 600_000L)
    store.save(session)

    assertEquals(session, client.ensureFreshSession())
    assertTrue(captured.isEmpty())
  }

  @Test
  fun ensureFreshSessionRefreshesExpiredToken() = runBlocking {
    store.save(CloudSession("user-1", "bian@example.com", "old-access", "refresh-1", now - 1))
    responder = { _, _ ->
      200 to """
        {"access_token":"new-access","refresh_token":"refresh-2","expires_at":4000,
         "user":{"id":"user-1","email":"bian@example.com"}}
      """.trimIndent()
    }

    val refreshed = client.ensureFreshSession()

    assertNotNull(refreshed)
    assertEquals("new-access", refreshed?.accessToken)
    assertEquals("refresh-2", refreshed?.refreshToken)
    assertEquals(4_000_000L, refreshed?.expiresAtMillis)
    assertEquals(refreshed, store.load())
    val request = captured.single()
    assertEquals("grant_type=refresh_token", request.query)
    assertEquals("refresh-1", JSONObject(request.body).getString("refresh_token"))
  }

  @Test
  fun ensureFreshSessionClearsInvalidRefreshToken() = runBlocking {
    store.save(CloudSession("user-1", "bian@example.com", "old-access", "bad-refresh", now - 1))
    responder = { _, _ -> 400 to """{"error":"invalid_grant","error_description":"Invalid Refresh Token"}""" }

    val refreshed = client.ensureFreshSession()

    assertNull(refreshed)
    assertNull(store.load())
  }

  @Test
  fun ensureFreshSessionSerializesConcurrentRefresh() = runBlocking {
    store.save(CloudSession("user-1", "bian@example.com", "old-access", "refresh-1", now - 1))
    val calls = AtomicInteger()
    val firstStarted = CountDownLatch(1)
    val http = object : CloudHttp {
      override fun execute(method: String, url: String, headers: Map<String, String>, body: String?): HttpResult {
        val call = calls.incrementAndGet()
        firstStarted.countDown()
        if (call == 1) Thread.sleep(200)
        return HttpResult(
          200,
          """{"access_token":"new-$call","refresh_token":"refresh-$call","expires_at":4000,"user":{"id":"user-1","email":"bian@example.com"}}""",
        )
      }
    }
    val concurrent = CloudAuthClient(CloudConfig("https://example.supabase.co", "sb_publishable_test"), http, store) { now }

    val first = async(Dispatchers.Default) { concurrent.ensureFreshSession() }
    assertTrue(firstStarted.await(2, TimeUnit.SECONDS))
    val second = async(Dispatchers.Default) { concurrent.ensureFreshSession() }
    val results = awaitAll(first, second)

    assertEquals(1, calls.get())
    assertEquals("new-1", results[0]?.accessToken)
    assertEquals("new-1", results[1]?.accessToken)
  }

  @Test
  fun ensureFreshSessionPreservesSessionOnRateLimit() = runBlocking {
    val expired = CloudSession("user-1", "bian@example.com", "old-access", "refresh-1", now - 1)
    store.save(expired)
    val http = object : CloudHttp {
      override fun execute(method: String, url: String, headers: Map<String, String>, body: String?): HttpResult =
        HttpResult(429, """{"error_description":"Too many requests"}""")
    }
    val limited = CloudAuthClient(CloudConfig("https://example.supabase.co", "sb_publishable_test"), http, store) { now }

    val error = runCatching { limited.ensureFreshSession() }.exceptionOrNull()

    assertTrue(error is CloudAuthException)
    assertEquals(429, (error as CloudAuthException).statusCode)
    assertEquals(expired, store.load())
  }

  @Test
  fun signOutCallsLogoutAndClearsSession() = runBlocking {
    store.save(CloudSession("user-1", "bian@example.com", "access-1", "refresh-1", now + 600_000L))
    responder = { _, _ -> 204 to "" }

    client.signOut()

    assertNull(store.load())
    val request = captured.single()
    assertEquals("/auth/v1/logout", request.path)
    assertEquals("Bearer access-1", request.headers["authorization"])
  }

  @Test
  fun signOutClearsSessionWhenNetworkFails() = runBlocking {
    store.save(CloudSession("user-1", "bian@example.com", "access-1", "refresh-1", now + 600_000L))
    val offline = CloudAuthClient(CloudConfig("http://127.0.0.1:1", "sb_publishable_test"), UrlConnectionCloudHttp(), store) { now }

    offline.signOut()

    assertNull(store.load())
  }

  @Test
  fun cloudConfigRequiresHttpsAndPublishableKey() {
    assertTrue(CloudConfig("https://example.supabase.co/", "sb_publishable_abc").isConfigured)
    assertFalse(CloudConfig("http://example.supabase.co", "sb_publishable_abc").isConfigured)
    assertFalse(CloudConfig("https://example.supabase.co", "").isConfigured)
    assertFalse(CloudConfig("https://example.supabase.co", "sb_secret_abc").isConfigured)
  }

  private class MemorySessionStore : CloudSessionStore {
    private var value: CloudSession? = null
    override fun load(): CloudSession? = value
    override fun save(session: CloudSession) {
      value = session
    }
    override fun clear() {
      value = null
    }
  }
}
