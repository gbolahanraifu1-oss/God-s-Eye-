package com.godseye.generator

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

object Identity {
    private const val PREFS = "ge_gen"
    private const val K_ID = "gen_id"
    private const val K_TOKEN = "gen_token"

    fun genId(ctx: Context): String {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.getString(K_ID, null)?.let { return it }
        val id = "gen-" + UUID.randomUUID().toString().replace("-","").take(16)
        p.edit().putString(K_ID, id).apply()
        return id
    }

    fun genToken(ctx: Context): String {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.getString(K_TOKEN, null)?.let { return it }
        val rng = SecureRandom(); val b = ByteArray(32); rng.nextBytes(b)
        val hex = b.joinToString("") { "%02x".format(it) }
        p.edit().putString(K_TOKEN, hex).apply()
        return hex
    }

    fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }
}