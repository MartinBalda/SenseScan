package com.sensescan.scanner

/**
 * The live ZXing crop/decode failure policy, shared by both the main-thread crop/rotate
 * step and the background ZXing decode in `CodeScanner.attemptLiveZxing`: a
 * [RuntimeException] is swallowed there (logged, the attempt just found nothing this
 * time) because both ZXing and this app's own crop math are handed a live camera frame
 * that can be hostile in ways a `require()` check or an array bounds violation surfaces
 * as a [RuntimeException] -- the same reasoning `ImageCodeReader.safeDecodeWithZxing`
 * already applies to the still-image retry.
 *
 * Anything else must not be masked as "found nothing": a [VirtualMachineError] such as
 * [OutOfMemoryError] or [StackOverflowError] signals a real device-level problem, and
 * hiding it behind "the fallback just stopped working"
 * would be worse than letting it propagate after the scheduler's reservation has been
 * released -- see this function's callers for the release-then-rethrow sequencing.
 *
 * A pure, one-line decision extracted into its own testable function specifically so
 * that sequencing -- release always happens, the *decision to rethrow* is separate from
 * it -- has a unit test independent of `CodeScanner`'s Android-coupled glue, which this
 * project has no harness to exercise directly (no Robolectric or instrumented tests).
 */
internal fun shouldRethrowLiveZxingFailure(error: Throwable): Boolean = error !is RuntimeException
