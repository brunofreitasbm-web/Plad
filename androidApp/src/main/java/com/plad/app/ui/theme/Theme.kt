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
    val light: Brand, val dark: Brand,
    val primary: Color, val primaryDark: Color,
    val step: Color,                                             // etapa em andamento no claro: a cor viva clara sumiria no branco
    val container: Color, val track: Color, val ink: Color, val muted: Color,
    val night: Color, val nightCard: Color, val nightHigh: Color,
)

// As chaves vêm das paletas anteriores e ficam: são o valor já salvo nos aparelhos.
private val palettes = mapOf(
    "blue" to Palette(   // Névoa
        Brand(Color(0xFF44566A), Color(0xFF303F50), Color(0xFFFFFFFF), Color(0xFFD6DEE7), Color(0xFFA6B8CB), Color(0xFFE2CDB0), Color(0xFF2B2010)),
        Brand(Color(0xFF303F50), Color(0xFF10151B), Color(0xFFFFFFFF), Color(0xFFD6DEE7), Color(0xFFA6B8CB), Color(0xFFE2CDB0), Color(0xFF2B2010)),
        primary = Color(0xFF44566A), primaryDark = Color(0xFFA6B8CB), step = Color(0xFFA67C42),
        container = Color(0xFFEAEFF4), track = Color(0xFFD8DFE6), ink = Color(0xFF1A2430), muted = Color(0xFF556271),
        night = Color(0xFF10151B), nightCard = Color(0xFF1A2129), nightHigh = Color(0xFF27303A),
    ),
    "teal" to Palette(   // Papel
        Brand(Color(0xFFE9EEEC), Color(0xFFD8E0DD), Color(0xFF1C2624), Color(0xFF4F5D59), Color(0xFF6B8781), Color(0xFF2F6660), Color(0xFFFFFFFF)),
        Brand(Color(0xFF283030), Color(0xFF111514), Color(0xFFF1F4F3), Color(0xFFC3CCC9), Color(0xFF8FA8A2), Color(0xFFA9CFC8), Color(0xFF0E211E)),
        primary = Color(0xFF2F6660), primaryDark = Color(0xFFA9CFC8), step = Color(0xFF6B8781),
        container = Color(0xFFF0F4F2), track = Color(0xFFDDE4E1), ink = Color(0xFF1C2624), muted = Color(0xFF56625F),
        night = Color(0xFF111514), nightCard = Color(0xFF1B201F), nightHigh = Color(0xFF283030),
    ),
    "green" to Palette(   // Sálvia
        Brand(Color(0xFF4A5F54), Color(0xFF35463D), Color(0xFFFFFFFF), Color(0xFFD6E0D9), Color(0xFFA9C0B1), Color(0xFFE6D3A8), Color(0xFF2A220C)),
        Brand(Color(0xFF35463D), Color(0xFF111613), Color(0xFFFFFFFF), Color(0xFFD6E0D9), Color(0xFFA9C0B1), Color(0xFFE6D3A8), Color(0xFF2A220C)),
        primary = Color(0xFF4A5F54), primaryDark = Color(0xFFA9C0B1), step = Color(0xFF94803A),
        container = Color(0xFFEBF1ED), track = Color(0xFFD9E1DC), ink = Color(0xFF1A2620), muted = Color(0xFF566359),
        night = Color(0xFF111613), nightCard = Color(0xFF1B221E), nightHigh = Color(0xFF28312C),
    ),
    "purple" to Palette(   // Grafite
        Brand(Color(0xFF3B4247), Color(0xFF2A3034), Color(0xFFFFFFFF), Color(0xFFD5DADD), Color(0xFFA3ADB3), Color(0xFFDDE2E5), Color(0xFF1B2023)),
        Brand(Color(0xFF2A3034), Color(0xFF111315), Color(0xFFFFFFFF), Color(0xFFD5DADD), Color(0xFFA3ADB3), Color(0xFFDDE2E5), Color(0xFF1B2023)),
        primary = Color(0xFF3B4247), primaryDark = Color(0xFFA3ADB3), step = Color(0xFF828B92),
        container = Color(0xFFEDF0F1), track = Color(0xFFDCE0E2), ink = Color(0xFF1B2023), muted = Color(0xFF575F64),
        night = Color(0xFF111315), nightCard = Color(0xFF1B1E20), nightHigh = Color(0xFF282C2F),
    ),
)

private fun palette(key: String) = palettes[key] ?: palettes.getValue(AppearanceSettings.accent.default)

fun pladBrand(accent: String, dark: Boolean): Brand = palette(accent).let { if (dark) it.dark else it.light }

fun pladColors(accent: String, dark: Boolean): ColorScheme {
    val p = palette(accent)
    return if (dark) darkColorScheme(
        primary = p.primaryDark, onPrimary = p.night, primaryContainer = p.nightHigh, onPrimaryContainer = Color(0xFFF1F4F3),
        secondary = p.primaryDark, onSecondary = p.night, secondaryContainer = p.nightHigh, onSecondaryContainer = Color(0xFFF1F4F3),
        tertiary = p.dark.action, onTertiary = p.dark.onAction,
        background = p.night, onBackground = Color(0xFFF1F4F3), surface = p.night, onSurface = Color(0xFFF1F4F3),
        surfaceVariant = p.nightHigh, onSurfaceVariant = Color(0xFFBFC7C5), outlineVariant = p.nightHigh,
        surfaceContainerLowest = p.night, surfaceContainerLow = p.nightCard, surfaceContainer = p.nightCard,
        surfaceContainerHigh = p.nightCard, surfaceContainerHighest = p.nightHigh,
    ) else lightColorScheme(
        primary = p.primary, onPrimary = Color.White, primaryContainer = p.container, onPrimaryContainer = p.ink,
        secondary = p.primary, onSecondary = Color.White, secondaryContainer = p.container, onSecondaryContainer = p.ink,
        tertiary = p.step, onTertiary = Color.White,
        background = Color.White, onBackground = p.ink, surface = Color.White, onSurface = p.ink,
        surfaceVariant = p.container, onSurfaceVariant = p.muted, outlineVariant = p.track,
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = lerpToWhite(p.container),
        surfaceContainerHigh = lerpToWhite(p.container), surfaceContainerHighest = p.track,
    )
}

private fun lerpToWhite(c: Color) = androidx.compose.ui.graphics.lerp(c, Color.White, 0.45f)

val LocalBrand = staticCompositionLocalOf { pladBrand(AppearanceSettings.accent.default, false) }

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
