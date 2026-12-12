package com.diabb.precioustracker.surfaces.tile

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.tiles.RequestBuilders
import com.diabb.precioustracker.PreciousTestRule
import com.diabb.precioustracker.core.designsystem.OneRingArcSpec
import com.diabb.precioustracker.core.designsystem.OneRingRenderer
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.WearStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class TileRingResourceKeyTest {
    @get:Rule
    val harness = PreciousTestRule(prefsFileName = "tile_prefs.preferences_pb")

    @Test
    fun encodeAndDecode_roundTripsAllFields() {
        val progress = ActiveWearProgress(
            status = WearStatus.WEARING,
            wornMillis = 8 * 3_600_000L,
            goalHours = 15,
            progress = 0.58f,
            isGoalReached = false,
            isOvertime24h = false,
        )
        val key = TileRingResourceKey.fromProgress(progress, sizePx = 454)
        val decoded = TileRingResourceKey.decodeOrNull(key.encode())

        assertEquals(key, decoded)
        assertEquals(58, decoded?.progressPercent)
        assertEquals(454, decoded?.sizePx)
    }

    @Test
    fun decodeOrNull_rejectsMalformedOrOutdatedVersion() {
        assertNull(TileRingResourceKey.decodeOrNull("v2_1"))
        assertNull(TileRingResourceKey.decodeOrNull("v3:454:50:WEARING:0:0"))
        assertNull(TileRingResourceKey.decodeOrNull("v4:454:50:UNKNOWN:0:0"))
        assertNull(TileRingResourceKey.decodeOrNull(""))
    }

    @Test
    fun tileFullCircle_clipArcNeverWrapsPast360OrOverlapsTail() {
        val renderer = OneRingRenderer(OneRingArcSpec.TileFullCircle)

        val (startLow, sweepLow) = renderer.computeClipArc(0.015f)
        assertEquals(90f, startLow, 0.01f)
        assertTrue(sweepLow in 1f..10f)

        val (startNearFull, sweepNearFull) = renderer.computeClipArc(0.995f)
        assertEquals(90f, startNearFull, 0.01f)
        assertTrue("Sweep must stay strictly below 360 to avoid Path.arcTo wrap", sweepNearFull < 360f)
        assertTrue(sweepNearFull > 350f)
    }

    @Test
    fun trackerOpenBottom_clipArcIncludesLeftOverhangMargin() {
        val renderer = OneRingRenderer(OneRingArcSpec.TrackerOpenBottom)
        val (start, sweep) = renderer.computeClipArc(0.5f)
        assertEquals(126f, start, 0.01f)
        assertEquals(144f, sweep, 0.01f)
    }

    @Test
    fun computeTimelineSlices_idleAndPausedProduceSingleSliceAndZeroFreshness() {
        val now = Instant.parse("2026-12-12T10:00:00Z")
        val idle = ActiveWearProgress(status = WearStatus.IDLE)
        val paused = ActiveWearProgress(status = WearStatus.PAUSED, wornMillis = 3_600_000L)

        val idleSlices = PreciousTileService.computeTimelineSlices(idle, now)
        val pausedSlices = PreciousTileService.computeTimelineSlices(paused, now)

        assertEquals(1, idleSlices.size)
        assertEquals(1, pausedSlices.size)
        assertEquals(PreciousTileService.IDLE_FRESHNESS_MS, PreciousTileService.freshnessIntervalFor(WearStatus.IDLE, idleSlices, now))
        assertEquals(PreciousTileService.IDLE_FRESHNESS_MS, PreciousTileService.freshnessIntervalFor(WearStatus.PAUSED, pausedSlices, now))
    }

    @Test
    fun computeTimelineSlices_wearingGeneratesMultiMinuteBatchAlignedToWornMinutes() {
        val now = Instant.parse("2026-12-12T10:00:15Z")
        val wearing = ActiveWearProgress(
            status = WearStatus.WEARING,
            wornMillis = 8 * 3_600_000L + 42 * 60_000L + 40_000L,
            goalHours = 15,
            progress = 0.58f,
        )

        val slices = PreciousTileService.computeTimelineSlices(wearing, now)

        assertEquals(PreciousTileService.MAX_TIMELINE_ENTRIES, slices.size)
        // First slice ends in 20s when wornMillis crosses 08:43:00
        assertEquals(20_000L, slices[0].endMillis - slices[0].startMillis)
        assertEquals(8 * 3_600_000L + 43 * 60_000L, slices[1].progress.wornMillis)
        assertEquals(60_000L, slices[1].endMillis - slices[1].startMillis)
        assertEquals(
            8 * 60_000L + 20_000L,
            PreciousTileService.freshnessIntervalFor(WearStatus.WEARING, slices, now),
        )
    }

    @Test
    fun computeTimelineSlices_stopsBeforeGoalReachedTransitionSoTileRefreshesRing() {
        val now = Instant.parse("2026-12-12T22:58:00Z")
        val nearGoal = ActiveWearProgress(
            status = WearStatus.WEARING,
            wornMillis = 15 * 3_600_000L - 2 * 60_000L,
            goalHours = 15,
            progress = 0.997f,
            isGoalReached = false,
        )

        val slices = PreciousTileService.computeTimelineSlices(nearGoal, now)

        assertEquals(2, slices.size)
        assertEquals(2 * 60_000L, PreciousTileService.freshnessIntervalFor(WearStatus.WEARING, slices, now))
    }

    @Test
    fun computeTimelineSlices_stopsBeforeOvertimeTransition() {
        val now = Instant.parse("2026-12-13T07:57:00Z")
        val nearOvertime = ActiveWearProgress(
            status = WearStatus.WEARING,
            wornMillis = 24 * 3_600_000L - 3 * 60_000L,
            goalHours = 15,
            progress = 1f,
            isGoalReached = true,
            isOvertime24h = false,
        )

        val slices = PreciousTileService.computeTimelineSlices(nearOvertime, now)

        assertEquals(3, slices.size)
        assertEquals(3 * 60_000L, PreciousTileService.freshnessIntervalFor(WearStatus.WEARING, slices, now))
    }

    @Test
    fun renderTileWebpBytes_producesCompactDecodableImageOverOpaqueBlack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bytes = OneRingRenderer.renderTileWebpBytes(
            context = context,
            sizePx = 454,
            progress = 0.65f,
            status = WearStatus.WEARING,
            isGoalReached = false,
            isOvertime24h = false,
        )

        assertTrue(bytes.size > 100)
        assertTrue("Expected compact image payload (< 60 KB), got ${bytes.size}", bytes.size < 60_000)

        // Real Android API 30+ produces RIFF/WEBP; Robolectric's Bitmap.compress falls back to PNG
        val isWebp = bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        val isPng = bytes.size >= 4 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        assertTrue("Expected WebP or PNG encoded image header", isWebp || isPng)
    }

    @Test
    fun tileService_toggleClickStartsSessionAndResourcesRequestCachesRingBytes() = runTest {
        val service = Robolectric.buildService(PreciousTileService::class.java).create().get().apply {
            controller = harness.controller
            timeSource = harness.timeSource
            ioDispatcher = harness.dispatcher
        }
        val deviceParams = DeviceParametersBuilders.DeviceParameters.Builder()
            .setScreenWidthDp(227)
            .setScreenHeightDp(227)
            .setScreenDensity(2f)
            .build()

        val tile = service.buildTile(
            requestParams = RequestBuilders.TileRequest.Builder()
                .setDeviceConfiguration(deviceParams)
                .build(),
            clickedId = "toggle_tracking",
        )

        assertEquals(PreciousTileService.MAX_TIMELINE_ENTRIES, tile.tileTimeline?.timelineEntries?.size)
        assertTrue(tile.freshnessIntervalMillis >= PreciousTileService.MIN_ACTIVE_FRESHNESS_MS)
        assertTrue(tile.resourcesVersion.startsWith("v4:454:0:WEARING:"))

        val resourcesRequest = RequestBuilders.ResourcesRequest.Builder()
            .setDeviceConfiguration(deviceParams)
            .setVersion(tile.resourcesVersion)
            .build()
        val firstResources = service.buildResources(resourcesRequest)
        val secondResources = service.buildResources(resourcesRequest)

        val firstRing = firstResources.idToImageMapping["one_ring_bg"]?.inlineResource?.data
        val secondRing = secondResources.idToImageMapping["one_ring_bg"]?.inlineResource?.data
        assertNotNull(firstRing)
        assertNotNull(secondRing)
        assertArrayEquals(firstRing, secondRing)
    }
}
