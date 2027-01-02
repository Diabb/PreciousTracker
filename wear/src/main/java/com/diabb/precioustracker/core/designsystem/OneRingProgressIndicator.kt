package com.diabb.precioustracker.core.designsystem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.domain.WearStatus
import com.diabb.precioustracker.shared.domain.OneRingTokens
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.roundToInt
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor

private const val ONE_RING_INSCRIPTION = OneRingTokens.INSCRIPTION

private const val TRACKER_ARC_START_ANGLE = 130f
private const val TRACKER_ARC_SWEEP_ANGLE = 280f
private const val TRACKER_ARC_FILL_RATIO = OneRingTokens.ARC_FILL_RATIO
private const val TRACKER_RING_INSET_RATIO = 0.090f
private const val TRACKER_TEXT_SIZE_RATIO = 0.062f
private const val TRACKER_V_OFFSET_RATIO = 0.22f

private const val TILE_ARC_START_ANGLE = OneRingTokens.FULL_CIRCLE_START_ANGLE
private const val TILE_ARC_SWEEP_ANGLE = OneRingTokens.FULL_CIRCLE_SWEEP_ANGLE
private const val TILE_ARC_FILL_RATIO = OneRingTokens.ARC_FILL_RATIO
private const val TILE_RING_INSET_RATIO = OneRingTokens.FULL_CIRCLE_INSET_RATIO
private const val TILE_TEXT_SIZE_RATIO = OneRingTokens.FULL_CIRCLE_TEXT_SIZE_RATIO
private const val TILE_V_OFFSET_RATIO = OneRingTokens.FULL_CIRCLE_V_OFFSET_RATIO

private const val EMBER_BLUR_RADIUS_PX = OneRingTokens.EMBER_BLUR_RADIUS_PX
private const val GLOW_BLUR_RADIUS_PX = OneRingTokens.GLOW_BLUR_RADIUS_PX
private const val EMBER_STROKE_WIDTH_PX = OneRingTokens.EMBER_STROKE_WIDTH_PX
private const val GLOW_STROKE_WIDTH_PX = OneRingTokens.GLOW_STROKE_WIDTH_PX
private const val SHADER_LEFT_MARGIN_DEG = 6f
private const val FULL_ARC_MARGIN_THRESHOLD_DEG = 355f
private const val CORE_FEATHER_DEG = OneRingTokens.CORE_FEATHER_DEG
private const val GLOW_FEATHER_DEG = OneRingTokens.GLOW_FEATHER_DEG
private const val EMBER_FEATHER_DEG = OneRingTokens.EMBER_FEATHER_DEG
private const val SOFT_FEATHER_DEG = OneRingTokens.SOFT_FEATHER_DEG
private const val MIN_ACTIVE_FRAC = 0.01f
private const val MAX_ACTIVE_FRAC = 0.992f
private const val MAX_FEATHER_END_FRAC = 0.998f
private const val MIN_FEATHER_SPAN = 0.006f
private const val FEATHER_STEP_1_RATIO = 0.30f
private const val FEATHER_STEP_2_RATIO = 0.65f
private const val SINGLE_FEATHER_STEP_1_RATIO = 0.40f
private const val SINGLE_FEATHER_STEP_2_RATIO = 0.72f
private const val SINGLE_FEATHER_ALPHA_1 = 0.48f
private const val SINGLE_FEATHER_ALPHA_2 = 0.16f
private const val MIN_TEXT_SIZE_PX = OneRingTokens.MIN_TEXT_SIZE_PX
private const val FULL_CIRCLE_DEG = 360.0
private const val FULL_CIRCLE_DEG_F = 360f
private const val PROGRESS_EPSILON = OneRingTokens.PROGRESS_EPSILON
private const val PROGRESS_FULL = OneRingTokens.PROGRESS_FULL
private const val MIN_ACTIVE_IGNITION = OneRingTokens.MIN_ACTIVE_IGNITION
private const val SHADER_QUANTIZE_STEPS = OneRingTokens.SHADER_QUANTIZE_STEPS
private const val PROGRESS_CACHE_STEPS = 400
private const val SHADER_MID_RATIO = OneRingTokens.SHADER_MID_RATIO
private const val WEBP_QUALITY = 92

private const val INACTIVE_COPPER_BRONZE = OneRingTokens.INACTIVE_COPPER_BRONZE
private const val EMBER_OUTER_RED_ORANGE = OneRingTokens.EMBER_OUTER_RED_ORANGE
private const val ACTIVE_GLOW_ORANGE = OneRingTokens.ACTIVE_GLOW_ORANGE
private const val CORE_MOLTEN_AMBER = OneRingTokens.CORE_MOLTEN_AMBER
private const val CORE_INCANDESCENT_GOLD = OneRingTokens.CORE_INCANDESCENT_GOLD
private const val CORE_WHITE_HOT_GOLD = OneRingTokens.CORE_WHITE_HOT_GOLD
private const val CORE_FEATHER_AMBER = OneRingTokens.CORE_FEATHER_AMBER
private const val CORE_FEATHER_ORANGE = OneRingTokens.CORE_FEATHER_ORANGE
private const val CORE_FEATHER_TRANSPARENT = OneRingTokens.CORE_FEATHER_TRANSPARENT
private const val OVERTIME_EMBER_CRIMSON = OneRingTokens.OVERTIME_EMBER_CRIMSON
private const val OVERTIME_GLOW_RED = OneRingTokens.OVERTIME_GLOW_RED
private const val OVERTIME_CORE_CORAL = OneRingTokens.OVERTIME_CORE_CORAL
private const val PAUSED_COOLED_BRONZE = OneRingTokens.PAUSED_COOLED_BRONZE
private const val AMBIENT_RUNE = 0x99F5EFE6.toInt()

/**
 * Geometric configuration for [OneRingRenderer].
 *
 * - [TrackerOpenBottom] leaves the bottom open (`130°` over `280°`) around the Pause EdgeButton.
 * - [TileFullCircle] forms a continuous 360° circle hugging the circular screen bezel.
 */
data class OneRingArcSpec(
    val startAngle: Float,
    val sweepAngle: Float,
    val arcFillRatio: Float,
    val ringInsetRatio: Float,
    val textSizeRatio: Float,
    val vOffsetRatio: Float,
) {
    companion object {
        val TrackerOpenBottom = OneRingArcSpec(
            startAngle = TRACKER_ARC_START_ANGLE,
            sweepAngle = TRACKER_ARC_SWEEP_ANGLE,
            arcFillRatio = TRACKER_ARC_FILL_RATIO,
            ringInsetRatio = TRACKER_RING_INSET_RATIO,
            textSizeRatio = TRACKER_TEXT_SIZE_RATIO,
            vOffsetRatio = TRACKER_V_OFFSET_RATIO,
        )

        val TileFullCircle = OneRingArcSpec(
            startAngle = TILE_ARC_START_ANGLE,
            sweepAngle = TILE_ARC_SWEEP_ANGLE,
            arcFillRatio = TILE_ARC_FILL_RATIO,
            ringInsetRatio = TILE_RING_INSET_RATIO,
            textSizeRatio = TILE_TEXT_SIZE_RATIO,
            vOffsetRatio = TILE_V_OFFSET_RATIO,
        )
    }
}

internal enum class RingVisualMode { THERMAL, PAUSED, OVERTIME, AMBIENT }

private data class ShaderCacheKey(val bucket: Int, val mode: RingVisualMode, val isFullRing: Boolean)

internal class FeatheredGradientSpec(val startAngle: Float, val colors: IntArray, val positions: FloatArray)

/**
 * Reusable cached renderer for the One Ring Tengwar inscription.
 *
 * Shares the exact same Tengwar Annatar typography, 96% arc-fitting algorithm, copper-bronze
 * engraved base, and layered thermal incandescence (embers + flame halo + white-hot gold core)
 * across both the Compose tracker screen and the Wear OS Tile bitmap renderer.
 */
class OneRingRenderer(private val spec: OneRingArcSpec = OneRingArcSpec.TrackerOpenBottom) {
    private val arcPath = Path()
    private val arcRect = RectF()
    private val shaderMatrix = Matrix()
    private val emberBlurFilter = BlurMaskFilter(EMBER_BLUR_RADIUS_PX, BlurMaskFilter.Blur.NORMAL)
    private val glowBlurFilter = BlurMaskFilter(GLOW_BLUR_RADIUS_PX, BlurMaskFilter.Blur.NORMAL)

    private val inactivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = INACTIVE_COPPER_BRONZE
    }
    private val emberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = EMBER_STROKE_WIDTH_PX
        color = EMBER_OUTER_RED_ORANGE
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = GLOW_STROKE_WIDTH_PX
        color = ACTIVE_GLOW_ORANGE
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = CORE_INCANDESCENT_GOLD
    }

    private var cachedWidth: Float = -1f
    private var cachedHeight: Float = -1f
    private var cachedTypeface: Typeface? = null
    private var cachedShaderKey: ShaderCacheKey? = null
    private var cachedCoreShader: SweepGradient? = null
    private var cachedGlowShader: SweepGradient? = null
    private var cachedEmberShader: SweepGradient? = null
    private var hOffset: Float = 0f
    private var vOffset: Float = 0f

    fun draw(
        canvas: AndroidCanvas,
        width: Float,
        height: Float,
        typeface: Typeface?,
        progress: Float,
        status: WearStatus,
        isGoalReached: Boolean,
        isOvertime24h: Boolean = false,
        isAmbient: Boolean = false,
    ) {
        if (width <= 0f || height <= 0f) return
        updateGeometryIfNeeded(width, height, typeface)

        val clampedProgress = progress.coerceIn(0f, 1f)
        val effectiveProgress = when {
            status == WearStatus.WEARING && clampedProgress < MIN_ACTIVE_IGNITION -> MIN_ACTIVE_IGNITION
            else -> clampedProgress
        }
        val mode = resolveVisualMode(status, isOvertime24h, isAmbient)
        val hasGlow = mode == RingVisualMode.THERMAL || mode == RingVisualMode.OVERTIME
        val isFullRing = isGoalReached || effectiveProgress >= PROGRESS_FULL

        // 1. Engraved dark copper-bronze base (hidden in Ambient mode for AMOLED battery savings)
        if (!isAmbient) {
            canvas.drawTextOnPath(
                ONE_RING_INSCRIPTION,
                arcPath,
                hOffset,
                vOffset,
                inactivePaint,
            )
        }

        // 2. Incandescent active progress with organic alpha-feathered thermal leading edge
        if (effectiveProgress > PROGRESS_EPSILON) {
            configurePaints(
                cx = width / 2f,
                cy = height / 2f,
                effectiveProgress = effectiveProgress,
                mode = mode,
                isFullRing = isFullRing,
            )
            drawActiveLayers(canvas, hasGlow)
        }
    }

    private fun resolveVisualMode(status: WearStatus, isOvertime24h: Boolean, isAmbient: Boolean): RingVisualMode = when {
        isAmbient -> RingVisualMode.AMBIENT
        status == WearStatus.PAUSED -> RingVisualMode.PAUSED
        isOvertime24h -> RingVisualMode.OVERTIME
        else -> RingVisualMode.THERMAL
    }

    private fun drawActiveLayers(canvas: AndroidCanvas, hasGlow: Boolean) {
        if (hasGlow) {
            canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, emberPaint)
            canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, glowPaint)
        }
        canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, corePaint)
    }

    private fun configurePaints(cx: Float, cy: Float, effectiveProgress: Float, mode: RingVisualMode, isFullRing: Boolean) {
        updateShadersIfNeeded(cx, cy, effectiveProgress, mode, isFullRing)

        when (mode) {
            RingVisualMode.AMBIENT -> {
                emberPaint.maskFilter = null
                emberPaint.shader = null
                glowPaint.maskFilter = null
                glowPaint.shader = null
                corePaint.color = AMBIENT_RUNE
                corePaint.shader = cachedCoreShader
            }
            RingVisualMode.PAUSED -> {
                emberPaint.maskFilter = null
                emberPaint.shader = null
                glowPaint.maskFilter = null
                glowPaint.shader = null
                corePaint.color = PAUSED_COOLED_BRONZE
                corePaint.shader = cachedCoreShader
            }
            RingVisualMode.OVERTIME -> {
                emberPaint.color = OVERTIME_EMBER_CRIMSON
                emberPaint.maskFilter = emberBlurFilter
                emberPaint.shader = cachedEmberShader
                glowPaint.color = OVERTIME_GLOW_RED
                glowPaint.maskFilter = glowBlurFilter
                glowPaint.shader = cachedGlowShader
                corePaint.color = OVERTIME_CORE_CORAL
                corePaint.shader = cachedCoreShader
            }
            RingVisualMode.THERMAL -> {
                emberPaint.color = EMBER_OUTER_RED_ORANGE
                emberPaint.maskFilter = emberBlurFilter
                emberPaint.shader = cachedEmberShader
                glowPaint.color = ACTIVE_GLOW_ORANGE
                glowPaint.maskFilter = glowBlurFilter
                glowPaint.shader = cachedGlowShader
                corePaint.color = CORE_INCANDESCENT_GOLD
                corePaint.shader = cachedCoreShader
            }
        }
    }

    private fun updateShadersIfNeeded(cx: Float, cy: Float, effectiveProgress: Float, mode: RingVisualMode, isFullRing: Boolean) {
        val bucket = if (isFullRing) {
            SHADER_QUANTIZE_STEPS
        } else {
            (effectiveProgress * SHADER_QUANTIZE_STEPS).roundToInt().coerceIn(1, SHADER_QUANTIZE_STEPS)
        }
        val key = ShaderCacheKey(bucket = bucket, mode = mode, isFullRing = isFullRing)
        if (cachedShaderKey == key) return
        cachedShaderKey = key

        if (isFullRing) {
            cachedEmberShader = null
            cachedGlowShader = null
            cachedCoreShader = if (mode == RingVisualMode.THERMAL) {
                buildFullForgedGoldShader(cx, cy)
            } else {
                null
            }
            return
        }

        val quantizedProgress = bucket / SHADER_QUANTIZE_STEPS.toFloat()
        when (mode) {
            RingVisualMode.THERMAL -> {
                cachedCoreShader = buildSweepGradient(cx, cy, computeThermalCoreFeather(quantizedProgress))
                cachedGlowShader = buildSweepGradient(cx, cy, computeSingleColorFeather(ACTIVE_GLOW_ORANGE, quantizedProgress, GLOW_FEATHER_DEG))
                cachedEmberShader = buildSweepGradient(cx, cy, computeSingleColorFeather(EMBER_OUTER_RED_ORANGE, quantizedProgress, EMBER_FEATHER_DEG))
            }
            RingVisualMode.OVERTIME -> {
                cachedCoreShader = buildSweepGradient(cx, cy, computeSingleColorFeather(OVERTIME_CORE_CORAL, quantizedProgress, CORE_FEATHER_DEG))
                cachedGlowShader = buildSweepGradient(cx, cy, computeSingleColorFeather(OVERTIME_GLOW_RED, quantizedProgress, GLOW_FEATHER_DEG))
                cachedEmberShader = buildSweepGradient(cx, cy, computeSingleColorFeather(OVERTIME_EMBER_CRIMSON, quantizedProgress, EMBER_FEATHER_DEG))
            }
            RingVisualMode.PAUSED -> {
                cachedCoreShader = buildSweepGradient(cx, cy, computeSingleColorFeather(PAUSED_COOLED_BRONZE, quantizedProgress, SOFT_FEATHER_DEG))
                cachedGlowShader = null
                cachedEmberShader = null
            }
            RingVisualMode.AMBIENT -> {
                cachedCoreShader = buildSweepGradient(cx, cy, computeSingleColorFeather(AMBIENT_RUNE, quantizedProgress, SOFT_FEATHER_DEG))
                cachedGlowShader = null
                cachedEmberShader = null
            }
        }
    }

    private fun buildFullForgedGoldShader(cx: Float, cy: Float): SweepGradient = SweepGradient(
        cx,
        cy,
        intArrayOf(
            CORE_INCANDESCENT_GOLD,
            CORE_WHITE_HOT_GOLD,
            CORE_INCANDESCENT_GOLD,
            CORE_WHITE_HOT_GOLD,
            CORE_INCANDESCENT_GOLD,
        ),
        floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    ).apply {
        shaderMatrix.setRotate(spec.startAngle, cx, cy)
        setLocalMatrix(shaderMatrix)
    }

    private fun buildSweepGradient(cx: Float, cy: Float, gradientSpec: FeatheredGradientSpec): SweepGradient = SweepGradient(
        cx,
        cy,
        gradientSpec.colors,
        gradientSpec.positions,
    ).apply {
        shaderMatrix.setRotate(gradientSpec.startAngle, cx, cy)
        setLocalMatrix(shaderMatrix)
    }

    internal fun computeThermalCoreFeather(progress: Float): FeatheredGradientSpec {
        val leftMarginDeg = resolveLeftMarginDeg()
        val activeFrac = resolveActiveFraction(progress, leftMarginDeg)
        val midFrac = activeFrac * SHADER_MID_RATIO
        val fadeEnd = (activeFrac + CORE_FEATHER_DEG / FULL_CIRCLE_DEG_F)
            .coerceIn(activeFrac + MIN_FEATHER_SPAN, MAX_FEATHER_END_FRAC)
        val available = fadeEnd - activeFrac
        val fade1 = activeFrac + (available * FEATHER_STEP_1_RATIO)
        val fade2 = activeFrac + (available * FEATHER_STEP_2_RATIO)
        return FeatheredGradientSpec(
            startAngle = spec.startAngle - leftMarginDeg,
            colors = intArrayOf(
                CORE_MOLTEN_AMBER,
                CORE_INCANDESCENT_GOLD,
                CORE_WHITE_HOT_GOLD,
                CORE_FEATHER_AMBER,
                CORE_FEATHER_ORANGE,
                CORE_FEATHER_TRANSPARENT,
                CORE_FEATHER_TRANSPARENT,
            ),
            positions = floatArrayOf(0f, midFrac, activeFrac, fade1, fade2, fadeEnd, 1f),
        )
    }

    internal fun computeSingleColorFeather(baseColor: Int, progress: Float, featherDeg: Float): FeatheredGradientSpec {
        val leftMarginDeg = resolveLeftMarginDeg()
        val activeFrac = resolveActiveFraction(progress, leftMarginDeg)
        val fadeEnd = (activeFrac + featherDeg / FULL_CIRCLE_DEG_F)
            .coerceIn(activeFrac + MIN_FEATHER_SPAN, MAX_FEATHER_END_FRAC)
        val available = fadeEnd - activeFrac
        val fade1 = activeFrac + (available * SINGLE_FEATHER_STEP_1_RATIO)
        val fade2 = activeFrac + (available * SINGLE_FEATHER_STEP_2_RATIO)
        val transparent = withAlphaRatio(baseColor, 0f)
        return FeatheredGradientSpec(
            startAngle = spec.startAngle - leftMarginDeg,
            colors = intArrayOf(
                baseColor,
                baseColor,
                withAlphaRatio(baseColor, SINGLE_FEATHER_ALPHA_1),
                withAlphaRatio(baseColor, SINGLE_FEATHER_ALPHA_2),
                transparent,
                transparent,
            ),
            positions = floatArrayOf(0f, activeFrac, fade1, fade2, fadeEnd, 1f),
        )
    }

    private fun resolveLeftMarginDeg(): Float = if (spec.sweepAngle >= FULL_ARC_MARGIN_THRESHOLD_DEG) 0f else SHADER_LEFT_MARGIN_DEG

    private fun resolveActiveFraction(progress: Float, leftMarginDeg: Float): Float {
        val clamped = progress.coerceIn(0f, 1f)
        return ((leftMarginDeg + spec.sweepAngle * clamped) / FULL_CIRCLE_DEG_F)
            .coerceIn(MIN_ACTIVE_FRAC, MAX_ACTIVE_FRAC)
    }

    private fun withAlphaRatio(color: Int, ratio: Float): Int {
        val alpha = (AndroidColor.alpha(color) * ratio.coerceIn(0f, 1f)).roundToInt()
        return AndroidColor.argb(
            alpha,
            AndroidColor.red(color),
            AndroidColor.green(color),
            AndroidColor.blue(color),
        )
    }

    private fun updateGeometryIfNeeded(width: Float, height: Float, typeface: Typeface?) {
        if (cachedWidth == width && cachedHeight == height && cachedTypeface == typeface) return
        cachedWidth = width
        cachedHeight = height
        cachedTypeface = typeface
        cachedShaderKey = null
        cachedCoreShader = null
        cachedGlowShader = null
        cachedEmberShader = null

        val minDim = minOf(width, height)
        val cx = width / 2f
        val cy = height / 2f
        val textSize = (minDim * spec.textSizeRatio).coerceAtLeast(MIN_TEXT_SIZE_PX)
        val arcRadius = ((minDim / 2f) - (minDim * spec.ringInsetRatio)).coerceAtLeast(1f)

        arcRect.set(cx - arcRadius, cy - arcRadius, cx + arcRadius, cy + arcRadius)
        arcPath.rewind()
        arcPath.addArc(arcRect, spec.startAngle, spec.sweepAngle)

        val resolvedTypeface: Typeface = typeface ?: Typeface.SERIF
        inactivePaint.typeface = resolvedTypeface
        inactivePaint.textSize = textSize
        inactivePaint.textScaleX = 1f

        val arcLength = (2.0 * PI * arcRadius * (spec.sweepAngle / FULL_CIRCLE_DEG)).toFloat()
        val targetWidth = arcLength * spec.arcFillRatio
        val measuredWidth = inactivePaint.measureText(ONE_RING_INSCRIPTION)
        val fittedScaleX = if (measuredWidth > 0f) targetWidth / measuredWidth else 1f

        inactivePaint.textScaleX = fittedScaleX
        emberPaint.typeface = resolvedTypeface
        emberPaint.textSize = textSize
        emberPaint.textScaleX = fittedScaleX
        glowPaint.typeface = resolvedTypeface
        glowPaint.textSize = textSize
        glowPaint.textScaleX = fittedScaleX
        corePaint.typeface = resolvedTypeface
        corePaint.textSize = textSize
        corePaint.textScaleX = fittedScaleX

        hOffset = (arcLength - targetWidth) / 2f
        vOffset = textSize * spec.vOffsetRatio
    }

    companion object {
        @Volatile
        private var cachedTypeface: Typeface? = null
        private val tileRendererLock = Any()
        private val tileRenderer = OneRingRenderer(OneRingArcSpec.TileFullCircle)

        fun loadTengwarTypeface(context: Context): Typeface? {
            cachedTypeface?.let { return it }
            val loaded = runCatching { ResourcesCompat.getFont(context, R.font.tngani) }.getOrNull()
            if (loaded != null) {
                cachedTypeface = loaded
            }
            return loaded
        }

        /**
         * Renders the One Ring progress indicator over opaque black to compressed WebP bytes
         * for Wear OS Tiles (minimizing Binder IPC payload size).
         */
        fun renderTileWebpBytes(context: Context, sizePx: Int, progress: Float, status: WearStatus, isGoalReached: Boolean, isOvertime24h: Boolean): ByteArray {
            val safeSize = sizePx.coerceAtLeast(1)
            val typeface = loadTengwarTypeface(context)
            val bitmap = createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
            try {
                val canvas = AndroidCanvas(bitmap)
                canvas.drawColor(AndroidColor.BLACK)
                synchronized(tileRendererLock) {
                    tileRenderer.draw(
                        canvas = canvas,
                        width = safeSize.toFloat(),
                        height = safeSize.toFloat(),
                        typeface = typeface,
                        progress = progress,
                        status = status,
                        isGoalReached = isGoalReached,
                        isOvertime24h = isOvertime24h,
                        isAmbient = false,
                    )
                }
                val output = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, WEBP_QUALITY, output)
                return output.toByteArray()
            } finally {
                bitmap.recycle()
            }
        }
    }
}

private data class RingLayerKey(
    val widthPx: Int,
    val heightPx: Int,
    val progressStep: Int,
    val status: WearStatus,
    val isGoalReached: Boolean,
    val isOvertime24h: Boolean,
    val isAmbient: Boolean,
    val hasTypeface: Boolean,
)

private class RingLayerCache {
    var lastKey: RingLayerKey? = null
}

/**
 * Indicateur de progression circulaire « Anneau Unique » pour Wear OS.
 *
 * Dessine une inscription calligraphique originale en police Tengwar Annatar ([R.font.tngani])
 * le long d'un arc ouvert en bas (`130°` sur `280°`), avec ajustement automatique
 * de `textScaleX` à 96 % de la longueur de l'arc, couche bronze/cuivre inactif,
 * et progression thermique incandescente (braises `#D84300`, halo `#FF6D00`, cœur or
 * chauffé à blanc `#FFD54F` → `#FFF5CC`) fondue progressivement par `SweepGradient` alpha.
 *
 * En mode Ambient (AOD), les `BlurMaskFilter` sont désactivés et les runes inactives
 * sont masquées pour préserver la batterie AMOLED.
 */
@Composable
fun OneRingProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    isAmbient: Boolean = false,
    status: WearStatus = WearStatus.WEARING,
    isGoalReached: Boolean = false,
    isOvertime24h: Boolean = false,
) {
    val context = LocalContext.current
    val typeface: Typeface? = remember(context) {
        OneRingRenderer.loadTengwarTypeface(context)
    }
    val renderer = remember { OneRingRenderer(OneRingArcSpec.TrackerOpenBottom) }
    val ringLayer = rememberGraphicsLayer().apply {
        compositingStrategy = CompositingStrategy.Offscreen
    }
    val layerCache = remember { RingLayerCache() }
    val reducedMotion = rememberReducedMotion()
    val clampedProgress = progress.coerceIn(0f, 1f)
    val animatedProgressState = animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = if (isAmbient || reducedMotion) snap() else PreciousMotion.dialSpec(),
        label = "one_ring_progress",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val widthPx = size.width.roundToInt()
        val heightPx = size.height.roundToInt()
        if (widthPx <= 0 || heightPx <= 0) return@Canvas
        val currentProgress = animatedProgressState.value
        val key = RingLayerKey(
            widthPx = widthPx,
            heightPx = heightPx,
            progressStep = (currentProgress * PROGRESS_CACHE_STEPS).roundToInt(),
            status = status,
            isGoalReached = isGoalReached,
            isOvertime24h = isOvertime24h,
            isAmbient = isAmbient,
            hasTypeface = typeface != null,
        )
        if (layerCache.lastKey != key) {
            ringLayer.record(size = IntSize(widthPx, heightPx)) {
                drawIntoCanvas { canvas ->
                    renderer.draw(
                        canvas = canvas.nativeCanvas,
                        width = size.width,
                        height = size.height,
                        typeface = typeface,
                        progress = currentProgress,
                        status = status,
                        isGoalReached = isGoalReached,
                        isOvertime24h = isOvertime24h,
                        isAmbient = isAmbient,
                    )
                }
            }
            layerCache.lastKey = key
        }
        drawLayer(ringLayer)
    }
}

@WearPreviewDevices
@Composable
private fun OneRingProgressIndicatorActivePreview() {
    PreciousTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            OneRingProgressIndicator(
                progress = 0.58f,
                isAmbient = false,
                status = WearStatus.WEARING,
                isGoalReached = false,
            )
            Text(
                text = "08:42",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@WearPreviewDevices
@Composable
private fun OneRingProgressIndicatorAmbientPreview() {
    PreciousTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            OneRingProgressIndicator(
                progress = 0.58f,
                isAmbient = true,
                status = WearStatus.WEARING,
                isGoalReached = false,
            )
            Text(
                text = "08:42",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f),
            )
        }
    }
}
