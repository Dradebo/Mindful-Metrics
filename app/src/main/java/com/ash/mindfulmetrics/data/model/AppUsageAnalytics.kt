package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(
    tableName = "app_usage_analytics",
    indices = [androidx.room.Index(value = ["packageName", "date"], unique = true)]
)
data class AppUsageAnalytics(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val packageName: String,
    val date: String,
    val totalForegroundTimeMs: Long,
    val launchCount: Int,
    val category: AppCategoryType,
    val isProductiveTime: Boolean
)

