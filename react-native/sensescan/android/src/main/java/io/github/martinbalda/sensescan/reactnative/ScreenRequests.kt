package io.github.martinbalda.sensescan.reactnative

import android.content.Intent
import com.facebook.react.bridge.Promise
import com.sensescan.ui.ScanOutcome

/** One SenseScan screen at a time, and nobody left waiting for an answer that cannot come. */
internal class ScreenRequests(private val toJavaScript: (Map<String, Any>) -> Any) {

    /** [from] is the screen that asked: the answer goes to it. */
    private class Request(val from: Any, val promise: Promise, val read: (Int, Intent?) -> ScanOutcome)

    private var waiting: Request? = null

    fun open(from: Any, promise: Promise, read: (Int, Intent?) -> ScanOutcome, launch: () -> Unit) {
        // A second tap before SenseScan covers the button must not take the first one's answer.
        if (waiting?.from === from) {
            promise.reject("alreadyOpen", "A SenseScan screen is already open.")
            return
        }
        // Another screen asked and is gone, so its answer will never come.
        abandon()
        waiting = Request(from, promise, read)
        try {
            launch()
        } catch (error: RuntimeException) {
            waiting = null
            promise.reject("couldNotOpen", "SenseScan could not open.", error)
        }
    }

    fun answered(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_CODE) return
        val request = waiting ?: return
        waiting = null
        request.promise.resolve(toJavaScript(request.read(resultCode, data).toAnswer()))
    }

    fun abandon() {
        val request = waiting ?: return
        waiting = null
        request.promise.reject("closed", "The app closed the screen that opened SenseScan.")
    }

    companion object {
        const val REQUEST_CODE = 0x5e5c
    }
}
