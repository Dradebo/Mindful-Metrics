package com.ash.mindfulmetrics.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ash.mindfulmetrics.data.model.DailyImageCount

@Dao
interface DailyImageCountDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyImageCount(dailyImageCount: DailyImageCount)

    @Query("SELECT count FROM daily_image_counts WHERE date = :todayDate")
    suspend fun getDailyImageCount(todayDate: String): Int?

    @Query("SELECT lastScanTimestamp FROM daily_image_counts WHERE date = :todayDate LIMIT 1")
    suspend fun getLastScanTimestamp(todayDate: String): Long?
}