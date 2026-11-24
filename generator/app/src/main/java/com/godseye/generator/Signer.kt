package com.godseye.generator

import android.content.Context
import com.android.apksig.ApkSigner
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.cert.X509Certificate

object Signer {

    private const val KS_ASSET    = "debug.keystore"
    private const val KS_PASS     = "android"
    private const val KS_ALIAS    = "androiddebugkey"
    private const val KEY_PASS    = "android"

    /**
     * Signs [apkBytes] with the bundled debug keystore.
     * Returns signed APK bytes, or null on failure.
     */
    fun sign(ctx: Context, apkBytes: ByteArray): ByteArray? {
        return try {
            // Write unsigned APK to a temp file (apksig requires File I/O)
            val unsigned = File(ctx.cacheDir, "unsigned_${System.currentTimeMillis()}.apk")
            val signed   = File(ctx.cacheDir, "signed_${System.currentTimeMillis()}.apk")

            FileOutputStream(unsigned).use { it.write(apkBytes) }

            // Load keystore from assets
            val ksBytes = ctx.assets.open(KS_ASSET).readBytes()
            val ks = KeyStore.getInstance("JKS")
            ks.load(ksBytes.inputStream(), KS_PASS.toCharArray())

            val key   = ks.getKey(KS_ALIAS, KEY_PASS.toCharArray())
                ?: throw IllegalStateException("Key not found in keystore")
            val certs = ks.getCertificateChain(KS_ALIAS)
                ?.map { it as X509Certificate }
                ?: throw IllegalStateException("Cert chain missing")

            val config = ApkSigner.SignerConfig.Builder(
                "CERT", key as java.security.PrivateKey, certs
            ).build()

            ApkSigner.Builder(listOf(config))
                .setInputApk(unsigned)
                .setOutputApk(signed)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)
                .setMinSdkVersion(24)
                .build()
                .sign()

            val result = signed.readBytes()

            // Cleanup
            unsigned.delete()
            signed.delete()

            result
        } catch (t: Throwable) {
            t.printStackTrace()
            null
        }
    }
}
