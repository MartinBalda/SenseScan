package com.sensescan.ui

import android.app.Activity
import android.view.View
import android.widget.TextView
import com.sensescan.guidance.wording.NoticeKeys

/**
 * Why [ScanActivity] is not scanning, shown in [line] over the picture's place: the camera
 * permission, or a camera that is missing or does not start. The app that asked for the scan gets
 * the same reason as its result.
 */
internal class ScanCameraNotice(private val activity: Activity, private val line: TextView) {

    /** Why there is no camera to scan with, once known. [OpeningAnnouncements] says it. */
    var cameraError: ScanOutcome.Error? = null
        private set

    /**
     * The person denied the camera and has not allowed it since. Kept over a recreation, whose new
     * instance has to return the reason again.
     */
    var permissionDenied = false
        private set

    fun showPermissionRationale() = showAndAnnounce(activity.resources.wordingText(NoticeKeys.cameraPermissionRationale))

    fun showPermissionDenied() {
        showAndAnnounce(activity.resources.wordingText(NoticeKeys.cameraPermissionDenied))
        returnPermissionDenied()
    }

    /** The caller can tell a denied permission from a plain cancellation. */
    fun returnPermissionDenied() {
        permissionDenied = true
        returnError(scanErrorFor(activity.resources, ScanErrorReason.CAMERA_PERMISSION_DENIED))
    }

    fun showCameraError(reason: ScanErrorReason) {
        val error = scanErrorFor(activity.resources, reason)
        cameraError = error
        show(error.message)
        returnError(error)
    }

    /** The camera is tried again. Returns whether it had failed before. */
    fun clearCameraError(): Boolean {
        if (cameraError == null) return false
        cameraError = null
        hide()
        return true
    }

    /** Nothing keeps the camera from being used, so an earlier denial is stale too. */
    fun hide() {
        permissionDenied = false
        line.visibility = View.GONE
    }

    private fun showAndAnnounce(text: String) {
        show(text)
        line.announceForAccessibility(text)
    }

    private fun show(text: String) {
        line.text = text
        line.visibility = View.VISIBLE
    }

    private fun returnError(error: ScanOutcome.Error) =
        activity.setResult(Activity.RESULT_CANCELED, ScanContract.errorIntent(error.reason, error.message))
}
