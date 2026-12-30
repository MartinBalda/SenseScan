package io.github.martinbalda.sensescan.reactnative

import com.sensescan.ui.ScanOutcome

/** What JavaScript receives, the same on Android and iPhone: see `NativeOutcome` in NativeSenseScan.ts. */
internal fun ScanOutcome.toAnswer(): Map<String, Any> = emptyMap()
