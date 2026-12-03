package com.example.model

import okio.FileSystem
import okio.Path.Companion.toPath

actual fun resolveLocalFilePath(url: String?, preferredName: String?): String? {
    val clean = url?.trim().orEmpty()
    if (clean.isBlank()) return null
    val localPath = localPathFromFileUrl(clean)
    if (isLocalFilePath(localPath)) {
        val path = localPath.toPath()
        if (FileSystem.SYSTEM.exists(path)) return localPath
    }
    return null
}

actual fun resolveSharedImageModel(url: String?, preferredName: String?): Any? =
    url?.trim()?.ifBlank { null }
