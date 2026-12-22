package com.localshorts.memories.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.localshorts.memories.R
import java.io.File
import java.time.LocalDate

/** A dark room at night: aubergine shadows, a rose light, and the orange of a camera's date stamp. */
object C {
    val Night = Color(0xFF17121A)
    val Card = Color(0xFF241B28)
    val Raised = Color(0xFF33273A)
    val Ink = Color(0xFFF7EFF3)
    val Mute = Color(0xFFB3A1B4)
    val Rose = Color(0xFFF2688B)
    val OnRose = Color(0xFF2A0A14)
    val Stamp = Color(0xFFFF8A3D)
}

private val Manrope = FontFamily(
    Font(R.font.manrope_400, FontWeight.Normal),
    Font(R.font.manrope_500, FontWeight.Medium),
    Font(R.font.manrope_600, FontWeight.SemiBold),
    Font(R.font.manrope_700, FontWeight.Bold),
    Font(R.font.manrope_800, FontWeight.ExtraBold),
)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) =
    TextStyle(fontFamily = Manrope, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp)

private val Type = Typography(
    displaySmall = style(34, 40, FontWeight.ExtraBold, -1.0),
    headlineLarge = style(30, 36, FontWeight.ExtraBold, -0.8),
    headlineMedium = style(26, 32, FontWeight.ExtraBold, -0.6),
    headlineSmall = style(22, 28, FontWeight.Bold, -0.4),
    titleLarge = style(20, 26, FontWeight.Bold, -0.3),
    titleMedium = style(17, 23, FontWeight.Bold, -0.2),
    titleSmall = style(15, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 25, FontWeight.Normal),
    bodyMedium = style(14, 21, FontWeight.Normal),
    bodySmall = style(13, 18, FontWeight.Medium),
    labelLarge = style(14, 20, FontWeight.SemiBold),
    labelMedium = style(13, 18, FontWeight.SemiBold),
    labelSmall = style(12, 16, FontWeight.SemiBold),
)

/** Folder the stored photos live in. */
val LocalPhotoDir = staticCompositionLocalOf { File("") }

@Composable
fun MemoriesTheme(photoDir: File, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = C.Rose, onPrimary = C.OnRose,
        primaryContainer = C.Raised, onPrimaryContainer = C.Ink,
        secondaryContainer = C.Raised, onSecondaryContainer = C.Ink,
        background = C.Night, onBackground = C.Ink,
        surface = C.Night, onSurface = C.Ink,
        surfaceVariant = C.Card, onSurfaceVariant = C.Mute,
        surfaceContainerLowest = C.Night, surfaceContainerLow = C.Card, surfaceContainer = C.Card,
        surfaceContainerHigh = C.Card, surfaceContainerHighest = C.Raised,
        surfaceTint = C.Card, outline = C.Mute, outlineVariant = C.Raised,
    )
    CompositionLocalProvider(LocalPhotoDir provides photoDir) {
        MaterialTheme(colorScheme = scheme, typography = Type, content = content)
    }
}

@Composable
fun Photo(name: String, description: String?, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) {
    AsyncImage(
        model = File(LocalPhotoDir.current, name),
        contentDescription = description,
        contentScale = scale,
        modifier = modifier,
    )
}

/**
 * The date burned into the corner, the way old point-and-shoot cameras did it: '26 2 14.
 * Drawn as seven-segment digits. Decorative, because the same date is always written out next to it.
 */
@Composable
fun DateStamp(date: LocalDate, modifier: Modifier = Modifier, height: Dp = 15.dp) {
    val text = "'%02d %d %d".format(java.util.Locale.ROOT, date.year % 100, date.monthValue, date.dayOfMonth)
    fun advance(c: Char) = when (c) { '\'' -> 0.32f; ' ' -> 0.5f; else -> 0.78f }
    val units = text.sumOf { advance(it).toDouble() }.toFloat()
    Canvas(modifier.size(width = height * units, height = height)) {
        // A soft bleed first, then the crisp digits
        for ((color, weight) in listOf(Color(0x40FF5A1F) to 0.34f, C.Stamp to 0.13f)) {
            var x = 0f
            for (c in text) {
                stampGlyph(c, x, color, size.height * weight)
                x += advance(c) * size.height
            }
        }
    }
}

/** Segments lit per digit, in the order top, top-right, bottom-right, bottom, bottom-left, top-left, middle. */
private val Segments = listOf("1111110", "0110000", "1101101", "1111001", "0110011", "1011011", "1011111", "1110000", "1111111", "1111011")

private fun DrawScope.stampGlyph(c: Char, x: Float, color: Color, stroke: Float) {
    val h = size.height
    val inset = h * 0.07f
    val w = h * 0.5f
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(color, Offset(x + inset + x1, y1), Offset(x + inset + x2, y2), stroke, StrokeCap.Round)
    if (c == '\'') return line(0f, inset, 0f, h * 0.22f)
    if (!c.isDigit()) return
    val top = inset
    val mid = h / 2
    val bottom = h - inset
    val g = h * 0.08f
    Segments[c - '0'].forEachIndexed { i, on ->
        if (on == '1') when (i) {
            0 -> line(g, top, w - g, top)
            1 -> line(w, top + g, w, mid - g)
            2 -> line(w, mid + g, w, bottom - g)
            3 -> line(g, bottom, w - g, bottom)
            4 -> line(0f, mid + g, 0f, bottom - g)
            5 -> line(0f, top + g, 0f, mid - g)
            6 -> line(g, mid, w - g, mid)
        }
    }
}

/** Backing for controls that sit on top of a photo. */
fun Modifier.onPhoto() = this.clip(androidx.compose.foundation.shape.CircleShape).background(Color(0x99000000))
