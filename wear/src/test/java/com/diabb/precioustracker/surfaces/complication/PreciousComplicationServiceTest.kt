package com.diabb.precioustracker.surfaces.complication

import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.TimeDifferenceComplicationText
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.WearStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class PreciousComplicationServiceTest {

    @Test
    fun wearingComplication_usesLiveTimeDifferenceTextAndDynamicRangedValue() {
        val service = Robolectric.buildService(PreciousComplicationService::class.java).create().get()
        val now = Instant.parse("2026-12-12T12:00:00Z")
        val progress = ActiveWearProgress(
            status = WearStatus.WEARING,
            wornMillis = 8 * 3_600_000L + 30 * 60_000L,
            goalHours = 15,
            progress = 8.5f / 15f,
        )

        val shortText = service.buildComplicationForProgress(
            type = ComplicationType.SHORT_TEXT,
            progress = progress,
            now = now,
            tapAction = null,
        ) as ShortTextComplicationData
        assertTrue(shortText.text is TimeDifferenceComplicationText)
        assertTrue(shortText.contentDescription is TimeDifferenceComplicationText)

        val ranged = service.buildComplicationForProgress(
            type = ComplicationType.RANGED_VALUE,
            progress = progress,
            now = now,
            tapAction = null,
        ) as RangedValueComplicationData
        assertTrue(ranged.text is TimeDifferenceComplicationText)
        assertTrue(ranged.contentDescription is TimeDifferenceComplicationText)
        assertNotNull(ranged.dynamicValue)
        assertEquals(15f, ranged.max, 0.001f)
    }

    @Test
    fun pausedAndIdleComplications_stayStaticWithoutDynamicValue() {
        val service = Robolectric.buildService(PreciousComplicationService::class.java).create().get()
        val now = Instant.parse("2026-12-12T12:00:00Z")
        val paused = ActiveWearProgress(
            status = WearStatus.PAUSED,
            wornMillis = 4 * 3_600_000L,
            goalHours = 15,
            progress = 4f / 15f,
        )

        val shortText = service.buildComplicationForProgress(
            type = ComplicationType.SHORT_TEXT,
            progress = paused,
            now = now,
            tapAction = null,
        ) as ShortTextComplicationData
        assertTrue(shortText.text is PlainComplicationText)

        val ranged = service.buildComplicationForProgress(
            type = ComplicationType.RANGED_VALUE,
            progress = paused,
            now = now,
            tapAction = null,
        ) as RangedValueComplicationData
        assertTrue(ranged.text is PlainComplicationText)
        assertNull(ranged.dynamicValue)
        assertEquals(4f, ranged.value, 0.001f)
    }
}
