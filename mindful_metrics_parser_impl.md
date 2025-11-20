# MINDFUL-METRICS: SMS PARSING IMPLEMENTATION GUIDE
## Step-by-Step Integration of Accurate Transaction Detection

**Current Issue**: Poor accuracy in SMS parsing, promotional SMS included, loose income/expense classification  
**Solution**: Replace regex patterns + implement decision tree + add rejection logging  
**Timeline**: 2-3 weeks for full implementation and testing

---

## STEP 1: CREATE NEW ENTITY CLASSES

### 1.1 Create TransactionDirection Enum

**File**: `features/financial/data/models/TransactionDirection.kt`

```kotlin
enum class TransactionDirection {
    INCOME,  // Money in (+)
    EXPENSE  // Money out (-)
}
```

### 1.2 Create TransactionType Enum

**File**: `features/financial/data/models/TransactionType.kt`

```kotlin
enum class TransactionType {
    PAYMENT,          // Merchant payment
    CASH_OUT,         // Withdrawal via agent
    CASH_IN,          // Deposit via agent
    MOMO_USER,        // P2P transfer
    OTHER_NETWORKS,   // Cross-network transfer (Airtel, etc.)
    MOMO_TO_BANK,     // Transfer to bank
    DEBIT,            // Bank debit
    BILL_PAYMENT,     // Utility/service payment
    DONATE,           // Donation
    VOICE_BUNDLE,     // Telecom voice purchase
    INTERNET_BUNDLE,  // Telecom data purchase
    UNKNOWN           // Could not determine type
}
```

### 1.3 Update SmsTransactionEntity

**File**: `features/financial/data/models/SmsTransactionEntity.kt`

Replace your existing entity with:

```kotlin
@Entity(tableName = "sms_transactions")
data class SmsTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    
    // Core transaction data
    val amount: Long,  // In cents: 24000 = UGX 240.00
    val currency: String = "UGX",
    val direction: String,  // INCOME or EXPENSE (use enum name)
    val transactionType: String,  // PAYMENT, CASH_OUT, etc.
    
    // Merchant/Source information
    val merchantName: String,
    val rawMerchantText: String? = null,
    val smsSource: String? = null,  // Sender phone number
    
    // Categorization
    val category: String,
    val categoryConfidence: Float = 1.0f,  // 0.0 to 1.0
    val manualCategory: String? = null,  // User override
    
    // Transaction metadata
    val transactionId: String,  // TID/ID for duplicate detection
    val reason: String? = null,  // Reference field from SMS
    
    // Dates
    val transactionTimestamp: Long,  // Unix ms when transaction occurred
    val receivedTimestamp: Long,     // When SMS was received
    val parsedAt: Long = System.currentTimeMillis(),
    
    // Fees & taxes
    val feeAmount: Long = 0,
    val taxAmount: Long = 0,
    
    // Quality indicators
    val isValid: Boolean = true,
    val isPromotional: Boolean = false,
    val parseConfidence: Float = 1.0f,  // Parser confidence 0.0-1.0
    
    // Raw data for debugging
    val smsBody: String,
    
    // Sync status
    val isSynced: Boolean = false,
    val syncedAt: Long? = null
)
```

### 1.4 Create RejectedSmsEntity (New)

**File**: `features/financial/data/models/RejectedSmsEntity.kt`

```kotlin
@Entity(tableName = "rejected_sms")
data class RejectedSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val smsBody: String,
    val rejectionReason: String,  // PROMOTIONAL, DUPLICATE, INCOMPLETE, NO_AMOUNT, etc.
    val rejectedAt: Long = System.currentTimeMillis(),
    val smsTimestamp: Long? = null,
    val debugInfo: String? = null  // Additional context
)
```

---

## STEP 2: CREATE PARSER SERVICE

### 2.1 Create SMSParserService

**File**: `features/financial/data/SMSParserService.kt`

```kotlin
class SMSParserService(private val database: BehaviorTrackingDatabase) {
    
    companion object {
        // Promotional keywords to reject
        private val PROMOTIONAL_KEYWORDS = setOf(
            "download momo app",
            "get 500mbs",
            "dial *165#",
            "thank you for using",
            "dear client",
            "your available balance",
            "balance update",
            "new balance",
            "for any queries contact",
            "subject to fraud checks",
            "you have successfully registered"
        )
        
        // Merchant categorization mappings
        private val FOOD_MERCHANTS = setOf(
            "joy bar", "bar & liquor", "restaurant", "cafe", "pizza",
            "starbucks", "kfc", "dominos", "supermarket", "shoprite",
            "majid al futtaim", "dana hotel"
        )
        
        private val TRANSPORT_MERCHANTS = setOf(
            "uber", "grab", "bolt", "taxi", "fuel", "petrol", "diesel",
            "stabex", "quality petroleum", "vehicle", "parking"
        )
        
        private val ENTERTAINMENT_MERCHANTS = setOf(
            "netflix", "spotify", "disney", "youtube", "youtube premium",
            "gaming", "claude ai", "google", "beer", "cinema", "movie",
            "premium", "subscription"
        )
        
        private val UTILITIES_MERCHANTS = setOf(
            "uganda electricity", "umeme", "water", "internet", "mtn",
            "airtel", "mobile money", "bundle", "data", "telecom"
        )
        
        private val HEALTHCARE_MERCHANTS = setOf(
            "hospital", "clinic", "doctor", "pharmacy", "medical",
            "marie stopes", "dental"
        )
    }
    
    // Parse SMS and return transaction or rejection
    suspend fun parseTransaction(smsBody: String): ParseResult {
        return withContext(Dispatchers.Default) {
            // Step 1: Check for promotional keywords
            if (isPromotionalSMS(smsBody)) {
                return@withContext ParseResult.Rejected(
                    reason = "PROMOTIONAL",
                    smsBody = smsBody
                )
            }
            
            // Step 2: Extract transaction type
            val transactionType = detectTransactionType(smsBody)
            if (transactionType == TransactionType.UNKNOWN) {
                return@withContext ParseResult.Rejected(
                    reason = "NO_TRANSACTION_TYPE",
                    smsBody = smsBody
                )
            }
            
            // Step 3: Extract amount
            val amount = extractAmount(smsBody)
            if (amount == null) {
                return@withContext ParseResult.Rejected(
                    reason = "NO_AMOUNT",
                    smsBody = smsBody
                )
            }
            
            // Step 4: Extract date/time
            val timestamp = extractTimestamp(smsBody)
            if (timestamp == null) {
                return@withContext ParseResult.Rejected(
                    reason = "NO_TIMESTAMP",
                    smsBody = smsBody
                )
            }
            
            // Step 5: Extract merchant/source
            val merchant = extractMerchant(smsBody, transactionType)
            
            // Step 6: Extract transaction ID
            val txnId = extractTransactionId(smsBody)
            
            // Step 7: Check for duplicates
            if (txnId != null) {
                val isDuplicate = database.smsTransactionDao()
                    .checkDuplicate(txnId, amount, timestamp)
                
                if (isDuplicate) {
                    return@withContext ParseResult.Rejected(
                        reason = "DUPLICATE",
                        smsBody = smsBody,
                        transactionId = txnId
                    )
                }
            }
            
            // Step 8: Determine direction
            val direction = determineDirection(smsBody, transactionType, amount)
            
            // Step 9: Extract reason/reference
            val reason = extractReason(smsBody)
            
            // Step 10: Extract fees
            val fees = extractFees(smsBody)
            
            // Step 11: Categorize
            val category = categorizeTransaction(merchant, transactionType, reason)
            
            // Create transaction entity
            val transaction = SmsTransactionEntity(
                amount = amount,
                currency = "UGX",
                direction = direction.name,
                transactionType = transactionType.name,
                merchantName = merchant,
                category = category,
                transactionId = txnId ?: "",
                reason = reason,
                transactionTimestamp = timestamp,
                receivedTimestamp = System.currentTimeMillis(),
                feeAmount = fees.first,
                taxAmount = fees.second,
                smsBody = smsBody,
                isValid = true,
                parseConfidence = 1.0f
            )
            
            ParseResult.Success(transaction)
        }
    }
    
    // ===== HELPER FUNCTIONS =====
    
    private fun isPromotionalSMS(sms: String): Boolean {
        val lowerSms = sms.lowercase()
        return PROMOTIONAL_KEYWORDS.any { keyword → lowerSms.contains(keyword) }
    }
    
    private fun detectTransactionType(sms: String): TransactionType {
        val lowerSms = sms.lowercase()
        
        return when {
            lowerSms.contains("you have paid") || lowerSms.contains("paid.tid") → 
                TransactionType.PAYMENT
            lowerSms.contains("you have withdrawn") || lowerSms.contains("withdrawn.tid") || 
            lowerSms.contains("cash out") → 
                TransactionType.CASH_OUT
            lowerSms.contains("you have received") || lowerSms.contains("cash in") || 
            lowerSms.contains("cash deposit") → 
                TransactionType.CASH_IN
            lowerSms.contains("you have sent") || lowerSms.contains("momo user") → 
                TransactionType.MOMO_USER
            lowerSms.contains("other networks") → 
                TransactionType.OTHER_NETWORKS
            lowerSms.contains("momo to bank") → 
                TransactionType.MOMO_TO_BANK
            lowerSms.contains("debit") && lowerSms.contains("bank") → 
                TransactionType.DEBIT
            lowerSms.contains("bill payment") → 
                TransactionType.BILL_PAYMENT
            lowerSms.contains("donate") → 
                TransactionType.DONATE
            lowerSms.contains("voice bundle") → 
                TransactionType.VOICE_BUNDLE
            lowerSms.contains("internet bundle") → 
                TransactionType.INTERNET_BUNDLE
            else → 
                TransactionType.UNKNOWN
        }
    }
    
    private fun extractAmount(sms: String): Long? {
        // Pattern: "UGX 27669.00" or "UGX 14,000" or just "27669"
        val regex = Regex("""(?:UGX\s+)?([0-9,]+\.?[0-9]*)(?:\s+UGX)?""")
        val match = regex.find(sms)
        
        return match?.groupValues?.get(1)?.let { rawAmount →
            rawAmount
                .replace(",", "")
                .toDoubleOrNull()
                ?.toLong()
        }
    }
    
    private fun extractTimestamp(sms: String): Long? {
        // Try multiple date formats
        val formats = listOf(
            Regex("""(\d{4}-\d{2}-\d{2})\s+(\d{1,2}:\d{2}(?::\d{2})?)"""),  // 2025-09-30 20:48:10
            Regex("""(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\s+(\d{4})\s+(\d{1,2}:\d{2})""")  // 29 Sep 2025 21:03
        )
        
        for (format in formats) {
            val match = format.find(sms)
            if (match != null) {
                // Parse date and return as Unix timestamp
                // Implementation: Use SimpleDateFormat or Java 8 LocalDateTime
                return parseToTimestamp(match.groupValues)
            }
        }
        
        return null
    }
    
    private fun parseToTimestamp(groups: MatchGroupCollection): Long {
        // TODO: Implement date parsing based on matched groups
        // For now, return current time as placeholder
        return System.currentTimeMillis()
    }
    
    private fun extractMerchant(sms: String, txnType: TransactionType): String {
        return when (txnType) {
            TransactionType.PAYMENT → {
                // "You have paid UGX 24000 to MERCHANT on DATE"
                val regex = Regex("""to\s+([^o][^n]*?)\s+on\s+\d""")
                regex.find(sms)?.groupValues?.get(1)?.trim() ?: "Unknown"
            }
            TransactionType.CASH_IN, TransactionType.MOMO_USER → {
                // "from MERCHANT" or "MERCHANT ."
                val regex = Regex("""from\s+([^.]+?)(?:\s*\.|fee|on)""")
                regex.find(sms)?.groupValues?.get(1)?.trim() ?: "Unknown"
            }
            else → "Unknown"
        }.let { normalizeMerchantName(it) }
    }
    
    private fun normalizeMerchantName(name: String): String {
        return name
            .trim()
            .replace(Regex("""\s+"""), " ")  // Multiple spaces → single space
            .replace(Regex("""\+256\s*"""), "")  // Remove country code
            .replace(Regex("""\d{10,12}"""), "")  // Remove phone numbers
            .replace(Regex("""TID\s*\d+"""), "")  // Remove TID
            .trim()
    }
    
    private fun extractTransactionId(sms: String): String? {
        // Pattern: "TID 35556893194" or "ID: 35556893194"
        val regex = Regex("""(?:TID|ID)[:\s]+(\d+)""")
        return regex.find(sms)?.groupValues?.get(1)
    }
    
    private fun determineDirection(
        sms: String,
        txnType: TransactionType,
        amount: Long
    ): TransactionDirection {
        val lowerSms = sms.lowercase()
        
        // Explicit income indicators
        if (lowerSms.contains("you have received") || 
            lowerSms.contains("cash in") ||
            lowerSms.contains("deposit")) {
            return TransactionDirection.INCOME
        }
        
        // Explicit expense indicators
        if (lowerSms.contains("you have paid") ||
            lowerSms.contains("you have withdrawn") ||
            lowerSms.contains("you have sent") ||
            lowerSms.contains("cash out") ||
            lowerSms.contains("bill payment")) {
            return TransactionDirection.EXPENSE
        }
        
        // Default based on transaction type
        return when (txnType) {
            TransactionType.CASH_IN → TransactionDirection.INCOME
            TransactionType.MOMO_USER → {
                // Check if amount is positive (income) or negative (expense)
                if (lowerSms.contains("+") || amount > 0) {
                    TransactionDirection.INCOME
                } else {
                    TransactionDirection.EXPENSE
                }
            }
            else → TransactionDirection.EXPENSE
        }
    }
    
    private fun extractReason(sms: String): String? {
        // Look for "Reason: XXX" or field after description
        val regex = Regex("""Reason[:\s]+([^.]+)""")
        return regex.find(sms)?.groupValues?.get(1)?.trim()
    }
    
    private fun extractFees(sms: String): Pair<Long, Long> {
        // Pattern: "Fee: UGX XXX" and "Tax: UGX XXX"
        val feeRegex = Regex("""Fee[:\s]+UGX\s+([0-9,]+)""")
        val taxRegex = Regex("""Tax[:\s]+UGX\s+([0-9,]+)""")
        
        val fee = feeRegex.find(sms)?.groupValues?.get(1)
            ?.replace(",", "")?.toLongOrNull() ?: 0L
        
        val tax = taxRegex.find(sms)?.groupValues?.get(1)
            ?.replace(",", "")?.toLongOrNull() ?: 0L
        
        return Pair(fee, tax)
    }
    
    private fun categorizeTransaction(
        merchant: String,
        txnType: TransactionType,
        reason: String?
    ): String {
        val lowerMerchant = merchant.lowercase()
        val lowerReason = reason?.lowercase() ?: ""
        
        // Check merchant name first
        return when {
            FOOD_MERCHANTS.any { lowerMerchant.contains(it) } ||
            lowerReason.contains("beer") || lowerReason.contains("food") ||
            lowerReason.contains("lamb") || lowerReason.contains("guarana") →
                "Food & Dining"
            
            TRANSPORT_MERCHANTS.any { lowerMerchant.contains(it) } ||
            lowerReason.contains("fuel") || lowerReason.contains("diesel") ||
            lowerReason.contains("trip") || lowerReason.contains("windscreen") ||
            lowerReason.contains("puncture") →
                "Transportation"
            
            ENTERTAINMENT_MERCHANTS.any { lowerMerchant.contains(it) } ||
            lowerReason.contains("netflix") || lowerReason.contains("spotify") ||
            lowerReason.contains("premium") || lowerReason.contains("subscription") ||
            lowerReason.contains("marlboro") →
                "Entertainment"
            
            UTILITIES_MERCHANTS.any { lowerMerchant.contains(it) } ||
            lowerReason.contains("bundle") || lowerReason.contains("data") ||
            lowerReason.contains("internet") →
                "Utilities & Services"
            
            HEALTHCARE_MERCHANTS.any { lowerMerchant.contains(it) } →
                "Healthcare"
            
            txnType == TransactionType.BILL_PAYMENT →
                "Bills & Payments"
            
            txnType == TransactionType.CASH_OUT ||
            txnType == TransactionType.CASH_IN →
                "Cash Transfer"
            
            else → "Uncategorized"
        }
    }
    
    // Sealed class for parse results
    sealed class ParseResult {
        data class Success(val transaction: SmsTransactionEntity) : ParseResult()
        data class Rejected(
            val reason: String,
            val smsBody: String,
            val transactionId: String? = null
        ) : ParseResult()
    }
}
```

---

## STEP 3: UPDATE DATABASE LAYER

### 3.1 Update SmsTransactionDao

**File**: `features/financial/data/SmsTransactionDao.kt`

Add this function for duplicate checking:

```kotlin
@Dao
interface SmsTransactionDao {
    @Insert
    suspend fun insert(transaction: SmsTransactionEntity)
    
    @Query("SELECT * FROM sms_transactions WHERE transactionId = :txnId AND amount = :amount AND ABS(transactionTimestamp - :timestamp) < 120000")
    suspend fun checkDuplicate(txnId: String, amount: Long, timestamp: Long): Boolean
    
    @Query("SELECT * FROM sms_transactions ORDER BY transactionTimestamp DESC")
    fun getAllTransactions(): Flow<List<SmsTransactionEntity>>
    
    // ... existing queries
}
```

### 3.2 Create RejectedSmsDao

**File**: `features/financial/data/RejectedSmsDao.kt`

```kotlin
@Dao
interface RejectedSmsDao {
    @Insert
    suspend fun insert(rejected: RejectedSmsEntity)
    
    @Query("SELECT * FROM rejected_sms ORDER BY rejectedAt DESC LIMIT :limit")
    suspend fun getRecentRejections(limit: Int = 100): List<RejectedSmsEntity>
    
    @Query("SELECT * FROM rejected_sms WHERE rejectionReason = :reason")
    suspend fun getRejectionsByReason(reason: String): List<RejectedSmsEntity>
    
    @Query("DELETE FROM rejected_sms WHERE rejectedAt < :olderThanMs")
    suspend fun deleteOldRejections(olderThanMs: Long)
}
```

### 3.3 Update Database Class

**File**: `core/database/BehaviorTrackingDatabase.kt`

```kotlin
@Database(
    entities = [
        SmsTransactionEntity::class,
        RejectedSmsEntity::class,  // ADD THIS
        AppUsageAnalyticsEntity::class,
        PhotoMetadataEntity::class,
        VoiceRecordingEntity::class,
        QueryHistoryEntity::class
    ],
    version = 9  // Increment from 8
)
abstract class BehaviorTrackingDatabase : RoomDatabase() {
    abstract fun smsTransactionDao(): SmsTransactionDao
    abstract fun rejectedSmsDao(): RejectedSmsDao
    // ... other DAOs
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Add new columns to sms_transactions
        database.execSQL("""
            ALTER TABLE sms_transactions ADD COLUMN direction TEXT NOT NULL DEFAULT 'EXPENSE'
        """)
        
        database.execSQL("""
            ALTER TABLE sms_transactions ADD COLUMN transactionType TEXT NOT NULL DEFAULT 'UNKNOWN'
        """)
        
        database.execSQL("""
            ALTER TABLE sms_transactions ADD COLUMN isPromotional BOOLEAN NOT NULL DEFAULT 0
        """)
        
        database.execSQL("""
            ALTER TABLE sms_transactions ADD COLUMN parseConfidence REAL NOT NULL DEFAULT 1.0
        """)
        
        // Create rejected_sms table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS rejected_sms (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                smsBody TEXT NOT NULL,
                rejectionReason TEXT NOT NULL,
                rejectedAt INTEGER NOT NULL,
                smsTimestamp INTEGER,
                debugInfo TEXT
            )
        """)
    }
}
```

---

## STEP 4: UPDATE REPOSITORY

### 4.1 Update SMSFinancialParser

**File**: `features/financial/data/SMSFinancialParser.kt`

Replace existing implementation:

```kotlin
class SMSFinancialParser(
    private val context: Context,
    private val database: BehaviorTrackingDatabase,
    private val parserService: SMSParserService
) {
    
    suspend fun parseSMSForTransactions(): List<SmsTransactionEntity> = withContext(Dispatchers.Default) {
        val cursor = context.contentResolver.query(
            Uri.parse("content://sms/inbox"),
            arrayOf("address", "body", "date"),
            null,
            null,
            "date DESC"
        )
        
        val transactions = mutableListOf<SmsTransactionEntity>()
        val rejectedSmsDao = database.rejectedSmsDao()
        
        cursor?.use { 
            while (it.moveToNext()) {
                val smsBody = it.getString(1)
                val timestamp = it.getLong(2)
                
                // Parse SMS
                val result = parserService.parseTransaction(smsBody)
                
                when (result) {
                    is SMSParserService.ParseResult.Success → {
                        transactions.add(result.transaction)
                    }
                    is SMSParserService.ParseResult.Rejected → {
                        // Log rejection
                        rejectedSmsDao.insert(
                            RejectedSmsEntity(
                                smsBody = smsBody,
                                rejectionReason = result.reason,
                                smsTimestamp = timestamp
                            )
                        )
                    }
                }
            }
        }
        
        // Save parsed transactions
        transactions.forEach { transaction →
            database.smsTransactionDao().insert(transaction)
        }
        
        transactions
    }
}
```

---

## STEP 5: TESTING

### 5.1 Create Unit Tests

**File**: `features/financial/data/SMSParserServiceTest.kt`

```kotlin
class SMSParserServiceTest {
    
    @Test
    fun testParsePaymentTransaction() {
        val sms = "You have paid UGX 24000 to SIMRET ABAY GEBRELIBANOS on 2025-09-29 20:48:10"
        val result = parserService.parseTransaction(sms)
        
        assertTrue(result is SMSParserService.ParseResult.Success)
        val transaction = (result as SMSParserService.ParseResult.Success).transaction
        
        assertEquals(24000L, transaction.amount)
        assertEquals("SIMRET ABAY GEBRELIBANOS", transaction.merchantName)
        assertEquals(TransactionDirection.EXPENSE.name, transaction.direction)
        assertEquals("Entertainment", transaction.category)
    }
    
    @Test
    fun testRejectPromotionalSMS() {
        val sms = "Download MoMo App to get 500MBs. Your balance is UGX 2219138"
        val result = parserService.parseTransaction(sms)
        
        assertTrue(result is SMSParserService.ParseResult.Rejected)
        assertEquals("PROMOTIONAL", (result as SMSParserService.ParseResult.Rejected).reason)
    }
    
    @Test
    fun testParseIncomeSMS() {
        val sms = "You have received UGX 40000 from STANDARD CHARTERED BANK. on 2025-09-28 01:19:30"
        val result = parserService.parseTransaction(sms)
        
        assertTrue(result is SMSParserService.ParseResult.Success)
        val transaction = (result as SMSParserService.ParseResult.Success).transaction
        
        assertEquals(40000L, transaction.amount)
        assertEquals(TransactionDirection.INCOME.name, transaction.direction)
    }
}
```

---

## STEP 6: VERIFICATION CHECKLIST

Before considering this complete:

- [ ] Parse all 50+ SMS from your 90-day MoMo statement
- [ ] Verify **zero false positives** (promotional SMS counted as transactions)
- [ ] Verify **100% income/expense accuracy** for at least 20 random transactions
- [ ] Verify **>95% category accuracy** (manual review vs auto-assigned)
- [ ] Verify **zero duplicates** in the parsed transaction set
- [ ] Run on actual device and verify database migrations work
- [ ] Test with fresh install (no migration path needed)

---

## NEXT STEPS

1. **Implement this week**: Steps 1-4
2. **Test next week**: Run on your real SMS data
3. **Refine**: Fix any missed patterns
4. **Integrate**: Connect to your existing dashboard UI
5. **Deploy**: Update Mindful-Metrics with new parser

---

END OF IMPLEMENTATION GUIDE
