package com.plad.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.plad.shared.settings.AppearanceSettings
import com.plad.shared.settings.SettingsStore

/** Verde do botão "Enviar no WhatsApp": texto escuro sobre ele dá contraste maior que 10:1. */
val WhatsAppGreen = Color(0xFF25D366)
val OnWhatsAppGreen = Color(0xFF04210F)

private class Accent(val light: Color, val containerLight: Color, val dark: Color, val containerDark: Color)

private val accents = mapOf(
    "teal" to Accent(Color(0xFF0F766E), Color(0xFFCCF1EC), Color(0xFF4FD1C5), Color(0xFF0B4A45)),
    "blue" to Accent(Color(0xFF1D4ED8), Color(0xFFDCE6FF), Color(0xFF9DB8FF), Color(0xFF1B2F78)),
    "green" to Accent(Color(0xFF2E7D32), Color(0xFFD7F0D8), Color(0xFF8BD58F), Color(0xFF1F4D22)),
    "purple" to Accent(Color(0xFF6B46C1), Color(0xFFE9DDFF), Color(0xFFC9B3FF), Color(0xFF3B2870)),
)

private val shapes = Shapes(RoundedCornerShape(16.dp), RoundedCornerShape(16.dp), RoundedCornerShape(16.dp), RoundedCornerShape(16.dp), RoundedCornerShape(16.dp))

fun pladColors(accent: String, dark: Boolean): ColorScheme {
    val a = accents[accent] ?: accents.getValue("teal")
    return if (dark) darkColorScheme(
        primary = a.dark, onPrimary = Color(0xFF00201D), primaryContainer = a.containerDark, onPrimaryContainer = Color(0xFFE6F7F5),
        secondary = a.dark, secondaryContainer = a.containerDark, onSecondaryContainer = Color(0xFFE6F7F5),
        background = Color(0xFF121413), surface = Color(0xFF121413), surfaceVariant = Color(0xFF232625), onSurfaceVariant = Color(0xFFC4C9C7),
        surfaceContainerHighest = Color(0xFF2B2E2D), surfaceContainerHigh = Color(0xFF1D201F), surfaceContainer = Color(0xFF191B1A),
    ) else lightColorScheme(
        primary = a.light, onPrimary = Color.White, primaryContainer = a.containerLight, onPrimaryContainer = Color(0xFF0B2E2B),
        secondary = a.light, secondaryContainer = a.containerLight, onSecondaryContainer = Color(0xFF0B2E2B),
        background = Color(0xFFFAFBFA), surface = Color(0xFFFAFBFA), surfaceVariant = Color(0xFFEEF1F0), onSurfaceVariant = Color(0xFF454B49),
        surfaceContainerHighest = Color(0xFFE3E7E5), surfaceContainerHigh = Color(0xFFEAEEED), surfaceContainer = Color(0xFFF1F4F3),
    )
}

/** Tema, tamanho do texto e cor de destaque vêm dos ajustes (grupo "Aparência"). */
@Composable
fun PladTheme(settings: SettingsStore, content: @Composable () -> Unit) {
    val theme by settings.flow(AppearanceSettings.theme).collectAsState(settings.get(AppearanceSettings.theme))
    val scale by settings.flow(AppearanceSettings.textScale).collectAsState(settings.get(AppearanceSettings.textScale))
    val accent by settings.flow(AppearanceSettings.accent).collectAsState(settings.get(AppearanceSettings.accent))
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * scale / 100f)) {
        MaterialTheme(colorScheme = pladColors(accent, dark), shapes = shapes, content = content)
    }
}
