package com.ash.mindfulmetrics.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val MindfulDarkColorScheme = darkColorScheme(
    primary = MindfulPrimary,
    secondary = MindfulSecondary,
    tertiary = MindfulInfo,
    surface = MindfulSurfaceDark,
    onSurface = MindfulOnSurfaceDark,
    error = MindfulError,
    onError = androidx.compose.ui.graphics.Color.White
)

private val MindfulLightColorScheme = lightColorScheme(
    primary = MindfulPrimary,
    secondary = MindfulSecondary,
    tertiary = MindfulInfo,
    surface = MindfulSurface,
    surfaceVariant = MindfulSurfaceVariant,
    onSurface = MindfulOnSurface,
    error = MindfulError,
    onError = androidx.compose.ui.graphics.Color.White,
    outline = androidx.compose.ui.graphics.Color.Gray
)

// Legacy color schemes for compatibility
private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80
)

private val LightColorScheme = lightColorScheme(
    primary = Purple40,
    secondary = PurpleGrey40,
    tertiary = Pink40
)

@Composable
fun MindfulMetricsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> MindfulDarkColorScheme
        else -> MindfulLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}