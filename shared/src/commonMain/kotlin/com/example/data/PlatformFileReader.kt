package com.example.data

import io.github.vinceglb.filekit.core.PlatformFile

expect suspend fun readPickedFileBytes(file: PlatformFile): ByteArray
