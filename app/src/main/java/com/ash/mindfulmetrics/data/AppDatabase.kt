package com.ash.mindfulmetrics.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.ash.mindfulmetrics.data.model.SmsTransaction
import com.ash.mindfulmetrics.data.model.DailyImageCount
import com.ash.mindfulmetrics.data.model.AppUsageStat
import com.ash.mindfulmetrics.data.model.SmsPattern
import com.ash.mindfulmetrics.data.model.PhotoFolder
import com.ash.mindfulmetrics.data.model.UserGoal
import com.ash.mindfulmetrics.data.model.OnboardingState
import com.ash.mindfulmetrics.data.model.SmsTemplate
import com.ash.mindfulmetrics.data.model.TrackedApp
import com.ash.mindfulmetrics.data.model.TrackedFolder
import com.ash.mindfulmetrics.data.model.Account
import com.ash.mindfulmetrics.data.model.JournalEntry
import com.ash.mindfulmetrics.data.model.AppCategory
import com.ash.mindfulmetrics.data.model.AppUsageAnalytics

@Database(entities = [SmsTransaction::class, DailyImageCount::class, AppUsageStat::class, SmsPattern::class, PhotoFolder::class, UserGoal::class, OnboardingState::class, SmsTemplate::class, TrackedApp::class, TrackedFolder::class, Account::class, JournalEntry::class, AppCategory::class, AppUsageAnalytics::class], version = 9, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun smsTransactionDao(): SmsTransactionDao
    abstract fun dailyImageCountDao(): DailyImageCountDao
    abstract fun appUsageStatDao(): AppUsageStatDao
    abstract fun smsPatternDao(): SmsPatternDao
    abstract fun photoFolderDao(): PhotoFolderDao
    abstract fun userGoalDao(): UserGoalDao
    abstract fun onboardingDao(): OnboardingDao
    abstract fun accountDao(): AccountDao
    abstract fun journalEntryDao(): JournalEntryDao
    abstract fun appCategoryDao(): AppCategoryDao
    abstract fun appUsageAnalyticsDao(): AppUsageAnalyticsDao
}