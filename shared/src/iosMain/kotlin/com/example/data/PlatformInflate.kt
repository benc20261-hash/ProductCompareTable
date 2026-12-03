package com.example.data

import kotlinx.cinterop.*
import okio.Buffer
import platform.zlib.*

@OptIn(ExperimentalForeignApi::class)
private fun inflateWithWindowBits(data: ByteArray, windowBits: Int): ByteArray? {
    if (data.isEmpty()) return ByteArray(0)
    val outputChunkSize = 65536
    val buffer = Buffer()

    var succeeded = false
    data.usePinned { pinned ->
        memScoped {
            val outBuf = allocArray<UByteVar>(outputChunkSize)
            val strm = alloc<z_stream>()
            strm.next_in = pinned.addressOf(0).reinterpret()
            strm.avail_in = data.size.toUInt()

            val retInit = inflateInit2(strm.ptr, windowBits)
            if (retInit != Z_OK) return null

            try {
                var ret: Int
                do {
                    strm.next_out = outBuf
                    strm.avail_out = outputChunkSize.toUInt()
                    ret = inflate(strm.ptr, Z_NO_FLUSH)
                    val have = outputChunkSize - strm.avail_out.toInt()
                    if (have > 0) {
                        val chunk = ByteArray(have) { outBuf[it].toByte() }
                        buffer.write(chunk)
                    }
                } while (ret == Z_OK)
                succeeded = (ret == Z_STREAM_END)
            } finally {
                inflateEnd(strm.ptr)
            }
        }
    }
    return if (succeeded) buffer.readByteArray() else null
}

private fun inflateRawBytes(data: ByteArray): ByteArray? =
    inflateWithWindowBits(data, -15)

actual fun platformInflate(data: ByteArray): String? =
    (inflateWithWindowBits(data, -15) ?: inflateWithWindowBits(data, 15))?.decodeToString()

actual fun extractDatabaseJsonFromZipBytes(bytes: ByteArray): String? {
    val entries = extractZipEntries(bytes)
    entries.entries.firstOrNull { (name, _) ->
        val lower = name.replace('\\', '/').lowercase()
        (lower == "database.json" || lower.endsWith("/database.json")) && !lower.contains("__macosx")
    }?.let { return it.value.decodeToString() }

    return runCatching {
        val text = bytes.decodeToString().trimStart('\uFEFF')
        if (text.trimStart().startsWith("{")) text else null
    }.getOrNull()
}

private fun ByteArray.u16(offset: Int): Int =
    (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)

private fun ByteArray.u32(offset: Int): Long =
    (this[offset].toLong() and 0xFFL) or
        ((this[offset + 1].toLong() and 0xFFL) shl 8) or
        ((this[offset + 2].toLong() and 0xFFL) shl 16) or
        ((this[offset + 3].toLong() and 0xFFL) shl 24)

private fun ByteArray.u64(offset: Int): Long =
    (u32(offset)) or (u32(offset + 4) shl 32)

private fun shouldSkipZipEntry(rawName: String): Boolean {
    val normalized = rawName.replace('\\', '/')
    val fileName = normalized.substringAfterLast('/')
    return normalized.endsWith("/") ||
        normalized.contains("__MACOSX", ignoreCase = true) ||
        fileName.startsWith("._") ||
        fileName.equals(".DS_Store", ignoreCase = true)
}

private fun parseZip64Extra(
    bytes: ByteArray,
    extraStart: Int,
    extraLen: Int,
    needUncompressed: Boolean,
    needCompressed: Boolean,
    needLocalOffset: Boolean
): Triple<Long?, Long?, Long?> {
    var pos = extraStart
    val end = (extraStart + extraLen).coerceAtMost(bytes.size)
    while (pos + 4 <= end) {
        val headerId = bytes.u16(pos)
        val dataSize = bytes.u16(pos + 2)
        val dataStart = pos + 4
        if (dataStart + dataSize > end) break
        if (headerId == 0x0001) {
            var cursor = dataStart
            var uSize: Long? = null
            var cSize: Long? = null
            var lOffset: Long? = null
            if (needUncompressed && cursor + 8 <= dataStart + dataSize) {
                uSize = bytes.u64(cursor); cursor += 8
            }
            if (needCompressed && cursor + 8 <= dataStart + dataSize) {
                cSize = bytes.u64(cursor); cursor += 8
            }
            if (needLocalOffset && cursor + 8 <= dataStart + dataSize) {
                lOffset = bytes.u64(cursor)
            }
            return Triple(uSize, cSize, lOffset)
        }
        pos = dataStart + dataSize
    }
    return Triple(null, null, null)
}

actual fun extractZipEntries(bytes: ByteArray): Map<String, ByteArray> {
    val result = linkedMapOf<String, ByteArray>()
    if (bytes.size < 22) return result

    // Locate End of Central Directory (PK\x05\x06)
    val minSearch = (bytes.size - 65557).coerceAtLeast(0)
    var eocdOffset = -1
    for (i in (bytes.size - 22) downTo minSearch) {
        if (bytes[i] == 0x50.toByte() && bytes[i + 1] == 0x4B.toByte() &&
            bytes[i + 2] == 0x05.toByte() && bytes[i + 3] == 0x06.toByte()
        ) {
            val commentLen = bytes.u16(i + 20)
            if (i + 22 + commentLen == bytes.size) {
                eocdOffset = i
                break
            }
            if (eocdOffset == -1) eocdOffset = i
        }
    }

    if (eocdOffset != -1) {
        var totalEntries = bytes.u16(eocdOffset + 10).toLong()
        var cdOffset = bytes.u32(eocdOffset + 16)

        // Check ZIP64 EOCD Locator if standard EOCD uses sentinel values
        if ((totalEntries == 0xFFFFL || cdOffset == 0xFFFFFFFFL) && eocdOffset >= 20) {
            val locOffset = eocdOffset - 20
            if (bytes.u32(locOffset) == 0x07064B50L) {
                val zip64EocdOffset = bytes.u64(locOffset + 8).toInt()
                if (zip64EocdOffset >= 0 && zip64EocdOffset + 56 <= bytes.size &&
                    bytes.u32(zip64EocdOffset) == 0x06064B50L
                ) {
                    totalEntries = bytes.u64(zip64EocdOffset + 32)
                    cdOffset = bytes.u64(zip64EocdOffset + 48)
                }
            }
        }

        var cursor = cdOffset.toInt()
        for (idx in 0 until totalEntries) {
            if (cursor < 0 || cursor + 46 > bytes.size) break
            if (bytes.u32(cursor) != 0x02014B50L) break

            val method = bytes.u16(cursor + 10)
            var compressedSize = bytes.u32(cursor + 20)
            var uncompressedSize = bytes.u32(cursor + 24)
            val nameLen = bytes.u16(cursor + 28)
            val extraLen = bytes.u16(cursor + 30)
            val commentLen = bytes.u16(cursor + 32)
            var localHeaderOffset = bytes.u32(cursor + 42)

            val nameStart = cursor + 46
            if (nameStart + nameLen > bytes.size) break
            val entryName = bytes.copyOfRange(nameStart, nameStart + nameLen)
                .decodeToString()
                .replace('\\', '/')
            val extraStart = nameStart + nameLen
            cursor = extraStart + extraLen + commentLen

            if (compressedSize == 0xFFFFFFFFL || uncompressedSize == 0xFFFFFFFFL || localHeaderOffset == 0xFFFFFFFFL) {
                val (u64, c64, l64) = parseZip64Extra(
                    bytes = bytes,
                    extraStart = extraStart,
                    extraLen = extraLen,
                    needUncompressed = uncompressedSize == 0xFFFFFFFFL,
                    needCompressed = compressedSize == 0xFFFFFFFFL,
                    needLocalOffset = localHeaderOffset == 0xFFFFFFFFL
                )
                if (u64 != null) uncompressedSize = u64
                if (c64 != null) compressedSize = c64
                if (l64 != null) localHeaderOffset = l64
            }

            if (shouldSkipZipEntry(entryName)) continue

            val lho = localHeaderOffset.toInt()
            if (lho < 0 || lho + 30 > bytes.size) continue
            if (bytes.u32(lho) != 0x04034B50L) continue
            val lfhNameLen = bytes.u16(lho + 26)
            val lfhExtraLen = bytes.u16(lho + 28)
            val dataStartLong = lho.toLong() + 30L + lfhNameLen.toLong() + lfhExtraLen.toLong()
            val dataEndLong = (dataStartLong + compressedSize).coerceAtMost(bytes.size.toLong())
            if (dataStartLong < 0L || dataStartLong > dataEndLong || dataEndLong > bytes.size.toLong()) continue

            val dataStart = dataStartLong.toInt()
            val dataEnd = dataEndLong.toInt()
            val extracted = when {
                uncompressedSize == 0L && compressedSize == 0L -> ByteArray(0)
                method == 0 -> bytes.copyOfRange(dataStart, dataEnd)
                method == 8 -> {
                    val rawData = bytes.copyOfRange(dataStart, dataEnd)
                    val inflated = inflateRawBytes(rawData)
                    if (inflated == null && uncompressedSize == 0L) ByteArray(0) else inflated
                }
                else -> null
            }
            if (extracted != null) {
                result[entryName] = extracted
            }
        }
    }

    if (result.isNotEmpty()) return result

    // Fallback: sequential Local File Header walk if EOCD / Central Directory is missing or corrupted
    var pos = 0
    while (pos + 30 <= bytes.size) {
        if (bytes.u32(pos) != 0x04034B50L) break
        val flags = bytes.u16(pos + 6)
        val method = bytes.u16(pos + 8)
        val compressedSize = bytes.u32(pos + 18)
        val uncompressedSize = bytes.u32(pos + 22)
        val nameLen = bytes.u16(pos + 26)
        val extraLen = bytes.u16(pos + 28)
        val nameStart = pos + 30
        val dataStart = nameStart + nameLen + extraLen
        if (dataStart > bytes.size) break
        val entryName = bytes.copyOfRange(nameStart, nameStart + nameLen)
            .decodeToString()
            .replace('\\', '/')

        val hasDataDescriptor = (flags and 0x08) != 0
        if (hasDataDescriptor && compressedSize == 0L) {
            // Cannot determine compressed bounds reliably without CD when size is 0 & bit-3 is set
            break
        }
        val dataEndLong = (dataStart.toLong() + compressedSize).coerceAtMost(bytes.size.toLong())
        if (dataEndLong < dataStart.toLong()) break
        val dataEnd = dataEndLong.toInt()

        if (!shouldSkipZipEntry(entryName)) {
            val extracted = when {
                uncompressedSize == 0L && compressedSize == 0L -> ByteArray(0)
                method == 0 -> bytes.copyOfRange(dataStart, dataEnd)
                method == 8 -> inflateRawBytes(bytes.copyOfRange(dataStart, dataEnd))
                else -> null
            }
            if (extracted != null) {
                result[entryName] = extracted
            }
        }
        pos = dataEnd
        if (hasDataDescriptor && pos + 16 <= bytes.size && bytes.u32(pos) == 0x08074B50L) {
            pos += 16
        } else if (hasDataDescriptor && pos + 12 <= bytes.size && bytes.u32(pos) != 0x04034B50L && bytes.u32(pos) != 0x02014B50L) {
            pos += 12
        }
    }

    return result
}

private val crcTable: IntArray by lazy {
    IntArray(256) { n ->
        var c = n
        repeat(8) {
            c = if ((c and 1) != 0) (c ushr 1) xor 0xEDB88320.toInt() else (c ushr 1)
        }
        c
    }
}

private fun crc32(data: ByteArray): Long {
    var c = 0xFFFFFFFF.toInt()
    for (b in data) {
        c = crcTable[(c xor (b.toInt() and 0xFF)) and 0xFF] xor (c ushr 8)
    }
    return (c xor 0xFFFFFFFF.toInt()).toLong() and 0xFFFFFFFFL
}

private fun Buffer.putU16(v: Int) {
    writeByte(v and 0xFF)
    writeByte((v ushr 8) and 0xFF)
}

private fun Buffer.putU32(v: Long) {
    writeByte((v and 0xFFL).toInt())
    writeByte(((v ushr 8) and 0xFFL).toInt())
    writeByte(((v ushr 16) and 0xFFL).toInt())
    writeByte(((v ushr 24) and 0xFFL).toInt())
}

actual fun createZipFromEntries(entries: Map<String, ByteArray>): ByteArray? = runCatching {
    val out = Buffer()
    val centralDir = Buffer()
    var count = 0

    entries.forEach { (name, data) ->
        val nameBytes = name.encodeToByteArray()
        val crc = crc32(data)
        val localOffset = out.size

        // Local file header (STORED, method 0)
        out.putU32(0x04034B50L)
        out.putU16(20) // version needed
        out.putU16(0x0800) // UTF-8 flag
        out.putU16(0) // compression method: STORED
        out.putU16(0) // mod time
        out.putU16(0) // mod date
        out.putU32(crc)
        out.putU32(data.size.toLong())
        out.putU32(data.size.toLong())
        out.putU16(nameBytes.size)
        out.putU16(0) // extra len
        out.write(nameBytes)
        out.write(data)

        // Central directory header
        centralDir.putU32(0x02014B50L)
        centralDir.putU16(20)
        centralDir.putU16(20)
        centralDir.putU16(0x0800)
        centralDir.putU16(0)
        centralDir.putU16(0)
        centralDir.putU16(0)
        centralDir.putU32(crc)
        centralDir.putU32(data.size.toLong())
        centralDir.putU32(data.size.toLong())
        centralDir.putU16(nameBytes.size)
        centralDir.putU16(0)
        centralDir.putU16(0)
        centralDir.putU16(0)
        centralDir.putU16(0)
        centralDir.putU32(0)
        centralDir.putU32(localOffset)
        centralDir.write(nameBytes)
        count++
    }

    val cdOffset = out.size
    val cdSize = centralDir.size
    out.writeAll(centralDir)

    // End of central directory
    out.putU32(0x06054B50L)
    out.putU16(0)
    out.putU16(0)
    out.putU16(count)
    out.putU16(count)
    out.putU32(cdSize)
    out.putU32(cdOffset)
    out.putU16(0)

    out.readByteArray()
}.getOrNull()
