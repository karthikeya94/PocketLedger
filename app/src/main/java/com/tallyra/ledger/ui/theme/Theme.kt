package com.tallyra.ledger.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tallyra.ledger.domain.model.AppColorPalette
import com.tallyra.ledger.domain.model.ThemeMode

data class LedgerColors(
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val positive: Color,
    val warning: Color,
    val cardBorder: Color,
    val subtleSurface: Color,
    val chartPalette: List<Color>
)

private val EmeraldChartPalette = listOf(
    Color(0xFF10B981), // Emerald
    Color(0xFFF97316), // Orange
    Color(0xFF6366F1), // Indigo
    Color(0xFFF43F5E), // Rose
    Color(0xFFFACC15), // Yellow
    Color(0xFF0EA5E9), // Sky
    Color(0xFFA855F7), // Purple
    Color(0xFF84CC16), // Lime
    Color(0xFFEC4899), // Pink
    Color(0xFF64748B)  // Slate
)

private val OceanChartPalette = listOf(
    Color(0xFF0EA5E9), // Sky
    Color(0xFFF97316), // Orange
    Color(0xFF10B981), // Emerald
    Color(0xFFF43F5E), // Rose
    Color(0xFFFACC15), // Yellow
    Color(0xFF8B5CF6), // Violet
    Color(0xFF84CC16), // Lime
    Color(0xFFEC4899), // Pink
    Color(0xFF14B8A6), // Teal
    Color(0xFF64748B)  // Slate
)

private val VioletChartPalette = listOf(
    Color(0xFF8B5CF6), // Violet
    Color(0xFFF59E0B), // Amber
    Color(0xFF10B981), // Emerald
    Color(0xFFF43F5E), // Rose
    Color(0xFF0EA5E9), // Sky
    Color(0xFF84CC16), // Lime
    Color(0xFFF97316), // Orange
    Color(0xFF14B8A6), // Teal
    Color(0xFFEC4899), // Pink
    Color(0xFF64748B)  // Slate
)

private val SlateChartPalette = listOf(
    Color(0xFF2DD4BF), // Teal
    Color(0xFFF97316), // Orange
    Color(0xFF6366F1), // Indigo
    Color(0xFFF43F5E), // Rose
    Color(0xFFFACC15), // Yellow
    Color(0xFFA855F7), // Purple
    Color(0xFF84CC16), // Lime
    Color(0xFF0EA5E9), // Sky
    Color(0xFFEC4899), // Pink
    Color(0xFF94A3B8)  // Slate
)

private val AmberChartPalette = listOf(
    Color(0xFFF59E0B), // Amber
    Color(0xFF2563EB), // Blue
    Color(0xFF10B981), // Emerald
    Color(0xFFE11D48), // Rose
    Color(0xFF8B5CF6), // Violet
    Color(0xFF06B6D4), // Cyan
    Color(0xFF84CC16), // Lime
    Color(0xFFEC4899), // Pink
    Color(0xFFF97316), // Orange
    Color(0xFF64748B)  // Slate
)

private val SunsetChartPalette = listOf(
    Color(0xFFFF6B5B), // Coral
    Color(0xFF0EA5E9), // Sky
    Color(0xFF8B5CF6), // Violet
    Color(0xFF10B981), // Emerald
    Color(0xFFFACC15), // Yellow
    Color(0xFFEC4899), // Pink
    Color(0xFF14B8A6), // Teal
    Color(0xFFF97316), // Orange
    Color(0xFF84CC16), // Lime
    Color(0xFF64748B)  // Slate
)

fun chartPaletteFor(palette: AppColorPalette): List<Color> = when (palette) {
    AppColorPalette.EMERALD -> EmeraldChartPalette
    AppColorPalette.OCEAN -> OceanChartPalette
    AppColorPalette.VIOLET -> VioletChartPalette
    AppColorPalette.SLATE -> SlateChartPalette
    AppColorPalette.AMBER -> AmberChartPalette
    AppColorPalette.SUNSET -> SunsetChartPalette
}

val LocalLedgerColors = staticCompositionLocalOf {
    LedgerColors(
        income = Color(0xFF4A90E2),
        expense = Color(0xFFFF6B5B),
        transfer = Color(0xFF94A3B8),
        positive = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        cardBorder = Color(0x14FFFFFF),
        subtleSurface = Color(0xFF222630),
        chartPalette = EmeraldChartPalette
    )
}

private data class PaletteAccents(
    val primaryDark: Color,
    val onPrimaryDark: Color,
    val primaryContainerDark: Color,
    val onPrimaryContainerDark: Color,
    val secondaryDark: Color,
    val primaryLight: Color,
    val primaryContainerLight: Color,
    val onPrimaryContainerLight: Color,
    val secondaryLight: Color
)

private fun accentsFor(palette: AppColorPalette): PaletteAccents = when (palette) {
    AppColorPalette.EMERALD -> PaletteAccents(
        primaryDark = Color(0xFF10B981),
        onPrimaryDark = Color(0xFF04261B),
        primaryContainerDark = Color(0xFF0C382B),
        onPrimaryContainerDark = Color(0xFFA7F3D0),
        secondaryDark = Color(0xFF38BDF8),
        primaryLight = Color(0xFF059669),
        primaryContainerLight = Color(0xFFD1FAE5),
        onPrimaryContainerLight = Color(0xFF064E3B),
        secondaryLight = Color(0xFF0284C7)
    )
    AppColorPalette.OCEAN -> PaletteAccents(
        primaryDark = Color(0xFF38BDF8),
        onPrimaryDark = Color(0xFF062538),
        primaryContainerDark = Color(0xFF0E334D),
        onPrimaryContainerDark = Color(0xFFBAE6FD),
        secondaryDark = Color(0xFF818CF8),
        primaryLight = Color(0xFF0284C7),
        primaryContainerLight = Color(0xFFE0F2FE),
        onPrimaryContainerLight = Color(0xFF0C4A6E),
        secondaryLight = Color(0xFF4F46E5)
    )
    AppColorPalette.VIOLET -> PaletteAccents(
        primaryDark = Color(0xFFA78BFA),
        onPrimaryDark = Color(0xFF1E1042),
        primaryContainerDark = Color(0xFF2E1E59),
        onPrimaryContainerDark = Color(0xFFDDD6FE),
        secondaryDark = Color(0xFF38BDF8),
        primaryLight = Color(0xFF7C3AED),
        primaryContainerLight = Color(0xFFEDE9FE),
        onPrimaryContainerLight = Color(0xFF4C1D95),
        secondaryLight = Color(0xFF0284C7)
    )
    AppColorPalette.SLATE -> PaletteAccents(
        primaryDark = Color(0xFF2DD4BF),
        onPrimaryDark = Color(0xFF052925),
        primaryContainerDark = Color(0xFF143835),
        onPrimaryContainerDark = Color(0xFF99F6E4),
        secondaryDark = Color(0xFF94A3B8),
        primaryLight = Color(0xFF0F766E),
        primaryContainerLight = Color(0xFFCCFBF1),
        onPrimaryContainerLight = Color(0xFF134E4A),
        secondaryLight = Color(0xFF475569)
    )
    AppColorPalette.AMBER -> PaletteAccents(
        primaryDark = Color(0xFFF59E0B),
        onPrimaryDark = Color(0xFF2B1A00),
        primaryContainerDark = Color(0xFF3D2807),
        onPrimaryContainerDark = Color(0xFFFDE68A),
        secondaryDark = Color(0xFF10B981),
        primaryLight = Color(0xFFD97706),
        primaryContainerLight = Color(0xFFFEF3C7),
        onPrimaryContainerLight = Color(0xFF78350F),
        secondaryLight = Color(0xFF059669)
    )
    AppColorPalette.SUNSET -> PaletteAccents(
        primaryDark = Color(0xFFFF6B5B),
        onPrimaryDark = Color(0xFF1A0705),
        primaryContainerDark = Color(0xFF3B1D19),
        onPrimaryContainerDark = Color(0xFFFFDAD4),
        secondaryDark = Color(0xFF4A90E2),
        primaryLight = Color(0xFFE85545),
        primaryContainerLight = Color(0xFFFFE5E0),
        onPrimaryContainerLight = Color(0xFF410E08),
        secondaryLight = Color(0xFF2563EB)
    )
}

private val TallyraTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun TallyraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    colorPalette: AppColorPalette = AppColorPalette.EMERALD,
    content: @Composable () -> Unit
) {
    val isLight = themeMode == ThemeMode.LIGHT
    val accents = accentsFor(colorPalette)
    val chartPalette = chartPaletteFor(colorPalette)

    val darkBase = darkColorScheme(
        primary = accents.primaryDark,
        onPrimary = accents.onPrimaryDark,
        primaryContainer = accents.primaryContainerDark,
        onPrimaryContainer = accents.onPrimaryContainerDark,
        secondary = accents.secondaryDark,
        onSecondary = Color(0xFF0A1420),
        secondaryContainer = Color(0xFF182940),
        onSecondaryContainer = Color(0xFFD6E6FF),
        tertiary = Color(0xFF34D399),
        background = Color(0xFF0F1115),
        onBackground = Color(0xFFF1F5F9),
        surface = Color(0xFF0F1115),
        onSurface = Color(0xFFF1F5F9),
        surfaceVariant = Color(0xFF181B22),
        onSurfaceVariant = Color(0xFF94A3B8),
        surfaceContainerLow = Color(0xFF14171D),
        surfaceContainer = Color(0xFF181B22),
        surfaceContainerHigh = Color(0xFF222630),
        surfaceContainerHighest = Color(0xFF2B303C),
        outline = Color(0xFF333947),
        outlineVariant = Color(0x1AFFFFFF),
        error = Color(0xFFFF6B5B)
    )

    val colorScheme = when (themeMode) {
        ThemeMode.DARK -> darkBase
        ThemeMode.AMOLED -> darkBase.copy(
            background = Color(0xFF000000),
            surface = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0B0D10),
            surfaceContainer = Color(0xFF101216),
            surfaceContainerHigh = Color(0xFF1A1E26),
            surfaceVariant = Color(0xFF101216)
        )
        ThemeMode.LIGHT -> lightColorScheme(
            primary = accents.primaryLight,
            onPrimary = Color.White,
            primaryContainer = accents.primaryContainerLight,
            onPrimaryContainer = accents.onPrimaryContainerLight,
            secondary = accents.secondaryLight,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFDBEAFE),
            onSecondaryContainer = Color(0xFF1E3A8A),
            tertiary = Color(0xFF059669),
            background = Color(0xFFF6F7FA),
            onBackground = Color(0xFF0F172A),
            surface = Color(0xFFF6F7FA),
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFFFFFFF),
            onSurfaceVariant = Color(0xFF64748B),
            surfaceContainerLow = Color(0xFFFFFFFF),
            surfaceContainer = Color(0xFFFFFFFF),
            surfaceContainerHigh = Color(0xFFEEF1F6),
            surfaceContainerHighest = Color(0xFFE2E8F0),
            outline = Color(0xFFCBD5E1),
            outlineVariant = Color(0x140F172A),
            error = Color(0xFFDC2626)
        )
    }

    val ledgerColors = if (isLight) {
        LedgerColors(
            income = Color(0xFF2563EB),
            expense = Color(0xFFE11D48),
            transfer = Color(0xFF64748B),
            positive = Color(0xFF059669),
            warning = Color(0xFFD97706),
            cardBorder = Color(0x140F172A),
            subtleSurface = Color(0xFFEEF1F6),
            chartPalette = chartPalette
        )
    } else {
        LedgerColors(
            income = Color(0xFF4A90E2),
            expense = Color(0xFFFF6B5B),
            transfer = Color(0xFF94A3B8),
            positive = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            cardBorder = Color(0x14FFFFFF),
            subtleSurface = Color(0xFF222630),
            chartPalette = chartPalette
        )
    }

    CompositionLocalProvider(LocalLedgerColors provides ledgerColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TallyraTypography,
            content = content
        )
    }
}
