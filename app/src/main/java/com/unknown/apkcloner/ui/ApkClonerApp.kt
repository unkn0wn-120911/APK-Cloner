package com.unknown.apkcloner.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.unknown.apkcloner.ui.components.AppTopBar
import com.unknown.apkcloner.ui.components.BottomNavigationBar
import com.unknown.apkcloner.ui.screens.BuildProgressScreen
import com.unknown.apkcloner.ui.screens.ExactDuplicateScreen
import com.unknown.apkcloner.ui.screens.HistoryScreen
import com.unknown.apkcloner.ui.screens.HomeScreen
import com.unknown.apkcloner.ui.screens.ParallelCloneScreen
import com.unknown.apkcloner.ui.screens.ResultScreen
import com.unknown.apkcloner.ui.screens.SettingsScreen
import com.unknown.apkcloner.ui.theme.ApkClonerTheme

private object Routes {
    const val HOME = "home"
    const val EXACT = "exact"
    const val CLONE = "clone"
    const val PROGRESS = "progress"
    const val RESULT = "result"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkClonerApp(
    viewModel: MainViewModel,
    onShare: (java.io.File?, Uri?) -> Unit,
    onInstall: (java.io.File?, Uri?) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: Routes.HOME
    val isRootRoute = route in setOf(Routes.HOME, Routes.HISTORY, Routes.SETTINGS)

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                viewModel.selectApk(uri)
            } catch (error: SecurityException) {
                viewModel.showError(
                    error.message ?: "APK access was denied. Select the file again to grant access."
                )
            }
        }
    }
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.selectIcon(uri)
    }
    val copyDestination = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        if (uri != null) viewModel.copyExact(uri)
    }
    val cloneDestination = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        val output = state.operationResult?.output
        if (uri != null && output != null) viewModel.exportClone(output, uri)
    }

    LaunchedEffect(state.operationResult) {
        if (state.operationResult != null && route != Routes.RESULT) {
            navController.navigate(Routes.RESULT) {
                if (route == Routes.PROGRESS) {
                    popUpTo(Routes.PROGRESS) { inclusive = true }
                }
                launchSingleTop = true
            }
        }
    }
    LaunchedEffect(state.cloneProgress?.failed) {
        if (state.cloneProgress?.failed == true && route != Routes.PROGRESS) {
            navController.navigate(Routes.PROGRESS) { launchSingleTop = true }
        }
    }
    BackHandler(route == Routes.PROGRESS && state.cloneProgress?.failed != true) {
        navController.navigate(Routes.CLONE) {
            popUpTo(Routes.PROGRESS) { inclusive = true }
            launchSingleTop = true
        }
    }

    ApkClonerTheme(state.theme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                if (!isRootRoute) {
                    val title = when (route) {
                        Routes.EXACT -> "Exact duplicate"
                        Routes.CLONE -> "Parallel clone"
                        Routes.PROGRESS -> "Build progress"
                        Routes.RESULT -> "Result"
                        else -> ""
                    }
                    AppTopBar(title, onBack = {
                        if (route == Routes.PROGRESS && state.cloneProgress?.failed != true) {
                            navController.navigate(Routes.CLONE) {
                                popUpTo(Routes.PROGRESS) { inclusive = true }
                            }
                        } else {
                            if (route == Routes.PROGRESS) viewModel.clearProgress()
                            navController.popBackStack()
                        }
                    })
                }
            },
            bottomBar = {
                if (isRootRoute) {
                    BottomNavigationBar(route) { destination ->
                        navController.navigate(destination) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            }
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.padding(padding)
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        state,
                        onExact = { navController.navigate(Routes.EXACT) },
                        onClone = { navController.navigate(Routes.CLONE) },
                        onHistory = { navController.navigate(Routes.HISTORY) },
                        onSettings = { navController.navigate(Routes.SETTINGS) }
                    )
                }
                composable(Routes.EXACT) {
                    ExactDuplicateScreen(
                        state,
                        onSelectApk = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
                        onCopy = {
                            val name = state.selectedApk?.fileName?.substringBeforeLast('.') ?: "apk"
                            if (state.selectedApk == null) {
                                viewModel.showError("Select an APK first.")
                            } else {
                                copyDestination.launch("Copy_$name.apk")
                            }
                        }
                    )
                }
                composable(Routes.CLONE) {
                    ParallelCloneScreen(
                        state,
                        onSelectApk = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
                        onSelectIcon = { iconPicker.launch(arrayOf("image/*")) },
                        onAppName = viewModel::setAppName,
                        onPackageId = viewModel::setPackageId,
                        onBuild = {
                            navController.navigate(Routes.PROGRESS)
                            viewModel.buildClone()
                        }
                    )
                }
                composable(Routes.PROGRESS) {
                    BuildProgressScreen(state) {
                        viewModel.clearProgress()
                        navController.navigate(Routes.CLONE) {
                            popUpTo(Routes.PROGRESS) { inclusive = true }
                        }
                    }
                }
                composable(Routes.RESULT) {
                    state.operationResult?.let { result ->
                        ResultScreen(
                            result = result,
                            outputAvailable = result.output?.isFile == true || result.outputUri != null,
                            isSaving = state.isExporting,
                            error = state.operationError,
                            notice = state.operationNotice,
                            onSave = {
                                result.output?.let { cloneDestination.launch(result.outputFileName) }
                            },
                            onShare = { onShare(result.output, result.outputUri) },
                            onInstall = { onInstall(result.output, result.outputUri) },
                            onHome = {
                                navController.navigate(Routes.HOME) {
                                    popUpTo(Routes.HOME) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                }
                composable(Routes.HISTORY) { HistoryScreen(state.history) }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        state = state,
                        onTheme = viewModel::setTheme,
                        onCheckForUpdate = viewModel::checkForUpdate,
                        onDownloadUpdate = viewModel::downloadUpdate,
                        onInstallUpdate = {
                            state.verifiedUpdateApk?.let { onInstall(it, null) }
                        }
                    )
                }
            }
        }
    }
}
