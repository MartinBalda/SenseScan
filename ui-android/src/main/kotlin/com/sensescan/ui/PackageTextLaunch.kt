package com.sensescan.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * The intent behind "Scan the package text" on a result screen: the camera when there is no
 * [imageUri], otherwise that image. The image Uri is also handed over as clip data with a read
 * grant, so the package-text screen can open it even when the grant the result screen got (from a
 * share, say) was given to that screen alone. [torchLit] is only for the camera: whether the scan was lit.
 */
internal fun readPackageTextIntent(
    context: Context,
    codeKey: String,
    description: String?,
    imageUri: Uri? = null,
    torchLit: Boolean = false,
): Intent {
    if (imageUri == null) return PackageTextActivity.intentForCamera(context, codeKey, description, torchLit)
    return PackageTextActivity.intentForImage(context, codeKey, imageUri, description).apply {
        clipData = ClipData.newRawUri("", imageUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
