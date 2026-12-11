package id.aminahjaya.cms.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The web CMS palette (cms-aminah-jaya/src/app.css): green canvas, bone tiles, butter accent. */
object Palette {
    val Canvas = Color(0xFF0E4A3A)
    val CanvasDeep = Color(0xFF0A3A2D)
    val CanvasSoft = Color(0xFF205748)
    val OnCanvas = Color(0xFFF5F1E8)
    val OnCanvasMuted = Color(0xFFC2CCC2)
    val Surface = Color(0xFFF5F1E8)
    val Surface2 = Color(0xFFE9E3D5)
    val Inset = Color(0xFFDDD5C3)
    val Ink = Color(0xFF12241E)
    val InkLight = Color(0xFF2D443C)
    val Muted = Color(0xFF4B6057)
    val Border = Color(0xFFDAD8D0)
    val Butter = Color(0xFFF6D75E)
    val Mint = Color(0xFFC6E9D0)
    val GoodDeep = Color(0xFF35906A)
    val BadSoft = Color(0xFFF4C2B1)
    val BadDeep = Color(0xFF8F2C17)
}

private val colors = lightColorScheme(
    primary = Palette.Canvas,
    onPrimary = Palette.OnCanvas,
    primaryContainer = Palette.Mint,
    onPrimaryContainer = Palette.Ink,
    secondary = Palette.Butter,
    onSecondary = Palette.Ink,
    secondaryContainer = Palette.Butter,
    onSecondaryContainer = Palette.Ink,
    background = Palette.Canvas,
    onBackground = Palette.OnCanvas,
    surface = Palette.Surface,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.Surface2,
    onSurfaceVariant = Palette.Muted,
    surfaceContainerLowest = Palette.Surface,
    surfaceContainerLow = Palette.Surface,
    surfaceContainer = Palette.Surface,
    surfaceContainerHigh = Palette.Surface,
    surfaceContainerHighest = Palette.Surface2,
    outline = Palette.Muted,
    outlineVariant = Palette.Border,
    error = Palette.BadDeep,
    errorContainer = Palette.BadSoft,
    onErrorContainer = Palette.BadDeep,
    inverseSurface = Palette.Ink,
    inverseOnSurface = Palette.OnCanvas,
)

private val display = TextStyle(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)

private val typography = Typography(
    headlineMedium = display.copy(fontSize = 28.sp, lineHeight = 34.sp),
    titleLarge = display.copy(fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AminahTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes, content = content)
}
