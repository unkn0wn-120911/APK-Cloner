package com.unknown.apkcloner.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.unknown.apkcloner.model.ApkInfo
import com.unknown.apkcloner.BuildConfig
import com.unknown.apkcloner.model.HistoryEntry
import com.unknown.apkcloner.model.OperationResult
import com.unknown.apkcloner.model.StepState
import com.unknown.apkcloner.ui.components.BuildProgressCard
import com.unknown.apkcloner.ui.components.CustomTextField
import com.unknown.apkcloner.ui.components.EmptyState
import com.unknown.apkcloner.ui.components.ErrorState
import com.unknown.apkcloner.ui.components.ExpandableLogs
import com.unknown.apkcloner.ui.components.InfoCard
import com.unknown.apkcloner.ui.components.LoadingState
import com.unknown.apkcloner.ui.components.MetadataRow
import com.unknown.apkcloner.ui.components.OperationCard
import com.unknown.apkcloner.ui.components.PrimaryButton
import com.unknown.apkcloner.ui.components.RecentActivityItem
import com.unknown.apkcloner.ui.components.SectionTitle
import com.unknown.apkcloner.ui.components.SelectedApkCard
import com.unknown.apkcloner.ui.components.SecondaryButton
import com.unknown.apkcloner.ui.components.StatusBadge
import com.unknown.apkcloner.ui.components.formatBytes
import com.unknown.apkcloner.ui.components.formatHistoryDate
import com.unknown.apkcloner.ui.MainUiState

@Composable
fun HomeScreen(
    state: MainUiState,
    onExact: () -> Unit,
    onClone: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)) {
                Icon(Icons.Default.Android, "APK Cloner logo", Modifier.padding(12.dp).size(27.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("APK Cloner", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("On-device APK utility", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.IconButton(onClick = onSettings) {
                Icon(Icons.Default.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(Modifier.padding(top = 28.dp, bottom = 16.dp)) {
            Text("Welcome back", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Choose a safe, transparent way to work with an APK you own.",
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OperationCard(
            Icons.Default.ContentCopy,
            "Exact Duplicate",
            "Create an identical copy of an APK. Its contents and original signature stay unchanged.",
            "Start copying",
            Modifier.padding(bottom = 14.dp),
            onExact
        )
        OperationCard(
            Icons.Default.Apps,
            "Parallel Clone",
            "Rebuild an APK with a custom app name and package ID, then sign the result.",
            "Start cloning",
            onClick = onClone
        )
        SectionTitle("Recent activity", trailing = {
            androidx.compose.material3.TextButton(onClick = onHistory) { Text("See all") }
        })
        val latest = state.history.firstOrNull()
        if (latest == null) {
            EmptyState("Nothing processed yet", "Your recent operations will appear here.")
        } else {
            RecentActivityItem(latest)
            Card(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Last processed APK", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(latest.appName, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${latest.operation.label} · ${latest.outputFileName}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StatusBadge(latest.status.label, latest.status.name == "SUCCESS")
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun ExactDuplicateScreen(
    state: MainUiState,
    onSelectApk: () -> Unit,
    onCopy: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text("Byte-for-byte copy", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        InfoCard("Original stays untouched", "This operation streams the selected APK into a new destination. It does not decode, rebuild, re-sign, or alter the APK.")
        Spacer(Modifier.height(16.dp))
        SecondaryButton("Select APK", onSelectApk, Modifier.fillMaxWidth(), enabled = !state.isCopying && !state.isInspecting)
        when {
            state.isInspecting -> LoadingState("Reading APK details…")
            state.selectedApk != null -> {
                SectionTitle("Selected APK")
                SelectedApkCard(state.selectedApk)
            }
        }
        if (state.operationError != null) {
            Spacer(Modifier.height(12.dp))
            ErrorState(state.operationError)
        }
        if (state.isCopying) {
            SectionTitle("Copy progress")
            val fraction = if (state.copyTotalBytes > 0) {
                (state.copyBytes.toFloat() / state.copyTotalBytes).coerceIn(0f, 1f)
            } else null
            if (fraction == null) {
                androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                "${formatBytes(state.copyBytes)} of ${formatBytes(state.copyTotalBytes)}",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        PrimaryButton(
            "Copy APK",
            onCopy,
            Modifier.fillMaxWidth().padding(top = 18.dp),
            enabled = state.selectedApk != null && !state.isCopying && !state.isInspecting,
            loading = state.isCopying
        )
        Text(
            "You choose where the copy is saved using Android's file picker.",
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ParallelCloneScreen(
    state: MainUiState,
    onSelectApk: () -> Unit,
    onSelectIcon: () -> Unit,
    onAppName: (String) -> Unit,
    onPackageId: (String) -> Unit,
    onBuild: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text("Customize an authorized APK", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionTitle("Original APK")
        SecondaryButton(
            if (state.selectedApk == null) "Select source APK" else "Choose a different APK",
            onSelectApk,
            Modifier.fillMaxWidth(),
            enabled = !state.isInspecting && state.cloneProgress == null
        )
        if (state.isInspecting) LoadingState("Reading APK details…")
        state.selectedApk?.let { apk ->
            Spacer(Modifier.height(12.dp))
            SelectedApkCard(apk)
        }
        state.operationError?.let {
            Spacer(Modifier.height(10.dp))
            ErrorState(it)
        }
        state.operationNotice?.let {
            Spacer(Modifier.height(10.dp))
            InfoCard("Export complete", it, Icons.Default.CheckCircle)
        }
        SectionTitle("Customization")
        CustomTextField(
            state.appName,
            onAppName,
            "New application name",
            supportingText = state.appNameError ?: "Up to 50 characters",
            isError = state.appNameError != null
        )
        Spacer(Modifier.height(10.dp))
        CustomTextField(
            state.packageId,
            onPackageId,
            "New package ID",
            supportingText = state.packageIdError ?: "Unique reverse-domain identifier",
            isError = state.packageIdError != null
        )
        SectionTitle("Identity preview")
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                val icon = state.iconPng
                if (icon != null) {
                    val bitmap = remember(icon) { BitmapFactory.decodeByteArray(icon, 0, icon.size) }
                    if (bitmap != null) Image(bitmap.asImageBitmap(), "Selected replacement icon", Modifier.size(52.dp))
                } else {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Icon(Icons.Default.Android, null, Modifier.padding(14.dp).size(24.dp), tint = MaterialTheme.colorScheme.secondary)
                    }
                }
                Column {
                    Text(state.appName.ifBlank { "Your app name" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(state.packageId.ifBlank { "com.example.clone" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        SecondaryButton(
            if (state.iconPng == null) "Choose optional icon" else "Change icon",
            onSelectIcon,
            Modifier.fillMaxWidth().padding(top = 10.dp),
            enabled = state.cloneProgress == null
        )
        SectionTitle("Build configuration")
        InfoCard(
            "On-device rebuild and signing",
            "The selected source is copied to private temporary storage, its manifest/resources are rewritten, and a new APK is rebuilt and signed with an APK Cloner key stored in Android Keystore. Any shared-user ID is removed so the differently signed clone can install separately; its data will not be shared with the original. The source certificate is not preserved.",
            Icons.Default.Lock
        )
        InfoCard(
            "Compatibility is not guaranteed",
            "Only standalone APKs are accepted. Split APKs, bundles, some resource layouts, and apps that depend on hard-coded package IDs may not work after rebuilding.",
            Icons.Default.FolderOpen,
            Modifier.padding(top = 10.dp)
        )
        PrimaryButton(
            "Build parallel clone",
            onBuild,
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 18.dp),
            enabled = state.selectedApk != null && state.appNameError == null &&
                state.packageIdError == null && state.cloneProgress == null && !state.isInspecting
        )
    }
}

@Composable
fun BuildProgressScreen(
    state: MainUiState,
    onReturn: () -> Unit
) {
    val progress = state.cloneProgress
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text("Processing stays on this device. The original APK is not modified.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        if (progress != null) {
            BuildProgressCard(progress.steps, progress.currentOperation)
            SectionTitle("Build log")
            ExpandableLogs(progress.logs)
            if (progress.failed) {
                Spacer(Modifier.height(12.dp))
                ErrorState(state.operationError ?: "The build failed.")
                PrimaryButton("Back to customization", onReturn, Modifier.fillMaxWidth().padding(top = 16.dp))
            } else {
                Text(
                    "This build cannot be cancelled safely once resource rewriting has started.",
                    Modifier.padding(vertical = 14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            EmptyState("No build is running", "Return to the customization screen to start a build.")
            SecondaryButton("Back", onReturn, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ResultScreen(
    result: OperationResult,
    outputAvailable: Boolean,
    isSaving: Boolean,
    error: String?,
    notice: String?,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onInstall: () -> Unit,
    onHome: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)) {
            Icon(Icons.Default.CheckCircle, "Success", Modifier.padding(18.dp).size(38.dp), tint = androidx.compose.ui.graphics.Color(0xFF22C987))
        }
        Text("Operation complete", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            if (result.operation.name == "EXACT_COPY") "The output is an exact copy of the selected APK."
            else "The rebuilt APK was signed and signature-verified.",
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SectionTitle("Output details")
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MetadataRow("File", result.outputFileName)
                MetadataRow("Application", result.appName)
                MetadataRow("Package ID", result.packageId ?: "Unchanged")
                MetadataRow("File size", formatBytes(result.fileSizeBytes))
                MetadataRow("Signing", result.signingStatus)
            }
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            ErrorState(it)
        }
        notice?.let {
            Spacer(Modifier.height(12.dp))
            InfoCard("Saved", it, Icons.Default.CheckCircle)
        }
        SectionTitle("Actions")
        if (result.operation.name == "PARALLEL_CLONE") {
            PrimaryButton("Save APK", onSave, Modifier.fillMaxWidth(), enabled = outputAvailable, loading = isSaving)
            SecondaryButton("Share APK", onShare, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = outputAvailable && !isSaving)
            SecondaryButton("Install APK", onInstall, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = outputAvailable && !isSaving)
        } else {
            SecondaryButton("Share exact copy", onShare, Modifier.fillMaxWidth(), enabled = outputAvailable)
            SecondaryButton("Install exact copy", onInstall, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = outputAvailable)
        }
        SecondaryButton("Return home", onHome, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp))
    }
}

@Composable
fun HistoryScreen(history: List<HistoryEntry>) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text("Recent operations from this session", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("History is kept in memory only and clears when APK Cloner closes.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (history.isEmpty()) {
            EmptyState("No activity yet", "Your completed APK operations will be listed here.", icon = Icons.Default.History)
        } else {
            history.forEach { item ->
                Card(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        RecentActivityItem(item)
                        Text(item.outputFileName, Modifier.padding(start = 40.dp, bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    state: MainUiState,
    onTheme: (String) -> Unit,
    onCheckForUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        SectionTitle("App updates")
        InfoCard(
            "Verified release updates",
            "Checks the configured update service, then verifies the downloaded APK checksum, package ID, version, and signing certificate before opening Android's installer."
        )
        state.availableUpdate?.let { update ->
            MetadataRow("Available version", update.versionName)
            if (update.releaseNotes.isNotBlank()) {
                Text(
                    update.releaseNotes,
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        state.updateMessage?.let {
            Text(it, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium)
        }
        state.updateError?.let { ErrorState(it, Modifier.padding(top = 10.dp)) }
        if (state.verifiedUpdateApk != null) {
            PrimaryButton(
                "Install verified update",
                onInstallUpdate,
                Modifier.fillMaxWidth().padding(top = 12.dp)
            )
        } else if (state.availableUpdate != null) {
            PrimaryButton(
                "Download update",
                onDownloadUpdate,
                Modifier.fillMaxWidth().padding(top = 12.dp),
                enabled = !state.isDownloadingUpdate,
                loading = state.isDownloadingUpdate
            )
        }
        SecondaryButton(
            "Check for updates",
            onCheckForUpdate,
            Modifier.fillMaxWidth().padding(top = 10.dp),
            enabled = !state.isCheckingUpdate && !state.isDownloadingUpdate
        )
        if (state.isCheckingUpdate) {
            LoadingState("Checking for updates…")
        }
        SectionTitle("Appearance")
        Text("Theme preference", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (key, label) ->
                if (state.theme == key) {
                    androidx.compose.material3.Button(onClick = { onTheme(key) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) { Text(label) }
                } else {
                    androidx.compose.material3.OutlinedButton(onClick = { onTheme(key) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) { Text(label) }
                }
            }
        }
        SectionTitle("Storage")
        InfoCard("Default output location", "No default folder is stored. Each save or exact-copy operation uses Android's system file picker.")
        SectionTitle("Build information")
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                MetadataRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                MetadataRow("Minimum Android", "Android 8.0 (API 26)")
                MetadataRow("Clone engine", "On-device ARSCLib + apksig")
            }
        }
        SectionTitle("Privacy")
        InfoCard("Files stay on your device", "APK contents are processed locally. The app does not upload APKs or signing credentials. The signing key is stored in Android Keystore and is not included in exported APK source files.")
        SectionTitle("About")
        InfoCard("APK Cloner", "A utility for making byte-for-byte copies and best-effort parallel clones of APKs you own or are authorized to modify.")
        Spacer(Modifier.height(20.dp))
    }
}
