package com.ash.mindfulmetrics.data

import androidx.room.*
import com.ash.mindfulmetrics.data.model.AppCategory
import com.ash.mindfulmetrics.data.model.AppUsageAnalytics
import com.ash.mindfulmetrics.data.model.AppCategoryType

@Dao
interface AppCategoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppCategory(appCategory: AppCategory)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppCategories(appCategories: List<AppCategory>)

    @Query("SELECT * FROM app_categories WHERE packageName = :packageName")
    suspend fun getAppCategory(packageName: String): AppCategory?

    @Query("SELECT * FROM app_categories WHERE isTracked = 1 ORDER BY appName")
    suspend fun getAllTrackedApps(): List<AppCategory>

    @Query("SELECT * FROM app_categories WHERE category = :category AND isTracked = 1 ORDER BY appName")
    suspend fun getAppsByCategory(category: AppCategoryType): List<AppCategory>

    @Query("UPDATE app_categories SET isTracked = :isTracked WHERE packageName = :packageName")
    suspend fun updateAppTracking(packageName: String, isTracked: Boolean)

    @Query("UPDATE app_categories SET category = :category WHERE packageName = :packageName")
    suspend fun updateAppCategory(packageName: String, category: AppCategoryType)

    @Query("UPDATE app_categories SET customName = :customName, updatedAt = :timestamp WHERE packageName = :packageName")
    suspend fun updateAppCustomName(packageName: String, customName: String?, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM app_categories WHERE packageName = :packageName")
    suspend fun deleteAppCategory(packageName: String)
}

@Dao
interface AppUsageAnalyticsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppUsageAnalytics(analytics: AppUsageAnalytics)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppUsageAnalyticsList(analyticsList: List<AppUsageAnalytics>)

    @Query("SELECT * FROM app_usage_analytics WHERE date = :date ORDER BY totalForegroundTimeMs DESC")
    suspend fun getUsageAnalyticsForDate(date: String): List<AppUsageAnalytics>

    @Query("SELECT * FROM app_usage_analytics WHERE date >= :startDate AND date <= :endDate ORDER BY date DESC, totalForegroundTimeMs DESC")
    suspend fun getUsageAnalyticsForPeriod(startDate: String, endDate: String): List<AppUsageAnalytics>

    @Query("SELECT * FROM app_usage_analytics WHERE packageName = :packageName AND date >= :startDate AND date <= :endDate ORDER BY date DESC")
    suspend fun getAppUsageHistory(packageName: String, startDate: String, endDate: String): List<AppUsageAnalytics>

    @Query("""
        SELECT category, SUM(totalForegroundTimeMs) as totalTime, COUNT(*) as appCount
        FROM app_usage_analytics
        WHERE date = :date
        GROUP BY category
        ORDER BY totalTime DESC
    """)
    suspend fun getCategoryUsageForDate(date: String): List<CategoryUsageSummary>

    @Query("""
        SELECT category, SUM(totalForegroundTimeMs) as totalTime, COUNT(DISTINCT packageName) as appCount
        FROM app_usage_analytics
        WHERE date >= :startDate AND date <= :endDate
        GROUP BY category
        ORDER BY totalTime DESC
    """)
    suspend fun getCategoryUsageForPeriod(startDate: String, endDate: String): List<CategoryUsageSummary>

    @Query("""
        SELECT SUM(totalForegroundTimeMs) as totalProductiveTime
        FROM app_usage_analytics
        WHERE date = :date AND isProductiveTime = 1
    """)
    suspend fun getProductiveTimeForDate(date: String): Long?

    @Query("""
        SELECT SUM(totalForegroundTimeMs) as totalNonProductiveTime
        FROM app_usage_analytics
        WHERE date = :date AND isProductiveTime = 0
    """)
    suspend fun getNonProductiveTimeForDate(date: String): Long?

    @Query("""
        SELECT packageName, SUM(totalForegroundTimeMs) as totalTime, SUM(launchCount) as totalLaunches
        FROM app_usage_analytics
        WHERE date >= :startDate AND date <= :endDate
        GROUP BY packageName
        ORDER BY totalTime DESC
        LIMIT :limit
    """)
    suspend fun getTopAppsForPeriod(startDate: String, endDate: String, limit: Int = 10): List<AppUsageSummary>

    @Query("DELETE FROM app_usage_analytics WHERE date < :cutoffDate")
    suspend fun deleteOldAnalytics(cutoffDate: String)
}

// Data classes for complex query results
data class CategoryUsageSummary(
    val category: AppCategoryType,
    val totalTime: Long,
    val appCount: Int
)

data class AppUsageSummary(
    val packageName: String,
    val totalTime: Long,
    val totalLaunches: Int
)