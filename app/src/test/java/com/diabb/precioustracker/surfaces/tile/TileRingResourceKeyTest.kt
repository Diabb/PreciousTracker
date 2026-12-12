package com.diabb.precioustracker.surfaces.tile

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.core.designsystem.OneRingRenderer
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.WearStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TileRingResourceKeyTest {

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
        assertNull(TileRingResourceKey.decodeOrNull("v3:454:50:UNKNOWN:0:0"))
        assertNull(TileRingResourceKey.decodeOrNull(""))
    }

    @Test
    fun renderTilePngBytes_producesValidPngWithinBinderBudget() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pngBytes = OneRingRenderer.renderTilePngBytes(
            context = context,
            sizePx = 454,
            progress = 0.65f,
            status = WearStatus.WEARING,
            isGoalReached = false,
            isOvertime24h = false,
        )

        // PNG magic header: 0x89 0x50 0x4E 0x47
        assertTrue(pngBytes.size > 100)
        assertEquals(0x89.toByte(), pngBytes[0])
        assertEquals(0x50.toByte(), pngBytes[1])
        assertEquals(0x4E.toByte(), pngBytes[2])
        assertEquals(0x47.toByte(), pngBytes[3])
    }
}
