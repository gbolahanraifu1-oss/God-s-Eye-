// language: Kotlin, file: DexRename.kt, target: Android (generator)
package com.godseye.generator

import org.jf.dexlib2.DexFileFactory
import org.jf.dexlib2.Opcodes
import org.jf.dexlib2.iface.DexFile
import org.jf.dexlib2.rewriter.DexRewriter
import org.jf.dexlib2.rewriter.Rewriter
import org.jf.dexlib2.rewriter.RewriterModule
import org.jf.dexlib2.rewriter.Rewriters
import org.jf.dexlib2.rewriter.TypeRewriter
import java.io.File

object DexRename {
    private const val OLD_PKG = "Lcom/godseye/rat/"
    private const val OLD_PKG_DOT = "com.godseye.rat"

    fun rename(dexBytes: ByteArray, newPkg: String): ByteArray {
        if (newPkg.isBlank() || newPkg == OLD_PKG_DOT) return dexBytes
        val newPrefix = "L" + newPkg.replace('.', '/') + "/"
        if (newPrefix == OLD_PKG) return dexBytes

        val inFile = File.createTempFile("dex_in_", ".dex")
        val outFile = File.createTempFile("dex_out_", ".dex")
        try {
            inFile.writeBytes(dexBytes)
            val opcodes = Opcodes.forApi(24)
            val dexFile: DexFile = DexFileFactory.loadDexFile(inFile, opcodes)

            val module = object : RewriterModule() {
                override fun getTypeRewriter(rewriters: Rewriters): Rewriter<String> {
                    return object : TypeRewriter(rewriters) {
                        override fun rewrite(type: String): String {
                            if (type.startsWith(OLD_PKG)) {
                                return newPrefix + type.substring(OLD_PKG.length)
                            }
                            if (type == OLD_PKG_DOT) return newPkg
                            return type
                        }
                    }
                }
            }

            val rewriter = DexRewriter(module)
            val rewritten: DexFile = rewriter.rewriteDexFile(dexFile)
            DexFileFactory.writeDexFile(outFile.absolutePath, rewritten)
            return outFile.readBytes()
        } finally {
            inFile.delete()
            outFile.delete()
        }
    }
}