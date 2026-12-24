package com.sensescan.sample

import android.net.Uri

/**
 * Shared content is untrusted, so [ShareImageActivity] only forwards a
 * `content://` Uri to [com.sensescan.ui.ImageScanActivity]. A `file://` Uri (or
 * anything else) is rejected outright rather than read, since a `file://` Uri from an
 * arbitrary sender is not guaranteed to be backed by a permission grant the way a
 * `content://` one from `EXTRA_STREAM` is, and this app has no reason to read a raw
 * filesystem path handed to it by another app.
 *
 * Pure and tiny on purpose, so it can be unit-tested on its own later; there is no JVM
 * test setup in this module yet.
 */
internal fun isAcceptableSharedImageUri(uri: Uri): Boolean = uri.scheme == "content"
