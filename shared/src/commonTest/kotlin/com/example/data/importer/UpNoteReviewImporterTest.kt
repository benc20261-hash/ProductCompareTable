package com.example.data.importer

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class UpNoteReviewImporterTest {
    @Test
    fun preservesRichContentAndRemovesActiveMarkup() {
        val draft = UpNoteReviewImporter.importHtml(
            fileName = "exported-note.html",
            html = """
                <!doctype html>
                <html>
                  <head><title>Imported review</title></head>
                  <body>
                    <p><strong>Bold</strong> and <em>italic</em> <mark data-color="#ffeb3b">highlight</mark></p>
                    <table><tbody><tr><th>Feature</th><td>Value</td></tr></tbody></table>
                    <img src="javascript:alert(1)" onerror="alert(1)">
                    <script>alert("unsafe")</script>
                  </body>
                </html>
            """.trimIndent()
        )

        assertEquals("Imported review", draft.title)
        assertContains(draft.bodyHtml, "<strong>Bold</strong>")
        assertContains(draft.bodyHtml, "<em>italic</em>")
        assertContains(draft.bodyHtml, "<mark")
        assertContains(draft.bodyHtml, "<table>")
        assertFalse(draft.bodyHtml.contains("<script", ignoreCase = true))
        assertFalse(draft.bodyHtml.contains("onerror", ignoreCase = true))
        assertFalse(draft.bodyHtml.contains("javascript:", ignoreCase = true))
    }

    @Test
    fun usesFileNameWhenDocumentHasNoTitle() {
        val draft = UpNoteReviewImporter.importHtml(
            fileName = "my-upnote-export.htm",
            html = "<p>A note body</p>"
        )

        assertEquals("my-upnote-export", draft.title)
        assertEquals("<p>A note body</p>", draft.bodyHtml)
    }

    @Test
    fun asksForArchiveWhenHtmlReferencesLocalImages() {
        val error = assertFailsWith<IllegalArgumentException> {
            UpNoteReviewImporter.importHtml(
                fileName = "note.html",
                html = """<p><img src="note_Resources/photo.png"></p>"""
            )
        }

        assertContains(error.message.orEmpty(), "Import the UpNote ZIP")
    }
}
