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
import androidx.core.graphics.withClip
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.domain.WearStatus
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.roundToInt
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor

// Black Speech Ring-verse encoded for Tengwar Annatar Italic (tngani.ttf):
// "Ash nazg durbatuluk, ash nazg gimbatul, ash nazg thrakatuluk, agh burzum-ishi krimpatul"
private const val ONE_RING_INSCRIPTION =
    "AE5,Dx26Hw1Ej^zYH= AE5,DxxwP%1Ej^ AE5,Dx37zD1Ej^zYH= X#w6HktYAT`Bz7qpT1Ej^"

private const val TRACKER_ARC_START_ANGLE = 130f
private const val TRACKER_ARC_SWEEP_ANGLE = 280f
private const val TRACKER_ARC_FILL_RATIO = 0.96f
private const val TRACKER_RING_INSET_RATIO = 0.090f
private const val TRACKER_TEXT_SIZE_RATIO = 0.062f
private const val TRACKER_V_OFFSET_RATIO = 0.22f

private const val TILE_ARC_START_ANGLE = 90f
private const val TILE_ARC_SWEEP_ANGLE = 359.5f
private const val TILE_ARC_FILL_RATIO = 0.96f
private const val TILE_RING_INSET_RATIO = 0.080f
private const val TILE_TEXT_SIZE_RATIO = 0.056f
private const val TILE_V_OFFSET_RATIO = 0.20f

private const val EMBER_BLUR_RADIUS_PX = 16f
private const val GLOW_BLUR_RADIUS_PX = 12f
private const val EMBER_STROKE_WIDTH_PX = 3.4f
private const val GLOW_STROKE_WIDTH_PX = 2.0f
private const val CLIP_EDGE_MARGIN_DEG = 4f
private const val FULL_ARC_MARGIN_THRESHOLD_DEG = 355f
private const val MAX_CLIP_SWEEP_DEG = 359.5f
private const val MIN_TEXT_SIZE_PX = 16f
private const val FULL_CIRCLE_DEG = 360.0
private const val FULL_CIRCLE_DEG_F = 360f
private const val PROGRESS_EPSILON = 0.001f
private const val PROGRESS_FULL = 0.999f
private const val MIN_ACTIVE_IGNITION = 0.015f
private const val SHADER_QUANTIZE_STEPS = 100
private const val PROGRESS_CACHE_STEPS = 400
private const val SHADER_MID_RATIO = 0.62f
private const val SHADER_TAIL_EPSILON = 0.02f
private const val WEBP_QUALITY = 92

// Thermal forged-metal palette (zero green — pure copper-bronze to white-hot incandescent gold)
private const val INACTIVE_COPPER_BRONZE = 0xFF5A3B22.toInt()
private const val EMBER_OUTER_RED_ORANGE = 0xFFD84300.toInt()
private const val ACTIVE_GLOW_ORANGE = 0xFFFF6D00.toInt()
private const val CORE_MOLTEN_AMBER = 0xFFFFB300.toInt()
private const val CORE_INCANDESCENT_GOLD = 0xFFFFD54F.toInt()
private const val CORE_WHITE_HOT_GOLD = 0xFFFFF5CC.toInt()
private const val OVERTIME_EMBER_CRIMSON = 0xFFB71C1C.toInt()
private const val OVERTIME_GLOW_RED = 0xFFFF5252.toInt()
private const val OVERTIME_CORE_CORAL = 0xFFFFCDD2.toInt()
private const val PAUSED_COOLED_BRONZE = 0xFFC88A4B.toInt()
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

/**
 * Reusable cached renderer for the One Ring Tengwar inscription.
 *
 * Shares the exact same Tengwar Annatar typography, 96% arc-fitting algorithm, copper-bronze
 * engraved base, and layered thermal incandescence (embers + flame halo + white-hot gold core)
 * across both the Compose tracker screen and the Wear OS Tile bitmap renderer.
 */
class OneRingRenderer(private val spec: OneRingArcSpec = OneRingArcSpec.TrackerOpenBottom) {
    private val arcPath = Path()
    private val clipPath = Path()
    private val arcRect = RectF()
    private val wedgeRect = RectF()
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
    private var cachedShaderBucket: Int = -1
    private var cachedShaderGoal: Boolean = false
    private var cachedThermalShader: SweepGradient? = null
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
        val hasGlow = !isAmbient && status != WearStatus.PAUSED
        configurePaints(
            cx = width / 2f,
            cy = height / 2f,
            effectiveProgress = effectiveProgress,
            status = status,
            isGoalReached = isGoalReached,
            isOvertime24h = isOvertime24h,
            isAmbient = isAmbient,
        )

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

        // 2. Incandescent active progress (full ring without clip when forged, wedge clip otherwise)
        if (effectiveProgress > PROGRESS_EPSILON) {
            if (effectiveProgress >= PROGRESS_FULL) {
                drawActiveLayers(canvas, hasGlow)
            } else {
                updateClipWedge(width / 2f, height / 2f, effectiveProgress)
                canvas.withClip(clipPath) {
                    drawActiveLayers(this, hasGlow)
                }
            }
        }
    }

    private fun drawActiveLayers(canvas: AndroidCanvas, hasGlow: Boolean) {
        if (hasGlow) {
            canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, emberPaint)
            canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, glowPaint)
        }
        canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, corePaint)
    }

    private fun configurePaints(
        cx: Float,
        cy: Float,
        effectiveProgress: Float,
        status: WearStatus,
        isGoalReached: Boolean,
        isOvertime24h: Boolean,
        isAmbient: Boolean,
    ) {
        when {
            isAmbient -> {
                emberPaint.maskFilter = null
                glowPaint.maskFilter = null
                corePaint.shader = null
                corePaint.color = AMBIENT_RUNE
            }
            status == WearStatus.PAUSED -> {
                emberPaint.maskFilter = null
                glowPaint.maskFilter = null
                corePaint.shader = null
                corePaint.color = PAUSED_COOLED_BRONZE
            }
            isOvertime24h -> {
                emberPaint.color = OVERTIME_EMBER_CRIMSON
                emberPaint.maskFilter = emberBlurFilter
                glowPaint.color = OVERTIME_GLOW_RED
                glowPaint.maskFilter = glowBlurFilter
                corePaint.shader = null
                corePaint.color = OVERTIME_CORE_CORAL
            }
            else -> {
                emberPaint.color = EMBER_OUTER_RED_ORANGE
                emberPaint.maskFilter = emberBlurFilter
                glowPaint.color = ACTIVE_GLOW_ORANGE
                glowPaint.maskFilter = glowBlurFilter
                corePaint.color = CORE_INCANDESCENT_GOLD
                corePaint.shader = resolveThermalShader(cx, cy, effectiveProgress, isGoalReached)
            }
        }
    }

    private fun resolveThermalShader(cx: Float, cy: Float, effectiveProgress: Float, isGoalReached: Boolean): SweepGradient {
        val bucket = (effectiveProgress * SHADER_QUANTIZE_STEPS).roundToInt().coerceIn(1, SHADER_QUANTIZE_STEPS)
        val existing = cachedThermalShader
        if (existing != null && cachedShaderBucket == bucket && cachedShaderGoal == isGoalReached) {
            return existing
        }
        cachedShaderBucket = bucket
        cachedShaderGoal = isGoalReached

        val gradient = if (isGoalReached || effectiveProgress >= PROGRESS_FULL) {
            // Fully forged ring: continuous incandescent gold with white-hot forged shimmer
            SweepGradient(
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
            )
        } else {
            // Heated metal gradient: glowing molten amber -> bright gold -> white-hot leading edge
            val activeFrac = ((spec.sweepAngle * effectiveProgress) / FULL_CIRCLE_DEG_F).coerceIn(0.04f, 0.96f)
            val midFrac = activeFrac * SHADER_MID_RATIO
            val afterFrac = (activeFrac + SHADER_TAIL_EPSILON).coerceAtMost(1f)
            SweepGradient(
                cx,
                cy,
                intArrayOf(
                    CORE_MOLTEN_AMBER,
                    CORE_INCANDESCENT_GOLD,
                    CORE_WHITE_HOT_GOLD,
                    CORE_INCANDESCENT_GOLD,
                    CORE_MOLTEN_AMBER,
                ),
                floatArrayOf(0f, midFrac, activeFrac, afterFrac, 1f),
            )
        }

        shaderMatrix.setRotate(spec.startAngle, cx, cy)
        gradient.setLocalMatrix(shaderMatrix)
        cachedThermalShader = gradient
        return gradient
    }

    private fun updateGeometryIfNeeded(width: Float, height: Float, typeface: Typeface?) {
        if (cachedWidth == width && cachedHeight == height && cachedTypeface == typeface) return
        cachedWidth = width
        cachedHeight = height
        cachedTypeface = typeface
        cachedThermalShader = null

        val minDim = minOf(width, height)
        val cx = width / 2f
        val cy = height / 2f
        val textSize = (minDim * spec.textSizeRatio).coerceAtLeast(MIN_TEXT_SIZE_PX)
        val arcRadius = ((minDim / 2f) - (minDim * spec.ringInsetRatio)).coerceAtLeast(1f)

        arcRect.set(cx - arcRadius, cy - arcRadius, cx + arcRadius, cy + arcRadius)
        arcPath.rewind()
        arcPath.addArc(arcRect, spec.startAngle, spec.sweepAngle)

        wedgeRect.set(cx - minDim, cy - minDim, cx + minDim, cy + minDim)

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

    internal fun computeClipArc(progress: Float): Pair<Float, Float> {
        val clamped = progress.coerceIn(0f, 1f)
        val margin = if (spec.sweepAngle >= FULL_ARC_MARGIN_THRESHOLD_DEG) 0f else CLIP_EDGE_MARGIN_DEG
        val start = spec.startAngle - margin
        val sweep = ((spec.sweepAngle * clamped) + margin).coerceIn(0f, MAX_CLIP_SWEEP_DEG)
        return start to sweep
    }

    private fun updateClipWedge(cx: Float, cy: Float, progress: Float) {
        clipPath.rewind()
        val (start, sweep) = computeClipArc(progress)
        clipPath.moveTo(cx, cy)
        clipPath.arcTo(wedgeRect, start, sweep, false)
        clipPath.close()
    }

    companion object {
        @Volatile
        private var cachedTypeface: Typeface? = null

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
            val bitmap = createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
            try {
                val canvas = AndroidCanvas(bitmap)
                canvas.drawColor(AndroidColor.BLACK)
                val renderer = OneRingRenderer(OneRingArcSpec.TileFullCircle)
                renderer.draw(
                    canvas = canvas,
                    width = safeSize.toFloat(),
                    height = safeSize.toFloat(),
                    typeface = loadTengwarTypeface(context),
                    progress = progress,
                    status = status,
                    isGoalReached = isGoalReached,
                    isOvertime24h = isOvertime24h,
                    isAmbient = false,
                )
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
 * Dessine l'inscription du Noir Parler en police Tengwar Annatar ([R.font.tngani])
 * le long d'un arc ouvert en bas (`130°` sur `280°`), avec ajustement automatique
 * de `textScaleX` à 96 % de la longueur de l'arc, couche bronze/cuivre inactif,
 * et progression thermique incandescente (braises `#D84300`, halo `#FF6D00`, cœur or
 * chauffé à blanc `#FFD54F` → `#FFF5CC`) découpée dynamiquement par `clipPath`.
 *
 * En mode Ambient (AOD), les `BlurMaskFilter` et shaders sont désactivés et les
 * runes inactives sont masquées pour préserver la batterie AMOLED.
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
