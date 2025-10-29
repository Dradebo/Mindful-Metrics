package com.ash.mindfulmetrics.data.repository

import com.ash.mindfulmetrics.data.AppDatabase
import com.ash.mindfulmetrics.data.model.SmsTemplate
import com.ash.mindfulmetrics.data.model.TrackedFolder
import com.ash.mindfulmetrics.data.model.TrackedApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * SettingsRepository now uses the onboarding configuration system
 * (SmsTemplate, TrackedFolder, TrackedApp) instead of legacy SmsPattern/PhotoFolder.
 */
class SettingsRepository(private val db: AppDatabase) {

    private val onboardingDao = db.onboardingDao()

    // SMS Template operations
    suspend fun getAllSmsTemplates(): List<SmsTemplate> = withContext(Dispatchers.IO) {
        onboardingDao.getAllSmsTemplates()
    }

    suspend fun insertSmsTemplate(template: SmsTemplate) = withContext(Dispatchers.IO) {
        onboardingDao.insertSmsTemplate(template)
    }

    suspend fun deleteSmsTemplate(template: SmsTemplate) = withContext(Dispatchers.IO) {
        onboardingDao.deleteSmsTemplate(template)
    }

    // Tracked Folder operations
    suspend fun getAllTrackedFolders(): List<TrackedFolder> = withContext(Dispatchers.IO) {
        onboardingDao.getAllTrackedFolders()
    }

    suspend fun insertTrackedFolder(folder: TrackedFolder) = withContext(Dispatchers.IO) {
        onboardingDao.insertTrackedFolder(folder)
    }

    suspend fun updateTrackedFolder(folder: TrackedFolder) = withContext(Dispatchers.IO) {
        onboardingDao.updateTrackedFolder(folder)
    }

    suspend fun deleteTrackedFolder(folder: TrackedFolder) = withContext(Dispatchers.IO) {
        onboardingDao.deleteTrackedFolder(folder)
    }

    // Tracked App operations
    suspend fun getAllTrackedApps(): List<TrackedApp> = withContext(Dispatchers.IO) {
        onboardingDao.getAllTrackedApps()
    }

    suspend fun insertTrackedApp(app: TrackedApp) = withContext(Dispatchers.IO) {
        onboardingDao.insertTrackedApp(app)
    }

    suspend fun updateTrackedApp(app: TrackedApp) = withContext(Dispatchers.IO) {
        onboardingDao.updateTrackedApp(app)
    }

    suspend fun deleteTrackedApp(app: TrackedApp) = withContext(Dispatchers.IO) {
        onboardingDao.deleteTrackedApp(app)
    }
}
