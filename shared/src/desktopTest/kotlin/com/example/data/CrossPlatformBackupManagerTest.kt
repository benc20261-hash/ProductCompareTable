package com.example.data

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CrossPlatformBackupManagerTest {
    @Test
    fun importsNestedMacOsAndAndroidBackupZipWithBomAndBackslashes() {
        val dbJson = "\uFEFF" + """
            {
              "products": [
                {
                  "id": "p1",
                  "name": "Test Phone",
                  "brand": "Acme",
                  "tags": ["Phone"],
                  "overview": "Test overview",
                  "pictures": [
                    {
                      "id": "pic1",
                      "name": "photo.jpeg",
                      "url": "file:///data/user/0/com.example/files/review_images/pic1.jpg"
                    }
                  ],
                  "createdTime": "2026-12-02T10:00:00Z"
                }
              ],
              "specifications": [
                {
                  "id": "s1",
                  "productId": "p1",
                  "productTitle": "Test Phone",
                  "specName": "Battery",
                  "details": "5000",
                  "unit": "mAh",
                  "order": 1,
                  "pictures": []
                }
              ],
              "reviews": [
                {
                  "id": "r1",
                  "reviewNumber": 1,
                  "title": "Solid",
                  "body": "<p>Nice</p>",
                  "authorName": "Tester",
                  "rating": 5,
                  "productIds": ["p1"],
                  "productTitles": ["Test Phone"],
                  "pictures": [],
                  "createdTime": "2026-12-02T10:00:00Z"
                }
              ],
              "users": []
            }
        """.trimIndent()

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("__MACOSX/._backup"))
                zos.write(byteArrayOf(0, 1, 2))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("android70ProductCompare_Backup/.DS_Store"))
                zos.write(byteArrayOf())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("android70ProductCompare_Backup\\database.json"))
                zos.write(dbJson.encodeToByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("android70ProductCompare_Backup/review_images/photo.jpeg"))
                zos.write(byteArrayOf(1, 2, 3, 4))
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val payload = CrossPlatformBackupManager.importFromBytes(
            bytes = zipBytes,
            fileName = "android70ProductCompare_Backup_2026-12-02_10-44 2.zip"
        ).getOrThrow()

        assertEquals(1, payload.products.size)
        assertEquals(1, payload.specifications.size)
        assertEquals(1, payload.specifications.single().effectiveOrder)
        assertEquals(1, payload.reviews.size)
        assertTrue(payload.products.single().pictures.single().url.endsWith("photo.jpeg"))
    }
}
