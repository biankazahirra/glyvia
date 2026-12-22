package app.glyvia.cloud

data class CloudConfig(
  val url: String,
  val publishableKey: String,
) {
  val normalizedUrl: String
    get() = url.trim().trimEnd('/')

  val isConfigured: Boolean
    get() = normalizedUrl.startsWith("https://") &&
      publishableKey.isNotBlank() &&
      !publishableKey.startsWith("sb_secret_")
}
