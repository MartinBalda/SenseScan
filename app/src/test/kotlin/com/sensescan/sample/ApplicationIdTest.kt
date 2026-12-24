package com.sensescan.sample

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The published identity of the app and the API level it targets. A Play Store `applicationId` can never change once
 * released, so it is pinned here; the Kotlin namespace stays `com.sensescan.sample`.
 */
@RunWith(RobolectricTestRunner::class)
class ApplicationIdTest {

    @Test
    fun theInstalledPackageIsTheFinalApplicationId() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("io.github.martinbalda.sensescan", context.packageName)
    }

    @Test
    fun theAppTargetsAndroid16() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(36, context.applicationInfo.targetSdkVersion)
    }

    @Test
    fun theBuildConfigApplicationIdIsTheFinalApplicationId() {
        assertEquals("io.github.martinbalda.sensescan", BuildConfig.APPLICATION_ID)
    }
}
