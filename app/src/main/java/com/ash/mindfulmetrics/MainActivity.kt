package com.ash.mindfulmetrics

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.ash.mindfulmetrics.data.AppDatabase
import com.ash.mindfulmetrics.ui.EnhancedDashboardScreen
import com.ash.mindfulmetrics.ui.SettingsScreen
import com.ash.mindfulmetrics.ui.SpendingAnalysisScreen
import com.ash.mindfulmetrics.ui.AppUsageAnalysisScreen
import com.ash.mindfulmetrics.ui.MediaAnalysisScreen
import com.ash.mindfulmetrics.ui.onboarding.AppSelectionScreen
import com.ash.mindfulmetrics.ui.onboarding.FolderSelectionScreen
import com.ash.mindfulmetrics.ui.onboarding.SmsTemplateScreen
import com.ash.mindfulmetrics.ui.theme.MindfulMetricsTheme
import com.ash.mindfulmetrics.viewmodel.DashboardViewModel
import com.ash.mindfulmetrics.viewmodel.OnboardingViewModel
import com.ash.mindfulmetrics.viewmodel.SettingsViewModel
import com.ash.mindfulmetrics.workers.DataSyncWorker
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        // Trigger data refresh when permissions are granted
        val anyPermissionGranted = permissions.values.any { it }
        if (anyPermissionGranted) {
            // Data will be refreshed via ViewModels when screens are opened
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestPermissions()
        scheduleBackgroundDataSync()
        setContent {
            MindfulMetricsTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MindfulMetricsApp()
                }
            }
        }
    }

    private fun requestPermissions() {
        val permissionsToRequest = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.READ_SMS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.READ_MEDIA_IMAGES)
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            requestPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    private fun scheduleBackgroundDataSync() {
        val syncWorkRequest = PeriodicWorkRequestBuilder<DataSyncWorker>(
            4, TimeUnit.HOURS
        ).build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "DataSyncWork",
            ExistingPeriodicWorkPolicy.KEEP,
            syncWorkRequest
        )
    }
}

@Composable
fun MindfulMetricsApp() {
    val navController = rememberNavController()
    val context = LocalContext.current

    // Check onboarding status
    var isOnboardingComplete by remember { mutableStateOf<Boolean?>(null) }
    val onboardingViewModel: OnboardingViewModel = viewModel()

    LaunchedEffect(Unit) {
        isOnboardingComplete = onboardingViewModel.isOnboardingComplete()
    }

    if (isOnboardingComplete == null) {
        // Loading screen while checking onboarding status
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    NavHost(
        navController = navController,
        startDestination = if (isOnboardingComplete == true) "dashboard" else "sms_template"
    ) {
        // Onboarding flow
        composable("sms_template") {
            SmsTemplateScreen(
                onNext = { navController.navigate("app_selection") },
                onboardingViewModel = onboardingViewModel
            )
        }
        composable("app_selection") {
            AppSelectionScreen(
                onNext = { navController.navigate("folder_selection") },
                onboardingViewModel = onboardingViewModel
            )
        }
        composable("folder_selection") {
            FolderSelectionScreen(
                onNext = {
                    onboardingViewModel.completeOnboarding()
                    navController.navigate("dashboard") {
                        popUpTo("sms_template") { inclusive = true }
                    }
                },
                onboardingViewModel = onboardingViewModel
            )
        }

        // Main app
        composable("dashboard") {
            val dashboardViewModel: DashboardViewModel = viewModel()
            EnhancedDashboardScreen(
                onSettingsClick = { navController.navigate("settings") },
                onSpendingAnalysisClick = { navController.navigate("spending_analysis") },
                onAppUsageAnalysisClick = { navController.navigate("app_usage_analysis") },
                onMediaAnalysisClick = { navController.navigate("media_analysis") },
                dashboardViewModel = dashboardViewModel
            )
        }
        composable("settings") {
            val settingsViewModel: SettingsViewModel = viewModel()
            SettingsScreen(
                onBackClick = { navController.popBackStack() },
                onNavigateToSmsSettings = { navController.navigate("settings_sms") },
                onNavigateToAppSettings = { navController.navigate("settings_apps") },
                onNavigateToFolderSettings = { navController.navigate("settings_folders") },
                settingsViewModel = settingsViewModel
            )
        }

        // Settings sub-screens reusing onboarding flows
        composable("settings_sms") {
            val onboardingViewModel: OnboardingViewModel = viewModel()
            SmsTemplateScreen(
                onNext = { navController.popBackStack() },
                onboardingViewModel = onboardingViewModel
            )
        }
        composable("settings_apps") {
            val onboardingViewModel: OnboardingViewModel = viewModel()
            AppSelectionScreen(
                onNext = { navController.popBackStack() },
                onboardingViewModel = onboardingViewModel
            )
        }
        composable("settings_folders") {
            val onboardingViewModel: OnboardingViewModel = viewModel()
            FolderSelectionScreen(
                onNext = { navController.popBackStack() },
                onboardingViewModel = onboardingViewModel
            )
        }
        composable("spending_analysis") {
            val dashboardViewModel: DashboardViewModel = viewModel()
            SpendingAnalysisScreen(
                onBackClick = { navController.popBackStack() },
                dashboardViewModel = dashboardViewModel
            )
        }
        composable("app_usage_analysis") {
            val dashboardViewModel: DashboardViewModel = viewModel()
            AppUsageAnalysisScreen(
                onBackClick = { navController.popBackStack() },
                dashboardViewModel = dashboardViewModel
            )
        }
        composable("media_analysis") {
            val dashboardViewModel: DashboardViewModel = viewModel()
            MediaAnalysisScreen(
                onBackClick = { navController.popBackStack() },
                dashboardViewModel = dashboardViewModel
            )
        }
    }
}

