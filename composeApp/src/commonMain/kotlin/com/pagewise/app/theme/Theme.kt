package com.pagewise.app.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = Terracotta,
    secondary = MutedGold,
    background = Ivory,
    surface = Ivory,
    onBackground = Ink,
    onSurface = Ink,
)

private val DarkColors = darkColorScheme(
    primary = Terracotta,
    secondary = MutedGold,
    background = IvoryDark,
    surface = IvoryDark,
    onBackground = InkLight,
    onSurface = InkLight,
)

@Composable
fun PagewiseTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = PagewiseTypography,
        content = content,
    )
}
