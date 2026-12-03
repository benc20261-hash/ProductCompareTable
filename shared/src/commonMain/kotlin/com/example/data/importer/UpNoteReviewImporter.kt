package com.example.data.importer

import com.example.data.CrossPlatformBackupManager
import com.example.model.PictureItem
import com.example.model.ProductItem
import com.example.model.localFileUrl
import com.example.shared.getPlatformInfo
import com.fleeksoft.ksoup.Ksoup
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.openZip

data class UpNoteReviewDraft(
    val title: String,
    val bodyHtml: String,
    val pictures: List<PictureItem>,
    val sourceName: String
)

object UpNoteReviewImporter {
    private const val MaxArchiveBytes = 100L * 1024 * 1024
    private const val MaxHtmlBytes = 12L * 1024 * 1024
    private const val MaxImageBytes = 32L * 1024 * 1024
    private const val MaxArchiveEntries = 2_000
    private const val MaxHtmlDocuments = 500
    private const val MaxExpandedBytes = 300L * 1024 * 1024

    fun importHtml(fileName: String, html: String): UpNoteReviewDraft =
        normalizeDocument(fileName, html, emptyMap())

    fun suggestMatchingProduct(
        title: String,
        bodyHtml: String,
        products: List<ProductItem>
    ): ProductItem? {
        val lowerTitle = title.lowercase()
        val lowerBody = bodyHtml.take(500).lowercase()
        val namedProducts = products.filter { it.name.isNotBlank() }

        return namedProducts.firstOrNull { lowerTitle.contains(it.name.lowercase()) }
            ?: products.firstOrNull { it.brand.isNotBlank() && lowerTitle.contains(it.brand.lowercase()) }
            ?: namedProducts.firstOrNull { lowerBody.contains(it.name.lowercase()) }
    }

    fun importZip(fileName: String, bytes: ByteArray): List<UpNoteReviewDraft> {
        require(bytes.isNotEmpty()) { "The selected archive is empty." }
        require(bytes.size <= MaxArchiveBytes) { "The selected archive is larger than 100 MB." }

        val storageDirectory = getPlatformInfo().storageDirectory
        require(storageDirectory.isNotBlank()) { "App storage is unavailable on this device." }
        val tempZipPath = "$storageDirectory/upnote-import-${kotlin.random.Random.nextLong()}.zip".toPath()
        val localFileSystem = FileSystem.SYSTEM

        return try {
            localFileSystem.createDirectories(tempZipPath.parent!!)
            localFileSystem.write(tempZipPath) { write(bytes) }

            val archive = localFileSystem.openZip(tempZipPath)
            val entries = mutableListOf<Pair<String, Path>>()
            var expandedBytes = 0L

            fun walk(directory: Path) {
                for (path in archive.list(directory)) {
                    require(entries.size < MaxArchiveEntries) {
                        "The archive contains too many files."
                    }
                    val metadata = archive.metadata(path)
                    if (metadata.isDirectory) {
                        walk(path)
                    } else {
                        val relativePath = path.toString().trimStart('/')
                        if (!relativePath.startsWith("__MACOSX/") &&
                            !relativePath.substringAfterLast('/').startsWith("._") &&
                            relativePath.substringAfterLast('/') != ".DS_Store"
                        ) {
                            val size = metadata.size ?: 0L
                            expandedBytes += size
                            require(expandedBytes <= MaxExpandedBytes) {
                                "The archive expands beyond the 300 MB import limit."
                            }
                            entries += relativePath to path
                        }
                    }
                }
            }

            walk("/".toPath())
            val entryByName = entries.toMap()
            val htmlEntries = entries
                .filter { (path, _) -> path.substringAfterLast('/').endsWith(".html", true) || path.substringAfterLast('/').endsWith(".htm", true) }
                .sortedBy { it.first }
            require(htmlEntries.size <= MaxHtmlDocuments) {
                "The archive contains more than 500 HTML notes."
            }
            require(htmlEntries.isNotEmpty()) { "No HTML notes were found in the selected archive." }

            htmlEntries.map { (htmlPath, path) ->
                val htmlSize = archive.metadata(path).size ?: 0L
                require(htmlSize <= MaxHtmlBytes) {
                    "The note ${path.name} exceeds the 12 MB HTML limit."
                }
                val html = archive.read(path) { readByteArray().decodeToString() }
                normalizeDocument(
                    fileName = path.name,
                    html = html,
                    archiveEntries = entryByName,
                    currentHtmlPath = htmlPath,
                    archiveFileSystem = archive
                )
            }
        } finally {
            if (localFileSystem.exists(tempZipPath)) {
                localFileSystem.delete(tempZipPath)
            }
        }
    }

    private fun normalizeDocument(
        fileName: String,
        html: String,
        archiveEntries: Map<String, Path>,
        currentHtmlPath: String? = null,
        archiveFileSystem: FileSystem? = null
    ): UpNoteReviewDraft {
        require(html.isNotBlank()) { "The selected HTML note is empty." }
        require(html.encodeToByteArray().size <= MaxHtmlBytes) { "The HTML note is larger than 12 MB." }

        val document = Ksoup.parse(html)
        document.select("script,iframe,object,embed,form,style,link,meta").remove()

        document.getAllElements().forEach { element ->
            element.attributes().toList().forEach { attribute ->
                val key = attribute.key.lowercase()
                val value = attribute.value.trim()
                if (key.startsWith("on") || key == "srcdoc") {
                    element.removeAttr(attribute.key)
                } else if (key == "style" &&
                    (value.contains("url(", ignoreCase = true) ||
                        value.contains("expression(", ignoreCase = true) ||
                        value.contains("@import", ignoreCase = true))
                ) {
                    element.removeAttr(attribute.key)
                } else if ((key == "href" || key == "src") &&
                    value.startsWith("javascript:", ignoreCase = true)
                ) {
                    element.removeAttr(attribute.key)
                }
            }
        }

        val pictures = mutableListOf<PictureItem>()
        val referencedImagePaths = mutableSetOf<Path>()
        val uniqueArchiveImages = archiveEntries.keys
            .groupBy { it.substringAfterLast('/').lowercase() }
            .filterValues { it.size == 1 }
            .mapValues { (_, paths) -> archiveEntries.getValue(paths.single()) }

        document.select("img[src]").forEach { image ->
            val originalSource = image.attr("src").trim()
            if (originalSource.isBlank() ||
                originalSource.startsWith("http://", true) ||
                originalSource.startsWith("https://", true) ||
                originalSource.startsWith("data:image/", true)
            ) {
                return@forEach
            }

            val imagePath = resolveArchiveImage(originalSource, currentHtmlPath, archiveEntries, uniqueArchiveImages)
                ?: throw IllegalArgumentException(
                    if (currentHtmlPath == null) {
                        "This HTML references a local image ('$originalSource'). Import the UpNote ZIP to include its image folder."
                    } else {
                        "The archive is missing an image referenced by ${currentHtmlPath.substringAfterLast('/')}: $originalSource"
                    }
                )
            referencedImagePaths += imagePath
            val imageSize = (archiveFileSystem ?: FileSystem.SYSTEM).metadata(imagePath).size ?: 0L
            require(imageSize in 1L..MaxImageBytes) {
                "The referenced image ${imagePath.name} is empty or larger than the 32 MB limit."
            }

            val stored = CrossPlatformBackupManager.savePictureBytesToStorage(
                bytes = (archiveFileSystem ?: FileSystem.SYSTEM).read(imagePath) { readByteArray() },
                originalName = imagePath.name
            )
            val storedPath = stored.url.removePrefix("file://")
            val stableSource = localFileUrl(storedPath)
            image.attr("src", stableSource)
            pictures += stored.copy(url = storedPath)
        }

        if (currentHtmlPath != null && archiveFileSystem != null) {
            val noteDirectory = currentHtmlPath.substringBeforeLast('/', "").trim('/')
            val prefix = if (noteDirectory.isBlank()) "" else "$noteDirectory/"
            val assetDirectories = setOf("images", "attachments", "assets", "_files", "pics", "media", "img")
            val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif")
            val looseImages = archiveEntries.entries.mapNotNull { (entryName, path) ->
                val relativePath = entryName.removePrefix(prefix)
                if (prefix.isNotEmpty() && relativePath == entryName) return@mapNotNull null
                val parts = relativePath.split('/')
                if (parts.size != 2 ||
                    parts.first().lowercase() !in assetDirectories ||
                    parts.last().substringAfterLast('.', "").lowercase() !in imageExtensions ||
                    path in referencedImagePaths
                ) {
                    null
                } else {
                    path
                }
            }

            if (looseImages.isNotEmpty()) {
                val section = document.body()
                    .appendElement("div")
                    .addClass("imported-images-section")
                section.appendElement("h3").text("Attached Photos & Screenshots")
                looseImages.forEach { imagePath ->
                    val imageSize = archiveFileSystem.metadata(imagePath).size ?: 0L
                    require(imageSize in 1L..MaxImageBytes) {
                        "The referenced image ${imagePath.name} is empty or larger than the 32 MB limit."
                    }
                    val stored = CrossPlatformBackupManager.savePictureBytesToStorage(
                        bytes = archiveFileSystem.read(imagePath) { readByteArray() },
                        originalName = imagePath.name
                    )
                    val storedPath = stored.url.removePrefix("file://")
                    val stableSource = localFileUrl(storedPath)
                    pictures += stored.copy(url = storedPath)
                    section.appendElement("p")
                        .appendElement("img")
                        .attr("src", stableSource)
                        .attr("alt", imagePath.name)
                }
            }
        }

        val title = document.title().trim()
            .takeUnless { it.isBlank() || it.equals("UpNote", ignoreCase = true) || it.equals("Untitled", ignoreCase = true) }
            ?: document.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: fileName.substringBeforeLast('.', fileName).ifBlank { "Imported UpNote Note" }

        val firstBodyElement = document.body().children().firstOrNull()
        if (firstBodyElement != null &&
            firstBodyElement.tagName().lowercase() in setOf("h1", "h2")
        ) {
            val heading = firstBodyElement.text().trim().lowercase()
            val normalizedTitle = title.trim().lowercase()
            if (heading.isNotBlank() &&
                (heading == normalizedTitle ||
                    heading.contains(normalizedTitle) ||
                    normalizedTitle.contains(heading))
            ) {
                firstBodyElement.remove()
            }
        }

        val body = document.body().html().trim().ifBlank { "<p></p>" }
        return UpNoteReviewDraft(
            title = title,
            bodyHtml = body,
            pictures = pictures.distinctBy { it.url },
            sourceName = fileName
        )
    }

    private fun resolveArchiveImage(
        source: String,
        htmlPath: String?,
        archiveEntries: Map<String, Path>,
        uniqueImages: Map<String, Path>
    ): Path? {
        val relativeSource = source.substringBefore('?').substringBefore('#')
            .replace('\\', '/')
            .replace("%20", " ")
        if (relativeSource.startsWith('/') || relativeSource.split('/').any { it == ".." }) return null

        val parent = htmlPath?.substringBeforeLast('/', "").orEmpty()
        val localPath = listOf(parent, relativeSource).filter { it.isNotBlank() }.joinToString("/")
        return archiveEntries[localPath]
            ?: archiveEntries[relativeSource]
            ?: uniqueImages[relativeSource.substringAfterLast('/').lowercase()]
    }
}
