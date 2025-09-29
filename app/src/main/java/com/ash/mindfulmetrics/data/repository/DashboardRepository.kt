package com.ash.mindfulmetrics.data.repository

import android.app.usage.UsageStatsManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.Telephony
import com.ash.mindfulmetrics.data.AppDatabase
import com.ash.mindfulmetrics.data.model.AppUsageStat
import com.ash.mindfulmetrics.data.model.DailyImageCount
import com.ash.mindfulmetrics.data.model.SmsTransaction
import com.ash.mindfulmetrics.data.model.TransactionType
import com.ash.mindfulmetrics.data.service.AccountingService
import com.ash.mindfulmetrics.data.service.AppUsageService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DashboardRepository(private val context: Context, private val db: AppDatabase) {

    private val smsTransactionDao = db.smsTransactionDao()
    private val dailyImageCountDao = db.dailyImageCountDao()
    private val appUsageStatDao = db.appUsageStatDao()
    private val onboardingDao = db.onboardingDao()

    // Initialize accounting service for double-entry bookkeeping
    private val accountingService = AccountingService(
        accountDao = db.accountDao(),
        journalEntryDao = db.journalEntryDao()
    )

    // Initialize enhanced app usage service
    private val appUsageService = AppUsageService(
        context = context,
        appCategoryDao = db.appCategoryDao(),
        appUsageAnalyticsDao = db.appUsageAnalyticsDao()
    )

    suspend fun refreshAllData() {
        withContext(Dispatchers.IO) {
            // Initialize default accounts if needed
            accountingService.initializeDefaultAccounts()
            // Initialize app categories for enhanced usage tracking
            appUsageService.initializeAppCategories()
            parseAndSaveSmsTransactions()
            countAndSaveNewImages()
            trackAndSaveAppUsage()
            // Collect enhanced app usage analytics
            appUsageService.collectAndSaveUsageAnalytics()
        }
    }

    suspend fun manualCheckForNewImages() {
        withContext(Dispatchers.IO) {
            countAndSaveNewImages()
        }
    }

    suspend fun manualRefreshSmsData() {
        withContext(Dispatchers.IO) {
            // Initialize default accounts if needed
            accountingService.initializeDefaultAccounts()
            parseAndSaveSmsTransactions()
        }
    }

    suspend fun manualRefreshAppUsage() {
        withContext(Dispatchers.IO) {
            // Initialize app categories if needed
            appUsageService.initializeAppCategories()
            trackAndSaveAppUsage()
            // Collect enhanced analytics
            appUsageService.collectAndSaveUsageAnalytics()
        }
    }

    private suspend fun parseAndSaveSmsTransactions() {
        // Get SMS templates from onboarding
        val smsTemplates = onboardingDao.getAllSmsTemplates()
        if (smsTemplates.isEmpty()) {
            return // No templates configured
        }

        val cursor: Cursor? = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.Inbox.BODY, Telephony.Sms.Inbox.DATE, Telephony.Sms.Inbox.ADDRESS),
            null, null, Telephony.Sms.Inbox.DATE + " DESC"
        )

        cursor?.use {
            val bodyIndex = it.getColumnIndex(Telephony.Sms.Inbox.BODY)
            val dateIndex = it.getColumnIndex(Telephony.Sms.Inbox.DATE)
            val addressIndex = it.getColumnIndex(Telephony.Sms.Inbox.ADDRESS)

            while (it.moveToNext()) {
                val body = it.getString(bodyIndex)
                val timestamp = it.getLong(dateIndex)
                val address = it.getString(addressIndex)

                // Check against SMS templates
                for (template in smsTemplates) {
                    if (address == template.sender || isMessageSimilar(body, template.originalMessage)) {
                        val amount = extractAmountUsingTemplate(body, template.amountPattern)
                        if (amount != null) {
                            // Create unique source transaction ID from SMS
                            val sourceTransactionId = "${address}_${timestamp}_${amount}"

                            try {
                                // Use accounting service to record transaction based on template type
                                when (template.transactionType) {
                                    TransactionType.INCOME -> {
                                        val receivingAccount = template.defaultDebitAccount ?: "Mobile Money"
                                        val incomeSource = template.defaultCreditAccount ?: "Other Income"
                                        accountingService.recordIncomeTransaction(
                                            amount = amount,
                                            incomeSource = incomeSource,
                                            receivingAccount = receivingAccount,
                                            description = extractDescription(body, template),
                                            transactionDate = timestamp,
                                            sourceTransactionId = sourceTransactionId
                                        )
                                    }
                                    TransactionType.EXPENSE -> {
                                        val expenseCategory = template.defaultDebitAccount ?: "Other Expenses"
                                        val paymentMethod = template.defaultCreditAccount ?: "Mobile Money"
                                        accountingService.recordExpenseTransaction(
                                            amount = amount,
                                            expenseCategory = expenseCategory,
                                            paymentMethod = paymentMethod,
                                            description = extractDescription(body, template),
                                            transactionDate = timestamp,
                                            sourceTransactionId = sourceTransactionId
                                        )
                                    }
                                }

                                // Also maintain backward compatibility with old SmsTransaction table
                                val transactionType = if (template.transactionType == TransactionType.INCOME) "received" else "spent"
                                smsTransactionDao.insertSmsTransaction(
                                    SmsTransaction(sender = address, amount = amount, type = transactionType, timestamp = timestamp)
                                )

                                break // Found a match, stop checking other templates
                            } catch (e: Exception) {
                                // Handle duplicate transactions gracefully
                            }
                        }
                    }
                }
            }
        }
    }

    private fun extractAmountUsingTemplate(body: String, pattern: String?): Double? {
        if (pattern == null) return null

        try {
            val regex = java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.CASE_INSENSITIVE)
            val matcher = regex.matcher(body)
            if (matcher.find()) {
                // Try to extract amount from groups
                for (i in matcher.groupCount() downTo 1) {
                    val group = matcher.group(i)?.replace(",", "")
                    val amount = group?.toDoubleOrNull()
                    if (amount != null && amount > 0) {
                        return amount
                    }
                }
            }
        } catch (e: Exception) {
            // Handle regex errors
        }
        return null
    }

    private fun extractDescription(body: String, template: com.ash.mindfulmetrics.data.model.SmsTemplate): String {
        // Try to extract recipient if pattern exists
        val recipient = template.recipientPattern?.let { pattern ->
            try {
                val regex = java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.CASE_INSENSITIVE)
                val matcher = regex.matcher(body)
                if (matcher.find() && matcher.groupCount() > 0) {
                    matcher.group(1)
                } else null
            } catch (e: Exception) {
                null
            }
        }

        // Try to extract source/method if pattern exists
        val source = template.sourcePattern?.let { pattern ->
            try {
                val regex = java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.CASE_INSENSITIVE)
                val matcher = regex.matcher(body)
                if (matcher.find() && matcher.groupCount() > 0) {
                    matcher.group(1)
                } else null
            } catch (e: Exception) {
                null
            }
        }

        // Build description from extracted parts
        val parts = listOfNotNull(recipient, source).filter { it.isNotBlank() }
        return if (parts.isNotEmpty()) {
            parts.joinToString(" - ")
        } else {
            // Fallback to transaction type description
            "${template.transactionType.name.lowercase()} transaction from ${template.sender}"
        }
    }

    private fun isMessageSimilar(body: String, templateMessage: String): Boolean {
        val templateWords = templateMessage.lowercase().split("\\s+".toRegex())
        val bodyWords = body.lowercase().split("\\s+".toRegex())

        val commonWords = templateWords.intersect(bodyWords.toSet())
        return commonWords.size >= templateWords.size * 0.3 // 30% similarity threshold
    }


    private fun determineTransactionType(body: String): String {
        return when {
            body.contains("paid", ignoreCase = true) -> "spent"
            body.contains("sent", ignoreCase = true) -> "spent"
            body.contains("received", ignoreCase = true) -> "received"
            body.contains("deposit", ignoreCase = true) -> "received"
            else -> "spent" // Default assumption
        }
    }

    private suspend fun countAndSaveNewImages() {
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val lastScanTimestamp = dailyImageCountDao.getLastScanTimestamp(todayDate)
        val currentTimestamp = System.currentTimeMillis()

        // If no previous scan today, start from beginning of today instead of 0
        val effectiveLastScanTimestamp = lastScanTimestamp ?: getStartOfTodayTimestamp()

        val newImageCount = getNewImageCountSinceLastCheck(effectiveLastScanTimestamp)
        val existingCount = dailyImageCountDao.getDailyImageCount(todayDate) ?: 0

        // Add new images to existing count for the day
        val totalCountToday = existingCount + newImageCount

        dailyImageCountDao.insertDailyImageCount(
            DailyImageCount(
                date = todayDate,
                count = totalCountToday,
                timestamp = currentTimestamp,
                lastScanTimestamp = currentTimestamp
            )
        )
    }

    private fun getStartOfTodayTimestamp(): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = System.currentTimeMillis()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private suspend fun getNewImageCountSinceLastCheck(lastScanTimestamp: Long): Int {
        // Get tracked folders from onboarding
        val trackedFolders = onboardingDao.getAllTrackedFolders()
        if (trackedFolders.isEmpty()) {
            return 0 // No folders configured
        }

        val targetFolders = trackedFolders.map { it.folderPath }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_ADDED
        )

        var newImageCount = 0
        val imageUri: Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        // Convert timestamp to seconds (MediaStore uses seconds, not milliseconds)
        val lastScanTimestampSeconds = lastScanTimestamp / 1000

        val cursor: Cursor? = context.contentResolver.query(
            imageUri,
            projection,
            "${MediaStore.Images.Media.DATE_ADDED} > ?",
            arrayOf(lastScanTimestampSeconds.toString()),
            null
        )

        cursor?.use {
            val dataIndex = it.getColumnIndex(MediaStore.Images.Media.DATA)
            val dateAddedIndex = it.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)

            while (it.moveToNext()) {
                val imagePath = it.getString(dataIndex) ?: continue

                // Check if image is in one of our target folders
                val isInTargetFolder = targetFolders.any { folder ->
                    imagePath.contains(folder, ignoreCase = true)
                }

                if (isInTargetFolder) {
                    newImageCount++
                }
            }
        }

        return newImageCount
    }

    private suspend fun trackAndSaveAppUsage() {
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = System.currentTimeMillis()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)

        val startTime = calendar.timeInMillis
        val endTime = System.currentTimeMillis()

        val usageStatsList = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY, startTime, endTime
        )

        // Get tracked apps from onboarding
        val trackedApps = onboardingDao.getAllTrackedApps().map { it.packageName }
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        usageStatsList.filter { it.packageName in trackedApps }.forEach {
            appUsageStatDao.insertAppUsageStat(
                AppUsageStat(
                    appPackageName = it.packageName,
                    totalForegroundTimeMs = it.totalTimeInForeground,
                    date = todayDate,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun getTotalSpentToday(): Double? = smsTransactionDao.getTotalSpentToday()
    suspend fun getTotalSpentThisWeek(): Double? = smsTransactionDao.getTotalSpentThisWeek()
    suspend fun getDailyImageCountToday(): Int? {
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        return dailyImageCountDao.getDailyImageCount(todayDate)
    }
    suspend fun getAppUsageStatsForToday(): List<AppUsageStat> {
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        return appUsageStatDao.getAppUsageStatsForToday(todayDate)
    }

    // New accounting methods using double-entry bookkeeping
    suspend fun getBalanceSheet() = accountingService.getBalanceSheet()

    suspend fun getIncomeStatement(startDate: Long, endDate: Long) =
        accountingService.getIncomeStatement(startDate, endDate)

    suspend fun getIncomeStatementForToday(): com.ash.mindfulmetrics.data.service.IncomeStatement {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = System.currentTimeMillis()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = calendar.timeInMillis
        val endOfDay = System.currentTimeMillis()

        return accountingService.getIncomeStatement(startOfDay, endOfDay)
    }

    suspend fun getIncomeStatementForThisWeek(): com.ash.mindfulmetrics.data.service.IncomeStatement {
        val calendar = Calendar.getInstance()
        calendar.firstDayOfWeek = Calendar.MONDAY
        calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfWeek = calendar.timeInMillis
        val endOfWeek = System.currentTimeMillis()

        return accountingService.getIncomeStatement(startOfWeek, endOfWeek)
    }

    suspend fun getAccountBalance(accountName: String) =
        accountingService.getAccountBalance(accountName)

    // Enhanced app usage analytics methods
    suspend fun getDetailedAppUsage(date: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())) =
        appUsageService.getDetailedUsageAnalytics(date)

    suspend fun getCategoryBreakdown(date: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())) =
        appUsageService.getCategoryBreakdown(date)

    suspend fun getProductivityInsights(date: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())) =
        appUsageService.getProductivityInsights(date)

    suspend fun getWeeklyUsageTrends() =
        appUsageService.getWeeklyTrends()

    suspend fun updateAppCategory(packageName: String, category: com.ash.mindfulmetrics.data.model.AppCategoryType) =
        appUsageService.updateAppCategory(packageName, category)

    suspend fun updateAppTracking(packageName: String, isTracked: Boolean) =
        appUsageService.updateAppTracking(packageName, isTracked)

    suspend fun setCustomAppName(packageName: String, customName: String?) =
        appUsageService.setCustomAppName(packageName, customName)

}
