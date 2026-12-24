package com.sensescan.scanner.document

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * Turns a document into the bitmaps a barcode reader can scan, one at a time: the pages
 * of a PDF, or the images embedded in a docx, pptx, xlsx, odt, ods or odp.
 *
 * [read] is blocking and meant for a background thread. Each item is delivered to
 * `onItem` and recycled as soon as that returns, so only one page or image is in memory
 * at a time; `onTotal` fires once, before the first item, with how many the read will
 * visit (already capped by [limits]). The `isCancelled` check runs between items and
 * while the file is copied, and a cancelled read releases the renderer or the archive
 * before it returns [DocumentReadResult.Cancelled].
 *
 * Privacy: pages and images exist only as in-memory bitmaps. The one exception is an
 * archive (zip) read, which needs random access: the document is copied into [cacheDir],
 * opened as a zip, and the copy is deleted in a `finally` -- nothing from inside the
 * archive is ever written out, and entry names are only looked up, never used as paths.
 * Nothing about the content is logged.
 *
 * Zip-bomb guard: sizes declared in the zip headers are not trusted. Every entry is read
 * through a counter that stops at [DocumentLimits.maxEntryBytes], and the bytes read from
 * all images together stop at [DocumentLimits.maxTotalBytes].
 */
class DocumentReader(
    private val cacheDir: File,
    private val pdfOpener: PdfOpener = AndroidPdfOpener(),
    private val limits: DocumentLimits = DocumentLimits(),
) {

    fun read(
        source: DocumentSource,
        isCancelled: () -> Boolean,
        onTotal: (Int) -> Unit,
        onItem: (DocumentItem) -> Unit,
    ): DocumentReadResult {
        val kind = DocumentKind.of(source.mimeType, source.name)
            ?: return DocumentReadResult.Failed(DocumentFailure.Unsupported)
        return try {
            if (kind == DocumentKind.Pdf) readPdf(source, isCancelled, onTotal, onItem) else readArchive(kind, source, isCancelled, onTotal, onItem)
        } catch (failure: DocumentFailureException) {
            DocumentReadResult.Failed(failure.failure)
        } catch (error: IOException) {
            DocumentReadResult.Failed(DocumentFailure.Unreadable)
        } catch (error: SecurityException) {
            DocumentReadResult.Failed(DocumentFailure.Unreadable)
        }
    }

    // --- PDF ---

    private fun readPdf(
        source: DocumentSource,
        isCancelled: () -> Boolean,
        onTotal: (Int) -> Unit,
        onItem: (DocumentItem) -> Unit,
    ): DocumentReadResult {
        if (isCancelled()) return DocumentReadResult.Cancelled
        pdfOpener.open(source).use { pdf ->
            if (pdf.pageCount <= 0) return DocumentReadResult.Failed(DocumentFailure.Unreadable)
            val total = minOf(pdf.pageCount, limits.maxPages)
            onTotal(total)
            var produced = 0
            var skipped = 0
            for (index in 0 until total) {
                if (isCancelled()) return DocumentReadResult.Cancelled
                val bitmap = renderOrNull(pdf, index)
                if (bitmap == null) {
                    skipped++
                    continue
                }
                deliver(bitmap, DocumentLocation.PdfPage(index + 1), index + 1, total, onItem)
                produced++
                if (!isCancelled()) deliverBands(pdf, index, total, isCancelled, onItem)
            }
            val limit = if (pdf.pageCount > limits.maxPages) DocumentLimit.Pages else null
            if (isCancelled()) return DocumentReadResult.Cancelled
            return DocumentReadResult.Finished(produced, skipped, limit, hasFormFields(source, isCancelled))
        }
    }

    /** True when the PDF's bytes show form fields; a source that cannot be read again just says false. */
    private fun hasFormFields(source: DocumentSource, isCancelled: () -> Boolean): Boolean =
        try {
            source.openStream()?.use { PdfFormFields.contains(it, limits.maxFileBytes, isCancelled) } ?: false
        } catch (error: IOException) {
            false
        } catch (error: SecurityException) {
            false
        }

    /** The detail pass of one page; a band that cannot be made only loses that detail, never the page. */
    private fun deliverBands(pdf: PdfPages, index: Int, total: Int, isCancelled: () -> Boolean, onItem: (DocumentItem) -> Unit) {
        try {
            pdf.renderBands(index, isCancelled) { band, placement, regions ->
                val detailBand = DetailBand(placement, regions)
                deliver(band, DocumentLocation.PdfPage(index + 1), index + 1, total, onItem, detail = true, detailBand = detailBand)
            }
        } catch (error: RuntimeException) {
            // Keep what the full page gave.
        } catch (error: OutOfMemoryError) {
            // Same.
        }
    }

    /** One bad page must not hide the codes on the others. */
    private fun renderOrNull(pdf: PdfPages, index: Int): Bitmap? =
        try {
            pdf.render(index)
        } catch (error: RuntimeException) {
            null
        } catch (error: OutOfMemoryError) {
            null
        }

    // --- OOXML / ODF packages ---

    private fun readArchive(
        kind: DocumentKind,
        source: DocumentSource,
        isCancelled: () -> Boolean,
        onTotal: (Int) -> Unit,
        onItem: (DocumentItem) -> Unit,
    ): DocumentReadResult {
        val copy = copyToCache(source, isCancelled) ?: return DocumentReadResult.Cancelled
        try {
            val zip = try {
                ZipFile(copy)
            } catch (error: ZipException) {
                return DocumentReadResult.Failed(DocumentFailure.Unreadable)
            }
            zip.use { return readImages(kind, zip, isCancelled, onTotal, onItem) }
        } finally {
            copy.delete()
        }
    }

    private fun readImages(
        kind: DocumentKind,
        zip: ZipFile,
        isCancelled: () -> Boolean,
        onTotal: (Int) -> Unit,
        onItem: (DocumentItem) -> Unit,
    ): DocumentReadResult {
        val entries = HashMap<String, ZipEntry>()
        var count = 0
        for (entry in zip.entries()) {
            if (++count > limits.maxEntries) return DocumentReadResult.Failed(DocumentFailure.TooLarge)
            if (!entry.isDirectory && ArchiveImagePlan.isSafeName(entry.name)) entries[entry.name] = entry
        }

        val planned = ArchiveImagePlan.plan(kind, entries.keys) { name -> entries[name]?.let { readBounded(zip, it, limits.maxXmlBytes)?.toString(Charsets.UTF_8) } }
        val (readable, unsupported) = planned.partition { ArchiveImagePlan.extensionOf(it.entryName) in ArchiveImagePlan.supportedExtensions }
        var skipped = unsupported.size
        val visit = readable.take(limits.maxImages)
        onTotal(visit.size)

        var produced = 0
        var totalBytes = 0L
        var limit: DocumentLimit? = null
        for ((index, image) in visit.withIndex()) {
            if (isCancelled()) return DocumentReadResult.Cancelled
            val bytes = entries[image.entryName]?.let { readBounded(zip, it, limits.maxEntryBytes) }
            if (bytes == null) {
                skipped++
                continue
            }
            if (totalBytes + bytes.size > limits.maxTotalBytes) {
                limit = DocumentLimit.TotalSize
                break
            }
            totalBytes += bytes.size
            val bitmap = decodeBounded(bytes)
            if (bitmap == null) {
                skipped++
                continue
            }
            val location = image.slide?.let { DocumentLocation.Slide(it) } ?: DocumentLocation.EmbeddedImage(index + 1)
            deliver(bitmap, location, index + 1, visit.size, onItem)
            produced++
        }
        if (limit == null && readable.size > limits.maxImages) limit = DocumentLimit.Images
        return DocumentReadResult.Finished(produced, skipped, limit)
    }

    /** Copies the document into the cache; null if cancelled, [DocumentFailureException] if over the bound or unreadable. */
    private fun copyToCache(source: DocumentSource, isCancelled: () -> Boolean): File? {
        val input = source.openStream() ?: throw DocumentFailureException(DocumentFailure.Unreadable)
        // A name no other run can have (a rotation starts a new reader while the old worker may
        // still be stopping on the same folder), and only this run's own copy is ever deleted.
        cacheDir.mkdirs()
        val copy = File.createTempFile("document-${UUID.randomUUID()}-", ".zip", cacheDir)
        var done = false
        try {
            input.use { stream ->
                copy.outputStream().use { out ->
                    val buffer = ByteArray(COPY_BUFFER)
                    var copied = 0L
                    while (true) {
                        if (isCancelled()) return null
                        val read = stream.read(buffer)
                        if (read < 0) break
                        copied += read
                        if (copied > limits.maxFileBytes) throw DocumentFailureException(DocumentFailure.TooLarge)
                        out.write(buffer, 0, read)
                    }
                }
            }
            done = true
            return copy
        } finally {
            if (!done) copy.delete()
        }
    }

    /** The entry's bytes, or null when it is bigger than [cap] -- measured while reading, not from the header. */
    private fun readBounded(zip: ZipFile, entry: ZipEntry, cap: Long): ByteArray? {
        if (entry.size > cap) return null
        return try {
            zip.getInputStream(entry).use { readUpTo(it, cap) }
        } catch (error: IOException) {
            null
        }
    }

    private fun readUpTo(stream: InputStream, cap: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(COPY_BUFFER)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > cap) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /** Decodes with `inSampleSize` so the longer side stays within [DocumentLimits.MAX_SIDE]; null if not an image. */
    private fun decodeBounded(bytes: ByteArray): Bitmap? =
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                null
            } else {
                var sampleSize = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > DocumentLimits.MAX_SIDE) sampleSize *= 2
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let(::onWhite)
            }
        } catch (error: RuntimeException) {
            null
        } catch (error: OutOfMemoryError) {
            null
        }

    /** Transparent pixels would read as black to a barcode reader; paint the image on white instead. */
    private fun onWhite(bitmap: Bitmap): Bitmap {
        if (!bitmap.hasAlpha()) return bitmap
        val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(bitmap, 0f, 0f, null)
        }
        bitmap.recycle()
        return flat
    }

    private fun deliver(bitmap: Bitmap, location: DocumentLocation, position: Int, total: Int, onItem: (DocumentItem) -> Unit, detail: Boolean = false, detailBand: DetailBand? = null) {
        try {
            onItem(DocumentItem(bitmap, location, position, total, detail, detailBand))
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        const val COPY_BUFFER = 16 * 1024
    }
}
