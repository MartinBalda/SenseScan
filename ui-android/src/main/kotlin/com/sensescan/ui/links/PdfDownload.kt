package com.sensescan.ui.links

import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URLDecoder
import java.util.UUID

/** One open download: the server's size when it said, and the bytes. The caller closes [input]. */
class PdfStream(val contentLength: Long?, val input: InputStream)

/** Opens [url] for reading. Throws [IOException] when the server cannot be reached or answers an error. */
fun interface PdfSource {
    fun open(url: String): PdfStream
}

/** How [downloadPdf] ended. Only [Done] leaves a file behind. */
sealed interface PdfDownloadResult {
    data class Done(val file: File) : PdfDownloadResult

    data object TooLarge : PdfDownloadResult

    data object Failed : PdfDownloadResult

    data object Cancelled : PdfDownloadResult
}

/** The most a downloaded PDF may weigh; the app cache is not a place for bigger files. */
const val MAX_PDF_BYTES: Long = 25L * 1024 * 1024

/** Where [downloadPdf] leaves the PDFs opened from links, inside the app's [cacheDir]. */
internal fun pdfDownloadsIn(cacheDir: File): File = File(cacheDir, PDF_CACHE_FOLDER)

/**
 * Downloads [url] from [source] into a folder of its own inside [directory], so a PDF that
 * a reader still has open from an earlier download is never touched; downloads older than a
 * day are pruned first. Blocking: call it off the main thread.
 *
 * Refused as [PdfDownloadResult.TooLarge] when the declared or the actual size passes
 * [maxBytes]; [PdfDownloadResult.Failed] for a connection error or a body that does not
 * start with the PDF signature (a server that says "pdf" and sends a page); and
 * [PdfDownloadResult.Cancelled] as soon as [isCancelled] says so, checked before the
 * connection is opened, right after it opens and while copying. A refused or failed
 * download leaves no partial file or folder. Never throws.
 */
internal fun downloadPdf(
    source: PdfSource,
    url: String,
    directory: File,
    maxBytes: Long = MAX_PDF_BYTES,
    isCancelled: () -> Boolean,
    now: Long = System.currentTimeMillis(),
): PdfDownloadResult {
    if (isCancelled()) return PdfDownloadResult.Cancelled
    val folder = File(directory, UUID.randomUUID().toString())
    val result = try {
        pruneOldDownloads(directory, now)
        folder.mkdirs()
        fetchInto(folder, source, url, maxBytes, isCancelled)
    } catch (error: Exception) {
        PdfDownloadResult.Failed
    }
    // Streams are closed by now (Windows refuses to delete an open file).
    if (result !is PdfDownloadResult.Done) folder.deleteRecursively()
    return result
}

private fun fetchInto(folder: File, source: PdfSource, url: String, maxBytes: Long, isCancelled: () -> Boolean): PdfDownloadResult {
    val stream = source.open(url)
    stream.input.use { input ->
        if (isCancelled()) return PdfDownloadResult.Cancelled
        if ((stream.contentLength ?: 0L) > maxBytes) return PdfDownloadResult.TooLarge
        val data = DataInputStream(input)
        val signature = ByteArray(PDF_SIGNATURE.size)
        data.readFully(signature)
        if (!signature.contentEquals(PDF_SIGNATURE)) return PdfDownloadResult.Failed
        val file = File(folder, pdfFileNameFor(url))
        val refused = file.outputStream().use { out -> copyWithin(data, out, signature, maxBytes, isCancelled) }
        return refused ?: PdfDownloadResult.Done(file)
    }
}

/** Removes the downloads (and strays) in [directory] last modified more than a day before [now]. */
private fun pruneOldDownloads(directory: File, now: Long) {
    directory.listFiles()?.filter { now - it.lastModified() > MAX_AGE_MILLIS }?.forEach { it.deleteRecursively() }
}

/** Copies the rest of [data] after [signature]; the refusal that stopped it, or null when it all fit. */
private fun copyWithin(
    data: InputStream,
    out: java.io.OutputStream,
    signature: ByteArray,
    maxBytes: Long,
    isCancelled: () -> Boolean,
): PdfDownloadResult? {
    out.write(signature)
    var total = signature.size.toLong()
    val buffer = ByteArray(BUFFER_BYTES)
    while (true) {
        if (isCancelled()) return PdfDownloadResult.Cancelled
        val read = data.read(buffer)
        if (read < 0) return null
        total += read
        if (total > maxBytes) return PdfDownloadResult.TooLarge
        out.write(buffer, 0, read)
    }
}

/**
 * A safe file name for the PDF at [url]: the last path segment with anything but letters,
 * digits, dot, dash and underscore replaced, ending in `.pdf`; `document.pdf` when the
 * address has no usable segment.
 */
internal fun pdfFileNameFor(url: String): String {
    val segment = runCatching { URI(url).path.orEmpty().substringAfterLast('/') }.getOrDefault("")
    val decoded = runCatching { URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
    val base = decoded.replace(UNSAFE_NAME_CHARACTERS, "_").trim('_', '.').take(MAX_NAME_LENGTH)
    if (base.isEmpty()) return "document.pdf"
    return if (base.endsWith(".pdf", ignoreCase = true)) base else "$base.pdf"
}

private val PDF_SIGNATURE = "%PDF-".toByteArray(Charsets.US_ASCII)
private val UNSAFE_NAME_CHARACTERS = Regex("[^A-Za-z0-9._-]")
private const val PDF_CACHE_FOLDER = "pdf"
private const val MAX_AGE_MILLIS = 24L * 60 * 60 * 1000
private const val BUFFER_BYTES = 16 * 1024
private const val MAX_NAME_LENGTH = 80
