package com.application.multiflix

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppSmokeTest {
    @Test
    fun targetPackageAndApplicationClassAreWired() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.application.multiflix", context.packageName)
        assertTrue(context.applicationContext is MultiFlixApp)
    }
}
