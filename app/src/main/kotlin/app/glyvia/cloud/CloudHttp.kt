package app.glyvia.cloud

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class HttpResult(
  val status: Int,
  val body: String,
)

interface CloudHttp {
  fun execute(method: String, url: String, headers: Map<String, String>, body: String?): HttpResult
}

class CloudNetworkException(message: String) : Exception(message)

class UrlConnectionCloudHttp : CloudHttp {
  override fun execute(method: String, url: String, headers: Map<String, String>, body: String?): HttpResult {
    val connection = try {
      URL(url).openConnection() as HttpURLConnection
    } catch (_: IOException) {
      throw CloudNetworkException("Couldn't reach the cloud. Check your connection.")
    } catch (_: IllegalArgumentException) {
      throw CloudNetworkException("Invalid cloud address")
    }
    try {
      connection.requestMethod = method
      connection.connectTimeout = 15_000
      connection.readTimeout = 15_000
      connection.instanceFollowRedirects = false
      connection.useCaches = false
      headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
      if (body != null) {
        connection.doOutput = true
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
      }
      val status = connection.responseCode
      val stream = if (status in 200..299) connection.inputStream else connection.errorStream
      val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
      return HttpResult(status, text)
    } catch (_: IOException) {
      throw CloudNetworkException("Couldn't reach the cloud. Check your connection.")
    } finally {
      connection.disconnect()
    }
  }
}
