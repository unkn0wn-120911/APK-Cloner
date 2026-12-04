package com.unknown.apkcloner

import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.FileProvider
import com.unknown.apkcloner.ui.ApkClonerApp
import com.unknown.apkcloner.ui.MainViewModel
import java.io.File

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var pendingInstallUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ApkClonerApp(
                viewModel = viewModel,
                onShare = ::shareOutput,
                onInstall = ::installOutput
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val uri = pendingInstallUri ?: return
        if (packageManager.canRequestPackageInstalls()) {
            pendingInstallUri = null
            launchInstaller(uri)
        }
    }

    private fun outputUri(file: File?, uri: Uri?): Uri? {
        if (uri != null) return uri
        if (file == null || !file.isFile) return null
        return FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
    }

    private fun shareOutput(file: File?, uri: Uri?) {
        val content = outputUri(file, uri)
        if (content == null) {
            Toast.makeText(this, "Output APK is no longer available.", Toast.LENGTH_LONG).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, content)
            clipData = android.content.ClipData.newUri(contentResolver, "APK", content)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Share APK"))
    }

    private fun installOutput(file: File?, uri: Uri?) {
        val content = outputUri(file, uri)
        if (content == null) {
            Toast.makeText(this, "Output APK is no longer available.", Toast.LENGTH_LONG).show()
            return
        }
        if (file != null && !checkInstallCompatibility(file)) return
        if (!packageManager.canRequestPackageInstalls()) {
            pendingInstallUri = content
            Toast.makeText(this, "Allow APK Cloner to install unknown apps, then return here.", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }
        launchInstaller(content)
    }

    @Suppress("DEPRECATION")
    private fun checkInstallCompatibility(apk: File): Boolean {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val candidate = packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
        if (candidate == null) {
            Toast.makeText(this, "Android cannot read this APK. Rebuild it and try again.", Toast.LENGTH_LONG).show()
            return false
        }

        val minSdk = candidate.applicationInfo?.minSdkVersion ?: 1
        if (minSdk > Build.VERSION.SDK_INT) {
            Toast.makeText(
                this,
                "This APK requires Android $minSdk or newer. This device is Android ${Build.VERSION.SDK_INT}.",
                Toast.LENGTH_LONG
            ).show()
            return false
        }

        val installed = try {
            packageManager.getPackageInfo(candidate.packageName, flags)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } ?: return true

        val installedVersion = installed.appVersionCode()
        val candidateVersion = candidate.appVersionCode()
        if (!hasCompatibleSigner(candidate, installed)) {
            Toast.makeText(
                this,
                "Another app with this package ID is signed differently. Uninstall it before installing this APK.",
                Toast.LENGTH_LONG
            ).show()
            return false
        }
        if (candidateVersion < installedVersion) {
            Toast.makeText(
                this,
                "A newer version of ${candidate.packageName} is already installed. Uninstall it before installing this older APK.",
                Toast.LENGTH_LONG
            ).show()
            return false
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.appVersionCode(): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode else versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun hasCompatibleSigner(candidate: PackageInfo, installed: PackageInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val candidateSigning = candidate.signingInfo ?: return false
            val installedSigning = installed.signingInfo ?: return false
            val candidateSigners = if (candidateSigning.hasMultipleSigners()) {
                candidateSigning.apkContentsSigners
            } else {
                candidateSigning.signingCertificateHistory
            }.orEmpty().map { it.toCharsString() }.toSet()
            val installedSigners = if (installedSigning.hasMultipleSigners()) {
                installedSigning.apkContentsSigners
            } else {
                installedSigning.signingCertificateHistory
            }.orEmpty().map { it.toCharsString() }.toSet()
            return if (candidateSigning.hasMultipleSigners() || installedSigning.hasMultipleSigners()) {
                candidateSigners == installedSigners
            } else {
                candidateSigners.intersect(installedSigners).isNotEmpty()
            }
        }
        val candidateSigners = candidate.signatures.orEmpty().map { it.toCharsString() }.toSet()
        val installedSigners = installed.signatures.orEmpty().map { it.toCharsString() }.toSet()
        return candidateSigners.isNotEmpty() && candidateSigners == installedSigners
    }

    private fun launchInstaller(uri: Uri) {
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }
            .onFailure {
                Toast.makeText(this, "Could not open the system package installer: ${it.message}", Toast.LENGTH_LONG).show()
            }
    }
}
