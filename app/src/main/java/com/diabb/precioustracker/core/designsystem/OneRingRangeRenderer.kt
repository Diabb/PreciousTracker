package com.diabb.precioustracker.core.designsystem

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import androidx.compose.runtime.Immutable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Original range-dial motto encoded for Tengwar Annatar Italic (tngani.ttf, Dan Smith layout):
// "Neither too long nor too brief, the Ring keeps its appointed hour."
// Repeated twice around the full 360-degree ring so textScaleX stays near 1.0 (preserving true
// Tengwar italic calligraphic proportions without horizontal stretching).
private const val RANGE_DIAL_MOTTO =
    "5lF46R 1~M jb^ 56Y 1~M w7~Be= 4`V 7b% z~Vq8 1T8 qElH512\$ 9.H6="
private const val RANGE_DIAL_INSCRIPTION = "$RANGE_DIAL_MOTTO  $RANGE_DIAL_MOTTO"

private const val FULL_CIRCLE_DEG = 360.0
private const val FULL_CIRCLE_DEG_F = 360f
private const val RING_START_TOP_DEG = -90f
private const val RING_FULL_SWEEP_DEG = 359.5f
private const val RING_ARC_FILL_RATIO = 0.96f
private const val RING_INSET_RATIO = 0.056f
private const val RING_BAND_RATIO = 0.062f
private const val RUNE_TEXT_SIZE_RATIO = 0.054f
private const val RUNE_V_OFFSET_RATIO = 0.27f
private const val MIN_RUNE_TEXT_SIZE_PX = 15f

private const val HOURS_ON_RING = 24
private const val CARDINAL_HOUR_STEP = 6
private const val RIM_STROKE_RATIO = 0.0035f
private const val FEATHER_RIM_STROKE_RATIO = 0.0055f
private const val FEATHER_INNER_RIM_RATIO = 0.0032f
private const val RIM_GLOW_STROKE_RATIO = 0.009f
private const val OVERLAP_RIM_STROKE_RATIO = 0.0042f
private const val OVERLAP_GLOW_STROKE_RATIO = 0.0085f
private const val TICK_LENGTH_RATIO = 0.020f
private const val TICK_GAP_RATIO = 0.010f
private const val NOW_EXTEND_RATIO = 0.018f

private const val HANDLE_ACTIVE_GLOW_RATIO = 0.038f
private const val HANDLE_ACTIVE_RADIUS_RATIO = 0.017f
private const val HANDLE_ACTIVE_STROKE_RATIO = 0.007f
private const val HANDLE_INACTIVE_RADIUS_RATIO = 0.013f
private const val HANDLE_INACTIVE_STROKE_RATIO = 0.005f

private const val RIM_GLOW_BLUR_PX = 4.5f
private const val EMBER_BLUR_PX = 8.5f
private const val GLOW_BLUR_PX = 3.5f
private const val HANDLE_BLUR_PX = 10f
private const val OVERLAP_RIM_BLUR_PX = 4.5f
private const val EMBER_STROKE_PX = 1.8f
private const val GLOW_STROKE_PX = 0.8f
private const val FULL_CLIP_THRESHOLD_DEG = 359f
private const val RIM_FEATHER_EDGE_RATIO = 0.12f
private const val MIN_FEATHER_SWEEP_DEG = 2f
private const val FEATHER_STOP_COUNT = 5
private const val STRIPE_TILE_PX = 14
private const val STRIPE_STROKE_PX = 1.8f

// Forged One Ring thermal palette — obsidian bronze, antique gold, dark volcanic ember
private const val BAND_BRONZE_EDGE = 0xFF130E09.toInt()
private const val BAND_BRONZE_CROWN = 0xFF231A10.toInt()
private const val BAND_RIM_OUTER_BRONZE = 0x807A5D35.toInt()
private const val BAND_RIM_INNER_BRONZE = 0x5547351D
private const val TICK_ANTIQUE_BRONZE = 0x8C7D623C.toInt()
private const val RUNE_ENGRAVED_GOLD = 0xA6A68449.toInt()

private const val EXISTING_GOLD_BAND = 0x3EC88E3C
private const val EXISTING_GOLD_RIM = 0xA6E0A44B.toInt()
private const val EXISTING_GOLD_RUNE = 0xFFE8BD70.toInt()

// Add (valid): dark forged umber band + molten One Ring gold runes
private const val FORGE_GOLD_EDGE = 0xB85C2400.toInt()
private const val FORGE_GOLD_CORE_BAND = 0xD8240E00.toInt()
private const val FORGE_GOLD_EMBER = 0xFFD84300.toInt()
private const val FORGE_GOLD_GLOW = 0xFFFF6D00.toInt()
private const val FORGE_GOLD_RUNE_CORE = 0xFFFFF2CC.toInt()
private const val FORGE_GOLD_RIM_GLOW = 0x99FF8F00.toInt()
private const val FORGE_GOLD_FEATHER_RIM = 0xE6FFD180.toInt()
private const val FORGE_GOLD_INNER_RIM = 0x80FF8F00.toInt()
private const val FORGE_GOLD_HANDLE_FILL = 0xFFD84315.toInt()

// Remove / Conflict: deep volcanic bordeaux-obsidian band + crisp incandescent fire runes
private const val LAVA_BAND_DEEP_CORE = 0xE61F0201.toInt()
private const val LAVA_BAND_EMBER_EDGE = 0xBF580702.toInt()
private const val LAVA_EMBER = 0xFFB71C00.toInt()
private const val LAVA_GLOW = 0xFFFF4500.toInt()
private const val LAVA_RUNE_EDGE = 0xFFFF9100.toInt()
private const val LAVA_RUNE_HEART = 0xFFFFF2CE.toInt()
private const val LAVA_RIM_GLOW = 0x99FF3D00.toInt()
private const val LAVA_FEATHER_RIM = 0xE6FFAB40.toInt()
private const val LAVA_INNER_RIM = 0x80FF5722.toInt()
private const val LAVA_HANDLE_FILL = 0xFFB72B08.toInt()

// Subtle overlap texture harmonized with dark ember (drawn beneath the single crisp rune pass)
private const val OVERLAP_STRIPE_COLOR = 0x38FF5252
private const val OVERLAP_RIM_CRIMSON = 0xCCE53935.toInt()
private const val OVERLAP_RIM_GLOW = 0x80C62828.toInt()

private const val WHITE_HOT_GOLD = 0xFFFFF6DC.toInt()
private const val INACTIVE_HANDLE_RIM = 0xD9E6D6BE.toInt()

@Immutable
data class OneRingRangeArc(val startDegrees: Float, val sweepDegrees: Float)

@Immutable
data class OneRingRangeDrawSpec(
    val isRemovePalette: Boolean,
    val existingArcs: List<OneRingRangeArc>,
    val selectionArc: OneRingRangeArc?,
    val overlapArcs: List<OneRingRangeArc>,
    val startHandleDegrees: Float,
    val endHandleDegrees: Float,
    val isStartHandleActive: Boolean,
    val nowMarkerDegrees: Float?,
)

/**
 * Reusable cached Android Canvas renderer for the 24h One Ring range selector.
 *
 * Preserves authentic, undistorted Tengwar Annatar Italic calligraphy (`textScaleX ~ 1.0`) around
 * the full 360-degree forged-bronze ring, keeping backgrounds deep and dark for crisp AMOLED
 * legibility and drawing glowing runes in a single clean pass per selected range.
 */
class OneRingRangeRenderer {
    private val runePath = Path()
    private val sectorPath = Path()
    private val bandAnnulusPath = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val bandRect = RectF()
    private val outerRimRect = RectF()
    private val innerRimRect = RectF()
    private val clipRect = RectF()
    private val rimShaderMatrix = Matrix()

    private val rimGlowBlur = BlurMaskFilter(RIM_GLOW_BLUR_PX, BlurMaskFilter.Blur.NORMAL)
    private val emberBlur = BlurMaskFilter(EMBER_BLUR_PX, BlurMaskFilter.Blur.NORMAL)
    private val glowBlur = BlurMaskFilter(GLOW_BLUR_PX, BlurMaskFilter.Blur.NORMAL)
    private val handleBlur = BlurMaskFilter(HANDLE_BLUR_PX, BlurMaskFilter.Blur.NORMAL)
    private val overlapRimBlur = BlurMaskFilter(OVERLAP_RIM_BLUR_PX, BlurMaskFilter.Blur.NORMAL)

    private val stripeShader: BitmapShader = createDiagonalStripeShader()

    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val stripeBandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        shader = stripeShader
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val rimGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        maskFilter = rimGlowBlur
    }
    private val overlapRimGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        color = OVERLAP_RIM_GLOW
        maskFilter = overlapRimBlur
    }
    private val overlapRimCrispPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        color = OVERLAP_RIM_CRIMSON
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val runeBasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val runeEmberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = EMBER_STROKE_PX
        maskFilter = emberBlur
    }
    private val runeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = GLOW_STROKE_PX
        maskFilter = glowBlur
    }
    private val runeCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val handleGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        maskFilter = handleBlur
    }
    private val handleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val handleRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedTypeface: Typeface? = null
    private var minDim = 0f
    private var cx = 0f
    private var cy = 0f
    private var ringRadius = 0f
    private var bandWidth = 0f
    private var hOffset = 0f
    private var vOffset = 0f

    private var baseBronzeShader: RadialGradient? = null
    private var goldBandShader: RadialGradient? = null
    private var lavaBandShader: RadialGradient? = null
    private var lavaRuneCoreShader: RadialGradient? = null
    private val outerRimShaderCache = FeatheredRimShaderCache()
    private val innerRimShaderCache = FeatheredRimShaderCache()

    fun draw(canvas: Canvas, width: Float, height: Float, typeface: Typeface?, spec: OneRingRangeDrawSpec) {
        if (width <= 0f || height <= 0f) return
        updateGeometryIfNeeded(width, height, typeface)

        drawBaseRing(canvas)
        if (spec.overlapArcs.isEmpty()) {
            drawExistingArcs(canvas, spec.existingArcs)
            spec.selectionArc?.let { arc ->
                drawSelectionBandAndRims(canvas, arc, spec.isRemovePalette)
                drawGlowingRunes(canvas, arc, spec.isRemovePalette)
            }
        } else {
            spec.selectionArc?.let { drawSelectionBandAndRims(canvas, it, isLavaPalette = true) }
            drawExistingArcs(canvas, spec.existingArcs)
            drawOverlapTexture(canvas, spec.overlapArcs)
            // Single crisp pass of incandescent calligraphy over the full selection arc
            spec.selectionArc?.let { drawGlowingRunes(canvas, it, isLavaPalette = true) }
        }
        drawHourTicks(canvas)
        spec.nowMarkerDegrees?.let { drawNowMarker(canvas, it) }
        drawHandles(canvas, spec)
    }

    private fun drawBaseRing(canvas: Canvas) {
        bandPaint.color = Color.WHITE
        bandPaint.shader = baseBronzeShader
        bandPaint.strokeWidth = bandWidth
        canvas.drawArc(bandRect, 0f, FULL_CIRCLE_DEG_F, false, bandPaint)
        bandPaint.shader = null

        rimPaint.shader = null
        rimPaint.strokeWidth = (minDim * RIM_STROKE_RATIO).coerceAtLeast(1f)
        rimPaint.color = BAND_RIM_OUTER_BRONZE
        canvas.drawArc(outerRimRect, 0f, FULL_CIRCLE_DEG_F, false, rimPaint)
        rimPaint.color = BAND_RIM_INNER_BRONZE
        canvas.drawArc(innerRimRect, 0f, FULL_CIRCLE_DEG_F, false, rimPaint)

        runeBasePaint.color = RUNE_ENGRAVED_GOLD
        canvas.drawTextOnPath(RANGE_DIAL_INSCRIPTION, runePath, hOffset, vOffset, runeBasePaint)
    }

    private fun drawExistingArcs(canvas: Canvas, arcs: List<OneRingRangeArc>) {
        if (arcs.isEmpty()) return
        bandPaint.shader = null
        bandPaint.color = EXISTING_GOLD_BAND
        bandPaint.strokeWidth = bandWidth
        rimPaint.shader = null
        rimPaint.color = EXISTING_GOLD_RIM
        rimPaint.strokeWidth = (minDim * RIM_STROKE_RATIO * 1.35f).coerceAtLeast(1.1f)
        runeBasePaint.color = EXISTING_GOLD_RUNE

        arcs.forEach { arc ->
            if (arc.sweepDegrees <= 0f) return@forEach
            canvas.drawArc(bandRect, arc.startDegrees, arc.sweepDegrees, false, bandPaint)
            canvas.drawArc(outerRimRect, arc.startDegrees, arc.sweepDegrees, false, rimPaint)
            withSectorClip(canvas, arc) {
                canvas.drawTextOnPath(RANGE_DIAL_INSCRIPTION, runePath, hOffset, vOffset, runeBasePaint)
            }
        }
    }

    private fun drawSelectionBandAndRims(canvas: Canvas, arc: OneRingRangeArc, isLavaPalette: Boolean) {
        if (arc.sweepDegrees <= 0f) return
        bandPaint.color = Color.WHITE
        bandPaint.shader = if (isLavaPalette) lavaBandShader else goldBandShader
        bandPaint.strokeWidth = bandWidth
        canvas.drawArc(bandRect, arc.startDegrees, arc.sweepDegrees, false, bandPaint)
        bandPaint.shader = null

        // Tight fiery outer edge bloom + feathered molten rims (keeps inner calligraphy clean)
        rimGlowPaint.color = if (isLavaPalette) LAVA_RIM_GLOW else FORGE_GOLD_RIM_GLOW
        rimGlowPaint.strokeWidth = (minDim * RIM_GLOW_STROKE_RATIO).coerceAtLeast(2.4f)
        canvas.drawArc(outerRimRect, arc.startDegrees, arc.sweepDegrees, false, rimGlowPaint)

        drawFeatheredRim(
            canvas = canvas,
            rect = outerRimRect,
            arc = arc,
            color = if (isLavaPalette) LAVA_FEATHER_RIM else FORGE_GOLD_FEATHER_RIM,
            strokeWidth = (minDim * FEATHER_RIM_STROKE_RATIO).coerceAtLeast(1.6f),
            shaderCache = outerRimShaderCache,
        )
        drawFeatheredRim(
            canvas = canvas,
            rect = innerRimRect,
            arc = arc,
            color = if (isLavaPalette) LAVA_INNER_RIM else FORGE_GOLD_INNER_RIM,
            strokeWidth = (minDim * FEATHER_INNER_RIM_RATIO).coerceAtLeast(1.0f),
            shaderCache = innerRimShaderCache,
        )
    }

    private fun drawGlowingRunes(canvas: Canvas, arc: OneRingRangeArc, isLavaPalette: Boolean) {
        if (arc.sweepDegrees <= 0f) return
        if (isLavaPalette) {
            runeEmberPaint.color = LAVA_EMBER
            runeGlowPaint.color = LAVA_GLOW
            runeCorePaint.color = LAVA_RUNE_HEART
            runeCorePaint.shader = lavaRuneCoreShader
        } else {
            runeEmberPaint.color = FORGE_GOLD_EMBER
            runeGlowPaint.color = FORGE_GOLD_GLOW
            runeCorePaint.color = FORGE_GOLD_RUNE_CORE
            runeCorePaint.shader = null
        }
        withSectorClip(canvas, arc) {
            canvas.drawTextOnPath(RANGE_DIAL_INSCRIPTION, runePath, hOffset, vOffset, runeEmberPaint)
            canvas.drawTextOnPath(RANGE_DIAL_INSCRIPTION, runePath, hOffset, vOffset, runeGlowPaint)
            canvas.drawTextOnPath(RANGE_DIAL_INSCRIPTION, runePath, hOffset, vOffset, runeCorePaint)
        }
        runeCorePaint.shader = null
    }

    private fun drawFeatheredRim(canvas: Canvas, rect: RectF, arc: OneRingRangeArc, color: Int, strokeWidth: Float, shaderCache: FeatheredRimShaderCache) {
        rimPaint.strokeWidth = strokeWidth
        if (arc.sweepDegrees < MIN_FEATHER_SWEEP_DEG || arc.sweepDegrees >= FULL_CLIP_THRESHOLD_DEG) {
            rimPaint.shader = null
            rimPaint.color = color
            canvas.drawArc(rect, arc.startDegrees, arc.sweepDegrees, false, rimPaint)
            return
        }
        val shader = shaderCache.obtain(cx, cy, arc.sweepDegrees, color)
        rimShaderMatrix.setRotate(arc.startDegrees, cx, cy)
        shader.setLocalMatrix(rimShaderMatrix)
        rimPaint.color = Color.WHITE
        rimPaint.shader = shader
        canvas.drawArc(rect, arc.startDegrees, arc.sweepDegrees, false, rimPaint)
        rimPaint.shader = null
    }

    private class FeatheredRimShaderCache {
        private val colors = IntArray(FEATHER_STOP_COUNT)
        private val stops = FloatArray(FEATHER_STOP_COUNT)
        private var cachedCx = Float.NaN
        private var cachedCy = Float.NaN
        private var cachedSweep = Float.NaN
        private var cachedColor = 0
        private var shader: SweepGradient? = null

        fun obtain(cx: Float, cy: Float, sweepDegrees: Float, color: Int): SweepGradient {
            val current = shader
            if (current != null && matches(cx, cy, sweepDegrees, color)) {
                return current
            }
            val sweepFrac = (sweepDegrees / FULL_CIRCLE_DEG_F).coerceIn(0.01f, 0.99f)
            val edgeSpan = (sweepFrac * RIM_FEATHER_EDGE_RATIO).coerceAtLeast(0.004f)
            val transparent = color and 0x00FFFFFF
            colors[0] = transparent
            colors[1] = color
            colors[2] = color
            colors[3] = transparent
            colors[4] = transparent
            stops[0] = 0f
            stops[1] = edgeSpan
            stops[2] = (sweepFrac - edgeSpan).coerceAtLeast(edgeSpan)
            stops[3] = sweepFrac
            stops[4] = 1f
            return SweepGradient(cx, cy, colors, stops).also {
                shader = it
                cachedCx = cx
                cachedCy = cy
                cachedSweep = sweepDegrees
                cachedColor = color
            }
        }

        private fun matches(cx: Float, cy: Float, sweepDegrees: Float, color: Int): Boolean =
            cachedCx == cx && cachedCy == cy && cachedSweep == sweepDegrees && cachedColor == color
    }

    private fun drawOverlapTexture(canvas: Canvas, overlapArcs: List<OneRingRangeArc>) {
        stripeBandPaint.strokeWidth = bandWidth
        overlapRimGlowPaint.strokeWidth = (minDim * OVERLAP_GLOW_STROKE_RATIO).coerceAtLeast(2.2f)
        overlapRimCrispPaint.strokeWidth = (minDim * OVERLAP_RIM_STROKE_RATIO).coerceAtLeast(1.1f)

        overlapArcs.forEach { arc ->
            if (arc.sweepDegrees <= 0f) return@forEach
            canvas.drawArc(bandRect, arc.startDegrees, arc.sweepDegrees, false, stripeBandPaint)
            canvas.withClip(bandAnnulusPath) {
                canvas.drawArc(outerRimRect, arc.startDegrees, arc.sweepDegrees, false, overlapRimGlowPaint)
                canvas.drawArc(innerRimRect, arc.startDegrees, arc.sweepDegrees, false, overlapRimGlowPaint)
            }
            canvas.drawArc(outerRimRect, arc.startDegrees, arc.sweepDegrees, false, overlapRimCrispPaint)
            canvas.drawArc(innerRimRect, arc.startDegrees, arc.sweepDegrees, false, overlapRimCrispPaint)
        }
    }

    private fun drawHourTicks(canvas: Canvas) {
        tickPaint.color = TICK_ANTIQUE_BRONZE
        tickPaint.strokeWidth = (minDim * RIM_STROKE_RATIO).coerceAtLeast(1f)
        val outerR = ringRadius - bandWidth / 2f - minDim * TICK_GAP_RATIO
        val innerR = outerR - minDim * TICK_LENGTH_RATIO
        for (hour in 0 until HOURS_ON_RING) {
            if (hour % CARDINAL_HOUR_STEP == 0) continue
            val rad = Math.toRadians(hour * (FULL_CIRCLE_DEG / HOURS_ON_RING) + RING_START_TOP_DEG)
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()
            canvas.drawLine(
                cx + cosR * innerR,
                cy + sinR * innerR,
                cx + cosR * outerR,
                cy + sinR * outerR,
                tickPaint,
            )
        }
    }

    private fun drawNowMarker(canvas: Canvas, degrees: Float) {
        val rad = Math.toRadians(degrees.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val extend = minDim * NOW_EXTEND_RATIO
        val innerR = ringRadius - bandWidth / 2f - extend * 1.15f
        val outerR = ringRadius + bandWidth / 2f + extend * 0.9f

        tickPaint.color = WHITE_HOT_GOLD
        tickPaint.strokeWidth = (minDim * FEATHER_INNER_RIM_RATIO * 1.4f).coerceAtLeast(2f)
        canvas.drawLine(
            cx + cosR * innerR,
            cy + sinR * innerR,
            cx + cosR * outerR,
            cy + sinR * outerR,
            tickPaint,
        )
    }

    private fun drawHandles(canvas: Canvas, spec: OneRingRangeDrawSpec) {
        val glowColor = if (spec.isRemovePalette) LAVA_GLOW else FORGE_GOLD_GLOW
        val fillColor = if (spec.isRemovePalette) LAVA_HANDLE_FILL else FORGE_GOLD_HANDLE_FILL
        val inactiveDeg = if (spec.isStartHandleActive) spec.endHandleDegrees else spec.startHandleDegrees
        val activeDeg = if (spec.isStartHandleActive) spec.startHandleDegrees else spec.endHandleDegrees

        drawSingleHandle(canvas, inactiveDeg, isActive = false, glowColor = glowColor, fillColor = fillColor)
        drawSingleHandle(canvas, activeDeg, isActive = true, glowColor = glowColor, fillColor = fillColor)
    }

    private fun drawSingleHandle(canvas: Canvas, degrees: Float, isActive: Boolean, glowColor: Int, fillColor: Int) {
        val rad = Math.toRadians(degrees.toDouble())
        val px = cx + cos(rad).toFloat() * ringRadius
        val py = cy + sin(rad).toFloat() * ringRadius
        if (isActive) {
            handleGlowPaint.color = glowColor
            canvas.drawCircle(px, py, minDim * HANDLE_ACTIVE_GLOW_RATIO, handleGlowPaint)
            val radius = minDim * HANDLE_ACTIVE_RADIUS_RATIO
            handleFillPaint.color = fillColor
            canvas.drawCircle(px, py, radius, handleFillPaint)
            handleRingPaint.color = WHITE_HOT_GOLD
            handleRingPaint.strokeWidth = (minDim * HANDLE_ACTIVE_STROKE_RATIO).coerceAtLeast(2.4f)
            canvas.drawCircle(px, py, radius, handleRingPaint)
        } else {
            val radius = minDim * HANDLE_INACTIVE_RADIUS_RATIO
            handleFillPaint.color = fillColor
            canvas.drawCircle(px, py, radius, handleFillPaint)
            handleRingPaint.color = INACTIVE_HANDLE_RIM
            handleRingPaint.strokeWidth = (minDim * HANDLE_INACTIVE_STROKE_RATIO).coerceAtLeast(1.7f)
            canvas.drawCircle(px, py, radius, handleRingPaint)
        }
    }

    private inline fun withSectorClip(canvas: Canvas, arc: OneRingRangeArc, block: () -> Unit) {
        if (arc.sweepDegrees >= FULL_CLIP_THRESHOLD_DEG) {
            block()
            return
        }
        sectorPath.rewind()
        sectorPath.moveTo(cx, cy)
        sectorPath.arcTo(clipRect, arc.startDegrees, arc.sweepDegrees, false)
        sectorPath.close()
        canvas.withClip(sectorPath) {
            block()
        }
    }

    private fun updateGeometryIfNeeded(width: Float, height: Float, typeface: Typeface?) {
        if (cachedWidth == width && cachedHeight == height && cachedTypeface == typeface) return
        cachedWidth = width
        cachedHeight = height
        cachedTypeface = typeface

        minDim = minOf(width, height)
        cx = width / 2f
        cy = height / 2f
        bandWidth = minDim * RING_BAND_RATIO
        ringRadius = ((minDim / 2f) - (minDim * RING_INSET_RATIO)).coerceAtLeast(1f)

        bandRect.set(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
        val outerR = ringRadius + bandWidth / 2f
        val innerR = (ringRadius - bandWidth / 2f).coerceAtLeast(1f)
        outerRimRect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        innerRimRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
        clipRect.set(cx - minDim, cy - minDim, cx + minDim, cy + minDim)

        bandAnnulusPath.rewind()
        bandAnnulusPath.addCircle(cx, cy, outerR, Path.Direction.CW)
        bandAnnulusPath.addCircle(cx, cy, innerR, Path.Direction.CCW)

        val innerStop = (innerR / outerR).coerceIn(0f, 0.98f)
        val midStop = (ringRadius / outerR).coerceIn(innerStop + 0.005f, 0.99f)
        baseBronzeShader = RadialGradient(
            cx,
            cy,
            outerR,
            intArrayOf(BAND_BRONZE_EDGE, BAND_BRONZE_CROWN, BAND_BRONZE_EDGE),
            floatArrayOf(innerStop, midStop, 1f),
            Shader.TileMode.CLAMP,
        )
        goldBandShader = RadialGradient(
            cx,
            cy,
            outerR,
            intArrayOf(FORGE_GOLD_EDGE, FORGE_GOLD_CORE_BAND, FORGE_GOLD_EDGE),
            floatArrayOf(innerStop, midStop, 1f),
            Shader.TileMode.CLAMP,
        )
        lavaBandShader = RadialGradient(
            cx,
            cy,
            outerR,
            intArrayOf(LAVA_BAND_EMBER_EDGE, LAVA_BAND_DEEP_CORE, LAVA_BAND_EMBER_EDGE),
            floatArrayOf(innerStop, midStop, 1f),
            Shader.TileMode.CLAMP,
        )
        lavaRuneCoreShader = RadialGradient(
            cx,
            cy,
            outerR,
            intArrayOf(LAVA_RUNE_EDGE, LAVA_RUNE_HEART, LAVA_RUNE_EDGE),
            floatArrayOf(innerStop, midStop, 1f),
            Shader.TileMode.CLAMP,
        )

        runePath.rewind()
        runePath.addArc(bandRect, RING_START_TOP_DEG, RING_FULL_SWEEP_DEG)

        val textSize = (minDim * RUNE_TEXT_SIZE_RATIO).coerceAtLeast(MIN_RUNE_TEXT_SIZE_PX)
        val resolvedTypeface = typeface ?: Typeface.SERIF
        runeBasePaint.typeface = resolvedTypeface
        runeBasePaint.textSize = textSize
        runeBasePaint.textScaleX = 1f

        val arcLength = (2.0 * PI * ringRadius * (RING_FULL_SWEEP_DEG / FULL_CIRCLE_DEG)).toFloat()
        val targetWidth = arcLength * RING_ARC_FILL_RATIO
        val measuredWidth = runeBasePaint.measureText(RANGE_DIAL_INSCRIPTION)
        val fittedScaleX = if (measuredWidth > 0f) targetWidth / measuredWidth else 1f

        listOf(runeBasePaint, runeEmberPaint, runeGlowPaint, runeCorePaint).forEach { paint ->
            paint.typeface = resolvedTypeface
            paint.textSize = textSize
            paint.textScaleX = fittedScaleX
        }
        hOffset = (arcLength - targetWidth) / 2f
        vOffset = textSize * RUNE_V_OFFSET_RATIO
    }

    private fun createDiagonalStripeShader(): BitmapShader {
        val tile = createBitmap(STRIPE_TILE_PX, STRIPE_TILE_PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(tile)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = OVERLAP_STRIPE_COLOR
            strokeWidth = STRIPE_STROKE_PX
            style = Paint.Style.STROKE
        }
        val s = STRIPE_TILE_PX.toFloat()
        c.drawLine(0f, s, s, 0f, p)
        c.drawLine(-s / 2f, s / 2f, s / 2f, -s / 2f, p)
        c.drawLine(s / 2f, s * 1.5f, s * 1.5f, s / 2f, p)
        return BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
}
