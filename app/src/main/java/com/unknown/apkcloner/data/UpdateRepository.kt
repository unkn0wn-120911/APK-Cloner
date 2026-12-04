package com.unknown.apkcloner.data

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.android.apksig.ApkVerifier
import com.unknown.apkcloner.BuildConfig
import com.unknown.apkcloner.model.AppUpdate
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONObject

class UpdateRepository(private val context: Context) {
    fun checkForUpdate(): AppUpdate? {
        val connection = openConnection(LATEST_RELEASE_URL)
        try {
            connection.connectTimeout = REQUEST_TIMEOUT_MS
            connection.readTimeout = REQUEST_TIMEOUT_MS
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "APK-Cloner-Android")
            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_NOT_FOUND) {
                throw IllegalStateException("No stable APK Cloner release has been published yet.")
            }
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Update service returned HTTP ${connection.responseCode}.")
            }

            val release = connection.inputStream.bufferedReader().use { reader ->
                JSONObject(reader.readText())
            }
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null

            val version = VERSION_PATTERN.matchEntire(release.getString("tag_name"))
                ?: throw IllegalArgumentException("The latest release tag is not a valid semantic version.")
            val (major, minor, patch) = version.destructured
            val majorNumber = major.toLongOrNull()
            val minorNumber = minor.toLongOrNull()
            val patchNumber = patch.toLongOrNull()
            require(
                majorNumber != null && minorNumber != null && patchNumber != null &&
                    majorNumber <= 2_100 && minorNumber <= 999 && patchNumber <= 999
            ) {
                "The latest release tag contains a version component outside the supported range."
            }
            val versionCode = majorNumber * 1_000_000L + minorNumber * 1_000L + patchNumber
            require(versionCode in 1..MAX_ANDROID_VERSION_CODE) {
                "The latest release tag produces an invalid Android version code."
            }
            val installed = context.packageManager.getPackageInfo(context.packageName, 0)
            val installedVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                installed.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                installed.versionCode.toLong()
            }
            if (versionCode <= installedVersionCode) return null

            val assets = release.optJSONArray("assets")
                ?: throw IllegalArgumentException("The latest GitHub release has no assets.")
            val apkAsset = (0 until assets.length())
                .map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name") == APK_ASSET_NAME }
                ?: throw IllegalArgumentException("The latest GitHub release has no $APK_ASSET_NAME asset.")
            val downloadUri = Uri.parse(apkAsset.getString("browser_download_url"))
            require(isTrustedReleaseUrl(downloadUri)) {
                "GitHub returned an untrusted APK download URL."
            }
            val digest = apkAsset.optString("digest")
            val checksum = digest.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
                ?: throw IllegalArgumentException("The latest release has no GitHub SHA-256 asset digest.")
            require(SHA256_PATTERN.matches(checksum)) {
                "The latest release has an invalid SHA-256 asset digest."
            }

            return AppUpdate(
                versionCode = versionCode,
                versionName = "$major.$minor.$patch",
                downloadUrl = downloadUri.toString(),
                sha256 = checksum.lowercase(),
                releaseNotes = release.optString("body")
            )
        } finally {
            connection.disconnect()
        }
    }

    fun downloadAndVerify(update: AppUpdate): File {
        require(isTrustedReleaseUrl(Uri.parse(update.downloadUrl))) {
            "The update release URL is not trusted."
        }
        require(SHA256_PATTERN.matches(update.sha256)) {
            "The update release is missing a valid SHA-256 checksum."
        }
        val output = File.createTempFile("apk-cloner-update-", ".apk", context.cacheDir)
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            val connection = openConnection(update.downloadUrl)
            try {
                connection.connectTimeout = REQUEST_TIMEOUT_MS
                connection.readTimeout = DOWNLOAD_TIMEOUT_MS
                connection.requestMethod = "GET"
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IOException("APK download returned HTTP ${connection.responseCode}.")
                }
                val declaredLength = connection.contentLengthLong
                require(declaredLength <= MAX_DOWNLOAD_BYTES) {
                    "The update APK exceeds the 200 MB download limit."
                }

                var downloaded = 0L
                connection.inputStream.use { input ->
                    output.outputStream().buffered().use { fileOutput ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloaded += count
                            require(downloaded <= MAX_DOWNLOAD_BYTES) {
                                "The update APK exceeds the 200 MB download limit."
                            }
                            digest.update(buffer, 0, count)
                            fileOutput.write(buffer, 0, count)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }

            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            require(actualHash == update.sha256) {
                "The downloaded APK checksum does not match the release."
            }
            verifyPackageAndSigner(output, update)
            return output
        } catch (error: Exception) {
            output.delete()
            throw error
        }
    }

    private fun verifyPackageAndSigner(file: File, update: AppUpdate) {
        val archiveInfo = context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            ?: throw IllegalArgumentException("The downloaded file is not a readable APK.")
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        require(archiveInfo.packageName == BuildConfig.APPLICATION_ID) {
            "The downloaded APK is not APK Cloner."
        }
        require(archiveVersionCode == update.versionCode) {
            "The APK version does not match the update information."
        }

        val verification = ApkVerifier.Builder(file).build().verify()
        require(verification.isVerified) {
            "The APK signature is invalid: ${verification.errors.joinToString()}"
        }
        val downloadSigners = verification.signerCertificates
            .map { sha256(it.encoded) }
            .toSet()
        val installedSigners = installedSignerDigests()
        require(downloadSigners == installedSigners) {
            "This update is signed with a different key. Android cannot install it over the current app. Uninstall the current APK before installing this one; app data may be removed."
        }
    }

    @Suppress("DEPRECATION")
    private fun installedSignerDigests(): Set<String> {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, flags)
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            packageInfo.signatures
        }
        return signatures.orEmpty().map { sha256(it.toByteArray()) }.toSet()
    }

    private fun openConnection(url: String): HttpURLConnection {
        val parsed = Uri.parse(url)
        require(parsed.scheme == "https" && parsed.host != null) {
            "Only HTTPS update URLs are allowed."
        }
        val connection = URL(url).openConnection() as? HttpURLConnection
            ?: throw IOException("Could not open a secure network connection.")
        return connection
    }

    private fun isTrustedReleaseUrl(uri: Uri): Boolean =
        uri.scheme == "https" &&
            uri.host == GITHUB_RELEASE_HOST &&
            uri.path.orEmpty().startsWith(GITHUB_RELEASE_PATH)

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/unkn0wn-120911/APK-Cloner/releases/latest"
        const val APK_ASSET_NAME = "app-debug.apk"
        const val REQUEST_TIMEOUT_MS = 10_000
        const val DOWNLOAD_TIMEOUT_MS = 60_000
        const val MAX_DOWNLOAD_BYTES = 200L * 1024 * 1024
        const val MAX_ANDROID_VERSION_CODE = 2_100_000_000L
        const val GITHUB_RELEASE_HOST = "github.com"
        const val GITHUB_RELEASE_PATH = "/unkn0wn-120911/APK-Cloner/releases/download/"
        val VERSION_PATTERN = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)$")
        val SHA256_PATTERN = Regex("^[a-fA-F0-9]{64}$")
    }
}
