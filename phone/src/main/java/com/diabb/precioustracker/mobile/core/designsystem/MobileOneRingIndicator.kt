package com.diabb.precioustracker.mobile.core.designsystem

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
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.shared.domain.OneRingTokens
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import kotlin.math.PI
import kotlin.math.roundToInt
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor

private const val ONE_RING_INSCRIPTION = OneRingTokens.INSCRIPTION

private const val ARC_START_ANGLE = OneRingTokens.FULL_CIRCLE_START_ANGLE
private const val ARC_SWEEP_ANGLE = OneRingTokens.FULL_CIRCLE_SWEEP_ANGLE
private const val ARC_FILL_RATIO = OneRingTokens.ARC_FILL_RATIO
private const val RING_INSET_RATIO = OneRingTokens.FULL_CIRCLE_INSET_RATIO
private const val TEXT_SIZE_RATIO = OneRingTokens.FULL_CIRCLE_TEXT_SIZE_RATIO
private const val V_OFFSET_RATIO = OneRingTokens.FULL_CIRCLE_V_OFFSET_RATIO
private const val FULL_CIRCLE_DEG = 360.0
private const val FULL_CIRCLE_DEG_F = 360f
private const val EMBER_BLUR_PX = OneRingTokens.EMBER_BLUR_RADIUS_PX
private const val GLOW_BLUR_PX = OneRingTokens.GLOW_BLUR_RADIUS_PX
private const val EMBER_STROKE_PX = OneRingTokens.EMBER_STROKE_WIDTH_PX
private const val GLOW_STROKE_PX = OneRingTokens.GLOW_STROKE_WIDTH_PX
private const val CORE_FEATHER_DEG = OneRingTokens.CORE_FEATHER_DEG
private const val GLOW_FEATHER_DEG = OneRingTokens.GLOW_FEATHER_DEG
private const val EMBER_FEATHER_DEG = OneRingTokens.EMBER_FEATHER_DEG
private const val SOFT_FEATHER_DEG = OneRingTokens.SOFT_FEATHER_DEG
private const val ENTRY_FEATHER_DEG = 20f
private const val PROGRESS_EPSILON = OneRingTokens.PROGRESS_EPSILON
private const val PROGRESS_FULL = OneRingTokens.PROGRESS_FULL
private const val MIN_ACTIVE_IGNITION = OneRingTokens.MIN_ACTIVE_IGNITION
private const val MIN_TEXT_SIZE_PX = OneRingTokens.MIN_TEXT_SIZE_PX
private const val SHADER_STEPS = OneRingTokens.SHADER_QUANTIZE_STEPS
private const val MID_FRAC_RATIO = OneRingTokens.SHADER_MID_RATIO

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

private const val LIGHT_INACTIVE_SLATE_BRONZE = 0xFF94897B.toInt()
private const val LIGHT_EMBER_DEEP_RUST = 0xFFB86600.toInt()
private const val LIGHT_GLOW_BURNT_ORANGE = 0xFFC47600.toInt()
private const val LIGHT_CORE_BRONZE_AMBER = 0xFF9E5E00.toInt()
private const val LIGHT_CORE_BURNISHED_GOLD = 0xFFB36E00.toInt()
private const val LIGHT_CORE_HOT_COPPER = 0xFFBD7800.toInt()
private const val LIGHT_CORE_FEATHER_AMBER = 0xBFC47600.toInt()
private const val LIGHT_CORE_FEATHER_ORANGE = 0x4DB86600.toInt()
private const val LIGHT_CORE_FEATHER_TRANSPARENT = 0x00B86600
private const val LIGHT_OVERTIME_EMBER = 0xFF8E1111.toInt()
private const val LIGHT_OVERTIME_GLOW = 0xFFB71C1C.toInt()
private const val LIGHT_OVERTIME_CORE = 0xFF750909.toInt()
private const val LIGHT_PAUSED_BRONZE = 0xFF8F642B.toInt()

private enum class RingMode { THERMAL, PAUSED, OVERTIME }

private data class ShaderKey(val bucket: Int, val mode: RingMode, val isFull: Boolean, val isDark: Boolean)

private class FeatherSpec(val colors: IntArray, val positions: FloatArray)

internal class MobileOneRingRenderer {
    private val arcPath = Path()
    private val arcRect = RectF()
    private val matrix = Matrix()
    private val emberBlur = BlurMaskFilter(EMBER_BLUR_PX, BlurMaskFilter.Blur.NORMAL)
    private val glowBlur = BlurMaskFilter(GLOW_BLUR_PX, BlurMaskFilter.Blur.NORMAL)

    private val inactivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = INACTIVE_COPPER_BRONZE
    }
    private val emberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = EMBER_STROKE_PX
        color = EMBER_OUTER_RED_ORANGE
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeWidth = GLOW_STROKE_PX
        color = ACTIVE_GLOW_ORANGE
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = CORE_INCANDESCENT_GOLD
    }

    private var cachedW = -1f
    private var cachedH = -1f
    private var cachedTypeface: Typeface? = null
    private var cachedKey: ShaderKey? = null
    private var coreShader: SweepGradient? = null
    private var glowShader: SweepGradient? = null
    private var emberShader: SweepGradient? = null
    private var hOffset = 0f
    private var vOffset = 0f

    fun draw(
        canvas: AndroidCanvas,
        width: Float,
        height: Float,
        typeface: Typeface?,
        progress: Float,
        status: SnapshotWearStatus,
        isGoalReached: Boolean,
        isOvertime24h: Boolean,
        isDark: Boolean = true,
    ) {
        if (width <= 0f || height <= 0f) return
        updateGeometry(width, height, typeface)

        val clamped = progress.coerceIn(0f, 1f)
        val effective = if (status == SnapshotWearStatus.WEARING && clamped < MIN_ACTIVE_IGNITION) {
            MIN_ACTIVE_IGNITION
        } else {
            clamped
        }
        val mode = when {
            status == SnapshotWearStatus.PAUSED -> RingMode.PAUSED
            isOvertime24h -> RingMode.OVERTIME
            else -> RingMode.THERMAL
        }
        val isFull = isGoalReached || effective >= PROGRESS_FULL

        inactivePaint.color = if (isDark) INACTIVE_COPPER_BRONZE else LIGHT_INACTIVE_SLATE_BRONZE
        canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, inactivePaint)
        if (effective > PROGRESS_EPSILON) {
            applyPaints(width / 2f, height / 2f, effective, mode, isFull, isDark)
            if (mode != RingMode.PAUSED) {
                canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, emberPaint)
                canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, glowPaint)
            }
            canvas.drawTextOnPath(ONE_RING_INSCRIPTION, arcPath, hOffset, vOffset, corePaint)
        }
    }

    private fun applyPaints(cx: Float, cy: Float, progress: Float, mode: RingMode, isFull: Boolean, isDark: Boolean) {
        val bucket = if (isFull) SHADER_STEPS else (progress * SHADER_STEPS).roundToInt().coerceIn(1, SHADER_STEPS)
        val key = ShaderKey(bucket, mode, isFull, isDark)
        if (cachedKey != key) {
            cachedKey = key
            rebuildShaders(cx, cy, bucket / SHADER_STEPS.toFloat(), mode, isFull, isDark)
        }
        when (mode) {
            RingMode.PAUSED -> {
                emberPaint.maskFilter = null
                emberPaint.shader = null
                glowPaint.maskFilter = null
                glowPaint.shader = null
                corePaint.color = if (isDark) PAUSED_COOLED_BRONZE else LIGHT_PAUSED_BRONZE
                corePaint.shader = coreShader
            }
            RingMode.OVERTIME -> {
                emberPaint.color = if (isDark) OVERTIME_EMBER_CRIMSON else LIGHT_OVERTIME_EMBER
                emberPaint.maskFilter = emberBlur
                emberPaint.shader = emberShader
                glowPaint.color = if (isDark) OVERTIME_GLOW_RED else LIGHT_OVERTIME_GLOW
                glowPaint.maskFilter = glowBlur
                glowPaint.shader = glowShader
                corePaint.color = if (isDark) OVERTIME_CORE_CORAL else LIGHT_OVERTIME_CORE
                corePaint.shader = coreShader
            }
            RingMode.THERMAL -> {
                emberPaint.color = if (isDark) EMBER_OUTER_RED_ORANGE else LIGHT_EMBER_DEEP_RUST
                emberPaint.maskFilter = emberBlur
                emberPaint.shader = emberShader
                glowPaint.color = if (isDark) ACTIVE_GLOW_ORANGE else LIGHT_GLOW_BURNT_ORANGE
                glowPaint.maskFilter = glowBlur
                glowPaint.shader = glowShader
                corePaint.color = if (isDark) CORE_INCANDESCENT_GOLD else LIGHT_CORE_BURNISHED_GOLD
                corePaint.shader = coreShader
            }
        }
    }

    private fun rebuildShaders(cx: Float, cy: Float, q: Float, mode: RingMode, isFull: Boolean, isDark: Boolean) {
        if (isFull) {
            emberShader = null
            glowShader = null
            coreShader = if (mode == RingMode.THERMAL) buildFullGoldShader(cx, cy, isDark) else null
            return
        }
        when (mode) {
            RingMode.THERMAL -> {
                coreShader = sweep(cx, cy, thermalCoreFeather(q, isDark))
                val glowColor = if (isDark) ACTIVE_GLOW_ORANGE else LIGHT_GLOW_BURNT_ORANGE
                val emberColor = if (isDark) EMBER_OUTER_RED_ORANGE else LIGHT_EMBER_DEEP_RUST
                glowShader = sweep(cx, cy, singleFeather(glowColor, q, GLOW_FEATHER_DEG))
                emberShader = sweep(cx, cy, singleFeather(emberColor, q, EMBER_FEATHER_DEG))
            }
            RingMode.OVERTIME -> {
                val coreColor = if (isDark) OVERTIME_CORE_CORAL else LIGHT_OVERTIME_CORE
                val glowColor = if (isDark) OVERTIME_GLOW_RED else LIGHT_OVERTIME_GLOW
                val emberColor = if (isDark) OVERTIME_EMBER_CRIMSON else LIGHT_OVERTIME_EMBER
                coreShader = sweep(cx, cy, singleFeather(coreColor, q, CORE_FEATHER_DEG))
                glowShader = sweep(cx, cy, singleFeather(glowColor, q, GLOW_FEATHER_DEG))
                emberShader = sweep(cx, cy, singleFeather(emberColor, q, EMBER_FEATHER_DEG))
            }
            RingMode.PAUSED -> {
                val pausedColor = if (isDark) PAUSED_COOLED_BRONZE else LIGHT_PAUSED_BRONZE
                coreShader = sweep(cx, cy, singleFeather(pausedColor, q, SOFT_FEATHER_DEG))
                glowShader = null
                emberShader = null
            }
        }
    }

    private fun buildFullGoldShader(cx: Float, cy: Float, isDark: Boolean): SweepGradient = SweepGradient(
        cx,
        cy,
        if (isDark) {
            intArrayOf(CORE_INCANDESCENT_GOLD, CORE_WHITE_HOT_GOLD, CORE_INCANDESCENT_GOLD, CORE_WHITE_HOT_GOLD, CORE_INCANDESCENT_GOLD)
        } else {
            intArrayOf(LIGHT_CORE_BURNISHED_GOLD, LIGHT_CORE_HOT_COPPER, LIGHT_CORE_BURNISHED_GOLD, LIGHT_CORE_HOT_COPPER, LIGHT_CORE_BURNISHED_GOLD)
        },
        floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    ).apply {
        matrix.setRotate(ARC_START_ANGLE, cx, cy)
        setLocalMatrix(matrix)
    }

    private fun sweep(cx: Float, cy: Float, spec: FeatherSpec): SweepGradient = SweepGradient(cx, cy, spec.colors, spec.positions).apply {
        matrix.setRotate(ARC_START_ANGLE, cx, cy)
        setLocalMatrix(matrix)
    }

    private fun thermalCoreFeather(progress: Float, isDark: Boolean): FeatherSpec {
        val active = ((ARC_SWEEP_ANGLE * progress) / FULL_CIRCLE_DEG_F).coerceIn(0.01f, 0.992f)
        val entryEnd = minOf(ENTRY_FEATHER_DEG / FULL_CIRCLE_DEG_F, active * 0.45f)
        val midPos = entryEnd + (active - entryEnd) * MID_FRAC_RATIO
        val fadeEnd = (active + CORE_FEATHER_DEG / FULL_CIRCLE_DEG_F).coerceIn(active + 0.006f, 0.998f)
        val span = fadeEnd - active
        val colors = if (isDark) {
            intArrayOf(
                CORE_FEATHER_TRANSPARENT,
                CORE_FEATHER_ORANGE,
                CORE_MOLTEN_AMBER,
                CORE_INCANDESCENT_GOLD,
                CORE_WHITE_HOT_GOLD,
                CORE_FEATHER_AMBER,
                CORE_FEATHER_ORANGE,
                CORE_FEATHER_TRANSPARENT,
                CORE_FEATHER_TRANSPARENT,
            )
        } else {
            intArrayOf(
                LIGHT_CORE_FEATHER_TRANSPARENT,
                LIGHT_CORE_FEATHER_ORANGE,
                LIGHT_CORE_BRONZE_AMBER,
                LIGHT_CORE_BURNISHED_GOLD,
                LIGHT_CORE_HOT_COPPER,
                LIGHT_CORE_FEATHER_AMBER,
                LIGHT_CORE_FEATHER_ORANGE,
                LIGHT_CORE_FEATHER_TRANSPARENT,
                LIGHT_CORE_FEATHER_TRANSPARENT,
            )
        }
        // Feather both ends of the incomplete arc so the bottom junction fades smoothly.
        return FeatherSpec(
            colors = colors,
            positions = floatArrayOf(
                0f,
                entryEnd * 0.45f,
                entryEnd,
                midPos,
                active,
                active + span * 0.30f,
                active + span * 0.65f,
                fadeEnd,
                1f,
            ),
        )
    }

    private fun singleFeather(base: Int, progress: Float, deg: Float): FeatherSpec {
        val active = ((ARC_SWEEP_ANGLE * progress) / FULL_CIRCLE_DEG_F).coerceIn(0.01f, 0.992f)
        val entryEnd = minOf(ENTRY_FEATHER_DEG / FULL_CIRCLE_DEG_F, active * 0.45f)
        val fadeEnd = (active + deg / FULL_CIRCLE_DEG_F).coerceIn(active + 0.006f, 0.998f)
        val span = fadeEnd - active
        return FeatherSpec(
            colors = intArrayOf(
                alpha(base, 0f),
                alpha(base, 0.40f),
                base,
                base,
                alpha(base, 0.48f),
                alpha(base, 0.16f),
                alpha(base, 0f),
                alpha(base, 0f),
            ),
            positions = floatArrayOf(0f, entryEnd * 0.45f, entryEnd, active, active + span * 0.40f, active + span * 0.72f, fadeEnd, 1f),
        )
    }

    private fun alpha(color: Int, ratio: Float): Int = AndroidColor.argb(
        (AndroidColor.alpha(color) * ratio).roundToInt(),
        AndroidColor.red(color),
        AndroidColor.green(color),
        AndroidColor.blue(color),
    )

    private fun updateGeometry(width: Float, height: Float, typeface: Typeface?) {
        if (cachedW == width && cachedH == height && cachedTypeface == typeface) return
        cachedW = width
        cachedH = height
        cachedTypeface = typeface
        cachedKey = null

        val minDim = minOf(width, height)
        val cx = width / 2f
        val cy = height / 2f
        val textSize = (minDim * TEXT_SIZE_RATIO).coerceAtLeast(MIN_TEXT_SIZE_PX)
        val radius = ((minDim / 2f) - (minDim * RING_INSET_RATIO)).coerceAtLeast(1f)

        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        arcPath.rewind()
        arcPath.addArc(arcRect, ARC_START_ANGLE, ARC_SWEEP_ANGLE)

        val resolved = typeface ?: Typeface.SERIF
        inactivePaint.typeface = resolved
        inactivePaint.textSize = textSize
        inactivePaint.textScaleX = 1f

        val arcLength = (2.0 * PI * radius * (ARC_SWEEP_ANGLE / FULL_CIRCLE_DEG)).toFloat()
        val targetWidth = arcLength * ARC_FILL_RATIO
        val measured = inactivePaint.measureText(ONE_RING_INSCRIPTION)
        val scaleX = if (measured > 0f) targetWidth / measured else 1f

        listOf(inactivePaint, emberPaint, glowPaint, corePaint).forEach { paint ->
            paint.typeface = resolved
            paint.textSize = textSize
            paint.textScaleX = scaleX
        }
        hOffset = (arcLength - targetWidth) / 2f
        vOffset = textSize * V_OFFSET_RATIO
    }
}

internal object TengwarFontCache {
    @Volatile
    private var typeface: Typeface? = null

    fun load(context: Context): Typeface? {
        typeface?.let { return it }
        val loaded = runCatching { ResourcesCompat.getFont(context, R.font.tngani) }.getOrNull()
        if (loaded != null) {
            typeface = loaded
        }
        return loaded
    }
}

private data class MobileRingLayerKey(
    val widthPx: Int,
    val heightPx: Int,
    val progressStep: Int,
    val status: SnapshotWearStatus,
    val isGoalReached: Boolean,
    val isOvertime24h: Boolean,
    val hasTypeface: Boolean,
    val isDark: Boolean,
)

private class MobileRingLayerCache {
    var lastKey: MobileRingLayerKey? = null
}

private const val PROGRESS_CACHE_STEPS = 400

@Composable
fun MobileOneRingIndicator(
    progress: Float,
    status: SnapshotWearStatus,
    isGoalReached: Boolean,
    isOvertime24h: Boolean,
    modifier: Modifier = Modifier,
    ringModifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val isDark = LocalPreciousMobilePalette.current.isDark
    val typeface = remember(context) { TengwarFontCache.load(context) }
    val renderer = remember { MobileOneRingRenderer() }
    val ringLayer = rememberGraphicsLayer().apply {
        compositingStrategy = CompositingStrategy.Offscreen
    }
    val layerCache = remember { MobileRingLayerCache() }
    val reducedMotion = rememberMobileReducedMotion()
    val animatedProgressState = animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) snap() else androidx.compose.animation.core.spring(),
        label = "mobileOneRingProgress",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize().then(ringModifier)) {
            val widthPx = size.width.roundToInt()
            val heightPx = size.height.roundToInt()
            if (widthPx <= 0 || heightPx <= 0) return@Canvas
            val currentProgress = animatedProgressState.value
            val key = MobileRingLayerKey(
                widthPx = widthPx,
                heightPx = heightPx,
                progressStep = (currentProgress * PROGRESS_CACHE_STEPS).roundToInt(),
                status = status,
                isGoalReached = isGoalReached,
                isOvertime24h = isOvertime24h,
                hasTypeface = typeface != null,
                isDark = isDark,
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
                            isDark = isDark,
                        )
                    }
                }
                layerCache.lastKey = key
            }
            drawLayer(ringLayer)
        }
        content()
    }
}

internal fun renderMobileOneRingBitmap(
    context: Context,
    sizePx: Int,
    progress: Float,
    status: SnapshotWearStatus,
    isGoalReached: Boolean,
    isOvertime24h: Boolean,
): Bitmap {
    val safeSize = sizePx.coerceAtLeast(1)
    val bitmap = createBitmap(safeSize, safeSize)
    val canvas = AndroidCanvas(bitmap)
    val typeface = TengwarFontCache.load(context)
    MobileOneRingRenderer().draw(
        canvas = canvas,
        width = safeSize.toFloat(),
        height = safeSize.toFloat(),
        typeface = typeface,
        progress = progress,
        status = status,
        isGoalReached = isGoalReached,
        isOvertime24h = isOvertime24h,
    )
    return bitmap
}
