package com.ash.mindfulmetrics.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ash.mindfulmetrics.data.model.FolderImageCount

@Dao
interface FolderImageCountDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolderImageCount(folderImageCount: FolderImageCount)

    @Query("SELECT * FROM folder_image_counts WHERE date = :date ORDER BY count DESC")
    suspend fun getFolderImageCountsForDate(date: String): List<FolderImageCount>

    @Query("SELECT SUM(count) FROM folder_image_counts WHERE date = :date")
    suspend fun getTotalImageCountForDate(date: String): Int?

    @Query("DELETE FROM folder_image_counts WHERE date < :cutoffDate")
    suspend fun deleteOldCounts(cutoffDate: String)
}