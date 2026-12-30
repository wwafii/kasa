package dev.wafiul.kasa.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object KasaPalette {
    val Expense = Color(0xFFC53B3B)
    val Income = Color(0xFF1B7F52)
    val Transfer = Color(0xFF2E63A8)
    val Pending = Color(0xFFB7791F)
    val HairlineLight = Color(0xFFE6E6E6)
    val HairlineDark = Color(0xFF333333)
    val MutedLight = Color(0xFF6B7280)
    val MutedDark = Color(0xFFA0A6B0)
}

private val LightScheme = lightColorScheme(
    primary = KasaPalette.Transfer,
    onPrimary = Color.White,
    secondary = KasaPalette.Pending,
    background = Color(0xFFFAFAFA),
    surface = Color.White,
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFF3F4F6),
    outlineVariant = KasaPalette.HairlineLight,
    error = KasaPalette.Expense
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF7EB0F5),
    onPrimary = Color(0xFF0B1626),
    secondary = KasaPalette.Pending,
    background = Color(0xFF0F1115),
    surface = Color(0xFF171A20),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF21252E),
    outlineVariant = KasaPalette.HairlineDark,
    error = Color(0xFFF07C7C)
)

@Composable
fun KasaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = content
    )
}

@Composable
fun hairlineColor(): Color = MaterialTheme.colorScheme.outlineVariant

@Composable
fun mutedColor(): Color = if (isSystemInDarkTheme()) KasaPalette.MutedDark else KasaPalette.MutedLight
