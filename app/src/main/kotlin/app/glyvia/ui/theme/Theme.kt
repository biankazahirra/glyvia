package app.glyvia.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glyvia.R

val HeaderInRange = Color(0xFF0B6B6A)
val HeaderLow = Color(0xFFB4232F)
val HeaderHigh = Color(0xFFA35200)
val GlyviaInk = Color(0xFF14213D)
val GlyviaEmergency = Color(0xFF7A1019)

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
)

private val LightTokens = GlyviaTokens(
  ink = Color(0xFF14213D),
  surface = Color(0xFFF0F2FA),
  inRange = Color(0xFF0B6B6A),
  low = Color(0xFFB4232F),
  high = Color(0xFFA35200),
  bolus = Color(0xFFC25400),
  basal = Color(0xFF2456C4),
)

private val DarkTokens = GlyviaTokens(
  ink = Color(0xFFE6E9F2),
  surface = Color(0xFF101522),
  inRange = Color(0xFF6FD3D0),
  low = Color(0xFFFFB4AB),
  high = Color(0xFFFFB77C),
  bolus = Color(0xFFFF9E62),
  basal = Color(0xFFAFC6FF),
)

val LocalGlyviaTokens = staticCompositionLocalOf { LightTokens }

private val GlyviaTypography = Typography(
  displayLarge = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 72.sp,
    lineHeight = 76.sp,
    letterSpacing = (-1.5).sp,
    fontFeatureSettings = "tnum",
  ),
  headlineMedium = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 26.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.4).sp,
  ),
  titleLarge = TextStyle(
    fontFamily = Jakarta,
    fontWeight = FontWeight.Bold,
    fontSize = 20.sp,
    lineHeight = 26.sp,
    letterSpacing = (-0.2).sp,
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
  onSurfaceVariant = Color(0xFF4B5670),
  surfaceTint = Color(0xFF0B6B6A),
  inverseSurface = Color(0xFF2B3247),
  inverseOnSurface = Color(0xFFEEF1FA),
  inversePrimary = Color(0xFF6FD3D0),
  surfaceDim = Color(0xFFDDE2EF),
  surfaceBright = Color(0xFFF9FAFE),
  surfaceContainerLowest = Color(0xFFFFFFFF),
  surfaceContainerLow = Color(0xFFFFFFFF),
  surfaceContainer = Color(0xFFF2F4FA),
  surfaceContainerHigh = Color(0xFFE9EDF7),
  surfaceContainerHighest = Color(0xFFE1E6F3),
  outline = Color(0xFF7B8499),
  outlineVariant = Color(0xFFD5DAE8),
  scrim = Color(0xFF000000),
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
  background = Color(0xFF0F1420),
  onBackground = Color(0xFFE6E9F2),
  surface = Color(0xFF0F1420),
  onSurface = Color(0xFFE6E9F2),
  surfaceVariant = Color(0xFF252E43),
  onSurfaceVariant = Color(0xFFC4CBDB),
  surfaceTint = Color(0xFF6FD3D0),
  inverseSurface = Color(0xFFE6E9F2),
  inverseOnSurface = Color(0xFF2B3247),
  inversePrimary = Color(0xFF0B6B6A),
  surfaceDim = Color(0xFF0A0E18),
  surfaceBright = Color(0xFF293247),
  surfaceContainerLowest = Color(0xFF0A0E18),
  surfaceContainerLow = Color(0xFF151B2A),
  surfaceContainer = Color(0xFF1A2132),
  surfaceContainerHigh = Color(0xFF21293C),
  surfaceContainerHighest = Color(0xFF293247),
  outline = Color(0xFF8B94AD),
  outlineVariant = Color(0xFF303A52),
  scrim = Color(0xFF000000),
  error = Color(0xFFFFB4AB),
  onError = Color(0xFF690005),
  errorContainer = Color(0xFF93000F),
  onErrorContainer = Color(0xFFFFDAD8),
)

private val GlyviaShapes = Shapes(
  extraSmall = RoundedCornerShape(12.dp),
  small = RoundedCornerShape(14.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(20.dp),
  extraLarge = RoundedCornerShape(28.dp),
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
      shapes = GlyviaShapes,
      content = content,
    )
  }
}


