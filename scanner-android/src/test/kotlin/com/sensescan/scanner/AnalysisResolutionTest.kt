package com.sensescan.scanner

import android.util.Size
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionStrategy
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** M6: CameraX's unconfigured analysis default is about 640x480, too coarse for a dense QR. */
class AnalysisResolutionTest {

    @Test
    fun `the analysis targets 1280 by 720`() {
        assertEquals(1280, AnalysisResolution.TARGET_WIDTH)
        assertEquals(720, AnalysisResolution.TARGET_HEIGHT)
    }

    @Test
    fun `the target is above the 640 by 480 CameraX default`() {
        assertTrue(AnalysisResolution.TARGET_WIDTH * AnalysisResolution.TARGET_HEIGHT > 640 * 480)
    }
}

/** The selector itself, read back: what CameraX is actually asked for. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnalysisResolutionSelectorTest {

    private val selector = AnalysisResolution.selector()

    @Test
    fun `it keeps the 4 to 3 ratio of the preview`() {
        assertEquals(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY, selector.aspectRatioStrategy)
    }

    @Test
    fun `it is bounded at 1280 by 720, closest higher size first, then lower`() {
        val strategy = assertNotNull(selector.resolutionStrategy)
        assertEquals(Size(1280, 720), strategy.boundSize)
        assertEquals(ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER, strategy.fallbackRule)
    }
}
