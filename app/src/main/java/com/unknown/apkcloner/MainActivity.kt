package com.unknown.apkcloner

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.content.pm.PackageManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Typeface
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var details: TextView
    private var selectedApk: Uri? = null
    private var selectedName: String = "selected.apk"

    companion object {
        private const val PICK_APK = 100
        private const val SAVE_APK = 101
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(0xFFF7F7F7.toInt())
        }
        root.addView(TextView(this).apply {
            text = "APK Cloner"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF171717.toInt())
        })
        root.addView(TextView(this).apply {
            text = "Exact APK duplicate + GitHub Actions parallel clone workflow"
            textSize = 14f
            setTextColor(0xFF555555.toInt())
            setPadding(0, 8, 0, 20)
        })
        root.addView(makeButton("Select APK") { pickApk() })
        details = TextView(this).apply {
            text = "No APK selected"
            textSize = 14f
            setTextColor(0xFF222222.toInt())
            setPadding(0, 14, 0, 18)
        }
        root.addView(details)
        root.addView(makeButton("Exact Duplicate — Export APK") { exportExactCopy() })
        root.addView(makeButton("Parallel Clone — Workflow Instructions") { showParallelInstructions() })
        status = TextView(this).apply {
            text = "Choose an APK to begin."
            textSize = 13f
            setTextColor(0xFF555555.toInt())
            setPadding(0, 14, 0, 14)
        }
        root.addView(status)
        root.addView(TextView(this).apply {
            text = "Exact duplicate retains the same package ID and signature, so it cannot install beside the original. Parallel clone rebuilds and re-signs; some apps cannot be cloned."
            textSize = 12f
            setTextColor(0xFF666666.toInt())
            setPadding(0, 18, 0, 0)
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun makeButton(label: String, action: () -> Unit) =
        Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }

    private fun pickApk() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.android.package-archive"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, PICK_APK)
    }

    @Deprecated("Using legacy callback to keep this starter small")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        if (requestCode == PICK_APK) {
            selectedApk = data.data
            try {
                contentResolver.takePersistableUriPermission(data.data!!, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            selectedName = queryDisplayName(data.data!!) ?: "selected.apk"
            val info = inspectApk(data.data!!)
            details.text = "File: $selectedName\nApp: ${info.first ?: "Unknown"}\nPackage: ${info.second ?: "Could not read"}"
            status.text = "APK selected. Choose an operation."
        } else if (requestCode == SAVE_APK) {
            val source = selectedApk ?: return
            try {
                contentResolver.openInputStream(source).use { input ->
                    contentResolver.openOutputStream(data.data!!, "w").use { output ->
                        requireNotNull(input) { "Cannot read selected APK" }
                        requireNotNull(output) { "Cannot write destination" }
                        input.copyTo(output)
                    }
                }
                status.text = "Exact duplicate exported successfully."
                Toast.makeText(this, "APK copied", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                status.text = "Export failed: ${e.message ?: "Unknown error"}"
            }
        }
    }

    private fun exportExactCopy() {
        if (selectedApk == null) {
            status.text = "Select an APK first."
            return
        }
        val base = selectedName.substringAfterLast('/').ifBlank { "duplicate.apk" }
        val outputName = "Copy_" + base.removeSuffix(".apk") + ".apk"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_TITLE, outputName)
        }
        startActivityForResult(intent, SAVE_APK)
    }

    private fun showParallelInstructions() {
        if (selectedApk == null) {
            status.text = "Select an APK first. See README for the GitHub workflow."
            return
        }
        status.text = "Parallel clone steps:\n1. Copy this APK into your GitHub repo as input/original.apk.\n2. Push the file to GitHub.\n3. Open Actions → Build Parallel Clone.\n4. Enter a new app name and package ID.\n5. Download the parallel-clone-apk artifact."
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) return c.getString(0) }
        return null
    }

    @Suppress("DEPRECATION")
    private fun inspectApk(uri: Uri): Pair<String?, String?> {
        val temp = java.io.File(cacheDir, "inspect.apk")
        return try {
            contentResolver.openInputStream(uri).use { input ->
                temp.outputStream().use { output -> input!!.copyTo(output) }
            }
            val pi = packageManager.getPackageArchiveInfo(
                temp.absolutePath, PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA
            )
            val appInfo = pi?.applicationInfo
            if (appInfo != null) appInfo.sourceDir = temp.absolutePath
            val label = if (appInfo != null) packageManager.getApplicationLabel(appInfo).toString() else null
            Pair(label, pi?.packageName)
        } catch (_: Exception) {
            Pair(null, null)
        } finally {
            temp.delete()
        }
    }
}
