package com.ash.mindfulmetrics.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ash.mindfulmetrics.data.model.AppUsageStat

@Dao
interface AppUsageStatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppUsageStat(appUsageStat: AppUsageStat)

    @Query("SELECT * FROM app_usage_stats WHERE date = :todayDate")
    suspend fun getAppUsageStatsForToday(todayDate: String): List<AppUsageStat>
}