package com.ash.mindfulmetrics.data

import androidx.room.*
import com.ash.mindfulmetrics.data.model.OnboardingState
import com.ash.mindfulmetrics.data.model.SmsTemplate
import com.ash.mindfulmetrics.data.model.TrackedApp
import com.ash.mindfulmetrics.data.model.TrackedFolder
import kotlinx.coroutines.flow.Flow

@Dao
interface OnboardingDao {
    @Query("SELECT * FROM onboarding_state WHERE id = 1")
    suspend fun getOnboardingState(): OnboardingState?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun updateOnboardingState(state: OnboardingState)

    @Query("SELECT * FROM sms_templates WHERE isActive = 1 ORDER BY createdAt DESC")
    fun getActiveSmsTemplates(): Flow<List<SmsTemplate>>

    @Query("SELECT * FROM sms_templates ORDER BY createdAt DESC")
    suspend fun getAllSmsTemplates(): List<SmsTemplate>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmsTemplate(template: SmsTemplate)

    @Delete
    suspend fun deleteSmsTemplate(template: SmsTemplate)

    @Query("SELECT * FROM tracked_apps WHERE isSelected = 1 ORDER BY appName ASC")
    fun getSelectedApps(): Flow<List<TrackedApp>>

    @Query("SELECT * FROM tracked_apps ORDER BY appName ASC")
    fun getAllApps(): Flow<List<TrackedApp>>

    @Query("SELECT * FROM tracked_apps ORDER BY appName ASC")
    suspend fun getAllTrackedApps(): List<TrackedApp>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackedApp(app: TrackedApp)

    @Update
    suspend fun updateTrackedApp(app: TrackedApp)

    @Delete
    suspend fun deleteTrackedApp(app: TrackedApp)

    @Query("SELECT * FROM tracked_folders WHERE isSelected = 1 ORDER BY displayName ASC")
    fun getSelectedFolders(): Flow<List<TrackedFolder>>

    @Query("SELECT * FROM tracked_folders ORDER BY displayName ASC")
    suspend fun getAllTrackedFolders(): List<TrackedFolder>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackedFolder(folder: TrackedFolder)

    @Update
    suspend fun updateTrackedFolder(folder: TrackedFolder)

    @Delete
    suspend fun deleteTrackedFolder(folder: TrackedFolder)
}