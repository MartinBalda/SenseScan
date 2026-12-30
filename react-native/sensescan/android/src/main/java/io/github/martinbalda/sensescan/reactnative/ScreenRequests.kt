package io.github.martinbalda.sensescan.reactnative

import android.content.Intent
import com.facebook.react.bridge.Promise
import com.sensescan.ui.ScanOutcome

/** One SenseScan screen at a time, and nobody left waiting for an answer that cannot come. */
internal class ScreenRequests(private val toJavaScript: (Map<String, Any>) -> Any) {

    fun open(from: Any, promise: Promise, read: (Int, Intent?) -> ScanOutcome, launch: () -> Unit) = Unit

    fun answered(requestCode: Int, resultCode: Int, data: Intent?) = Unit

    fun abandon() = Unit

    companion object {
        const val REQUEST_CODE = 0x5e5c
    }
}
