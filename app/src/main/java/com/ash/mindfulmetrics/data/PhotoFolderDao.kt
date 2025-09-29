package com.ash.mindfulmetrics.data

import androidx.room.*
import com.ash.mindfulmetrics.data.model.PhotoFolder
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoFolderDao {
    @Query("SELECT * FROM photo_folders ORDER BY displayName ASC")
    fun getAllFolders(): Flow<List<PhotoFolder>>

    @Query("SELECT * FROM photo_folders WHERE isEnabled = 1 ORDER BY displayName ASC")
    suspend fun getEnabledFolders(): List<PhotoFolder>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: PhotoFolder)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolders(folders: List<PhotoFolder>)

    @Update
    suspend fun updateFolder(folder: PhotoFolder)

    @Delete
    suspend fun deleteFolder(folder: PhotoFolder)

    @Query("DELETE FROM photo_folders")
    suspend fun deleteAllFolders()
}