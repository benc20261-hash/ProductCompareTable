package com.example.data.importer

import okio.FileSystem
import okio.Path.Companion.toPath
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UpNoteReviewZipImporterTest {
    @Test
    fun resolvesAndStoresRelativeArchiveImages() {
        val archiveBytes = ByteArrayOutputStream().use { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("note.html"))
                zip.write(
                    """<html><head><title>ZIP note</title></head><body><p>Text</p><img src="note_Resources/photo.png"></body></html>"""
                        .encodeToByteArray()
                )
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("note_Resources/photo.png"))
                zip.write(byteArrayOf(1, 2, 3, 4))
                zip.closeEntry()
            }
            output.toByteArray()
        }

        val draft = UpNoteReviewImporter.importZip("upnote-export.zip", archiveBytes).single()
        try {
            assertEquals("ZIP note", draft.title)
            assertEquals(1, draft.pictures.size)
            assertContains(draft.bodyHtml, "file://")
            assertTrue(FileSystem.SYSTEM.exists(draft.pictures.single().url.toPath()))
        } finally {
            draft.pictures.forEach { FileSystem.SYSTEM.delete(it.url.toPath()) }
        }
    }

    @Test
    fun importsUnlinkedPicturesFromReviewAssetFolders() {
        val archiveBytes = ByteArrayOutputStream().use { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("review/note.html"))
                zip.write(
                    """<html><body><p>Review text</p></body></html>"""
                        .encodeToByteArray()
                )
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("review/images/screenshot.png"))
                zip.write(byteArrayOf(1, 2, 3, 4))
                zip.closeEntry()
            }
            output.toByteArray()
        }

        val draft = UpNoteReviewImporter.importZip("upnote-export.zip", archiveBytes).single()
        try {
            assertEquals(1, draft.pictures.size)
            assertContains(draft.bodyHtml, "Attached Photos &amp; Screenshots")
            assertContains(draft.bodyHtml, "file://")
        } finally {
            draft.pictures.forEach { FileSystem.SYSTEM.delete(it.url.toPath()) }
        }
    }
}
