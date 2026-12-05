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
 * Tema mengikuti Trial Fetch web: kertas krem, tinta gelap, aksen merah
 * CTA, dan chip pastel. Warna didefinisikan sekali di sini; layar memakai
 * token lewat MaterialTheme.colorScheme / LocalExtraColors.
 *
 * InkSoft sedikit disesuaikan dari nilai CSS web supaya teks sekunder
 * tetap memenuhi 4.5:1 di atas surface container (kontras CSS aslinya
 * 4.1:1 terang / 3.8:1 gelap).
 */
private object Web {
    // Primary = tinta web (bukan merah). Merah --cta-red dipakai HANYA
    // untuk tombol aksi utama lewat ExtraColors.red / BrutalButton.
    val LightPrimary = Color(0xFF3A3733)
    val LightOnPrimary = Color(0xFFFBF9F5)
    val LightPrimaryContainer = Color(0xFFF6C9DB)
    val LightOnPrimaryContainer = Color(0xFF3A3733)
    val LightBackground = Color(0xFFF3EFE9)
    val LightSurface = Color(0xFFFBF9F5)
    val LightSurfaceVariant = Color(0xFFE4DFD6)
    val LightOutline = Color(0xFFB3AEA6)
    val LightInk = Color(0xFF3A3733)
    val LightInkSoft = Color(0xFF5E5953)
    val LightError = Color(0xFFB03636)

    val DarkPrimary = Color(0xFFD8D2C8)
    val DarkOnPrimary = Color(0xFF262322)
    val DarkPrimaryContainer = Color(0xFFC77FA2)
    val DarkOnPrimaryContainer = Color(0xFF2A2724)
    val DarkBackground = Color(0xFF262322)
    val DarkSurface = Color(0xFF2F2C2A)
    val DarkSurfaceVariant = Color(0xFF3C3835)
    val DarkOutline = Color(0xFF57524C)
    val DarkInk = Color(0xFFD8D2C8)
    val DarkInkSoft = Color(0xFFA8A198)
    val DarkError = Color(0xFFE86A6A)
    val DarkOnError = Color(0xFF2A2724)
}

/** Kompatibilitas untuk layar lama; semuanya diarahkan ke token tema. */
data class ExtraColors(
    val card: Color,
    val cardLight: Color,
    val titleColor: Color,
    val inkSoft: Color,
    val outline: Color,
    val yellow: Color,
    val yellowDeep: Color,
    val pink: Color,
    val pinkDeep: Color,
    val blue: Color,
    val green: Color,
    val purple: Color,
    val red: Color,
    val shadow: Color,
    val titleShadow: Color,
    val bgDot: Color,
    val onAccent: Color
)

val LocalExtraColors = staticCompositionLocalOf {
    ExtraColors(
        card = Web.LightSurfaceVariant,
        cardLight = Web.LightSurface,
        titleColor = Web.LightInk,
        inkSoft = Web.LightInkSoft,
        outline = Web.LightOutline,
        yellow = Color(0xFFFFEEA8),
        yellowDeep = Color(0xFFF0D97E),
        pink = Web.LightPrimaryContainer,
        pinkDeep = Color(0xFFE8A9C6),
        blue = Color(0xFFC3E4F5),
        green = Color(0xFFBDE5C8),
        purple = Color(0xFFDBCBF0),
        red = Web.LightPrimary,
        shadow = Color.Transparent,
        titleShadow = Web.LightPrimaryContainer,
        bgDot = Color(0x80FFFFFF),
        onAccent = Web.LightInk
    )
}

private val LightColors = lightColorScheme(
    primary = Web.LightPrimary,
    onPrimary = Web.LightOnPrimary,
    primaryContainer = Web.LightPrimaryContainer,
    onPrimaryContainer = Web.LightOnPrimaryContainer,
    secondary = Web.LightInkSoft,
    onSecondary = Web.LightOnPrimary,
    secondaryContainer = Web.LightSurfaceVariant,
    onSecondaryContainer = Web.LightInk,
    tertiary = Web.LightInkSoft,
    onTertiary = Web.LightOnPrimary,
    tertiaryContainer = Web.LightSurfaceVariant,
    onTertiaryContainer = Web.LightInk,
    background = Web.LightBackground,
    onBackground = Web.LightInk,
    surface = Web.LightSurface,
    onSurface = Web.LightInk,
    surfaceVariant = Web.LightSurfaceVariant,
    onSurfaceVariant = Web.LightInkSoft,
    outline = Web.LightOutline,
    outlineVariant = Web.LightOutline,
    error = Web.LightError,
    onError = Web.LightOnPrimary
)

private val DarkColors = darkColorScheme(
    primary = Web.DarkPrimary,
    onPrimary = Web.DarkOnPrimary,
    primaryContainer = Web.DarkPrimaryContainer,
    onPrimaryContainer = Web.DarkOnPrimaryContainer,
    secondary = Web.DarkInkSoft,
    onSecondary = Web.DarkBackground,
    secondaryContainer = Web.DarkSurfaceVariant,
    onSecondaryContainer = Web.DarkInk,
    tertiary = Web.DarkInkSoft,
    onTertiary = Web.DarkBackground,
    tertiaryContainer = Web.DarkSurfaceVariant,
    onTertiaryContainer = Web.DarkInk,
    background = Web.DarkBackground,
    onBackground = Web.DarkInk,
    surface = Web.DarkSurface,
    onSurface = Web.DarkInk,
    surfaceVariant = Web.DarkSurfaceVariant,
    onSurfaceVariant = Web.DarkInkSoft,
    outline = Web.DarkOutline,
    outlineVariant = Web.DarkOutline,
    error = Web.DarkError,
    onError = Web.DarkOnError
)

@Composable
fun TrialFetchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val extra = if (darkTheme) {
        ExtraColors(
            card = Web.DarkSurfaceVariant,
            cardLight = Web.DarkSurface,
            titleColor = Color(0xFFE9A8C4),
            inkSoft = Web.DarkInkSoft,
            outline = Web.DarkOutline,
            yellow = Color(0xFFE8D38A),
            yellowDeep = Color(0xFFC9AF5C),
            pink = Color(0xFFE9A8C4),
            pinkDeep = Web.DarkPrimaryContainer,
            blue = Color(0xFF8FC8E4),
            green = Color(0xFF6FA87F),
            purple = Color(0xFFA88FC9),
            red = Color(0xFFA83232), // --cta-red dark, bukan warna error
            shadow = Color.Transparent,
            titleShadow = Color(0xFF6E2F49),
            bgDot = Color(0x24FFFFFF),
            onAccent = Web.DarkOnPrimaryContainer
        )
    } else {
        ExtraColors(
            card = Web.LightSurfaceVariant,
            cardLight = Web.LightSurface,
            titleColor = Web.LightInk,
            inkSoft = Web.LightInkSoft,
            outline = Web.LightOutline,
            yellow = Color(0xFFFFEEA8),
            yellowDeep = Color(0xFFF0D97E),
            pink = Web.LightPrimaryContainer,
            pinkDeep = Color(0xFFE8A9C6),
            blue = Color(0xFFC3E4F5),
            green = Color(0xFFBDE5C8),
            purple = Color(0xFFDBCBF0),
            red = Web.LightPrimary,
            shadow = Color.Transparent,
            titleShadow = Web.LightPrimaryContainer,
            bgDot = Color(0x80FFFFFF),
            onAccent = Web.LightInk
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
