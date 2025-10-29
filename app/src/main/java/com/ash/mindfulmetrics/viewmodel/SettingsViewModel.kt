package com.ash.mindfulmetrics.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ash.mindfulmetrics.data.DatabaseProvider
import com.ash.mindfulmetrics.data.model.SmsTemplate
import com.ash.mindfulmetrics.data.model.TrackedFolder
import com.ash.mindfulmetrics.data.model.TrackedApp
import com.ash.mindfulmetrics.data.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * SettingsViewModel now uses onboarding configuration models
 * (SmsTemplate, TrackedFolder, TrackedApp) instead of legacy SmsPattern/PhotoFolder.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val db = DatabaseProvider.getDatabase(application)

    private val settingsRepository = SettingsRepository(db)

    // SMS Templates state
    private val _smsTemplates = MutableStateFlow<List<SmsTemplate>>(emptyList())
    val smsTemplates: StateFlow<List<SmsTemplate>> = _smsTemplates.asStateFlow()

    // Tracked Folders state
    private val _trackedFolders = MutableStateFlow<List<TrackedFolder>>(emptyList())
    val trackedFolders: StateFlow<List<TrackedFolder>> = _trackedFolders.asStateFlow()

    // Tracked Apps state
    private val _trackedApps = MutableStateFlow<List<TrackedApp>>(emptyList())
    val trackedApps: StateFlow<List<TrackedApp>> = _trackedApps.asStateFlow()

    // UI state
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _showAddTemplateDialog = MutableStateFlow(false)
    val showAddTemplateDialog: StateFlow<Boolean> = _showAddTemplateDialog.asStateFlow()

    private val _showAddFolderDialog = MutableStateFlow(false)
    val showAddFolderDialog: StateFlow<Boolean> = _showAddFolderDialog.asStateFlow()

    init {
        loadSettings()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            _smsTemplates.value = settingsRepository.getAllSmsTemplates()
            _trackedFolders.value = settingsRepository.getAllTrackedFolders()
            _trackedApps.value = settingsRepository.getAllTrackedApps()
        }
    }

    // SMS Template operations
    fun addSmsTemplate(template: SmsTemplate) {
        viewModelScope.launch {
            settingsRepository.insertSmsTemplate(template)
            loadSettings()
        }
    }

    fun deleteSmsTemplate(template: SmsTemplate) {
        viewModelScope.launch {
            settingsRepository.deleteSmsTemplate(template)
            loadSettings()
        }
    }

    // Tracked Folder operations
    fun addTrackedFolder(folder: TrackedFolder) {
        viewModelScope.launch {
            settingsRepository.insertTrackedFolder(folder)
            loadSettings()
        }
    }

    fun updateTrackedFolder(folder: TrackedFolder) {
        viewModelScope.launch {
            settingsRepository.updateTrackedFolder(folder)
            loadSettings()
        }
    }

    fun deleteTrackedFolder(folder: TrackedFolder) {
        viewModelScope.launch {
            settingsRepository.deleteTrackedFolder(folder)
            loadSettings()
        }
    }

    fun toggleTrackedFolderEnabled(folder: TrackedFolder) {
        updateTrackedFolder(folder.copy(isSelected = !folder.isSelected))
    }

    // Tracked App operations
    fun addTrackedApp(app: TrackedApp) {
        viewModelScope.launch {
            settingsRepository.insertTrackedApp(app)
            loadSettings()
        }
    }

    fun updateTrackedApp(app: TrackedApp) {
        viewModelScope.launch {
            settingsRepository.updateTrackedApp(app)
            loadSettings()
        }
    }

    fun deleteTrackedApp(app: TrackedApp) {
        viewModelScope.launch {
            settingsRepository.deleteTrackedApp(app)
            loadSettings()
        }
    }

    fun toggleTrackedAppEnabled(app: TrackedApp) {
        updateTrackedApp(app.copy(isSelected = !app.isSelected))
    }

    // Dialog state management
    fun showAddTemplateDialog() {
        _showAddTemplateDialog.value = true
    }

    fun hideAddTemplateDialog() {
        _showAddTemplateDialog.value = false
    }

    fun showAddFolderDialog() {
        _showAddFolderDialog.value = true
    }

    fun hideAddFolderDialog() {
        _showAddFolderDialog.value = false
    }

    // Refresh settings data
    fun refreshSettings() {
        loadSettings()
    }
}
