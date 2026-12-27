package dev.koda.core.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Crimson-raspberry palette matched to the Koda clover icon (#FF2E63 on #000000).
val KodaLightColorScheme = lightColorScheme(
    primary = Color(0xFFC8164B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3E0014),
    secondary = Color(0xFF74565F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E2),
    onSecondaryContainer = Color(0xFF2B151C),
    tertiary = Color(0xFF7D5635),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCC2),
    onTertiaryContainer = Color(0xFF2E1500),
    background = Color(0xFFFFF8F8),
    onBackground = Color(0xFF21191B),
    surface = Color(0xFFFFF8F8),
    onSurface = Color(0xFF21191B),
    surfaceVariant = Color(0xFFF3DDE2),
    onSurfaceVariant = Color(0xFF524347),
    outline = Color(0xFF847277),
    outlineVariant = Color(0xFFD6C1C6),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF0F2),
    surfaceContainer = Color(0xFFFAEAEE),
    surfaceContainerHigh = Color(0xFFF4E4E8),
    surfaceContainerHighest = Color(0xFFEEE0E3),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

val KodaDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF5C87),
    onPrimary = Color(0xFF2C000E),
    primaryContainer = Color(0xFF8A0E37),
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Color(0xFFE6B7C2),
    onSecondary = Color(0xFF44252E),
    secondaryContainer = Color(0xFF4A2530),
    onSecondaryContainer = Color(0xFFFFD9E2),
    tertiary = Color(0xFFF0BC93),
    onTertiary = Color(0xFF48290E),
    tertiaryContainer = Color(0xFF623F22),
    onTertiaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF0E0B0D),
    onBackground = Color(0xFFF3E9EC),
    surface = Color(0xFF0E0B0D),
    onSurface = Color(0xFFF3E9EC),
    surfaceVariant = Color(0xFF3E2D32),
    onSurfaceVariant = Color(0xFFD6C0C6),
    outline = Color(0xFF9E8A90),
    outlineVariant = Color(0xFF4D3B41),
    surfaceContainerLowest = Color(0xFF080607),
    surfaceContainerLow = Color(0xFF161114),
    surfaceContainer = Color(0xFF1C1619),
    surfaceContainerHigh = Color(0xFF261E22),
    surfaceContainerHighest = Color(0xFF31272C),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)
