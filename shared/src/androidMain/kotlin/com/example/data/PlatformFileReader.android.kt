package com.example.data

import io.github.vinceglb.filekit.core.PlatformFile

actual suspend fun readPickedFileBytes(file: PlatformFile): ByteArray = file.readBytes()
