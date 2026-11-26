package com.godseye.generator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File

object IconForge {
    private val SIZES = mapOf(
        "res/mipmap-mdpi"    to 48,
        "res/mipmap-hdpi"    to 72,
        "res/mipmap-xhdpi"   to 96,
        "res/mipmap-xxhdpi"  to 144,
        "res/mipmap-xxxhdpi" to 192
    )

    fun renderSet(ctx: Context, src: File): Map<String, ByteArray> {
        val bmp = BitmapFactory.decodeFile(src.absolutePath)
            ?: throw IllegalArgumentException("bad image")
        val out = LinkedHashMap<String, ByteArray>()
        for ((bucket, px) in SIZES) {
            val scaled = Bitmap.createScaledBitmap(bmp, px, px, true)
            val bos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 100, bos)
            out[bucket] = bos.toByteArray()
            scaled.recycle()
        }
        bmp.recycle()
        return out
    }
}