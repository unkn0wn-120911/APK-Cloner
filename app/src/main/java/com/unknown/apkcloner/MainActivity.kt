package com.unknown.apkcloner

import android.content.Intent
import android.net.Uri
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
