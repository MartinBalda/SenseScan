package com.sensescan.ui

import android.app.Application
import android.content.pm.PackageManager
import org.robolectric.Shadows.shadowOf

/** Robolectric's device has no camera unless told so; the phone of every test has one on its back. */
class PhoneWithCamera : Application() {
    override fun onCreate() {
        super.onCreate()
        shadowOf(packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA, true)
    }
}
