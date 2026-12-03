package com.example.ui.components

import com.example.data.CrossPlatformBackupManager
import com.example.model.localFileUrl
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReviewHtmlAssetsTest {
    @Test
    fun preservesResizedImageDimensionsAcrossSaveAndEditorPreparation() {
        val saved = persistReviewHtmlFromEditor(
            html = """<p><img src="https://example.com/photo.jpg" width="240" style="width: 240px; height: auto;"></p>""",
            existingDataUrlMappings = emptyMap()
        )
        val prepared = prepareReviewHtmlForEditor(saved.html)

        assertContains(prepared.html, """width="240"""")
        assertContains(prepared.html, "width: 240px")
        assertContains(prepared.html, "height: auto")
    }

    @Test
    fun replacesMappedInlineImageBeforePersistingReviewHtml() {
        val dataUrl = "data:image/png;base64,aGVsbG8="
        val saved = persistReviewHtmlFromEditor(
            html = """<p><img src="\&quot;$dataUrl\&quot;" width="\&quot;240\&quot;"></p>""",
            existingDataUrlMappings = mapOf(dataUrl to "file:///review_images/photo.png")
        )

        assertFalse(saved.html.contains("data:image/", ignoreCase = true))
        assertContains(saved.html, "file:///review_images/photo.png")
        assertContains(saved.html, """width="240"""")
    }

    @Test
    fun removesEscapedQuoteArtifactsAndRepairsMalformedTableWidths() {
        val saved = persistReviewHtmlFromEditor(
            html = """<p>Screen size 1.97\" AMOLED</p>
                <table style="min-width:" 50px;\_>
                    <colgroup><col style="min-width:" 25px;\_></colgroup>
                    <tbody><tr><td>Model</td></tr></tbody>
                </table>""",
            existingDataUrlMappings = emptyMap()
        )

        assertContains(saved.html, """1.97" AMOLED""")
        assertContains(saved.html, "min-width: 50px")
        assertContains(saved.html, "min-width: 25px")
        assertFalse(saved.html.contains("\\\""))
        assertFalse(saved.html.contains("\\_>"))
        assertFalse(saved.html.contains("""min-width:" """))
    }

    @Test
    fun keepsLocalImagesAsFileUrlsWhenInliningIsDisabled() {
        val picture = CrossPlatformBackupManager.savePictureBytesToStorage(
            bytes = byteArrayOf(1, 2, 3),
            originalName = "photo.png"
        )
        try {
            val prepared = prepareReviewHtmlForEditor(
                html = """<img src="https://local.review/review_images/photo.png">""",
                existingPictures = listOf(picture),
                inlineLocalImages = false
            )

            assertContains(prepared.html, "file:")
            assertFalse(prepared.html.contains("data:image/", ignoreCase = true))
            assertTrue(prepared.dataUrlToLocalUrl.isEmpty())
        } finally {
            FileSystem.SYSTEM.delete(picture.url.toPath(), mustExist = false)
        }
    }

    @Test
    fun preparesAndPersistsWindowsLocalImageUrls() {
        val picture = CrossPlatformBackupManager.savePictureBytesToStorage(
            bytes = byteArrayOf(1, 2, 3),
            originalName = "photo.png"
        )
        try {
            val fileUrl = localFileUrl(picture.url)
            val prepared = prepareReviewHtmlForEditor(
                html = """<img src="$fileUrl">""",
                existingPictures = listOf(picture)
            )
            val persisted = persistReviewHtmlFromEditor(
                html = prepared.html,
                existingDataUrlMappings = prepared.dataUrlToLocalUrl,
                existingPictures = listOf(picture)
            )

            assertContains(prepared.html, "data:image/png;base64,")
            assertContains(prepared.dataUrlToLocalUrl.values.single(), "file:///")
            assertContains(persisted.html, fileUrl)
        } finally {
            FileSystem.SYSTEM.delete(picture.url.toPath(), mustExist = false)
        }
    }

    @Test
    fun repairsLegacyWindowsImageUrlsUsingSavedPicturePaths() {
        val picture = CrossPlatformBackupManager.savePictureBytesToStorage(
            bytes = byteArrayOf(1, 2, 3),
            originalName = "photo.png"
        )
        try {
            val malformedLegacyUrl = "file://${picture.url.replace("\\", "")}"
            val prepared = prepareReviewHtmlForEditor(
                html = """<img src="$malformedLegacyUrl">""",
                existingPictures = listOf(picture)
            )
            val persisted = persistReviewHtmlFromEditor(
                html = prepared.html,
                existingDataUrlMappings = prepared.dataUrlToLocalUrl,
                existingPictures = listOf(picture)
            )

            assertContains(prepared.html, "data:image/png;base64,AQID")
            assertContains(prepared.dataUrlToLocalUrl.values.single(), localFileUrl(picture.url))
            assertContains(persisted.html, localFileUrl(picture.url))
            assertFalse(persisted.html.contains("data:image/", ignoreCase = true))
        } finally {
            FileSystem.SYSTEM.delete(picture.url.toPath(), mustExist = false)
        }
    }

    @Test
    fun unwrapsDoubleEncodedAndOuterQuotedReviewHtmlBodies() {
        val doubleEncoded = "\"\\\"<p class=\\\\\\\"intro\\\\\\\">Hello \\\\\\\"World\\\\\\\"</p>\\\"\""
        assertEquals("""<p class="intro">Hello "World"</p>""", decodeEvaluatedHtmlResult(doubleEncoded))

        val singleEncoded = "\"<p>Hello</p>\""
        assertEquals("<p>Hello</p>", decodeEvaluatedHtmlResult(singleEncoded))

        val legacyQuotedHtml = """"<p class="intro">Hello</p>""""
        val prepared = prepareReviewHtmlForEditor(legacyQuotedHtml)
        assertEquals("""<p class="intro">Hello</p>""", prepared.html.trim())
        assertFalse(prepared.html.trim().startsWith("\""))
        assertFalse(prepared.html.trim().endsWith("\""))
    }
}
