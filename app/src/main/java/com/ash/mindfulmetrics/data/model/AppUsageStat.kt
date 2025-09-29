package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_usage_stats")
data class AppUsageStat(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val appPackageName: String,
    val totalForegroundTimeMs: Long,
    val date: String, // YYYY-MM-DD
    val timestamp: Long
)