package com.example.model

import kotlin.test.Test
import kotlin.test.assertEquals

class LocalFileUrlTest {
    @Test
    fun encodesWindowsPathsAsFileUrlsAndRestoresPathCharacters() {
        val path = "C:\\Users\\Ben Chai\\.productcompare\\photo #1.png"

        val url = localFileUrl(path)

        assertEquals("file:///C:/Users/Ben%20Chai/.productcompare/photo%20%231.png", url)
        assertEquals("C:/Users/Ben Chai/.productcompare/photo #1.png", localPathFromFileUrl(url))
    }

    @Test
    fun preservesUnixAbsoluteFilePaths() {
        val path = "/Users/ben chai/.productcompare/photo.png"

        val url = localFileUrl(path)

        assertEquals("file:///Users/ben%20chai/.productcompare/photo.png", url)
        assertEquals(path, localPathFromFileUrl(url))
    }
}
