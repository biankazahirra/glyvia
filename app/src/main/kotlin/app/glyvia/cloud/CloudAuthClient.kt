package app.glyvia.cloud

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

class CloudAuthClient(
  private val config: CloudConfig,
  private val http: CloudHttp,
  private val store: CloudSessionStore,
  private val clock: () -> Long = System::currentTimeMillis,
) {
  private val base = config.normalizedUrl
  private val refreshMutex = Mutex()

  suspend fun signUp(email: String, password: String): SignUpOutcome {
    val cleanEmail = requireEmail(email)
    requirePassword(password)
    val body = JSONObject().put("email", cleanEmail).put("password", password).toString()
    val result = http.execute("POST", "$base/auth/v1/signup", defaultHeaders(), body)
    checkSuccess(result, "Couldn't create the account")
    val session = parseSession(parseObject(result.body), cleanEmail)
    if (session != null) {
      store.save(session)
      return SignUpOutcome.SignedIn(session)
    }
    return SignUpOutcome.ConfirmationRequired
  }

  suspend fun signIn(email: String, password: String): CloudSession {
    val cleanEmail = requireEmail(email)
    requirePassword(password)
    val body = JSONObject().put("email", cleanEmail).put("password", password).toString()
    val result = http.execute("POST", "$base/auth/v1/token?grant_type=password", defaultHeaders(), body)
    checkSuccess(result, "Couldn't sign in")
    val session = parseSession(parseObject(result.body), cleanEmail)
      ?: throw CloudAuthException("Sign in response did not include a session")
    store.save(session)
    return session
  }

  suspend fun ensureFreshSession(): CloudSession? = refreshMutex.withLock {
    val session = store.load() ?: return@withLock null
    if (session.expiresAtMillis - clock() > 60_000L) return@withLock session
    try {
      refresh(session)
    } catch (e: CloudAuthException) {
      if (e.statusCode == 400 || e.statusCode == 401) {
        store.clear()
        null
      } else {
        throw e
      }
    }
  }

  suspend fun signOut() {
    val session = store.load()
    try {
      if (session != null) {
        runCatching {
          http.execute(
            "POST",
            "$base/auth/v1/logout",
            defaultHeaders() + ("Authorization" to "Bearer ${session.accessToken}"),
            null,
          )
        }
      }
    } finally {
      store.clear()
    }
  }

  private fun refresh(session: CloudSession): CloudSession {
    val body = JSONObject().put("refresh_token", session.refreshToken).toString()
    val result = http.execute("POST", "$base/auth/v1/token?grant_type=refresh_token", defaultHeaders(), body)
    checkSuccess(result, "Session refresh failed")
    val refreshed = parseSession(parseObject(result.body), session.email)
      ?: throw CloudAuthException("Refresh response did not include a session")
    store.save(refreshed)
    return refreshed
  }

  private fun parseSession(json: JSONObject, fallbackEmail: String): CloudSession? {
    val accessToken = json.optString("access_token").takeIf { it.isNotBlank() } ?: return null
    val refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() }
      ?: throw CloudAuthException("Cloud response did not include a refresh token")
    val user = json.optJSONObject("user")
    val userId = user?.optString("id")?.takeIf { it.isNotBlank() } ?: ""
    val email = user?.optString("email")?.takeIf { it.isNotBlank() } ?: fallbackEmail
    val expiresAt = when {
      json.optLong("expires_at", 0L) > 0L -> json.optLong("expires_at") * 1000L
      else -> clock() + json.optLong("expires_in", 3600L) * 1000L
    }
    return CloudSession(userId, email, accessToken, refreshToken, expiresAt)
  }

  private fun defaultHeaders(): Map<String, String> = mapOf(
    "apikey" to config.publishableKey,
    "Authorization" to "Bearer ${config.publishableKey}",
    "Content-Type" to "application/json",
    "Accept" to "application/json",
  )

  private fun checkSuccess(result: HttpResult, fallback: String) {
    if (result.status !in 200..299) {
      throw CloudAuthException(errorMessage(result.body, fallback), result.status)
    }
  }

  private fun parseObject(body: String): JSONObject =
    runCatching { JSONObject(body) }.getOrElse { throw CloudAuthException("The cloud sent an unexpected response.") }

  private fun errorMessage(body: String, fallback: String): String {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return fallback
    val keys = listOf("error_description", "msg", "message", "error")
    for (key in keys) {
      val value = json.optString(key)
      if (value.isNotBlank()) return value
    }
    return fallback
  }

  private fun requireEmail(email: String): String {
    val clean = email.trim()
    if (clean.isBlank()) throw CloudAuthException("Enter your email.")
    return clean
  }

  private fun requirePassword(password: String) {
    if (password.isBlank()) throw CloudAuthException("Enter your password.")
  }
}
