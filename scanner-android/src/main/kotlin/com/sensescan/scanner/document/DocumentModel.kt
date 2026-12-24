package com.sensescan.scanner.document

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.InputStream

/** The document formats whose pages or embedded images can be read; see [DocumentKind.of]. */
enum class DocumentKind {
    Pdf,
    Docx,
    Pptx,
    Xlsx,
    Odt,
    Ods,
    Odp,
    ;

    companion object {
        private val byMime = mapOf(
            "application/pdf" to Pdf,
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to Docx,
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" to Pptx,
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to Xlsx,
            "application/vnd.oasis.opendocument.text" to Odt,
            "application/vnd.oasis.opendocument.spreadsheet" to Ods,
            "application/vnd.oasis.opendocument.presentation" to Odp,
        )

        /** The MIME types of every supported document, for a file picker's filter. */
        val mimeTypes: List<String> = byMime.keys.toList()

        private val byExtension = mapOf(
            "pdf" to Pdf,
            "docx" to Docx,
            "pptx" to Pptx,
            "xlsx" to Xlsx,
            "odt" to Odt,
            "ods" to Ods,
            "odp" to Odp,
        )

        /**
         * The kind for a provider's [mimeType], falling back to [name]'s extension when the
         * type is missing or generic (providers often say `application/octet-stream` or
         * `application/zip` for an office file). A recognised MIME type wins over the
         * extension. Null for anything else, legacy `.doc`/`.xls`/`.ppt` included.
         */
        fun of(mimeType: String?, name: String?): DocumentKind? {
            val mime = mimeType?.substringBefore(';')?.trim()?.lowercase()
            byMime[mime]?.let { return it }
            val extension = name?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase()
            return byExtension[extension]
        }
    }
}

/** Where in the document a bitmap came from; [number] is 1-based, in order of appearance. */
sealed interface DocumentLocation {
    val number: Int

    /** A page of a PDF. */
    data class PdfPage(override val number: Int) : DocumentLocation

    /** A slide of a presentation (pptx, odp). */
    data class Slide(override val number: Int) : DocumentLocation

    /** An image inside a text, spreadsheet or unmapped document (docx, xlsx, odt, ods). */
    data class EmbeddedImage(override val number: Int) : DocumentLocation
}

/**
 * The bounds that keep a hostile or just huge document from exhausting the phone. The
 * constants are the shipped values; the constructor takes them so tests can use tiny ones.
 */
data class DocumentLimits(
    /** Pages rendered from a PDF; more is reported as [DocumentLimit.Pages]. */
    val maxPages: Int = MAX_PAGES,
    /** Embedded images read from one document; more is reported as [DocumentLimit.Images]. */
    val maxImages: Int = MAX_IMAGES,
    /** Uncompressed bytes of one entry. Measured while reading, never taken from the zip header. */
    val maxEntryBytes: Long = MAX_ENTRY_BYTES,
    /** Uncompressed bytes of all image entries together (the zip-bomb guard). */
    val maxTotalBytes: Long = MAX_TOTAL_BYTES,
    /** Entries in the archive; more is refused up front as [DocumentFailure.TooLarge]. */
    val maxEntries: Int = MAX_ENTRIES,
    /** Size of the file copied to the cache to read the archive. */
    val maxFileBytes: Long = MAX_FILE_BYTES,
    /** Uncompressed bytes of one XML part (relationships, content.xml). */
    val maxXmlBytes: Long = MAX_XML_BYTES,
) {
    companion object {
        const val MAX_PAGES = 50
        const val MAX_IMAGES = 100
        const val MAX_ENTRY_BYTES = 20L * 1024 * 1024
        const val MAX_TOTAL_BYTES = 100L * 1024 * 1024
        const val MAX_ENTRIES = 10_000
        const val MAX_FILE_BYTES = 200L * 1024 * 1024
        const val MAX_XML_BYTES = 8L * 1024 * 1024

        /** Longest side of a decoded embedded image, in pixels. */
        const val MAX_SIDE = 2048

        /** Longest side a PDF page is rendered at, in pixels. */
        const val PDF_RENDER_SIDE = 2000
    }
}

/** Why a read stopped before the end of the document. */
enum class DocumentLimit {
    /** [DocumentLimits.maxPages] pages were scanned and the PDF has more. */
    Pages,

    /** [DocumentLimits.maxImages] images were read and the document has more. */
    Images,

    /** [DocumentLimits.maxTotalBytes] was reached. */
    TotalSize,
}

/** Why a document could not be read at all. */
enum class DocumentFailure {
    /** A PDF that needs a password. */
    PasswordProtected,

    /** Corrupt, empty, truncated, or not the format it claims to be. */
    Unreadable,

    /** Not one of the supported types. */
    Unsupported,

    /** Over the archive's size or entry-count bounds. */
    TooLarge,
}

/** Thrown by a [PdfOpener] to report a typed [DocumentFailure]. */
class DocumentFailureException(val failure: DocumentFailure) : Exception(failure.name)

/**
 * One page or image, handed to the consumer of a read. [bitmap] is only valid during the
 * callback: the reader recycles it as soon as the callback returns.
 */
class DocumentItem(
    val bitmap: Bitmap,
    val location: DocumentLocation,
    /** 1-based position of this item among the ones the read will visit. */
    val position: Int,
    /** How many items the read will visit, or null when not known. */
    val total: Int?,
    /** True for a band of the detail pass: more of the same page, not a new item to count or announce. */
    val detail: Boolean = false,
    /** For a detail band: where it lies on its page and how to render part of that page; null otherwise. */
    val band: DetailBand? = null,
)

/** What a detail band knows about its page, so a candidate can be re-read on a crop rendered from the PDF. */
class DetailBand(val placement: BandPlacement, val regions: RegionRenderer)

/** How a read ended. */
sealed interface DocumentReadResult {
    /**
     * Reached the end of what the limits allow. [skippedImages] counts images that were
     * not readable (a format such as EMF or SVG, a decode failure, an oversize entry, a
     * page that failed to render); with [produced] at zero the UI can say nothing
     * readable was found. [limit] is non-null when the read stopped early.
     */
    data class Finished(val produced: Int, val skippedImages: Int, val limit: DocumentLimit?, val hasFormFields: Boolean = false) : DocumentReadResult

    data class Failed(val failure: DocumentFailure) : DocumentReadResult

    /** The cancel check turned true; whatever was open is released. */
    data object Cancelled : DocumentReadResult
}

/**
 * A document to read: its name and MIME type (either may be missing) and how to open it.
 * Kept free of `Uri` and `Context` so the readers are plain functions of a source.
 */
class DocumentSource(
    val name: String?,
    val mimeType: String?,
    /** A fresh stream over the whole file each call, or null when it cannot be opened. */
    val openStream: () -> InputStream?,
    /** A seekable descriptor, for the PDF renderer; null when unavailable. */
    val openFileDescriptor: () -> ParcelFileDescriptor? = { null },
) {
    companion object {
        /** A source over a content or file [uri], read through [context]'s resolver. */
        fun fromUri(context: Context, uri: Uri): DocumentSource {
            val resolver = context.contentResolver
            return DocumentSource(
                name = displayName(context, uri),
                mimeType = try {
                    resolver.getType(uri)
                } catch (error: RuntimeException) {
                    null
                },
                openStream = { resolver.openInputStream(uri) },
                openFileDescriptor = { resolver.openFileDescriptor(uri, "r") },
            )
        }

        private fun displayName(context: Context, uri: Uri): String? =
            try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: uri.lastPathSegment
            } catch (error: RuntimeException) {
                uri.lastPathSegment
            }
    }
}
