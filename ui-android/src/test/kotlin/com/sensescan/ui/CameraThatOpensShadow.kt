package com.sensescan.ui

import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.sensescan.scanner.CodeScanner
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * CameraX cannot start under Robolectric, and [ScanActivity] now says so. Here the camera starts
 * and sees nothing; a test that needs a failure calls [ScanActivity.onCameraFailed].
 */
@Implements(CodeScanner::class)
class CameraThatOpensShadow {
    @Implementation
    @Suppress("UNUSED_PARAMETER")
    fun start(lifecycleOwner: LifecycleOwner, previewView: PreviewView?) = Unit
}
