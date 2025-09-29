package com.ash.mindfulmetrics.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.ash.mindfulmetrics.data.AppDatabase
import com.ash.mindfulmetrics.data.model.AppUsageStat
import com.ash.mindfulmetrics.data.model.UserGoal
import com.ash.mindfulmetrics.data.model.GoalType
import com.ash.mindfulmetrics.data.repository.DashboardRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val db = Room.databaseBuilder(
        application,
        AppDatabase::class.java,
        "mindful-metrics-db"
    ).fallbackToDestructiveMigration().build()

    private val repository = DashboardRepository(application, db)
    private val userGoalDao = db.userGoalDao()
    private val onboardingDao = db.onboardingDao()
    private val smsTransactionDao = db.smsTransactionDao()
    private val dailyImageCountDao = db.dailyImageCountDao()
    private val appUsageStatDao = db.appUsageStatDao()

    private val _totalSpentToday = MutableStateFlow<Double?>(null)
    val totalSpentToday: StateFlow<Double?> = _totalSpentToday

    private val _totalSpentThisWeek = MutableStateFlow<Double?>(null)
    val totalSpentThisWeek: StateFlow<Double?> = _totalSpentThisWeek

    private val _newImageCountToday = MutableStateFlow<Int?>(null)
    val newImageCountToday: StateFlow<Int?> = _newImageCountToday

    private val _appUsageStatsToday = MutableStateFlow<List<AppUsageStat>>(emptyList())
    val appUsageStatsToday: StateFlow<List<AppUsageStat>> = _appUsageStatsToday

    private val _weeklySpendingGoal = MutableStateFlow<UserGoal?>(null)
    val weeklySpendingGoal: StateFlow<UserGoal?> = _weeklySpendingGoal

    private val _dailySpendingGoal = MutableStateFlow<UserGoal?>(null)
    val dailySpendingGoal: StateFlow<UserGoal?> = _dailySpendingGoal

    init {
        initializeDefaults()
        loadGoals()
        refreshDashboardData()
    }

    private fun initializeDefaults() {
        viewModelScope.launch {
            // Only initialize default goals, NOT SMS patterns or photo folders
            // Those are now handled by onboarding
            initializeDefaultGoals()
        }
    }

    private suspend fun initializeDefaultGoals() {
        // Initialize default goals if none exist
        val weeklyGoal = userGoalDao.getActiveGoalByType(GoalType.WEEKLY_SPENDING)
        if (weeklyGoal == null) {
            userGoalDao.insertGoal(
                UserGoal(
                    goalType = GoalType.WEEKLY_SPENDING,
                    targetValue = 5000.0, // Default weekly spending goal
                    timeFrame = com.ash.mindfulmetrics.data.model.TimeFrame.WEEKLY
                )
            )
        }

        val dailyGoal = userGoalDao.getActiveGoalByType(GoalType.DAILY_SPENDING)
        if (dailyGoal == null) {
            userGoalDao.insertGoal(
                UserGoal(
                    goalType = GoalType.DAILY_SPENDING,
                    targetValue = 700.0, // Default daily spending goal
                    timeFrame = com.ash.mindfulmetrics.data.model.TimeFrame.DAILY
                )
            )
        }
    }

    private fun loadGoals() {
        viewModelScope.launch {
            _weeklySpendingGoal.value = userGoalDao.getActiveGoalByType(GoalType.WEEKLY_SPENDING)
            _dailySpendingGoal.value = userGoalDao.getActiveGoalByType(GoalType.DAILY_SPENDING)
        }
    }

    fun refreshDashboardData() {
        viewModelScope.launch {
            repository.refreshAllData()
            updateDashboardValues()
        }
    }

    fun manualCheckForNewImages() {
        viewModelScope.launch {
            repository.manualCheckForNewImages()
            _newImageCountToday.value = repository.getDailyImageCountToday()
        }
    }

    fun manualRefreshSmsData() {
        viewModelScope.launch {
            repository.manualRefreshSmsData()
            _totalSpentToday.value = repository.getTotalSpentToday()
            _totalSpentThisWeek.value = repository.getTotalSpentThisWeek()
        }
    }

    fun manualRefreshAppUsage() {
        viewModelScope.launch {
            repository.manualRefreshAppUsage()
            _appUsageStatsToday.value = repository.getAppUsageStatsForToday()
        }
    }

    private suspend fun updateDashboardValues() {
        _totalSpentToday.value = repository.getTotalSpentToday()
        _totalSpentThisWeek.value = repository.getTotalSpentThisWeek()
        _newImageCountToday.value = repository.getDailyImageCountToday()
        _appUsageStatsToday.value = repository.getAppUsageStatsForToday()
    }

    fun formatMillisecondsToHoursMinutes(milliseconds: Long): String {
        val hours = java.util.concurrent.TimeUnit.MILLISECONDS.toHours(milliseconds)
        val minutes = java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(milliseconds) % 60
        return "${hours}h ${minutes}m"
    }

    fun debugCurrentState() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val templates = onboardingDao.getAllSmsTemplates()
                    val apps = onboardingDao.getAllTrackedApps()
                    val folders = onboardingDao.getAllTrackedFolders()
                    val todayTransactions = smsTransactionDao.getTotalSpentToday()
                    val todayImages = dailyImageCountDao.getDailyImageCount(
                        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                    )
                    val todayAppUsage = appUsageStatDao.getAppUsageStatsForToday(
                        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                    )

                    println("=== DASHBOARD DEBUG STATE ===")
                    println("SMS Templates: ${templates.size}")
                    templates.forEach { template ->
                        println("  - Template from ${template.sender}: ${template.amountPattern}")
                    }
                    println("Tracked Apps: ${apps.size}")
                    apps.forEach { app ->
                        println("  - ${app.appName} (${app.packageName}) - Selected: ${app.isSelected}")
                    }
                    println("Tracked Folders: ${folders.size}")
                    folders.forEach { folder ->
                        println("  - ${folder.displayName} (${folder.folderPath}) - Selected: ${folder.isSelected}")
                    }
                    println("Today's Spending Total: $todayTransactions")
                    println("Today's Image Count: $todayImages")
                    println("Today's App Usage Stats: ${todayAppUsage.size}")
                    todayAppUsage.forEach { stat ->
                        println("  - ${stat.appPackageName}: ${formatMillisecondsToHoursMinutes(stat.totalForegroundTimeMs)}")
                    }
                    println("=== END DEBUG STATE ===")
                } catch (e: Exception) {
                    println("=== DEBUG ERROR ===")
                    println("Error getting debug state: ${e.message}")
                    e.printStackTrace()
                }
            }
        }
    }

    fun clearBadTransactionData() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    // Clear all SMS transactions to start fresh with correct patterns
                    db.clearAllTables()
                    println("=== CLEARED ALL BAD DATA ===")
                    println("Database cleared - restart onboarding to reconfigure with UGX patterns")
                } catch (e: Exception) {
                    println("=== CLEAR ERROR ===")
                    println("Error clearing data: ${e.message}")
                    e.printStackTrace()
                }
            }
        }
    }

    // Enhanced app usage analytics methods
    suspend fun getDetailedAppUsage(date: String) = repository.getDetailedAppUsage(date)

    suspend fun getCategoryBreakdown(date: String) = repository.getCategoryBreakdown(date)

    suspend fun getProductivityInsights(date: String) = repository.getProductivityInsights(date)

    suspend fun getWeeklyUsageTrends() = repository.getWeeklyUsageTrends()

    suspend fun updateAppCategory(packageName: String, category: com.ash.mindfulmetrics.data.model.AppCategoryType) =
        repository.updateAppCategory(packageName, category)

    suspend fun updateAppTracking(packageName: String, isTracked: Boolean) =
        repository.updateAppTracking(packageName, isTracked)

    suspend fun setCustomAppName(packageName: String, customName: String?) =
        repository.setCustomAppName(packageName, customName)

}
