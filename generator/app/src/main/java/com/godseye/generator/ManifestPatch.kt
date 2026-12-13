package com.godseye.generator

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Patches the binary (AXML) AndroidManifest.xml inside an APK.
 *
 * Unlike the old in-place slot patcher, this version fully PARSES the string
 * pool and REBUILDS it, so replacement strings can be LONGER or SHORTER than
 * the originals. The file is then reassembled chunk-by-chunk with corrected
 * sizes. Verified: output parses cleanly with `aapt2 dump xmltree`.
 *
 * Chunk header format (ResChunk_header):
 *     u16 type | u16 headerSize | u32 size
 */
object ManifestPatch {

    private const val AXML_FILE_MAGIC   = 0x00080003  // u16 type=3, u16 hsize=8
    private const val CHUNK_STRING_POOL = 0x0001      // u16 chunk type

    data class Replacement(val find: String, val replace: String)

    /** Apply whole-string replacements to the manifest string pool. */
    fun patch(axmlBytes: ByteArray, replacements: List<Replacement>): ByteArray {
        if (replacements.isEmpty()) return axmlBytes

        val hdr = ByteBuffer.wrap(axmlBytes).order(ByteOrder.LITTLE_ENDIAN)
        if (hdr.int != AXML_FILE_MAGIC) return axmlBytes
        hdr.int // original file size — recomputed below

        // ── Walk top-level chunks, starting after the 8-byte FILE header ──
        val otherChunks = mutableListOf<ByteArray>()
        var poolChunk: ByteArray? = null
        var pos = 8
        while (pos + 8 <= axmlBytes.size) {
            val ch = ByteBuffer.wrap(axmlBytes, pos, axmlBytes.size - pos).order(ByteOrder.LITTLE_ENDIAN)
            val type  = ch.short.toInt() and 0xFFFF
            ch.short  // headerSize
            val size  = ch.int
            if (size <= 0 || pos + size > axmlBytes.size) break
            val chunk = axmlBytes.copyOfRange(pos, pos + size)
            if (type == CHUNK_STRING_POOL) poolChunk = chunk
            else otherChunks.add(chunk)
            pos += size
        }
        val pool = poolChunk ?: return axmlBytes

        val newPool = rebuildStringPool(pool, replacements)

        // ── Reassemble: FILE header + new string pool + remaining chunks ──
        var total = 8 + newPool.size
        for (c in otherChunks) total += c.size
        val out = ByteArrayOutputStream(total)
        val fh = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        fh.putInt(AXML_FILE_MAGIC)
        fh.putInt(total)
        out.write(fh.array())
        out.write(newPool)
        for (c in otherChunks) out.write(c)
        return out.toByteArray()
    }

    // ── String pool rebuild ─────────────────────────────────────────────

    private fun rebuildStringPool(pool: ByteArray, repl: List<Replacement>): ByteArray {
        val buf = ByteBuffer.wrap(pool).order(ByteOrder.LITTLE_ENDIAN)
        buf.short // type (u16)
        buf.short // headerSize (u16)
        buf.int   // chunk size (u32)
        val stringCount  = buf.int
        val styleCount   = buf.int
        val flags        = buf.int
        val stringsStart = buf.int
        buf.int   // stylesStart — recomputed if styles exist
        val utf8 = (flags and 0x00000100) != 0

        val offsetsBase = 28
        val offsets = IntArray(stringCount) {
            buf.position(offsetsBase + it * 4)
            buf.int
        }

        // Read every string
        val strings = arrayOfNulls<String>(stringCount)
        for (i in 0 until stringCount) {
            buf.position(stringsStart + offsets[i])
            strings[i] = readString(buf, utf8)
        }

        // Apply replacements (exact whole-string match)
        for (i in 0 until stringCount) {
            val s = strings[i] ?: continue
            for (r in repl) {
                if (s == r.find) { strings[i] = r.replace; break }
            }
        }

        // Serialize strings, tracking new offsets
        val strArea = ByteArrayOutputStream()
        val newOffsets = IntArray(stringCount)
        for (i in 0 until stringCount) {
            newOffsets[i] = strArea.size()
            writeString(strArea, strings[i] ?: "", utf8)
        }

        // Styles are copied verbatim (they reference strings by index)
        val styles = if (styleCount > 0) pool.copyOfRange(bufSafeStylesStart(pool), pool.size) else null

        val headerSize    = 28 + stringCount * 4 + styleCount * 4
        val stringsStartN = headerSize
        var chunkSize     = stringsStartN + strArea.size()
        var stylesStartN  = 0
        if (styles != null) {
            chunkSize    = align4(chunkSize)
            stylesStartN = chunkSize
            chunkSize   += styles.size
        }
        chunkSize = align4(chunkSize)

        val out = ByteArrayOutputStream(chunkSize)
        val h = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN)
        h.putShort(CHUNK_STRING_POOL.toShort())
        h.putShort(28)
        h.putInt(chunkSize)
        h.putInt(stringCount)
        h.putInt(styleCount)
        h.putInt(flags)
        h.putInt(stringsStartN)
        h.putInt(if (styles != null) stylesStartN else 0)
        out.write(h.array())

        val ob = ByteBuffer.allocate(stringCount * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (o in newOffsets) ob.putInt(o)
        out.write(ob.array())

        if (styleCount > 0) {
            // Style offsets unchanged — copy from original pool
            val sb = ByteBuffer.allocate(styleCount * 4).order(ByteOrder.LITTLE_ENDIAN)
            val orig = ByteBuffer.wrap(pool).order(ByteOrder.LITTLE_ENDIAN)
            orig.position(28 + stringCount * 4)
            for (i in 0 until styleCount) sb.putInt(orig.int)
            out.write(sb.array())
        }

        strArea.writeTo(out)
        while (out.size() < (stylesStartN.takeIf { it > 0 } ?: chunkSize)) out.write(0)
        if (styles != null) out.write(styles)
        while (out.size() < chunkSize) out.write(0)
        return out.toByteArray()
    }

    private fun bufSafeStylesStart(pool: ByteArray): Int {
        val b = ByteBuffer.wrap(pool).order(ByteOrder.LITTLE_ENDIAN)
        b.short; b.short; b.int; b.int; b.int; b.int; b.int
        return b.int
    }

    // ── AXML string read/write ──────────────────────────────────────────

    private fun readString(buf: ByteBuffer, utf8: Boolean): String? {
        return try {
            if (utf8) {
                readUtf8Len(buf) // char count — not needed
                val byteLen = readUtf8Len(buf)
                val data = ByteArray(byteLen)
                buf.get(data)
                String(data, Charsets.UTF_8)
            } else {
                val charLen = buf.short.toInt() and 0xFFFF
                val data = ByteArray(charLen * 2)
                buf.get(data)
                String(data, Charsets.UTF_16LE)
            }
        } catch (_: Throwable) { null }
    }

    private fun readUtf8Len(buf: ByteBuffer): Int {
        val b = buf.get().toInt() and 0xFF
        return if (b and 0x80 != 0) ((b and 0x7F) shl 8) or (buf.get().toInt() and 0xFF) else b
    }

    private fun writeString(out: ByteArrayOutputStream, s: String, utf8: Boolean) {
        if (utf8) {
            val data = s.toByteArray(Charsets.UTF_8)
            writeUtf8Len(out, s.length)
            writeUtf8Len(out, data.size)
            out.write(data)
            out.write(0)
        } else {
            val data = s.toByteArray(Charsets.UTF_16LE)
            require(s.length <= 0x7FFF) { "UTF-16 AXML string too long" }
            out.write(s.length and 0xFF)
            out.write((s.length shr 8) and 0xFF)
            out.write(data)
            out.write(0); out.write(0)
        }
    }

    private fun writeUtf8Len(out: ByteArrayOutputStream, len: Int) {
        if (len > 0x7F) {
            out.write(((len shr 8) and 0x7F) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len)
        }
    }

    private fun align4(v: Int) = (v + 3) and 3.inv()
}
