package com.diabb.precioustracker.mobile

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MobileSmokeInstrumentedTest {
    @Test
    fun appContextUsesExpectedPackageName() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(context.packageName.startsWith("com.diabb.precioustracker"))
    }
}
