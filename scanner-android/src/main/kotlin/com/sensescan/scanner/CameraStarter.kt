package com.sensescan.scanner

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.camera.core.CameraState
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor

/**
 * Starts the camera and tells, once, when it does not work ([onFailed]). CameraX answers in two
 * steps: its provider arrives or fails, and then the bound camera opens on its own time, with its
 * errors in [CameraState]. Main thread only; [executor] runs there too.
 */
internal class CameraStarter(private val executor: Executor, private val onFailed: () -> Unit) {

    private val handler = Handler(Looper.getMainLooper())
    private val giveUp = Runnable(::fail)
    private val onState = Observer<CameraState>(::onState)

    /** Counts the calls to [start] and [stop]: a provider that answers late may not be wanted any more. */
    private var attempt = 0
    private var state: LiveData<CameraState>? = null
    private var givingUp = false

    /** The state from before this attempt while [watch] hears it again: its error only starts the wait. */
    private var stale: CameraState? = null

    /** Waits for [provider] and binds the camera with it; [bind] returns the bound camera's state. */
    fun <P> start(provider: ListenableFuture<P>, bind: (P) -> LiveData<CameraState>) {
        stop()
        val mine = attempt
        provider.addListener(
            {
                if (mine == attempt) {
                    try {
                        watch(bind(provider.get()))
                    } catch (error: Exception) {
                        Log.e(TAG, "The camera could not be started", error)
                        fail()
                    }
                }
            },
            executor,
        )
    }

    private fun watch(bound: LiveData<CameraState>) {
        // Observing repeats the state the camera already had, which may be how an earlier attempt ended.
        stale = bound.value
        state = bound
        bound.observeForever(onState)
        stale = null
    }

    fun stop() {
        attempt++
        state?.removeObserver(onState)
        state = null
        waitNoMore()
    }

    /**
     * CameraX keeps trying while another app holds the camera, for longer than anybody should hear a
     * search that sees nothing, so it gets [PATIENCE_MILLIS] from the first error until it opens or is closed.
     */
    private fun onState(now: CameraState) {
        val error = now.error
        when {
            error?.type == CameraState.ErrorType.CRITICAL && now !== stale -> {
                Log.w(TAG, "The camera failed: ${now.type} code=${error.code}")
                fail()
            }

            // Closed with no error: on purpose, because the screen went to the background.
            now.type == CameraState.Type.OPEN || (now.type == CameraState.Type.CLOSED && error == null) -> waitNoMore()

            (error != null || now.type == CameraState.Type.PENDING_OPEN) && !givingUp -> {
                Log.w(TAG, "The camera is not available yet: ${now.type} code=${error?.code}")
                givingUp = true
                handler.postDelayed(giveUp, PATIENCE_MILLIS)
            }
        }
    }

    private fun waitNoMore() {
        givingUp = false
        handler.removeCallbacks(giveUp)
    }

    private fun fail() {
        stop()
        onFailed()
    }

    private companion object {
        const val TAG = "SenseScanDiag"
        const val PATIENCE_MILLIS = 3_000L
    }
}
