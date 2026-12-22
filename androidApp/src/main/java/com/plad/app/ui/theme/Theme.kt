package com.plad.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.plad.app.R
import com.plad.shared.settings.AppearanceSettings
import com.plad.shared.settings.SettingsStore

/** Verde do botão "Enviar no WhatsApp": texto escuro sobre ele dá contraste maior que 10:1. */
val WhatsAppGreen = Color(0xFF25D366)
val OnWhatsAppGreen = Color(0xFF04210F)

/**
 * As superfícies cheias de cor (cartão principal, tela de gravação, topo do relatório, barra de gravar), que o Material não tem.
 * [action] é a cor viva reservada para gravar, parar e marcar.
 */
@Immutable
data class Brand(
    val surface: Color, val deep: Color, val on: Color, val onSoft: Color, val wave: Color,
    val action: Color, val onAction: Color,
)

private class Palette(
    val brand: Color, val deep: Color, val soft: Color, val wave: Color, val action: Color, val onAction: Color,
    val container: Color, val track: Color, val ink: Color, val muted: Color,          // claro
    val night: Color, val nightCard: Color, val nightHigh: Color,                       // escuro
)

private val palettes = mapOf(
    "teal" to Palette(
        Color(0xFF0B5F58), Color(0xFF07423D), Color(0xFFC9E9E4), Color(0xFF7FD0C5), Color(0xFFFF806E), Color(0xFF2A0803),
        Color(0xFFDFF3EF), Color(0xFFD5E2DF), Color(0xFF0C2321), Color(0xFF4D625F),
        Color(0xFF0B1514), Color(0xFF142220), Color(0xFF1E302D),
    ),
    "blue" to Palette(
        Color(0xFF233F9A), Color(0xFF162A6E), Color(0xFFD5DEFF), Color(0xFF9DB4FF), Color(0xFFFFB52E), Color(0xFF2B1A00),
        Color(0xFFE5EBFF), Color(0xFFD8DEEF), Color(0xFF10183A), Color(0xFF535C7A),
        Color(0xFF0D111F), Color(0xFF171D30), Color(0xFF232B43),
    ),
    "green" to Palette(
        Color(0xFF365A1C), Color(0xFF243F10), Color(0xFFDCEBCB), Color(0xFFACCF87), Color(0xFFFF9447), Color(0xFF2B1000),
        Color(0xFFE9F3DD), Color(0xFFDCE4D2), Color(0xFF172310), Color(0xFF566249),
        Color(0xFF10150C), Color(0xFF1B2215), Color(0xFF283120),
    ),
    "purple" to Palette(
        Color(0xFF622A5C), Color(0xFF441A40), Color(0xFFF1D8ED), Color(0xFFDFA6D6), Color(0xFFCDEB55), Color(0xFF1E2600),
        Color(0xFFF8E7F5), Color(0xFFEADBE7), Color(0xFF2A1127), Color(0xFF6B5567),
        Color(0xFF170E16), Color(0xFF251924), Color(0xFF352534),
    ),
)

private fun palette(key: String) = palettes[key] ?: palettes.getValue("teal")

fun pladBrand(accent: String, dark: Boolean): Brand = palette(accent).let { p ->
    // no escuro a superfície desce um tom, para não ofuscar à noite
    Brand(if (dark) p.deep else p.brand, if (dark) p.night else p.deep, Color.White, p.soft, p.wave, p.action, p.onAction)
}

fun pladColors(accent: String, dark: Boolean): ColorScheme {
    val p = palette(accent)
    return if (dark) darkColorScheme(
        primary = p.wave, onPrimary = p.night, primaryContainer = p.nightHigh, onPrimaryContainer = Color(0xFFF1F4F3),
        secondary = p.wave, onSecondary = p.night, secondaryContainer = p.nightHigh, onSecondaryContainer = Color(0xFFF1F4F3),
        tertiary = p.action, onTertiary = p.onAction,
        background = p.night, onBackground = Color(0xFFF1F4F3), surface = p.night, onSurface = Color(0xFFF1F4F3),
        surfaceVariant = p.nightHigh, onSurfaceVariant = Color(0xFFBFC7C5), outlineVariant = p.nightHigh,
        surfaceContainerLowest = p.night, surfaceContainerLow = p.nightCard, surfaceContainer = p.nightCard,
        surfaceContainerHigh = p.nightCard, surfaceContainerHighest = p.nightHigh,
    ) else lightColorScheme(
        primary = p.brand, onPrimary = Color.White, primaryContainer = p.container, onPrimaryContainer = p.ink,
        secondary = p.brand, onSecondary = Color.White, secondaryContainer = p.container, onSecondaryContainer = p.ink,
        tertiary = p.action, onTertiary = p.onAction,
        background = Color.White, onBackground = p.ink, surface = Color.White, onSurface = p.ink,
        surfaceVariant = p.container, onSurfaceVariant = p.muted, outlineVariant = p.track,
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = lerpToWhite(p.container),
        surfaceContainerHigh = lerpToWhite(p.container), surfaceContainerHighest = p.track,
    )
}

private fun lerpToWhite(c: Color) = androidx.compose.ui.graphics.lerp(c, Color.White, 0.45f)

val LocalBrand = staticCompositionLocalOf { pladBrand("teal", false) }

@OptIn(ExperimentalTextApi::class)
private val figtree = FontFamily(listOf(400, 500, 600, 700, 800).map { w ->
    Font(R.font.figtree, FontWeight(w), variationSettings = FontVariation.Settings(FontWeight(w), FontStyle.Normal))
})

private val type = Typography().run {
    fun TextStyle.fig(w: Int? = null, tight: Boolean = false) =
        copy(fontFamily = figtree, fontWeight = w?.let(::FontWeight) ?: fontWeight, letterSpacing = if (tight) (-0.01).em else 0.em)
    Typography(
        displayLarge.fig(700, true), displayMedium.fig(700, true), displaySmall.fig(700, true),
        headlineLarge.fig(800, true), headlineMedium.fig(800, true), headlineSmall.fig(800, true),
        titleLarge.fig(800, true), titleMedium.fig(700), titleSmall.fig(600),
        bodyLarge.fig(), bodyMedium.fig(), bodySmall.fig(),
        labelLarge.fig(700), labelMedium.fig(600), labelSmall.fig(600),
    )
}

private val shapes = Shapes(RoundedCornerShape(16.dp), RoundedCornerShape(16.dp), RoundedCornerShape(24.dp), RoundedCornerShape(24.dp), RoundedCornerShape(28.dp))

/** Tema, tamanho do texto e paleta vêm dos ajustes (grupo "Aparência"); o tema "Automático" segue o sistema. */
@Composable
fun PladTheme(settings: SettingsStore, content: @Composable () -> Unit) {
    val theme by settings.flow(AppearanceSettings.theme).collectAsState(settings.get(AppearanceSettings.theme))
    val scale by settings.flow(AppearanceSettings.textScale).collectAsState(settings.get(AppearanceSettings.textScale))
    val accent by settings.flow(AppearanceSettings.accent).collectAsState(settings.get(AppearanceSettings.accent))
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val d = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(d.density, d.fontScale * scale / 100f),
        LocalBrand provides pladBrand(accent, dark),
    ) {
        MaterialTheme(colorScheme = pladColors(accent, dark), shapes = shapes, typography = type, content = content)
    }
}
