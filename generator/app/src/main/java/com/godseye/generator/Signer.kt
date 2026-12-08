package com.godseye.generator

import android.content.Context
import com.android.apksig.ApkSigner
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

object Signer {
    fun sign(ctx: Context, unsigned: File, out: File): Boolean {
        return try {
            // Extract keystore from assets to cache
            val ksFile = File(ctx.cacheDir, "debug.keystore")
            if (!ksFile.exists()) {
                ctx.assets.open("debug.keystore").use { i ->
                    FileOutputStream(ksFile).use { o -> i.copyTo(o) }
                }
            }

            // Try all keystore types — desktop generates JKS, Android prefers BKS
            val ks = listOf("JKS", "PKCS12", "BKS").firstNotNullOfOrNull { type ->
                try {
                    KeyStore.getInstance(type).also { k ->
                        ksFile.inputStream().use { k.load(it, "android".toCharArray()) }
                    }
                } catch (_: Throwable) { null }
            } ?: return false

            val alias = ks.aliases().asSequence().firstOrNull() ?: "androiddebugkey"
            val key   = ks.getKey(alias, "android".toCharArray()) as PrivateKey
            val cert  = ks.getCertificate(alias) as X509Certificate

            val signerConfig = ApkSigner.SignerConfig.Builder(
                "CERT", key, listOf(cert)
            ).build()

            ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(unsigned)
                .setOutputApk(out)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(false)
                .setMinSdkVersion(24)
                .build()
                .sign()

            out.exists() && out.length() > unsigned.length() / 2
        } catch (e: Throwable) {
            e.printStackTrace()
            false
        }
    }
}
