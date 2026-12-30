package dev.daryl.folio.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import dev.daryl.folio.data.AccentPalette
import dev.daryl.folio.data.FontChoice
import dev.daryl.folio.data.FontColorChoice
import dev.daryl.folio.data.FontScaleOption
import dev.daryl.folio.data.ThemeMode

private fun customScheme(dark: Boolean, primaryLight: Color, primaryDark: Color, containerLight: Color, containerDark: Color): ColorScheme =
    if (dark) {
        darkColorScheme(
            primary = primaryDark,
            onPrimary = Color(0xFF0A1416),
            primaryContainer = containerDark,
            onPrimaryContainer = containerLight,
            secondary = primaryDark.copy(alpha = 0.85f),
            secondaryContainer = Color(0xFF2B3138),
            onSecondaryContainer = Color(0xFFE2E6EC),
            background = Color(0xFF111318),
            surface = Color(0xFF111318),
            surfaceContainerLowest = Color(0xFF0C0E12),
            surfaceContainerLow = Color(0xFF191C20),
            surfaceContainer = Color(0xFF1D2024),
            surfaceContainerHigh = Color(0xFF282A2F),
            surfaceContainerHighest = Color(0xFF33363C),
        )
    } else {
        lightColorScheme(
            primary = primaryLight,
            onPrimary = Color.White,
            primaryContainer = containerLight,
            onPrimaryContainer = Color(0xFF0E1B20),
            secondary = primaryLight.copy(alpha = 0.82f),
            secondaryContainer = containerLight.copy(alpha = 0.72f),
            onSecondaryContainer = Color(0xFF121C24),
            background = Color(0xFFF9F9FC),
            surface = Color(0xFFF9F9FC),
            surfaceContainerLow = Color(0xFFF3F3F8),
            surfaceContainer = Color(0xFFEDEDF3),
            surfaceContainerHigh = Color(0xFFE6E7EE),
            surfaceContainerHighest = Color(0xFFDFE0E8),
        )
    }

fun AccentPalette.swatchColor(): Color = when (this) {
    AccentPalette.DYNAMIC -> Color(0xFF64748B)
    AccentPalette.TEAL -> Color(0xFF0F766E)
    AccentPalette.COBALT -> Color(0xFF2563EB)
    AccentPalette.CORAL -> Color(0xFFE11D48)
    AccentPalette.VIOLET -> Color(0xFF7C3AED)
    AccentPalette.AMBER -> Color(0xFFD97706)
    AccentPalette.FOREST -> Color(0xFF15803D)
}

fun FontColorChoice.swatchColor(dark: Boolean, primary: Color): Color = when (this) {
    FontColorChoice.DEFAULT -> if (dark) Color(0xFFE2E2E9) else Color(0xFF1A1C20)
    FontColorChoice.HIGH_CONTRAST -> if (dark) Color.White else Color.Black
    FontColorChoice.SOFT -> if (dark) Color(0xFFB8BEC8) else Color(0xFF475569)
    FontColorChoice.WARM -> if (dark) Color(0xFFF5E6C8) else Color(0xFF4A3520)
    FontColorChoice.COOL -> if (dark) Color(0xFFD4E6FF) else Color(0xFF16324F)
    FontColorChoice.MINT -> if (dark) Color(0xFFC8F7E1) else Color(0xFF0F4C3A)
    FontColorChoice.ACCENT -> primary
}

private fun scaledTypography(choice: FontChoice, scale: FontScaleOption): Typography {
    val family = when (choice) {
        FontChoice.SYSTEM -> FontFamily.Default
        FontChoice.SERIF -> FontFamily.Serif
        FontChoice.MONOSPACE -> FontFamily.Monospace
    }
    val m = scale.multiplier
    val base = Typography()
    fun TextStyle.applyStyle() = copy(
        fontFamily = family,
        fontSize = fontSize * m,
        lineHeight = lineHeight * m,
    )
    return Typography(
        displayLarge = base.displayLarge.applyStyle(),
        displayMedium = base.displayMedium.applyStyle(),
        displaySmall = base.displaySmall.applyStyle(),
        headlineLarge = base.headlineLarge.applyStyle(),
        headlineMedium = base.headlineMedium.applyStyle(),
        headlineSmall = base.headlineSmall.applyStyle(),
        titleLarge = base.titleLarge.applyStyle(),
        titleMedium = base.titleMedium.applyStyle(),
        titleSmall = base.titleSmall.applyStyle(),
        bodyLarge = base.bodyLarge.applyStyle(),
        bodyMedium = base.bodyMedium.applyStyle(),
        bodySmall = base.bodySmall.applyStyle(),
        labelLarge = base.labelLarge.applyStyle(),
        labelMedium = base.labelMedium.applyStyle(),
        labelSmall = base.labelSmall.applyStyle(),
    )
}

@Composable
fun FolioTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledBlack: Boolean = false,
    accentPalette: AccentPalette = AccentPalette.DYNAMIC,
    fontChoice: FontChoice = FontChoice.SYSTEM,
    fontScale: FontScaleOption = FontScaleOption.DEFAULT,
    fontColor: FontColorChoice = FontColorChoice.DEFAULT,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = remember(dark, amoledBlack, accentPalette, fontColor) {
        val base = when (accentPalette) {
            AccentPalette.DYNAMIC -> when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                else -> customScheme(dark, Color(0xFF2B5EA7), Color(0xFFABC7FF), Color(0xFFD7E3FF), Color(0xFF0B458E))
            }
            AccentPalette.TEAL -> customScheme(dark, Color(0xFF0F766E), Color(0xFF5EEAD4), Color(0xFFCCFBF1), Color(0xFF115E59))
            AccentPalette.COBALT -> customScheme(dark, Color(0xFF2563EB), Color(0xFF93C5FD), Color(0xFFDBEAFE), Color(0xFF1E40AF))
            AccentPalette.CORAL -> customScheme(dark, Color(0xFFE11D48), Color(0xFFFDA4AF), Color(0xFFFFE4E6), Color(0xFF9F1239))
            AccentPalette.VIOLET -> customScheme(dark, Color(0xFF7C3AED), Color(0xFFC4B5FD), Color(0xFFEDE9FE), Color(0xFF5B21B6))
            AccentPalette.AMBER -> customScheme(dark, Color(0xFFB45309), Color(0xFFFCD34D), Color(0xFFFEF3C7), Color(0xFF78350F))
            AccentPalette.FOREST -> customScheme(dark, Color(0xFF15803D), Color(0xFF86EFAC), Color(0xFFDCFCE7), Color(0xFF166534))
        }

        val surfaceColors = if (dark && amoledBlack) {
            base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0B0B0B),
                surfaceContainer = Color(0xFF121212),
                surfaceContainerHigh = Color(0xFF1A1A1A),
                surfaceContainerHighest = Color(0xFF222222),
            )
        } else base

        if (fontColor == FontColorChoice.DEFAULT) {
            surfaceColors
        } else {
            val textMain = fontColor.swatchColor(dark, surfaceColors.primary)
            surfaceColors.copy(
                onBackground = textMain,
                onSurface = textMain,
                onSurfaceVariant = textMain.copy(alpha = 0.72f),
            )
        }
    }
    val typography = remember(fontChoice, fontScale) { scaledTypography(fontChoice, fontScale) }

    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        content = content,
    )
}
