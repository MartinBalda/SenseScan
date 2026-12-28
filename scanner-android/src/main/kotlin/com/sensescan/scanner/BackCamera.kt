package com.sensescan.scanner

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Log

/**
 * Whether the device has a camera on its back. Asked to the camera service and not to
 * `PackageManager.FEATURE_CAMERA`, which some devices with no camera declare too. When the service
 * cannot answer, the camera is taken to be there: starting it will tell.
 */
internal fun deviceHasBackCamera(context: Context): Boolean = try {
    val cameras = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    cameras.cameraIdList.any { id ->
        cameras.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
    }
} catch (error: Exception) {
    Log.w("SenseScanDiag", "The cameras could not be listed: ${error.javaClass.simpleName}")
    true
}
