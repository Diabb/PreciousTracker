package com.diabb.precioustracker.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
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

/**
 * Dessine l'inscription elfique de l'Anneau Unique (Tengwar italique à longues hampes
 * effilées vers le centre et signes diacritiques tehtar) directement comme cadran de
 * progression : aucune barre — ce sont les runes elles-mêmes qui s'embrasent
 * progressivement au fil du temps de port.
 */
internal fun DrawScope.drawElvishRingDial(
    center: Offset,
    glyphRadius: Float,
    progress: Float,
    palette: RuneFirePalette,
) {
    val glyphHeight = (glyphRadius * 0.122f).coerceIn(9.8.dp.toPx(), 12.6.dp.toPx())
    val bodyStroke = (glyphHeight * 0.132f).coerceIn(1.30.dp.toPx(), 1.75.dp.toPx())

    val styles = RuneStrokeStyles(
        body = Stroke(width = bodyStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        innerAura = Stroke(width = bodyStroke * 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        outerBloom = Stroke(width = bodyStroke * 4.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        stemAura = Stroke(width = bodyStroke * 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        stemBloom = Stroke(width = bodyStroke * 3.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        tehtaStroke = Stroke(width = (bodyStroke * 0.72f).coerceAtLeast(0.85.dp.toPx()), cap = StrokeCap.Round),
    )

    val bodyPath = Path()
    val stemFillPath = Path()
    val stemAxisPath = Path()

    drawVerseHalf(
        slots = LEFT_VERSE_SLOTS,
        arcStartDeg = LEFT_ARC_START_DEG,
        arcEndDeg = LEFT_ARC_END_DEG,
        fractionOffset = 0f,
        center = center,
        glyphRadius = glyphRadius,
        glyphHeight = glyphHeight,
        progress = progress,
        palette = palette,
        styles = styles,
        bodyPath = bodyPath,
        stemFillPath = stemFillPath,
        stemAxisPath = stemAxisPath,
    )

    drawVerseHalf(
        slots = RIGHT_VERSE_SLOTS,
        arcStartDeg = RIGHT_ARC_START_DEG,
        arcEndDeg = RIGHT_ARC_END_DEG,
        fractionOffset = 0.5f,
        center = center,
        glyphRadius = glyphRadius,
        glyphHeight = glyphHeight,
        progress = progress,
        palette = palette,
        styles = styles,
        bodyPath = bodyPath,
        stemFillPath = stemFillPath,
        stemAxisPath = stemAxisPath,
    )
}

private data class RuneStrokeStyles(
    val body: Stroke,
    val innerAura: Stroke,
    val outerBloom: Stroke,
    val stemAura: Stroke,
    val stemBloom: Stroke,
    val tehtaStroke: Stroke,
)

@Suppress("LongParameterList")
private fun DrawScope.drawVerseHalf(
    slots: IntArray,
    arcStartDeg: Float,
    arcEndDeg: Float,
    fractionOffset: Float,
    center: Offset,
    glyphRadius: Float,
    glyphHeight: Float,
    progress: Float,
    palette: RuneFirePalette,
    styles: RuneStrokeStyles,
    bodyPath: Path,
    stemFillPath: Path,
    stemAxisPath: Path,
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

        val globalFraction = fractionOffset + localT * 0.5f
        val ignition = computeRuneIgnition(globalFraction, progress)
        val isLeadingFlame = progress > 0.005f && progress < 0.995f && ignition in 0.12f..0.96f

        bodyPath.reset()
        stemFillPath.reset()
        stemAxisPath.reset()
        buildElvishGlyph(
            type = glyphType,
            h = glyphHeight,
            bodyPath = bodyPath,
            stemFillPath = stemFillPath,
            stemAxisPath = stemAxisPath,
        )

        withTransform({
            translate(left = gx, top = gy)
            rotate(degrees = angleDeg + RIGHT_ANGLE_DEG, pivot = Offset.Zero)
        }) {
            renderGlyphWithFire(
                glyphType = glyphType,
                h = glyphHeight,
                ignition = ignition,
                isLeadingFlame = isLeadingFlame,
                palette = palette,
                styles = styles,
                bodyPath = bodyPath,
                stemFillPath = stemFillPath,
                stemAxisPath = stemAxisPath,
            )
        }
    }
}

private fun computeRuneIgnition(glyphFraction: Float, progress: Float): Float = when {
    progress <= 0.001f -> 0f
    progress >= 0.999f -> 1f
    else -> ((progress - glyphFraction) / FLAME_WAVE_WINDOW + 0.45f).coerceIn(0f, 1f)
}

@Suppress("LongParameterList")
private fun DrawScope.renderGlyphWithFire(
    glyphType: Int,
    h: Float,
    ignition: Float,
    isLeadingFlame: Boolean,
    palette: RuneFirePalette,
    styles: RuneStrokeStyles,
    bodyPath: Path,
    stemFillPath: Path,
    stemAxisPath: Path,
) {
    val coreColor = lerp(palette.dormant, palette.core, ignition)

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

        // Wide fiery outer bloom
        drawPath(path = bodyPath, color = bloomColor, style = styles.outerBloom)
        if (!stemAxisPath.isEmpty) {
            drawPath(path = stemAxisPath, color = bloomColor, style = styles.stemBloom)
        }
        // Bright molten inner aura
        drawPath(path = bodyPath, color = innerColor, style = styles.innerAura)
        if (!stemAxisPath.isEmpty) {
            drawPath(path = stemAxisPath, color = innerColor, style = styles.stemAura)
        }
    }

    // Razor-sharp calligraphic body & tapered needle stems
    drawPath(path = bodyPath, color = coreColor, style = styles.body)
    if (!stemFillPath.isEmpty) {
        drawPath(path = stemFillPath, color = coreColor, style = Fill)
    }

    drawTehtaMarks(
        glyphType = glyphType,
        h = h,
        color = coreColor,
        glowColor = if (ignition > 0.04f && palette.hasFireGlow) {
            palette.innerFire.copy(alpha = 0.42f * ignition)
        } else {
            Color.Transparent
        },
        stroke = styles.tehtaStroke,
    )
}

private fun DrawScope.drawTehtaMarks(
    glyphType: Int,
    h: Float,
    color: Color,
    glowColor: Color,
    stroke: Stroke,
) {
    val dotR = (h * 0.062f).coerceAtLeast(0.75.dp.toPx())
    when (glyphType) {
        // Classic triple-dot pyramid ("a" tehta)
        0, 3, 6 -> {
            val dots = arrayOf(
                Offset(0.06f * h, -0.58f * h),
                Offset(-0.13f * h, -0.44f * h),
                Offset(0.23f * h, -0.44f * h),
            )
            for (pt in dots) {
                if (glowColor != Color.Transparent) {
                    drawCircle(color = glowColor, radius = dotR * 2.2f, center = pt)
                }
                drawCircle(color = color, radius = dotR, center = pt)
            }
        }
        // Double acute flame flicks (prominent in the Ring inscription)
        1, 4, 7 -> {
            val p1Start = Offset(-0.08f * h, -0.48f * h)
            val p1End = Offset(0.06f * h, -0.62f * h)
            val p2Start = Offset(0.10f * h, -0.44f * h)
            val p2End = Offset(0.24f * h, -0.58f * h)
            drawLine(color = color, start = p1Start, end = p1End, strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color = color, start = p2Start, end = p2End, strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        // Single bright vowel dot / curl above
        2, 5 -> {
            val pt = Offset(0.10f * h, -0.52f * h)
            if (glowColor != Color.Transparent) {
                drawCircle(color = glowColor, radius = dotR * 2.2f, center = pt)
            }
            drawCircle(color = color, radius = dotR, center = pt)
        }
        else -> Unit
    }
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

/**
 * Adds a sleek calligraphic needle stem tapering from a bold shoulder to a razor point
 * sweeping inward toward the center of the watch face (matching Tolkien's One Ring script).
 */
private fun addTaperedNeedle(
    stemFillPath: Path,
    stemAxisPath: Path,
    shoulder: Offset,
    tip: Offset,
    baseHalfWidth: Float,
) {
    val dx = tip.x - shoulder.x
    val dy = tip.y - shoulder.y
    val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len

    // Slight graceful S-bow midpoint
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

// 0: Ornate curled Ring-verse initial spiral ("Ash" / "Agh") + sweeping inward quill
private fun buildCapitalScrollGlyph(
    h: Float,
    body: Path,
    stemFill: Path,
    stemAxis: Path,
) {
    // Dramatic upper spiral curl
    body.moveTo(-0.34f * h, -0.34f * h)
    body.cubicTo(-0.18f * h, -0.58f * h, 0.24f * h, -0.54f * h, 0.26f * h, -0.22f * h)
    body.cubicTo(0.28f * h, 0.08f * h, -0.06f * h, 0.24f * h, -0.22f * h, 0.08f * h)
    body.cubicTo(-0.32f * h, -0.04f * h, -0.14f * h, -0.24f * h, 0.08f * h, -0.14f * h)
    // Flowing cursive exit into next rune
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

// 1: Silme-inspired curved flame hook + long diagonal lance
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

// 2: Tinco-inspired tall slanted lance + crisp cursive forward arch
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

// 3: Iconic Tengwar double-arch (Ando / Umbar) with dramatic long inward stem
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

// 4: Parma-inspired closed italic bowl + sharp inward quill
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

// 5: Súle-inspired soaring upper flourish + inward diagonal needle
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

// 6: Rómen-inspired cursive wave sweeping into an inward-curled tail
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

// 7: Lambe-inspired graceful wide hanging cursive loop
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

// 8: Calma-inspired reversed italic bowl + razor needle stem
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

// 9: Graceful Ring-verse closing scroll flourish + subtle trailing stem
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
