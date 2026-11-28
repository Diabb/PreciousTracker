package com.diabb.precioustracker.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val DEG_TO_RAD = (PI / 180.0).toFloat()
private const val RIGHT_ANGLE_DEG = 90f
private const val RUNE_SLOTS = 32

// Rhythmic word-grouped Tengwar-inspired inscription pattern echoing the Ring verse
// (-1 represents a subtle word space between phrases)
private val RING_VERSE_PATTERN = intArrayOf(
    0, 4, 1, -1,
    2, 0, 5, 3, -1,
    6, 2, 7, 1, 4, 0, 3, -1,
    0, 4, 1, -1,
    2, 6, 5, 7, 1, -1,
    3, 0, 4, 2, 6, 7, 5,
)

/**
 * Dessine l'inscription calligraphique elfique (inspiration Tengwar italique de l'Anneau)
 * courbée tangentiellement le long de l'arc périmétrique.
 * Les glyphes restent gravés en bronze discret avant passage de l'arc, puis s'éveillent
 * dans une lueur incandescente au fil du port.
 */
internal fun DrawScope.drawElvishRingInscription(
    center: Offset,
    glyphRadius: Float,
    startAngleDeg: Float,
    sweepAngleDeg: Float,
    progress: Float,
    awakenedColor: Color,
    fireGlowColor: Color,
    dormantColor: Color,
) {
    val slotCount = RING_VERSE_PATTERN.size.coerceAtLeast(RUNE_SLOTS)
    val glyphHeight = (glyphRadius * 0.082f).coerceIn(5.8.dp.toPx(), 8.8.dp.toPx())
    val glyphStroke = (glyphHeight * 0.135f).coerceIn(0.8.dp.toPx(), 1.25.dp.toPx())
    val glowStroke = glyphStroke * 2.7f

    val strokeStyle = Stroke(
        width = glyphStroke,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )
    val glowStyle = Stroke(
        width = glowStroke,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    val path = Path()
    for (index in RING_VERSE_PATTERN.indices) {
        val glyphType = RING_VERSE_PATTERN[index]
        if (glyphType < 0) continue

        val fraction = (index + 0.5f) / slotCount.toFloat()
        val angleDeg = startAngleDeg + sweepAngleDeg * fraction
        val angleRad = angleDeg * DEG_TO_RAD
        val gx = center.x + glyphRadius * cos(angleRad)
        val gy = center.y + glyphRadius * sin(angleRad)

        val awakened = progress > 0f && fraction <= progress + 0.008f
        path.reset()
        buildElvishGlyphPath(path, glyphType, glyphHeight)

        withTransform({
            translate(left = gx, top = gy)
            rotate(degrees = angleDeg + RIGHT_ANGLE_DEG, pivot = Offset.Zero)
        }) {
            if (awakened) {
                if (fireGlowColor != Color.Transparent) {
                    drawPath(path = path, color = fireGlowColor, style = glowStyle)
                }
                drawPath(path = path, color = awakenedColor, style = strokeStyle)
                drawTehtaDots(glyphType, glyphHeight, awakenedColor)
            } else {
                drawPath(path = path, color = dormantColor, style = strokeStyle)
                drawTehtaDots(glyphType, glyphHeight, dormantColor)
            }
        }
    }
}

private fun DrawScope.drawTehtaDots(
    glyphType: Int,
    h: Float,
    color: Color,
) {
    val dotR = (h * 0.068f).coerceAtLeast(0.55.dp.toPx())
    when (glyphType) {
        // Triple-dot "a" tehta (classic Tengwar pyramid)
        0, 6 -> {
            drawCircle(color = color, radius = dotR, center = Offset(0.05f * h, -0.68f * h))
            drawCircle(color = color, radius = dotR, center = Offset(-0.14f * h, -0.52f * h))
            drawCircle(color = color, radius = dotR, center = Offset(0.22f * h, -0.52f * h))
        }
        // Single bright vowel dot above
        2, 4 -> {
            drawCircle(color = color, radius = dotR, center = Offset(0.12f * h, -0.62f * h))
        }
        else -> Unit
    }
}

private fun buildElvishGlyphPath(path: Path, type: Int, h: Float) {
    when (type) {
        0 -> buildTincoGlyph(path, h)
        1 -> buildParmaGlyph(path, h)
        2 -> buildAndoGlyph(path, h)
        3 -> buildSuleGlyph(path, h)
        4 -> buildSilmeGlyph(path, h)
        5 -> buildRomenGlyph(path, h)
        6 -> buildCalmaGlyph(path, h)
        else -> buildLambeGlyph(path, h)
    }
}

// 0: Slanted tall stem with graceful single right bowl (Tinco-inspired)
private fun buildTincoGlyph(path: Path, h: Float) {
    path.moveTo(0.18f * h, -0.42f * h)
    path.quadraticTo(-0.08f * h, -0.05f * h, -0.26f * h, 0.44f * h)
    path.moveTo(-0.02f * h, -0.14f * h)
    path.cubicTo(0.32f * h, -0.26f * h, 0.42f * h, 0.14f * h, 0.12f * h, 0.30f * h)
    path.quadraticTo(-0.04f * h, 0.34f * h, -0.14f * h, 0.24f * h)
}

// 1: Sweeping descender stem + closed italic bowl + upper curl (Parma-inspired)
private fun buildParmaGlyph(path: Path, h: Float) {
    path.moveTo(0.10f * h, -0.34f * h)
    path.quadraticTo(-0.08f * h, 0.08f * h, -0.34f * h, 0.56f * h)
    path.moveTo(0.02f * h, -0.18f * h)
    path.cubicTo(0.38f * h, -0.24f * h, 0.36f * h, 0.26f * h, -0.08f * h, 0.22f * h)
    path.moveTo(0.04f * h, -0.52f * h)
    path.quadraticTo(0.24f * h, -0.62f * h, 0.28f * h, -0.44f * h)
}

// 2: Iconic double-bowl Tengwar arch (Ando / Umbar-inspired)
private fun buildAndoGlyph(path: Path, h: Float) {
    path.moveTo(0.14f * h, -0.46f * h)
    path.quadraticTo(-0.14f * h, 0.0f, -0.32f * h, 0.40f * h)
    path.moveTo(-0.04f * h, -0.16f * h)
    path.cubicTo(0.18f * h, -0.30f * h, 0.24f * h, 0.10f * h, 0.02f * h, 0.28f * h)
    path.moveTo(0.14f * h, -0.10f * h)
    path.cubicTo(0.42f * h, -0.24f * h, 0.46f * h, 0.18f * h, 0.20f * h, 0.32f * h)
}

// 3: Elongated sweeping S-flourish stem (Súle / Thúle-inspired)
private fun buildSuleGlyph(path: Path, h: Float) {
    path.moveTo(0.32f * h, -0.54f * h)
    path.cubicTo(0.02f * h, -0.46f * h, -0.02f * h, 0.08f * h, -0.32f * h, 0.54f * h)
    path.moveTo(-0.08f * h, -0.12f * h)
    path.quadraticTo(0.24f * h, -0.22f * h, 0.28f * h, 0.08f * h)
    path.quadraticTo(0.26f * h, 0.28f * h, 0.04f * h, 0.28f * h)
}

// 4: Dramatic curling flame hook (Silme-inspired, iconic in "Ash nazg")
private fun buildSilmeGlyph(path: Path, h: Float) {
    path.moveTo(0.30f * h, -0.48f * h)
    path.cubicTo(-0.08f * h, -0.42f * h, -0.28f * h, -0.06f * h, -0.14f * h, 0.24f * h)
    path.cubicTo(-0.02f * h, 0.44f * h, 0.28f * h, 0.34f * h, 0.24f * h, 0.10f * h)
    path.quadraticTo(0.20f * h, -0.04f * h, 0.04f * h, 0.02f * h)
}

// 5: Flowing calligraphic sweep with curling tail (Rómen-inspired)
private fun buildRomenGlyph(path: Path, h: Float) {
    path.moveTo(-0.18f * h, -0.20f * h)
    path.cubicTo(0.08f * h, -0.36f * h, 0.34f * h, -0.12f * h, 0.18f * h, 0.16f * h)
    path.cubicTo(0.02f * h, 0.42f * h, -0.24f * h, 0.54f * h, -0.38f * h, 0.40f * h)
    path.moveTo(0.18f * h, -0.44f * h)
    path.quadraticTo(0.34f * h, -0.48f * h, 0.32f * h, -0.32f * h)
}

// 6: Compact right-stemmed curved bowl (Calma-inspired)
private fun buildCalmaGlyph(path: Path, h: Float) {
    path.moveTo(0.28f * h, -0.34f * h)
    path.quadraticTo(0.12f * h, 0.08f * h, -0.04f * h, 0.44f * h)
    path.moveTo(0.14f * h, -0.12f * h)
    path.cubicTo(-0.22f * h, -0.20f * h, -0.32f * h, 0.20f * h, 0.04f * h, 0.26f * h)
}

// 7: Graceful wide arch descending into a delicate loop (Lambe-inspired)
private fun buildLambeGlyph(path: Path, h: Float) {
    path.moveTo(-0.24f * h, -0.12f * h)
    path.cubicTo(-0.08f * h, -0.38f * h, 0.32f * h, -0.30f * h, 0.26f * h, 0.02f * h)
    path.cubicTo(0.20f * h, 0.32f * h, -0.12f * h, 0.52f * h, -0.28f * h, 0.38f * h)
    path.quadraticTo(-0.32f * h, 0.26f * h, -0.12f * h, 0.20f * h)
}
