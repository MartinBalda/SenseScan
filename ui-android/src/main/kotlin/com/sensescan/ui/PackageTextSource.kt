package com.sensescan.ui

import android.content.Context
import android.net.Uri
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.sensescan.guidance.text.TextReading
import com.sensescan.scanner.PackageTextScanner

/**
 * Where [PackageTextActivity] gets its text from: the live camera or one image. Results come on
 * the main thread, lines already ordered largest first, with the orientation they were read in (see
 * [TextReading]). A fake in the JVM tests; the real one
 * ([PackageTextSources.default]) needs the phone's camera and ML Kit.
 */
internal interface PackageTextSource {
    /** [listener] hears, each time the live camera starts to run, whether it has a flashlight. */
    fun whenCameraRuns(listener: (hasTorch: Boolean) -> Unit) = Unit

    /** Lights or puts out the running camera's flashlight; it goes out by itself when the camera stops. */
    fun setTorch(on: Boolean) = Unit

    fun startCamera(owner: LifecycleOwner, previewView: PreviewView, onLines: (TextReading) -> Unit, onError: () -> Unit)

    fun stopCamera()

    fun readImage(uri: Uri, onLines: (TextReading) -> Unit, onError: () -> Unit)

    fun close()
}

internal object PackageTextSources {
    fun default(context: Context): PackageTextSource = object : PackageTextSource {
        private val scanner = PackageTextScanner(context.applicationContext)

        override fun whenCameraRuns(listener: (hasTorch: Boolean) -> Unit) {
            scanner.onCameraRuns = listener
        }

        override fun setTorch(on: Boolean) = scanner.setTorch(on)

        override fun startCamera(owner: LifecycleOwner, previewView: PreviewView, onLines: (TextReading) -> Unit, onError: () -> Unit) =
            scanner.startCamera(owner, previewView, onLines, onError)

        override fun stopCamera() = scanner.stopCamera()

        override fun readImage(uri: Uri, onLines: (TextReading) -> Unit, onError: () -> Unit) =
            scanner.readImage(uri, onLines, onError)

        override fun close() = scanner.close()
    }
}
