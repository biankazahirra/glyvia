package app.glyvia.cloud

data class CloudSession(
  val userId: String,
  val email: String,
  val accessToken: String,
  val refreshToken: String,
  val expiresAtMillis: Long,
)

interface CloudSessionStore {
  fun load(): CloudSession?
  fun save(session: CloudSession)
  fun clear()
}

sealed interface SignUpOutcome {
  data class SignedIn(val session: CloudSession) : SignUpOutcome
  data object ConfirmationRequired : SignUpOutcome
}

class CloudAuthException(
  message: String,
  val statusCode: Int? = null,
) : Exception(message)
