package com.trialfetch.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * "Ledger berani" — kertas krem, tinta tegas, tepi keras, bayangan offset,
 * CTA merah, dan pastel sebagai kode makna. Lihat DESIGN.md.
 *
 * Semua warna didefinisikan sekali di sini; layar memakai token lewat
 * MaterialTheme.colorScheme / LocalExtraColors.
 */
private object Ledger {
    val LightBackground = Color(0xFFF3EFE9)
    val LightSurface = Color(0xFFFBF9F5)
    val LightContainer = Color(0xFFE4DFD6)
    val LightInk = Color(0xFF2E2B28)
    val LightInkSoft = Color(0xFF5E5953)
    val LightOutline = Color(0xFFBFB8AC)
    val LightCta = Color(0xFFB85A5A)
    val LightError = Color(0xFFB03636)

    val DarkBackground = Color(0xFF1F1C1B)
    val DarkSurface = Color(0xFF2A2725)
    val DarkContainer = Color(0xFF3C3835)
    val DarkInk = Color(0xFFEDE7DC)
    val DarkInkSoft = Color(0xFFBDB6AB)
    val DarkOutline = Color(0xFF5A544E)
    val DarkCta = Color(0xFFB85A5A)
    val DarkError = Color(0xFFE86A6A)
    val DarkShadow = Color(0xFF0F0D0C)
}

/** Token tambahan untuk layar lama + komponen bersama. */
data class ExtraColors(
    val card: Color,
    val cardLight: Color,
    val ink: Color,
    val titleColor: Color,
    val inkSoft: Color,
    val outline: Color,
    val shadow: Color,
    val yellow: Color,
    val yellowDeep: Color,
    val pink: Color,
    val pinkDeep: Color,
    val blue: Color,
    val green: Color,
    val purple: Color,
    val red: Color,
    val titleShadow: Color,
    val bgDot: Color,
    val onAccent: Color
)

val LocalExtraColors = staticCompositionLocalOf {
    ExtraColors(
        card = Ledger.LightContainer,
        cardLight = Ledger.LightSurface,
        ink = Ledger.LightInk,
        titleColor = Ledger.LightInk,
        inkSoft = Ledger.LightInkSoft,
        outline = Ledger.LightOutline,
        shadow = Ledger.LightInk,
        yellow = Color(0xFFFFEEA8),
        yellowDeep = Color(0xFFF0D97E),
        pink = Color(0xFFF6C9DB),
        pinkDeep = Color(0xFFE8A9C6),
        blue = Color(0xFFC3E4F5),
        green = Color(0xFFBDE5C8),
        purple = Color(0xFFDBCBF0),
        red = Ledger.LightCta,
        titleShadow = Color(0xFFF6C9DB),
        bgDot = Color(0x12FFFFFF),
        onAccent = Ledger.LightInk
    )
}

private val LightColors = lightColorScheme(
    primary = Ledger.LightInk,
    onPrimary = Ledger.LightSurface,
    primaryContainer = Color(0xFFF6C9DB),
    onPrimaryContainer = Ledger.LightInk,
    secondary = Ledger.LightInkSoft,
    onSecondary = Ledger.LightSurface,
    secondaryContainer = Ledger.LightContainer,
    onSecondaryContainer = Ledger.LightInk,
    tertiary = Ledger.LightInkSoft,
    onTertiary = Ledger.LightSurface,
    tertiaryContainer = Ledger.LightContainer,
    onTertiaryContainer = Ledger.LightInk,
    background = Ledger.LightBackground,
    onBackground = Ledger.LightInk,
    surface = Ledger.LightSurface,
    onSurface = Ledger.LightInk,
    surfaceVariant = Ledger.LightContainer,
    onSurfaceVariant = Ledger.LightInkSoft,
    outline = Ledger.LightOutline,
    outlineVariant = Ledger.LightOutline,
    error = Ledger.LightError,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Ledger.DarkInk,
    onPrimary = Ledger.DarkBackground,
    primaryContainer = Color(0xFFE9A8C4),
    onPrimaryContainer = Ledger.DarkBackground,
    secondary = Ledger.DarkInkSoft,
    onSecondary = Ledger.DarkBackground,
    secondaryContainer = Ledger.DarkContainer,
    onSecondaryContainer = Ledger.DarkInk,
    tertiary = Ledger.DarkInkSoft,
    onTertiary = Ledger.DarkBackground,
    tertiaryContainer = Ledger.DarkContainer,
    onTertiaryContainer = Ledger.DarkInk,
    background = Ledger.DarkBackground,
    onBackground = Ledger.DarkInk,
    surface = Ledger.DarkSurface,
    onSurface = Ledger.DarkInk,
    surfaceVariant = Ledger.DarkContainer,
    onSurfaceVariant = Ledger.DarkInkSoft,
    outline = Ledger.DarkOutline,
    outlineVariant = Ledger.DarkOutline,
    error = Ledger.DarkError,
    onError = Ledger.DarkBackground
)

@Composable
fun TrialFetchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val extra = if (darkTheme) {
        ExtraColors(
            card = Ledger.DarkContainer,
            cardLight = Ledger.DarkSurface,
            ink = Ledger.DarkInk,
            titleColor = Color(0xFFE9A8C4),
            inkSoft = Ledger.DarkInkSoft,
            outline = Ledger.DarkOutline,
            shadow = Ledger.DarkShadow,
            yellow = Color(0xFFE8D38A),
            yellowDeep = Color(0xFFC9AF5C),
            pink = Color(0xFFE9A8C4),
            pinkDeep = Color(0xFFC77FA2),
            blue = Color(0xFF8FC8E4),
            green = Color(0xFF6FA87F),
            purple = Color(0xFFA88FC9),
            red = Ledger.DarkCta,
            titleShadow = Color(0xFF6E2F49),
            bgDot = Color(0x12FFFFFF),
            onAccent = Ledger.DarkBackground
        )
    } else {
        ExtraColors(
            card = Ledger.LightContainer,
            cardLight = Ledger.LightSurface,
            ink = Ledger.LightInk,
            titleColor = Ledger.LightInk,
            inkSoft = Ledger.LightInkSoft,
            outline = Ledger.LightOutline,
            shadow = Ledger.LightInk,
            yellow = Color(0xFFFFEEA8),
            yellowDeep = Color(0xFFF0D97E),
            pink = Color(0xFFF6C9DB),
            pinkDeep = Color(0xFFE8A9C6),
            blue = Color(0xFFC3E4F5),
            green = Color(0xFFBDE5C8),
            purple = Color(0xFFDBCBF0),
            red = Ledger.LightCta,
            titleShadow = Color(0xFFF6C9DB),
            bgDot = Color(0x12FFFFFF),
            onAccent = Ledger.LightInk
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(
            colorScheme = colors,
            typography = Typography(),
            content = content
        )
    }
}
