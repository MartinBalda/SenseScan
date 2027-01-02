package com.sensescan.scanner

import android.os.Looper
import androidx.camera.core.CameraState
import androidx.lifecycle.MutableLiveData
import com.google.common.util.concurrent.ListenableFuture
import java.time.Duration
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** When [CameraStarter] says that the camera did not start, and when it waits or keeps quiet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CameraStarterTest {

    private var failures = 0
    private var binds = 0
    private val state = MutableLiveData<CameraState>()
    private val starter = CameraStarter(Runnable::run) { failures++ }

    private fun start(provider: Provider = Provider().apply { answer() }) = starter.start(provider) {
        binds++
        state
    }

    private fun after(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun error(code: Int) = CameraState.StateError.create(code)

    @Test
    fun `a camera that opens is not a failure`() {
        start()
        state.value = CameraState.create(CameraState.Type.OPENING)
        state.value = CameraState.create(CameraState.Type.OPEN)
        after(60_000)

        assertEquals(1, binds)
        assertEquals(0, failures)
    }

    @Test
    fun `a slow camera with no error is waited for`() {
        start()
        state.value = CameraState.create(CameraState.Type.OPENING)
        after(60_000)

        assertEquals(0, failures)
    }

    @Test
    fun `CameraX that cannot start is a failure`() {
        start(Provider().apply { fail() })

        assertEquals(0, binds)
        assertEquals(1, failures)
    }

    @Test
    fun `a camera that cannot be bound is a failure, and another start binds again`() {
        starter.start(Provider().apply { answer() }) { throw IllegalArgumentException("no camera") }
        assertEquals(1, failures)

        start()

        assertEquals(1, binds)
        assertEquals(1, failures)
    }

    @Test
    fun `a camera disabled by the device is said at once and once`() {
        start()
        state.value = CameraState.create(CameraState.Type.CLOSING, error(CameraState.ERROR_CAMERA_DISABLED))
        state.value = CameraState.create(CameraState.Type.CLOSED, error(CameraState.ERROR_CAMERA_DISABLED))
        after(60_000)

        assertEquals(1, failures)
    }

    @Test
    fun `a camera another app holds is said after a moment, though CameraX keeps trying`() {
        start()
        state.value = CameraState.create(CameraState.Type.OPENING, error(CameraState.ERROR_CAMERA_IN_USE))
        after(1_000)
        assertEquals(0, failures)
        state.value = CameraState.create(CameraState.Type.PENDING_OPEN, error(CameraState.ERROR_CAMERA_IN_USE))
        after(1_000)
        state.value = CameraState.create(CameraState.Type.OPENING)
        after(1_000)

        assertEquals(1, failures)
    }

    @Test
    fun `a camera another app frees in time is not a failure`() {
        start()
        state.value = CameraState.create(CameraState.Type.PENDING_OPEN, error(CameraState.ERROR_CAMERA_IN_USE))
        after(1_000)
        state.value = CameraState.create(CameraState.Type.OPEN)
        after(60_000)

        assertEquals(0, failures)
    }

    @Test
    fun `a camera another app takes while scanning is a failure`() {
        start()
        state.value = CameraState.create(CameraState.Type.OPEN)
        state.value = CameraState.create(CameraState.Type.PENDING_OPEN, error(CameraState.ERROR_CAMERA_IN_USE))
        after(3_000)

        assertEquals(1, failures)
    }

    @Test
    fun `an error left from an earlier attempt does not end the new one`() {
        state.value = CameraState.create(CameraState.Type.CLOSED, error(CameraState.ERROR_CAMERA_DISABLED))
        start()
        assertEquals(0, failures)
        state.value = CameraState.create(CameraState.Type.OPENING)
        state.value = CameraState.create(CameraState.Type.OPEN)
        after(60_000)

        assertEquals(0, failures)
    }

    @Test
    fun `an error left from an earlier attempt that does not go away is said once`() {
        state.value = CameraState.create(CameraState.Type.CLOSED, error(CameraState.ERROR_CAMERA_DISABLED))
        start()
        after(3_000)
        state.value = CameraState.create(CameraState.Type.CLOSED, error(CameraState.ERROR_CAMERA_FATAL_ERROR))
        after(60_000)

        assertEquals(1, failures)
    }

    @Test
    fun `a camera closed on purpose while it was waited for is not a failure`() {
        start()
        state.value = CameraState.create(CameraState.Type.PENDING_OPEN, error(CameraState.ERROR_CAMERA_IN_USE))
        state.value = CameraState.create(CameraState.Type.CLOSED)
        after(60_000)

        assertEquals(0, failures)
    }

    @Test
    fun `an answer after stop neither binds nor fails`() {
        val late = Provider()
        val lateFailure = Provider()
        start(late)
        starter.stop()
        start(lateFailure)
        starter.stop()
        late.answer()
        lateFailure.fail()

        assertEquals(0, binds)
        assertEquals(0, failures)
    }

    @Test
    fun `after stop the camera's state is no longer watched`() {
        start()
        state.value = CameraState.create(CameraState.Type.PENDING_OPEN, error(CameraState.ERROR_CAMERA_IN_USE))
        starter.stop()
        state.value = CameraState.create(CameraState.Type.CLOSED, error(CameraState.ERROR_CAMERA_FATAL_ERROR))
        after(60_000)

        assertEquals(0, failures)
    }

    /** CameraX's provider, which answers when the test says so. */
    private class Provider : ListenableFuture<Unit> {
        private val listeners = mutableListOf<Pair<Runnable, Executor>>()
        private var done = false
        private var failure: Exception? = null

        fun answer() = finish(null)

        fun fail() = finish(IllegalStateException("no cameras"))

        private fun finish(with: Exception?) {
            failure = with
            done = true
            listeners.forEach { (listener, executor) -> executor.execute(listener) }
        }

        override fun addListener(listener: Runnable, executor: Executor) {
            if (done) executor.execute(listener) else listeners += listener to executor
        }

        override fun get() = failure?.let { throw ExecutionException(it) } ?: Unit

        override fun get(timeout: Long, unit: TimeUnit) = get()

        override fun isDone() = done

        override fun isCancelled() = false

        override fun cancel(mayInterruptIfRunning: Boolean) = false
    }
}
