package com.diabb.precioustracker.core.designsystem

import android.graphics.Matrix
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val DEG_TO_RAD = (PI / 180.0).toFloat()
private const val RIGHT_ANGLE_DEG = 90f
private const val FLAME_WAVE_WINDOW = 0.065f

// Two symmetrical halves around the 12 o'clock crown opening (framing Wear OS TimeText
// just like the authentic circular Ring inscription), keeping the bottom clear for EdgeButton.
private const val LEFT_ARC_START_DEG = 136f
private const val LEFT_ARC_END_DEG = 252f
private const val RIGHT_ARC_START_DEG = 288f
private const val RIGHT_ARC_END_DEG = 404f

// Rhythmic 4-phrase Ring-verse glyph sequence (18 slots left + 18 slots right = 36 slots).
// -1 marks a subtle poetic word space between phrases.
private val LEFT_VERSE_SLOTS = intArrayOf(
    // Phrase 1: "Ash nazg durbatulûk"
    0, 1, 2, -1,
    3, 4, 2, 5, 6, 3, -1,
    // Phrase 2: "ash nazg gimbatul"
    0, 7, 2, 4, 8, 3, 9,
)

private val RIGHT_VERSE_SLOTS = intArrayOf(
    // Phrase 3: "ash nazg thrakatulûk"
    0, 5, 3, -1,
    2, 1, 6, 4, 7, 2, -1,
    // Phrase 4: "agh burzum-ishi krimpatul"
    0, 8, 3, 5, 4, 6, 9,
)

internal data class RuneFirePalette(
    val dormant: Color,
    val core: Color,
    val innerFire: Color,
    val outerBloom: Color,
    val hasFireGlow: Boolean,
)

internal class CachedElvishGlyph(
    val globalFraction: Float,
    val bodyPath: Path,
    val stemFillPath: Path,
    val stemAxisPath: Path,
    val dotCoords: FloatArray,
    val lineCoords: FloatArray,
)

internal class CachedElvishRing(
    val glyphs: Array<CachedElvishGlyph>,
    val styles: RuneStrokeStyles,
    val dotRadius: Float,
)

internal class RuneStrokeStyles(
    val body: Stroke,
    val innerAura: Stroke,
    val outerBloom: Stroke,
    val stemAura: Stroke,
    val stemBloom: Stroke,
    val tehtaWidth: Float,
)

/**
 * Pré-calcule une seule fois par taille d'écran l'ensemble des glyphes elfiques déjà
 * transformés en coordonnées finales : zéro allocation Path/Stroke/Array et zéro
 * trigonométrie dans la boucle de rendu.
 */
internal fun Density.buildCachedElvishRing(
    center: Offset,
    glyphRadius: Float,
): CachedElvishRing {
    val glyphHeight = (glyphRadius * 0.122f).coerceIn(9.8.dp.toPx(), 12.6.dp.toPx())
    val bodyStroke = (glyphHeight * 0.132f).coerceIn(1.30.dp.toPx(), 1.75.dp.toPx())
    val dotRadius = (glyphHeight * 0.062f).coerceAtLeast(0.75.dp.toPx())

    val styles = RuneStrokeStyles(
        body = Stroke(width = bodyStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        innerAura = Stroke(width = bodyStroke * 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        outerBloom = Stroke(width = bodyStroke * 4.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        stemAura = Stroke(width = bodyStroke * 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        stemBloom = Stroke(width = bodyStroke * 3.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        tehtaWidth = (bodyStroke * 0.72f).coerceAtLeast(0.85.dp.toPx()),
    )

    val glyphs = ArrayList<CachedElvishGlyph>(LEFT_VERSE_SLOTS.size + RIGHT_VERSE_SLOTS.size)
    val matrix = Matrix()
    val pointBuf = FloatArray(2)

    appendVerseHalf(
        out = glyphs,
        slots = LEFT_VERSE_SLOTS,
        arcStartDeg = LEFT_ARC_START_DEG,
        arcEndDeg = LEFT_ARC_END_DEG,
        fractionOffset = 0f,
        center = center,
        glyphRadius = glyphRadius,
        glyphHeight = glyphHeight,
        matrix = matrix,
        pointBuf = pointBuf,
    )
    appendVerseHalf(
        out = glyphs,
        slots = RIGHT_VERSE_SLOTS,
        arcStartDeg = RIGHT_ARC_START_DEG,
        arcEndDeg = RIGHT_ARC_END_DEG,
        fractionOffset = 0.5f,
        center = center,
        glyphRadius = glyphRadius,
        glyphHeight = glyphHeight,
        matrix = matrix,
        pointBuf = pointBuf,
    )

    return CachedElvishRing(
        glyphs = glyphs.toTypedArray(),
        styles = styles,
        dotRadius = dotRadius,
    )
}

/**
 * Dessine l'inscription elfique pré-calculée : aucune allocation dans la boucle de rendu.
 */
internal fun DrawScope.drawCachedElvishRing(
    ring: CachedElvishRing,
    progress: Float,
    palette: RuneFirePalette,
) {
    val glyphs = ring.glyphs
    val styles = ring.styles
    val dotR = ring.dotRadius
    val dotGlowR = dotR * 2.2f

    for (i in glyphs.indices) {
        val glyph = glyphs[i]
        val ignition = computeRuneIgnition(glyph.globalFraction, progress)
        val isLeadingFlame = progress > 0.005f && progress < 0.995f && ignition in 0.12f..0.96f
        val coreColor = lerp(palette.dormant, palette.core, ignition)

        var tehtaGlow = Color.Transparent
        if (ignition > 0.04f && palette.hasFireGlow) {
            val flareBoost = if (isLeadingFlame) {
                1f + sin(ignition * PI).toFloat() * 0.42f
            } else {
                1f
            }
            val bloomAlpha = (0.28f * ignition * flareBoost).coerceAtMost(0.50f)
            val innerAlpha = (0.58f * ignition * flareBoost).coerceAtMost(0.84f)
            val bloomColor = palette.outerBloom.copy(alpha = bloomAlpha)
            val innerColor = palette.innerFire.copy(alpha = innerAlpha)
            tehtaGlow = palette.innerFire.copy(alpha = 0.42f * ignition)

            drawPath(path = glyph.bodyPath, color = bloomColor, style = styles.outerBloom)
            if (!glyph.stemAxisPath.isEmpty) {
                drawPath(path = glyph.stemAxisPath, color = bloomColor, style = styles.stemBloom)
            }
            drawPath(path = glyph.bodyPath, color = innerColor, style = styles.innerAura)
            if (!glyph.stemAxisPath.isEmpty) {
                drawPath(path = glyph.stemAxisPath, color = innerColor, style = styles.stemAura)
            }
        }

        drawPath(path = glyph.bodyPath, color = coreColor, style = styles.body)
        if (!glyph.stemFillPath.isEmpty) {
            drawPath(path = glyph.stemFillPath, color = coreColor, style = Fill)
        }

        val dots = glyph.dotCoords
        var d = 0
        while (d < dots.size) {
            val centerPt = Offset(dots[d], dots[d + 1])
            if (tehtaGlow != Color.Transparent) {
                drawCircle(color = tehtaGlow, radius = dotGlowR, center = centerPt)
            }
            drawCircle(color = coreColor, radius = dotR, center = centerPt)
            d += 2
        }

        val lines = glyph.lineCoords
        var l = 0
        while (l < lines.size) {
            drawLine(
                color = coreColor,
                start = Offset(lines[l], lines[l + 1]),
                end = Offset(lines[l + 2], lines[l + 3]),
                strokeWidth = styles.tehtaWidth,
                cap = StrokeCap.Round,
            )
            l += 4
        }
    }
}

@Suppress("LongParameterList")
private fun appendVerseHalf(
    out: MutableList<CachedElvishGlyph>,
    slots: IntArray,
    arcStartDeg: Float,
    arcEndDeg: Float,
    fractionOffset: Float,
    center: Offset,
    glyphRadius: Float,
    glyphHeight: Float,
    matrix: Matrix,
    pointBuf: FloatArray,
) {
    val count = slots.size
    val arcSpan = arcEndDeg - arcStartDeg

    for (index in slots.indices) {
        val glyphType = slots[index]
        if (glyphType < 0) continue

        val localT = (index + 0.5f) / count.toFloat()
        val angleDeg = arcStartDeg + arcSpan * localT
        val angleRad = angleDeg * DEG_TO_RAD
        val gx = center.x + glyphRadius * cos(angleRad)
        val gy = center.y + glyphRadius * sin(angleRad)

        val bodyPath = Path()
        val stemFillPath = Path()
        val stemAxisPath = Path()
        buildElvishGlyph(
            type = glyphType,
            h = glyphHeight,
            bodyPath = bodyPath,
            stemFillPath = stemFillPath,
            stemAxisPath = stemAxisPath,
        )

        matrix.reset()
        matrix.postRotate(angleDeg + RIGHT_ANGLE_DEG)
        matrix.postTranslate(gx, gy)

        bodyPath.asAndroidPath().transform(matrix)
        if (!stemFillPath.isEmpty) {
            stemFillPath.asAndroidPath().transform(matrix)
        }
        if (!stemAxisPath.isEmpty) {
            stemAxisPath.asAndroidPath().transform(matrix)
        }

        val (dots, lines) = buildTransformedTehtar(glyphType, glyphHeight, matrix, pointBuf)
        out.add(
            CachedElvishGlyph(
                globalFraction = fractionOffset + localT * 0.5f,
                bodyPath = bodyPath,
                stemFillPath = stemFillPath,
                stemAxisPath = stemAxisPath,
                dotCoords = dots,
                lineCoords = lines,
            ),
        )
    }
}

private fun buildTransformedTehtar(
    glyphType: Int,
    h: Float,
    matrix: Matrix,
    buf: FloatArray,
): Pair<FloatArray, FloatArray> = when (glyphType) {
    0, 3, 6 -> {
        val dots = FloatArray(6)
        mapPoint(matrix, buf, 0.06f * h, -0.58f * h, dots, 0)
        mapPoint(matrix, buf, -0.13f * h, -0.44f * h, dots, 2)
        mapPoint(matrix, buf, 0.23f * h, -0.44f * h, dots, 4)
        dots to EMPTY_FLOAT_ARRAY
    }
    1, 4, 7 -> {
        val lines = FloatArray(8)
        mapPoint(matrix, buf, -0.08f * h, -0.48f * h, lines, 0)
        mapPoint(matrix, buf, 0.06f * h, -0.62f * h, lines, 2)
        mapPoint(matrix, buf, 0.10f * h, -0.44f * h, lines, 4)
        mapPoint(matrix, buf, 0.24f * h, -0.58f * h, lines, 6)
        EMPTY_FLOAT_ARRAY to lines
    }
    2, 5 -> {
        val dots = FloatArray(2)
        mapPoint(matrix, buf, 0.10f * h, -0.52f * h, dots, 0)
        dots to EMPTY_FLOAT_ARRAY
    }
    else -> EMPTY_FLOAT_ARRAY to EMPTY_FLOAT_ARRAY
}

private val EMPTY_FLOAT_ARRAY = FloatArray(0)

@Suppress("LongParameterList")
private fun mapPoint(
    matrix: Matrix,
    buf: FloatArray,
    x: Float,
    y: Float,
    dest: FloatArray,
    destOffset: Int,
) {
    buf[0] = x
    buf[1] = y
    matrix.mapPoints(buf)
    dest[destOffset] = buf[0]
    dest[destOffset + 1] = buf[1]
}

private fun computeRuneIgnition(glyphFraction: Float, progress: Float): Float = when {
    progress <= 0.001f -> 0f
    progress >= 0.999f -> 1f
    else -> ((progress - glyphFraction) / FLAME_WAVE_WINDOW + 0.45f).coerceIn(0f, 1f)
}

private fun buildElvishGlyph(
    type: Int,
    h: Float,
    bodyPath: Path,
    stemFillPath: Path,
    stemAxisPath: Path,
) {
    when (type) {
        0 -> buildCapitalScrollGlyph(h, bodyPath, stemFillPath, stemAxisPath)
        1 -> buildSilmeFlameGlyph(h, bodyPath, stemFillPath, stemAxisPath)
        2 -> buildTincoLanceGlyph(h, bodyPath, stemFillPath, stemAxisPath)
        3 -> buildAndoDoubleArchGlyph(h, bodyPath, stemFillPath, stemAxisPath)
        4 -> buildParmaLoopGlyph(h, bodyPath, stemFillPath, stemAxisPath)
        5 -> buildSuleFlourishGlyph(h, bodyPath, stemFillPath, stemAxisPath)
        6 -> buildRomenWaveGlyph(h, bodyPath, stemFillPath, stemAxisPath)
        7 -> buildLambeHangingGlyph(h, bodyPath, stemFillPath, stemAxisPath)
        8 -> buildCalmaNeedleGlyph(h, bodyPath, stemFillPath, stemAxisPath)
        else -> buildTerminalFlourishGlyph(h, bodyPath, stemFillPath, stemAxisPath)
    }
}

private fun addTaperedNeedle(
    stemFillPath: Path,
    stemAxisPath: Path,
    shoulder: Offset,
    tip: Offset,
    baseHalfWidth: Float,
) {
    val dx = tip.x - shoulder.x
    val dy = tip.y - shoulder.y
    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len

    val midX = shoulder.x + dx * 0.45f + nx * baseHalfWidth * 0.35f
    val midY = shoulder.y + dy * 0.45f + ny * baseHalfWidth * 0.35f

    stemAxisPath.moveTo(shoulder.x, shoulder.y)
    stemAxisPath.quadraticTo(midX, midY, tip.x, tip.y)

    stemFillPath.moveTo(shoulder.x + nx * baseHalfWidth, shoulder.y + ny * baseHalfWidth)
    stemFillPath.quadraticTo(
        midX + nx * baseHalfWidth * 0.45f,
        midY + ny * baseHalfWidth * 0.45f,
        tip.x,
        tip.y,
    )
    stemFillPath.quadraticTo(
        midX - nx * baseHalfWidth * 0.45f,
        midY - ny * baseHalfWidth * 0.45f,
        shoulder.x - nx * baseHalfWidth,
        shoulder.y - ny * baseHalfWidth,
    )
    stemFillPath.close()
}

private fun buildCapitalScrollGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.34f * h, -0.34f * h)
    body.cubicTo(-0.18f * h, -0.58f * h, 0.24f * h, -0.54f * h, 0.26f * h, -0.22f * h)
    body.cubicTo(0.28f * h, 0.08f * h, -0.06f * h, 0.24f * h, -0.22f * h, 0.08f * h)
    body.cubicTo(-0.32f * h, -0.04f * h, -0.14f * h, -0.24f * h, 0.08f * h, -0.14f * h)
    body.moveTo(0.14f * h, -0.08f * h)
    body.quadraticTo(0.34f * h, 0.04f * h, 0.48f * h, -0.08f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(0.08f * h, -0.10f * h),
        tip = Offset(-0.50f * h, 0.90f * h),
        baseHalfWidth = 0.078f * h,
    )
}

private fun buildSilmeFlameGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.44f * h, -0.04f * h)
    body.cubicTo(-0.20f * h, -0.38f * h, 0.28f * h, -0.36f * h, 0.24f * h, 0.02f * h)
    body.cubicTo(0.20f * h, 0.28f * h, -0.12f * h, 0.30f * h, -0.10f * h, 0.08f * h)
    body.quadraticTo(0.16f * h, 0.22f * h, 0.46f * h, -0.06f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(0.22f * h, -0.24f * h),
        tip = Offset(-0.42f * h, 0.84f * h),
        baseHalfWidth = 0.068f * h,
    )
}

private fun buildTincoLanceGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.46f * h, -0.06f * h)
    body.quadraticTo(-0.22f * h, -0.22f * h, -0.04f * h, -0.14f * h)
    body.cubicTo(0.28f * h, -0.26f * h, 0.40f * h, 0.14f * h, 0.12f * h, 0.22f * h)
    body.quadraticTo(0.28f * h, 0.14f * h, 0.48f * h, -0.04f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(0.10f * h, -0.30f * h),
        tip = Offset(-0.52f * h, 0.94f * h),
        baseHalfWidth = 0.075f * h,
    )
}

private fun buildAndoDoubleArchGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.46f * h, -0.04f * h)
    body.cubicTo(-0.24f * h, -0.30f * h, 0.04f * h, -0.28f * h, -0.02f * h, 0.12f * h)
    body.moveTo(-0.02f * h, -0.08f * h)
    body.cubicTo(0.16f * h, -0.30f * h, 0.42f * h, -0.18f * h, 0.30f * h, 0.14f * h)
    body.quadraticTo(0.38f * h, 0.10f * h, 0.48f * h, -0.06f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(-0.18f * h, -0.22f * h),
        tip = Offset(-0.66f * h, 0.88f * h),
        baseHalfWidth = 0.072f * h,
    )
}

private fun buildParmaLoopGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.44f * h, -0.06f * h)
    body.quadraticTo(-0.14f * h, -0.26f * h, 0.16f * h, -0.20f * h)
    body.cubicTo(0.42f * h, -0.14f * h, 0.36f * h, 0.24f * h, 0.02f * h, 0.18f * h)
    body.quadraticTo(-0.16f * h, 0.14f * h, -0.06f * h, -0.10f * h)
    body.moveTo(0.28f * h, 0.06f * h)
    body.quadraticTo(0.38f * h, 0.08f * h, 0.48f * h, -0.06f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(0.02f * h, -0.22f * h),
        tip = Offset(-0.50f * h, 0.90f * h),
        baseHalfWidth = 0.072f * h,
    )
}

private fun buildSuleFlourishGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.46f * h, -0.06f * h)
    body.cubicTo(-0.14f * h, -0.18f * h, 0.04f * h, -0.52f * h, 0.32f * h, -0.44f * h)
    body.cubicTo(0.42f * h, -0.40f * h, 0.34f * h, -0.18f * h, 0.14f * h, -0.16f * h)
    body.cubicTo(0.36f * h, -0.08f * h, 0.34f * h, 0.22f * h, 0.08f * h, 0.20f * h)
    body.quadraticTo(0.30f * h, 0.14f * h, 0.48f * h, -0.04f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(0.16f * h, -0.34f * h),
        tip = Offset(-0.48f * h, 0.88f * h),
        baseHalfWidth = 0.072f * h,
    )
}

private fun buildRomenWaveGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.46f * h, -0.04f * h)
    body.cubicTo(-0.18f * h, -0.34f * h, 0.22f * h, -0.32f * h, 0.24f * h, -0.04f * h)
    body.cubicTo(0.26f * h, 0.22f * h, -0.06f * h, 0.44f * h, -0.26f * h, 0.36f * h)
    body.moveTo(0.20f * h, 0.04f * h)
    body.quadraticTo(0.34f * h, 0.12f * h, 0.48f * h, -0.06f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(-0.14f * h, 0.28f * h),
        tip = Offset(-0.46f * h, 0.78f * h),
        baseHalfWidth = 0.056f * h,
    )
}

private fun buildLambeHangingGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.46f * h, -0.06f * h)
    body.cubicTo(-0.18f * h, -0.36f * h, 0.34f * h, -0.30f * h, 0.26f * h, 0.04f * h)
    body.cubicTo(0.18f * h, 0.34f * h, -0.14f * h, 0.50f * h, -0.28f * h, 0.34f * h)
    body.cubicTo(-0.34f * h, 0.22f * h, -0.10f * h, 0.14f * h, 0.10f * h, 0.14f * h)
    body.quadraticTo(0.30f * h, 0.12f * h, 0.48f * h, -0.04f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(0.06f * h, -0.22f * h),
        tip = Offset(-0.42f * h, 0.80f * h),
        baseHalfWidth = 0.060f * h,
    )
}

private fun buildCalmaNeedleGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.46f * h, -0.06f * h)
    body.quadraticTo(-0.24f * h, 0.24f * h, 0.10f * h, 0.16f * h)
    body.cubicTo(0.26f * h, 0.10f * h, 0.30f * h, -0.22f * h, 0.04f * h, -0.24f * h)
    body.cubicTo(-0.18f * h, -0.24f * h, -0.24f * h, 0.04f * h, -0.04f * h, 0.12f * h)
    body.moveTo(0.24f * h, -0.06f * h)
    body.quadraticTo(0.36f * h, 0.02f * h, 0.48f * h, -0.06f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(0.24f * h, -0.28f * h),
        tip = Offset(-0.44f * h, 0.90f * h),
        baseHalfWidth = 0.072f * h,
    )
}

private fun buildTerminalFlourishGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    body.moveTo(-0.46f * h, -0.06f * h)
    body.cubicTo(-0.16f * h, -0.32f * h, 0.22f * h, -0.30f * h, 0.34f * h, -0.06f * h)
    body.cubicTo(0.46f * h, 0.18f * h, 0.20f * h, 0.42f * h, -0.02f * h, 0.26f * h)
    body.cubicTo(-0.12f * h, 0.18f * h, 0.04f * h, 0.02f * h, 0.18f * h, 0.08f * h)

    addTaperedNeedle(
        stemFillPath = stemFill,
        stemAxisPath = stemAxis,
        shoulder = Offset(-0.08f * h, -0.20f * h),
        tip = Offset(-0.48f * h, 0.82f * h),
        baseHalfWidth = 0.064f * h,
    )
}
