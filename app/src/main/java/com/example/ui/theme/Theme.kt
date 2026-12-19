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
        warning = UdhaarAmber,
        warningBg = UdhaarAmberBg,
        neutral = NeutralSlate,
        neutralBg = NeutralSlateBg
    )
}

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = TealSecondary,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,
    tertiary = AmberAccent,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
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
    primary = EmeraldPrimaryDark,
    onPrimary = Color(0xFF042619),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldPrimaryDark,
    secondary = Color(0xFF7DD3E8),
    onSecondary = Color(0xFF052730),
    secondaryContainer = Color(0xFF153B45),
    onSecondaryContainer = Color(0xFFD0F0F7),
    tertiary = UdhaarAmberDark,
    onTertiary = Color(0xFF3A2000),
    tertiaryContainer = UdhaarAmberBgDark,
    onTertiaryContainer = UdhaarAmberDark,
    background = CanvasDark,
    onBackground = InkPrimaryDark,
    surface = SurfaceDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = InkSecondaryDark,
    outline = OutlineDark,
    outlineVariant = SurfaceVariantDark,
    error = LossRedDark,
    onError = Color(0xFF3A0000),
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
fun ShopFlowTheme(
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
            warning = UdhaarAmberDark,
            warningBg = UdhaarAmberBgDark,
            neutral = InkSecondaryDark,
            neutralBg = SurfaceVariantDark
        )
    } else {
        FinancialColors(
            profit = ProfitGreen,
            profitBg = ProfitGreenBg,
            loss = LossRed,
            lossBg = LossRedBg,
            warning = UdhaarAmber,
            warningBg = UdhaarAmberBg,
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
