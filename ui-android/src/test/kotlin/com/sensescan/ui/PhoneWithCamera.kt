package com.sensescan.ui

import android.app.Application
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowCameraCharacteristics

/** Robolectric's device has no camera unless told so; the phone of every test has one on its back. */
class PhoneWithCamera : Application() {
    override fun onCreate() {
        super.onCreate()
        addCamera(BACK_CAMERA, CameraCharacteristics.LENS_FACING_BACK)
    }

    fun addCamera(id: String, facing: Int) {
        val characteristics = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(characteristics).set(CameraCharacteristics.LENS_FACING, facing)
        shadowOf(cameras()).addCamera(id, characteristics)
    }

    fun removeBackCamera() = shadowOf(cameras()).removeCamera(BACK_CAMERA)

    private fun cameras() = getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private companion object {
        const val BACK_CAMERA = "0"
    }
}
