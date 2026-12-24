package com.shennarwp.wheel.ui.components

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.R
import com.shennarwp.wheel.ui.theme.ClusterStyle
import kotlin.math.cos
import kotlin.math.sin

/** Sizes of a German plate in millimetres. */
private const val PLATE_WIDTH = 520f
private const val PLATE_HEIGHT = 110f
private const val LETTER_HEIGHT = 75f
private const val LETTER_TOP = 17.5f
private const val LETTER_GAP = 8f
private const val GROUP_GAP = 30f
private const val BAND_END = 49f

/** The place, one or two letters and up to four digits, with E for electric and H for historic cars. */
private val GermanPlate = Regex("""[A-ZÄÖÜ]{1,3}[\s-]*[A-Z]{1,2}\s*\d{1,4}\s*[EH]?""")
private val PlaceBeforeLetters = Regex("""^([A-ZÄÖÜ]{1,3})[\s-]+(?=[A-Z])""")

/** The registration of a vehicle on a German plate: the old one with DIN letters in the W201 design, the current one in all others. */
@Composable
internal fun NumberPlate(registration: String, modifier: Modifier = Modifier) {
    val old = ClusterStyle.isW201
    val simple = ClusterStyle.isSimple
    val context = LocalContext.current
    val text = registration.trim().uppercase()
    val german = GermanPlate.matches(text)
    val typeface = remember(old) { context.resources.getFont(if (old) R.font.udin_1451_mittelschrift else R.font.gl_nummernschild_mtl) }
    val letters = remember(text, typeface) {
        val start = if (!old && german) BAND_END else 0f
        // Old plates have a dash after the place, current ones a gap.
        val shown = if (german) text.replace(PlaceBeforeLetters, if (old) "$1-" else "$1 ") else text
        plateLetters(shown, typeface, start + 14f, PLATE_WIDTH - 14f)
    }
    // The old plate is in a metal holder, which is a little larger than the plate.
    val area = if (old) Size(540f, 138f) else Size(PLATE_WIDTH, PLATE_HEIGHT)
    Canvas(modifier.width(204.dp).aspectRatio(area.width / area.height).semantics { contentDescription = registration }) {
        scale(size.width / area.width, Offset.Zero) {
            if (old) {
                translate(10f, 9f) {
                    oldPlate(simple)
                    embossed(letters, Color(0xFF15120F), simple)
                }
            } else {
                currentPlate(withBand = german)
                embossed(letters, Color(0xFF0C0C0D), simple)
            }
        }
    }
}

/** The outlines of [text] in the middle between [start] and [end], made narrower if they need more room. */
private fun plateLetters(text: String, typeface: Typeface, start: Float, end: Float): Path {
    val paint = Paint().apply {
        this.typeface = typeface
        textSize = 100f
    }
    val outline = android.graphics.Path()
    val bounds = RectF()
    fun measure(letter: String) {
        paint.getTextPath(letter, 0, letter.length, 0f, 0f, outline)
        @Suppress("DEPRECATION")
        outline.computeBounds(bounds, true)
    }
    measure("H")
    val scale = LETTER_HEIGHT / bounds.height()
    val all = android.graphics.Path()
    var x = 0f
    var gap = 0f
    for (letter in text) {
        if (letter.isWhitespace()) {
            gap = GROUP_GAP
            continue
        }
        measure(letter.toString())
        if (bounds.isEmpty) continue
        // Letters with dots are as high as the others.
        val height = scale * minOf(1f, LETTER_HEIGHT * 1.04f / (-bounds.top * scale))
        val matrix = Matrix()
        matrix.setScale(scale, height)
        matrix.postTranslate(x + gap - bounds.left * scale, LETTER_TOP + LETTER_HEIGHT)
        outline.transform(matrix)
        all.addPath(outline)
        x += gap + bounds.width() * scale
        gap = LETTER_GAP
    }
    val squeeze = minOf(1f, (end - start) / x.coerceAtLeast(1f))
    val matrix = Matrix()
    matrix.setScale(squeeze, 1f)
    matrix.postTranslate((start + end - x * squeeze) / 2f, 0f)
    all.transform(matrix)
    return all.asComposePath()
}

/** Raised letters with light on their lower right edge and shade on the upper left. */
private fun DrawScope.embossed(letters: Path, color: Color, simple: Boolean) {
    if (!simple) {
        translate(1.3f, 1.6f) { drawPath(letters, Color.White) }
        translate(-0.9f, -1f) { drawPath(letters, Color(0xFF9DA1A4)) }
    }
    drawPath(letters, color)
}

private fun DrawScope.plateRect(brush: Brush, left: Float, top: Float, width: Float, height: Float, corner: Float) =
    drawRoundRect(brush, Offset(left, top), Size(width, height), CornerRadius(corner))

private fun vertical(top: Color, bottom: Color, height: Float = PLATE_HEIGHT) = Brush.verticalGradient(listOf(top, bottom), 0f, height)

private fun DrawScope.oldPlate(simple: Boolean) {
    val holder = if (simple) {
        vertical(Color(0xFF6A6E72), Color(0xFF7B8084), 128f)
    } else {
        Brush.verticalGradient(
            0f to Color(0xFFC9CDD0),
            0.12f to Color(0xFF6A6E72),
            0.8f to Color(0xFF7B8084),
            0.9f to Color(0xFFE4E7E9),
            1f to Color(0xFF6A6E72),
            startY = -8f,
            endY = 128f,
        )
    }
    plateRect(holder, -9f, -8f, 538f, 136f, 13f)
    drawRoundRect(Color(0xFF1A1B1D), Offset(-9f, -8f), Size(538f, 136f), CornerRadius(13f), Stroke(1.5f))
    drawRoundRect(Color(0xFF111214), Offset(-6f, -5f), Size(532f, 118f), CornerRadius(11f))
    plateRect(vertical(Color(0xFFEFEEEA), Color(0xFFD9D8D4)), 0f, 0f, PLATE_WIDTH, PLATE_HEIGHT, 8f)
    drawRoundRect(Color(0xFF1B1A1A), Offset(2f, 2f), Size(516f, 106f), CornerRadius(7f), Stroke(3.5f))
}

private fun DrawScope.currentPlate(withBand: Boolean) {
    drawRoundRect(Color(0xFF0B0C0D), Offset.Zero, Size(PLATE_WIDTH, PLATE_HEIGHT), CornerRadius(11f))
    plateRect(vertical(Color.White, Color(0xFFE9EBED)), 3f, 3f, 514f, 104f, 8f)
    if (!withBand) return
    clipRect(3f, 3f, BAND_END, 107f) {
        plateRect(vertical(Color(0xFF1A6BE0), Color(0xFF0B4DB8)), 3f, 3f, 80f, 104f, 8f)
    }
    val stars = Path()
    for (star in 0 until 12) {
        val center = Offset(26f + 15.5f * sin(star * RADIANS_30), 35f - 15.5f * cos(star * RADIANS_30))
        for (point in 0 until 10) {
            val radius = if (point % 2 == 0) 3.4f else 1.3f
            val at = center + Offset(radius * sin(point * RADIANS_36), -radius * cos(point * RADIANS_36))
            if (point == 0) stars.moveTo(at.x, at.y) else stars.lineTo(at.x, at.y)
        }
        stars.close()
    }
    drawPath(stars, Color(0xFFFFDD2E))
    val country = Path().apply {
        moveTo(19f, 73f)
        lineTo(25f, 73f)
        quadraticTo(33f, 73f, 33f, 81f)
        lineTo(33f, 87f)
        quadraticTo(33f, 95f, 25f, 95f)
        lineTo(19f, 95f)
        close()
    }
    drawPath(country, Color.White, style = Stroke(5f))
}

private const val RADIANS_30 = (Math.PI / 6).toFloat()
private const val RADIANS_36 = (Math.PI / 5).toFloat()
