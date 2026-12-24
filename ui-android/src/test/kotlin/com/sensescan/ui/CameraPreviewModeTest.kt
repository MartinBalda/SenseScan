package com.sensescan.ui

import android.app.Application
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.camera.view.PreviewView
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * On a POCO C75 (Android 16) the live preview froze a second or two after opening, while the
 * analysis kept running and the voice kept guiding. Both camera screens draw the preview the
 * compatible way (a TextureView), which avoids the SurfaceView freeze some devices have.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CameraPreviewModeTest {

    private val context get() = ContextThemeWrapper(
        ApplicationProvider.getApplicationContext<Application>(),
        androidx.appcompat.R.style.Theme_AppCompat_Light,
    )

    private fun previewIn(layout: Int, id: Int): PreviewView {
        val root: View = LayoutInflater.from(context).inflate(layout, null)
        return root.findViewById(id)
    }

    @Test
    fun `the scan screen draws its preview in compatible mode`() {
        val preview = previewIn(R.layout.activity_scan, R.id.previewView)
        assertEquals(PreviewView.ImplementationMode.COMPATIBLE, preview.implementationMode)
    }

    @Test
    fun `the product text screen draws its preview in compatible mode`() {
        val preview = previewIn(R.layout.activity_package_text, R.id.packageTextPreview)
        assertEquals(PreviewView.ImplementationMode.COMPATIBLE, preview.implementationMode)
    }
}
