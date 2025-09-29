package com.ash.mindfulmetrics.data.repository

import com.ash.mindfulmetrics.data.AppDatabase
import com.ash.mindfulmetrics.data.model.PhotoFolder
import com.ash.mindfulmetrics.data.model.SmsPattern
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class SettingsRepository(private val db: AppDatabase) {

    private val smsPatternDao = db.smsPatternDao()
    private val photoFolderDao = db.photoFolderDao()

    // SMS Pattern operations
    fun getAllSmsPatterns(): Flow<List<SmsPattern>> = smsPatternDao.getAllPatterns()

    suspend fun getEnabledSmsPatterns(): List<SmsPattern> = withContext(Dispatchers.IO) {
        smsPatternDao.getEnabledPatterns()
    }

    suspend fun insertSmsPattern(pattern: SmsPattern) = withContext(Dispatchers.IO) {
        smsPatternDao.insertPattern(pattern)
    }

    suspend fun updateSmsPattern(pattern: SmsPattern) = withContext(Dispatchers.IO) {
        smsPatternDao.updatePattern(pattern)
    }

    suspend fun deleteSmsPattern(pattern: SmsPattern) = withContext(Dispatchers.IO) {
        smsPatternDao.deletePattern(pattern)
    }

    suspend fun initializeDefaultSmsPatterns() = withContext(Dispatchers.IO) {
        val existingPatterns = smsPatternDao.getEnabledPatterns()
        if (existingPatterns.isEmpty()) {
            val defaultPatterns = listOf(
                SmsPattern(
                    name = "MPESA Transactions",
                    pattern = ".*(Ksh|KES)\\\\s*([\\\\d,]+\\\\.\\\\d{2}).*",
                    description = "Matches MPESA transaction messages with amounts"
                ),
                SmsPattern(
                    name = "Spending Messages",
                    pattern = ".*spent\\\\s*(Ksh|KES)?\\\\s*([\\\\d,]+\\\\.\\\\d{2}).*",
                    description = "Matches messages containing 'spent' with amounts"
                ),
                SmsPattern(
                    name = "Bank Transaction",
                    pattern = ".*transaction.*amount.*([\\\\d,]+\\\\.\\\\d{2}).*",
                    description = "Generic bank transaction pattern"
                )
            )
            smsPatternDao.insertPatterns(defaultPatterns)
        }
    }

    // Photo Folder operations
    fun getAllPhotoFolders(): Flow<List<PhotoFolder>> = photoFolderDao.getAllFolders()

    suspend fun getEnabledPhotoFolders(): List<PhotoFolder> = withContext(Dispatchers.IO) {
        photoFolderDao.getEnabledFolders()
    }

    suspend fun insertPhotoFolder(folder: PhotoFolder) = withContext(Dispatchers.IO) {
        photoFolderDao.insertFolder(folder)
    }

    suspend fun updatePhotoFolder(folder: PhotoFolder) = withContext(Dispatchers.IO) {
        photoFolderDao.updateFolder(folder)
    }

    suspend fun deletePhotoFolder(folder: PhotoFolder) = withContext(Dispatchers.IO) {
        photoFolderDao.deleteFolder(folder)
    }

    suspend fun initializeDefaultPhotoFolders() = withContext(Dispatchers.IO) {
        val existingFolders = photoFolderDao.getEnabledFolders()
        if (existingFolders.isEmpty()) {
            val defaultFolders = listOf(
                PhotoFolder(
                    folderPath = "/Pictures/Instagram",
                    displayName = "Instagram Photos"
                ),
                PhotoFolder(
                    folderPath = "/Pictures/Screenshots",
                    displayName = "Screenshots"
                ),
                PhotoFolder(
                    folderPath = "/Download",
                    displayName = "Downloads"
                ),
                PhotoFolder(
                    folderPath = "/Pictures/Camera",
                    displayName = "Camera Photos"
                )
            )
            photoFolderDao.insertFolders(defaultFolders)
        }
    }
}