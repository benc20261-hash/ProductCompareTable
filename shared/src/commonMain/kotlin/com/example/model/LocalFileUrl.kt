package com.example.model

private val windowsAbsolutePath = Regex("^[A-Za-z]:[/\\\\]")

fun isLocalFilePath(value: String): Boolean =
    value.startsWith('/') || windowsAbsolutePath.containsMatchIn(value)

fun localPathFromFileUrl(value: String): String {
    val path = if (value.startsWith("file://", ignoreCase = true)) {
        value.substring(7)
    } else {
        value
    }.replace('\\', '/')

    val withoutWindowsUriRoot = if (Regex("^/[A-Za-z]:/").containsMatchIn(path)) {
        path.drop(1)
    } else {
        path
    }

    return withoutWindowsUriRoot
        .replace("%20", " ", ignoreCase = true)
        .replace("%23", "#", ignoreCase = true)
        .replace("%3F", "?", ignoreCase = true)
        .replace("%25", "%", ignoreCase = true)
}

fun localFileUrl(value: String): String {
    val path = localPathFromFileUrl(value).replace('\\', '/')
    val encodedPath = path
        .replace("%", "%25")
        .replace(" ", "%20")
        .replace("#", "%23")
        .replace("?", "%3F")

    return if (windowsAbsolutePath.containsMatchIn(path)) {
        "file:///$encodedPath"
    } else if (path.startsWith('/')) {
        "file://$encodedPath"
    } else {
        "file:///$encodedPath"
    }
}
