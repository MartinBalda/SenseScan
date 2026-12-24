package com.sensescan.scanner

/**
 * Thrown by a [BitmapCodeScanner] when it could not even prepare a bitmap to read (the
 * private copy could not be made, usually for lack of memory). That is different from
 * "nothing found": the page or image was never looked at, so the person must be told.
 */
class BitmapUnavailableException : RuntimeException("The bitmap could not be copied for reading")
