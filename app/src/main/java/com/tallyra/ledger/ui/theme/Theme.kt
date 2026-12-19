package com.tallyra.ledger.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tallyra.ledger.domain.model.ThemeMode

data class LedgerColors(
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val positive: Color,
    val warning: Color,
    val cardBorder: Color,
    val subtleSurface: Color
)

val LocalLedgerColors = staticCompositionLocalOf {
    LedgerColors(
        income = Color(0xFF4A90E2),
        expense = Color(0xFFFF6B5B),
        transfer = Color(0xFF94A3B8),
        positive = Color(0xFF34D399),
        warning = Color(0xFFFBBF24),
        cardBorder = Color(0x14FFFFFF),
        subtleSurface = Color(0xFF222630)
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF6B5B),
    onPrimary = Color(0xFF1A0705),
    primaryContainer = Color(0xFF3B1D19),
    onPrimaryContainer = Color(0xFFFFDAD4),
    secondary = Color(0xFF4A90E2),
    onSecondary = Color.White,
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

private val AmoledColorScheme = DarkColorScheme.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0B0D10),
    surfaceContainer = Color(0xFF101216),
    surfaceContainerHigh = Color(0xFF1A1E26),
    surfaceVariant = Color(0xFF101216)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFFE85545),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5E0),
    onPrimaryContainer = Color(0xFF410E08),
    secondary = Color(0xFF2563EB),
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
    content: @Composable () -> Unit
) {
    val isLight = themeMode == ThemeMode.LIGHT
    val colorScheme = when (themeMode) {
        ThemeMode.DARK -> DarkColorScheme
        ThemeMode.AMOLED -> AmoledColorScheme
        ThemeMode.LIGHT -> LightColorScheme
    }
    val ledgerColors = if (isLight) {
        LedgerColors(
            income = Color(0xFF2563EB),
            expense = Color(0xFFE11D48),
            transfer = Color(0xFF64748B),
            positive = Color(0xFF059669),
            warning = Color(0xFFD97706),
            cardBorder = Color(0x140F172A),
            subtleSurface = Color(0xFFEEF1F6)
        )
    } else {
        LedgerColors(
            income = Color(0xFF4A90E2),
            expense = Color(0xFFFF6B5B),
            transfer = Color(0xFF94A3B8),
            positive = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            cardBorder = Color(0x14FFFFFF),
            subtleSurface = Color(0xFF222630)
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
