package com.sensescan.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.sensescan.scanner.BitmapCodeScanner
import com.sensescan.scanner.BitmapUnavailableException
import com.sensescan.scanner.DecodedBarcode
import com.sensescan.scanner.document.DocumentCodeScanner
import com.sensescan.scanner.document.DocumentFailure
import com.sensescan.scanner.document.DocumentFailureException
import com.sensescan.scanner.document.DocumentLimits
import com.sensescan.scanner.document.DocumentReader
import com.sensescan.scanner.document.DocumentScanRunner
import com.sensescan.scanner.document.DocumentSource
import com.sensescan.scanner.document.PdfPages
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * D2: the image screen opened from home offers "Choose from gallery" and "Choose a file"; a
 * document goes through a progress dialog and its outcomes say where in the document each code was.
 * The reader, scanner and runner are the real classes over fakes (a page-count PDF, a scripted
 * bitmap scanner) with the runner's executor inline and its poster held, so a test decides when
 * each progress step and the outcome reach the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class ImageScanDocumentTest {

    private class FakePdf(override val pageCount: Int) : PdfPages {
        override fun render(index: Int): Bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

        override fun close() = Unit
    }

    /** One engine per screen instance, with the runnables the runner posted to the main thread held back. */
    private class FakeEngine(
        pages: Int,
        limits: DocumentLimits = DocumentLimits(),
        failure: DocumentFailure? = null,
        codesOnPage: (Int) -> List<DecodedBarcode> = { emptyList() },
        val sources: Map<Uri, DocumentSource> = emptyMap(),
    ) {
        val posted = ArrayDeque<Runnable>()
        var started = 0
        private var page = 0
        val engine: DocumentScanEngine

        init {
            val cache = Files.createTempDirectory("doc-test").toFile()
            val reader = DocumentReader(
                cache,
                pdfOpener = { source ->
                    started++
                    if (failure != null) throw DocumentFailureException(failure)
                    FakePdf(pages)
                },
                limits = limits,
            )
            val runner = DocumentScanRunner(
                DocumentCodeScanner(reader, BitmapCodeScanner { _ -> codesOnPage(++page) }),
                executor = { it.run() },
                poster = { posted += it },
            )
            engine = DocumentScanEngine(runner) { uri -> sources[uri] ?: pdfSource() }
        }

        fun runPosted(count: Int = posted.size) = repeat(count) { posted.removeFirst().run() }
    }

    private val uri = Uri.parse("content://docs/document/1")

    private fun code(value: String) = DecodedBarcode(rawValue = value, format = 256)

    @Before
    fun initialiseMlKit() {
        MlKitContext.initializeIfNeeded(ApplicationProvider.getApplicationContext())
    }

    @After
    fun restoreEngine() {
        ImageScanActivity.documentScanEngineFactory = ::defaultDocumentScanEngine
    }

    private fun controllerWith(engine: FakeEngine, intent: Intent? = null): ActivityController<ImageScanActivity> {
        ImageScanActivity.documentScanEngineFactory = { _, _ -> engine.engine }
        val builder = if (intent == null) Robolectric.buildActivity(ImageScanActivity::class.java) else Robolectric.buildActivity(ImageScanActivity::class.java, intent)
        return builder.create()
    }

    private fun screenWith(engine: FakeEngine) = controllerWith(engine).get()

    private fun buttons(activity: Activity): List<String> {
        val container = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer)
        return container.shownButtons().map { it.text.toString() }
    }

    private fun click(activity: Activity, label: String) {
        val container = activity.findViewById<LinearLayout>(R.id.imageScanActionsContainer)
        container.shownButtons().first { it.text.toString() == label }.performClick()
    }

    private fun outcomeText(activity: Activity) = activity.findViewById<TextView>(R.id.imageScanOutcomeText).text.toString()

    /** The shipped engine reads on its own thread, so the screen says "Reading…" until its answer arrives. */
    private fun awaitOutcomeText(activity: Activity): String {
        val deadline = System.nanoTime() + 10_000_000_000L
        while (outcomeText(activity).let { it.isEmpty() || it.startsWith("Reading") } && System.nanoTime() < deadline) {
            Thread.sleep(20)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        return outcomeText(activity)
    }

    private fun progressDialog(): AlertDialog = ShadowDialog.getLatestDialog() as AlertDialog

    private fun dialogMessage(dialog: AlertDialog) = dialog.findViewById<TextView>(android.R.id.message)!!.text.toString()

    private fun pickDocument(activity: ImageScanActivity) = activity.onFilePicked(uri)

    // -- The two choices ---------------------------------------------------------------

    @Test
    fun `opened from home the screen shows its heading and the two choices and opens no picker`() {
        val activity = screenWith(FakeEngine(1))

        val heading = activity.findViewById<TextView>(R.id.imageScanHeading)
        assertEquals("Read a code from an image or file", heading.text.toString())
        assertEquals("Read a code from an image or file", activity.title.toString())
        assertTrue(ViewCompat.isAccessibilityHeading(heading))
        assertEquals(listOf("Choose from gallery", "Choose a file"), buttons(activity))
        assertNull(shadowOf(activity).nextStartedActivityForResult, "no picker until the person chooses one")
    }

    @Test
    fun `Choose a file opens the file picker for images and every supported document`() {
        val activity = screenWith(FakeEngine(1))

        click(activity, "Choose a file")

        val intent = assertNotNull(shadowOf(activity).nextStartedActivityForResult).intent
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        val types = intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)!!.toList()
        assertTrue("image/*" in types && "application/pdf" in types && "application/vnd.oasis.opendocument.spreadsheet" in types, "types: $types")
    }

    @Test
    fun `Choose from gallery opens the image picker`() {
        val activity = screenWith(FakeEngine(1))

        click(activity, "Choose from gallery")

        val intent = assertNotNull(shadowOf(activity).nextStartedActivityForResult).intent
        val pickerActions = setOf(
            "android.provider.action.PICK_IMAGES",
            "androidx.activity.result.contract.action.PICK_IMAGES",
            Intent.ACTION_OPEN_DOCUMENT,
            Intent.ACTION_GET_CONTENT,
        )
        assertTrue(intent.action in pickerActions, "action: ${intent.action}")
    }

    @Test
    fun `backing out of either picker leaves the two choices and keeps the screen open`() {
        val activity = screenWith(FakeEngine(1))

        activity.onImagePicked(null)
        activity.onFilePicked(null)

        assertEquals(listOf("Choose from gallery", "Choose a file"), buttons(activity))
        assertFalse(activity.isFinishing)
    }

    // -- Progress, cancel ---------------------------------------------------------------

    @Test
    fun `a document shows a progress dialog with a heading, the page and a Cancel button`() {
        val fake = FakeEngine(pages = 3)
        val activity = screenWith(fake)

        pickDocument(activity)
        val dialog = progressDialog()

        assertTrue(dialog.isShowing)
        assertEquals("Opening the document…", dialogMessage(dialog))
        assertTrue(ViewCompat.isAccessibilityHeading(dialog.findViewById(androidx.appcompat.R.id.alertTitle)!!))
        assertEquals("Reading the document", dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)!!.text.toString())
        assertEquals("Cancel", dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())
        assertEquals(
            android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE,
            dialog.findViewById<TextView>(android.R.id.message)!!.accessibilityLiveRegion,
        )
        fake.runPosted(2)
        assertEquals("Reading page 2 of 3", dialogMessage(dialog))
        assertEquals("Reading the document…", outcomeText(activity))
    }

    @Test
    fun `Cancel goes back to the two choices and says Reading cancelled`() {
        val fake = FakeEngine(pages = 3, codesOnPage = { listOf(code("x")) })
        val activity = screenWith(fake)
        pickDocument(activity)
        fake.runPosted(1)

        progressDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        fake.runPosted()

        assertEquals("Reading canceled.", outcomeText(activity))
        assertEquals(listOf("Choose from gallery", "Choose a file"), buttons(activity))
        assertFalse(progressDialog().isShowing)
        assertFalse(activity.isFinishing)
    }

    // -- Outcomes -----------------------------------------------------------------------

    @Test
    fun `one code is the normal result and says where it was found`() {
        val fake = FakeEngine(pages = 3, codesOnPage = { page -> if (page == 2) listOf(code("hello")) else emptyList() })
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertFalse(progressDialog().isShowing)
        assertTrue(outcomeText(activity).startsWith("Scanned:"), outcomeText(activity))
        assertEquals(listOf("Choose another file", "Read details", "Accept and go back", "Copy", "Paste from clipboard"), buttons(activity))
        val lines = activity.shownDetailLines()
        assertTrue("Found on page 2" in lines, "lines: $lines")
        assertTrue(lines.first().startsWith("Format:"), "format first: $lines")
    }

    @Test
    fun `a document's only code returns at once when asked, and says when part of it was not read`() {
        val partly = ScanWarning(ScanWarningKind.PARTLY_READ, "The first 2 pages were read.")
        for ((limits, warnings) in listOf(DocumentLimits() to emptyList(), DocumentLimits(maxPages = 2) to listOf(partly))) {
            val fake = FakeEngine(pages = 3, limits = limits, codesOnPage = { page -> if (page == 2) listOf(code("hello")) else emptyList() })
            val activity = controllerWith(fake, FileImageScanContract(returnAtOnce = true).createIntent(ApplicationProvider.getApplicationContext(), Unit)).get()
            pickDocument(activity)

            fake.runPosted()

            assertTrue(activity.isFinishing)
            val outcome = shadowOf(activity).run { parseScanOutcomeIntent(resultCode, resultIntent) }
            assertEquals(warnings, (outcome as ScanOutcome.Used).result.warnings)
        }
    }

    @Test
    fun `the code chosen among a document's returns at once when asked`() {
        val fake = FakeEngine(pages = 2, codesOnPage = { page -> listOf(code("code $page")) })
        val activity = controllerWith(fake, FileImageScanContract(returnAtOnce = true).createIntent(ApplicationProvider.getApplicationContext(), Unit)).get()
        pickDocument(activity)
        fake.runPosted()
        assertFalse(activity.isFinishing)

        click(activity, buttons(activity).first { "code 2" in it })

        assertTrue(activity.isFinishing)
        val outcome = shadowOf(activity).run { parseScanOutcomeIntent(resultCode, resultIntent) }
        assertEquals("code 2", (outcome as ScanOutcome.Used).result.value)
    }

    @Test
    fun `the place is copied with the other details`() {
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        val activity = screenWith(fake)
        pickDocument(activity)
        fake.runPosted()

        click(activity, "Copy")

        val clipboard = activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        assertTrue(clipboard.primaryClip!!.getItemAt(0).text.toString().contains("Found on page 1"))
    }

    @Test
    fun `several codes are listed, each starting with its page`() {
        val fake = FakeEngine(pages = 3, codesOnPage = { page -> if (page == 1 || page == 3) listOf(code("code$page")) else emptyList() })
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertEquals("2 codes found. Choose one.", outcomeText(activity))
        val entries = buttons(activity)
        assertTrue(entries[0].startsWith("Page 1: "), "entries: $entries")
        assertTrue(entries[1].startsWith("Page 3: "), "entries: $entries")
        click(activity, entries[1])
        assertTrue("Found on page 3" in activity.shownDetailLines())
    }

    @Test
    fun `no code says so`() {
        val fake = FakeEngine(pages = 2)
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertEquals("No code found in the document.", outcomeText(activity))
        assertEquals(listOf("Choose another file", "Paste from clipboard"), buttons(activity))
    }

    @Test
    fun `no code in a pdf with form fields says a code may be inside them`() {
        val pdf = DocumentSource("slip.pdf", "application/pdf", openStream = { ByteArrayInputStream("%PDF-1.7 /Subtype /Widget".toByteArray()) })
        val fake = FakeEngine(pages = 1, sources = mapOf(uri to pdf))
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertEquals(
            "No code found. This document has form fields SenseScan cannot read yet, and a code may be inside them. If you have it printed, scan it with the camera.",
            outcomeText(activity),
        )
    }

    @Test
    fun `a code found in a pdf with form fields is still the result`() {
        val pdf = DocumentSource("slip.pdf", "application/pdf", openStream = { ByteArrayInputStream("%PDF-1.7 /AcroForm".toByteArray()) })
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) }, sources = mapOf(uri to pdf))
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertTrue("Found on page 1" in activity.shownDetailLines())
    }

    @Test
    fun `a document without readable images says why nothing was found`() {
        val zipBytes = ByteArrayOutputStream().also { bytes ->
            ZipOutputStream(bytes).use { zip ->
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write("<w:document/>".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        val docx = DocumentSource(
            name = "empty.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            openStream = { ByteArrayInputStream(zipBytes) },
        )
        val fake = FakeEngine(pages = 1, sources = mapOf(uri to docx))
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertEquals("No code found in the document. The document has no images that can be read.", outcomeText(activity))
    }

    @Test
    fun `a limit is said after the outcome`() {
        val fake = FakeEngine(pages = 9, limits = DocumentLimits(maxPages = 4))
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertEquals("No code found in the document. The first 4 pages were read.", outcomeText(activity))
    }

    @Test
    fun `pages that could not be read are said after the outcome`() {
        val fake = FakeEngine(pages = 3, codesOnPage = { page -> if (page == 2) throw BitmapUnavailableException() else emptyList() })
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertEquals("No code found in the document. 1 page could not be read.", outcomeText(activity))
    }

    @Test
    fun `a password protected PDF says so`() {
        val fake = FakeEngine(pages = 1, failure = DocumentFailure.PasswordProtected)
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertEquals("The PDF is password protected. Open it in another app, remove the password and try again.", outcomeText(activity))
        assertEquals(listOf("Choose another file", "Paste from clipboard"), buttons(activity))
    }

    @Test
    fun `a file of an unsupported type says so without reading it`() {
        val doc = DocumentSource("old.doc", "application/msword", openStream = { null })
        val fake = FakeEngine(pages = 1, sources = mapOf(uri to doc))
        val activity = screenWith(fake)

        pickDocument(activity)

        assertEquals("This kind of file cannot be read.", outcomeText(activity))
        assertEquals(0, fake.started)
    }

    @Test
    fun `an image chosen as a file takes the image path, not the document one`() {
        val png = DocumentSource("photo.png", "image/png", openStream = { null })
        val fake = FakeEngine(pages = 1, sources = mapOf(uri to png))
        val activity = screenWith(fake)

        pickDocument(activity)

        assertEquals(0, fake.started)
        assertTrue(outcomeText(activity) in setOf("Reading the image…", "Could not open the image."), outcomeText(activity))
    }

    // -- Rotation and leaving -----------------------------------------------------------

    @Test
    fun `a rotation in the middle of a read starts it again with its progress dialog and reads it once`() {
        val first = FakeEngine(pages = 3, codesOnPage = { listOf(code("hello")) })
        val controller = controllerWith(first)
        controller.get().onFilePicked(uri)
        first.runPosted(1)
        val state = Bundle()
        controller.saveInstanceState(state)
        controller.destroy()

        val second = FakeEngine(pages = 3, codesOnPage = { listOf(code("hello")) })
        ImageScanActivity.documentScanEngineFactory = { _, _ -> second.engine }
        val rotated = Robolectric.buildActivity(ImageScanActivity::class.java).create(state).get()

        assertEquals(1, first.started)
        assertEquals(1, second.started, "the new instance reads once")
        assertTrue(progressDialog().isShowing)
        assertEquals("Reading the document…", outcomeText(rotated))
        first.runPosted()
        assertEquals("Reading the document…", outcomeText(rotated), "the destroyed instance answers are dropped")
        second.runPosted()
        assertTrue(outcomeText(rotated).startsWith("Scanned:"))
    }

    @Test
    fun `a rotation after a result keeps the result and where it was found`() {
        val fake = FakeEngine(pages = 2, codesOnPage = { page -> if (page == 2) listOf(code("hello")) else emptyList() })
        val controller = controllerWith(fake)
        controller.get().onFilePicked(uri)
        fake.runPosted()
        val state = Bundle()
        controller.saveInstanceState(state)

        val again = FakeEngine(pages = 2)
        ImageScanActivity.documentScanEngineFactory = { _, _ -> again.engine }
        val rotated = Robolectric.buildActivity(ImageScanActivity::class.java).create(state).get()

        assertTrue("Found on page 2" in rotated.shownDetailLines(), "lines: ${rotated.shownDetailLines()}")
        assertEquals(0, again.started, "a settled result is not read again")
    }

    @Test
    fun `a rotation after a list of codes keeps each entry's page`() {
        val fake = FakeEngine(pages = 2, codesOnPage = { page -> listOf(code("code$page")) })
        val controller = controllerWith(fake)
        controller.get().onFilePicked(uri)
        fake.runPosted()
        val state = Bundle()
        controller.saveInstanceState(state)

        val rotated = Robolectric.buildActivity(ImageScanActivity::class.java).create(state).get()

        assertTrue(buttons(rotated)[0].startsWith("Page 1: "), "entries: ${buttons(rotated)}")
        assertTrue(buttons(rotated)[1].startsWith("Page 2: "), "entries: ${buttons(rotated)}")
    }

    @Test
    fun `leaving the screen mid-read closes the dialog and drops late answers`() {
        val fake = FakeEngine(pages = 3, codesOnPage = { listOf(code("hello")) })
        val controller = controllerWith(fake)
        controller.get().onFilePicked(uri)
        val dialog = progressDialog()

        controller.destroy()
        fake.runPosted()

        assertFalse(dialog.isShowing)
    }

    // -- D3: a document shared from another app --------------------------------------------

    private fun sharedIntent(shared: Uri = uri, count: Int = 1) =
        ImageScanActivity.intentForSharedImage(ApplicationProvider.getApplicationContext(), shared, count)

    @Test
    fun `a shared document is read as a document, with Copy instead of Accept and go back`() {
        val fake = FakeEngine(pages = 2, codesOnPage = { page -> if (page == 2) listOf(code("shared")) else emptyList() })
        val activity = controllerWith(fake, sharedIntent()).get()

        assertEquals(1, fake.started, "the shared document is read at once")
        assertTrue(progressDialog().isShowing)
        fake.runPosted()

        assertEquals(listOf("Choose another image or file", "Read details", "Copy", "Paste from clipboard"), buttons(activity))
        assertTrue("Found on page 2" in activity.shownDetailLines())
    }

    @Test
    fun `a shared document is titled for a file and Choose another returns to the general title`() {
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("shared")) })
        val activity = controllerWith(fake, sharedIntent()).get()
        fake.runPosted()
        val heading = activity.findViewById<TextView>(R.id.imageScanHeading)

        assertEquals("Read a code from a file", heading.text.toString())
        assertEquals("Read a code from a file", activity.title.toString())
        click(activity, "Choose another image or file")

        assertEquals("Read a code from an image or file", heading.text.toString())
        assertEquals("Read a code from an image or file", activity.title.toString())
        assertEquals(listOf("Choose from gallery", "Choose a file"), buttons(activity))
    }

    @Test
    fun `a shared image is not sent down the document path`() {
        val image = DocumentSource("photo.png", "image/png", openStream = { null })
        val fake = FakeEngine(pages = 1, sources = mapOf(uri to image))

        controllerWith(fake, sharedIntent()).get()

        assertEquals(0, fake.started)
        assertTrue(fake.posted.isEmpty())
    }

    @Test
    fun `a shared document whose grant cannot be used says so instead of crashing`() {
        val denied = DocumentSource("a.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", openStream = { throw SecurityException("no grant") })
        val fake = FakeEngine(pages = 1, sources = mapOf(uri to denied))
        val activity = controllerWith(fake, sharedIntent()).get()

        fake.runPosted()

        assertEquals(documentFailureMessage(activity.resources, DocumentFailure.Unreadable), outcomeText(activity))
        assertEquals(listOf("Choose another image or file", "Paste from clipboard"), buttons(activity))
    }

    /** A provider whose grant has been revoked: every access throws, as it does when a share's grant cannot be used. */
    class DeniedProvider : android.content.ContentProvider() {
        override fun onCreate() = true

        override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): android.database.Cursor? = throw SecurityException("denied")

        override fun getType(uri: Uri): String? = throw SecurityException("denied")

        override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = throw SecurityException("denied")

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = throw SecurityException("denied")

        override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = throw SecurityException("denied")

        override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor? = throw SecurityException("denied")
    }

    @Test
    fun `a shared image whose grant cannot be used says it could not be opened instead of crashing`() {
        Robolectric.buildContentProvider(DeniedProvider::class.java).create("denied.test")
        val denied = Uri.parse("content://denied.test/photo.png")
        val unknown = DocumentSource("photo.png", null, openStream = { null })
        val fake = FakeEngine(pages = 1, sources = mapOf(denied to unknown))

        val activity = controllerWith(fake, sharedIntent(denied)).get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals("Could not open the image.", outcomeText(activity))
        assertEquals(listOf("Choose another image or file", "Paste from clipboard"), buttons(activity))
    }

    @Test
    fun `a shared PDF whose grant cannot be used says so through the real source lookup`() {
        Robolectric.buildContentProvider(DeniedProvider::class.java).create("denied.test")
        val denied = Uri.parse("content://denied.test/report.pdf")
        // No fake engine: the shipped sourceFor asks the throwing provider for the name and the type.
        ImageScanActivity.documentScanEngineFactory = ::defaultDocumentScanEngine

        val activity = Robolectric.buildActivity(ImageScanActivity::class.java, sharedIntent(denied)).create().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals(documentFailureMessage(activity.resources, DocumentFailure.Unreadable), awaitOutcomeText(activity))
        assertEquals(listOf("Choose another image or file", "Paste from clipboard"), buttons(activity))
    }

    @Test
    fun `a shared image whose grant cannot be used says so through the real source lookup`() {
        Robolectric.buildContentProvider(DeniedProvider::class.java).create("denied.test")
        val denied = Uri.parse("content://denied.test/photo.png")
        ImageScanActivity.documentScanEngineFactory = ::defaultDocumentScanEngine

        val activity = Robolectric.buildActivity(ImageScanActivity::class.java, sharedIntent(denied)).create().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals("Could not open the image.", awaitOutcomeText(activity))
    }

    @Test
    fun `a picked file whose grant cannot be used does not crash the screen`() {
        Robolectric.buildContentProvider(DeniedProvider::class.java).create("denied.test")
        ImageScanActivity.documentScanEngineFactory = ::defaultDocumentScanEngine
        val activity = Robolectric.buildActivity(ImageScanActivity::class.java).create().get()

        activity.onFilePicked(Uri.parse("content://denied.test/report"))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertTrue(awaitOutcomeText(activity).isNotEmpty())
    }

    @Test
    fun `a shared image is titled for an image`() {
        val image = DocumentSource("photo.png", "image/png", openStream = { null })
        val fake = FakeEngine(pages = 1, sources = mapOf(uri to image))

        val activity = controllerWith(fake, sharedIntent()).get()

        assertEquals("Read a code from an image", activity.title.toString())
        assertEquals("Read a code from an image", activity.findViewById<TextView>(R.id.imageScanHeading).text.toString())
    }

    @Test
    @Config(qualifiers = "es")
    fun `a shared image is titled for an image in Spanish`() {
        val image = DocumentSource("photo.png", "image/png", openStream = { null })
        val fake = FakeEngine(pages = 1, sources = mapOf(uri to image))

        val activity = controllerWith(fake, sharedIntent()).get()

        assertEquals("Leer código de una imagen", activity.title.toString())
        assertEquals("Leer código de una imagen", activity.findViewById<TextView>(R.id.imageScanHeading).text.toString())
    }

    // -- D7: the heading follows the source -------------------------------------------------------

    private fun headingOf(activity: Activity) = activity.findViewById<TextView>(R.id.imageScanHeading).text.toString()

    @Test
    fun `after a file pick the heading says file`() {
        val (controller, _) = readOneFromFile()
        val activity = controller.get()

        assertEquals("Read a code from a file", headingOf(activity))
        assertEquals("Read a code from a file", activity.title.toString())
    }

    @Test
    fun `after a gallery pick the heading says image`() {
        val activity = readOneFromGallery().get()

        assertEquals("Read a code from an image", headingOf(activity))
    }

    @Test
    fun `the heading returns to image or file when the two choices come back`() {
        val (controller, _) = readOneFromFile()
        val activity = controller.get()
        click(activity, "Choose another file")

        activity.onFilePicked(null)

        assertEquals(listOf("Choose from gallery", "Choose a file"), buttons(activity))
        assertEquals("Read a code from an image or file", headingOf(activity))
        assertTrue(ViewCompat.isAccessibilityHeading(activity.findViewById(R.id.imageScanHeading)))
    }

    @Test
    fun `a document read cancelled from the choices goes back to the general heading`() {
        val fake = FakeEngine(pages = 3)
        val activity = screenWith(fake)
        pickDocument(activity)
        assertEquals("Read a code from a file", headingOf(activity))

        progressDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        fake.runPosted()

        assertEquals("Reading canceled.", outcomeText(activity))
        assertEquals("Read a code from an image or file", headingOf(activity))
    }

    @Test
    @Config(qualifiers = "es")
    fun `the headings read in Spanish for a file and for the choices`() {
        val (controller, _) = readOneFromFile()
        assertEquals("Leer código de un archivo", headingOf(controller.get()))
        val choices = screenWith(FakeEngine(1))
        assertEquals("Leer código de una imagen o archivo", headingOf(choices))
    }

    @Test
    fun `the heading survives a rotation after a file pick`() {
        val (controller, _) = readOneFromFile()
        val state = Bundle()
        controller.saveInstanceState(state)
        controller.pause().stop().destroy()
        val next = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        ImageScanActivity.documentScanEngineFactory = { _, _ -> next.engine }
        val rotated = Robolectric.buildActivity(ImageScanActivity::class.java).create(state)
        next.runPosted()

        assertEquals("Read a code from a file", headingOf(rotated.get()))
    }

    // -- D3b: unread pages and the limit note together -------------------------------------------

    @Test
    fun `a limit and unread pages are said once without counting twice`() {
        // 9 pages, limit 4: pages 1-4 are visited, page 2 could not be prepared.
        val fake = FakeEngine(pages = 9, limits = DocumentLimits(maxPages = 4), codesOnPage = { page -> if (page == 2) throw BitmapUnavailableException() else emptyList() })
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertEquals("No code found in the document. The first 4 pages were read. 1 of them could not be read.", outcomeText(activity))
    }

    @Test
    @Config(qualifiers = "es")
    fun `a limit and unread pages read sensibly in Spanish`() {
        val fake = FakeEngine(pages = 60, limits = DocumentLimits(maxPages = 50), codesOnPage = { page -> if (page <= 2) throw BitmapUnavailableException() else emptyList() })
        val activity = screenWith(fake)
        pickDocument(activity)

        fake.runPosted()

        assertEquals("No se encontró ningún código en el documento. Se leyeron las primeras 50 páginas. No se pudieron leer 2 de ellas.", outcomeText(activity))
    }

    // -- D6: Accept and go back finishes with the result ----------------------------------------

    @Test
    fun `Accept and go back after reading a document finishes with RESULT_OK and the code`() {
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        val activity = screenWith(fake)
        pickDocument(activity)
        fake.runPosted()

        click(activity, "Accept and go back")

        assertTrue(activity.isFinishing)
        val shadow = shadowOf(activity)
        assertEquals(Activity.RESULT_OK, shadow.resultCode)
        assertEquals("hello", shadow.resultIntent.getStringExtra(ScanContract.EXTRA_VALUE))
    }

    @Test
    fun `Accept and go back after a file pick delivered through the real launcher finishes`() {
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        val controller = controllerWith(fake).start().resume().visible()
        val activity = controller.get()
        pickDocument(activity)
        fake.runPosted()
        controller.pause().stop()

        click(activity, "Accept and go back")

        assertTrue(activity.isFinishing)
        assertEquals(Activity.RESULT_OK, shadowOf(activity).resultCode)
    }

    @Test
    fun `Accept and go back after a rotation still finishes with the result`() {
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        val controller = controllerWith(fake).start().resume().visible()
        pickDocument(controller.get())
        fake.runPosted()
        controller.recreate()
        val activity = controller.get()

        click(activity, "Accept and go back")

        assertTrue(activity.isFinishing)
        assertEquals(Activity.RESULT_OK, shadowOf(activity).resultCode)
    }

    // -- D6: the chosen source is remembered -----------------------------------------------

    private fun readOneFromFile(): Pair<ActivityController<ImageScanActivity>, FakeEngine> {
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        val controller = controllerWith(fake)
        pickDocument(controller.get())
        fake.runPosted()
        return controller to fake
    }

    private fun readOneFromGallery(): ActivityController<ImageScanActivity> {
        val controller = controllerWith(FakeEngine(1))
        val activity = controller.get()
        activity.onImagePicked(uri)
        activity.simulateDecodedForTest(com.sensescan.guidance.content.ScannedContent.PlainText("hello"), "hello", com.sensescan.scanner.BarcodeFormatName.EAN_13)
        return controller
    }

    @Test
    fun `after a file pick the button says Choose another file and opens the file picker directly`() {
        val (controller, _) = readOneFromFile()
        val activity = controller.get()
        assertEquals(listOf("Choose another file", "Read details", "Accept and go back", "Copy", "Paste from clipboard"), buttons(activity))

        click(activity, "Choose another file")

        val intent = assertNotNull(shadowOf(activity).nextStartedActivityForResult).intent
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertTrue(intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)!!.toList().contains("application/pdf"))
    }

    @Test
    fun `after a gallery pick the button says Choose another image and opens the gallery directly`() {
        val controller = readOneFromGallery()
        val activity = controller.get()
        assertTrue("Choose another image" in buttons(activity), buttons(activity).toString())

        click(activity, "Choose another image")

        assertNotNull(shadowOf(activity).nextStartedActivityForResult, "the gallery opens at once")
    }

    @Test
    @Config(qualifiers = "es")
    fun `the remembered source labels read in Spanish`() {
        val (fileController, _) = readOneFromFile()
        assertTrue("Elegir otro archivo" in buttons(fileController.get()), buttons(fileController.get()).toString())
        val galleryController = readOneFromGallery()
        assertTrue("Elegir otra imagen" in buttons(galleryController.get()), buttons(galleryController.get()).toString())
    }

    // -- D8: a clipboard read does not keep the gallery/file source -------------------------

    private fun putImageOnClipboard() {
        val clipboard = ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val description = android.content.ClipDescription("image", arrayOf("image/png"))
        clipboard.setPrimaryClip(android.content.ClipData(description, android.content.ClipData.Item(Uri.parse("content://media/clip/1"))))
    }

    private fun headingText(activity: Activity) = activity.findViewById<TextView>(R.id.imageScanHeading).text.toString()

    @Test
    fun `pasting after a gallery pick drops the gallery heading and button`() {
        val activity = readOneFromGallery().get()
        assertEquals("Read a code from an image", headingText(activity))
        putImageOnClipboard()

        click(activity, "Paste from clipboard")
        activity.simulateDecodedForTest(com.sensescan.guidance.content.ScannedContent.PlainText("pasted"), "pasted", com.sensescan.scanner.BarcodeFormatName.EAN_13)

        assertTrue("Choose another image or file" in buttons(activity), buttons(activity).toString())
        assertFalse("Choose another image" in buttons(activity), buttons(activity).toString())
        assertEquals("Read a code from an image", headingText(activity))
    }

    @Test
    fun `pasting after a file pick drops the file heading and button`() {
        val (controller, _) = readOneFromFile()
        val activity = controller.get()
        assertEquals("Read a code from a file", headingText(activity))
        putImageOnClipboard()

        click(activity, "Paste from clipboard")
        activity.simulateDecodedForTest(com.sensescan.guidance.content.ScannedContent.PlainText("pasted"), "pasted", com.sensescan.scanner.BarcodeFormatName.EAN_13)

        assertTrue("Choose another image or file" in buttons(activity), buttons(activity).toString())
        assertFalse("Choose another file" in buttons(activity), buttons(activity).toString())
        assertEquals("Read a code from an image", headingText(activity))
    }

    @Test
    fun `an empty paste after a gallery pick keeps the gallery source`() {
        val activity = readOneFromGallery().get()
        val clipboard = ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.clearPrimaryClip()

        click(activity, "Paste from clipboard")

        assertTrue("Choose another image" in buttons(activity), buttons(activity).toString())
        assertEquals("Read a code from an image", headingText(activity))
    }

    @Test
    fun `cancelling a direct picker returns to the two choices`() {
        val (controller, _) = readOneFromFile()
        val activity = controller.get()
        click(activity, "Choose another file")

        activity.onFilePicked(null)

        assertEquals(listOf("Choose from gallery", "Choose a file"), buttons(activity))
        assertEquals("", outcomeText(activity))
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `the chosen source survives a rotation`() {
        val (controller, _) = readOneFromFile()
        val state = Bundle()
        controller.saveInstanceState(state)
        controller.pause().stop().destroy()
        val next = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        ImageScanActivity.documentScanEngineFactory = { _, _ -> next.engine }
        val rotated = Robolectric.buildActivity(ImageScanActivity::class.java).create(state)
        next.runPosted()

        assertTrue("Choose another file" in buttons(rotated.get()), buttons(rotated.get()).toString())
    }

    @Test
    fun `a shared entry keeps Choose another image or file and returns to the two choices`() {
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        val controller = controllerWith(fake, ImageScanActivity.intentForSharedImage(ApplicationProvider.getApplicationContext(), uri, sharedImageCount = 1))
        fake.runPosted()
        val activity = controller.get()
        assertTrue("Choose another image or file" in buttons(activity), buttons(activity).toString())

        click(activity, "Choose another image or file")

        assertEquals(listOf("Choose from gallery", "Choose a file"), buttons(activity))
    }

    // -- F1: the outcome's focus waits until the progress dialog's window is gone -----------

    private fun talkBackOn() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val manager = shadowOf(context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager)
        manager.setEnabled(true)
        manager.setTouchExplorationEnabled(true)
    }

    private fun focusAfterDialog(fake: FakeEngine, finish: (ImageScanActivity) -> Unit) {
        talkBackOn()
        val activity = controllerWith(fake).start().resume().visible().get()
        pickDocument(activity)
        finish(activity)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val outcome = activity.findViewById<TextView>(R.id.imageScanOutcomeText)
        assertFalse(outcome.isAccessibilityFocused, "the dialog's window is still closing: no focus request yet")

        activity.onWindowFocusChanged(true)
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertTrue(outcome.isAccessibilityFocused, "once the screen has its window back, focus goes to the outcome")
    }

    @Test
    fun `one code focuses the outcome only after the progress dialog is gone`() {
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        focusAfterDialog(fake) { fake.runPosted() }
    }

    @Test
    fun `several codes focus the outcome only after the progress dialog is gone`() {
        val fake = FakeEngine(pages = 2, codesOnPage = { page -> listOf(code("code$page")) })
        focusAfterDialog(fake) { fake.runPosted() }
    }

    @Test
    fun `no code focuses the outcome only after the progress dialog is gone`() {
        val fake = FakeEngine(pages = 1)
        focusAfterDialog(fake) { fake.runPosted() }
    }

    @Test
    fun `a failure focuses the outcome only after the progress dialog is gone`() {
        val fake = FakeEngine(pages = 1, failure = DocumentFailure.PasswordProtected)
        focusAfterDialog(fake) { fake.runPosted() }
    }

    @Test
    fun `Cancel focuses Reading cancelled only after the progress dialog is gone`() {
        val fake = FakeEngine(pages = 3, codesOnPage = { listOf(code("x")) })
        focusAfterDialog(fake) {
            fake.runPosted(1)
            progressDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        }
    }

    @Test
    fun `an outcome announced on an already focused text does not take focus on a later window focus`() {
        talkBackOn()
        val fake = FakeEngine(pages = 1)
        val activity = controllerWith(fake).start().resume().visible().get()
        val outcome = activity.findViewById<TextView>(R.id.imageScanOutcomeText)
        pickDocument(activity)
        outcome.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        fake.runPosted()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        // The person moves on; coming back to the screen later (another app, the shade) must not pull focus back.
        outcome.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS, null)

        activity.onWindowFocusChanged(true)
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertFalse(outcome.isAccessibilityFocused, "the outcome was already announced: no focus move later")
    }

    @Test
    fun `an outcome that arrives while the window already has focus is focused at once`() {
        talkBackOn()
        val fake = FakeEngine(pages = 1, codesOnPage = { listOf(code("hello")) })
        val controller = controllerWith(fake).start().resume().visible()
        controller.windowFocusChanged(true)
        val activity = controller.get()
        assertTrue(activity.hasWindowFocus(), "the screen has its window focus before the read ends")
        val outcome = activity.findViewById<TextView>(R.id.imageScanOutcomeText)
        pickDocument(activity)

        fake.runPosted()
        shadowOf(android.os.Looper.getMainLooper()).idle()

        // No onWindowFocusChanged after the outcome: nothing is left to wait for.
        assertTrue(outcome.isAccessibilityFocused, "with the window focused, focus goes to the outcome as it arrives")
    }

    private companion object {
        const val View_GONE = android.view.View.GONE

        fun pdfSource() = DocumentSource("doc.pdf", "application/pdf", openStream = { null })
    }
}
