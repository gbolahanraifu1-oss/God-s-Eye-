package com.godseye.rat

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * Index photos and videos on the device.
 * Returns metadata + optionally the JPEG bytes for a specific media ID.
 */
object MediaIndex {

    // List all images — returns array of {id, name, path, size, date, width, height}
    fun listPhotos(ctx: Context, limit: Int = 200): String {
        val out = JSONArray()
        try {
            val proj = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.DATE_MODIFIED,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT,
                MediaStore.Images.Media.MIME_TYPE
            )
            ctx.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                proj, null, null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC LIMIT $limit"
            )?.use { c ->
                while (c.moveToNext()) {
                    out.put(JSONObject()
                        .put("id",    c.getLong(0))
                        .put("name",  c.getString(1) ?: "")
                        .put("path",  c.getString(2) ?: "")
                        .put("size",  c.getLong(3))
                        .put("date",  c.getLong(4))
                        .put("w",     c.getInt(5))
                        .put("h",     c.getInt(6))
                        .put("mime",  c.getString(7) ?: ""))
                }
            }
        } catch (_: Throwable) {}
        return JSONObject().put("type", "photos").put("data", out).toString()
    }

    // List all videos
    fun listVideos(ctx: Context, limit: Int = 100): String {
        val out = JSONArray()
        try {
            val proj = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.MIME_TYPE
            )
            ctx.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                proj, null, null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC LIMIT $limit"
            )?.use { c ->
                while (c.moveToNext()) {
                    out.put(JSONObject()
                        .put("id",   c.getLong(0))
                        .put("name", c.getString(1) ?: "")
                        .put("path", c.getString(2) ?: "")
                        .put("size", c.getLong(3))
                        .put("date", c.getLong(4))
                        .put("dur",  c.getLong(5))
                        .put("mime", c.getString(6) ?: ""))
                }
            }
        } catch (_: Throwable) {}
        return JSONObject().put("type", "videos").put("data", out).toString()
    }

    // Pull a single image by MediaStore ID — returns b64 JPEG (max 8 MB)
    fun getPhoto(ctx: Context, mediaId: Long): String {
        return try {
            val uri = Uri.withAppendedPath(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, mediaId.toString())
            val bytes = ctx.contentResolver.openInputStream(uri)?.readBytes()
                ?: return err("get_photo", "not_found: $mediaId")
            if (bytes.size > 8_000_000) return err("get_photo", "too_large: ${bytes.size}")
            JSONObject()
                .put("type",  "photo_data")
                .put("id",    mediaId)
                .put("bytes", bytes.size)
                .put("b64",   android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
                .toString()
        } catch (t: Throwable) { err("get_photo", t.message ?: "fail") }
    }

    // Delete a media file by MediaStore ID
    fun deletePhoto(ctx: Context, mediaId: Long): String {
        return try {
            val uri = Uri.withAppendedPath(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, mediaId.toString())
            val deleted = ctx.contentResolver.delete(uri, null, null)
            JSONObject().put("type", "delete_photo").put("id", mediaId).put("ok", deleted > 0).toString()
        } catch (t: Throwable) { err("delete_photo", t.message ?: "fail") }
    }

    private fun err(type: String, m: String) =
        JSONObject().put("type", type).put("error", m).toString()
}
