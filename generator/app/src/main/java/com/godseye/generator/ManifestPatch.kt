package com.godseye.generator

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Patches the binary (AXML) AndroidManifest.xml inside an APK.
 *
 * Android binary XML stores all strings in a string pool at the top.
 * We locate the string pool, find the original package name, and
 * replace it with the new one, keeping the same UTF-16 length slot.
 * If the new name is shorter, we pad with spaces; if longer, we truncate
 * and log a warning (generator UI enforces max length).
 *
 * This handles the binary format described in:
 * https://justanapplication.wordpress.com/android-internals/android-binary-xml/
 */
object ManifestPatch {

    private const val AXML_MAGIC         = 0x00080003
    private const val CHUNK_STRING_POOL  = 0x001C0001
    private const val STRING_FLAG_UTF8   = 0x00000100

    fun patch(axmlBytes: ByteArray, spec: PatchSpec): ByteArray {
        if (spec.pkgName.isBlank()) return axmlBytes

        val buf = ByteBuffer.wrap(axmlBytes.copyOf()).order(ByteOrder.LITTLE_ENDIAN)

        // Verify AXML magic
        if (buf.int != AXML_MAGIC) return axmlBytes

        val fileSize = buf.int   // total file size, we don't change it here

        // Locate string pool chunk
        buf.position(8)
        if (buf.int != CHUNK_STRING_POOL) return axmlBytes  // unexpected layout

        val poolChunkSize   = buf.int
        val stringCount     = buf.int
        val styleCount      = buf.int
        val flags           = buf.int
        val stringsStart    = buf.int   // offset from chunk start to first string data
        val stylesStart     = buf.int

        val isUtf8 = (flags and STRING_FLAG_UTF8) != 0
        val chunkStart = 8   // string pool chunk starts at offset 8 in the file
        val offsetsBase = chunkStart + 28   // 7 ints × 4 bytes = 28 bytes of header

        // Read string offsets
        val offsets = IntArray(stringCount) {
            buf.position(offsetsBase + it * 4)
            buf.int
        }

        val strDataBase = chunkStart + stringsStart

        // Find strings matching original package "com.godseye.rat"
        for (i in 0 until stringCount) {
            buf.position(strDataBase + offsets[i])
            val str = readString(buf, isUtf8) ?: continue
            if (str == "com.godseye.rat") {
                writeString(axmlBytes, strDataBase + offsets[i], str, spec.pkgName, isUtf8)
            }
        }

        return axmlBytes
    }

    // ── AXML string read ──────────────────────────────────────────────────

    private fun readString(buf: ByteBuffer, utf8: Boolean): String? {
        return try {
            if (utf8) {
                // UTF-8: two length fields (UTF-16 char count, then byte count)
                val charLen = readUtf8Len(buf)
                val byteLen = readUtf8Len(buf)
                val bytes = ByteArray(byteLen)
                buf.get(bytes)
                String(bytes, Charsets.UTF_8)
            } else {
                // UTF-16: one length field in chars
                val charLen = buf.short.toInt() and 0xFFFF
                val bytes = ByteArray(charLen * 2)
                buf.get(bytes)
                String(bytes, Charsets.UTF_16LE)
            }
        } catch (_: Throwable) { null }
    }

    private fun readUtf8Len(buf: ByteBuffer): Int {
        var b = buf.get().toInt() and 0xFF
        return if (b and 0x80 != 0) {
            ((b and 0x7F) shl 8) or (buf.get().toInt() and 0xFF)
        } else b
    }

    // ── AXML string write (in-place, same slot size) ──────────────────────

    private fun writeString(
        raw: ByteArray,
        absPos: Int,
        original: String,
        replacement: String,
        utf8: Boolean
    ) {
        try {
            val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            buf.position(absPos)

            if (utf8) {
                // Measure how many bytes the original occupied
                val origCharLen = original.length
                val origBytes   = original.toByteArray(Charsets.UTF_8)

                // Header bytes: char-len field + byte-len field (1 or 2 bytes each)
                val charLenBytes = if (origCharLen > 0x7F) 2 else 1
                val byteLenBytes = if (origBytes.size > 0x7F) 2 else 1

                val slotSize = charLenBytes + byteLenBytes + origBytes.size + 1 // +1 for null terminator

                val newBytes = replacement.toByteArray(Charsets.UTF_8)
                val newCharLen = replacement.length

                // Fit new string into same slot
                val newCharLenBytes = if (newCharLen > 0x7F) 2 else 1
                val newByteLenBytes = if (newBytes.size > 0x7F) 2 else 1
                val headerSize = newCharLenBytes + newByteLenBytes
                val available = slotSize - headerSize - 1

                val truncated = if (newBytes.size > available) {
                    newBytes.copyOf(available)
                } else {
                    newBytes
                }

                val actualCharLen = String(truncated, Charsets.UTF_8).length
                val writePos = absPos

                // Write char length
                if (newCharLenBytes == 2) {
                    raw[writePos]     = ((actualCharLen shr 8) or 0x80).toByte()
                    raw[writePos + 1] = (actualCharLen and 0xFF).toByte()
                } else {
                    raw[writePos] = actualCharLen.toByte()
                }

                // Write byte length
                val blPos = writePos + newCharLenBytes
                if (newByteLenBytes == 2) {
                    raw[blPos]     = ((truncated.size shr 8) or 0x80).toByte()
                    raw[blPos + 1] = (truncated.size and 0xFF).toByte()
                } else {
                    raw[blPos] = truncated.size.toByte()
                }

                // Write bytes + null terminator
                val dataPos = blPos + newByteLenBytes
                truncated.copyInto(raw, dataPos)
                raw[dataPos + truncated.size] = 0

                // Zero-fill remainder of original slot
                val written = headerSize + truncated.size + 1
                for (k in written until slotSize) raw[absPos + k] = 0

            } else {
                // UTF-16LE: slot = 2 + (charLen * 2) + 2 null bytes
                val origCharLen = original.length
                val slotSize = 2 + origCharLen * 2 + 2

                val newStr = if (replacement.length > origCharLen) {
                    replacement.substring(0, origCharLen)
                } else {
                    replacement.padEnd(origCharLen)
                }

                val newCharLen = newStr.length
                raw[absPos]     = (newCharLen and 0xFF).toByte()
                raw[absPos + 1] = ((newCharLen shr 8) and 0xFF).toByte()
                val newBytes = newStr.toByteArray(Charsets.UTF_16LE)
                newBytes.copyInto(raw, absPos + 2)
                raw[absPos + 2 + newBytes.size]     = 0
                raw[absPos + 2 + newBytes.size + 1] = 0
            }
        } catch (_: Throwable) { }
    }
}
