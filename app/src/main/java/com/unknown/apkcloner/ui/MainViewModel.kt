package com.unknown.apkcloner.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.ByteArrayOutputStream
import com.unknown.apkcloner.ApkCloneRewriter
import com.unknown.apkcloner.data.ApkRepository
import com.unknown.apkcloner.data.UpdateRepository
import com.unknown.apkcloner.model.AppUpdate
import com.unknown.apkcloner.model.ApkInfo
import com.unknown.apkcloner.model.BuildStep
import com.unknown.apkcloner.model.CloneProgress
import com.unknown.apkcloner.model.HistoryEntry
import com.unknown.apkcloner.model.OperationResult
import com.unknown.apkcloner.model.OperationStatus
import com.unknown.apkcloner.model.OperationType
import com.unknown.apkcloner.model.StepState
import com.unknown.apkcloner.model.onDeviceBuildSteps
import java.io.File
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
    val selectedApk: ApkInfo? = null,
    val appName: String = "",
    val appNameError: String? = null,
    val packageId: String = "",
    val packageIdError: String? = null,
    val iconPng: ByteArray? = null,
    val isInspecting: Boolean = false,
    val isCopying: Boolean = false,
    val copyBytes: Long = 0,
    val copyTotalBytes: Long = -1,
    val cloneProgress: CloneProgress? = null,
    val operationResult: OperationResult? = null,
    val operationError: String? = null,
    val operationNotice: String? = null,
    val isExporting: Boolean = false,
    val history: List<HistoryEntry> = emptyList(),
    val theme: String = "dark",
    val isCheckingUpdate: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val availableUpdate: AppUpdate? = null,
    val verifiedUpdateApk: File? = null,
    val updateError: String? = null,
    val updateMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ApkRepository(application)
    private val updateRepository = UpdateRepository(application)
    private val preferences = application.getSharedPreferences("appearance", 0)
    private val ids = AtomicLong()
    private val _state = MutableStateFlow(
        MainUiState(theme = preferences.getString("theme", "dark") ?: "dark")
    )
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    init {
        checkForUpdate()
    }

    fun checkForUpdate() {
        if (_state.value.isCheckingUpdate) return
        _state.update {
            it.copy(isCheckingUpdate = true, updateError = null, updateMessage = null)
        }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { updateRepository.checkForUpdate() } }
                .onSuccess { update ->
                    _state.update { current ->
                        current.verifiedUpdateApk?.delete()
                        current.copy(
                            isCheckingUpdate = false,
                            availableUpdate = update,
                            verifiedUpdateApk = null,
                            updateError = null,
                            updateMessage = if (update == null) {
                                "You're running the latest available version."
                            } else {
                                "Version ${update.versionName} is available."
                            }
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { current ->
                        current.verifiedUpdateApk?.delete()
                        current.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            verifiedUpdateApk = null,
                            updateError = error.message ?: "Could not check for updates.",
                            updateMessage = null
                        )
                    }
                }
        }
    }

    fun downloadUpdate() {
        val update = _state.value.availableUpdate ?: return
        if (_state.value.isDownloadingUpdate) return
        _state.update {
            it.copy(
                isDownloadingUpdate = true,
                updateError = null,
                updateMessage = "Downloading and verifying the APK…"
            )
        }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { updateRepository.downloadAndVerify(update) } }
                .onSuccess { apk ->
                    _state.update { current ->
                        current.verifiedUpdateApk?.takeIf { it != apk }?.delete()
                        current.copy(
                            isDownloadingUpdate = false,
                            verifiedUpdateApk = apk,
                            updateError = null,
                            updateMessage = "APK verified. Review the system installer to continue."
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            isDownloadingUpdate = false,
                            verifiedUpdateApk = null,
                            updateError = error.message ?: "Could not download or verify the update.",
                            updateMessage = null
                        )
                    }
                }
        }
    }

    fun selectApk(uri: Uri) {
        _state.update {
            it.copy(
                isInspecting = true,
                operationError = null,
                operationNotice = null,
                operationResult = null
            )
        }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { repository.inspect(uri) } }
                .onSuccess { info ->
                    val defaultPackage = info.packageId?.let { "$it.clone" } ?: ""
                    val defaultAppName = info.appName?.let { "$it Copy" } ?: ""
                    _state.update {
                        it.copy(
                            selectedApk = info,
                            appName = defaultAppName,
                            appNameError = when {
                                defaultAppName.isBlank() -> "App name is required."
                                defaultAppName.length > 50 -> "App name must be 50 characters or fewer."
                                else -> null
                            },
                            packageId = defaultPackage,
                            packageIdError = validatePackage(defaultPackage),
                            iconPng = null,
                            isInspecting = false,
                            operationError = null
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            selectedApk = null,
                            isInspecting = false,
                            operationError = error.message ?: "Could not read the selected APK."
                        )
                    }
                }
        }
    }

    fun setAppName(value: String) {
        val error = when {
            value.isBlank() -> "App name is required."
            value.length > 50 -> "App name must be 50 characters or fewer."
            value.any(Char::isISOControl) -> "App name cannot contain control characters."
            else -> null
        }
        _state.update {
            it.copy(
                appName = value,
                appNameError = error,
                operationError = null,
                operationNotice = null
            )
        }
    }

    fun setPackageId(value: String) {
        _state.update {
            val error = validatePackage(value)
                ?: if (value == it.selectedApk?.packageId) "Choose a package ID different from the source APK." else null
            it.copy(packageId = value, packageIdError = error, operationError = null, operationNotice = null)
        }
    }

    fun setIcon(png: ByteArray?) {
        _state.update { it.copy(iconPng = png, operationError = null, operationNotice = null) }
    }

    fun selectIcon(uri: Uri) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { normalizeIcon(uri) } }
                .onSuccess { setIcon(it) }
                .onFailure {
                    _state.update { state ->
                        state.copy(operationError = it.message ?: "Could not read the selected icon.")
                    }
                }
        }
    }

    fun showError(message: String) {
        _state.update { it.copy(operationError = message) }
    }

    fun setTheme(theme: String) {
        if (theme !in setOf("dark", "light", "system")) return
        preferences.edit().putString("theme", theme).apply()
        _state.update { it.copy(theme = theme) }
    }

    fun copyExact(destination: Uri) {
        val source = _state.value.selectedApk ?: return
        _state.update {
            it.copy(
                isCopying = true,
                copyBytes = 0,
                copyTotalBytes = source.sizeBytes,
                operationError = null,
                operationNotice = null,
                operationResult = null
            )
        }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    repository.copyExact(source.uri, destination) { copied, total ->
                        _state.update { state ->
                            state.copy(
                                copyBytes = copied,
                                copyTotalBytes = total.takeIf { it > 0 } ?: state.copyTotalBytes
                            )
                        }
                    }
                }
            }.onSuccess { copiedBytes ->
                val destinationName = "Copy_${source.fileName.substringBeforeLast('.')}.apk"
                val appName = source.appName ?: source.fileName
                _state.update { state ->
                    state.copy(
                        isCopying = false,
                        operationResult = OperationResult(
                            output = null,
                            outputUri = destination,
                            outputFileName = destinationName,
                            fileSizeBytes = copiedBytes,
                            appName = appName,
                            packageId = source.packageId,
                            operation = OperationType.EXACT_COPY,
                            signingStatus = "Original bytes and signature preserved"
                        ),
                        operationNotice = null,
                        history = listOf(
                            HistoryEntry(
                                ids.incrementAndGet(),
                                appName,
                                OperationType.EXACT_COPY,
                                Instant.now(),
                                OperationStatus.SUCCESS,
                                destinationName
                            )
                        ) + state.history
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        isCopying = false,
                        operationError = error.message ?: "The APK copy failed.",
                        history = listOf(
                            HistoryEntry(
                                ids.incrementAndGet(),
                                source.appName ?: source.fileName,
                                OperationType.EXACT_COPY,
                                Instant.now(),
                                OperationStatus.FAILED,
                                source.fileName
                            )
                        ) + it.history
                    )
                }
            }
        }
    }

    fun buildClone() {
        val snapshot = _state.value
        val apk = snapshot.selectedApk ?: run {
            _state.update { it.copy(operationError = "Select an APK first.") }
            return
        }
        val validation = validatePackage(snapshot.packageId)
        val packageError = validation
            ?: if (snapshot.packageId == apk.packageId) "Choose a package ID different from the source APK." else null
        val appNameError = when {
            snapshot.appName.isBlank() -> "App name is required."
            snapshot.appName.length > 50 -> "App name must be 50 characters or fewer."
            snapshot.appName.any(Char::isISOControl) -> "App name cannot contain control characters."
            else -> null
        }
        if (appNameError != null || packageError != null) {
            _state.update {
                it.copy(
                    appNameError = appNameError,
                    packageIdError = packageError,
                    operationError = null
                )
            }
            return
        }
        val initial = onDeviceBuildSteps()
        _state.update {
            it.copy(
                cloneProgress = CloneProgress(steps = initial),
                operationResult = null,
                operationError = null,
                operationNotice = null
            )
        }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    repository.buildClone(
                        apk,
                        snapshot.appName.trim(),
                        snapshot.packageId.trim(),
                        snapshot.iconPng
                    ) { progress ->
                        updateBuildProgress(progress)
                    }
                }
            }.onSuccess { output ->
                completeBuildProgress()
                val appName = snapshot.appName.trim()
                val packageId = snapshot.packageId.trim()
                val result = OperationResult(
                    output,
                    null,
                    output.name,
                    output.length(),
                    appName,
                    packageId,
                    OperationType.PARALLEL_CLONE,
                    "Signed with local key and verified"
                )
                _state.update { state ->
                    state.copy(
                        operationResult = result,
                        cloneProgress = null,
                        operationError = null,
                        history = listOf(
                            HistoryEntry(
                                ids.incrementAndGet(),
                                appName,
                                OperationType.PARALLEL_CLONE,
                                Instant.now(),
                                OperationStatus.SUCCESS,
                                output.name
                            )
                        ) + state.history
                    )
                }
            }.onFailure { error ->
                _state.update { current ->
                    val progress = current.cloneProgress
                    current.copy(
                        cloneProgress = progress?.copy(
                            currentOperation = error.message ?: "Build failed.",
                            steps = progress.steps.map { step ->
                                if (step.state == StepState.ACTIVE) step.copy(state = StepState.FAILED) else step
                            }.let { steps ->
                                if (steps.none { it.state == StepState.FAILED }) {
                                    val firstWaiting = steps.indexOfFirst { it.state == StepState.WAITING }
                                    if (firstWaiting >= 0) steps.toMutableList().apply {
                                        this[firstWaiting] = this[firstWaiting].copy(state = StepState.FAILED)
                                    } else steps
                                } else steps
                            },
                            logs = (progress.logs + (error.message ?: "Build failed.")).takeLast(100),
                            failed = true
                        ),
                        operationError = error.message ?: "Parallel clone failed.",
                        history = listOf(
                            HistoryEntry(
                                ids.incrementAndGet(),
                                snapshot.appName.ifBlank { apk.appName ?: apk.fileName },
                                OperationType.PARALLEL_CLONE,
                                Instant.now(),
                                OperationStatus.FAILED,
                                apk.fileName
                            )
                        ) + current.history
                    )
                }
            }
        }
    }

    fun clearProgress() {
        _state.update { it.copy(cloneProgress = null, operationError = null) }
    }

    fun exportClone(file: File, destination: Uri) {
        _state.update { it.copy(isExporting = true, operationError = null, operationNotice = null) }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    file.inputStream().use { input ->
                        val output = getApplication<Application>().contentResolver.openOutputStream(destination, "w")
                            ?: error("Could not open the chosen destination.")
                        output.use { input.copyTo(it) }
                    }
                }
            }.onSuccess {
                _state.update { it.copy(isExporting = false, operationError = null, operationNotice = "APK exported successfully.") }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        isExporting = false,
                        operationError = error.message ?: "Could not export the rebuilt APK.",
                        operationNotice = null
                    )
                }
            }
        }
    }

    private fun normalizeIcon(uri: Uri): ByteArray {
        val resolver = getApplication<Application>().contentResolver
        val input = resolver.openInputStream(uri) ?: error("Could not open the selected image.")
        val source = input.use { stream ->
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

            override fun onCleared() {
                _state.value.verifiedUpdateApk?.delete()
                super.onCleared()
            }
            output.toByteArray()
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
        require(bounds.outWidth in 1..16_384 && bounds.outHeight in 1..16_384) {
            "The selected file is not a supported image."
        }
        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 1024) sampleSize *= 2
        val bitmap = BitmapFactory.decodeByteArray(
            source,
            0,
            source.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: error("Could not decode the selected icon image.")
        val outputBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        try {
            val scale = minOf(512f / bitmap.width, 512f / bitmap.height)
            val width = bitmap.width * scale
            val height = bitmap.height * scale
            val boundsRect = RectF(
                (512f - width) / 2f,
                (512f - height) / 2f,
                (512f + width) / 2f,
                (512f + height) / 2f
            )
            Canvas(outputBitmap).drawBitmap(
                bitmap,
                null,
                boundsRect,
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

    private fun updateBuildProgress(message: String) {
        val index = when {
            message.contains("Copying source", ignoreCase = true) -> 0
            message.contains("Validating APK", ignoreCase = true) -> 1
            message.contains("Decoding APK manifest", ignoreCase = true) -> 2
            message.contains("Updating manifest", ignoreCase = true) -> 3
            message.contains("Rebuilding APK", ignoreCase = true) -> 4
            message.contains("Signing rebuilt APK", ignoreCase = true) -> 5
            message.contains("Verifying APK signature", ignoreCase = true) -> 6
            message.contains("Signature verified", ignoreCase = true) -> 6
            else -> null
        }
        _state.update { current ->
            val progress = current.cloneProgress ?: return@update current
            val steps = progress.steps.mapIndexed { stepIndex, step ->
                when {
                    index == null -> step
                    stepIndex < index -> step.copy(state = StepState.COMPLETE)
                    stepIndex == index -> step.copy(state = StepState.ACTIVE)
                    else -> step.copy(state = StepState.WAITING)
                }
            }
            progress.copy(
                currentOperation = message,
                steps = steps,
                logs = (progress.logs + message).takeLast(100)
            ).let { current.copy(cloneProgress = it) }
        }
    }

    private fun completeBuildProgress() {
        _state.update { current ->
            val progress = current.cloneProgress ?: return@update current
            current.copy(
                cloneProgress = progress.copy(
                    currentOperation = "Build completed and verified.",
                    steps = progress.steps.map { it.copy(state = StepState.COMPLETE) },
                    logs = (progress.logs + "APK signature verification passed.").takeLast(100)
                )
            )
        }
    }

    companion object {
        fun validatePackage(value: String): String? {
            if (value.isBlank()) return "Package ID is required."
            val segments = value.split('.')
            if (segments.size < 2) return "Use at least two package segments, e.g. com.example.clone."
            val segmentPattern = Regex("^[A-Za-z][A-Za-z0-9_]*$")
            if (segments.any { !segmentPattern.matches(it) }) {
                return "Each segment must start with a letter and contain only letters, numbers, or underscores."
            }
            if (value.length > 255) return "Package ID must be 255 characters or fewer."
            return null
        }
    }
}
