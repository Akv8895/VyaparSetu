package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VyaparSetuColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = OnNavyPrimary,
    primaryContainer = IndigoPrimaryContainer,
    onPrimaryContainer = OnIndigoPrimaryContainer,
    secondary = RoyalIndigo,
    onSecondary = OnRoyalIndigo,
    secondaryContainer = RoyalIndigoContainer,
    onSecondaryContainer = OnRoyalIndigoContainer,
    tertiary = SaffronAccent,
    onTertiary = OnSaffronAccent,
    tertiaryContainer = SaffronContainer,
    onTertiaryContainer = OnSaffronContainer,
    background = CanvasBackground,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = LightGraySurface,
    onSurfaceVariant = TextSecondary,
    outline = SubtleOutline,
    outlineVariant = SubtleOutline,
    error = AlertRed,
    onError = OnNavyPrimary,
    errorContainer = AlertRedContainer,
    onErrorContainer = AlertRed
)

val VyaparSetuShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun VyaparSetuTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VyaparSetuColorScheme,
        typography = VyaparSetuTypography,
        shapes = VyaparSetuShapes,
        content = content
    )
}
