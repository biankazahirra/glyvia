package app.glyvia.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.glyvia.R

val HeaderInRange = Color(0xFF0B6B6A)
val HeaderLow = Color(0xFFB4232F)
val HeaderHigh = Color(0xFFA35200)

val Jakarta = FontFamily(
  Font(R.font.plus_jakarta_sans, weight = FontWeight.Normal),
  Font(R.font.plus_jakarta_sans, weight = FontWeight.Medium),
  Font(R.font.plus_jakarta_sans, weight = FontWeight.SemiBold),
  Font(R.font.plus_jakarta_sans, weight = FontWeight.Bold),
  Font(R.font.plus_jakarta_sans, weight = FontWeight.ExtraBold),
)

@Immutable
data class GlyviaTokens(
  val ink: Color,
  val surface: Color,
  val inRange: Color,
  val low: Color,
  val high: Color,
  val bolus: Color,
  val basal: Color,
  val onHeader: Color,
)

private val LightTokens = GlyviaTokens(
  ink = Color(0xFF14213D),
  surface = Color(0xFFF0F2FA),
  inRange = Color(0xFF0B6B6A),
  low = Color(0xFFB4232F),
  high = Color(0xFFA35200),
  bolus = Color(0xFFC25400),
  basal = Color(0xFF2456C4),
  onHeader = Color.White,
)

private val DarkTokens = GlyviaTokens(
  ink = Color(0xFFE6E9F2),
  surface = Color(0xFF101522),
  inRange = Color(0xFF6FD3D0),
  low = Color(0xFFFFB4AB),
  high = Color(0xFFFFB77C),
  bolus = Color(0xFFFFB77C),
  basal = Color(0xFFAFC6FF),
  onHeader = Color(0xFF101522),
)

val LocalGlyviaTokens = staticCompositionLocalOf { LightTokens }

private val GlyviaTypography = Typography(
  displayLarge = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 72.sp,
    lineHeight = 78.sp,
  ),
  headlineMedium = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 26.sp,
    lineHeight = 32.sp,
  ),
  titleLarge = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.Bold,
    fontSize = 20.sp,
    lineHeight = 26.sp,
  ),
  titleMedium = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 22.sp,
  ),
  bodyLarge = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
  ),
  bodyMedium = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 21.sp,
  ),
  bodySmall = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 17.sp,
  ),
  labelLarge = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.SemiBold,
    fontSize = 15.sp,
    lineHeight = 20.sp,
  ),
  labelMedium = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
  ),
  labelSmall = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
  ),
)

private val LightColors = lightColorScheme(
  primary = Color(0xFF0B6B6A),
  onPrimary = Color.White,
  primaryContainer = Color(0xFFB7EBE8),
  onPrimaryContainer = Color(0xFF00201F),
  secondary = Color(0xFF2456C4),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFD9E2FF),
  onSecondaryContainer = Color(0xFF001945),
  tertiary = Color(0xFFA35200),
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFFFDCC2),
  onTertiaryContainer = Color(0xFF321400),
  background = Color(0xFFF0F2FA),
  onBackground = Color(0xFF14213D),
  surface = Color(0xFFF0F2FA),
  onSurface = Color(0xFF14213D),
  surfaceVariant = Color(0xFFE2E7F5),
  onSurfaceVariant = Color(0xFF414A63),
  outline = Color(0xFF717A94),
  error = Color(0xFFB4232F),
  onError = Color.White,
  errorContainer = Color(0xFFFFDAD8),
  onErrorContainer = Color(0xFF40000A),
)

private val DarkColors = darkColorScheme(
  primary = Color(0xFF6FD3D0),
  onPrimary = Color(0xFF003735),
  primaryContainer = Color(0xFF00504F),
  onPrimaryContainer = Color(0xFFB7EBE8),
  secondary = Color(0xFFAFC6FF),
  onSecondary = Color(0xFF002E69),
  secondaryContainer = Color(0xFF1B3F86),
  onSecondaryContainer = Color(0xFFD9E2FF),
  tertiary = Color(0xFFFFB77C),
  onTertiary = Color(0xFF552B00),
  tertiaryContainer = Color(0xFF753F00),
  onTertiaryContainer = Color(0xFFFFDCC2),
  background = Color(0xFF101522),
  onBackground = Color(0xFFE6E9F2),
  surface = Color(0xFF101522),
  onSurface = Color(0xFFE6E9F2),
  surfaceVariant = Color(0xFF263047),
  onSurfaceVariant = Color(0xFFC4C9D9),
  outline = Color(0xFF8E97B0),
  error = Color(0xFFFFB4AB),
  onError = Color(0xFF690005),
  errorContainer = Color(0xFF93000F),
  onErrorContainer = Color(0xFFFFDAD8),
)

@Composable
fun GlyviaTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val tokens = if (darkTheme) DarkTokens else LightTokens
  CompositionLocalProvider(LocalGlyviaTokens provides tokens) {
    MaterialTheme(
      colorScheme = if (darkTheme) DarkColors else LightColors,
      typography = GlyviaTypography,
      content = content,
    )
  }
}


