package com.ash.mindfulmetrics.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ash.mindfulmetrics.data.DatabaseProvider
import com.ash.mindfulmetrics.data.model.AppUsageAnalytics
import com.ash.mindfulmetrics.data.repository.DashboardRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val db = DatabaseProvider.getDatabase(application)

    private val repository = DashboardRepository(application, db)
    private val onboardingDao = db.onboardingDao()
    private val dailyImageCountDao = db.dailyImageCountDao()

    // Use simplified TransactionSummary from AccountingService for financial data
    private val _todayFinancials = MutableStateFlow<com.ash.mindfulmetrics.data.service.TransactionSummary?>(null)
    val todayFinancials: StateFlow<com.ash.mindfulmetrics.data.service.TransactionSummary?> = _todayFinancials

    private val _weekFinancials = MutableStateFlow<com.ash.mindfulmetrics.data.service.TransactionSummary?>(null)
    val weekFinancials: StateFlow<com.ash.mindfulmetrics.data.service.TransactionSummary?> = _weekFinancials

    private val _newImageCountToday = MutableStateFlow<Int?>(null)
    val newImageCountToday: StateFlow<Int?> = _newImageCountToday

    // Use AppUsageAnalytics instead of basic AppUsageStat
    private val _appUsageAnalytics = MutableStateFlow<List<AppUsageAnalytics>>(emptyList())
    val appUsageAnalytics: StateFlow<List<AppUsageAnalytics>> = _appUsageAnalytics

    private val _trackedApps = MutableStateFlow<List<com.ash.mindfulmetrics.data.model.TrackedApp>>(emptyList())
    val trackedApps: StateFlow<List<com.ash.mindfulmetrics.data.model.TrackedApp>> = _trackedApps

    private val _smsRefreshComplete = MutableStateFlow(0L) // Timestamp of completion
    val smsRefreshComplete: StateFlow<Long> = _smsRefreshComplete

    init {
        refreshDashboardData()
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

    fun refreshFinancialData() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.manualRefreshSmsData()
                _todayFinancials.value = repository.getTodayFinancials()
                _weekFinancials.value = repository.getWeekFinancials()
                _smsRefreshComplete.value = System.currentTimeMillis()
            }
        }
    }

    fun manualRefreshAppUsage() {
        viewModelScope.launch {
            repository.manualRefreshAppUsage()
            _appUsageAnalytics.value = repository.getTodayAppUsage()
        }
    }

    private suspend fun updateDashboardValues() {
        _todayFinancials.value = repository.getTodayFinancials()
        _weekFinancials.value = repository.getWeekFinancials()
        _newImageCountToday.value = repository.getDailyImageCountToday()
        _appUsageAnalytics.value = repository.getTodayAppUsage()
        _trackedApps.value = onboardingDao.getAllTrackedApps()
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
                    val todayFinancials = repository.getTodayFinancials()
                    val todayImages = dailyImageCountDao.getDailyImageCount(
                        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                    )
                    val todayAppUsage = repository.getTodayAppUsage()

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
                    println("Today's Expenses: ${todayFinancials.totalExpenses}, Income: ${todayFinancials.totalIncome}, Net: ${todayFinancials.netAmount}")
                    println("Today's Image Count: $todayImages")
                    println("Today's App Usage Stats: ${todayAppUsage.size}")
                    todayAppUsage.forEach { stat ->
                        println("  - ${stat.packageName}: ${formatMillisecondsToHoursMinutes(stat.totalForegroundTimeMs)}")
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

    /**
     * Export rejected SMS messages to text file for debugging analysis.
     * File saved to: /storage/emulated/0/Android/data/com.ash.mindfulmetrics/files/
     */
    fun exportRejectedSms() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val exportFile = com.ash.mindfulmetrics.utils.SmsExporter.exportRejectedSmsToFile(
                        context = getApplication(),
                        rejectedSmsDao = db.rejectedSmsDao()
                    )

                    println("===== SMS EXPORT COMPLETE =====")
                    println("File saved to: ${exportFile.absolutePath}")
                    println("File size: ${exportFile.length()} bytes")
                    println("===============================")

                    // Also log to Android logcat
                    android.util.Log.i("SmsExporter", "Rejected SMS exported to: ${exportFile.absolutePath}")

                } catch (e: Exception) {
                    println("===== SMS EXPORT FAILED =====")
                    println("Error: ${e.message}")
                    e.printStackTrace()
                }
            }
        }
    }

    /**
     * Get statistics about rejected SMS messages.
     */
    fun getRejectedSmsStats() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val totalRejected = db.rejectedSmsDao().getTotalCount()
                    val noTransactionType = db.rejectedSmsDao().countByReason("NO_TRANSACTION_TYPE")
                    val promotional = db.rejectedSmsDao().countByReason("PROMOTIONAL")
                    val noAmount = db.rejectedSmsDao().countByReason("NO_AMOUNT")

                    println("===== REJECTED SMS STATISTICS =====")
                    println("Total rejected: $totalRejected")
                    println("  NO_TRANSACTION_TYPE: $noTransactionType")
                    println("  PROMOTIONAL: $promotional")
                    println("  NO_AMOUNT: $noAmount")
                    println("===================================")
                } catch (e: Exception) {
                    println("Error getting stats: ${e.message}")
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

    // Double-entry accounting methods
    suspend fun getBalanceSheet() = repository.getBalanceSheet()

    suspend fun getIncomeStatementForToday() = repository.getIncomeStatementForToday()

    suspend fun getIncomeStatementForThisWeek() = repository.getIncomeStatementForThisWeek()

    suspend fun getIncomeStatementForThisMonth() = repository.getIncomeStatementForThisMonth()

    suspend fun getAccountBalance(accountName: String) = repository.getAccountBalance(accountName)

    suspend fun getExpenseRecipientsForToday() = repository.getExpenseRecipientsForToday()

    suspend fun getExpenseRecipientsForThisWeek() = repository.getExpenseRecipientsForThisWeek()

    suspend fun getIncomeSourcesForToday() = repository.getIncomeSourcesForToday()

    suspend fun getIncomeSourcesForThisWeek() = repository.getIncomeSourcesForThisWeek()

    // Get folder image breakdown
    suspend fun getFolderImageBreakdown(date: String) = withContext(Dispatchers.IO) {
        db.folderImageCountDao().getFolderImageCountsForDate(date)
    }

    // Get spending distribution for graphs (real data)
    suspend fun getDailySpendingByHour() = repository.getDailySpendingByHour()

    suspend fun getWeeklySpendingByDay() = repository.getWeeklySpendingByDay()

    suspend fun getMonthlySpendingByDay() = repository.getMonthlySpendingByDay()

    // Get transactions for display
    suspend fun getTransactionsForPeriod(startDate: Long, endDate: Long) =
        repository.getTransactionsForPeriod(startDate, endDate)

    // Force full rescan of all SMS (recovery mechanism)
    fun forceFullRescan() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // Reset timestamp to 0 to scan ALL SMS
                getApplication<Application>().getSharedPreferences("sms_parser", android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putLong("last_sms_processed", 0L)
                    .apply()

                android.util.Log.d("DashboardVM", "Force rescan triggered - timestamp reset to 0")

                // Clear old rejected SMS to get fresh stats
                db.rejectedSmsDao().deleteAll()

                // Trigger full scan
                repository.refreshAllData()

                // Refresh dashboard data after scan completes
                refreshDashboardData()
            }
        }
    }

}
