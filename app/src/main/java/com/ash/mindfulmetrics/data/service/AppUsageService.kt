package com.ash.mindfulmetrics.data.service

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.ash.mindfulmetrics.data.AppCategoryDao
import com.ash.mindfulmetrics.data.AppUsageAnalyticsDao
import com.ash.mindfulmetrics.data.CategoryUsageSummary
import com.ash.mindfulmetrics.data.model.AppCategory
import com.ash.mindfulmetrics.data.model.AppUsageAnalytics
import com.ash.mindfulmetrics.data.model.AppCategoryMapper
import com.ash.mindfulmetrics.data.model.AppCategoryType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class AppUsageService(
    private val context: Context,
    private val appCategoryDao: AppCategoryDao,
    private val appUsageAnalyticsDao: AppUsageAnalyticsDao,
    private val onboardingDao: com.ash.mindfulmetrics.data.OnboardingDao
) {

    suspend fun initializeAppCategories() {
        withContext(Dispatchers.IO) {
            val packageManager = context.packageManager
            val installedApps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)

            val appCategories = mutableListOf<AppCategory>()

            for (appInfo in installedApps) {
                // Skip system apps unless they're commonly used
                if (appInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 &&
                    !isCommonSystemApp(appInfo.packageName)) {
                    continue
                }

                val (appName, category) = AppCategoryMapper.getAppInfo(appInfo.packageName)
                val displayName = try {
                    packageManager.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    appName
                }

                val isProductiveApp = AppCategoryMapper.isProductiveApp(category)

                appCategories.add(
                    AppCategory(
                        packageName = appInfo.packageName,
                        appName = displayName,
                        category = category,
                        isProductive = isProductiveApp,
                        isTracked = category != AppCategoryType.UNCATEGORIZED // Only track categorized apps by default
                    )
                )
            }

            appCategoryDao.insertAppCategories(appCategories)
        }
    }

    suspend fun collectAndSaveUsageAnalytics() {
        withContext(Dispatchers.IO) {
            val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

            // Get start of day timestamp
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = System.currentTimeMillis()
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            val startTime = calendar.timeInMillis
            val endTime = System.currentTimeMillis()

            // Get usage stats for today
            val usageStatsList = usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, startTime, endTime
            )

            // Get tracked apps from onboarding configuration
            val selectedApps = onboardingDao.getAllTrackedApps().filter { it.isSelected }
            val selectedPackages = selectedApps.map { it.packageName }.toSet()

            val analyticsToInsert = mutableListOf<AppUsageAnalytics>()

            for (usageStat in usageStatsList) {
                // Skip if not in user's selected apps
                if (usageStat.packageName !in selectedPackages) continue

                // Get category info for this app
                val appCategory = appCategoryDao.getAppCategory(usageStat.packageName) ?: continue

                if (usageStat.totalTimeInForeground > 0) {
                    analyticsToInsert.add(
                        AppUsageAnalytics(
                            packageName = usageStat.packageName,
                            date = todayDate,
                            totalForegroundTimeMs = usageStat.totalTimeInForeground,
                            launchCount = usageStat.lastTimeUsed.let { if (it > 0) 1 else 0 }, // Simplified launch count
                            category = appCategory.category,
                            isProductiveTime = appCategory.isProductive
                        )
                    )
                }
            }

            appUsageAnalyticsDao.insertAppUsageAnalyticsList(analyticsToInsert)
        }
    }

    suspend fun getDetailedUsageAnalytics(date: String): List<EnhancedAppUsage> {
        return withContext(Dispatchers.IO) {
            val analytics = appUsageAnalyticsDao.getUsageAnalyticsForDate(date)
            val appCategories = appCategoryDao.getAllTrackedApps().associateBy { it.packageName }

            analytics.map { analytics ->
                val appCategory = appCategories[analytics.packageName]
                EnhancedAppUsage(
                    packageName = analytics.packageName,
                    appName = appCategory?.customName ?: appCategory?.appName ?: analytics.packageName,
                    category = analytics.category,
                    categoryDisplayName = AppCategoryMapper.getCategoryDisplayName(analytics.category),
                    totalForegroundTimeMs = analytics.totalForegroundTimeMs,
                    launchCount = analytics.launchCount,
                    isProductive = analytics.isProductiveTime,
                    date = analytics.date,
                    usagePercentage = 0.0 // Will be calculated in UI
                )
            }
        }
    }

    suspend fun getCategoryBreakdown(date: String): List<CategoryBreakdown> {
        return withContext(Dispatchers.IO) {
            val categorySummaries = appUsageAnalyticsDao.getCategoryUsageForDate(date)
            val totalTime = categorySummaries.sumOf { it.totalTime }

            categorySummaries.map { summary ->
                CategoryBreakdown(
                    category = summary.category,
                    categoryDisplayName = AppCategoryMapper.getCategoryDisplayName(summary.category),
                    totalTimeMs = summary.totalTime,
                    appCount = summary.appCount,
                    percentage = if (totalTime > 0) (summary.totalTime.toDouble() / totalTime * 100) else 0.0,
                    isProductive = AppCategoryMapper.isProductiveApp(summary.category)
                )
            }
        }
    }

    suspend fun getProductivityInsights(date: String): ProductivityInsights {
        return withContext(Dispatchers.IO) {
            val productiveTime = appUsageAnalyticsDao.getProductiveTimeForDate(date) ?: 0L
            val nonProductiveTime = appUsageAnalyticsDao.getNonProductiveTimeForDate(date) ?: 0L
            val totalTime = productiveTime + nonProductiveTime

            val productivityScore = if (totalTime > 0) {
                (productiveTime.toDouble() / totalTime * 100).toInt()
            } else 0

            ProductivityInsights(
                productiveTimeMs = productiveTime,
                nonProductiveTimeMs = nonProductiveTime,
                totalTimeMs = totalTime,
                productivityScore = productivityScore,
                date = date
            )
        }
    }

    suspend fun getWeeklyTrends(): WeeklyUsageTrends {
        return withContext(Dispatchers.IO) {
            val calendar = Calendar.getInstance()
            val endDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(calendar.time)

            calendar.add(Calendar.DAY_OF_YEAR, -6)
            val startDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(calendar.time)

            val analytics = appUsageAnalyticsDao.getUsageAnalyticsForPeriod(startDate, endDate)
            val dailyTotals = analytics.groupBy { it.date }
                .mapValues { (_, dayAnalytics) ->
                    dayAnalytics.sumOf { it.totalForegroundTimeMs }
                }

            val dailyProductivity = analytics.groupBy { it.date }
                .mapValues { (_, dayAnalytics) ->
                    val productiveTime = dayAnalytics.filter { it.isProductiveTime }
                        .sumOf { it.totalForegroundTimeMs }
                    val totalTime = dayAnalytics.sumOf { it.totalForegroundTimeMs }
                    if (totalTime > 0) (productiveTime.toDouble() / totalTime * 100).toInt() else 0
                }

            WeeklyUsageTrends(
                startDate = startDate,
                endDate = endDate,
                dailyTotalTimes = dailyTotals,
                dailyProductivityScores = dailyProductivity,
                averageDailyTime = dailyTotals.values.average().toLong(),
                averageProductivityScore = dailyProductivity.values.average().toInt()
            )
        }
    }

    suspend fun updateAppCategory(packageName: String, newCategory: AppCategoryType) {
        appCategoryDao.updateAppCategory(packageName, newCategory)
    }

    suspend fun updateAppTracking(packageName: String, isTracked: Boolean) {
        appCategoryDao.updateAppTracking(packageName, isTracked)
    }

    suspend fun setCustomAppName(packageName: String, customName: String?) {
        appCategoryDao.updateAppCustomName(packageName, customName)
    }

    private fun isCommonSystemApp(packageName: String): Boolean {
        val commonSystemApps = setOf(
            "com.android.chrome",
            "com.google.android.gm", // Gmail
            "com.google.android.apps.maps",
            "com.google.android.youtube",
            "com.google.android.calculator",
            "com.android.calculator2",
            "com.google.android.apps.translate",
            "com.android.camera2",
            "com.android.gallery3d"
        )
        return packageName in commonSystemApps
    }
}

// Data classes for enhanced usage analytics
data class EnhancedAppUsage(
    val packageName: String,
    val appName: String,
    val category: AppCategoryType,
    val categoryDisplayName: String,
    val totalForegroundTimeMs: Long,
    val launchCount: Int,
    val isProductive: Boolean,
    val date: String,
    val usagePercentage: Double
)

data class CategoryBreakdown(
    val category: AppCategoryType,
    val categoryDisplayName: String,
    val totalTimeMs: Long,
    val appCount: Int,
    val percentage: Double,
    val isProductive: Boolean
)

data class ProductivityInsights(
    val productiveTimeMs: Long,
    val nonProductiveTimeMs: Long,
    val totalTimeMs: Long,
    val productivityScore: Int, // 0-100
    val date: String
)

data class WeeklyUsageTrends(
    val startDate: String,
    val endDate: String,
    val dailyTotalTimes: Map<String, Long>,
    val dailyProductivityScores: Map<String, Int>,
    val averageDailyTime: Long,
    val averageProductivityScore: Int
)