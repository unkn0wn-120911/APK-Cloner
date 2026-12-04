package com.unknown.apkcloner.data

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import com.unknown.apkcloner.OnDeviceCloneEngine
import com.unknown.apkcloner.model.ApkInfo
import java.io.File

class ApkRepository(private val context: Context) {
    @Suppress("DEPRECATION")
    fun inspect(uri: Uri): ApkInfo {
        val metadata = context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) null else {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else -1L
                name to size
            }
        }
        val name = metadata?.first?.takeIf(String::isNotBlank)
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf(String::isNotBlank)
            ?: "selected.apk"
        val size = metadata?.second?.takeIf { it >= 0 } ?: -1L
        val temporary = File.createTempFile("apk-cloner-inspect-", ".apk", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temporary.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Could not open the selected file.")
            val info = context.packageManager.getPackageArchiveInfo(
                temporary.absolutePath,
                PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA
            )
            val appInfo = info?.applicationInfo
            if (appInfo != null) appInfo.sourceDir = temporary.absolutePath
            val appName = appInfo?.let { context.packageManager.getApplicationLabel(it).toString() }
            return ApkInfo(uri, name, size.takeIf { it >= 0 } ?: temporary.length(), appName, info?.packageName)
        } finally {
            temporary.delete()
        }
    }

    fun copyExact(source: Uri, destination: Uri, onProgress: (Long, Long) -> Unit): Long {
        val total = inspectMetadataSize(source)
        val input = context.contentResolver.openInputStream(source)
            ?: error("Could not read the selected source APK.")
        val output = context.contentResolver.openOutputStream(destination, "w")
            ?: error("Could not open the selected destination.")
        input.use { sourceStream ->
            output.use { destinationStream ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var copied = 0L
                while (true) {
                    val count = sourceStream.read(buffer)
                    if (count < 0) break
                    destinationStream.write(buffer, 0, count)
                    copied += count
                    onProgress(copied, total)
                }
                destinationStream.flush()
                return copied
            }
        }
    }

    fun buildClone(
        apk: ApkInfo,
        appName: String,
        packageId: String,
        iconPng: ByteArray?,
        onProgress: (String) -> Unit
    ): File = OnDeviceCloneEngine.build(
        context = context,
        sourceUri = apk.uri,
        sourceName = apk.fileName,
        appName = appName,
        packageId = packageId,
        iconPng = iconPng,
        onProgress = onProgress
    )

    private fun inspectMetadataSize(uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) {
                    return cursor.getLong(column)
                }
            }
        return -1L
    }
}
