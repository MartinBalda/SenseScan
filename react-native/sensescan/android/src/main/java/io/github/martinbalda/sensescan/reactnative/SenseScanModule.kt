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

    /** The screen that is open, waiting to answer. */
    private class Pending(val contract: ActivityResultContract<Unit, ScanOutcome>, val promise: Promise)

    private var pending: Pending? = null

    private val listener = object : BaseActivityEventListener() {
        override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) {
            if (requestCode != REQUEST_CODE) return
            val open = pending ?: return
            pending = null
            val outcome = open.contract.parseResult(resultCode, data)
            open.promise.resolve(Arguments.makeNativeMap(outcome.toAnswer()))
        }
    }

    init {
        context.addActivityEventListener(listener)
    }

    override fun scanWithCamera(returnAtOnce: Boolean, promise: Promise) =
        open(ScanOutcomeContract(returnAtOnce), promise)

    override fun scanFromImage(returnAtOnce: Boolean, promise: Promise) =
        open(ImageScanOutcomeContract(returnAtOnce), promise)

    override fun openSettings(promise: Promise) = onScreen(promise) { activity ->
        activity.startActivity(Intent(activity, ChannelSettingsActivity::class.java))
        promise.resolve(null)
    }

    override fun invalidate() {
        reactApplicationContext.removeActivityEventListener(listener)
        super.invalidate()
    }

    private fun open(contract: ActivityResultContract<Unit, ScanOutcome>, promise: Promise) =
        onScreen(promise) { activity ->
            // A second tap before the screen covers the button must not take the first one's answer.
            if (pending != null) {
                promise.reject("alreadyOpen", "A SenseScan screen is already open.")
                return@onScreen
            }
            pending = Pending(contract, promise)
            activity.startActivityForResult(contract.createIntent(activity, Unit), REQUEST_CODE)
        }

    /** Calls arrive on React Native's thread; screens open on the main one. */
    private fun onScreen(promise: Promise, action: (Activity) -> Unit) {
        reactApplicationContext.runOnUiQueueThread {
            val activity = reactApplicationContext.currentActivity
            if (activity == null) promise.reject("noScreen", "The app has no screen open.") else action(activity)
        }
    }

    private companion object {
        const val REQUEST_CODE = 0x5e5c
    }
}
