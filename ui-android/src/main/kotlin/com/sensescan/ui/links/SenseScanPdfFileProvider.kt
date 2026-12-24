package com.sensescan.ui.links

import android.content.Context
import androidx.core.content.FileProvider
import java.io.File

/**
 * The [FileProvider] that serves a downloaded PDF to the PDF reader. Declared in this
 * library's manifest with the authority [authorityOf]; its only path is the app cache's
 * `pdf/` folder (`res/xml/sensescan_file_paths.xml`).
 */
class SenseScanPdfFileProvider : FileProvider()

internal fun authorityOf(context: Context): String = "${context.packageName}.sensescan.pdfprovider"

/** The content address the reader gets for [file]. */
internal fun pdfContentUri(context: Context, file: File) =
    FileProvider.getUriForFile(context, authorityOf(context), file)
