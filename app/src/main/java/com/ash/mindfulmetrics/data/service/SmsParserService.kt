package com.ash.mindfulmetrics.data.service

import com.ash.mindfulmetrics.data.model.TransactionType
import com.ash.mindfulmetrics.data.model.TransactionDirection
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.regex.Pattern

/**
 * Represents a successfully parsed SMS transaction.
 * All monetary amounts are stored in cents (Long) to avoid floating-point precision issues.
 */
data class ParsedTransaction(
    val amount: Long,                    // Amount in cents (e.g., 27669.00 UGX = 2766900 cents)
    val currency: String = "UGX",        // Currency code
    val direction: TransactionDirection, // INCOME or EXPENSE (separate from type)
    val transactionType: TransactionType,// PAYMENT, CASH_OUT, CASH_IN, etc.
    val merchant: String,                // Merchant/sender/recipient name (non-nullable)
    val rawMerchantText: String?,        // Original merchant text from SMS before normalization
    val category: String,                // Spending category (Food & Dining, Transportation, etc.)
    val categoryConfidence: Float,       // Confidence score 0.0-1.0 for category assignment
    val transactionId: String,           // TID or ID from SMS (for duplicate detection)
    val transactionTimestamp: Long,      // Actual transaction time from SMS body (Unix timestamp)
    val receivedTimestamp: Long,         // When SMS was received (Unix timestamp)
    val balance: Long?,                  // New balance after transaction (in cents)
    val feeAmount: Long,                 // Transaction fee in cents
    val taxAmount: Long,                 // Tax amount in cents
    val isValid: Boolean,                // Whether transaction passed validation checks
    val isPromotional: Boolean,          // Whether SMS is promotional (should be false for parsed transactions)
    val parseConfidence: Float,          // Confidence score 0.0-1.0 for parsing quality
    val smsBody: String,                 // Full SMS body for debugging and re-parsing
    val description: String              // Human-readable description
)

/**
 * Represents a rejected SMS message that could not be parsed or was filtered out.
 */
data class RejectedSms(
    val reason: String,                  // Why SMS was rejected (PROMOTIONAL, INVALID_FORMAT, etc.)
    val smsBody: String,                 // Full SMS body
    val sender: String,                  // SMS sender
    val receivedTimestamp: Long          // When SMS was received
)

/**
 * Result of parsing an SMS message.
 */
sealed class ParseResult {
    data class Success(val transaction: ParsedTransaction) : ParseResult()
    data class Rejected(val rejection: RejectedSms) : ParseResult()
}

/**
 * SMS Parser Service implementing content-first parsing strategy.
 * Follows the specification from sms_parsing_spec.md
 */
class SmsParserService {

    companion object {
        // PURE promotional keywords (only used when NO transaction context exists)
        // Context-aware: These are checked ONLY if message has no "UGX"/"transaction of" context
        private val PROMOTIONAL_KEYWORDS = setOf(
            // True marketing/promotional (no financial context)
            "you have won",
            "win ugx",       // "Win UGX 100,000!" - promotional, not transaction
            "prize",
            "congratulations",
            "borrow up to",  // "Borrow up to UGX 50,000" - loan offer, not transaction
            "loan offer",
            "% off",
            "discount offer",
            "free bonus",
            "promotion",
            "lucky winner",
            "claim your",
            "limited time offer"
            // REMOVED: "do not share" - too broad, appears in bank disclaimers
            // REMOVED: "get 500mbs" - might appear in bundle purchase confirmations
            // REMOVED: OTP keywords - now handled by context-aware detection in isPromotionalSMS()
        )

        // Merchant categorization mappings (Section 5.2 of spec)
        private val FOOD_MERCHANTS = setOf(
            "joy bar", "bar & liquor", "restaurant", "cafe", "pizza",
            "brunch", "lunch", "dinner", "takeout", "starbucks", "chicken",
            "kfc", "dominos", "uber eats", "food", "supermarket", "shoprite",
            "nakumatt", "carrefour", "jumia food", "glovo", "burger", "bakery"
        )

        private val TRANSPORT_MERCHANTS = setOf(
            "uber", "grab", "bolt", "taxi", "bus", "fuel", "petrol", "diesel",
            "station", "car", "vehicle", "parking", "train", "airline",
            "stabex", "quality petroleum"
        )

        private val ENTERTAINMENT_MERCHANTS = setOf(
            "netflix", "spotify", "disney+", "youtube", "gaming", "game",
            "cinema", "movie", "concert", "theater", "beer", "premium subscription",
            "claude ai", "google youtube", "openai", "chatgpt", "midjourney",
            "anthropic", "prime video", "showmax", "dstv", "gotv"
        )

        private val UTILITIES_MERCHANTS = setOf(
            "uganda electricity", "umeme", "water", "internet", "phone",
            "telecom", "mtn", "airtel", "mobile money", "bundle", "data"
        )

        private val HEALTHCARE_MERCHANTS = setOf(
            "hospital", "clinic", "doctor", "pharmacy", "medical",
            "health", "marie stopes", "dental", "medicine", "surgery"
        )

        private val SHOPPING_MERCHANTS = setOf(
            "shop", "store", "mall", "market", "amazon", "online",
            "purchase", "hypermarket", "majid al futtaim"
        )

        // Amount extraction patterns (Section 2.1)
        private val AMOUNT_PATTERNS = listOf(
            Pattern.compile("UGX\\s+([\\d,]+\\.?\\d*)"),              // UGX 27669.00
            Pattern.compile("USh\\s+([\\d,]+\\.?\\d*)"),              // USh 27669.00
            Pattern.compile("([\\d,]+\\.?\\d*)\\s+UGX", Pattern.CASE_INSENSITIVE), // 27669 UGX
            Pattern.compile("([\\d,]+\\.?\\d*)(?=\\s|\\.|$)")         // Standalone number
        )

        // Date/time extraction patterns (Section 6.2)
        private val DATE_TIME_PATTERN_1 = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})\\s+(\\d{1,2}:\\d{2}(?::\\d{2})?)")
        private val DATE_TIME_PATTERN_2 = Pattern.compile("(\\d{1,2})\\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\\s+(\\d{4})\\s+(\\d{1,2}:\\d{2})")
        private val DATE_TIME_PATTERN_3 = Pattern.compile("(\\d{1,2})-(January|February|March|April|May|June|July|August|September|October|November|December)-(\\d{4})\\s+(\\d{1,2}:\\d{2})")

        // Transaction ID patterns
        private val TRANSACTION_ID_PATTERNS = listOf(
            Pattern.compile("TID\\s+(\\d+)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("ID[:\\s]+(\\d+)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("ref\\.?\\s+(\\d+)", Pattern.CASE_INSENSITIVE)
        )

        // Fee and tax patterns
        private val FEE_PATTERN = Pattern.compile("Fee[:\\s]+UGX\\s+([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE)
        private val TAX_PATTERN = Pattern.compile("Tax[:\\s]+UGX\\s+([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE)

        // Balance pattern
        private val BALANCE_PATTERNS = listOf(
            Pattern.compile("balance.*?UGX\\s+([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Bal\\s+UGX\\s+([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("New balance.*?([\\d,]+\\.?\\d*)", Pattern.CASE_INSENSITIVE)
        )

        // Flexible pattern matching for generalization (non-hardcoded)
        // Bank → Mobile Money transfer pattern (handles variations in spacing, capitalization)
        private val BANK_TO_MOMO_PATTERN = Pattern.compile(
            """transaction\s+of\s+.*?\s+to\s+(airtel|mtn|vodafone|tigo)\s*(money|mobile\s*money)?""",
            Pattern.CASE_INSENSITIVE
        )

        // Known financial SMS senders (East Africa) - for sender whitelisting
        private val FINANCIAL_SENDERS = setOf(
            // MTN Mobile Money (Uganda)
            "MTN", "MTNMOMO", "166", "185", "188",
            // Airtel Money (Uganda)
            "AIRTEL", "AIRTELMONEY", "AIRTELWEB", "4100",
            // M-Pesa (Kenya)
            "MPESA", "SAFARICOM", "M-PESA",
            // Banks (Uganda)
            "STANCHART", "STANCHART", "ABSA", "EQUITY",
            "DFCU", "KCB", "CENTENARY", "BARODA", "POSTBANK"
        )
    }

    /**
     * Check if sender is a known financial institution/provider.
     * Quick pre-filter to avoid parsing non-financial SMS.
     */
    private fun isSenderFinancial(sender: String): Boolean {
        val normalized = sender.uppercase().replace(Regex("[^A-Z0-9]"), "")
        return FINANCIAL_SENDERS.any {
            normalized.contains(it.uppercase().replace(Regex("[^A-Z0-9]"), ""))
        }
    }

    /**
     * Parse an SMS message into a transaction or rejection.
     * Implements the decision tree from Section 3 of the spec.
     */
    fun parseMessage(sender: String, messageBody: String, receivedTimestamp: Long): ParseResult {
        // Step 0: Quick rejection for non-financial senders (performance optimization)
        if (!isSenderFinancial(sender)) {
            return ParseResult.Rejected(
                RejectedSms(
                    reason = "NON_FINANCIAL_SENDER",
                    smsBody = messageBody,
                    sender = sender,
                    receivedTimestamp = receivedTimestamp
                )
            )
        }

        // Step 1: Check for promotional keywords (Section 3.1)
        if (isPromotionalSMS(messageBody)) {
            return ParseResult.Rejected(
                RejectedSms(
                    reason = "PROMOTIONAL",
                    smsBody = messageBody,
                    sender = sender,
                    receivedTimestamp = receivedTimestamp
                )
            )
        }

        // Step 2: Detect transaction type (content-first approach)
        val transactionType = detectTransactionType(messageBody)
        if (transactionType == TransactionType.UNKNOWN) {
            return ParseResult.Rejected(
                RejectedSms(
                    reason = "NO_TRANSACTION_TYPE",
                    smsBody = messageBody,
                    sender = sender,
                    receivedTimestamp = receivedTimestamp
                )
            )
        }

        // Step 3: Extract amount
        val amount = extractAmount(messageBody)
        if (amount == null) {
            return ParseResult.Rejected(
                RejectedSms(
                    reason = "NO_AMOUNT",
                    smsBody = messageBody,
                    sender = sender,
                    receivedTimestamp = receivedTimestamp
                )
            )
        }

        // Step 4: Extract transaction timestamp from SMS body (Section 6.2)
        val transactionTimestamp = extractTimestamp(messageBody) ?: receivedTimestamp

        // Step 5: Extract transaction ID (for duplicate detection)
        val transactionId = extractTransactionId(messageBody) ?: generateFallbackId(messageBody, receivedTimestamp)

        // Step 6: Extract merchant/recipient
        val (merchant, rawMerchant) = extractMerchant(messageBody, transactionType)

        // Step 7: Determine direction (Section 4)
        val direction = determineDirection(messageBody, transactionType)

        // Step 8: Extract reason/reference
        val reason = extractReason(messageBody)

        // Step 9: Categorize transaction (Section 5)
        val (category, confidence) = categorizeTransaction(merchant, transactionType, reason)

        // Step 10: Extract fees and taxes
        val feeAmount = extractFee(messageBody)
        val taxAmount = extractTax(messageBody)

        // Step 11: Extract balance
        val balance = extractBalance(messageBody)

        // Step 12: Generate description
        val description = generateDescription(transactionType, merchant, amount)

        // Create parsed transaction
        val transaction = ParsedTransaction(
            amount = amount,
            currency = "UGX",
            direction = direction,
            transactionType = transactionType,
            merchant = merchant,
            rawMerchantText = rawMerchant,
            category = category,
            categoryConfidence = confidence,
            transactionId = transactionId,
            transactionTimestamp = transactionTimestamp,
            receivedTimestamp = receivedTimestamp,
            balance = balance,
            feeAmount = feeAmount,
            taxAmount = taxAmount,
            isValid = true,
            isPromotional = false,
            parseConfidence = calculateParseConfidence(transactionType, merchant, transactionTimestamp != receivedTimestamp),
            smsBody = messageBody,
            description = description
        )

        return ParseResult.Success(transaction)
    }

    /**
     * Context-aware helper: Check if SMS describes a completed transaction
     */
    private fun isCompletedTransaction(sms: String): Boolean {
        val lowerSms = sms.lowercase()
        return lowerSms.contains("processed successfully") ||
               lowerSms.contains("has been confirmed") ||
               lowerSms.contains("transaction completed") ||
               // Past tense verbs indicate completion
               lowerSms.contains("you have paid") ||
               lowerSms.contains("you have received") ||
               lowerSms.contains("you have sent") ||
               lowerSms.contains("you have withdrawn")
    }

    /**
     * Context-aware helper: Check if SMS is initiation/pending (NOT completed)
     */
    private fun isInitiatedTransaction(sms: String): Boolean {
        val lowerSms = sms.lowercase()
        return lowerSms.contains("initiated") ||
               lowerSms.contains("pending approval") ||
               lowerSms.contains("awaiting confirmation")
    }

    /**
     * Context-aware promotional detection (replaces simple keyword matching)
     * Uses context clues to distinguish promotional vs transactional messages
     */
    private fun isPromotionalSMS(sms: String): Boolean {
        val lowerSms = sms.lowercase()

        // Context 1: OTP/Verification messages (need BOTH security + verification indicators)
        val hasOtpIndicator = lowerSms.contains("otp") ||
                              lowerSms.contains("verification code") ||
                              lowerSms.contains("one time password")
        val hasSecurityWarning = lowerSms.contains("do not share") ||
                                lowerSms.contains("never ask for") ||
                                lowerSms.contains("airtel will never")

        if (hasOtpIndicator && hasSecurityWarning) {
            return true  // OTP message - not a transaction
        }

        // Context 2: Withdrawal Initiation (NOT completion)
        // "Withdrawal initiated" + "Secret Code" = code generation, not actual withdrawal
        val hasWithdrawalInitiation = lowerSms.contains("withdrawal") &&
                                       lowerSms.contains("initiated")
        val hasSecretCode = lowerSms.contains("secret code:")

        if (hasWithdrawalInitiation && hasSecretCode) {
            return true  // Withdrawal code generation - not a transaction
        }

        // Context 3: Pure promotional keywords (without transaction context)
        val hasPurePromo = PROMOTIONAL_KEYWORDS.any { lowerSms.contains(it) }
        val hasTransactionContext = lowerSms.contains("ugx") ||
                                    lowerSms.contains("ush") ||
                                    lowerSms.contains("transaction of")

        // Only mark as promotional if it has promo keywords AND no transaction context
        if (hasPurePromo && !hasTransactionContext) {
            return true  // Marketing message
        }

        return false
    }

    /**
     * Detect transaction type from SMS content (Section 1.1)
     * Context-aware approach: considers completion status and message context
     */
    private fun detectTransactionType(sms: String): TransactionType {
        val lowerSms = sms.lowercase()

        // FIRST: Reject initiated/pending transactions (not completed)
        if (isInitiatedTransaction(lowerSms)) {
            return TransactionType.UNKNOWN  // Will be filtered as promotional
        }

        return when {
            // BANK → MOBILE MONEY Transfer (Flexible regex pattern)
            // Matches: "transaction of UGX...to Airtel Money", "to MTN", "to Vodafone Money", etc.
            // Handles spacing variations, case insensitivity
            BANK_TO_MOMO_PATTERN.matcher(lowerSms).find() &&
            isCompletedTransaction(lowerSms) ->
                TransactionType.MOMO_TO_BANK

            // VOICE_BUNDLE: Bundle purchases (expanded pattern)
            // Covers both "voice bundle" and "subscribed to...bundle"
            lowerSms.contains("voice bundle") ||
            (lowerSms.contains("subscribed to") && lowerSms.contains("bundle")) ||
            lowerSms.contains("boona bundle") ->
                TransactionType.VOICE_BUNDLE

            // PAYMENT: Bank cards + MTN/Airtel payments (no change needed)
            lowerSms.contains("transaction was made") ||  // Bank card purchases
            lowerSms.contains("you have paid") ||
            lowerSms.contains("paid.tid") ->
                TransactionType.PAYMENT

            // CASH_OUT: Completed withdrawals ONLY (NOT initiated)
            // Context check: exclude if initiated/pending
            (lowerSms.contains("was withdrawn from") ||  // Bank ATM withdrawals
             lowerSms.contains("through network atm") ||
             lowerSms.contains("you have withdrawn") ||
             lowerSms.contains("withdrawn.tid") ||
             lowerSms.contains("withdrawn. tid") ||
             lowerSms.contains("cash out") ||
             (lowerSms.contains("withdrawn") && lowerSms.contains("agent"))) &&
            !isInitiatedTransaction(lowerSms) ->
                TransactionType.CASH_OUT

            // CASH_IN: Bank deposits + MTN/Airtel deposits
            lowerSms.contains("deposited on acc") ||  // Bank deposits
            lowerSms.contains("source: mtn mobile money") ||
            lowerSms.contains("you have received") ||
            lowerSms.contains("cash in") ||
            lowerSms.contains("cash deposit") ->
                TransactionType.CASH_IN

            // BILL_PAYMENT: Utilities + loan repayments
            lowerSms.contains("repay your overdraft") ||  // Overdraft/loan repayment
            lowerSms.contains("has been used to repay") ||
            lowerSms.contains("bill payment") ||
            lowerSms.contains("umemeyaka") ||
            lowerSms.contains("uganda electricity") ->
                TransactionType.BILL_PAYMENT

            // MOMO_USER: MTN/Airtel person-to-person sends
            lowerSms.contains("sent.tid") ||  // Airtel sends
            lowerSms.contains("you have sent") ||
            lowerSms.contains("momo user") ->
                TransactionType.MOMO_USER

            // OTHER_NETWORKS: "OTHER NETWORKS"
            lowerSms.contains("other networks") ->
                TransactionType.OTHER_NETWORKS

            // MOMO_TO_BANK: "MOMO TO BANK" or "to MTN MobileMoney" from bank
            lowerSms.contains("momo to bank") ||
            lowerSms.contains("to mtn mobilemoney") ->
                TransactionType.MOMO_TO_BANK

            // DONATE: "DONATE"
            lowerSms.contains("donate") ->
                TransactionType.DONATE

            // VOICE_BUNDLE: "VOICE BUNDLE"
            lowerSms.contains("voice bundle") ->
                TransactionType.VOICE_BUNDLE

            // INTERNET_BUNDLE: Data bundles (expanded pattern)
            lowerSms.contains("internet bundle") ||
            lowerSms.contains("data bundle") ||
            (lowerSms.contains("subscribed to") && lowerSms.contains("data")) ->
                TransactionType.INTERNET_BUNDLE

            // Bank debit messages (treated as bill payment)
            lowerSms.contains("debit") && lowerSms.contains("bank") ->
                TransactionType.BILL_PAYMENT

            else -> TransactionType.UNKNOWN
        }
    }

    /**
     * Extract amount from SMS (Section 2.1)
     * Tries multiple patterns including standalone numbers
     */
    private fun extractAmount(sms: String): Long? {
        for (pattern in AMOUNT_PATTERNS) {
            val matcher = pattern.matcher(sms)
            if (matcher.find()) {
                val amountStr = matcher.group(1)?.replace(",", "") ?: continue
                val amountDouble = amountStr.toDoubleOrNull() ?: continue
                // Convert to cents (multiply by 100)
                return (amountDouble * 100).toLong()
            }
        }
        return null
    }

    /**
     * Extract transaction timestamp from SMS body (Section 6.2)
     * Returns null if date not found in SMS
     */
    private fun extractTimestamp(sms: String): Long? {
        // Try pattern 1: "2025-09-30 20:48:10"
        val matcher1 = DATE_TIME_PATTERN_1.matcher(sms)
        if (matcher1.find()) {
            val date = matcher1.group(1)  // 2025-09-30
            val time = matcher1.group(2)  // 20:48:10 or 20:48
            try {
                val format = if (time?.length ?: 0 > 5) {
                    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                } else {
                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                }
                return format.parse("$date $time")?.time
            } catch (e: Exception) {
                // Fall through to next pattern
            }
        }

        // Try pattern 2: "29 Sep 2025 21:03"
        val matcher2 = DATE_TIME_PATTERN_2.matcher(sms)
        if (matcher2.find()) {
            val day = matcher2.group(1)
            val month = matcher2.group(2)
            val year = matcher2.group(3)
            val time = matcher2.group(4)
            try {
                val format = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US)
                return format.parse("$day $month $year $time")?.time
            } catch (e: Exception) {
                // Fall through
            }
        }

        // Try pattern 3: "25-September-2025 17:28" (Airtel format)
        val matcher3 = DATE_TIME_PATTERN_3.matcher(sms)
        if (matcher3.find()) {
            val day = matcher3.group(1)
            val month = matcher3.group(2)
            val year = matcher3.group(3)
            val time = matcher3.group(4)
            try {
                val format = SimpleDateFormat("dd-MMMM-yyyy HH:mm", Locale.US)
                return format.parse("$day-$month-$year $time")?.time
            } catch (e: Exception) {
                // Fall through
            }
        }

        return null
    }

    /**
     * Extract transaction ID from SMS (for duplicate detection)
     */
    private fun extractTransactionId(sms: String): String? {
        for (pattern in TRANSACTION_ID_PATTERNS) {
            val matcher = pattern.matcher(sms)
            if (matcher.find()) {
                return matcher.group(1)
            }
        }
        return null
    }

    /**
     * Generate fallback transaction ID if TID not found in SMS
     */
    private fun generateFallbackId(sms: String, timestamp: Long): String {
        return "GEN_${sms.hashCode()}_$timestamp"
    }

    /**
     * Extract merchant/recipient from SMS (Section 2.2-2.8)
     * Uses transaction-type-specific patterns
     */
    private fun extractMerchant(sms: String, txnType: TransactionType): Pair<String, String?> {
        val rawMerchant = when (txnType) {
            TransactionType.PAYMENT -> {
                // Try bank card pattern first: "at MERCHANT on DATE"
                var pattern = Pattern.compile("at\\s+([A-Z][^o]*?)\\s+on\\s+\\d{4}-\\d{2}-\\d{2}", Pattern.CASE_INSENSITIVE)
                var matcher = pattern.matcher(sms)

                if (matcher.find()) {
                    matcher.group(1)?.trim()?.uppercase()
                } else {
                    // Fallback to MTN/Airtel pattern: "to MERCHANT on DATE" or "to MERCHANT Charge"
                    pattern = Pattern.compile("to\\s+([^C][^h]*?)\\s+(?:on|Charge)", Pattern.CASE_INSENSITIVE)
                    matcher = pattern.matcher(sms)
                    if (matcher.find()) matcher.group(1)?.trim() else null
                }
            }

            TransactionType.CASH_IN, TransactionType.MOMO_USER -> {
                // Pattern: "from MERCHANT" or "from MERCHANT ."
                val pattern = Pattern.compile("from\\s+([^.]+?)(?:\\s*\\.|fee|on|at)", Pattern.CASE_INSENSITIVE)
                val matcher = pattern.matcher(sms)
                if (matcher.find()) matcher.group(1)?.trim() else null
            }

            TransactionType.CASH_OUT -> {
                // Pattern: "Agent ID: XXXXX" or just "Agent"
                val pattern = Pattern.compile("Agent\\s+ID[:\\s]+([^\\s.]+)", Pattern.CASE_INSENSITIVE)
                val matcher = pattern.matcher(sms)
                if (matcher.find()) "Agent ${matcher.group(1)}" else "Cash Withdrawal"
            }

            TransactionType.BILL_PAYMENT -> {
                // Pattern: Provider name before amount
                val pattern = Pattern.compile("(UGANDA ELECTRICITY|UMEME|NWSC|WATER)", Pattern.CASE_INSENSITIVE)
                val matcher = pattern.matcher(sms)
                if (matcher.find()) matcher.group(1)?.trim() else "Bill Payment"
            }

            else -> null
        }

        val normalized = normalizeMerchantName(rawMerchant ?: "Unknown Merchant")
        return Pair(normalized, rawMerchant)
    }

    /**
     * Normalize merchant name (Section 6.4)
     */
    private fun normalizeMerchantName(raw: String): String {
        return raw
            .trim()
            .replace(Regex("\\s+"), " ")                  // Multiple spaces → single
            .replace(Regex("\\+256\\s*"), "")             // Remove country code
            .replace(Regex("\\d{10,12}"), "")             // Remove phone numbers
            .replace(Regex("TID\\s*\\d+"), "")            // Remove TID
            .trim()
            .takeIf { it.isNotBlank() } ?: "Unknown Merchant"
    }

    /**
     * Determine transaction direction (Section 4)
     */
    private fun determineDirection(sms: String, txnType: TransactionType): TransactionDirection {
        val lowerSms = sms.lowercase()

        // Explicit income indicators (Section 4.2)
        if (lowerSms.contains("you have received") ||
            lowerSms.contains("cash in") ||
            lowerSms.contains("cash deposit") ||
            lowerSms.contains("deposited")) {
            return TransactionDirection.INCOME
        }

        // Explicit expense indicators (Section 4.1)
        if (lowerSms.contains("you have paid") ||
            lowerSms.contains("you have withdrawn") ||
            lowerSms.contains("you have sent") ||
            lowerSms.contains("cash out") ||
            lowerSms.contains("bill payment") ||
            lowerSms.contains("withdrawn") ||
            lowerSms.contains("paid")) {
            return TransactionDirection.EXPENSE
        }

        // Default based on transaction type
        return when (txnType) {
            TransactionType.CASH_IN -> TransactionDirection.INCOME
            TransactionType.CASH_OUT -> TransactionDirection.EXPENSE
            TransactionType.PAYMENT, TransactionType.BILL_PAYMENT -> TransactionDirection.EXPENSE
            TransactionType.VOICE_BUNDLE, TransactionType.INTERNET_BUNDLE -> TransactionDirection.EXPENSE
            TransactionType.MOMO_USER -> {
                // Check for + or - sign for user-to-user transfers
                if (lowerSms.contains("+") && !lowerSms.contains("256")) TransactionDirection.INCOME
                else TransactionDirection.EXPENSE
            }
            else -> {
                // Log unknown transaction types for debugging
                android.util.Log.w("SmsParserService", "Unknown direction for transaction type: $txnType, defaulting to EXPENSE")
                TransactionDirection.EXPENSE
            }
        }
    }

    /**
     * Extract reason/reference field from SMS
     */
    private fun extractReason(sms: String): String? {
        val pattern = Pattern.compile("Reason[:\\s]+([^.]+)", Pattern.CASE_INSENSITIVE)
        val matcher = pattern.matcher(sms)
        return if (matcher.find()) matcher.group(1)?.trim() else null
    }

    /**
     * Categorize transaction (Section 5)
     * Priority: Merchant name → Reason field → Transaction type
     */
    private fun categorizeTransaction(
        merchant: String,
        txnType: TransactionType,
        reason: String?
    ): Pair<String, Float> {
        val lowerMerchant = merchant.lowercase()
        val lowerReason = reason?.lowercase() ?: ""

        // Priority 1: Check merchant name (Section 5.2)
        val merchantCategory = when {
            FOOD_MERCHANTS.any { lowerMerchant.contains(it) } ||
            lowerReason.contains("beer") || lowerReason.contains("food") ||
            lowerReason.contains("lamb") || lowerReason.contains("guarana") ->
                "Food & Dining" to 0.9f

            TRANSPORT_MERCHANTS.any { lowerMerchant.contains(it) } ||
            lowerReason.contains("fuel") || lowerReason.contains("diesel") ||
            lowerReason.contains("trip") || lowerReason.contains("windscreen") ||
            lowerReason.contains("puncture") ->
                "Transportation" to 0.9f

            ENTERTAINMENT_MERCHANTS.any { lowerMerchant.contains(it) } ||
            lowerReason.contains("netflix") || lowerReason.contains("spotify") ||
            lowerReason.contains("premium") || lowerReason.contains("subscription") ||
            lowerReason.contains("marlboro") ->
                "Entertainment" to 0.9f

            UTILITIES_MERCHANTS.any { lowerMerchant.contains(it) } ||
            lowerReason.contains("bundle") || lowerReason.contains("data") ||
            lowerReason.contains("internet") ->
                "Utilities & Services" to 0.9f

            HEALTHCARE_MERCHANTS.any { lowerMerchant.contains(it) } ->
                "Healthcare" to 0.9f

            SHOPPING_MERCHANTS.any { lowerMerchant.contains(it) } ->
                "Shopping & Retail" to 0.9f

            else -> null
        }

        if (merchantCategory != null) return merchantCategory

        // Priority 2: Check transaction type (Section 5.4)
        return when (txnType) {
            TransactionType.BILL_PAYMENT -> "Utilities & Bills" to 0.8f
            TransactionType.CASH_OUT, TransactionType.CASH_IN -> "Cash Transfer" to 0.7f
            TransactionType.DONATE -> "Donations" to 0.9f
            TransactionType.VOICE_BUNDLE, TransactionType.INTERNET_BUNDLE -> "Telecom Services" to 0.9f
            TransactionType.PAYMENT -> {
                // Try to infer category from merchant name for generic PAYMENT type
                when {
                    lowerMerchant.contains("shop") || lowerMerchant.contains("store") -> "Shopping & Retail" to 0.6f
                    lowerMerchant.contains("market") || lowerMerchant.contains("super") -> "Food & Dining" to 0.6f
                    lowerMerchant.contains("hotel") || lowerMerchant.contains("lodge") -> "Travel & Lodging" to 0.6f
                    lowerMerchant.contains("school") || lowerMerchant.contains("university") -> "Education" to 0.6f
                    else -> "Uncategorized" to 0.5f
                }
            }
            else -> "Uncategorized" to 0.5f
        }
    }

    /**
     * Extract fee amount
     */
    private fun extractFee(sms: String): Long {
        val matcher = FEE_PATTERN.matcher(sms)
        if (matcher.find()) {
            val feeStr = matcher.group(1)?.replace(",", "")
            val feeDouble = feeStr?.toDoubleOrNull()
            return ((feeDouble ?: 0.0) * 100).toLong()
        }
        return 0L
    }

    /**
     * Extract tax amount
     */
    private fun extractTax(sms: String): Long {
        val matcher = TAX_PATTERN.matcher(sms)
        if (matcher.find()) {
            val taxStr = matcher.group(1)?.replace(",", "")
            val taxDouble = taxStr?.toDoubleOrNull()
            return ((taxDouble ?: 0.0) * 100).toLong()
        }
        return 0L
    }

    /**
     * Extract balance
     */
    private fun extractBalance(sms: String): Long? {
        for (pattern in BALANCE_PATTERNS) {
            val matcher = pattern.matcher(sms)
            if (matcher.find()) {
                val balanceStr = matcher.group(1)?.replace(",", "")
                val balanceDouble = balanceStr?.toDoubleOrNull()
                return ((balanceDouble ?: 0.0) * 100).toLong()
            }
        }
        return null
    }

    /**
     * Generate human-readable description
     */
    private fun generateDescription(txnType: TransactionType, merchant: String, amount: Long): String {
        val amountFormatted = String.format("%.2f", amount / 100.0)
        return when (txnType) {
            TransactionType.PAYMENT -> "Payment to $merchant"
            TransactionType.CASH_OUT -> "Cash withdrawal via $merchant"
            TransactionType.CASH_IN -> "Cash deposit from $merchant"
            TransactionType.MOMO_USER -> "Transfer with $merchant"
            TransactionType.BILL_PAYMENT -> "Bill payment to $merchant"
            TransactionType.DONATE -> "Donation to $merchant"
            else -> "Transaction with $merchant"
        }
    }

    /**
     * Calculate parse confidence score
     */
    /**
     * Calculate parse confidence using weighted scoring (0.0-1.0).
     * Higher confidence = more reliable parse.
     */
    private fun calculateParseConfidence(
        txnType: TransactionType,
        merchant: String,
        hasExtractedDate: Boolean
    ): Float {
        var confidence = 0.0f

        // Transaction type detection (40% weight)
        confidence += when (txnType) {
            TransactionType.PAYMENT, TransactionType.CASH_OUT, TransactionType.CASH_IN -> 0.4f
            TransactionType.MOMO_USER, TransactionType.BILL_PAYMENT, TransactionType.MOMO_TO_BANK -> 0.3f
            TransactionType.VOICE_BUNDLE, TransactionType.INTERNET_BUNDLE -> 0.25f
            else -> 0.1f  // UNKNOWN or other
        }

        // Merchant extraction quality (35% weight)
        confidence += when {
            merchant != "Unknown Merchant" && merchant.length > 5 -> 0.35f  // Good merchant name
            merchant != "Unknown Merchant" && merchant.length > 2 -> 0.25f  // Partial merchant
            else -> 0.05f  // No merchant or very short
        }

        // Date extraction (15% weight) - transaction time vs SMS receive time
        if (hasExtractedDate) confidence += 0.15f

        // Balance extraction indicator (10% weight) - presence suggests valid financial SMS
        // Note: balance not passed to function, so using merchant quality as proxy
        if (merchant.contains(Regex("\\d{4,}"))) {
            // Contains account number or long numeric - likely authentic
            confidence += 0.1f
        }

        return confidence.coerceIn(0.0f, 1.0f)
    }
}
