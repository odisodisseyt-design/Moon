package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppThemeMode

data class LunaExtendedColors(
    val isDark: Boolean,
    val topGradientStart: Color,
    val topGradientMid: Color,
    val topGradientEnd: Color,
    val heroGlowRose: Color,
    val brightPeriodPink: Color,
    val navFabPink: Color,
    val onBrightPeriodPink: Color,
    val cycleCardBg: Color,
    val cycleHeadingColor: Color,
    val periodCardBg: Color,
    val fertileCardBg: Color,
    val ovulationAccent: Color,
    val ovulationContainer: Color,
    val onOvulationContainer: Color,
    val navBarBg: Color,
    val activePillBg: Color,
    val argoAccent: Color,
)

private val LightExtendedColors = LunaExtendedColors(
    isDark = false,
    topGradientStart = LavenderMist,
    topGradientMid = RoseMist,
    topGradientEnd = CreamBackground,
    heroGlowRose = HeroGlowRose,
    brightPeriodPink = BrightPeriodPink,
    navFabPink = NavFabPink,
    onBrightPeriodPink = OnBrightPink,
    cycleCardBg = CardCycleBg,
    cycleHeadingColor = CycleIndigoHeading,
    periodCardBg = CardNextPeriodBg,
    fertileCardBg = CardFertileBg,
    ovulationAccent = SageOvulation,
    ovulationContainer = SageSoftContainer,
    onOvulationContainer = OnSageSoftContainer,
    navBarBg = Color(0xFFFFFFFF),
    activePillBg = RoseSoftContainer,
    argoAccent = BrightPeriodPink,
)

private val DarkExtendedColors = LunaExtendedColors(
    isDark = true,
    topGradientStart = Color(0xFF281D2B),
    topGradientMid = Color(0xFF291A22),
    topGradientEnd = DarkPlumBackground,
    heroGlowRose = Color(0xFF472133),
    brightPeriodPink = DarkBrightPeriodPink,
    navFabPink = DarkBrightPeriodPink,
    onBrightPeriodPink = Color.White,
    cycleCardBg = DarkCardCycleBg,
    cycleHeadingColor = DarkInkPrimary,
    periodCardBg = DarkCardPeriodBg,
    fertileCardBg = DarkCardFertileBg,
    ovulationAccent = DarkSageOvulation,
    ovulationContainer = Color(0xFF20362B),
    onOvulationContainer = Color(0xFFC5EBDA),
    navBarBg = Color(0xFF21181D),
    activePillBg = DarkRoseContainer,
    argoAccent = DarkRosePrimary,
)

val LocalLunaColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = RosePrimary,
    onPrimary = Color.White,
    primaryContainer = RoseSoftContainer,
    onPrimaryContainer = OnRoseSoftContainer,
    secondary = SageOvulation,
    onSecondary = Color.White,
    secondaryContainer = SageSoftContainer,
    onSecondaryContainer = OnSageSoftContainer,
    background = CreamBackground,
    onBackground = InkPrimary,
    surface = CreamSurface,
    onSurface = InkPrimary,
    surfaceVariant = SoftBlushSurface,
    onSurfaceVariant = InkSecondary,
    outline = OutlineSoft,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkRosePrimary,
    onPrimary = Color(0xFF3E0F21),
    primaryContainer = DarkRoseContainer,
    onPrimaryContainer = DarkOnRoseContainer,
    secondary = DarkSageOvulation,
    onSecondary = Color(0xFF102A1E),
    secondaryContainer = Color(0xFF20362B),
    onSecondaryContainer = Color(0xFFC5EBDA),
    background = DarkPlumBackground,
    onBackground = DarkInkPrimary,
    surface = DarkPlumSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkPlumVariant,
    onSurfaceVariant = DarkInkSecondary,
    outline = DarkOutlineSoft,
)

private val LunaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun LunaTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (useDark) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalLunaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LunaTypography,
            shapes = LunaShapes,
            content = content,
        )
    }
}
