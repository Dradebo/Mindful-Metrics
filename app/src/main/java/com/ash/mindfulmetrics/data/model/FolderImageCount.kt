package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(
    tableName = "folder_image_counts",
    indices = [androidx.room.Index(value = ["date", "folderPath"], unique = true)]
)
data class FolderImageCount(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String, // YYYY-MM-DD
    val folderPath: String, // Full path to the folder
    val folderName: String, // Display name for the folder
    val count: Int, // Number of new images in this folder today
    val timestamp: Long = System.currentTimeMillis()
)