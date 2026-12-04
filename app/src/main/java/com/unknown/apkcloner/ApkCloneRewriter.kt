package com.unknown.apkcloner

import com.reandroid.apk.ApkModule
import com.reandroid.archive.ByteInputSource
import com.reandroid.arsc.chunk.PackageBlock
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import com.reandroid.arsc.chunk.xml.ResXmlElement
import com.reandroid.arsc.value.Entry
import com.reandroid.arsc.value.ResConfig
import com.reandroid.arsc.value.ValueType

internal object ApkCloneRewriter {
    private val packageIdPattern =
        Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

    private val componentTags = setOf(
        "application", "activity", "activity-alias", "service", "receiver",
        "provider", "instrumentation"
    )

    fun validateInputs(appName: String, packageId: String) {
        require(appName.isNotBlank()) { "App name is required." }
        require(appName.length <= 50) { "App name must be 50 characters or fewer." }
        require(appName.none(Char::isISOControl)) { "App name cannot contain control characters." }
        require(packageId.length <= 255) { "Package ID must be 255 characters or fewer." }
        require(packageIdPattern.matches(packageId)) {
            "Package ID must have at least two valid segments, such as com.example.clone."
        }
    }

    fun rewrite(module: ApkModule, appName: String, packageId: String, iconPng: ByteArray?) {
        validateInputs(appName, packageId)

        val manifest = module.androidManifest
        require(!manifest.isSplit) {
            "Split APKs are not supported. Select a standalone APK instead."
        }
        val oldPackageId = manifest.packageName
        require(!oldPackageId.isNullOrBlank()) {
            "The APK manifest does not declare an application package ID."
        }
        require(oldPackageId != packageId) {
            "Choose a package ID different from the source APK's package ID."
        }

        removeSharedUserId(manifest)
        rewriteManifestReferences(manifest, oldPackageId, packageId)
        manifest.setApplicationLabel(appName)
        module.setPackageName(packageId)

        if (iconPng != null) {
            addLauncherIcon(module, packageId, iconPng)
        }
    }

    private fun removeSharedUserId(manifest: AndroidManifestBlock) {
        val root = requireNotNull(manifest.manifestElement) {
            "The APK manifest could not be decoded."
        }
        listOf("sharedUserId", "sharedUserMaxSdkVersion").forEach { name ->
            root.searchAttributeByName(name)?.let(root::removeAttribute)
        }
    }

    private fun rewriteManifestReferences(
        manifest: AndroidManifestBlock,
        oldPackageId: String,
        newPackageId: String
    ) {
        val root = requireNotNull(manifest.manifestElement) {
            "The APK manifest could not be decoded."
        }
        val elements = root.recursiveElements()
        while (elements.hasNext()) {
            val element = elements.next()
            val tag = element.name

            if (tag in componentTags) {
                rewriteStringAttribute(element, "name") { value ->
                    qualifyComponentName(value, oldPackageId)
                }
                if (tag == "activity-alias") {
                    rewriteStringAttribute(element, "targetActivity") { value ->
                        qualifyComponentName(value, oldPackageId)
                    }
                }
            }

            if (tag == "provider") {
                rewriteStringAttribute(element, "authorities") { value ->
                    value.split(';').joinToString(";") {
                        replacePackagePrefix(it, oldPackageId, newPackageId)
                    }
                }
            }

            if (tag == "permission" || tag == "permission-group" ||
                tag == "permission-tree" || tag.startsWith("uses-permission")
            ) {
                rewriteStringAttribute(element, "name") { value ->
                    replacePackagePrefix(value, oldPackageId, newPackageId)
                }
            }

            listOf("permission", "readPermission", "writePermission").forEach { attribute ->
                rewriteStringAttribute(element, attribute) { value ->
                    replacePackagePrefix(value, oldPackageId, newPackageId)
                }
            }
        }
    }

    private inline fun rewriteStringAttribute(
        element: ResXmlElement,
        name: String,
        transform: (String) -> String
    ) {
        val attribute = element.searchAttributeByName(name) ?: return
        if (attribute.valueType == ValueType.STRING) {
            attribute.setValueAsString(transform(attribute.valueAsString))
        }
    }

    private fun qualifyComponentName(value: String, packageId: String): String = when {
        value.isEmpty() -> value
        value.startsWith('.') -> packageId + value
        !value.contains('.') -> "$packageId.$value"
        else -> value
    }

    private fun replacePackagePrefix(value: String, oldPackageId: String, newPackageId: String): String =
        if (value == oldPackageId || value.startsWith("$oldPackageId.")) {
            newPackageId + value.removePrefix(oldPackageId)
        } else {
            value
        }

    private fun addLauncherIcon(module: ApkModule, packageId: String, iconPng: ByteArray) {
        require(module.hasTableBlock()) {
            "This APK has no resource table, so a custom launcher icon cannot be added."
        }
        val table = module.tableBlock
        val matchingPackages = table.getPackages(packageId)
        val appResources = if (matchingPackages.hasNext()) {
            matchingPackages.next()
        } else {
            table.getPackageBlockById(0x7f)
        }
        requireNotNull(appResources) {
            "Could not find the APK's application resources to add a custom icon."
        }

        val resourceName = "apk_cloner_icon_${System.currentTimeMillis()}"
        val densities = listOf(
            "" to "res/mipmap/$resourceName.png",
            "-mdpi" to "res/mipmap-mdpi/$resourceName.png",
            "-hdpi" to "res/mipmap-hdpi/$resourceName.png",
            "-xhdpi" to "res/mipmap-xhdpi/$resourceName.png",
            "-xxhdpi" to "res/mipmap-xxhdpi/$resourceName.png",
            "-xxxhdpi" to "res/mipmap-xxxhdpi/$resourceName.png"
        )
        var resourceId = 0
        densities.forEach { (qualifier, path) ->
            val entry: Entry = appResources.getOrCreate(
                ResConfig.parse(qualifier),
                "mipmap",
                resourceName
            )
            if (resourceId == 0) {
                resourceId = entry.resourceId
            } else {
                check(resourceId == entry.resourceId) {
                    "Could not create consistent icon resources for all screen densities."
                }
            }
            entry.setValueAsString(path)
            module.add(ByteInputSource(iconPng, path))
        }

        module.androidManifest.setIconResourceId(resourceId)
        if (module.androidManifest.roundIconResourceId != 0) {
            module.androidManifest.setRoundIconResourceId(resourceId)
        }
    }
}
