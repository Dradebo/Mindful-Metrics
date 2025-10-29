package com.ash.mindfulmetrics.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.ash.mindfulmetrics.data.model.DailyImageCount
import com.ash.mindfulmetrics.data.model.OnboardingState
import com.ash.mindfulmetrics.data.model.SmsTemplate
import com.ash.mindfulmetrics.data.model.TrackedApp
import com.ash.mindfulmetrics.data.model.TrackedFolder
import com.ash.mindfulmetrics.data.model.Account
import com.ash.mindfulmetrics.data.model.JournalEntry
import com.ash.mindfulmetrics.data.model.AppCategory
import com.ash.mindfulmetrics.data.model.AppUsageAnalytics
import com.ash.mindfulmetrics.data.model.FolderImageCount

@Database(entities = [DailyImageCount::class, OnboardingState::class, SmsTemplate::class, TrackedApp::class, TrackedFolder::class, Account::class, JournalEntry::class, AppCategory::class, AppUsageAnalytics::class, FolderImageCount::class], version = 17, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dailyImageCountDao(): DailyImageCountDao
    abstract fun onboardingDao(): OnboardingDao
    abstract fun accountDao(): AccountDao
    abstract fun journalEntryDao(): JournalEntryDao
    abstract fun appCategoryDao(): AppCategoryDao
    abstract fun appUsageAnalyticsDao(): AppUsageAnalyticsDao
    abstract fun folderImageCountDao(): FolderImageCountDao
}