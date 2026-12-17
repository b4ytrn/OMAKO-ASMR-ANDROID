package com.omako.asmr.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class OmakoPalette(
    val key: String,
    val displayName: String,
    val bgMain: Color,
    val bgSidebar: Color,
    val bgSurface: Color,
    val bgElevated: Color,
    val bgHover: Color,
    val border: Color,
    val accent: Color,
    val accentDuo: Color,
    val accentDim: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val subtitle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

object OmakoPalettes {
    val midnight = OmakoPalette(
        key = "midnight",
        displayName = "Cyber (Cyan × Coral)",
        bgMain = Color(0xFF050609),
        bgSidebar = Color(0xFF0A0B10),
        bgSurface = Color(0xFF10131C),
        bgElevated = Color(0xFF171B27),
        bgHover = Color(0xFF202636),
        border = Color(0xFF262D40),
        accent = Color(0xFF38BDF8),
        accentDuo = Color(0xFFFB7185),
        accentDim = Color(0xFF164E6B),
        danger = Color(0xFFF43F5E),
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFFFB7185),
        textPrimary = Color(0xFFEEF2F7),
        textSecondary = Color(0xFF9BA6BA),
        textMuted = Color(0xFF616C82)
    )

    val oled = OmakoPalette(
        key = "oled",
        displayName = "Obsidian (Sage × Violet)",
        bgMain = Color(0xFF050508),
        bgSidebar = Color(0xFF090A0F),
        bgSurface = Color(0xFF0F1119),
        bgElevated = Color(0xFF161924),
        bgHover = Color(0xFF1F2433),
        border = Color(0xFF252A3B),
        accent = Color(0xFF9AE66E),
        accentDuo = Color(0xFFA78BFA),
        accentDim = Color(0xFF365314),
        danger = Color(0xFFFB7185),
        success = Color(0xFF4ADE80),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFFA78BFA),
        textPrimary = Color(0xFFF2F5FA),
        textSecondary = Color(0xFF99A2B5),
        textMuted = Color(0xFF5E667A)
    )

    val sakura = OmakoPalette(
        key = "sakura",
        displayName = "Sakura (Rose × Sky)",
        bgMain = Color(0xFF060508),
        bgSidebar = Color(0xFF0B090F),
        bgSurface = Color(0xFF120F19),
        bgElevated = Color(0xFF1A1524),
        bgHover = Color(0xFF241D32),
        border = Color(0xFF2D243D),
        accent = Color(0xFFF472B6),
        accentDuo = Color(0xFF60A5FA),
        accentDim = Color(0xFF701A4B),
        danger = Color(0xFFFB7185),
        success = Color(0xFF4ADE80),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFF60A5FA),
        textPrimary = Color(0xFFF5F1F7),
        textSecondary = Color(0xFFB5A5BD),
        textMuted = Color(0xFF72647A)
    )

    val lavender = OmakoPalette(
        key = "lavender",
        displayName = "Twilight (Violet × Honey)",
        bgMain = Color(0xFF050509),
        bgSidebar = Color(0xFF0A0911),
        bgSurface = Color(0xFF100F1B),
        bgElevated = Color(0xFF181627),
        bgHover = Color(0xFF211E36),
        border = Color(0xFF2A2642),
        accent = Color(0xFFB388FF),
        accentDuo = Color(0xFFFBBF24),
        accentDim = Color(0xFF4C3575),
        danger = Color(0xFFF43F5E),
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFFFBBF24),
        textPrimary = Color(0xFFF3F1FA),
        textSecondary = Color(0xFFA7A2C2),
        textMuted = Color(0xFF6B6685)
    )

    val emerald = OmakoPalette(
        key = "emerald",
        displayName = "Matcha (Mint × Peach)",
        bgMain = Color(0xFF050807),
        bgSidebar = Color(0xFF090F0D),
        bgSurface = Color(0xFF0F1714),
        bgElevated = Color(0xFF16211D),
        bgHover = Color(0xFF1E2D28),
        border = Color(0xFF253831),
        accent = Color(0xFF34D399),
        accentDuo = Color(0xFFFDA4AF),
        accentDim = Color(0xFF065F46),
        danger = Color(0xFFFB7185),
        success = Color(0xFF4ADE80),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFFFDA4AF),
        textPrimary = Color(0xFFEEF5F2),
        textSecondary = Color(0xFF97B0A7),
        textMuted = Color(0xFF5E756D)
    )

    val amber = OmakoPalette(
        key = "amber",
        displayName = "Lounge (Amber × Teal)",
        bgMain = Color(0xFF070605),
        bgSidebar = Color(0xFF0D0B09),
        bgSurface = Color(0xFF14110E),
        bgElevated = Color(0xFF1D1814),
        bgHover = Color(0xFF27201B),
        border = Color(0xFF332A23),
        accent = Color(0xFFF59E0B),
        accentDuo = Color(0xFF2DD4BF),
        accentDim = Color(0xFF78350F),
        danger = Color(0xFFEF4444),
        success = Color(0xFF2DD4BF),
        warning = Color(0xFFF59E0B),
        subtitle = Color(0xFF2DD4BF),
        textPrimary = Color(0xFFF7F3EE),
        textSecondary = Color(0xFFB5A89B),
        textMuted = Color(0xFF75695E)
    )

    val crimson = OmakoPalette(
        key = "crimson",
        displayName = "Crimson (Ruby × Gold)",
        bgMain = Color(0xFF070506),
        bgSidebar = Color(0xFF0D090B),
        bgSurface = Color(0xFF150F12),
        bgElevated = Color(0xFF1E161A),
        bgHover = Color(0xFF2A1E24),
        border = Color(0xFF382730),
        accent = Color(0xFFF43F5E),
        accentDuo = Color(0xFFFBBF24),
        accentDim = Color(0xFF6B1426),
        danger = Color(0xFFFB7185),
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFFFBBF24),
        textPrimary = Color(0xFFF8F1F3),
        textSecondary = Color(0xFFB8A2A9),
        textMuted = Color(0xFF786269)
    )

    val ocean = OmakoPalette(
        key = "ocean",
        displayName = "Abyss (Indigo × Aqua)",
        bgMain = Color(0xFF05060B),
        bgSidebar = Color(0xFF090B14),
        bgSurface = Color(0xFF0F1221),
        bgElevated = Color(0xFF161B30),
        bgHover = Color(0xFF1F2642),
        border = Color(0xFF283152),
        accent = Color(0xFF818CF8),
        accentDuo = Color(0xFF22D3EE),
        accentDim = Color(0xFF2E3270),
        danger = Color(0xFFF43F5E),
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFF22D3EE),
        textPrimary = Color(0xFFEFF2FA),
        textSecondary = Color(0xFF9CA6C7),
        textMuted = Color(0xFF616B8A)
    )

    val nordic = OmakoPalette(
        key = "nordic",
        displayName = "Nordic (Frost × Glacier)",
        bgMain = Color(0xFF06080C),
        bgSidebar = Color(0xFF0A0E14),
        bgSurface = Color(0xFF10161F),
        bgElevated = Color(0xFF17202C),
        bgHover = Color(0xFF202B3B),
        border = Color(0xFF2A374A),
        accent = Color(0xFF60A5FA),
        accentDuo = Color(0xFF5EEAD4),
        accentDim = Color(0xFF1E3A63),
        danger = Color(0xFFFB7185),
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFF5EEAD4),
        textPrimary = Color(0xFFEFF4F9),
        textSecondary = Color(0xFF9BA9BA),
        textMuted = Color(0xFF606E80)
    )

    val sunset = OmakoPalette(
        key = "sunset",
        displayName = "Sunset (Tangerine × Berry)",
        bgMain = Color(0xFF080508),
        bgSidebar = Color(0xFF0F0A0F),
        bgSurface = Color(0xFF171018),
        bgElevated = Color(0xFF211622),
        bgHover = Color(0xFF2D1E2E),
        border = Color(0xFF3B283D),
        accent = Color(0xFFFB923C),
        accentDuo = Color(0xFFE879F9),
        accentDim = Color(0xFF7C2D12),
        danger = Color(0xFFF43F5E),
        success = Color(0xFF4ADE80),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFFE879F9),
        textPrimary = Color(0xFFF8F2F7),
        textSecondary = Color(0xFFB9A4B6),
        textMuted = Color(0xFF7A6577)
    )

    val mono = OmakoPalette(
        key = "mono",
        displayName = "Monochrome (Silver × Ice)",
        bgMain = Color(0xFF060607),
        bgSidebar = Color(0xFF0C0C0E),
        bgSurface = Color(0xFF131316),
        bgElevated = Color(0xFF1C1C21),
        bgHover = Color(0xFF26262D),
        border = Color(0xFF32323B),
        accent = Color(0xFFE2E8F0),
        accentDuo = Color(0xFF94A3B8),
        accentDim = Color(0xFF334155),
        danger = Color(0xFFFB7185),
        success = Color(0xFF4ADE80),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFFCBD5E1),
        textPrimary = Color(0xFFF4F6F8),
        textSecondary = Color(0xFFA1A7B3),
        textMuted = Color(0xFF686E7A)
    )

    val amoled = OmakoPalette(
        key = "amoled",
        displayName = "True AMOLED (Pure Black)",
        bgMain = Color(0xFF000000),
        bgSidebar = Color(0xFF000000),
        bgSurface = Color(0xFF08080A),
        bgElevated = Color(0xFF111116),
        bgHover = Color(0xFF1B1B22),
        border = Color(0xFF23232C),
        accent = Color(0xFF22D3EE),
        accentDuo = Color(0xFFF472B6),
        accentDim = Color(0xFF0E3A47),
        danger = Color(0xFFFB7185),
        success = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        subtitle = Color(0xFFF472B6),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFA1A1AA),
        textMuted = Color(0xFF63636E)
    )

    val all: List<OmakoPalette> = listOf(
        midnight, oled, amoled, sakura, lavender, emerald, amber, crimson, ocean, nordic, sunset, mono
    )

    fun byKey(key: String): OmakoPalette = all.firstOrNull { it.key == key } ?: midnight
}

val LocalOmakoPalette = staticCompositionLocalOf { OmakoPalettes.midnight }

@Composable
fun OmakoTheme(
    paletteKey: String = "midnight",
    content: @Composable () -> Unit
) {
    val palette = OmakoPalettes.byKey(paletteKey)
    val colorScheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.bgMain,
        primaryContainer = palette.accentDim,
        onPrimaryContainer = palette.textPrimary,
        secondary = palette.accentDuo,
        onSecondary = palette.bgMain,
        background = palette.bgMain,
        onBackground = palette.textPrimary,
        surface = palette.bgSurface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.bgElevated,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.border,
        error = palette.danger,
        onError = palette.textPrimary
    )

    CompositionLocalProvider(LocalOmakoPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
