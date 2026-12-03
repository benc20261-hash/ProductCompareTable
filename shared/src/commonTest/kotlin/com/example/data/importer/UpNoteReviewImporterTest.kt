package com.example.data.importer

import com.example.model.ProductItem
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
    fun usesHeadingWhenUpNoteTitleIsGenericAndRemovesDuplicateHeading() {
        val draft = UpNoteReviewImporter.importHtml(
            fileName = "note.html",
            html = """
                <html>
                  <head><title>UpNote</title></head>
                  <body><h1>My Product Review</h1><p>Useful review text.</p></body>
                </html>
            """.trimIndent()
        )

        assertEquals("My Product Review", draft.title)
        assertFalse(draft.bodyHtml.contains("<h1", ignoreCase = true))
        assertTrue(draft.bodyHtml.contains("Useful review text."))
    }

    @Test
    fun suggestsProductsFromReviewTitleBeforeBody() {
        val apple = ProductItem(id = "apple", name = "Phone X", brand = "Apple")
        val samsung = ProductItem(id = "samsung", name = "Phone Y", brand = "Samsung")

        assertEquals(
            "apple",
            UpNoteReviewImporter.suggestMatchingProduct(
                title = "A review of Phone X and Phone Y",
                bodyHtml = "",
                products = listOf(apple, samsung)
            )?.id
        )
        assertEquals(
            "samsung",
            UpNoteReviewImporter.suggestMatchingProduct(
                title = "My Samsung experience",
                bodyHtml = "",
                products = listOf(apple, samsung)
            )?.id
        )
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
