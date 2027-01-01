package com.diabb.precioustracker.feature.history

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.OneRingRangeArc
import com.diabb.precioustracker.core.designsystem.OneRingRangeDrawSpec
import com.diabb.precioustracker.core.designsystem.OneRingRangeRenderer
import com.diabb.precioustracker.core.designsystem.OneRingRenderer
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.designsystem.PreciousTokens
import com.diabb.precioustracker.core.domain.SegmentSummary
import com.diabb.precioustracker.feature.DialTestTags
import com.diabb.precioustracker.shared.domain.DurationFormat
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val LOW_RES_ROTARY_FEATURE = "android.hardware.rotaryencoder.lowres"
private const val LOW_RES_MIN_DELTA_PX = 1f
private const val ROTARY_STEP_PX = 36f
private const val MAX_ROTARY_STEPS_PER_EVENT = 4
private const val RING_DRAG_INNER_RATIO = 0.62f
private const val LEFT_EDGE_GUARD_RATIO = 0.10f
private const val HANDLE_HIT_DEGREES = 22f
private const val MIN_DIAL_DIAMETER_DP = 192f
private const val MAX_DIAL_DIAMETER_DP = 240f
private const val CARDINAL_INSET_RATIO = 0.100f
private const val CENTER_PAD_H_RATIO = 0.160f
private const val CENTER_PAD_V_RATIO = 0.125f
private const val PREVIEW_GOAL_HOURS = 15
private const val CHIP_GLOW_BLUR_PX = 18f

@Immutable
data class WearRangeDialState(
    val mode: DialMode,
    val selectedDate: LocalDate,
    val today: LocalDate,
    val now: Instant,
    val zoneId: ZoneId,
    val existingSegments: ImmutableList<SegmentSummary>,
    val startTime: LocalTime,
    val endTime: LocalTime,
)

@Immutable
private data class DialRingRenderData(
    val isRemovePalette: Boolean,
    val existingArcs: List<OneRingRangeArc>,
    val selectionArc: OneRingRangeArc?,
    val overlapArcs: List<OneRingRangeArc>,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val activeHandle: DialHandle,
    val nowMarkerDegrees: Float?,
    val maxMinuteToday: Int?,
    val stepMinutes: Int,
)

@Immutable
private data class DialCenterControlsState(
    val mode: DialMode,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val preview: DialPreview,
    val activeHandle: DialHandle,
    val precision: DialStepPrecision,
)

@Immutable
internal data class DialSizing(
    val cardinalInset: Dp,
    val cardinalFont: TextUnit,
    val centerPadH: Dp,
    val centerPadV: Dp,
    val statusFont: TextUnit,
    val statusGap: Dp,
    val deltaFont: TextUnit,
    val pillGap: Dp,
    val pillFont: TextUnit,
    val pillPadH: Dp,
    val pillPadV: Dp,
    val chipsTopGap: Dp,
    val chipSpacing: Dp,
    val chipCorner: Dp,
    val chipPadV: Dp,
    val chipLabelFont: TextUnit,
    val chipTimeFont24h: TextUnit,
    val chipTimeFont12h: TextUnit,
    val actionTopGap: Dp,
    val stepButtonSize: Dp,
    val confirmButtonSize: Dp,
    val stepIconSize: Dp,
    val confirmIconSize: Dp,
    val actionSpacing: Dp,
)

internal fun dialSizingFor(diameterDp: Float): DialSizing {
    val safeDiameter = diameterDp.coerceAtLeast(1f)
    val t = ((safeDiameter - MIN_DIAL_DIAMETER_DP) / (MAX_DIAL_DIAMETER_DP - MIN_DIAL_DIAMETER_DP)).coerceIn(0f, 1f)
    // Scale controls down proportionally if rendered on a container narrower than Wear OS minimum (192dp).
    val downScale = (safeDiameter / MIN_DIAL_DIAMETER_DP).coerceAtMost(1f)
    return DialSizing(
        cardinalInset = (safeDiameter * CARDINAL_INSET_RATIO).dp,
        cardinalFont = lerp(9.sp, 10.5.sp, t),
        centerPadH = (safeDiameter * CENTER_PAD_H_RATIO).dp,
        centerPadV = (safeDiameter * CENTER_PAD_V_RATIO).dp,
        statusFont = lerp(11.sp, 13.5.sp, t),
        statusGap = lerp(1.dp, 3.dp, t),
        deltaFont = lerp(16.sp, 20.5.sp, t),
        pillGap = lerp(6.dp, 8.dp, t),
        pillFont = lerp(10.sp, 11.5.sp, t),
        pillPadH = lerp(7.dp, 9.5.dp, t),
        pillPadV = lerp(2.dp, 3.5.dp, t),
        chipsTopGap = lerp(5.dp, 8.dp, t),
        chipSpacing = lerp(6.dp, 8.dp, t),
        chipCorner = lerp(10.dp, 13.dp, t),
        chipPadV = lerp(4.dp, 6.5.dp, t),
        chipLabelFont = lerp(9.sp, 10.5.sp, t),
        chipTimeFont24h = lerp(15.sp, 20.sp, t),
        chipTimeFont12h = lerp(12.sp, 14.5.sp, t),
        actionTopGap = lerp(6.dp, 9.dp, t),
        stepButtonSize = lerp(34.dp, 38.dp, t) * downScale,
        confirmButtonSize = lerp(40.dp, 46.dp, t) * downScale,
        stepIconSize = lerp(17.dp, 19.dp, t) * downScale,
        confirmIconSize = lerp(20.dp, 22.dp, t) * downScale,
        actionSpacing = lerp(10.dp, 13.dp, t) * downScale,
    )
}

@Immutable
private data class DialTimeChipStyle(val isSelected: Boolean, val isInConflict: Boolean, val is24Hour: Boolean, val sizing: DialSizing)

private data class RangeLayerCacheKey(val widthPx: Int, val heightPx: Int, val spec: OneRingRangeDrawSpec, val hasTypeface: Boolean)

internal val LocalDateSaver: Saver<LocalDate, Long> = Saver(
    save = { it.toEpochDay() },
    restore = { LocalDate.ofEpochDay(it) },
)

internal val LocalTimeSaver: Saver<LocalTime, Int> = Saver(
    save = { timeToMinuteOfDay(it) },
    restore = { minuteOfDayToTime(it) },
)

private fun wrappedAddWindowStartFor(state: WearRangeDialState): Instant? = if (state.mode == DialMode.ADD) {
    resolveAddTimeRange(
        selectedDate = state.selectedDate,
        startTime = state.startTime,
        endTime = state.endTime,
        now = state.now,
        zone = state.zoneId,
    )?.takeIf { it.wrapsToPreviousDay }?.startInstant
} else {
    null
}

private class RangeLayerCache {
    var lastKey: RangeLayerCacheKey? = null
}

@Composable
fun WearRangeDial(
    state: WearRangeDialState,
    onStartTimeChange: (LocalTime) -> Unit,
    onEndTimeChange: (LocalTime) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeHandle by rememberSaveable { mutableStateOf(DialHandle.START) }
    var precision by rememberSaveable { mutableStateOf(DialStepPrecision.FIVE_MIN) }
    var rotaryAccum by remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    val isLowResRotary = remember(context) {
        context.packageManager.hasSystemFeature(LOW_RES_ROTARY_FEATURE)
    }
    val haptic = LocalHapticFeedback.current

    val maxMinuteToday = remember(state.mode, state.selectedDate, state.today, state.now, state.zoneId) {
        if (state.mode == DialMode.REMOVE && state.selectedDate == state.today) {
            timeToMinuteOfDay(state.now.atZone(state.zoneId).toLocalTime())
        } else {
            null
        }
    }

    val preview = remember(state) {
        computeDialPreview(
            mode = state.mode,
            selectedDate = state.selectedDate,
            startTime = state.startTime,
            endTime = state.endTime,
            now = state.now,
            zone = state.zoneId,
            segments = state.existingSegments,
        )
    }

    val wrappedAddWindowStart = remember(state.mode, state.selectedDate, state.startTime, state.endTime, state.now, state.zoneId) {
        wrappedAddWindowStartFor(state)
    }
    val existingArcs = remember(state.existingSegments, state.mode, state.selectedDate, state.now, state.zoneId, wrappedAddWindowStart) {
        segmentsToDialArcs(
            segments = state.existingSegments,
            mode = state.mode,
            selectedDate = state.selectedDate,
            now = state.now,
            zone = state.zoneId,
            wrappedAddWindowStart = wrappedAddWindowStart,
        ).map { OneRingRangeArc(it.startDegrees, it.sweepDegrees) }
    }
    val selectionArc = remember(state.startTime, state.endTime) {
        selectionToDialArc(state.startTime, state.endTime)?.let { OneRingRangeArc(it.startDegrees, it.sweepDegrees) }
    }
    val overlapArcs = remember(preview.overlapArcs) {
        preview.overlapArcs.map { OneRingRangeArc(it.startDegrees, it.sweepDegrees) }
    }
    val nowMarkerDegrees = remember(state.selectedDate, state.today, state.now, state.zoneId) {
        if (state.selectedDate == state.today) {
            minuteToDialDegrees(timeToMinuteOfDay(state.now.atZone(state.zoneId).toLocalTime()))
        } else {
            null
        }
    }

    val applyStep: (Int) -> Unit = { steps ->
        if (steps != 0) {
            val current = if (activeHandle == DialHandle.START) state.startTime else state.endTime
            val updated = stepDialTime(
                current = current,
                stepDelta = steps,
                stepMinutes = precision.minutes,
                maxMinuteToday = maxMinuteToday,
            )
            if (updated != current) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                if (activeHandle == DialHandle.START) onStartTimeChange(updated) else onEndTimeChange(updated)
            }
        }
    }

    val isRemovePalette = state.mode == DialMode.REMOVE || !preview.isValid
    val ringData = DialRingRenderData(
        isRemovePalette = isRemovePalette,
        existingArcs = existingArcs,
        selectionArc = selectionArc,
        overlapArcs = overlapArcs,
        startTime = state.startTime,
        endTime = state.endTime,
        activeHandle = activeHandle,
        nowMarkerDegrees = nowMarkerDegrees,
        maxMinuteToday = maxMinuteToday,
        stepMinutes = precision.minutes,
    )

    val centerState = DialCenterControlsState(
        mode = state.mode,
        startTime = state.startTime,
        endTime = state.endTime,
        preview = preview,
        activeHandle = activeHandle,
        precision = precision,
    )

    ScreenScaffold(
        modifier = modifier,
        timeText = {},
    ) {
        BoxWithConstraints(
            // onRotaryScrollEvent and requestFocusOnHierarchyActive must precede focusable() so
            // rotary events bubbling from the focused node (or any child) are intercepted here and
            // Navigation 3 / Wear hierarchicalFocusGroup keeps rotary focus active.
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .onRotaryScrollEvent { event ->
                    val (steps, nextAccum) = consumeRotaryDelta(
                        delta = event.verticalScrollPixels,
                        isLowResRotary = isLowResRotary,
                        currentAccum = rotaryAccum,
                    )
                    rotaryAccum = nextAccum
                    if (steps != 0) applyStep(steps)
                    true
                }
                .requestFocusOnHierarchyActive()
                .focusable(),
            contentAlignment = Alignment.Center,
        ) {
            val diameterDp = minOf(maxWidth, maxHeight).value
            val sizing = remember(diameterDp) { dialSizingFor(diameterDp) }

            OneRingRangeCanvas(
                data = ringData,
                onSelectHandle = { activeHandle = it },
                onDragTime = { handle, time ->
                    val current = if (handle == DialHandle.START) state.startTime else state.endTime
                    if (time != current) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        if (handle == DialHandle.START) onStartTimeChange(time) else onEndTimeChange(time)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            DialCardinalLabels(sizing = sizing, modifier = Modifier.fillMaxSize())

            DialCenterContent(
                controls = centerState,
                sizing = sizing,
                onSelectHandle = { activeHandle = it },
                onCyclePrecision = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    precision = precision.next()
                },
                onStep = applyStep,
                onConfirm = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onConfirm()
                },
                modifier = Modifier.padding(horizontal = sizing.centerPadH, vertical = sizing.centerPadV),
            )
        }
    }
}

/**
 * Converts a rotary scroll delta into discrete dial steps and updated sub-step accumulator.
 * Physical detented bezels ([isLowResRotary]) emit one large delta per detent and map 1 detent
 * to 1 precision step; high-res crowns accumulate pixels against [ROTARY_STEP_PX].
 */
private fun consumeRotaryDelta(delta: Float, isLowResRotary: Boolean, currentAccum: Float): Pair<Int, Float> {
    if (isLowResRotary) {
        val step = if (abs(delta) > LOW_RES_MIN_DELTA_PX) (if (delta > 0f) 1 else -1) else 0
        return step to 0f
    }
    val baseAccum = if (currentAccum != 0f && (delta > 0f) != (currentAccum > 0f)) 0f else currentAccum
    val updatedAccum = baseAccum + delta
    val rawSteps = (updatedAccum / ROTARY_STEP_PX).toInt()
    return if (rawSteps != 0) {
        val clamped = rawSteps.coerceIn(-MAX_ROTARY_STEPS_PER_EVENT, MAX_ROTARY_STEPS_PER_EVENT)
        clamped to (updatedAccum - rawSteps * ROTARY_STEP_PX)
    } else {
        0 to updatedAccum
    }
}

@Composable
private fun OneRingRangeCanvas(
    data: DialRingRenderData,
    onSelectHandle: (DialHandle) -> Unit,
    onDragTime: (DialHandle, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val typeface: Typeface? = remember(context) {
        OneRingRenderer.loadTengwarTypeface(context)
    }
    val renderer = remember { OneRingRangeRenderer() }
    val ringLayer = rememberGraphicsLayer().apply {
        compositingStrategy = CompositingStrategy.Offscreen
    }
    val layerCache = remember { RangeLayerCache() }
    val latestData by rememberUpdatedState(data)
    val latestOnSelect by rememberUpdatedState(onSelectHandle)
    val latestOnDrag by rememberUpdatedState(onDragTime)

    val drawSpec = remember(data) {
        OneRingRangeDrawSpec(
            isRemovePalette = data.isRemovePalette,
            existingArcs = data.existingArcs,
            selectionArc = data.selectionArc,
            overlapArcs = data.overlapArcs,
            startHandleDegrees = minuteToDialDegrees(timeToMinuteOfDay(data.startTime)),
            endHandleDegrees = minuteToDialDegrees(timeToMinuteOfDay(data.endTime)),
            isStartHandleActive = data.activeHandle == DialHandle.START,
            nowMarkerDegrees = data.nowMarkerDegrees,
        )
    }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerRadius = minOf(cx, cy)
                val dist = hypot(down.position.x - cx, down.position.y - cy)
                if (dist < outerRadius * RING_DRAG_INNER_RATIO || down.position.x < size.width * LEFT_EDGE_GUARD_RATIO) {
                    return@awaitEachGesture
                }
                val touchDeg = offsetToClockwiseDegrees(down.position, cx, cy)
                val snapshot = latestData
                val startClockwise = (minuteToDialDegrees(timeToMinuteOfDay(snapshot.startTime)) - TOP_ANGLE_OFFSET_DEGREES + DEGREES_PER_CIRCLE) %
                    DEGREES_PER_CIRCLE
                val endClockwise = (minuteToDialDegrees(timeToMinuteOfDay(snapshot.endTime)) - TOP_ANGLE_OFFSET_DEGREES + DEGREES_PER_CIRCLE) %
                    DEGREES_PER_CIRCLE
                val distToStart = angularDistance(touchDeg, startClockwise)
                val distToEnd = angularDistance(touchDeg, endClockwise)
                val targetHandle = when {
                    distToStart <= HANDLE_HIT_DEGREES && distToStart <= distToEnd -> DialHandle.START
                    distToEnd <= HANDLE_HIT_DEGREES -> DialHandle.END
                    else -> snapshot.activeHandle
                }
                latestOnSelect(targetHandle)
                latestOnDrag(targetHandle, angleToDialTime(touchDeg, snapshot.stepMinutes, snapshot.maxMinuteToday))

                var dragging = true
                while (dragging) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) {
                        dragging = false
                    } else {
                        change.consume()
                        val moveDeg = offsetToClockwiseDegrees(change.position, cx, cy)
                        val live = latestData
                        latestOnDrag(targetHandle, angleToDialTime(moveDeg, live.stepMinutes, live.maxMinuteToday))
                    }
                }
            }
        },
    ) {
        val widthPx = size.width.roundToInt()
        val heightPx = size.height.roundToInt()
        if (widthPx <= 0 || heightPx <= 0) return@Canvas
        val key = RangeLayerCacheKey(
            widthPx = widthPx,
            heightPx = heightPx,
            spec = drawSpec,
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
                        spec = drawSpec,
                    )
                }
            }
            layerCache.lastKey = key
        }
        drawLayer(ringLayer)
    }
}

@Composable
private fun DialCardinalLabels(sizing: DialSizing, modifier: Modifier = Modifier) {
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = sizing.cardinalFont,
        lineHeight = sizing.cardinalFont,
    )
    Box(
        modifier = modifier
            .padding(sizing.cardinalInset)
            .clearAndSetSemantics {},
    ) {
        Text(text = "0", style = labelStyle, color = PreciousTokens.DialCardinalGold, modifier = Modifier.align(Alignment.TopCenter))
        Text(text = "6", style = labelStyle, color = PreciousTokens.DialCardinalGold, modifier = Modifier.align(Alignment.CenterEnd))
        Text(text = "12", style = labelStyle, color = PreciousTokens.DialCardinalGold, modifier = Modifier.align(Alignment.BottomCenter))
        Text(text = "18", style = labelStyle, color = PreciousTokens.DialCardinalGold, modifier = Modifier.align(Alignment.CenterStart))
    }
}

@Composable
private fun DialCenterContent(
    controls: DialCenterControlsState,
    sizing: DialSizing,
    onSelectHandle: (DialHandle) -> Unit,
    onCyclePrecision: () -> Unit,
    onStep: (Int) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val locale = LocalConfiguration.current.locales[0]
    val isWarning = controls.preview.validation == DialValidation.OVERLAP ||
        controls.preview.validation == DialValidation.FUTURE_END ||
        controls.preview.validation == DialValidation.NO_WEAR
    val useLavaAccent = controls.mode == DialMode.REMOVE || isWarning

    val shortDatePattern = stringResource(R.string.history_short_date_pattern)
    val previousDayLabel = controls.preview.previousDayTargetDate?.let { targetDate ->
        val formatter = remember(shortDatePattern, locale) {
            java.time.format.DateTimeFormatter.ofPattern(shortDatePattern, locale)
        }
        stringResource(R.string.dial_status_previous_day, formatter.format(targetDate))
    }
    val statusText = when (controls.preview.validation) {
        DialValidation.OVERLAP -> stringResource(R.string.dial_status_overlap)
        DialValidation.FUTURE_END -> stringResource(R.string.dial_status_future)
        DialValidation.NO_WEAR -> stringResource(R.string.dial_status_no_wear)
        DialValidation.VALID, DialValidation.INVALID_RANGE -> when {
            controls.mode == DialMode.REMOVE && controls.preview.validation == DialValidation.VALID && previousDayLabel != null ->
                previousDayLabel
            controls.mode == DialMode.REMOVE -> stringResource(R.string.dial_mode_remove)
            else -> stringResource(R.string.dial_mode_add)
        }
    }
    val statusColor = if (isWarning) PreciousTokens.LavaEmber else MaterialTheme.colorScheme.onSurfaceVariant

    val deltaText = if (controls.preview.deltaMillis > 0L) {
        val sign = if (controls.mode == DialMode.REMOVE) "-" else "+"
        "$sign${DurationFormat.formatCompact(controls.preview.deltaMillis)}"
    } else {
        "0m"
    }
    val deltaColor = when {
        useLavaAccent && controls.preview.deltaMillis > 0L -> PreciousTokens.LavaEmber
        controls.preview.isValid -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val startText = DurationFormat.formatLocalTime(controls.startTime.hour, controls.startTime.minute, is24Hour, locale)
    val endText = DurationFormat.formatLocalTime(controls.endTime.hour, controls.endTime.minute, is24Hour, locale)
    val activeLabel = stringResource(
        if (controls.activeHandle == DialHandle.START) R.string.dial_start_label else R.string.dial_end_label,
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = sizing.statusFont,
                lineHeight = sizing.statusFont,
                fontWeight = FontWeight.Medium,
            ),
            color = statusColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag(DialTestTags.STATUS_TEXT),
        )
        Spacer(modifier = Modifier.height(sizing.statusGap))
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = deltaText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = sizing.deltaFont,
                    lineHeight = sizing.deltaFont,
                    fontWeight = FontWeight.Bold,
                ),
                color = deltaColor,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag(DialTestTags.DELTA_TEXT),
            )
            Spacer(modifier = Modifier.width(sizing.pillGap))
            DialPrecisionPill(
                stepMinutes = controls.precision.minutes,
                sizing = sizing,
                onClick = onCyclePrecision,
                modifier = Modifier.testTag(DialTestTags.PRECISION_BUTTON),
            )
        }
        Spacer(modifier = Modifier.height(sizing.chipsTopGap))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(sizing.chipSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DialTimeChip(
                label = stringResource(R.string.dial_start_label),
                timeText = startText,
                style = DialTimeChipStyle(
                    isSelected = controls.activeHandle == DialHandle.START,
                    isInConflict = controls.preview.startInConflict,
                    is24Hour = is24Hour,
                    sizing = sizing,
                ),
                onClick = { onSelectHandle(DialHandle.START) },
                modifier = Modifier
                    .weight(1f)
                    .testTag(DialTestTags.START_CHIP),
            )
            DialTimeChip(
                label = stringResource(R.string.dial_end_label),
                timeText = endText,
                style = DialTimeChipStyle(
                    isSelected = controls.activeHandle == DialHandle.END,
                    isInConflict = controls.preview.endInConflict,
                    is24Hour = is24Hour,
                    sizing = sizing,
                ),
                onClick = { onSelectHandle(DialHandle.END) },
                modifier = Modifier
                    .weight(1f)
                    .testTag(DialTestTags.END_CHIP),
            )
        }
        Spacer(modifier = Modifier.height(sizing.actionTopGap))
        DialActionBar(
            mode = controls.mode,
            activeHandleLabel = activeLabel,
            stepMinutes = controls.precision.minutes,
            canConfirm = controls.preview.isValid,
            sizing = sizing,
            onDecrease = { onStep(-1) },
            onIncrease = { onStep(1) },
            onConfirm = onConfirm,
        )
    }
}

@Composable
private fun DialPrecisionPill(stepMinutes: Int, sizing: DialSizing, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val label = stringResource(R.string.dial_step_label, stepMinutes)
    val a11y = pluralStringResource(R.plurals.dial_a11y_step, stepMinutes, stepMinutes)
    Box(
        modifier = modifier
            .clip(shape)
            .background(PreciousTokens.DialSurfaceDark)
            .border(width = 1.2.dp, color = PreciousTokens.DialStepBorder, shape = shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = a11y }
            .padding(horizontal = sizing.pillPadH, vertical = sizing.pillPadV),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = sizing.pillFont,
                lineHeight = sizing.pillFont,
                fontWeight = FontWeight.Medium,
            ),
            color = PreciousTokens.DialStepText,
            maxLines = 1,
        )
    }
}

@Composable
private fun DialTimeChip(label: String, timeText: String, style: DialTimeChipStyle, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(style.sizing.chipCorner)
    val bgColor = when {
        style.isSelected -> PreciousTokens.DialSelectedFill
        style.isInConflict -> PreciousTokens.ConflictCrimsonTint
        else -> PreciousTokens.DialSurfaceDark
    }
    val borderColor = when {
        style.isSelected -> PreciousTokens.DialSelectedBorder
        style.isInConflict -> PreciousTokens.ConflictCrimsonBorder
        else -> PreciousTokens.DialOutlineSubtle
    }
    val borderWidth = when {
        style.isSelected -> 1.8.dp
        style.isInConflict -> 1.25.dp
        else -> 1.dp
    }
    val labelColor = when {
        style.isSelected -> PreciousTokens.DialSelectedBorder
        style.isInConflict -> PreciousTokens.LavaEmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val glowPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PreciousTokens.DialSelectedGlow.toArgb()
            maskFilter = BlurMaskFilter(CHIP_GLOW_BLUR_PX, BlurMaskFilter.Blur.NORMAL)
        }
    }
    val timeFont = if (style.is24Hour) style.sizing.chipTimeFont24h else style.sizing.chipTimeFont12h

    val glowModifier = if (style.isSelected) {
        Modifier.drawBehind {
            val radiusPx = style.sizing.chipCorner.toPx()
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radiusPx, radiusPx, glowPaint)
            }
        }
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .then(glowModifier)
            .clip(shape)
            .background(bgColor)
            .border(width = borderWidth, color = borderColor, shape = shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                selected = style.isSelected
                contentDescription = "$label $timeText"
            }
            .padding(horizontal = 4.dp, vertical = style.sizing.chipPadV),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = style.sizing.chipLabelFont,
                lineHeight = style.sizing.chipLabelFont,
                fontWeight = FontWeight.Medium,
            ),
            color = labelColor,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = timeText,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = timeFont,
                lineHeight = timeFont,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun DialActionBar(
    mode: DialMode,
    activeHandleLabel: String,
    stepMinutes: Int,
    canConfirm: Boolean,
    sizing: DialSizing,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onConfirm: () -> Unit,
) {
    val decreaseDesc = stringResource(R.string.dial_a11y_decrease, activeHandleLabel, stepMinutes)
    val increaseDesc = stringResource(R.string.dial_a11y_increase, activeHandleLabel, stepMinutes)
    val confirmDesc = stringResource(
        if (mode == DialMode.REMOVE) R.string.dial_a11y_confirm_remove else R.string.dial_a11y_confirm_add,
    )
    val stepButtonColors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = PreciousTokens.DialSurfaceDark,
        contentColor = PreciousTokens.DialStepIcon,
    )
    val confirmColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = if (mode == DialMode.REMOVE) PreciousTokens.LavaConfirm else MaterialTheme.colorScheme.primary,
        contentColor = if (mode == DialMode.REMOVE) PreciousTokens.OnLavaConfirm else MaterialTheme.colorScheme.onPrimary,
        disabledContainerColor = PreciousTokens.DialConfirmDisabledBg,
        disabledContentColor = PreciousTokens.DialConfirmDisabledIcon,
    )
    val confirmBorderColor = when {
        !canConfirm -> PreciousTokens.DialConfirmDisabledBorder
        mode == DialMode.REMOVE -> PreciousTokens.LavaEmber
        else -> PreciousTokens.DialSelectedBorder
    }

    val stepBorder = BorderStroke(1.dp, PreciousTokens.DialOutlineSubtle)
    val confirmBorder = BorderStroke(1.2.dp, confirmBorderColor)

    Row(
        horizontalArrangement = Arrangement.spacedBy(sizing.actionSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(
            onClick = onDecrease,
            colors = stepButtonColors,
            border = stepBorder,
            modifier = Modifier
                .size(sizing.stepButtonSize)
                .testTag(DialTestTags.DECREASE_BUTTON),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_remove),
                contentDescription = decreaseDesc,
                modifier = Modifier.size(sizing.stepIconSize),
            )
        }
        FilledIconButton(
            onClick = onConfirm,
            enabled = canConfirm,
            colors = confirmColors,
            border = confirmBorder,
            modifier = Modifier
                .size(sizing.confirmButtonSize)
                .testTag(DialTestTags.CONFIRM_BUTTON),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = confirmDesc,
                modifier = Modifier.size(sizing.confirmIconSize),
            )
        }
        FilledTonalIconButton(
            onClick = onIncrease,
            colors = stepButtonColors,
            border = stepBorder,
            modifier = Modifier
                .size(sizing.stepButtonSize)
                .testTag(DialTestTags.INCREASE_BUTTON),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_add),
                contentDescription = increaseDesc,
                modifier = Modifier.size(sizing.stepIconSize),
            )
        }
    }
}

private fun offsetToClockwiseDegrees(position: Offset, cx: Float, cy: Float): Float {
    val rad = atan2((position.y - cy).toDouble(), (position.x - cx).toDouble())
    val degFromRight = Math.toDegrees(rad).toFloat()
    return ((degFromRight - TOP_ANGLE_OFFSET_DEGREES) % DEGREES_PER_CIRCLE + DEGREES_PER_CIRCLE) % DEGREES_PER_CIRCLE
}

private fun angularDistance(aDeg: Float, bDeg: Float): Float {
    val diff = abs(aDeg - bDeg) % DEGREES_PER_CIRCLE
    return minOf(diff, DEGREES_PER_CIRCLE - diff)
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
private fun WearRangeDialRemovePreview() {
    val date = LocalDate.of(2026, 11, 28)
    val now = Instant.parse("2026-11-28T16:37:00Z")
    PreciousTheme {
        WearRangeDial(
            state = WearRangeDialState(
                mode = DialMode.REMOVE,
                selectedDate = date,
                today = date,
                now = now,
                zoneId = ZoneId.of("UTC"),
                existingSegments = persistentListOf(
                    SegmentSummary(Instant.parse("2026-11-28T07:00:00Z"), Instant.parse("2026-11-28T16:37:00Z")),
                ),
                startTime = LocalTime.of(14, 0),
                endTime = LocalTime.of(15, 30),
            ),
            onStartTimeChange = {},
            onEndTimeChange = {},
            onConfirm = {},
        )
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
private fun WearRangeDialAddPreview() {
    val date = LocalDate.of(2026, 11, 27)
    val today = LocalDate.of(2026, 11, 28)
    val now = Instant.parse("2026-11-28T16:37:00Z")
    PreciousTheme {
        WearRangeDial(
            state = WearRangeDialState(
                mode = DialMode.ADD,
                selectedDate = date,
                today = today,
                now = now,
                zoneId = ZoneId.of("UTC"),
                existingSegments = persistentListOf(
                    SegmentSummary(Instant.parse("2026-11-27T01:00:00Z"), Instant.parse("2026-11-27T05:00:00Z")),
                ),
                startTime = LocalTime.of(8, 0),
                endTime = LocalTime.of(8, 0).plusHours(PREVIEW_GOAL_HOURS.toLong()),
            ),
            onStartTimeChange = {},
            onEndTimeChange = {},
            onConfirm = {},
        )
    }
}
