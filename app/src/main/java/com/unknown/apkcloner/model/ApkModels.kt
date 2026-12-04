package com.unknown.apkcloner.model

import android.net.Uri
import java.io.File
import java.time.Instant

data class ApkInfo(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val appName: String?,
    val packageId: String?
)

enum class OperationType(val label: String) {
    EXACT_COPY("Exact duplicate"),
    PARALLEL_CLONE("Parallel clone")
}

enum class OperationStatus(val label: String) {
    SUCCESS("Completed"),
    FAILED("Failed")
}

data class HistoryEntry(
    val id: Long,
    val appName: String,
    val operation: OperationType,
    val date: Instant,
    val status: OperationStatus,
    val outputFileName: String
)

data class OperationResult(
    val output: File?,
    val outputUri: Uri?,
    val outputFileName: String,
    val fileSizeBytes: Long,
    val appName: String,
    val packageId: String?,
    val operation: OperationType,
    val signingStatus: String
)

data class BuildStep(
    val title: String,
    val detail: String,
    val state: StepState
)

enum class StepState { WAITING, ACTIVE, COMPLETE, FAILED }

data class CloneProgress(
    val currentOperation: String = "Preparing on-device build…",
    val steps: List<BuildStep> = onDeviceBuildSteps(),
    val logs: List<String> = emptyList(),
    val failed: Boolean = false
)

fun onDeviceBuildSteps(): List<BuildStep> = listOf(
    BuildStep("Copy source APK", "Use a private working copy; leave the selected original unchanged.", StepState.WAITING),
    BuildStep("Validate APK", "Check archive integrity and processing limits.", StepState.WAITING),
    BuildStep("Decode APK", "Read the Android manifest and resource table.", StepState.WAITING),
    BuildStep("Update manifest", "Apply the new app identity and optional icon.", StepState.WAITING),
    BuildStep("Rebuild APK", "Write a new APK without changing the source.", StepState.WAITING),
    BuildStep("Sign APK", "Use the device-local APK Cloner key.", StepState.WAITING),
    BuildStep("Verify signature", "Verify the generated APK before export.", StepState.WAITING)
)
