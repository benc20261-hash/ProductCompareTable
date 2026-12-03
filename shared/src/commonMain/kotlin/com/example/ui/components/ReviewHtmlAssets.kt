package com.example.ui.components

import com.example.data.CrossPlatformBackupManager
import com.example.model.PictureItem
import com.example.model.isLocalFilePath
import com.example.model.localFileUrl
import com.example.model.localPathFromFileUrl
import com.example.model.resolveLocalFilePath
import com.fleeksoft.ksoup.Ksoup
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.use

data class PreparedReviewHtml(
    val html: String,
    val dataUrlToLocalUrl: Map<String, String>
)

data class PersistedReviewHtml(
    val html: String,
    val pictures: List<PictureItem>
)


@OptIn(ExperimentalEncodingApi::class)
fun prepareReviewHtmlForEditor(
    html: String,
    existingPictures: List<PictureItem> = emptyList(),
    inlineLocalImages: Boolean = true
): PreparedReviewHtml {
    val document = safeReviewDocument(html)
    val localUrlByDataUrl = linkedMapOf<String, String>()

    document.select("img[src]").forEach { image ->
        val rawSource = image.attr("src").trim()
        if (rawSource.startsWith("data:image/", ignoreCase = true)) {
            return@forEach
        }

        val altName = image.attr("alt").trim().takeIf { it.isNotBlank() }
        val token = image.attr("data-attachment-token").trim().takeIf { it.isNotBlank() }
        val sourceName = rawSource.substringAfterLast('/').substringBefore('?')

        val picture = existingPictures.firstOrNull { p ->
            val picFileName = p.url.replace('\\', '/').substringAfterLast('/')
            p.name.equals(sourceName, ignoreCase = true) ||
                picFileName.equals(sourceName, ignoreCase = true) ||
                (altName != null && (p.name.equals(altName, ignoreCase = true) || picFileName.equals(altName, ignoreCase = true))) ||
                (token != null && (p.id.equals(token, ignoreCase = true) || p.url.contains(token, ignoreCase = true))) ||
                (p.id.isNotBlank() && rawSource.contains(p.id, ignoreCase = true)) ||
                (rawSource.isNotBlank() && p.url.isNotBlank() && rawSource.endsWith(picFileName, ignoreCase = true))
        }

        val candidatesToTry = listOfNotNull(
            picture?.url,
            rawSource,
            picture?.name,
            sourceName,
            altName
        ).distinct()

        var resolvedLocalPath: String? = null
        for (candidate in candidatesToTry) {
            val candidateName = candidate.substringAfterLast('/').substringBefore('?')
            val pathStr = resolveLocalFilePath(candidate, candidateName)
            if (pathStr != null) {
                val okioPath = pathStr.toPath()
                if (okio.FileSystem.SYSTEM.exists(okioPath)) {
                    resolvedLocalPath = pathStr
                    break
                }
            }
        }

        if (resolvedLocalPath != null) {
            val localUrl = localFileUrl(resolvedLocalPath)
            if (inlineLocalImages) {
                runCatching {
                    val targetPath = resolvedLocalPath.toPath()
                    val bytes = okio.FileSystem.SYSTEM.read(targetPath) { readByteArray() }
                    val mimeType = mimeTypeFor(resolvedLocalPath)
                    val dataUrl = "data:$mimeType;base64,${Base64.encode(bytes)}"
                    localUrlByDataUrl[dataUrl] = localUrl
                    image.attr("src", dataUrl)
                }.onFailure {
                    image.attr("src", localUrl)
                }
            } else {
                image.attr("src", localUrl)
            }
        } else {
            val remoteUrl = picture?.lgUrl?.takeIf { it.startsWith("http", ignoreCase = true) }
                ?: picture?.smUrl?.takeIf { it.startsWith("http", ignoreCase = true) }
                ?: picture?.url?.takeIf { it.startsWith("http", ignoreCase = true) && !it.contains("local.review") && !it.contains("inline-attachment.invalid") }
                ?: rawSource.takeIf { it.startsWith("http", ignoreCase = true) && !it.contains("local.review") && !it.contains("inline-attachment.invalid") }

            if (remoteUrl != null) {
                image.attr("src", remoteUrl)
            } else if (picture != null) {
                image.attr("src", localFileUrl(picture.url))
            } else if (rawSource.startsWith("https://inline-attachment.invalid/", ignoreCase = true)) {
                image.removeAttr("src")
            }
        }
    }

    return PreparedReviewHtml(
        html = document.body().html(),
        dataUrlToLocalUrl = localUrlByDataUrl
    )
}

@OptIn(ExperimentalEncodingApi::class)
fun persistReviewHtmlFromEditor(
    html: String,
    existingDataUrlMappings: Map<String, String>,
    existingPictures: List<PictureItem> = emptyList()
): PersistedReviewHtml {
    val pictures = existingPictures.toMutableList()
    var failedInlineImage = false
    val inlineImagePattern = Regex(
        """data:image/[a-z0-9.+-]+;base64,[a-z0-9+/=\r\n]+""",
        RegexOption.IGNORE_CASE
    )
    val htmlWithoutInlineData = inlineImagePattern.replace(normalizeEscapedAttributeQuotes(html)) { match ->
        persistInlineImageDataUrl(match.value, existingDataUrlMappings, pictures)
            ?: run {
                failedInlineImage = true
                ""
            }
    }
    check(!failedInlineImage) {
        "An embedded review image could not be decoded"
    }

    val document = safeReviewDocument(htmlWithoutInlineData)

    document.select("img[src]").forEach { image ->
        val source = image.attr("src").trim()
        if (!source.startsWith("data:image/", ignoreCase = true)) {
            val localUrl = localPathFromFileUrl(source).takeIf {
                source.startsWith("file://", ignoreCase = true) || isLocalFilePath(it)
            }
            if (localUrl != null && FileSystem.SYSTEM.exists(localUrl.toPath())) {
                val fileName = localUrl.substringAfterLast('/')
                pictures += PictureItem(
                    id = "review_img_${fileName.hashCode().toUInt().toString(16)}",
                    name = fileName,
                    url = localUrl
                )
                image.attr("src", localFileUrl(localUrl))
            }
            return@forEach
        }

        val localUrl = persistInlineImageDataUrl(source, existingDataUrlMappings, pictures)
        if (localUrl == null) {
            image.removeAttr("src")
            return@forEach
        }
        image.attr("src", localFileUrl(localUrl))
    }

    check(document.select("img[src]").none {
        it.attr("src").startsWith("data:image/", ignoreCase = true)
    }) {
        "Embedded review images must be stored outside the review HTML"
    }

    return PersistedReviewHtml(
        html = document.body().html(),
        pictures = pictures.distinctBy { it.url }
    )
}

private fun safeReviewDocument(html: String) = Ksoup.parse(
    normalizeEscapedAttributeQuotes(html)
).apply {
    select("script,iframe,object,embed,form,style,link,meta").remove()
    getAllElements().forEach { element ->
        element.attributes().toList().forEach { attribute ->
            val key = attribute.key.lowercase()
            val value = attribute.value.trim()
            if (key.startsWith("on") || key == "srcdoc" ||
                (key == "style" &&
                    (value.contains("url(", ignoreCase = true) ||
                        value.contains("expression(", ignoreCase = true) ||
                        value.contains("@import", ignoreCase = true))) ||
                ((key == "href" || key == "src") && value.startsWith("javascript:", ignoreCase = true))
            ) {
                element.removeAttr(attribute.key)
            }
        }
    }
}

@OptIn(ExperimentalEncodingApi::class)
private fun persistInlineImageDataUrl(
    dataUrl: String,
    existingDataUrlMappings: Map<String, String>,
    pictures: MutableList<PictureItem>
): String? {
    val existingLocalUrl = existingDataUrlMappings[dataUrl]
    if (existingLocalUrl != null) {
        val localPath = localPathFromFileUrl(existingLocalUrl)
        pictures += PictureItem(
            id = "review_img_${localPath.hashCode().toUInt().toString(16)}",
            name = localPath.substringAfterLast('/'),
            url = localPath
        )
        return localFileUrl(localPath)
    }

    val comma = dataUrl.indexOf(',')
    if (comma < 0 || !dataUrl.substring(0, comma).contains(";base64", ignoreCase = true)) {
        return null
    }
    val bytes = try {
        Base64.decode(dataUrl.substring(comma + 1))
    } catch (_: IllegalArgumentException) {
        return null
    }
    val name = "review_${kotlin.random.Random.nextLong().toString(16)}.${extensionForMime(dataUrl.substringAfter("data:").substringBefore(';'))}"
    val picture = CrossPlatformBackupManager.savePictureBytesToStorage(bytes, name)
    val localPath = picture.url.removePrefix("file://")
    val localUrl = localFileUrl(localPath)
    pictures += picture.copy(url = localPath)
    return localUrl
}

internal fun decodeEvaluatedHtmlResult(result: String): String {
    var decoded = Json.decodeFromString<String>(result)
    repeat(2) {
        val trimmed = decoded.trim()
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            val unwrapped = runCatching { Json.decodeFromString<String>(trimmed) }.getOrNull()
            if (unwrapped != null && isLikelyWrappedHtml(unwrapped)) {
                decoded = unwrapped
            }
        }
    }
    return decoded
}

private fun isLikelyWrappedHtml(text: String): Boolean {
    val trimmed = text.trim()
    return (trimmed.startsWith("<") && trimmed.endsWith(">")) ||
        trimmed.contains("<p", ignoreCase = true) ||
        trimmed.contains("<h1", ignoreCase = true) ||
        trimmed.contains("<h2", ignoreCase = true) ||
        trimmed.contains("<h3", ignoreCase = true) ||
        trimmed.contains("<div", ignoreCase = true) ||
        trimmed.contains("<ul", ignoreCase = true) ||
        trimmed.contains("<ol", ignoreCase = true) ||
        trimmed.contains("<table", ignoreCase = true) ||
        trimmed.contains("<img", ignoreCase = true) ||
        trimmed.contains("<blockquote", ignoreCase = true) ||
        trimmed.contains("<br", ignoreCase = true)
}

internal fun unwrapOuterQuotedHtml(html: String): String {
    var current = html
    repeat(2) {
        val trimmed = current.trim()
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            val jsonUnwrapped = runCatching { Json.decodeFromString<String>(trimmed) }.getOrNull()
            if (jsonUnwrapped != null && isLikelyWrappedHtml(jsonUnwrapped)) {
                current = jsonUnwrapped
                return@repeat
            }
            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            if (inner.startsWith("<") && inner.endsWith(">")) {
                current = inner
                return@repeat
            }
        }
    }
    return current
}

private fun normalizeEscapedAttributeQuotes(html: String): String {
    val unescapedQuotes = unwrapOuterQuotedHtml(html)
        .replace("\"\\&quot;", "\"")
        .replace("\\&quot;\"", "\"")
        .replace("\\\"", "\"")

    return Regex(
        """style="min-width:"\s*(\d+(?:\.\d+)?px);\\_>""",
        RegexOption.IGNORE_CASE
    ).replace(unescapedQuotes) { match ->
        """style="min-width: ${match.groupValues[1]};">"""
    }
}

private fun mimeTypeFor(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
    "png" -> "image/png"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "svg" -> "image/svg+xml"
    else -> "image/jpeg"
}

private fun extensionForMime(mimeType: String): String = when (mimeType.lowercase()) {
    "image/png" -> "png"
    "image/gif" -> "gif"
    "image/webp" -> "webp"
    "image/svg+xml" -> "svg"
    else -> "jpg"
}
