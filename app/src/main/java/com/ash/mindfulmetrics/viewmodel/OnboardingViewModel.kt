package com.ash.mindfulmetrics.viewmodel

import android.app.Application
import android.app.usage.UsageStatsManager
import android.content.Context
import android.provider.MediaStore
import android.provider.Telephony
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ash.mindfulmetrics.data.DatabaseProvider
import com.ash.mindfulmetrics.data.model.*
import com.ash.mindfulmetrics.data.repository.DashboardRepository
import com.ash.mindfulmetrics.ui.onboarding.SmsMessage
import com.ash.mindfulmetrics.ui.onboarding.PatternInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class OnboardingViewModel(application: Application) : AndroidViewModel(application) {

    private val db = DatabaseProvider.getDatabase(application)

    private val onboardingDao = db.onboardingDao()
    private val dailyImageCountDao = db.dailyImageCountDao()
    private val dashboardRepository = DashboardRepository(application, db)

    fun addSmsTemplate(template: SmsTemplate) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                onboardingDao.insertSmsTemplate(template)

                // Update onboarding state
                val currentState = onboardingDao.getOnboardingState() ?: OnboardingState()
                onboardingDao.updateOnboardingState(
                    currentState.copy(smsTemplateConfigured = true)
                )
            }
        }
    }

    fun processSmsTemplate(message: SmsMessage) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // Analyze the message to extract patterns
                val template = analyzeSmsMessage(message)
                onboardingDao.insertSmsTemplate(template)

                // Parse SMS transactions using repository
                dashboardRepository.manualRefreshSmsData()

                // Update onboarding state
                val currentState = onboardingDao.getOnboardingState() ?: OnboardingState()
                onboardingDao.updateOnboardingState(
                    currentState.copy(smsTemplateConfigured = true)
                )
            }
        }
    }

    fun processSmsTemplateWithPattern(message: SmsMessage, patternInfo: PatternInfo) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // Create template with user-defined patterns
                val template = createSmsTemplateFromUserPattern(message, patternInfo)
                onboardingDao.insertSmsTemplate(template)

                // Parse SMS transactions using repository
                dashboardRepository.manualRefreshSmsData()

                // Update onboarding state
                val currentState = onboardingDao.getOnboardingState() ?: OnboardingState()
                onboardingDao.updateOnboardingState(
                    currentState.copy(smsTemplateConfigured = true)
                )
            }
        }
    }

    private suspend fun createSmsTemplateFromUserPattern(message: SmsMessage, patternInfo: PatternInfo): SmsTemplate {
        // Create regex patterns from user-highlighted text
        val amountPattern = createAmountRegexFromUserText(patternInfo.amountPattern)
        val senderPattern = patternInfo.senderPattern?.let { createLiteralRegexPattern(it) }
        val recipientPattern = patternInfo.receiverPattern?.let { createLiteralRegexPattern(it) }
        val balancePattern = patternInfo.balancePattern?.let { createAmountRegexFromUserText(it) }

        return SmsTemplate(
            originalMessage = message.body,
            sender = message.sender,
            amountPattern = amountPattern,
            recipientPattern = recipientPattern,
            sourcePattern = senderPattern,
            balancePattern = balancePattern,
            transactionType = patternInfo.transactionType,
            defaultDebitAccount = patternInfo.defaultDebitAccount,
            defaultCreditAccount = patternInfo.defaultCreditAccount
        )
    }

    private fun createAmountRegexFromUserText(userText: String): String {
        // Extract the numeric portion and create a flexible regex
        val cleanText = userText.replace(",", "").trim()

        // Look for numbers in the user's text
        val numberMatch = Regex("([0-9]+(?:\\.[0-9]+)?)").find(cleanText)

        return if (numberMatch != null) {
            // Create a pattern that matches the structure but allows for different amounts
            val beforeNumber = cleanText.substring(0, numberMatch.range.first).let {
                if (it.isNotEmpty()) Pattern.quote(it) else ""
            }
            val afterNumber = cleanText.substring(numberMatch.range.last + 1).let {
                if (it.isNotEmpty()) Pattern.quote(it) else ""
            }

            "${beforeNumber}([0-9,]+\\.?[0-9]*)${afterNumber}"
        } else {
            // Fallback: treat the entire text as a literal pattern with number placeholder
            "${Pattern.quote(userText)}\\s*([0-9,]+\\.?[0-9]*)"
        }
    }

    private fun createLiteralRegexPattern(userText: String): String {
        // Create a pattern that matches the exact text (case insensitive)
        return Pattern.quote(userText.trim())
    }

    private suspend fun analyzeSmsMessage(message: SmsMessage): SmsTemplate {
        // Extract patterns from the message
        val body = message.body

        // Find amount pattern - look for currency and numbers
        val amountPattern = findAmountPattern(body)

        // Find recipient pattern - often after "to" or "paid to"
        val recipientPattern = findRecipientPattern(body)

        // Find source pattern - payment method or source
        val sourcePattern = findSourcePattern(body)

        return SmsTemplate(
            originalMessage = body,
            sender = message.sender,
            amountPattern = amountPattern,
            recipientPattern = recipientPattern,
            sourcePattern = sourcePattern
        )
    }

    private fun findAmountPattern(body: String): String {
        // Common patterns for amounts in Ugandan mobile money (UGX)
        val patterns = listOf(
            "(UGX|USh)\\s*([0-9,]+\\.?[0-9]*)",
            "amount\\s*(UGX|USh)?\\s*([0-9,]+\\.?[0-9]*)",
            "paid\\s*(UGX|USh)?\\s*([0-9,]+\\.?[0-9]*)",
            "received\\s*(UGX|USh)?\\s*([0-9,]+\\.?[0-9]*)",
            "sent\\s*(UGX|USh)?\\s*([0-9,]+\\.?[0-9]*)",
            "withdraw\\s*(UGX|USh)?\\s*([0-9,]+\\.?[0-9]*)",
            "deposit\\s*(UGX|USh)?\\s*([0-9,]+\\.?[0-9]*)",
            // Support for amounts with "UGX" or "USh" prefix
            "(UGX|USh)([0-9,]+\\.?[0-9]*)",
            // Support for bare amounts in context (more restrictive)
            "(?:paid|sent|received|withdraw|deposit|amount|balance)\\s*:?\\s*([0-9,]+\\.?[0-9]*)",
        )

        for (pattern in patterns) {
            val regex = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE)
            if (regex.matcher(body).find()) {
                return pattern
            }
        }

        // More restrictive fallback pattern - only amounts with currency context
        return "(?:UGX|USh|amount|paid|sent|received)\\s*:?\\s*([0-9,]+\\.?[0-9]*)"
    }

    private fun findRecipientPattern(body: String): String? {
        val patterns = listOf(
            "to\\s+([A-Za-z\\s]+)",
            "paid\\s+to\\s+([A-Za-z\\s]+)",
            "sent\\s+to\\s+([A-Za-z\\s]+)"
        )

        for (pattern in patterns) {
            val regex = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE)
            if (regex.matcher(body).find()) {
                return pattern
            }
        }
        return null
    }

    private fun findSourcePattern(body: String): String? {
        val patterns = listOf(
            "from\\s+([A-Za-z\\s]+)",
            "via\\s+([A-Za-z\\s]+)",
            "using\\s+([A-Za-z\\s]+)"
        )

        for (pattern in patterns) {
            val regex = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE)
            if (regex.matcher(body).find()) {
                return pattern
            }
        }
        return null
    }

    // Removed scanAllSmsMessages() and duplicate helper functions
    // All SMS parsing is now handled by DashboardRepository.parseAndSaveSmsTransactions()
    // This simplifies the architecture and eliminates duplicate code

    fun addTrackedApp(app: TrackedApp) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                onboardingDao.insertTrackedApp(app)

                // Scan usage stats for this app
                scanAppUsageStats(listOf(app.packageName))

                // Update onboarding state
                val currentState = onboardingDao.getOnboardingState() ?: OnboardingState()
                onboardingDao.updateOnboardingState(
                    currentState.copy(appsSelected = true)
                )
            }
        }
    }

    private suspend fun scanAppUsageStats(packageNames: List<String>) {
        val context = getApplication<Application>()
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        // Scan last 7 days of usage
        val endTime = System.currentTimeMillis()
        val startTime = endTime - TimeUnit.DAYS.toMillis(7)

        try {
            val usageStatsList = usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                startTime,
                endTime
            )

            // Data will be processed by AppUsageService.collectAndSaveUsageAnalytics() on next sync
        } catch (e: Exception) {
            // Handle permission or other errors
        }
    }

    fun addTrackedFolder(folder: TrackedFolder) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                onboardingDao.insertTrackedFolder(folder)

                // Scan this folder for historical data
                scanFolderImages(folder.folderPath)

                // Update onboarding state
                val currentState = onboardingDao.getOnboardingState() ?: OnboardingState()
                onboardingDao.updateOnboardingState(
                    currentState.copy(foldersSelected = true)
                )
            }
        }
    }

    private suspend fun scanFolderImages(folderPath: String) {
        val context = getApplication<Application>()

        try {
            val projection = arrayOf(
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.DATA
            )

            val cursor = context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Images.Media.DATA} LIKE ?",
                arrayOf("$folderPath%"),
                null
            )

            cursor?.use {
                val dateIndex = it.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val dataIndex = it.getColumnIndex(MediaStore.Images.Media.DATA)

                val imageCounts = mutableMapOf<String, Int>()

                while (it.moveToNext()) {
                    val dateAdded = it.getLong(dateIndex) * 1000 // Convert to milliseconds
                    val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        .format(Date(dateAdded))

                    imageCounts[date] = imageCounts.getOrDefault(date, 0) + 1
                }

                // Save daily counts
                imageCounts.forEach { (date, count) ->
                    try {
                        dailyImageCountDao.insertDailyImageCount(
                            DailyImageCount(
                                date = date,
                                count = count,
                                timestamp = System.currentTimeMillis(),
                                lastScanTimestamp = System.currentTimeMillis()
                            )
                        )
                    } catch (e: Exception) {
                        // Handle duplicates by updating existing counts
                        val existing = dailyImageCountDao.getDailyImageCount(date) ?: 0
                        dailyImageCountDao.insertDailyImageCount(
                            DailyImageCount(
                                date = date,
                                count = existing + count,
                                timestamp = System.currentTimeMillis(),
                                lastScanTimestamp = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            // Handle permission or other errors
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val currentState = onboardingDao.getOnboardingState() ?: OnboardingState()
                onboardingDao.updateOnboardingState(
                    currentState.copy(
                        isCompleted = true,
                        lastUpdated = System.currentTimeMillis()
                    )
                )

                // Trigger initial data processing with user's selections
                dashboardRepository.refreshAllData()
            }
        }
    }

    suspend fun isOnboardingComplete(): Boolean {
        return withContext(Dispatchers.IO) {
            onboardingDao.getOnboardingState()?.isCompleted ?: false
        }
    }
}