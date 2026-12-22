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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class FinancialColors(
    val profit: Color,
    val profitBg: Color,
    val loss: Color,
    val lossBg: Color,
    val warning: Color,
    val warningBg: Color,
    val neutral: Color,
    val neutralBg: Color
)

val LocalFinancialColors = staticCompositionLocalOf {
    FinancialColors(
        profit = ProfitGreen,
        profitBg = ProfitGreenBg,
        loss = LossRed,
        lossBg = LossRedBg,
        warning = WarningAmber,
        warningBg = WarningAmberBg,
        neutral = NeutralSlate,
        neutralBg = NeutralSlateBg
    )
}

private val LightColors = lightColorScheme(
    primary = PrimaryEmerald,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = DeepForest,
    onSecondary = Color.White,
    secondaryContainer = SlateTealContainer,
    onSecondaryContainer = OnSlateTealContainer,
    tertiary = WarningAmber,
    onTertiary = Color.White,
    tertiaryContainer = WarningAmberBg,
    onTertiaryContainer = Color(0xFF6B4100),
    background = CanvasLight,
    onBackground = InkPrimaryLight,
    surface = SurfaceLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = InkSecondaryLight,
    outline = OutlineLight,
    outlineVariant = SurfaceVariantLight,
    error = LossRed,
    onError = Color.White,
    errorContainer = LossRedBg,
    onErrorContainer = LossRed
)

private val DarkColors = darkColorScheme(
    primary = PrimaryEmeraldDark,
    onPrimary = Color(0xFF04261B),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = PrimaryEmeraldDark,
    secondary = Color(0xFF88D4C0),
    onSecondary = Color(0xFF07231C),
    secondaryContainer = Color(0xFF153630),
    onSecondaryContainer = Color(0xFFD2F0E8),
    tertiary = WarningAmberDark,
    onTertiary = Color(0xFF3A2200),
    tertiaryContainer = WarningAmberBgDark,
    onTertiaryContainer = WarningAmberDark,
    background = CanvasDark,
    onBackground = InkPrimaryDark,
    surface = SurfaceDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = InkSecondaryDark,
    outline = OutlineDark,
    outlineVariant = SurfaceVariantDark,
    error = LossRedDark,
    onError = Color(0xFF3A0005),
    errorContainer = LossRedBgDark,
    onErrorContainer = LossRedDark
)

val ShopFlowShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BizoraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isRtl: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val finColors = if (darkTheme) {
        FinancialColors(
            profit = ProfitGreenDark,
            profitBg = ProfitGreenBgDark,
            loss = LossRedDark,
            lossBg = LossRedBgDark,
            warning = WarningAmberDark,
            warningBg = WarningAmberBgDark,
            neutral = InkSecondaryDark,
            neutralBg = SurfaceVariantDark
        )
    } else {
        FinancialColors(
            profit = ProfitGreen,
            profitBg = ProfitGreenBg,
            loss = LossRed,
            lossBg = LossRedBg,
            warning = WarningAmber,
            warningBg = WarningAmberBg,
            neutral = NeutralSlate,
            neutralBg = NeutralSlateBg
        )
    }
    val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalFinancialColors provides finColors,
        LocalLayoutDirection provides direction
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = ShopFlowShapes,
            content = content
        )
    }
}
