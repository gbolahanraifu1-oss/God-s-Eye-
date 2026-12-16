package com.godseye.generator

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Rewrites string entries inside a binary AXML (AndroidManifest.xml) chunk.
 *
 * The old approach patched UTF-16 bytes in-place with a fixed-size slot,
 * which truncated any replacement longer than the original and left stale
 * length prefixes — the generated APK crashed on launch.
 *
 * This implementation decodes the string pool, applies replacements, and
 * rebuilds the pool with correct lengths and offsets. Any-length strings
 * are safe.
 */
object ManifestPatch {

    fun patch(data: ByteArray, spec: PatchSpec): ByteArray {
        var p = data
        if (spec.pkgName.isNotBlank())
            p = rewriteStringPool(p, mapOf("com.godseye.rat" to spec.pkgName))
        if (spec.appLabel.isNotBlank())
            p = rewriteStringPool(p, mapOf("System Service" to spec.appLabel))
        return p
    }

    private fun rewriteStringPool(axml: ByteArray, repl: Map<String, String>): ByteArray {
        val buf = ByteBuffer.wrap(axml).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.short.toInt() and 0xFFFF != 0x0003) return axml
        buf.position(8)

        var poolOffset = -1
        while (buf.position() + 8 <= axml.size) {
            val chunkStart = buf.position()
            val type = buf.short.toInt() and 0xFFFF
            buf.position(chunkStart + 4)
            val size = buf.int
            if (type == 0x0001) { poolOffset = chunkStart; break }
            buf.position(chunkStart + size)
        }
        if (poolOffset < 0) return axml

        buf.position(poolOffset)
        buf.short
        val headerSize  = buf.short.toInt() and 0xFFFF
        val chunkSize   = buf.int
        val stringCount = buf.int
        val styleCount  = buf.int
        val flags       = buf.int
        val stringsStart = buf.int
        val stylesStart  = buf.int

        val utf8 = (flags and 0x100) != 0
        val offsets = IntArray(stringCount) { buf.int }
        val base = poolOffset + stringsStart
        val originals = Array(stringCount) { i -> readString(axml, base + offsets[i], utf8) }

        val patched = originals.map { s ->
            var r = s
            for ((f, t) in repl) if (r == f) r = t
            r
        }

        val body = ByteArrayOutputStream()
        val newOffsets = IntArray(stringCount)
        var pos = 0
        for (i in 0 until stringCount) {
            newOffsets[i] = pos
            val b = encodeString(patched[i], utf8)
            body.write(b); pos += b.size
        }
        val newStrings = body.toByteArray()
        val pad = (4 - (pos % 4)) % 4
        val newChunkSize = headerSize + stringCount * 4 + newStrings.size + pad

        val result = ByteArray(axml.size - chunkSize + newChunkSize)
        val rb = ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN)

        rb.put(axml, 0, poolOffset)
        rb.putShort(0x0001)
        rb.putShort(headerSize.toShort())
        rb.putInt(newChunkSize)
        rb.putInt(stringCount)
        rb.putInt(styleCount)
        rb.putInt(flags)
        rb.putInt(stringsStart)
        rb.putInt(stylesStart)
        for (o in newOffsets) rb.putInt(o)
        rb.put(newStrings)
        repeat(pad) { rb.put(0) }
        rb.put(axml, poolOffset + chunkSize, axml.size - poolOffset - chunkSize)

        ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).apply {
            position(4); putInt(result.size)
        }
        return result
    }

    private fun readString(data: ByteArray, off: Int, utf8: Boolean): String {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(off)
        return if (utf8) {
            buf.get()
            val blen = buf.get().toInt() and 0xFF
            val b = ByteArray(blen); buf.get(b)
            String(b, Charsets.UTF_8)
        } else {
            var len = buf.short.toInt() and 0xFFFF
            if (len and 0x8000 != 0)
                len = ((len and 0x7FFF) shl 16) or (buf.short.toInt() and 0xFFFF)
            val sb = StringBuilder(len)
            repeat(len) { sb.append(buf.short.toChar()) }
            sb.toString()
        }
    }

    private fun encodeString(s: String, utf8: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        if (utf8) {
            val b = s.toByteArray(Charsets.UTF_8)
            out.write(b.size shr 8 and 0xFF)
            out.write(b.size and 0xFF)
            out.write(b)
        } else {
            val chars = s.toCharArray()
            out.write(chars.size and 0xFF)
            out.write(chars.size shr 8 and 0xFF)
            for (c in chars) {
                out.write(c.code and 0xFF)
                out.write(c.code shr 8 and 0xFF)
            }
            out.write(0); out.write(0)
        }
        return out.toByteArray()
    }
}