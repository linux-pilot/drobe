package io.github.linuxpilot.drobe

import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// "Fit check" look: lilac surfaces, one lime accent, ink for the main action.

private val Ink = Color(0xFF1C1A24)
private val Lime = Color(0xFFD9F56B)
private val OnLime = Color(0xFF1F2A00)
private val Paper = Color(0xFFF4EFFF)

private val LightColors = lightColorScheme(
    primary = Ink, onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF), onPrimaryContainer = Color(0xFF1E0B66),
    secondary = Color(0xFF5B3FD6), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD8EC), onSecondaryContainer = Color(0xFF5A0F3A),
    tertiary = Lime, onTertiary = OnLime,
    tertiaryContainer = Lime, onTertiaryContainer = Color(0xFF2C3A00),
    background = Color(0xFFFBF8FF), onBackground = Ink,
    surface = Color(0xFFFBF8FF), onSurface = Ink,
    surfaceVariant = Color(0xFFE9E3F5), onSurfaceVariant = Color(0xFF4A4558),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F2FC),
    surfaceContainer = Color(0xFFF1ECFA), surfaceContainerHigh = Color(0xFFE9E3F5), surfaceContainerHighest = Color(0xFFE3DCF0),
    outline = Color(0xFF7A748A), outlineVariant = Color(0xFFCBC4DA),
    inverseSurface = Ink, inverseOnSurface = Paper, inversePrimary = Lime,
)

private val DarkColors = darkColorScheme(
    primary = Lime, onPrimary = Ink,
    primaryContainer = Color(0xFF2B2440), onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFFCBBEFF), onSecondary = Color(0xFF2A1580),
    secondaryContainer = Color(0xFF4A1B36), onSecondaryContainer = Color(0xFFFFD8EC),
    tertiary = Lime, onTertiary = OnLime,
    tertiaryContainer = Color(0xFF2F3A0A), onTertiaryContainer = Color(0xFFE4F79A),
    background = Color(0xFF141219), onBackground = Paper,
    surface = Color(0xFF141219), onSurface = Paper,
    surfaceVariant = Color(0xFF2A2633), onSurfaceVariant = Color(0xFFCBC4DA),
    surfaceContainerLowest = Color(0xFF0F0D14), surfaceContainerLow = Color(0xFF191620),
    surfaceContainer = Color(0xFF1E1B26), surfaceContainerHigh = Color(0xFF2A2633), surfaceContainerHighest = Color(0xFF35303F),
    outline = Color(0xFF938DA6), outlineVariant = Color(0xFF4A4558),
    inverseSurface = Color(0xFF2A2633), inverseOnSurface = Paper, inversePrimary = Lime,
)

// Downloadable fonts come through Google Play services and are cached by it.
// ponytail: without Play services (or before the first download) text falls back to the system font. Upgrade: bundle the TTFs in res/font.
private val fonts = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = androidx.compose.ui.text.googlefonts.R.array.com_google_android_gms_fonts_certs,
)
val Display = FontFamily(
    Font(GoogleFont("Bricolage Grotesque"), fonts, FontWeight.Bold),
    Font(GoogleFont("Bricolage Grotesque"), fonts, FontWeight.ExtraBold),
)
private val Body = FontFamily(
    Font(GoogleFont("Inter"), fonts, FontWeight.Normal),
    Font(GoogleFont("Inter"), fonts, FontWeight.Medium),
    Font(GoogleFont("Inter"), fonts, FontWeight.SemiBold),
    Font(GoogleFont("Inter"), fonts, FontWeight.Bold),
)

private fun display(size: Int, line: Int, spacing: Float, weight: FontWeight = FontWeight.ExtraBold) =
    TextStyle(fontFamily = Display, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)
private fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Body, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val DrobeType = Typography(
    displaySmall = display(60, 62, -2f),
    headlineLarge = display(44, 46, -1.5f),
    headlineSmall = display(30, 34, -1f),
    titleLarge = display(24, 28, -0.5f, FontWeight.Bold),
    titleMedium = display(20, 24, -0.3f, FontWeight.Bold),
    titleSmall = body(14, 20, FontWeight.Bold),
    bodyLarge = body(16, 22),
    bodyMedium = body(15, 20),
    bodySmall = body(13, 18),
    labelLarge = body(15, 20, FontWeight.Bold),
    labelMedium = body(12, 16, FontWeight.SemiBold),
    labelSmall = body(11, 14, FontWeight.SemiBold),
)

private val DrobeShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** "Match my wallpaper" choice; only offered where Android has dynamic color (12+). */
object Look {
    private fun prefs(c: Context) = c.getSharedPreferences("look", Context.MODE_PRIVATE)
    fun wallpaper(c: Context) = Build.VERSION.SDK_INT >= 31 && prefs(c).getBoolean("wallpaper", false)
    fun setWallpaper(c: Context, on: Boolean) = prefs(c).edit { putBoolean("wallpaper", on) }
}

@Composable
fun DrobeTheme(wallpaper: Boolean, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        wallpaper && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = scheme, typography = DrobeType, shapes = DrobeShapes, content = content)
}

/** Big lowercase screen title. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
}

/** Scalloped "cookie" shape used for scores. */
val CookieShape = GenericShape { size, _ ->
    val cx = size.width / 2
    val cy = size.height / 2
    val base = min(cx, cy)
    for (i in 0..180) {
        val t = i / 180.0 * 2 * PI
        val r = base * (0.9 + 0.08 * cos(9 * t))
        val x = (cx + r * cos(t)).toFloat()
        val y = (cy + r * sin(t)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Score in a tilted cookie. Text ignores the font-size setting (toSp cancels it) so it fits the fixed badge; the
 * screen reader gets the score as text. */
@Composable
fun ScoreBadge(score: Int, size: Dp, container: Color, content: Color, modifier: Modifier = Modifier, outline: Color? = null) {
    val (big, line, small) = with(LocalDensity.current) { Triple((size * 0.36f).toSp(), (size * 0.38f).toSp(), 10.dp.toSp()) }
    Box(
        modifier
            .size(size)
            .rotate(-9f)
            .clip(CookieShape)
            .background(container)
            .then(if (outline != null) Modifier.border(2.dp, outline, CookieShape) else Modifier)
            .clearAndSetSemantics { contentDescription = "Score $score out of 100" },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$score", color = content, fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = big, lineHeight = line)
            Text("/ 100", color = content, fontWeight = FontWeight.Bold, fontSize = small, lineHeight = small * 1.1f)
        }
    }
}

/** Badge colors by score: lime for good, pink for so-so, red for clashing. */
@Composable
fun scoreColors(score: Int): Pair<Color, Color> = MaterialTheme.colorScheme.run {
    when {
        score >= 80 -> tertiary to onTertiary
        score >= 60 -> secondaryContainer to onSecondaryContainer
        else -> errorContainer to onErrorContainer
    }
}

/** Flat offset "sticker" shadow drawn behind a rounded element. */
fun Modifier.hardShadow(color: Color, radius: Dp, offset: Dp = 4.dp) = drawBehind {
    drawRoundRect(color, topLeft = Offset(offset.toPx(), offset.toPx()), size = size, cornerRadius = CornerRadius(radius.toPx()))
}

/** Dashed rounded outline for empty or missing things. */
fun Modifier.dashedBorder(color: Color, radius: Dp) = drawBehind {
    val w = 1.5.dp.toPx()
    drawRoundRect(
        color, topLeft = Offset(w / 2, w / 2), size = size.copy(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
    )
}

private fun strokeIcon(name: String, d: String, viewport: Float = 24f, width: Float = 2f) =
    ImageVector.Builder(name, 24.dp, 24.dp, viewport, viewport).addPath(
        pathData = addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()

/** Line icons drawn for Drobe (tinted by Icon). */
object DrobeIcons {
    val Today = strokeIcon("today", "M12 7a5 5 0 1 0 0 10a5 5 0 1 0 0-10Z M12 1.5v2 M12 20.5v2 M4.6 4.6l1.4 1.4 M18 18l1.4 1.4 M1.5 12h2 M20.5 12h2 M4.6 19.4l1.4-1.4 M18 6l1.4-1.4")
    val Closet = strokeIcon("closet", "M9.5 6.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.6V11 M12 11l-9 6.2c-.8.6-.4 1.8.6 1.8h16.8c1 0 1.4-1.2.6-1.8L12 11Z")
    val Pair = strokeIcon("pair", "M9 6a6 6 0 1 0 0 12a6 6 0 1 0 0-12Z M15 6a6 6 0 1 0 0 12a6 6 0 1 0 0-12Z")
    val History = strokeIcon("history", "M3 12a9 9 0 1 0 2.6-6.4 M3 4v4h4 M12 7.5V12l3 2")
    val Settings = strokeIcon("settings", "M4 6h9 M17 6h3 M15 4v4 M4 12h3 M11 12h9 M9 10v4 M4 18h11 M19 18h1 M17 16v4")
    val Shuffle = strokeIcon("shuffle", "M3 7h3.5c2 0 3.2 1 4.3 2.6l2.4 4.8c1.1 1.6 2.3 2.6 4.3 2.6H21 M18 14l3 3-3 3 M3 17h3.5c1.4 0 2.4-.5 3.2-1.3 M13.3 8.3C14.1 7.5 15.1 7 16.5 7H21 M18 4l3 3-3 3", width = 2.2f)
    val Camera = strokeIcon("camera", "M3 8.5C3 7.7 3.7 7 4.5 7H7l1.5-2.5h7L17 7h2.5c.8 0 1.5.7 1.5 1.5v10c0 .8-.7 1.5-1.5 1.5h-15C3.7 20 3 19.3 3 18.5Z M12 10a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7Z", width = 2.2f)
    val Gallery = strokeIcon("gallery", "M4 4h16v16H4Z M4 16l5-5 4 4 2-2 5 5 M15.5 7.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0-3Z", width = 2.2f)
    val Close = strokeIcon("close", "M6 6l12 12 M18 6L6 18", width = 2.4f)
    val Check = strokeIcon("check", "M4 12.5l5 5L20 6.5", width = 2.8f)
    val Plus = strokeIcon("plus", "M12 5v14 M5 12h14", width = 2.8f)
    val Target = strokeIcon("target", "M12 3v4 M12 17v4 M3 12h4 M17 12h4", width = 2.4f)
    val BellOff = strokeIcon("bell-off", "M6 8a6 6 0 0 1 9.3-5 M18 10v3l2 3H8 M10 20a2 2 0 0 0 4 0 M3 3l18 18", width = 2.2f)
    val Top = strokeIcon("top", "M23 9L12 13L5 23L13 29L17 26L17 55L47 55L47 26L51 29L59 23L52 13L41 9C39 14 36 16 32 16C28 16 25 14 23 9Z", 64f, 5f)
    val Bottom = strokeIcon("bottom", "M19 7L45 7L49 57L37 57L32 25L27 57L15 57Z", 64f, 5f)
    val Shoes = strokeIcon("shoes", "M6 42L6 27C14 28 21 25 26 19L32 23C38 30 47 32 55 34C60 35 60 42 58 44L8 44C6.5 44 6 43 6 42Z", 64f, 5f)
}

val Category.icon get() = when (this) {
    Category.TOP -> DrobeIcons.Top
    Category.BOTTOM -> DrobeIcons.Bottom
    Category.SHOES -> DrobeIcons.Shoes
}
