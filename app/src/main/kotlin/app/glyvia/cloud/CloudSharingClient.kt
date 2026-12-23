package app.glyvia.cloud

import app.glyvia.domain.AlertRules
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

data class OwnerSharingState(
  val pendingInviteCode: String? = null,
  val activeShareId: String? = null,
  val hasRevokedShare: Boolean = false,
)

class CloudSharingClient(
  private val config: CloudConfig,
  private val http: CloudHttp,
  private val clock: () -> Long = System::currentTimeMillis,
  private val codeGenerator: () -> String = { InviteCodes.generate() },
) {
  private val base = config.normalizedUrl

  suspend fun createInvite(session: CloudSession): String {
    val code = codeGenerator()
    execute(
      "POST",
      "$base/rest/v1/rpc/create_invite",
      session.accessToken,
      JSONObject()
        .put("p_id", UUID.randomUUID().toString())
        .put("p_code", code)
        .put("p_created_at", clock())
        .toString(),
    )
    return code
  }

  suspend fun fetchOwnerSharing(session: CloudSession): OwnerSharingState {
    val shares = getArray(
      "$base/rest/v1/shares?owner_id=eq.${session.userId}&select=id,status,revoked_at&order=created_at.desc",
      session.accessToken,
    )
    val active = shares.firstOrNull {
      it.optString("status") == "active" && it.isNull("revoked_at")
    }
    val revoked = shares.any { it.optString("status") == "revoked" || !it.isNull("revoked_at") }
    val pending = getArray(
      "$base/rest/v1/invite_codes?owner_id=eq.${session.userId}&used_at=is.null&revoked_at=is.null" +
        "&select=code&order=created_at.desc&limit=1",
      session.accessToken,
    )
    return OwnerSharingState(
      pendingInviteCode = pending.firstOrNull()?.optString("code")?.takeIf { it.isNotBlank() },
      activeShareId = active?.optString("id")?.takeIf { it.isNotBlank() },
      hasRevokedShare = revoked,
    )
  }

  suspend fun activeViewerOwner(session: CloudSession): String? {
    val shares = getArray(
      "$base/rest/v1/shares?viewer_id=eq.${session.userId}&status=eq.active&revoked_at=is.null" +
        "&select=owner_id&order=created_at.asc",
      session.accessToken,
    )
    return shares.firstOrNull()?.optString("owner_id")?.takeIf { it.isNotBlank() }
  }

  suspend fun redeemInvite(session: CloudSession, code: String): String {
    val body = JSONObject().put("p_code", code.trim()).toString()
    val response = execute("POST", "$base/rest/v1/rpc/redeem_invite", session.accessToken, body)
    val value = runCatching { JSONTokener(response).nextValue() }.getOrNull()
    return (value as? String)?.takeIf { it.isNotBlank() }
      ?: throw CloudRestException("The cloud sent an unexpected response.", 200)
  }

  suspend fun revokeShare(session: CloudSession, shareId: String) {
    execute(
      "POST",
      "$base/rest/v1/rpc/revoke_share",
      session.accessToken,
      JSONObject()
        .put("p_share_id", shareId)
        .put("p_now", clock())
        .toString(),
    )
  }

  suspend fun fetchAlertVeryHigh(session: CloudSession): Int? {
    val rows = getArray(
      "$base/rest/v1/alert_settings?owner_id=eq.${session.userId}&select=very_high&limit=1",
      session.accessToken,
    )
    val value = rows.firstOrNull()?.optInt("very_high", 0) ?: return null
    return AlertRules.clampVeryHigh(value)
  }

  suspend fun saveAlertVeryHigh(session: CloudSession, veryHigh: Int) {
    require(AlertRules.isValidVeryHigh(veryHigh)) {
      "Set the very high threshold between ${AlertRules.MIN_VERY_HIGH} and ${AlertRules.MAX_VERY_HIGH} mg/dL"
    }
    val now = clock()
    execute(
      "POST",
      "$base/rest/v1/alert_settings?on_conflict=owner_id",
      session.accessToken,
      JSONObject()
        .put("owner_id", session.userId)
        .put("created_at", now)
        .put("updated_at", now)
        .put("very_high", veryHigh)
        .toString(),
      mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"),
    )
  }

  suspend fun registerDeviceToken(session: CloudSession, token: String, now: Long = clock()) {
    execute(
      "POST",
      "$base/rest/v1/device_tokens?on_conflict=user_id,fcm_token",
      session.accessToken,
      JSONObject()
        .put("id", UUID.randomUUID().toString())
        .put("user_id", session.userId)
        .put("fcm_token", token)
        .put("created_at", now)
        .put("updated_at", now)
        .toString(),
      mapOf("Prefer" to "resolution=ignore-duplicates,return=minimal"),
    )
  }

  suspend fun removeDeviceToken(session: CloudSession, token: String) {
    val encoded = URLEncoder.encode(token, "UTF-8")
    execute(
      "DELETE",
      "$base/rest/v1/device_tokens?user_id=eq.${session.userId}&fcm_token=eq.$encoded",
      session.accessToken,
      null,
    )
  }

  private suspend fun getArray(url: String, accessToken: String): List<JSONObject> {
    val body = execute("GET", url, accessToken, null)
    val array = runCatching { JSONArray(body) }.getOrElse {
      throw CloudRestException("The cloud sent an unexpected response.", 200)
    }
    return List(array.length()) { array.getJSONObject(it) }
  }

  private suspend fun execute(
    method: String,
    url: String,
    accessToken: String,
    body: String?,
    extraHeaders: Map<String, String> = emptyMap(),
  ): String {
    val headers = mapOf(
      "apikey" to config.publishableKey,
      "Authorization" to "Bearer $accessToken",
      "Content-Type" to "application/json",
      "Accept" to "application/json",
    ) + extraHeaders
    val result = http.execute(method, url, headers, body)
    if (result.status !in 200..299) {
      throw CloudRestException(errorMessage(result.body), result.status)
    }
    return result.body
  }

  private fun errorMessage(body: String): String {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return "Something went wrong with the cloud."
    for (key in listOf("message", "error_description", "msg", "error")) {
      val value = json.optString(key)
      if (value.isNotBlank()) return value
    }
    return "Something went wrong with the cloud."
  }
}

object InviteCodes {
  private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
  private val random = SecureRandom()

  fun generate(): String = buildString(10) {
    repeat(10) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
  }
}
