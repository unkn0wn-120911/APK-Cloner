package com.unknown.apkcloner

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var details: TextView
    private lateinit var appNameInput: EditText
    private lateinit var packageIdInput: EditText
    private lateinit var replacementIconPreview: ImageView
    private lateinit var cloneButton: Button
    private lateinit var exportCloneButton: Button
    private var selectedApk: Uri? = null
    private var selectedName: String = "selected.apk"
    private var selectedIconPng: ByteArray? = null
    private var generatedClone: File? = null
    private var pendingExactSource: Uri? = null
    private var isPreparingIcon = false
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        private const val PICK_APK = 100
        private const val SAVE_APK = 101
        private const val PICK_ICON = 102
        private const val SAVE_CLONE = 103
        private const val THEME_PREFERENCES = "appearance"
        private const val THEME_KEY = "theme"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(themeStyle(getSharedPreferences(THEME_PREFERENCES, MODE_PRIVATE).getString(THEME_KEY, "system")))
        super.onCreate(savedInstanceState)

        val padding = dp(20)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            setBackgroundColor(themeColor(android.R.attr.colorBackground))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }

        root.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            contentDescription = "APK Cloner icon"
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            }
        })
        root.addView(text("APK Cloner", 28f, bold = true))
        root.addView(text(
            "Make an exact copy or rebuild a parallel clone on this device.",
            14f,
            secondary = true,
            bottom = 18
        ))

        root.addView(sectionTitle("Appearance"))
        root.addView(text("Choose how APK Cloner looks.", 14f, secondary = true, bottom = 4))
        val savedTheme = getSharedPreferences(THEME_PREFERENCES, MODE_PRIVATE).getString(THEME_KEY, "system")
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (key, label) ->
            themeRow.addView(makeButton(if (savedTheme == key) "✓ $label" else label) {
                getSharedPreferences(THEME_PREFERENCES, MODE_PRIVATE).edit().putString(THEME_KEY, key).apply()
                recreate()
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginEnd = dp(4)
            })
        }
        root.addView(themeRow)

        root.addView(sectionTitle("Source APK", top = 22))
        root.addView(makeButton("Select APK") { pickApk() })
        details = text("No APK selected", 14f, bottom = 6)
        root.addView(details)

        root.addView(sectionTitle("Exact duplicate", top = 16))
        root.addView(text(
            "Copies the APK bytes unchanged. The package name and signing certificate stay the same.",
            14f,
            secondary = true,
            bottom = 4
        ))
        root.addView(makeButton("Export exact copy") { exportExactCopy() })

        root.addView(sectionTitle("Parallel clone", top = 22))
        root.addView(text(
            "Rebuild an authorized standalone APK on this device with a new app name, package ID, and optional launcher icon. The result is signed with APK Cloner's local key.",
            14f,
            secondary = true,
            bottom = 4
        ))
        root.addView(text("New app name", 14f, secondary = true, top = 6))
        appNameInput = EditText(this).apply {
            hint = "For example, My App Copy"
            isSingleLine = true
        }
        root.addView(appNameInput)
        root.addView(text("New package ID", 14f, secondary = true, top = 6))
        packageIdInput = EditText(this).apply {
            hint = "com.example.myapp.clone"
            isSingleLine = true
        }
        root.addView(packageIdInput)
        root.addView(text(
            "Replacement launcher icon (optional; centered and fitted to a square)",
            14f,
            secondary = true,
            top = 8
        ))
        replacementIconPreview = ImageView(this).apply {
            contentDescription = "Replacement launcher icon preview"
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(72)).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
        }
        root.addView(replacementIconPreview)
        root.addView(makeButton("Choose replacement icon") { pickIcon() })
        cloneButton = makeButton("Rebuild and sign on this device") { buildClone() }
        root.addView(cloneButton)
        exportCloneButton = makeButton("Export rebuilt APK") { exportClone() }.apply {
            isEnabled = false
        }
        root.addView(exportCloneButton)
        root.addView(makeButton("Show GitHub Actions fallback steps") { showParallelInstructions() })

        status = text("Choose an APK to begin.", 13f, secondary = true, top = 16)
        root.addView(status)
        setContentView(scroll)
    }

    private fun themeStyle(theme: String?): Int = when (theme) {
        "light" -> R.style.Theme_ApkCloner_Light
        "dark" -> R.style.Theme_ApkCloner_Dark
        else -> if (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        ) {
            R.style.Theme_ApkCloner_Dark
        } else {
            R.style.Theme_ApkCloner_Light
        }
    }

    private fun themeColor(attribute: Int): Int {
        val attributes = obtainStyledAttributes(intArrayOf(attribute))
        return try {
            attributes.getColor(0, Color.WHITE)
        } finally {
            attributes.recycle()
        }
    }

    private fun text(
        value: String,
        size: Float,
        bold: Boolean = false,
        secondary: Boolean = false,
        top: Int = 0,
        bottom: Int = 0
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(themeColor(if (secondary) android.R.attr.textColorSecondary else android.R.attr.textColorPrimary))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(top), 0, dp(bottom))
    }

    private fun sectionTitle(value: String, top: Int = 0) =
        text(value, 18f, bold = true, top = top, bottom = 4)

    private fun makeButton(label: String, action: () -> Unit) =
        Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }

    private fun makeButton(
        label: String,
        params: LinearLayout.LayoutParams,
        action: () -> Unit
    ) = makeButton(label, action).apply {
        layoutParams = params
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun pickApk() {
        if (cloneButton.isEnabled.not()) return
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.android.package-archive"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, PICK_APK)
    }

    private fun pickIcon() {
        if (!cloneButton.isEnabled) return
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivityForResult(intent, PICK_ICON)
    }

    @Deprecated("Using legacy callback to keep this starter small")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val resultUri = data.data ?: return
        if (requestCode == PICK_APK) {
            selectedApk = resultUri
            selectedIconPng = null
            replacementIconPreview.setImageDrawable(null)
            exportCloneButton.isEnabled = false
            generatedClone?.delete()
            generatedClone = null
            try {
                contentResolver.takePersistableUriPermission(resultUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // Some document providers grant only a temporary read permission.
            }
            selectedName = queryDisplayName(resultUri) ?: "selected.apk"
            val info = inspectApk(resultUri)
            details.text = "File: $selectedName\nApp: ${info.first ?: "Unknown"}\nPackage: ${info.second ?: "Could not read"}"
            info.first?.let { appNameInput.setText("$it Copy") }
            info.second?.let { packageIdInput.setText("$it.clone") }
            status.text = "APK selected. Choose an operation."
        } else if (requestCode == PICK_ICON) {
            prepareReplacementIcon(resultUri)
        } else if (requestCode == SAVE_APK) {
            val source = pendingExactSource ?: return
            pendingExactSource = null
            try {
                val input = requireNotNull(contentResolver.openInputStream(source)) { "Cannot read selected APK" }
                val output = requireNotNull(contentResolver.openOutputStream(resultUri, "w")) { "Cannot write destination" }
                input.use { sourceStream -> output.use { destination -> sourceStream.copyTo(destination) } }
                status.text = "Exact duplicate exported successfully."
                Toast.makeText(this, "APK copied", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                status.text = "Export failed: ${e.message ?: "Unknown error"}"
            }
        } else if (requestCode == SAVE_CLONE) {
            saveGeneratedClone(resultUri)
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
        pendingExactSource = selectedApk
        startActivityForResult(intent, SAVE_APK)
    }

    private fun buildClone() {
        if (isPreparingIcon) {
            status.text = "Wait for the replacement icon to finish processing."
            return
        }
        val source = selectedApk
        if (source == null) {
            status.text = "Select an APK first."
            return
        }
        val appName = appNameInput.text.toString().trim()
        val packageId = packageIdInput.text.toString().trim()
        try {
            ApkCloneRewriter.validateInputs(appName, packageId)
        } catch (e: IllegalArgumentException) {
            status.text = e.message ?: "Check the app name and package ID."
            return
        }

        cloneButton.isEnabled = false
        exportCloneButton.isEnabled = false
        generatedClone?.delete()
        generatedClone = null
        val sourceName = selectedName
        val icon = selectedIconPng?.copyOf()
        worker.execute {
            try {
                val output = OnDeviceCloneEngine.build(
                    this,
                    source,
                    sourceName,
                    appName,
                    packageId,
                    icon
                ) { message ->
                    mainHandler.post {
                        if (!isFinishing && !isDestroyed) status.text = message
                    }
                }
                mainHandler.post {
                    if (!isFinishing && !isDestroyed) {
                        generatedClone = output
                        cloneButton.isEnabled = true
                        exportCloneButton.isEnabled = true
                        status.text = "Clone rebuilt, signed, and verified. Export the APK to save it."
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    if (!isFinishing && !isDestroyed) {
                        cloneButton.isEnabled = true
                        status.text = "Clone failed: ${e.message ?: e.javaClass.simpleName}"
                    }
                }
            }
        }
    }

    private fun exportClone() {
        val clone = generatedClone
        if (clone == null || !clone.isFile) {
            status.text = "Build and verify a clone before exporting it."
            return
        }
        val requestedName = "Clone_${packageIdInput.text.toString().trim()}.apk"
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_TITLE, requestedName)
        }
        startActivityForResult(intent, SAVE_CLONE)
    }

    private fun saveGeneratedClone(destinationUri: Uri) {
        val clone = generatedClone
        if (clone == null || !clone.isFile) {
            status.text = "The rebuilt APK is no longer available. Build it again."
            return
        }
        try {
            val output = requireNotNull(contentResolver.openOutputStream(destinationUri, "w")) {
                "Could not open the destination for writing."
            }
            clone.inputStream().use { input ->
                output.use { destination -> input.copyTo(destination) }
            }
            status.text = "Signed and verified clone exported successfully."
            Toast.makeText(this, "Clone exported", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            status.text = "Export failed: ${e.message ?: "Unknown error"}"
        }
    }

    private fun prepareReplacementIcon(uri: Uri) {
        isPreparingIcon = true
        cloneButton.isEnabled = false
        status.text = "Preparing replacement icon…"
        worker.execute {
            try {
                val png = normalizeIcon(uri)
                val preview = BitmapFactory.decodeByteArray(png, 0, png.size)
                    ?: throw IllegalArgumentException("The selected image could not be decoded.")
                mainHandler.post {
                    if (!isFinishing && !isDestroyed) {
                        selectedIconPng = png
                        replacementIconPreview.setImageBitmap(preview)
                        isPreparingIcon = false
                        cloneButton.isEnabled = true
                        status.text = "Replacement icon ready."
                    } else {
                        preview.recycle()
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    if (!isFinishing && !isDestroyed) {
                        selectedIconPng = null
                        isPreparingIcon = false
                        cloneButton.isEnabled = true
                        status.text = "Icon selection failed: ${e.message ?: "Unsupported image"}"
                    }
                }
            }
        }
    }

    private fun normalizeIcon(uri: Uri): ByteArray {
        val input = requireNotNull(contentResolver.openInputStream(uri)) {
            "Could not open the selected image."
        }
        val bytes = input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                require(total <= 20 * 1024 * 1024) { "Image must be 20 MB or smaller." }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth in 1..16_384 && bounds.outHeight in 1..16_384) {
            "The selected file is not a supported image."
        }
        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 1024) {
            sampleSize *= 2
        }
        val bitmap = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: throw IllegalArgumentException("The selected image could not be decoded.")

        val outputBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        try {
            val scale = minOf(512f / bitmap.width, 512f / bitmap.height)
            val width = bitmap.width * scale
            val height = bitmap.height * scale
            val destination = RectF(
                (512f - width) / 2f,
                (512f - height) / 2f,
                (512f + width) / 2f,
                (512f + height) / 2f
            )
            Canvas(outputBitmap).drawBitmap(
                bitmap,
                null,
                destination,
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            return ByteArrayOutputStream().use { output ->
                check(outputBitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    "Could not prepare the replacement icon."
                }
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
            outputBitmap.recycle()
        }
    }

    private fun showParallelInstructions() {
        if (selectedApk == null) {
            status.text = "Select an APK first."
            return
        }
        status.text =
            "Parallel clone runs in GitHub Actions:\n" +
                "1. Add your authorized APK to the repository (default: input/original.apk).\n" +
                "2. Open Actions → Build Parallel Clone.\n" +
                "3. Enter a new app name, package ID, and source APK path.\n" +
                "4. Download the parallel-clone-apk artifact.\n\n" +
                "Some apps are not compatible with rebuilding."
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) return cursor.getString(0) }
        return null
    }

    @Suppress("DEPRECATION")
    private fun inspectApk(uri: Uri): Pair<String?, String?> {
        val temp = java.io.File(cacheDir, "inspect.apk")
        return try {
            val input = requireNotNull(contentResolver.openInputStream(uri)) { "Cannot read selected APK" }
            input.use { source -> temp.outputStream().use { output -> source.copyTo(output) } }
            val packageInfo = packageManager.getPackageArchiveInfo(
                temp.absolutePath,
                PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA
            )
            val appInfo = packageInfo?.applicationInfo
            if (appInfo != null) appInfo.sourceDir = temp.absolutePath
            val label = if (appInfo != null) packageManager.getApplicationLabel(appInfo).toString() else null
            Pair(label, packageInfo?.packageName)
        } catch (_: Exception) {
            Pair(null, null)
        } finally {
            temp.delete()
        }
    }
}
