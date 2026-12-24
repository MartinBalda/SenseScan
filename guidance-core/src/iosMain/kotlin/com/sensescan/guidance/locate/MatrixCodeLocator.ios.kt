package com.sensescan.guidance.locate

import platform.Foundation.NSData

/**
 * [MatrixCodeLocator.locate] for a grey frame Swift holds as `Data`, copied once as for
 * [BarcodeLocator].
 */
fun MatrixCodeLocator.locateIn(luma: NSData, width: Int, height: Int, rowStride: Int): List<LocatedMatrixCode> =
    locate(luma.toLumaBytes(), width, height, rowStride)
