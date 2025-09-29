package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_image_counts")
data class DailyImageCount(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String, // YYYY-MM-DD
    val count: Int,
    val timestamp: Long,
    val lastScanTimestamp: Long = 0L // Track when we last scanned for images
)