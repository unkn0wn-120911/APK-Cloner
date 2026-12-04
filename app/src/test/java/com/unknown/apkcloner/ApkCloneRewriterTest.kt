package com.unknown.apkcloner

import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import com.reandroid.arsc.chunk.TableBlock
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class ApkCloneRewriterTest {
    @Test
    fun rewriteChangesPackageLabelComponentsAuthoritiesAndIcon() {
        val sourcePackage = "com.example.source"
        val destinationPackage = "com.example.clone"
        val module = ApkModule()
        val table = TableBlock()
        val manifest = AndroidManifestBlock()
        module.setTableBlock(table)
        module.setManifest(manifest)
        table.newPackage(0x7f, sourcePackage)
        manifest.setPackageName(sourcePackage)
        manifest.setApplicationLabel("Original")
        requireNotNull(manifest.manifestElement)
            .getOrCreateAndroidAttribute("sharedUserId", 0x0101000b)
            .setValueAsString("android.uid.shared")

        val application = manifest.getOrCreateApplicationElement()
        val activity = application.createChildElement("activity")
        activity.getOrCreateAndroidAttribute("name", 0x01010003)
            .setValueAsString(".MainActivity")
        val provider = application.createChildElement("provider")
        provider.getOrCreateAndroidAttribute("authorities", 0x01010018)
            .setValueAsString("$sourcePackage.files;com.example.shared")
        module.add(ByteInputSource(byteArrayOf(1, 2, 3), "classes.dex"))

        val output = File.createTempFile("apk-clone-rewriter-test-", ".apk")
        try {
            ApkCloneRewriter.rewrite(module, "Cloned App", destinationPackage, byteArrayOf(4, 5, 6))
            module.writeApk(output)
        } finally {
            module.close()
        }

        try {
            val rewritten = ApkModule.loadApkFile(output)
            try {
                val rewrittenManifest = rewritten.androidManifest
                assertEquals(destinationPackage, rewrittenManifest.packageName)
                assertEquals("Cloned App", rewrittenManifest.applicationLabelString)
                assertEquals(
                    null,
                    rewrittenManifest.manifestElement?.searchAttributeByName("sharedUserId")
                )
                assertEquals(destinationPackage, rewritten.tableBlock.getPackageBlockById(0x7f).name)
                assertTrue(rewrittenManifest.iconResourceId != 0)

                val elements = rewrittenManifest.manifestElement.recursiveElements()
                var foundActivity = false
                var foundProvider = false
                while (elements.hasNext()) {
                    val element = elements.next()
                    if (element.name == "activity") {
                        assertEquals(
                            "$sourcePackage.MainActivity",
                            element.searchAttributeByName("name")?.valueAsString
                        )
                        foundActivity = true
                    } else if (element.name == "provider") {
                        assertEquals(
                            "$destinationPackage.files;com.example.shared",
                            element.searchAttributeByName("authorities")?.valueAsString
                        )
                        foundProvider = true
                    }
                }
                assertTrue(foundActivity)
                assertTrue(foundProvider)
                assertNotNull(rewritten.tableBlock.getResource(rewrittenManifest.iconResourceId))
            } finally {
                rewritten.close()
            }

            ZipFile(output).use { archive ->
                assertTrue(archive.entries().asSequence().any {
                    it.name.startsWith("res/mipmap-mdpi/apk_cloner_icon_")
                })
            }
        } finally {
            output.delete()
        }
    }

    @Test
    fun validatesPackageIdAndAppName() {
        ApkCloneRewriter.validateInputs("My Clone", "com.example.clone")
        assertThrows(IllegalArgumentException::class.java) {
            ApkCloneRewriter.validateInputs("My Clone", "not-a-package")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ApkCloneRewriter.validateInputs(" ", "com.example.clone")
        }
    }
}
