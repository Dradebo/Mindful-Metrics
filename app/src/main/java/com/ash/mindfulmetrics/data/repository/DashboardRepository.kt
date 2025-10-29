package com.ash.mindfulmetrics.data.repository

import android.app.usage.UsageStatsManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.Telephony
import com.ash.mindfulmetrics.data.AppDatabase
import com.ash.mindfulmetrics.data.model.DailyImageCount
import com.ash.mindfulmetrics.data.model.TransactionType
import com.ash.mindfulmetrics.data.model.TransactionDisplay
import com.ash.mindfulmetrics.data.model.AccountType
import com.ash.mindfulmetrics.data.model.SmsTemplate
import com.ash.mindfulmetrics.data.model.TrackedApp
import com.ash.mindfulmetrics.data.model.TrackedFolder
import com.ash.mindfulmetrics.data.service.AccountingService
import com.ash.mindfulmetrics.data.service.AppUsageService
import com.ash.mindfulmetrics.data.service.SmsParserService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DashboardRepository(private val context: Context, private val db: AppDatabase) {

    companion object {
        // Logging control - set to false to reduce log verbosity
        private const val VERBOSE_LOGGING = false
        private const val TAG = "DashboardRepo"
    }

    private val dailyImageCountDao = db.dailyImageCountDao()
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
        appUsageAnalyticsDao = db.appUsageAnalyticsDao(),
        onboardingDao = db.onboardingDao()
    )

    // Initialize SMS parser service for auto-detection
    private val smsParserService = SmsParserService()

    suspend fun refreshAllData() {
        withContext(Dispatchers.IO) {
            // Initialize default accounts if needed
            accountingService.initializeDefaultAccounts()
            // Initialize app categories for enhanced usage tracking
            appUsageService.initializeAppCategories()
            // Initialize default tracking data if onboarding data is missing
            initializeDefaultTrackingDataIfNeeded()
            parseAndSaveSmsTransactions()
            countAndSaveNewImages()
            // Collect enhanced app usage analytics (replaces old trackAndSaveAppUsage)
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
            // Collect enhanced analytics (replaces old trackAndSaveAppUsage)
            appUsageService.collectAndSaveUsageAnalytics()
        }
    }

    private suspend fun parseAndSaveSmsTransactions() {
        // Get SMS templates from onboarding
        val smsTemplates = onboardingDao.getAllSmsTemplates()
        if (smsTemplates.isEmpty()) {
            android.util.Log.w(TAG, "SMS Parsing: No templates configured, skipping")
            return // No templates configured
        }

        android.util.Log.d(TAG, "===== SMS PARSING SESSION START =====")
        android.util.Log.d(TAG, "Configured templates: ${smsTemplates.size}")

        var totalSms = 0
        var financialMsgCount = 0
        var parsedCount = 0
        var failedCount = 0
        var autoDetectSuccessCount = 0
        var templateMatchCount = 0
        var duplicateCount = 0
        val uniqueFinancialSenders = mutableSetOf<String>()
        val sampleFailedMessages = mutableListOf<Triple<String, String, String>>() // sender, body, reason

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
                totalSms++
                val body = it.getString(bodyIndex)
                val timestamp = it.getLong(dateIndex)
                val address = it.getString(addressIndex)

                // Filter out promotional messages first
                if (isPromotionalMessage(body)) continue

                // Check if this looks like a financial message
                val isFinancial = looksLikeFinancialMessage(body)
                if (isFinancial) {
                    financialMsgCount++
                    uniqueFinancialSenders.add(address)
                }

                val bodyPreview = body.take(80).replace("\n", " ") + if (body.length > 80) "..." else ""

                // Only log financial messages in detail if verbose logging enabled
                if (isFinancial && VERBOSE_LOGGING) {
                    android.util.Log.d(TAG, "--- Financial SMS #$financialMsgCount (of $totalSms total) ---")
                    android.util.Log.d(TAG, "Sender: '$address'")
                    android.util.Log.d(TAG, "Body: $bodyPreview")
                }

                // First try auto-detection with new parser
                val parsedTransaction = smsParserService.parseMessage(address, body)
                if (parsedTransaction != null) {
                    if (VERBOSE_LOGGING) {
                        android.util.Log.d(TAG, "✓ Auto-detection SUCCESS")
                        android.util.Log.d(TAG, "  Amount: ${parsedTransaction.amount} UGX")
                        android.util.Log.d(TAG, "  Type: ${parsedTransaction.transactionType}")
                        android.util.Log.d(TAG, "  Category: ${parsedTransaction.category}")
                        android.util.Log.d(TAG, "  Merchant: ${parsedTransaction.merchant}")
                    }

                    // Create unique source transaction ID using body hash to prevent collisions
                    val bodyHash = body.hashCode().toString()
                    val sourceTransactionId = "${address}_${timestamp}_${parsedTransaction.amount}_${bodyHash}"

                    try {
                        // Use accounting service to record transaction
                        // Use categories for accounts, not specific merchants, to prevent fragmentation
                        val wasRecorded = when (parsedTransaction.transactionType) {
                            TransactionType.INCOME -> {
                                accountingService.recordIncomeTransaction(
                                    amount = parsedTransaction.amount,
                                    incomeSource = parsedTransaction.category, // Use category as income account
                                    receivingAccount = "Mobile Money", // Always use standard account for asset
                                    description = parsedTransaction.description + (parsedTransaction.merchant?.let { " from $it" } ?: ""),
                                    transactionDate = timestamp,
                                    sourceTransactionId = sourceTransactionId
                                )
                            }
                            TransactionType.EXPENSE -> {
                                accountingService.recordExpenseTransaction(
                                    amount = parsedTransaction.amount,
                                    expenseCategory = parsedTransaction.category, // Use category as expense account
                                    paymentMethod = "Mobile Money", // Always use standard account for payment
                                    description = parsedTransaction.description + (parsedTransaction.merchant?.let { " - $it" } ?: ""),
                                    transactionDate = timestamp,
                                    sourceTransactionId = sourceTransactionId
                                )
                            }
                            TransactionType.TRANSFER -> {
                                // Skip transfers - not supported by current SMS parsing logic
                                false
                            }
                        }

                        // Journal entry successfully recorded
                        if (wasRecorded) {
                            if (VERBOSE_LOGGING) android.util.Log.d(TAG, "✓ Journal entry recorded successfully")
                            parsedCount++
                            autoDetectSuccessCount++
                        } else {
                            if (VERBOSE_LOGGING) android.util.Log.d(TAG, "⊗ Duplicate transaction (already recorded)")
                            duplicateCount++
                        }
                    } catch (e: Exception) {
                        // Always log errors
                        android.util.Log.e(TAG, "✗ Failed to record: ${e.message}", e)
                        failedCount++
                    }
                    continue // Skip template matching if auto-detection worked
                }

                if (isFinancial && VERBOSE_LOGGING) {
                    android.util.Log.d(TAG, "⊗ Auto-detection FAILED, trying templates...")
                }

                // Fallback to template matching for custom patterns
                var templateMatched = false
                for (template in smsTemplates) {
                    // Use improved sender matching with short code support
                    val senderMatches = isMatchingProvider(address, template.sender)
                    val bodySimilar = isMessageSimilar(body, template.originalMessage)

                    if (senderMatches || bodySimilar) {
                        if (isFinancial && VERBOSE_LOGGING) {
                            android.util.Log.d(TAG, "✓ Template MATCHED: ${template.sender}")
                        }
                        val amount = extractAmountUsingTemplate(body, template.amountPattern)
                        if (amount != null) {
                            if (VERBOSE_LOGGING) {
                                android.util.Log.d(TAG, "  Amount extracted: $amount")
                                android.util.Log.d(TAG, "  Type: ${template.transactionType}")
                            }

                            // Create unique source transaction ID using body hash to prevent collisions
                            val bodyHash = body.hashCode().toString()
                            val sourceTransactionId = "${address}_${timestamp}_${amount}_${bodyHash}"

                            try {
                                // Use accounting service to record transaction based on template type
                                // Use categories for accounts, not specific merchants/sources
                                val wasRecorded = when (template.transactionType) {
                                    TransactionType.INCOME -> {
                                        val incomeSource = template.defaultCreditAccount ?: "Other Income"
                                        accountingService.recordIncomeTransaction(
                                            amount = amount,
                                            incomeSource = incomeSource,
                                            receivingAccount = "Mobile Money", // Always use standard account
                                            description = extractDescription(body, template),
                                            transactionDate = timestamp,
                                            sourceTransactionId = sourceTransactionId
                                        )
                                    }
                                    TransactionType.EXPENSE -> {
                                        val expenseCategory = template.defaultDebitAccount ?: "Other"
                                        accountingService.recordExpenseTransaction(
                                            amount = amount,
                                            expenseCategory = expenseCategory,
                                            paymentMethod = "Mobile Money", // Always use standard account
                                            description = extractDescription(body, template),
                                            transactionDate = timestamp,
                                            sourceTransactionId = sourceTransactionId
                                        )
                                    }
                                    TransactionType.TRANSFER -> {
                                        // Skip transfers - not supported by current SMS parsing logic
                                        false
                                    }
                                }

                                // Journal entry successfully recorded from template
                                if (wasRecorded) {
                                    if (VERBOSE_LOGGING) android.util.Log.d(TAG, "✓ Journal entry recorded from template")
                                    parsedCount++
                                    templateMatchCount++
                                    templateMatched = true
                                } else {
                                    if (VERBOSE_LOGGING) android.util.Log.d(TAG, "⊗ Duplicate transaction (already recorded)")
                                    duplicateCount++
                                    templateMatched = true
                                }

                                break // Found a match, stop checking other templates
                            } catch (e: Exception) {
                                // Always log errors
                                android.util.Log.e(TAG, "✗ Failed to record (template): ${e.message}", e)
                                failedCount++
                            }
                        } else {
                            // Amount extraction failed
                            if (isFinancial && sampleFailedMessages.size < 10) {
                                sampleFailedMessages.add(Triple(address, bodyPreview, "Template matched but amount extraction failed"))
                            }
                        }
                        break // Stop checking other templates
                    }
                }

                if (!templateMatched && isFinancial) {
                    failedCount++
                    if (sampleFailedMessages.size < 10) {
                        sampleFailedMessages.add(Triple(address, bodyPreview, "No auto-detection or template match"))
                    }
                }
            }
        }

        // Print final summary (always show summary)
        android.util.Log.d(TAG, "")
        android.util.Log.d(TAG, "===== SMS PARSING SESSION COMPLETE =====")
        android.util.Log.d(TAG, "Total SMS scanned: $totalSms")
        android.util.Log.d(TAG, "Financial messages detected: $financialMsgCount")
        android.util.Log.d(TAG, "")
        android.util.Log.d(TAG, "Successfully parsed: $parsedCount")
        android.util.Log.d(TAG, "  - Via auto-detection: $autoDetectSuccessCount")
        android.util.Log.d(TAG, "  - Via template matching: $templateMatchCount")
        android.util.Log.d(TAG, "Duplicates skipped: $duplicateCount")
        android.util.Log.d(TAG, "Failed financial messages: $failedCount")

        val successRate = if (financialMsgCount > 0) {
            "%.1f".format((parsedCount.toFloat() / financialMsgCount) * 100)
        } else "0.0"
        android.util.Log.d(TAG, "Success rate: $successRate% (of financial messages)")
        android.util.Log.d(TAG, "")

        // Show unique financial senders (verbose mode only)
        if (VERBOSE_LOGGING) {
            android.util.Log.d(TAG, "Unique financial senders (${uniqueFinancialSenders.size}):")
            uniqueFinancialSenders.sorted().forEach { sender ->
                android.util.Log.d(TAG, "  - $sender")
            }
            android.util.Log.d(TAG, "")
        }

        // Show sample failed messages (always show to help debugging)
        if (sampleFailedMessages.isNotEmpty()) {
            android.util.Log.d(TAG, "Sample failed messages (showing ${sampleFailedMessages.size}):")
            sampleFailedMessages.forEachIndexed { index, (sender, body, reason) ->
                android.util.Log.d(TAG, "  ${index + 1}. Sender: '$sender'")
                android.util.Log.d(TAG, "     Body: $body")
                android.util.Log.d(TAG, "     Reason: $reason")
            }
        }
        android.util.Log.d(TAG, "========================================")
    }

    private fun extractAmountWithFallback(body: String, primaryPattern: String?): Double? {
        // Try primary pattern first
        primaryPattern?.let { pattern ->
            extractAmountUsingPattern(body, pattern)?.let { return it }
        }

        // Fallback patterns for common UGX/USh formats
        val fallbackPatterns = listOf(
            "UGX\\s*([\\d,]+\\.?\\d*)",      // UGX 30,000 or UGX30000.00
            "USh\\s*([\\d,]+\\.?\\d*)",      // USh 30,000
            "([\\d,]+)\\s*UGX",              // 30,000 UGX or 30000 UGX
            "UGX([\\d,]+)",                  // UGX30000 (no space)
            "Ksh\\s*([\\d,]+\\.?\\d*)",      // Ksh (MPESA format)
            "([\\d,]+\\.\\d{2})\\s*transaction" // Amount before "transaction" word
        )

        for (pattern in fallbackPatterns) {
            extractAmountUsingPattern(body, pattern)?.let { return it }
        }

        return null
    }

    private fun extractAmountUsingPattern(body: String, pattern: String): Double? {
        try {
            val regex = java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.CASE_INSENSITIVE)
            val matcher = regex.matcher(body)
            if (matcher.find()) {
                // Try to extract amount from groups
                for (i in matcher.groupCount() downTo 1) {
                    val group = matcher.group(i)
                    val cleanedAmount = group?.replace(",", "")?.replace(" ", "")
                    val amount = cleanedAmount?.toDoubleOrNull()
                    if (amount != null && amount > 0) {
                        return amount
                    }
                }
            }
        } catch (e: Exception) {
            // Silently handle regex errors
        }
        return null
    }

    // Deprecated: Use extractAmountWithFallback instead
    private fun extractAmountUsingTemplate(body: String, pattern: String?): Double? {
        return extractAmountWithFallback(body, pattern)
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

    private fun looksLikeFinancialMessage(body: String): Boolean {
        val financialKeywords = listOf(
            "ugx", "ush", "ksh", // Currency
            "withdrawn", "paid", "sent", "received", "deposit", "cash", // Transaction types
            "balance", "bal", "fee", "charge", "tax", // Financial terms
            "tid", "transaction id", "ref", // Transaction identifiers
            "mobile money", "mtn", "airtel", "bank", "momo" // Providers
        )

        val bodyLower = body.lowercase()
        return financialKeywords.any { bodyLower.contains(it) }
    }

    private fun isPromotionalMessage(body: String): Boolean {
        val lower = body.lowercase()
        val promoKeywords = listOf(
            // OTP and verification codes
            "enter the following code", "otp", "verification code", "login code",
            "please enter", "security code", "confirm your",
            // Promotional offers
            "free mb", "free data", "data bonus", "bonus loaded",
            "borrow up to", "loan of up to", "you can borrow",
            "win ", "you've won", "prize", "offer", "% off",
            "download", "invite", "dial *", "spin & win",
            "do you want", "would you like", "get free",
            // Card promotions
            "global pay card", "why carry a card", "digital card",
            "card is digital"
        )

        if (promoKeywords.any { lower.contains(it) }) return true

        // Data promos without currency = promotional
        val hasData = lower.contains("mb") || lower.contains("gb")
        val hasCurrency = lower.contains("ugx") || lower.contains("ush")
        return hasData && !hasCurrency
    }

    private fun isMatchingProvider(actualSender: String, templateSender: String): Boolean {
        val senderLower = actualSender.lowercase()
        val templateLower = templateSender.lowercase()

        // Financial senders must match exactly or use known aliases
        val financialAliases = mapOf(
            "mtnmobmoney" to listOf("mtnmobmoney", "mtnmomo", "166"),
            "airtelmoney" to listOf("airtelmoney", "185", "188"),
            "stanchart" to listOf("stanchart", "scb", "standard chartered", "standard")
        )

        // Check if template is a known financial sender
        financialAliases[templateLower]?.let { aliases ->
            return aliases.any { senderLower == it }
        }

        // Exact match for other senders
        return senderLower == templateLower
    }

    private fun isMessageSimilar(body: String, templateMessage: String): Boolean {
        val templateWords = templateMessage.lowercase().split("\\s+".toRegex())
        val bodyWords = body.lowercase().split("\\s+".toRegex())

        val commonWords = templateWords.intersect(bodyWords.toSet())
        return commonWords.size >= templateWords.size * 0.3 // 30% similarity threshold
    }

    // Note: determineTransactionType() removed - TransactionType is determined by:
    // 1. SmsParserService auto-detection based on message content
    // 2. SmsTemplate.transactionType configuration during onboarding

    private suspend fun countAndSaveNewImages() {
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val startOfTodayTimestamp = getStartOfTodayTimestamp()
        val currentTimestamp = System.currentTimeMillis()

        // Always count ALL images from start of today (not incremental)
        val totalCountToday = getAllImagesFromStartOfToday(startOfTodayTimestamp)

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

    /**
     * Helper function to check if an image is in a specific folder
     * Uses proper path comparison instead of simple contains()
     */
    private fun isImageInFolder(imagePath: String, folderPath: String): Boolean {
        // Normalize paths for comparison
        val normalizedImagePath = imagePath.replace("\\", "/").lowercase()
        val normalizedFolderPath = folderPath.replace("\\", "/").lowercase()

        // Check if image path contains the folder path as a directory component
        // e.g., "/storage/emulated/0/DCIM/Instagram/photo.jpg" contains "/DCIM/Instagram"
        return normalizedImagePath.contains("/$normalizedFolderPath/") ||
               normalizedImagePath.endsWith("/$normalizedFolderPath") ||
               normalizedImagePath.contains("$normalizedFolderPath/")
    }

    private suspend fun getAllImagesFromStartOfToday(startOfTodayTimestamp: Long): Int = withContext(Dispatchers.IO) {
        // Get tracked folders from onboarding
        val trackedFolders = onboardingDao.getAllTrackedFolders()
        if (trackedFolders.isEmpty()) {
            return@withContext 0 // No folders configured
        }

        val targetFolders = trackedFolders.map { it.folderPath }
        val folderCounts = mutableMapOf<String, Int>()
        targetFolders.forEach { folderCounts[it] = 0 }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_ADDED
        )

        var totalImageCount = 0
        val imageUri: Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        // Convert timestamp to seconds (MediaStore uses seconds, not milliseconds)
        val startOfTodaySeconds = startOfTodayTimestamp / 1000

        val cursor: Cursor? = try {
            context.contentResolver.query(
                imageUri,
                projection,
                "${MediaStore.Images.Media.DATE_ADDED} >= ?",
                arrayOf(startOfTodaySeconds.toString()),
                null
            )
        } catch (e: Exception) {
            android.util.Log.e("DashboardRepository", "Error querying images", e)
            null
        }

        cursor?.use {
            val dataIndex = it.getColumnIndex(MediaStore.Images.Media.DATA)
            val dateAddedIndex = it.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)

            while (it.moveToNext()) {
                val imagePath = it.getString(dataIndex) ?: continue

                // Check if image is in one of our target folders using proper path matching
                var imageCountedInAnyFolder = false
                targetFolders.forEach { folder ->
                    if (isImageInFolder(imagePath, folder)) {
                        if (!imageCountedInAnyFolder) {
                            totalImageCount++
                            imageCountedInAnyFolder = true
                        }
                        folderCounts[folder] = (folderCounts[folder] ?: 0) + 1
                    }
                }
            }
        }

        // Save folder-specific counts
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val folderImageCountDao = db.folderImageCountDao()
        trackedFolders.forEach { trackedFolder ->
            val count = folderCounts[trackedFolder.folderPath] ?: 0
            try {
                folderImageCountDao.insertFolderImageCount(
                    com.ash.mindfulmetrics.data.model.FolderImageCount(
                        date = todayDate,
                        folderPath = trackedFolder.folderPath,
                        folderName = trackedFolder.displayName,
                        count = count
                    )
                )
            } catch (e: Exception) {
                // Ignore duplicates or update existing
                android.util.Log.d("DashboardRepository", "Folder count entry for ${trackedFolder.displayName}: $count")
            }
        }

        return@withContext totalImageCount
    }

    // App usage tracking now handled entirely by AppUsageService

    // Use AccountingService for financial data (simplified)
    suspend fun getTodayFinancials() = getSimpleFinancialsForToday()
    suspend fun getWeekFinancials() = getSimpleFinancialsForThisWeek()

    suspend fun getDailyImageCountToday(): Int? {
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        return dailyImageCountDao.getDailyImageCount(todayDate)
    }

    // Use AppUsageService for app usage data (queries database for AppUsageAnalytics)
    suspend fun getTodayAppUsage(): List<com.ash.mindfulmetrics.data.model.AppUsageAnalytics> {
        val todayDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        return db.appUsageAnalyticsDao().getUsageAnalyticsForDate(todayDate)
    }

    // New accounting methods using double-entry bookkeeping
    suspend fun getBalanceSheet() = accountingService.getBalanceSheet()

    // Simplified transaction summary methods (replacing complex IncomeStatement)
    suspend fun getSimpleFinancialsForToday(): com.ash.mindfulmetrics.data.service.TransactionSummary {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = System.currentTimeMillis()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = calendar.timeInMillis
        val endOfDay = System.currentTimeMillis()

        return accountingService.getSimpleTransactionSummary(startOfDay, endOfDay)
    }

    suspend fun getSimpleFinancialsForThisWeek(): com.ash.mindfulmetrics.data.service.TransactionSummary {
        val calendar = Calendar.getInstance()
        calendar.firstDayOfWeek = Calendar.MONDAY
        calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfWeek = calendar.timeInMillis
        val endOfWeek = System.currentTimeMillis()

        return accountingService.getSimpleTransactionSummary(startOfWeek, endOfWeek)
    }

    suspend fun getSimpleFinancialsForThisMonth(): com.ash.mindfulmetrics.data.service.TransactionSummary {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfMonth = calendar.timeInMillis
        val endOfMonth = System.currentTimeMillis()

        return accountingService.getSimpleTransactionSummary(startOfMonth, endOfMonth)
    }

    // Keep complex IncomeStatement methods for detailed analysis screens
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

    suspend fun getIncomeStatementForThisMonth(): com.ash.mindfulmetrics.data.service.IncomeStatement {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfMonth = calendar.timeInMillis
        val endOfMonth = System.currentTimeMillis()

        return accountingService.getIncomeStatement(startOfMonth, endOfMonth)
    }

    suspend fun getAccountBalance(accountName: String) =
        accountingService.getAccountBalance(accountName)

    suspend fun getExpenseRecipientsForToday(): List<com.ash.mindfulmetrics.data.service.RecipientBreakdown> {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = calendar.timeInMillis
        val endOfDay = System.currentTimeMillis()
        return accountingService.getExpenseRecipients(startOfDay, endOfDay)
    }

    suspend fun getExpenseRecipientsForThisWeek(): List<com.ash.mindfulmetrics.data.service.RecipientBreakdown> {
        val calendar = Calendar.getInstance()
        calendar.firstDayOfWeek = Calendar.MONDAY
        calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfWeek = calendar.timeInMillis
        val endOfWeek = System.currentTimeMillis()
        return accountingService.getExpenseRecipients(startOfWeek, endOfWeek)
    }

    suspend fun getIncomeSourcesForToday(): List<com.ash.mindfulmetrics.data.service.IncomeSourceBreakdown> {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = calendar.timeInMillis
        val endOfDay = System.currentTimeMillis()
        return accountingService.getIncomeSources(startOfDay, endOfDay)
    }

    suspend fun getIncomeSourcesForThisWeek(): List<com.ash.mindfulmetrics.data.service.IncomeSourceBreakdown> {
        val calendar = Calendar.getInstance()
        calendar.firstDayOfWeek = Calendar.MONDAY
        calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfWeek = calendar.timeInMillis
        val endOfWeek = System.currentTimeMillis()
        return accountingService.getIncomeSources(startOfWeek, endOfWeek)
    }

    // Get spending distribution for graphs (real data, not simulated)
    suspend fun getDailySpendingByHour(): List<Double> {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = calendar.timeInMillis

        val entries = db.journalEntryDao().getJournalEntriesForPeriod(startOfDay, System.currentTimeMillis())

        // Group by hour (0-23)
        val spendingByHour = MutableList(24) { 0.0 }

        entries.forEach { entry: com.ash.mindfulmetrics.data.model.JournalEntry ->
            val debitAccount = db.accountDao().getAccountById(entry.debitAccountId)
            if (debitAccount?.accountType == com.ash.mindfulmetrics.data.model.AccountType.EXPENSE) {
                val hour = Calendar.getInstance().apply { timeInMillis = entry.transactionDate }.get(Calendar.HOUR_OF_DAY)
                spendingByHour[hour] += entry.amount
            }
        }

        return spendingByHour
    }

    suspend fun getWeeklySpendingByDay(): List<Double> {
        val calendar = Calendar.getInstance()
        calendar.firstDayOfWeek = Calendar.MONDAY
        calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfWeek = calendar.timeInMillis

        val entries = db.journalEntryDao().getJournalEntriesForPeriod(startOfWeek, System.currentTimeMillis())

        // Group by day of week (0-6, Monday to Sunday)
        val spendingByDay = MutableList(7) { 0.0 }

        entries.forEach { entry: com.ash.mindfulmetrics.data.model.JournalEntry ->
            val debitAccount = db.accountDao().getAccountById(entry.debitAccountId)
            if (debitAccount?.accountType == com.ash.mindfulmetrics.data.model.AccountType.EXPENSE) {
                val entryCalendar = Calendar.getInstance().apply {
                    timeInMillis = entry.transactionDate
                    firstDayOfWeek = Calendar.MONDAY
                }
                val dayOfWeek = entryCalendar.get(Calendar.DAY_OF_WEEK)
                // Convert to 0-6 (Monday=0, Sunday=6)
                val dayIndex = if (dayOfWeek == Calendar.SUNDAY) 6 else dayOfWeek - Calendar.MONDAY
                spendingByDay[dayIndex] += entry.amount
            }
        }

        return spendingByDay
    }

    suspend fun getMonthlySpendingByDay(): List<Double> {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfMonth = calendar.timeInMillis
        val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)

        val entries = db.journalEntryDao().getJournalEntriesForPeriod(startOfMonth, System.currentTimeMillis())

        // Group by day of month (0 to daysInMonth-1)
        val spendingByDay = MutableList(daysInMonth) { 0.0 }

        entries.forEach { entry: com.ash.mindfulmetrics.data.model.JournalEntry ->
            val debitAccount = db.accountDao().getAccountById(entry.debitAccountId)
            if (debitAccount?.accountType == com.ash.mindfulmetrics.data.model.AccountType.EXPENSE) {
                val dayOfMonth = Calendar.getInstance().apply { timeInMillis = entry.transactionDate }.get(Calendar.DAY_OF_MONTH)
                spendingByDay[dayOfMonth - 1] += entry.amount
            }
        }

        return spendingByDay
    }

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

    // Initialize default tracking data if onboarding data is missing
    private suspend fun initializeDefaultTrackingDataIfNeeded() {
        // Check if we have any tracking data
        val smsTemplates = onboardingDao.getAllSmsTemplates()
        val trackedApps = onboardingDao.getAllTrackedApps()
        val trackedFolders = onboardingDao.getAllTrackedFolders()

        // If all tracking lists are empty, initialize with defaults
        if (smsTemplates.isEmpty() && trackedApps.isEmpty() && trackedFolders.isEmpty()) {
            // Initialize default SMS template for MPESA
            onboardingDao.insertSmsTemplate(
                SmsTemplate(
                    originalMessage = "Confirmed. Ksh100.00 sent to JOHN DOE 0712345678. Transaction cost, Ksh0.00. Account balance is Ksh2,500.00",
                    sender = "MPESA",
                    amountPattern = """Ksh([\d,]+\.\d{2})""",
                    recipientPattern = """sent to ([^0-9]+)""",
                    sourcePattern = null,
                    balancePattern = """Account balance is Ksh([\d,]+\.\d{2})""",
                    transactionType = TransactionType.EXPENSE,
                    defaultDebitAccount = "Mobile Money",
                    defaultCreditAccount = "General Expenses",
                    isActive = true
                )
            )

            // Initialize default tracked apps
            val defaultApps = listOf(
                "com.whatsapp" to "WhatsApp",
                "com.instagram.android" to "Instagram",
                "com.facebook.katana" to "Facebook",
                "com.twitter.android" to "Twitter",
                "com.google.android.youtube" to "YouTube",
                "com.spotify.music" to "Spotify",
                "com.netflix.mediaclient" to "Netflix",
                "com.android.chrome" to "Chrome",
                "com.microsoft.office.outlook" to "Outlook",
                "com.slack" to "Slack"
            )

            defaultApps.forEach { (packageName, appName) ->
                onboardingDao.insertTrackedApp(
                    TrackedApp(
                        packageName = packageName,
                        appName = appName,
                        isSelected = true
                    )
                )
            }

            // Initialize default tracked folders
            val defaultFolders = listOf(
                "/Pictures/Instagram" to "Instagram",
                "/Pictures/Screenshots" to "Screenshots",
                "/Download" to "Downloads",
                "/Pictures/WhatsApp Images" to "WhatsApp Images",
                "/DCIM/Camera" to "Camera"
            )

            defaultFolders.forEach { (path, displayName) ->
                onboardingDao.insertTrackedFolder(
                    TrackedFolder(
                        folderPath = path,
                        displayName = displayName,
                        isSelected = true
                    )
                )
            }
        }
    }

    // Get transactions for display with account details
    suspend fun getTransactionsForPeriod(startDate: Long, endDate: Long): List<TransactionDisplay> {
        val journalEntries = db.journalEntryDao().getJournalEntriesForPeriod(startDate, endDate)

        return journalEntries.mapNotNull { entry ->
            val debitAccount = db.accountDao().getAccountById(entry.debitAccountId)
            val creditAccount = db.accountDao().getAccountById(entry.creditAccountId)

            if (debitAccount != null && creditAccount != null) {
                // Determine transaction type based on account types
                val transactionType = when {
                    debitAccount.accountType == AccountType.EXPENSE ->
                        TransactionType.EXPENSE
                    creditAccount.accountType == AccountType.INCOME ->
                        TransactionType.INCOME
                    else ->
                        TransactionType.TRANSFER
                }

                TransactionDisplay(
                    id = entry.id,
                    amount = entry.amount,
                    description = entry.description,
                    transactionDate = entry.transactionDate,
                    transactionType = transactionType,
                    debitAccountName = debitAccount.name,
                    creditAccountName = creditAccount.name,
                    sourceTransactionId = entry.sourceTransactionId
                )
            } else {
                null // Skip entries with missing accounts
            }
        }
    }

}
