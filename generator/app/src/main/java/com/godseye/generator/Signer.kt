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
            val ksFile = File(ctx.cacheDir, "debug.keystore")
            if (!ksFile.exists()) {
                ctx.assets.open("debug.keystore").use { i ->
                    FileOutputStream(ksFile).use { o -> i.copyTo(o) }
                }
            }

            val ks = KeyStore.getInstance(KeyStore.getDefaultType())
            ksFile.inputStream().use { ks.load(it, "android".toCharArray()) }

            val key = ks.getKey("androiddebugkey", "android".toCharArray()) as PrivateKey
            val cert = ks.getCertificate("androiddebugkey") as X509Certificate

            val signerConfig = ApkSigner.SignerConfig.Builder(
                "CERT",
                key,
                listOf(cert)
            ).build()

            val apkSigner = ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(unsigned)
                .setOutputApk(out)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .build()

            apkSigner.sign()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}