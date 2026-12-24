package com.sensescan.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sensescan.scanner.document.DocumentFailure
import com.sensescan.scanner.document.DocumentKind
import com.sensescan.scanner.document.DocumentLimit
import com.sensescan.scanner.document.DocumentLocation
import com.sensescan.scanner.document.DocumentProgress
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class DocumentScanWordingTest {

    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private fun spanish() = ApplicationProvider.getApplicationContext<Application>().let { app ->
        val configuration = android.content.res.Configuration(app.resources.configuration)
        configuration.setLocale(java.util.Locale("es"))
        app.createConfigurationContext(configuration).resources
    }

    @Test
    fun `progress names the page, slide or image and the total`() {
        assertEquals("Reading page 3 of 12", documentProgressText(resources, DocumentProgress(3, 12, DocumentLocation.PdfPage(3))))
        assertEquals("Reading slide 2 of 5", documentProgressText(resources, DocumentProgress(2, 5, DocumentLocation.Slide(2))))
        assertEquals("Reading image 4 of 9", documentProgressText(resources, DocumentProgress(4, 9, DocumentLocation.EmbeddedImage(4))))
        assertEquals("Reading page 3", documentProgressText(resources, DocumentProgress(3, null, DocumentLocation.PdfPage(3))))
    }

    @Test
    fun `progress in Spanish`() {
        assertEquals("Leyendo página 3 de 12", documentProgressText(spanish(), DocumentProgress(3, 12, DocumentLocation.PdfPage(3))))
        assertEquals("Leyendo diapositiva 2 de 5", documentProgressText(spanish(), DocumentProgress(2, 5, DocumentLocation.Slide(2))))
        assertEquals("Leyendo imagen 4 de 9", documentProgressText(spanish(), DocumentProgress(4, 9, DocumentLocation.EmbeddedImage(4))))
    }

    @Test
    fun `the place of a code is said in words`() {
        assertEquals("Found on page 3", documentFoundText(resources, DocumentLocation.PdfPage(3)))
        assertEquals("Found on slide 2", documentFoundText(resources, DocumentLocation.Slide(2)))
        assertEquals("Found in image 4 of the document", documentFoundText(resources, DocumentLocation.EmbeddedImage(4)))
        assertEquals("Encontrado en la página 3", documentFoundText(spanish(), DocumentLocation.PdfPage(3)))
        assertEquals("Encontrado en la diapositiva 2", documentFoundText(spanish(), DocumentLocation.Slide(2)))
        assertEquals("Encontrado en la imagen 4 del documento", documentFoundText(spanish(), DocumentLocation.EmbeddedImage(4)))
    }

    @Test
    fun `a list entry starts with its place`() {
        assertEquals("Page 3: a link", documentEntryLabel(resources, DocumentLocation.PdfPage(3), "a link"))
        assertEquals("Diapositiva 2: un enlace", documentEntryLabel(spanish(), DocumentLocation.Slide(2), "un enlace"))
        assertEquals("Image 1: x", documentEntryLabel(resources, DocumentLocation.EmbeddedImage(1), "x"))
    }

    @Test
    fun `no code says so and, when nothing could be read, why`() {
        assertEquals("No code found in the document.", documentNoCodeMessage(resources, itemsScanned = 4))
        assertEquals(
            "No code found in the document. The document has no images that can be read.",
            documentNoCodeMessage(resources, itemsScanned = 0),
        )
        assertEquals(
            "No se encontró ningún código en el documento. El documento no tiene imágenes que se puedan leer.",
            documentNoCodeMessage(spanish(), itemsScanned = 0),
        )
    }

    @Test
    fun `no code in a pdf with form fields says a code may be inside them`() {
        assertEquals(
            "No code found. This document has form fields SenseScan cannot read yet, and a code may be inside them. If you have it printed, scan it with the camera.",
            documentNoCodeMessage(resources, itemsScanned = 1, hasFormFields = true),
        )
        assertEquals(
            "No se encontró ningún código. El documento tiene campos de formulario que SenseScan todavía no puede leer, y un código podría estar ahí. Si lo tienes impreso, escanéalo con la cámara.",
            documentNoCodeMessage(spanish(), itemsScanned = 1, hasFormFields = true),
        )
    }

    @Test
    fun `a limit says how far the reading went`() {
        assertEquals("Se leyeron las primeras 50 páginas.", documentLimitNote(spanish(), DocumentLimit.Pages, 50))
        assertEquals("The first 50 pages were read.", documentLimitNote(resources, DocumentLimit.Pages, 50))
        assertEquals("Se leyeron las primeras 100 imágenes.", documentLimitNote(spanish(), DocumentLimit.Images, 100))
        assertEquals("The first 7 images were read.", documentLimitNote(resources, DocumentLimit.TotalSize, 7))
        assertNull(documentLimitNote(resources, null, 50))
    }

    @Test
    fun `pages or images that could not be read are counted in words`() {
        assertEquals("2 pages could not be read.", documentSkippedNote(resources, 2, DocumentKind.Pdf))
        assertEquals("1 page could not be read.", documentSkippedNote(resources, 1, DocumentKind.Pdf))
        assertEquals("No se pudieron leer 2 páginas.", documentSkippedNote(spanish(), 2, DocumentKind.Pdf))
        assertEquals("No se pudo leer 1 página.", documentSkippedNote(spanish(), 1, DocumentKind.Pdf))
        assertEquals("3 images could not be read.", documentSkippedNote(resources, 3, DocumentKind.Pptx))
        assertEquals("No se pudo leer 1 imagen.", documentSkippedNote(spanish(), 1, DocumentKind.Docx))
        assertEquals("No se pudieron leer 4 imágenes.", documentSkippedNote(spanish(), 4, null))
        assertNull(documentSkippedNote(resources, 0, DocumentKind.Pdf))
    }

    @Test
    fun `every failure has its own plain message`() {
        assertEquals(
            "El PDF tiene contraseña. Ábrelo en otra aplicación, quita la contraseña y vuelve a intentarlo.",
            documentFailureMessage(spanish(), DocumentFailure.PasswordProtected),
        )
        assertEquals("No se pudo leer el documento.", documentFailureMessage(spanish(), DocumentFailure.Unreadable))
        assertEquals("Este tipo de archivo no se puede leer.", documentFailureMessage(spanish(), DocumentFailure.Unsupported))
        assertEquals("El documento es demasiado grande para leerlo.", documentFailureMessage(spanish(), DocumentFailure.TooLarge))
        assertContains(documentFailureMessage(resources, DocumentFailure.PasswordProtected), "password")
    }

    @Test
    fun `an image or a document picked as a file is told apart by type, then by extension`() {
        assertEquals(PickedFile.IMAGE, classifyPickedFile("image/png", "x.bin"))
        assertEquals(PickedFile.DOCUMENT, classifyPickedFile("application/pdf", "x"))
        assertEquals(PickedFile.DOCUMENT, classifyPickedFile("application/octet-stream", "plan.DOCX"))
        assertEquals(PickedFile.IMAGE, classifyPickedFile(null, "photo.JPG"))
        assertEquals(PickedFile.UNSUPPORTED, classifyPickedFile("application/msword", "old.doc"))
        assertEquals(PickedFile.UNSUPPORTED, classifyPickedFile(null, null))
    }

    @Test
    fun `the file picker offers images and every supported document type`() {
        val types = FILE_PICKER_MIME_TYPES.toList()
        assertContains(types, "image/*")
        assertContains(types, "application/pdf")
        assertContains(types, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        assertContains(types, "application/vnd.oasis.opendocument.presentation")
        assertEquals(8, types.size)
    }
}
