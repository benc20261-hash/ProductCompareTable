package com.example.model

import com.example.shared.getPlatformInfo
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager

actual fun resolveLocalFilePath(url: String?, preferredName: String?): String? {
    val clean = url?.trim().orEmpty()
    if (clean.isBlank() && preferredName.isNullOrBlank()) return null

    val fm = NSFileManager.defaultManager
    val storageDir = getPlatformInfo().storageDirectory
    val urlFilename = clean.substringAfterLast("/").substringBefore("?").takeIf { it.isNotBlank() }
    val candidates = listOfNotNull(
        urlFilename,
        preferredName?.trim()?.takeIf { it.isNotBlank() }
    ).distinct()

    // 1. Direct local file path
    if (clean.startsWith("/") || clean.startsWith("file://")) {
        val localPath = localPathFromFileUrl(clean)
        if (localPath.isNotBlank() && fm.fileExistsAtPath(localPath)) {
            return localPath
        }
    }

    // 2. Restored backup / local storage directories (pictures/ and review_images/)
    if (storageDir.isNotBlank()) {
        for (name in candidates) {
            val p1 = "$storageDir/pictures/$name"
            if (fm.fileExistsAtPath(p1)) return p1
            val p2 = "$storageDir/review_images/$name"
            if (fm.fileExistsAtPath(p2)) return p2
        }
    }

    // 3. Bundled iOS resources fallback
    for (name in candidates) {
        val base = name.substringBeforeLast(".", name)
        val ext = name.substringAfterLast(".", "")
        if (ext.isNotEmpty() && ext != name) {
            val bundlePath1 = NSBundle.mainBundle.pathForResource(base, ofType = ext)
            if (!bundlePath1.isNullOrBlank() && fm.fileExistsAtPath(bundlePath1)) return bundlePath1
            val baseNameOnly = base.substringAfterLast('/')
            val bundlePath2 = NSBundle.mainBundle.pathForResource(baseNameOnly, ofType = ext)
            if (!bundlePath2.isNullOrBlank() && fm.fileExistsAtPath(bundlePath2)) return bundlePath2
            val inReviewImages = NSBundle.mainBundle.pathForResource(baseNameOnly, ofType = ext, inDirectory = "review_images")
            if (!inReviewImages.isNullOrBlank() && fm.fileExistsAtPath(inReviewImages)) return inReviewImages
            val inPictures = NSBundle.mainBundle.pathForResource(baseNameOnly, ofType = ext, inDirectory = "pictures")
            if (!inPictures.isNullOrBlank() && fm.fileExistsAtPath(inPictures)) return inPictures
        }
    }

    return null
}

actual fun resolveSharedImageModel(url: String?, preferredName: String?): Any? {
    val clean = url?.trim().orEmpty()
    if (clean.isBlank() && preferredName.isNullOrBlank()) return null

    val localPath = resolveLocalFilePath(clean, preferredName)
    if (localPath != null) {
        return "file://$localPath"
    }

    if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
        if (!clean.contains("local.review", ignoreCase = true) && !clean.contains("inline-attachment.invalid", ignoreCase = true)) {
            return clean
        }
    }

    return clean.ifBlank { null }
}
