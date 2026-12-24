package com.sensescan.scanner.document

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DocumentKindTest {

    @Test
    fun `mime types map to kinds`() {
        assertEquals(DocumentKind.Pdf, DocumentKind.of("application/pdf", null))
        assertEquals(DocumentKind.Docx, DocumentKind.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document", null))
        assertEquals(DocumentKind.Pptx, DocumentKind.of("application/vnd.openxmlformats-officedocument.presentationml.presentation", null))
        assertEquals(DocumentKind.Xlsx, DocumentKind.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", null))
        assertEquals(DocumentKind.Odt, DocumentKind.of("application/vnd.oasis.opendocument.text", null))
        assertEquals(DocumentKind.Ods, DocumentKind.of("application/vnd.oasis.opendocument.spreadsheet", null))
        assertEquals(DocumentKind.Odp, DocumentKind.of("application/vnd.oasis.opendocument.presentation", null))
        assertEquals(DocumentKind.Pdf, DocumentKind.of("Application/PDF; charset=x", null))
    }

    @Test
    fun `extension is the fallback and is case insensitive`() {
        assertEquals(DocumentKind.Pdf, DocumentKind.of(null, "scan.PDF"))
        assertEquals(DocumentKind.Pptx, DocumentKind.of("application/zip", "deck.pptx"))
        assertEquals(DocumentKind.Odp, DocumentKind.of("application/octet-stream", "a.b.odp"))
    }

    @Test
    fun `a known mime wins over a misleading extension`() {
        assertEquals(DocumentKind.Pdf, DocumentKind.of("application/pdf", "x.docx"))
    }

    @Test
    fun `unknown types and legacy formats are not supported`() {
        assertNull(DocumentKind.of("text/plain", "a.txt"))
        assertNull(DocumentKind.of("application/msword", "a.doc"))
        assertNull(DocumentKind.of(null, null))
        assertNull(DocumentKind.of(null, "noextension"))
    }
}
