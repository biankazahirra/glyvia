package app.glyvia.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF14213D)
private val Surface = Color(0xFFF0F2FA)
private val InRange = Color(0xFF0B6B6A)
private val Low = Color(0xFFB4232F)
private val High = Color(0xFFA35200)
private val Bolus = Color(0xFFC25400)
private val Basal = Color(0xFF2456C4)

private val LightColors = lightColorScheme(
  primary = InRange,
  onPrimary = Color.White,
  secondary = Basal,
  onSecondary = Color.White,
  tertiary = High,
  onTertiary = Color.White,
  background = Surface,
  onBackground = Ink,
  surface = Surface,
  onSurface = Ink,
  error = Low,
  onError = Color.White,
)

private val DarkColors = darkColorScheme(
  primary = Color(0xFF6FD3D0),
  onPrimary = Color(0xFF003735),
  secondary = Color(0xFFAFC6FF),
  onSecondary = Color(0xFF002E69),
  tertiary = Color(0xFFFFB77C),
  onTertiary = Color(0xFF552B00),
  background = Color(0xFF101522),
  onBackground = Color(0xFFE6E9F2),
  surface = Color(0xFF171D2E),
  onSurface = Color(0xFFE6E9F2),
  error = Color(0xFFFFB4AB),
  onError = Color(0xFF690005),
  surfaceVariant = Color(0xFF263047),
  onSurfaceVariant = Color(0xFFC4C9D9),
)

@Composable
fun GlyviaTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = if (darkTheme) DarkColors else LightColors,
    content = content,
  )
}
