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

            // Try JKS first (desktop-generated keystore), then BKS (Android default)
            val ks = loadKeystore(ksFile)
                ?: return generateAndSign(ctx, unsigned, out)

            val key  = ks.getKey("androiddebugkey", "android".toCharArray()) as PrivateKey
            val cert = ks.getCertificate("androiddebugkey") as X509Certificate

            val signerConfig = ApkSigner.SignerConfig.Builder("CERT", key, listOf(cert)).build()

            ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(unsigned)
                .setOutputApk(out)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(false)
                .setMinSdkVersion(24)
                .build()
                .sign()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            // Last resort: generate a fresh key and sign with it
            try { generateAndSign(ctx, unsigned, out) } catch (_: Throwable) { false }
        }
    }

    private fun loadKeystore(ksFile: File): KeyStore? {
        // Try JKS (PC-generated debug.keystore)
        for (type in listOf("JKS", "PKCS12", "BKS")) {
            try {
                val ks = KeyStore.getInstance(type)
                ksFile.inputStream().use { ks.load(it, "android".toCharArray()) }
                return ks
            } catch (_: Throwable) {}
        }
        return null
    }

    /**
     * No usable keystore found — generate a fresh RSA key pair in memory and sign.
     * Uses BouncyCastle which is available on Android via SpongyCastle or the built-in provider.
     */
    private fun generateAndSign(ctx: Context, unsigned: File, out: File): Boolean {
        return try {
            // Generate key pair
            val kpg = java.security.KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048)
            val kp = kpg.generateKeyPair()

            // Self-signed cert using X500Principal
            val name = javax.security.auth.x500.X500Principal("CN=Android Debug,O=Android,C=US")

            // Build a minimal X509 cert using Android's built-in support
            val cert = buildSelfSignedCert(kp, name)
                ?: return false

            val signerConfig = ApkSigner.SignerConfig.Builder(
                "CERT", kp.private, listOf(cert)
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
            true
        } catch (e: Throwable) {
            e.printStackTrace()
            false
        }
    }

    private fun buildSelfSignedCert(
        kp: java.security.KeyPair,
        name: javax.security.auth.x500.X500Principal
    ): X509Certificate? {
        return try {
            // Use Android's internal cert builder via reflection on older APIs
            // On API 24+ we can use sun.security.x509 or BouncyCastle
            val certGenClass = try {
                Class.forName("sun.security.x509.X509CertImpl")
                null // Don't use sun.* on Android
            } catch (_: Throwable) { null }

            // Use BouncyCastle provider bundled with Android
            val provider = java.security.Security.getProviders()
                .firstOrNull { it.name.contains("BC", ignoreCase = true) }

            if (provider != null) {
                buildWithBC(kp, name, provider)
            } else {
                null
            }
        } catch (_: Throwable) { null }
    }

    private fun buildWithBC(
        kp: java.security.KeyPair,
        name: javax.security.auth.x500.X500Principal,
        provider: java.security.Provider
    ): X509Certificate? {
        return try {
            // Reflective BouncyCastle cert generation (available on all Android versions)
            val v3Builder = Class.forName("org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder")
            val contentSignerBuilder = Class.forName("org.bouncycastle.operator.jcajce.JcaContentSignerBuilder")
            val certConverter = Class.forName("org.bouncycastle.cert.jcajce.JcaX509CertificateConverter")

            val notBefore = java.util.Date()
            val notAfter  = java.util.Date(notBefore.time + 10_000L * 24 * 60 * 60 * 1000)
            val serial    = java.math.BigInteger.ONE

            val builder = v3Builder.getConstructor(
                javax.security.auth.x500.X500Principal::class.java,
                java.math.BigInteger::class.java,
                java.util.Date::class.java,
                java.util.Date::class.java,
                javax.security.auth.x500.X500Principal::class.java,
                java.security.PublicKey::class.java
            ).newInstance(name, serial, notBefore, notAfter, name, kp.public)

            val signer = contentSignerBuilder
                .getConstructor(String::class.java)
                .newInstance("SHA256withRSA")
            val buildMethod = signer.javaClass.getMethod("build", java.security.PrivateKey::class.java)
            val contentSigner = buildMethod.invoke(signer, kp.private)

            val buildCert = builder.javaClass.getMethod("build", Class.forName("org.bouncycastle.operator.ContentSigner"))
            val certHolder = buildCert.invoke(builder, contentSigner)

            val converter = certConverter.getConstructor().newInstance()
            val getCert = converter.javaClass.getMethod("getCertificate", certHolder.javaClass)
            getCert.invoke(converter, certHolder) as X509Certificate
        } catch (_: Throwable) { null }
    }
}
