package com.example.data

import io.github.vinceglb.filekit.core.PlatformFile
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingUncached
import platform.Foundation.NSError
import platform.Foundation.NSFileCoordinator
import platform.Foundation.NSFileCoordinatorReadingWithoutChanges
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual suspend fun readPickedFileBytes(file: PlatformFile): ByteArray = withContext(Dispatchers.IO) {
    val nsUrl = file.nsUrl
    var failureMessage: String? = null
    val didStartAccess = nsUrl.startAccessingSecurityScopedResource()
    val directBytes = try {
        val (coordBytes, coordErr) = readUrlWithCoordinator(nsUrl)
        if (coordBytes != null) {
            coordBytes
        } else {
            val (rawBytes, rawErr) = readUrlDirectly(nsUrl)
            if (rawBytes != null) {
                rawBytes
            } else {
                failureMessage = rawErr ?: coordErr
                null
            }
        }
    } finally {
        if (didStartAccess) {
            nsUrl.stopAccessingSecurityScopedResource()
        }
    }
    if (directBytes != null) return@withContext directBytes

    runCatching { file.readBytes() }.getOrElse { fallbackErr ->
        throw IllegalStateException(
            failureMessage ?: fallbackErr.message ?: "Failed to read selected file from iOS storage",
            fallbackErr
        )
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun readUrlWithCoordinator(nsUrl: NSURL): Pair<ByteArray?, String?> {
    var resultBytes: ByteArray? = null
    var failureMsg: String? = null
    memScoped {
        val coordError = alloc<ObjCObjectVar<NSError?>>()
        val coordinator = NSFileCoordinator(filePresenter = null)
        coordinator.coordinateReadingItemAtURL(
            url = nsUrl,
            options = NSFileCoordinatorReadingWithoutChanges,
            error = coordError.ptr
        ) { coordinatedUrl ->
            val targetUrl = coordinatedUrl ?: nsUrl
            val readError = alloc<ObjCObjectVar<NSError?>>()
            val nsData = NSData.dataWithContentsOfURL(targetUrl, NSDataReadingUncached, readError.ptr)
                ?: NSData.dataWithContentsOfURL(targetUrl, 0uL, readError.ptr)
            if (nsData != null) {
                resultBytes = nsData.toByteArray()
            } else {
                failureMsg = readError.value?.localizedDescription
            }
        }
        if (resultBytes == null && failureMsg == null) {
            failureMsg = coordError.value?.localizedDescription
        }
    }
    return resultBytes to failureMsg
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun readUrlDirectly(nsUrl: NSURL): Pair<ByteArray?, String?> = memScoped {
    val readError = alloc<ObjCObjectVar<NSError?>>()
    val nsData = NSData.dataWithContentsOfURL(nsUrl, NSDataReadingUncached, readError.ptr)
        ?: NSData.dataWithContentsOfURL(nsUrl, 0uL, readError.ptr)
    if (nsData != null) {
        nsData.toByteArray() to null
    } else {
        null to readError.value?.localizedDescription
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size <= 0) return ByteArray(0)
    val src = bytes ?: return ByteArray(0)
    return ByteArray(size).apply {
        memcpy(this.refTo(0), src, length)
    }
}
