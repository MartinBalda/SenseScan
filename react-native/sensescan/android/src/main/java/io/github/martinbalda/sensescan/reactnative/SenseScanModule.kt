package io.github.martinbalda.sensescan.reactnative

import android.app.Activity
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.BaseActivityEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.sensescan.ui.ChannelSettingsActivity
import com.sensescan.ui.ImageScanOutcomeContract
import com.sensescan.ui.ScanOutcome
import com.sensescan.ui.ScanOutcomeContract

/** Opens SenseScan's own screens and gives their answer back. It changes nothing in them. */
class SenseScanModule(context: ReactApplicationContext) : NativeSenseScanSpec(context) {

    /** Used on the main thread only. */
    private val requests = ScreenRequests { answer -> Arguments.makeNativeMap(answer) }

    private val listener = object : BaseActivityEventListener() {
        override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) =
            requests.answered(requestCode, resultCode, data)
    }

    init {
        context.addActivityEventListener(listener)
    }

    override fun scanWithCamera(returnAtOnce: Boolean, promise: Promise) =
        open(ScanOutcomeContract(returnAtOnce), promise)

    override fun scanFromImage(returnAtOnce: Boolean, promise: Promise) =
        open(ImageScanOutcomeContract(returnAtOnce), promise)

    override fun openSettings(promise: Promise) = onScreen(promise) { activity ->
        try {
            activity.startActivity(Intent(activity, ChannelSettingsActivity::class.java))
            promise.resolve(null)
        } catch (error: RuntimeException) {
            promise.reject("couldNotOpen", "SenseScan's settings could not open.", error)
        }
    }

    override fun invalidate() {
        reactApplicationContext.removeActivityEventListener(listener)
        reactApplicationContext.runOnUiQueueThread { requests.abandon() }
        super.invalidate()
    }

    private fun open(contract: ActivityResultContract<Unit, ScanOutcome>, promise: Promise) =
        onScreen(promise) { activity ->
            requests.open(activity, promise, contract::parseResult) {
                activity.startActivityForResult(contract.createIntent(activity, Unit), ScreenRequests.REQUEST_CODE)
            }
        }

    /** Calls arrive on React Native's thread; screens open on the main one. */
    private fun onScreen(promise: Promise, action: (Activity) -> Unit) {
        reactApplicationContext.runOnUiQueueThread {
            val activity = reactApplicationContext.currentActivity
            if (activity == null) promise.reject("noScreen", "The app has no screen open.") else action(activity)
        }
    }
}
