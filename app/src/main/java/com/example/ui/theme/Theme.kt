package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
  primary = CobaltLight,
  onPrimary = Color.White,
  primaryContainer = CobaltContainerDark,
  onPrimaryContainer = Color(0xFFDBEAFE),
  secondary = CyanBright,
  onSecondary = Color(0xFF002026),
  secondaryContainer = CyanContainerDark,
  onSecondaryContainer = CyanContainerLight,
  tertiary = AmberManufactured,
  onTertiary = Color.White,
  tertiaryContainer = AmberSoftDark,
  onTertiaryContainer = AmberSoftLight,
  background = SlateSurfaceDark,
  onBackground = TextPrimaryDark,
  surface = SlateCardDark,
  onSurface = TextPrimaryDark,
  surfaceVariant = SlateElevatedDark,
  onSurfaceVariant = TextSecondaryDark,
  outline = OutlineDark,
  outlineVariant = Color(0xFF1E293B),
  error = Color(0xFFF87171),
  onError = Color(0xFF450A0A),
  errorContainer = CrimsonSoftDark,
  onErrorContainer = CrimsonSoftLight,
)

private val LightColorScheme = lightColorScheme(
  primary = CobaltPrimary,
  onPrimary = Color.White,
  primaryContainer = CobaltContainerLight,
  onPrimaryContainer = Color(0xFF1E3A8A),
  secondary = CyanAccent,
  onSecondary = Color.White,
  secondaryContainer = CyanContainerLight,
  onSecondaryContainer = Color(0xFF164E63),
  tertiary = AmberManufactured,
  onTertiary = Color.White,
  tertiaryContainer = AmberSoftLight,
  onTertiaryContainer = Color(0xFF78350F),
  background = CoolAlabaster,
  onBackground = TextPrimaryLight,
  surface = PureCardLight,
  onSurface = TextPrimaryLight,
  surfaceVariant = SlateMutedLight,
  onSurfaceVariant = TextSecondaryLight,
  outline = OutlineLight,
  outlineVariant = Color(0xFFE2E8F0),
  error = CrimsonEmergency,
  onError = Color.White,
  errorContainer = CrimsonSoftLight,
  onErrorContainer = Color(0xFF7F1D1D),
)

val PhifaShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun PhifaLogTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = AppTypography,
    shapes = PhifaShapes,
    content = content,
  )
}
