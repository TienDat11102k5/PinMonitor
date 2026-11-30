package com.theodoipin.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.theodoipin.app.domain.model.AppThemeMode

private val LightColorScheme = lightColorScheme(
    primary = PinPrimaryLight,
    onPrimary = PinOnPrimaryLight,
    primaryContainer = PinPrimaryContainerLight,
    onPrimaryContainer = PinOnPrimaryContainerLight,
    secondary = PinSecondaryLight,
    onSecondary = PinOnSecondaryLight,
    secondaryContainer = PinSecondaryContainerLight,
    onSecondaryContainer = PinOnSecondaryContainerLight,
    tertiary = PinTertiaryLight,
    onTertiary = PinOnTertiaryLight,
    tertiaryContainer = PinTertiaryContainerLight,
    onTertiaryContainer = PinOnTertiaryContainerLight,
    error = PinErrorLight,
    onError = PinOnErrorLight,
    background = PinBackgroundLight,
    onBackground = PinOnBackgroundLight,
    surface = PinSurfaceLight,
    onSurface = PinOnSurfaceLight,
    surfaceVariant = PinSurfaceVariantLight,
    onSurfaceVariant = PinOnSurfaceVariantLight,
    outline = PinOutlineLight
)

private val DarkColorScheme = darkColorScheme(
    primary = PinPrimaryDark,
    onPrimary = PinOnPrimaryDark,
    primaryContainer = PinPrimaryContainerDark,
    onPrimaryContainer = PinOnPrimaryContainerDark,
    secondary = PinSecondaryDark,
    onSecondary = PinOnSecondaryDark,
    secondaryContainer = PinSecondaryContainerDark,
    onSecondaryContainer = PinOnSecondaryContainerDark,
    tertiary = PinTertiaryDark,
    onTertiary = PinOnTertiaryDark,
    tertiaryContainer = PinTertiaryContainerDark,
    onTertiaryContainer = PinOnTertiaryContainerDark,
    error = PinErrorDark,
    onError = PinOnErrorDark,
    background = PinBackgroundDark,
    onBackground = PinOnBackgroundDark,
    surface = PinSurfaceDark,
    onSurface = PinOnSurfaceDark,
    surfaceVariant = PinSurfaceVariantDark,
    onSurfaceVariant = PinOnSurfaceVariantDark,
    outline = PinOutlineDark
)

@Composable
fun PinTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = PinTypography,
        content = content
    )
}
