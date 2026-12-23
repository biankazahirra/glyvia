package app.glyvia.cloud

import org.json.JSONArray
import org.json.JSONObject

class CloudRestException(
  message: String,
  val statusCode: Int,
) : Exception(message)

class CloudRestClient(
  private val config: CloudConfig,
  private val http: CloudHttp,
  private val fetchPageSize: Int = 1000,
) {
  private val base = config.normalizedUrl

  suspend fun upsert(table: CloudTable, rows: List<JSONObject>, accessToken: String) {
    if (rows.isEmpty()) return
    val body = JSONArray().apply { rows.forEach { put(it) } }.toString()
    val prefer = if (table.ignoreDuplicates) {
      "resolution=ignore-duplicates,return=minimal"
    } else {
      "resolution=merge-duplicates,return=minimal"
    }
    val result = http.execute(
      "POST",
      "$base/rest/v1/${table.tableName}?on_conflict=${table.conflictColumns}",
      headers(accessToken) + ("Prefer" to prefer),
      body,
    )
    if (result.status !in 200..299) {
      throw CloudRestException(errorMessage(result.body, "Couldn't back up"), result.status)
    }
  }

  suspend fun fetch(table: CloudTable, accessToken: String): List<JSONObject> {
    val rows = mutableListOf<JSONObject>()
    var offset = 0
    while (true) {
      val url = "$base/rest/v1/${table.tableName}?select=*&order=id.asc&limit=$fetchPageSize&offset=$offset"
      val result = http.execute("GET", url, headers(accessToken), null)
      if (result.status !in 200..299) {
        throw CloudRestException(errorMessage(result.body, "Couldn't restore"), result.status)
      }
      val page = runCatching { JSONArray(result.body) }.getOrElse {
        throw CloudRestException("The cloud sent an unexpected response.", result.status)
      }
      val count = page.length()
      for (i in 0 until count) rows += page.getJSONObject(i)
      if (count < fetchPageSize) return rows
      offset += count
    }
  }

  private fun headers(accessToken: String): Map<String, String> = mapOf(
    "apikey" to config.publishableKey,
    "Authorization" to "Bearer $accessToken",
    "Content-Type" to "application/json",
    "Accept" to "application/json",
  )

  private fun errorMessage(body: String, fallback: String): String {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return fallback
    for (key in listOf("message", "error_description", "msg", "error")) {
      val value = json.optString(key)
      if (value.isNotBlank()) return value
    }
    return fallback
  }
}
