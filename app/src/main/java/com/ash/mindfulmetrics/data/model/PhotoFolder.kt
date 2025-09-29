package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "photo_folders")
data class PhotoFolder(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val folderPath: String,  // Full path like "/Pictures/Instagram"
    val displayName: String,  // User-friendly name like "Instagram Photos"
    val isEnabled: Boolean = true
)