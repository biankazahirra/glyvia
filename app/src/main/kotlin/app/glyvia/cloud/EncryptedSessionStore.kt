package app.glyvia.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

class EncryptedSessionStore(context: Context) : CloudSessionStore {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  override fun load(): CloudSession? {
    val packed = prefs.getString(KEY_BLOB, null) ?: return null
    return runCatching {
      val bytes = Base64.decode(packed, Base64.NO_WRAP)
      if (bytes.size <= IV_SIZE) return null
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes.copyOfRange(0, IV_SIZE)))
      val json = JSONObject(String(cipher.doFinal(bytes.copyOfRange(IV_SIZE, bytes.size)), Charsets.UTF_8))
      CloudSession(
        userId = json.getString("userId"),
        email = json.getString("email"),
        accessToken = json.getString("accessToken"),
        refreshToken = json.getString("refreshToken"),
        expiresAtMillis = json.getLong("expiresAtMillis"),
      )
    }.getOrElse {
      clear()
      null
    }
  }

  override fun save(session: CloudSession) {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, secretKey())
    val plain = JSONObject()
      .put("userId", session.userId)
      .put("email", session.email)
      .put("accessToken", session.accessToken)
      .put("refreshToken", session.refreshToken)
      .put("expiresAtMillis", session.expiresAtMillis)
      .toString()
      .toByteArray(Charsets.UTF_8)
    val blob = Base64.encodeToString(cipher.iv + cipher.doFinal(plain), Base64.NO_WRAP)
    prefs.edit().putString(KEY_BLOB, blob).apply()
  }

  override fun clear() {
    prefs.edit().remove(KEY_BLOB).apply()
  }

  private fun secretKey(): SecretKey {
    val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    val existing = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    if (existing != null) return existing
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generator.init(
      KeyGenParameterSpec.Builder(
        KEY_ALIAS,
        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
      )
        .setKeySize(256)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .build(),
    )
    return generator.generateKey()
  }

  private companion object {
    const val PREFS = "glyvia_cloud_session"
    const val KEY_BLOB = "session"
    const val KEY_ALIAS = "glyvia_cloud_session_key"
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val IV_SIZE = 12
  }
}
