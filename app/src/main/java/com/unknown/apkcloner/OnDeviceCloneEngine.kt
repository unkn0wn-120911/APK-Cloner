package com.unknown.apkcloner

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.android.apksig.KeyConfig
import com.reandroid.apk.ApkModule
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date
import java.util.zip.ZipException
import java.util.zip.ZipFile
import javax.security.auth.x500.X500Principal

internal object OnDeviceCloneEngine {
    private const val KEY_ALIAS = "apk_cloner_on_device_signing_key"
    private const val MAX_APK_BYTES = 150L * 1024 * 1024
    private const val MAX_EXPANDED_BYTES = 512L * 1024 * 1024
    private const val MAX_ZIP_ENTRIES = 20_000

    fun build(
        context: Context,
        sourceUri: Uri,
        sourceName: String,
        appName: String,
        packageId: String,
        iconPng: ByteArray?,
        onProgress: (String) -> Unit
    ): File {
        ApkCloneRewriter.validateInputs(appName, packageId)
        require(sourceName.endsWith(".apk", ignoreCase = true)) {
            "Select a standalone .apk file. App bundles and split-APK archives are unsupported."
        }

        val temporaryFiles = mutableListOf<File>()
        var signed: File? = null
        var module: ApkModule? = null
        try {
            fun tempFile(prefix: String): File =
                File.createTempFile(prefix, ".apk", context.cacheDir).also(temporaryFiles::add)

            val source = tempFile("apk-cloner-source-")
            val unsigned = tempFile("apk-cloner-unsigned-")
            val signedFile = tempFile("apk-cloner-signed-").also { signed = it }
            onProgress("Copying source APK to private temporary storage…")
            copySource(context, sourceUri, source)

            onProgress("Validating APK archive…")
            validateArchive(source)

            onProgress("Decoding APK manifest and resources…")
            val loadedModule = try {
                ApkModule.loadApkFile(source)
            } catch (e: Exception) {
                throw IllegalArgumentException(
                    "Could not decode this APK. It may be malformed or incompatible with the on-device resource editor.",
                    e
                )
            }
            module = loadedModule
            require(loadedModule.hasAndroidManifest()) {
                "The archive does not contain a decodable Android manifest."
            }

            onProgress("Updating manifest, package ID, and icon…")
            ApkCloneRewriter.rewrite(loadedModule, appName.trim(), packageId, iconPng)

            onProgress("Rebuilding APK…")
            loadedModule.writeApk(unsigned)
            loadedModule.close()
            module = null

            onProgress("Signing rebuilt APK…")
            signAndVerify(unsigned, signedFile) { progress -> onProgress(progress) }
            verifyAndroidPackage(context, signedFile, packageId)
            onProgress("Signature verified.")
            temporaryFiles.remove(signedFile)
            return signedFile
        } catch (e: Exception) {
            signed?.delete()
            throw e
        } finally {
            try {
                module?.close()
            } finally {
                temporaryFiles.forEach(File::delete)
            }
        }
    }

    private fun copySource(context: Context, sourceUri: Uri, destination: File) {
        val input = requireNotNull(context.contentResolver.openInputStream(sourceUri)) {
            "Could not open the selected APK."
        }
        input.use { source ->
            destination.outputStream().buffered().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var copied = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    copied += count
                    require(copied <= MAX_APK_BYTES) {
                        "APK exceeds the on-device limit of 150 MB."
                    }
                    output.write(buffer, 0, count)
                }
                require(copied > 0) { "The selected APK is empty." }
            }
        }
    }

    private fun validateArchive(file: File) {
        try {
            ZipFile(file).use { archive ->
                val entries = archive.entries()
                var entryCount = 0
                var expandedBytes = 0L
                var hasManifest = false
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    entryCount++
                    require(entryCount <= MAX_ZIP_ENTRIES) {
                        "APK contains too many ZIP entries for safe on-device processing."
                    }
                    if (entry.name == "AndroidManifest.xml") {
                        hasManifest = true
                    }
                    if (entry.size > 0) {
                        require(entry.size <= MAX_EXPANDED_BYTES - expandedBytes) {
                            "APK expands beyond the on-device processing limit of 512 MB."
                        }
                        expandedBytes += entry.size
                    }
                }
                require(hasManifest) {
                    "The selected file is not an APK: AndroidManifest.xml was not found."
                }
            }
        } catch (e: ZipException) {
            throw IllegalArgumentException("The selected file is not a valid APK archive.", e)
        } catch (e: IOException) {
            throw IllegalArgumentException("Could not read the selected APK archive.", e)
        }
    }

    private fun signAndVerify(unsigned: File, signed: File, onProgress: (String) -> Unit) {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val generator = KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_RSA,
                "AndroidKeyStore"
            )
            val notBefore = Date()
            val notAfter = Date(notBefore.time + 25L * 365 * 24 * 60 * 60 * 1000)
            generator.initialize(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                )
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(
                        KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,
                        KeyProperties.SIGNATURE_PADDING_RSA_PSS
                    )
                    .setCertificateSubject(X500Principal("CN=APK Cloner On-Device"))
                    .setCertificateSerialNumber(BigInteger.ONE)
                    .setCertificateNotBefore(notBefore)
                    .setCertificateNotAfter(notAfter)
                    .build()
            )
            generator.generateKeyPair()
        }

        val privateKey = keyStore.getKey(KEY_ALIAS, null) as? PrivateKey
            ?: throw IllegalStateException("Could not access the on-device signing key.")
        val certificate = keyStore.getCertificate(KEY_ALIAS) as? X509Certificate
            ?: throw IllegalStateException("Could not access the signing certificate.")
        val signer = ApkSigner.SignerConfig.Builder(
            "APK Cloner On-Device",
            KeyConfig.Jca(privateKey),
            listOf(certificate)
        ).build()

        ApkSigner.Builder(listOf(signer))
            .setInputApk(unsigned)
            .setOutputApk(signed)
            .setMinSdkVersion(26)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
            .sign()

        onProgress("Verifying APK signature…")
        val verification = ApkVerifier.Builder(signed).build().verify()
        check(verification.isVerified) {
            val errors = verification.errors.joinToString()
            "APK signature verification failed${if (errors.isBlank()) "." else ": $errors"}"
        }
    }

    private fun verifyAndroidPackage(context: Context, apk: File, expectedPackageId: String) {
        val packageInfo = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
        require(packageInfo?.packageName == expectedPackageId) {
            "The rebuilt APK signature is valid, but Android could not parse the APK with the expected package ID. It cannot be offered for installation."
        }
    }
}
