package com.diabb.precioustracker

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainActivityLaunchConfigTest {

    @Test
    fun createLaunchIntent_matchesLauncherEntryWithoutTaskFlags() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = MainActivity.createLaunchIntent(context)

        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertTrue(intent.hasCategory(Intent.CATEGORY_LAUNCHER))
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(0, intent.flags)
    }

    @Test
    fun manifestMainActivity_usesSingleTaskAndPackageTaskAffinity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val activityInfo = context.packageManager.getActivityInfo(
            ComponentName(context, MainActivity::class.java),
            0,
        )

        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, activityInfo.launchMode)
        assertEquals(context.packageName, activityInfo.taskAffinity)
    }
}
