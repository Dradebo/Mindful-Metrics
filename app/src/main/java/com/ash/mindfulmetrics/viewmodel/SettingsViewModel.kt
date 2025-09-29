package com.ash.mindfulmetrics.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.ash.mindfulmetrics.data.AppDatabase
import com.ash.mindfulmetrics.data.model.PhotoFolder
import com.ash.mindfulmetrics.data.model.SmsPattern
import com.ash.mindfulmetrics.data.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val db = Room.databaseBuilder(
        application,
        AppDatabase::class.java,
        "mindful-metrics-db"
    ).fallbackToDestructiveMigration().build()

    private val settingsRepository = SettingsRepository(db)

    // SMS Patterns state
    private val _smsPatterns = MutableStateFlow<List<SmsPattern>>(emptyList())
    val smsPatterns: StateFlow<List<SmsPattern>> = _smsPatterns.asStateFlow()

    // Photo Folders state
    private val _photoFolders = MutableStateFlow<List<PhotoFolder>>(emptyList())
    val photoFolders: StateFlow<List<PhotoFolder>> = _photoFolders.asStateFlow()

    // UI state
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _showAddPatternDialog = MutableStateFlow(false)
    val showAddPatternDialog: StateFlow<Boolean> = _showAddPatternDialog.asStateFlow()

    private val _showAddFolderDialog = MutableStateFlow(false)
    val showAddFolderDialog: StateFlow<Boolean> = _showAddFolderDialog.asStateFlow()

    init {
        initializeDefaults()
        loadSettings()
    }

    private fun initializeDefaults() {
        viewModelScope.launch {
            settingsRepository.initializeDefaultSmsPatterns()
            settingsRepository.initializeDefaultPhotoFolders()
        }
    }

    private fun loadSettings() {
        viewModelScope.launch {
            settingsRepository.getAllSmsPatterns().collect { patterns ->
                _smsPatterns.value = patterns
            }
        }
        viewModelScope.launch {
            settingsRepository.getAllPhotoFolders().collect { folders ->
                _photoFolders.value = folders
            }
        }
    }

    // SMS Pattern operations
    fun addSmsPattern(name: String, pattern: String, description: String = "") {
        viewModelScope.launch {
            val smsPattern = SmsPattern(
                name = name,
                pattern = pattern,
                description = description,
                isEnabled = true
            )
            settingsRepository.insertSmsPattern(smsPattern)
        }
    }

    fun updateSmsPattern(pattern: SmsPattern) {
        viewModelScope.launch {
            settingsRepository.updateSmsPattern(pattern)
        }
    }

    fun deleteSmsPattern(pattern: SmsPattern) {
        viewModelScope.launch {
            settingsRepository.deleteSmsPattern(pattern)
        }
    }

    fun toggleSmsPatternEnabled(pattern: SmsPattern) {
        updateSmsPattern(pattern.copy(isEnabled = !pattern.isEnabled))
    }

    // Photo Folder operations
    fun addPhotoFolder(folderPath: String, displayName: String) {
        viewModelScope.launch {
            val photoFolder = PhotoFolder(
                folderPath = folderPath,
                displayName = displayName,
                isEnabled = true
            )
            settingsRepository.insertPhotoFolder(photoFolder)
        }
    }

    fun updatePhotoFolder(folder: PhotoFolder) {
        viewModelScope.launch {
            settingsRepository.updatePhotoFolder(folder)
        }
    }

    fun deletePhotoFolder(folder: PhotoFolder) {
        viewModelScope.launch {
            settingsRepository.deletePhotoFolder(folder)
        }
    }

    fun togglePhotoFolderEnabled(folder: PhotoFolder) {
        updatePhotoFolder(folder.copy(isEnabled = !folder.isEnabled))
    }

    // Dialog state management
    fun showAddPatternDialog() {
        _showAddPatternDialog.value = true
    }

    fun hideAddPatternDialog() {
        _showAddPatternDialog.value = false
    }

    fun showAddFolderDialog() {
        _showAddFolderDialog.value = true
    }

    fun hideAddFolderDialog() {
        _showAddFolderDialog.value = false
    }
}