package com.sensescan.scanner.document

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Builds small in-memory documents for the reader tests; needs Robolectric for the PNG encoder. */
internal object DocumentFixtures {

    /** A PNG showing a real QR code for [text], with a quiet zone, scaled so ZXing reads it. */
    fun qrPng(text: String, transparentBackground: Boolean = false): ByteArray {
        val matrix = MultiFormatWriter().encode(
            text,
            BarcodeFormat.QR_CODE,
            0,
            0,
            mapOf(EncodeHintType.MARGIN to 4),
        )
        val scale = 6
        val width = matrix.width * scale
        val height = matrix.height * scale
        val pixels = IntArray(width * height) { index ->
            val dark = matrix.get((index % width) / scale, (index / width) / scale)
            if (dark) {
                BLACK
            } else if (transparentBackground) {
                TRANSPARENT
            } else {
                WHITE
            }
        }
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    /** A zip with [entries] in the given order. */
    fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    fun text(value: String): ByteArray = value.toByteArray(Charsets.UTF_8)

    fun relationships(vararg targets: Pair<String, String>): ByteArray = text(
        "<?xml version=\"1.0\"?><Relationships>" +
            targets.joinToString("") { (id, target) ->
                "<Relationship Id=\"$id\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"$target\"/>"
            } +
            "</Relationships>",
    )

    fun source(
        bytes: ByteArray,
        mime: String? = null,
        name: String? = null,
    ): DocumentSource = DocumentSource(name = name, mimeType = mime, openStream = { ByteArrayInputStream(bytes) })

    fun tempDir(): File = File.createTempFile("docs", "").also {
        it.delete()
        it.mkdirs()
        it.deleteOnExit()
    }

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val TRANSPARENT = 0x00000000
}

/** Everything a read reported, in order. */
internal class Collected {
    val locations = mutableListOf<DocumentLocation>()
    val sizes = mutableListOf<Pair<Int, Int>>()
    var total: Int? = null
    var result: DocumentReadResult? = null
}

internal fun DocumentReader.collect(
    source: DocumentSource,
    isCancelled: () -> Boolean = { false },
    afterItem: (Int) -> Unit = {},
): Collected {
    val collected = Collected()
    collected.result = read(
        source,
        isCancelled,
        onTotal = { collected.total = it },
        onItem = { item ->
            collected.locations += item.location
            collected.sizes += item.bitmap.width to item.bitmap.height
            afterItem(collected.locations.size)
        },
    )
    return collected
}
