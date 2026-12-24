@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.sensescan.guidance.locate

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.posix.memcpy

/**
 * [BarcodeLocator.locate] for a grey frame Swift holds as `Data`: one copy into a Kotlin array,
 * instead of one Swift-to-Kotlin call per byte.
 */
fun BarcodeLocator.locateIn(luma: NSData, width: Int, height: Int, rowStride: Int): List<LocatedCode> =
    locate(luma.toLumaBytes(), width, height, rowStride)

/** The bytes of [this] in one copy, for the locators' `locateIn`. */
internal fun NSData.toLumaBytes(): ByteArray {
    val bytes = ByteArray(length.toInt())
    if (bytes.isNotEmpty()) {
        bytes.usePinned { pinned -> memcpy(pinned.addressOf(0), this.bytes, length) }
    }
    return bytes
}
