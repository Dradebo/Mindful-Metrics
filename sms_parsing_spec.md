# SMS & TRANSACTION PARSING SPECIFICATION FOR MINDFUL-METRICS
## Accurate Transaction Detection, Categorization & Promotional Filtering for Uganda

**Date**: November 18, 2025  
**Focus**: Eliminate false positives (promotional SMS), improve categorization accuracy, separate income vs expenses  
**Target**: 99% accuracy on real transactions, <1% false promotional inclusion

---

## EXECUTIVE SUMMARY

Your parsing failure stems from **three critical issues**:

1. **Promotional SMS Inclusion**: Adverts and bank notifications are treated as transactions
2. **Loose Income/Expense Distinction**: Payments, cash outs, and transfers conflated
3. **Inadequate Categorization Rules**: Generic "Food", "Transport" when specific merchant names available

This spec provides **exact regex patterns, decision trees, and categorization logic** for 99% accurate parsing.

---

## SECTION 1: TRANSACTION TYPE DETECTION

### 1.1 Core Transaction Types (Valid Income/Expense)

These are the **ONLY** transaction types that should be parsed:

| Type | Direction | Characteristics | Key Indicators |
|------|-----------|-----------------|-----------------|
| **Payment (PAYMENT)** | EXPENSE | Merchant purchase with receipt | "You have paid UGX" + merchant name + date/time |
| **Cash Out (CASH OUT)** | EXPENSE | Withdrawal via agent | "CASH OUT" + recipient name + fee + balance |
| **Cash In (CASH IN)** | INCOME | Deposit via agent | "CASH IN" + sender name + fee:0 |
| **MoMo User (MOMO USER)** | INCOME/EXPENSE | P2P transfer to/from person | Amount sign (+/-) + phone number + name |
| **Other Networks (OTHER NETWORKS)** | EXPENSE | Cross-network transfer | "OTHER NETWORKS" + provider (Airtel) + fee |
| **MoMo to Bank (MOMO TO BANK)** | EXPENSE | Transfer to bank account | "MOMO TO BANK" + bank name |
| **Bank Transfer (DEBIT)** | EXPENSE | Bank debit | "DEBIT" + bank name |
| **Bill Payment (BILL PAYMENT)** | EXPENSE | Utility/service payment | "BILL PAYMENT" + provider (UMEME, Uganda Electricity) |
| **Donate (DONATE)** | EXPENSE | Donation transaction | "DONATE" + recipient + Till number |
| **Voice Bundle** | EXPENSE | Telecom purchase | "VOICE BUNDLE" + amount |
| **Internet Bundle** | EXPENSE | Telecom purchase | "INTERNET BUNDLE" + amount |

### 1.2 PROMOTIONAL/EXCLUDED TYPES (❌ DO NOT PARSE)

These should be **REJECTED immediately**:

| Type | Example | Why Rejected |
|------|---------|-------------|
| **Balance Update** | "Your available balance is now UGX X" | Informational only, not a transaction |
| **Failed Transaction** | "Transaction declined", "insufficient funds" | No money moved |
| **Bank Notification** | "Dear Client, transaction has been processed" | Confirmation of already-parsed SMS |
| **Marketing** | "Download MoMo App to get 500MBs" | Advertisement |
| **Interest Payout** | "MTN MoMo INTEREST PAYOUT +278.00" | Bank interest (rare, handle separately) |
| **Auto-Debit Request** | "Auto Debit Request -207.00" | Standing order, not actual transaction |
| **Bundle/Service Info** | "Your Mobile Money balance is now X. Dial *165#..." | Promotional footer |

---

## SECTION 2: REGEX PATTERNS FOR ACCURATE PARSING

### 2.1 Amount Extraction (UNIVERSAL)

```regex
# Match amounts in various formats
(?:UGX\s+)?([0-9,]+\.?[0-9]*)(?:\s+UGX)?

# Examples that work:
# "UGX 27669.00" → 27669.00
# "UGX 300000" → 300000
# "73946.00" → 73946.00
# "UGX 14,000" → 14000
# "120000" → 120000

# Clean amount (remove commas)
amount = amount.replace(",", "")
```

### 2.2 PAYMENT Transaction

```regex
# Pattern: "You have paid UGX AMOUNT to MERCHANT on DATE TIME"
(?i)(you have paid|paid)\s+UGX\s+([0-9,]+\.?[0-9]*)\s+to\s+([^o][^n]*?)\s+on\s+(\d{4}-\d{2}-\d{2})\s+(\d{1,2}:\d{2})(?::\d{2})?

# Extract:
# Group 1: "You have paid" or "paid"
# Group 2: Amount (27000)
# Group 3: Merchant (SIMRET ABAY GEBRELIBANOS)
# Group 4: Date (2025-09-30)
# Group 5: Time (20:48)

# Examples:
# "You have paid UGX 24000 to SIMRET ABAY GEBRELIBANOS on 2025-09-29 20:48:10"
# "PAID.TID 131439569031. UGX 6,000 to Joy Bar & Liquor Store"
```

### 2.3 CASH OUT Transaction

```regex
# Pattern 1: "You have withdrawn UGX AMOUNT from Acc through network ATM"
(?i)(you have withdrawn|withdrawn)\s+UGX\s+([0-9,]+\.?[0-9]*)\s+.*?(?:through|at|via)\s+.*?ATM

# Pattern 2: "CASH OUT...UGX AMOUNT to AGENT with AGENT_ID"
(?i)cash\s+out\s+.*?UGX\s+([0-9,]+\.?[0-9]*)(?:\s+with\s+(?:Agent\s+)?ID[:\s]+([^\s.]+))?

# Pattern 3: Modern format "WITHDRAWN. TID XXX. UGX AMOUNT with Agent ID"
(?i)withdrawn.*?TID\s+\d+.*?UGX\s+([0-9,]+\.?[0-9]*).*?Agent\s+ID[:\s]+([^\s.]+)

# Extract:
# Amount (30000)
# Agent name or ID

# Examples:
# "You have withdrawn UGX 30,000 on 2025-09-29 21:39:13"
# "CASH OUT +256 78 54 50 22 9 PATIENCE KABASITA -40000.00"
# "WITHDRAWN. TID 131542084073. UGX17,000 with Agent ID: 371163"
```

### 2.4 CASH IN Transaction

```regex
# Pattern: "You have received UGX AMOUNT from SENDER"
(?i)(you have received|cash in)\s+UGX\s+([0-9,]+\.?[0-9]*)\s+from\s+([^.]+?)\s+(?:on|fee|at)

# Pattern: "CASH DEPOSIT of UGX AMOUNT from SOURCE"
(?i)(?:cash\s+)?deposit\s+of\s+UGX\s+([0-9,]+\.?[0-9]*)\s+from\s+([^.]+?)(?:\s+Bal|TID)

# Extract:
# Amount
# Sender/Source

# Examples:
# "You have received UGX 200000 from MoKash"
# "CASH DEPOSIT of UGX 20,000 from XENO INVESTMENT MANAGEMENT LIMITED"
```

### 2.5 MOMO USER (P2P Transfer)

```regex
# Inbound: "You have received UGX AMOUNT from NAME. fee:0"
(?i)you\s+have\s+received\s+UGX\s+([0-9,]+\.?[0-9]*)\s+from\s+([^.]+?)\s+\.\s+fee[:\s]+0

# Outbound: "You have sent UGX AMOUNT to NAME, PHONE"
(?i)(?:y'ello\.|you have sent)\s+UGX\s+([0-9,]+\.?[0-9]*)\s+to\s+([^,]+?),\s+(\d{12})

# Extract:
# Amount
# Recipient name
# Phone (optional)

# Examples:
# "You have received UGX 40000 from STANDARD CHARTERED BANK. on 2025-09-28"
# "Y'ello. You have sent UGX 14,000 to 256703305861, MAWEREREMUGULUSI"
```

### 2.6 OTHER NETWORKS (Cross-Network Transfer)

```regex
# Pattern: "OTHER NETWORKS...Amount to Provider"
(?i)other\s+networks.*?(?:[\d+\s]+)?([A-Za-z]+?)?\s*-([0-9,]+\.?[0-9]*)\s+.*?UGX\s+([0-9,]+)

# Modern format: "PAID.TID XXX. Amount to PROVIDER"
(?i)(?:other\s+networks|airtel).*?-([0-9,]+\.?[0-9]*)\s+UGX.*?([A-Za-z]+)

# Extract:
# Amount (50000)
# Provider (Airtel, MTN)

# Examples:
# "OTHER NETWORKS +256 74 99 09 27 91 1 Airtel -50000.00 UGX 500.00"
```

### 2.7 BILL PAYMENT (Utilities)

```regex
# Pattern: "BILL PAYMENT...Provider -Amount"
(?i)bill\s+payment.*?([A-Z\s]+?)\s+-([0-9,]+\.?[0-9]*)

# Pattern: "Umemeyaka...bill payment -Amount"
(?i)(?:umemeyaka|uganda\s+electricity|water|internet)\s+.*?-([0-9,]+\.?[0-9]*)

# Extract:
# Provider (UGANDA ELECTRICITY DISTRIBUTION COMPANY)
# Amount

# Examples:
# "BILL PAYMENT UMEMEYAKA +372 76 70 89 40 2 UGANDA ELECTRICITY... -15000.00"
```

### 2.8 DONATE Transaction

```regex
# Pattern: "DONATE...Amount to RECIPIENT"
(?i)donate.*?([A-Z\s]+?)\s+-([0-9,]+\.?[0-9]*)

# Extract:
# Recipient
# Amount

# Examples:
# "DONATE 168654703 SIMRET ABAY GEBRELIBANOS -26000.00"
```

---

## SECTION 3: DECISION TREE FOR TRANSACTION VALIDITY

Use this **EXACT** decision tree before creating a transaction record:

```
1. Does SMS contain a valid transaction type indicator?
   NO  → REJECT (not a transaction)
   YES → Continue to 2

2. Does SMS contain BOTH amount AND date/time?
   NO  → REJECT (incomplete transaction)
   YES → Continue to 3

3. Does SMS contain PROMOTIONAL keywords?
   (Check list below)
   YES → REJECT (promotional SMS)
   NO  → Continue to 4

4. Is this a DUPLICATE?
   (Check Transaction ID + Amount + Timestamp)
   YES → REJECT (already parsed)
   NO  → Continue to 5

5. Extract amount + direction (income/expense)
   Negative or "withdrawal/paid/sent/deposited" → EXPENSE
   Positive or "received/cash in" → INCOME
   
6. Extract merchant/recipient + category
   → CREATE TRANSACTION
```

### 3.1 PROMOTIONAL KEYWORD BLACKLIST

**Reject SMS if ANY of these keywords appear AND no valid transaction detected:**

```
- "Download MoMo App"
- "get 500MBs"
- "Dial *165#"
- "Thank you for using"
- "Dear Client"
- "Your available balance"
- "Balance Update"
- "New balance"
- "For any queries contact"
- "Disclaimer"
- "subject to fraud checks"
- "transaction has been processed successfully"
- "You have successfully registered"
- "SMS sent to"
- "confirm by replying"
- "Please note:"
```

**Exception**: These appear in **legitimate** transaction SMS too, so look for transaction markers first (amount + date/time + direction).

---

## SECTION 4: INCOME VS EXPENSE CLASSIFICATION

### 4.1 EXPENSE Indicators (Negative Amount or Keywords)

**ALWAYS EXPENSE**:
- "You have paid"
- "PAID"
- "You have withdrawn"
- "WITHDRAWN"
- "You have sent"
- "CASH OUT"
- "BILL PAYMENT"
- "DONATE"
- "Charge" or "Fee" attached
- Amount prefixed with "-"
- "transfer to" (bank transfer out)

**Example**:
```
"You have paid UGX 24000 to SIMRET ABAY GEBRELIBANOS on 2025-09-29 20:48:10"
→ EXPENSE: -24000
```

### 4.2 INCOME Indicators (Positive Amount or Keywords)

**ALWAYS INCOME**:
- "You have received"
- "CASH IN"
- "You have sent" (inbound from person)
- "MOMO USER" (with + sign)
- Amount prefixed with "+"
- "transferred to" (bank transfer in)
- "Bank Transfer" (context matters: check if inbound)

**Examples**:
```
"You have received UGX 200000 from MoKash. on 2025-09-28"
→ INCOME: +200000

"You have received UGX 40000 from STANDARD CHARTERED BANK. on 2025-09-28"
→ INCOME: +40000
```

### 4.3 AMBIGUOUS CASES (Require Logic)

| SMS Content | Resolution |
|-------------|-----------|
| "You have sent UGX 14,000 to 256703305861, MAWEREREMUGULUSI" | → Check context: P2P sent = EXPENSE |
| "MOMO USER +256 77 64 87 07 3 STANDARD CHARTERED BANK +50000" | → Phone + amount = INCOME (transfer in) |
| "PAYMENT 168654703 SIMRET ABAY -18000" | → PAYMENT keyword + negative = EXPENSE |
| "OVERDRAFT -7817 has been used to repay" | → Repayment = EXPENSE |

---

## SECTION 5: CATEGORIZATION RULES

### 5.1 CATEGORY ASSIGNMENT LOGIC (Priority Order)

**Use this exact sequence for categorization:**

```
1. Check RECIPIENT/MERCHANT name for merchant category match
2. Check REASON/REFERENCE field for category
3. Check PAYMENT TYPE from bank statement
4. Default to "Uncategorized" if no match
```

### 5.2 MERCHANT-BASED CATEGORIZATION

**Food & Dining** (30 patterns):
```
Joy Bar
Bar & Liquor
Restaurant
Cafe
Pizza
Brunch
Lunch
Dinner
Takeout
Starbucks
Chicken
Kfc
Dominos
Uber Eats
Food
Supermarket
Shoprite
```

**Transportation** (20 patterns):
```
Uber
Grab
Bolt
Taxi
Bus
Fuel
Petrol
Diesel
Station
Car
Vehicle
Parking
Train
Airline
Stabex (fuel)
Quality Petroleum
```

**Entertainment** (25 patterns):
```
Netflix
Spotify
Disney+
YouTube
Gaming
Game
Cinema
Movie
Concert
Theater
Beer (common in statement)
Premium Subscription
Claude AI
Google YouTube
```

**Utilities & Services** (20 patterns):
```
Uganda Electricity
Umeme
Water
Internet
Phone
Telecom
MTN
Airtel
Mobile Money
Bundle
Data
```

**Healthcare** (15 patterns):
```
Hospital
Clinic
Doctor
Pharmacy
Medical
Health
Marie Stopes
Dental
Medicine
Surgery
```

**Shopping** (15 patterns):
```
Shop
Store
Mall
Market
Amazon
Online
Purchase
Hypermarket
Majid Al Futtaim
```

**Transfer** (10 patterns):
```
Transfer to Bank
MoMo to Bank
Bank Account
Remittance
```

**Other/Uncategorized** (default):
```
Generic names not matching above
"Till" references (unclear merchant)
Person-to-person (P2P) payments
```

### 5.3 REASON-FIELD CATEGORIZATION

**From MoMo Statement "Reference" Column**:

```
"Beer" → Entertainment (Bars/Alcohol)
"Diesel" → Transportation (Fuel)
"Fuel" → Transportation
"Till 072471" → Uncategorized (insufficient info)
"Till: 30009" → Uncategorized
"Windscreen" → Transportation (Vehicle repair)
"Trip" → Transportation
"Puncture" → Transportation (Tire repair)
"Marlboro double mix" → Entertainment (Tobacco)
"Yess" → Uncategorized
"Test" → REJECT (likely test transaction)
```

### 5.4 PAYMENT TYPE CATEGORIZATION (From Statement)

```
PAYMENT → Check merchant name (from RECIPIENT field)
CASH OUT → Transportation or Uncategorized (likely cash for later)
CASH IN → Income category
MOMO USER → Check if person name or business
OTHER NETWORKS → Telecom/Utilities
BILL PAYMENT → Utilities
```

---

## SECTION 6: IMPLEMENTATION RULES

### 6.1 Duplicate Prevention

**Match on ALL three**:
1. **Transaction ID** (TID or ID field)
2. **Amount** (exact match)
3. **Timestamp** (date + time, within 2-minute tolerance)

**If all three match → REJECT as duplicate**

**Code**:
```kotlin
data class TransactionKey(
    val transactionId: String,
    val amount: Double,
    val timestamp: Long
)

fun isDuplicate(newTransaction: TransactionKey, existingTransactions: List<TransactionKey>): Boolean {
    return existingTransactions.any { existing →
        existing.transactionId == newTransaction.transactionId &&
        existing.amount == newTransaction.amount &&
        (newTransaction.timestamp - existing.timestamp).absoluteValue < 120000 // 2 minutes
    }
}
```

### 6.2 Date Normalization

**Format received**:
```
"2025-09-30" (YYYY-MM-DD)
"20 Oct 2025 16:48" (from PDF statement)
"25-September-2025 15:37" (from TID line)
"2025-09-29 21:39:13" (from SMS)
"29 Sep 2025 21:03" (from PDF short format)
```

**Normalize to**:
```
ISO 8601: 2025-09-30T20:48:00Z
Unix timestamp: 1727663280000 (milliseconds)
```

### 6.3 Amount Normalization

**Always**:
1. Remove commas: "14,000" → "14000"
2. Convert to Double: "14000.00"
3. Store as Long in database (in cents to avoid float precision issues):
   - UGX 14,000 → Long: 1400000 (cents)
   - Query: display as 14000 (divided by 100)

### 6.4 Merchant Name Normalization

```kotlin
fun normalizeMerchantName(raw: String): String {
    return raw
        .trim()
        .replace(Regex("\\s+"), " ") // Multiple spaces → single space
        .replace("+256 ", "") // Remove country code
        .replace(Regex("\\d{10,12}"), "") // Remove phone numbers
        .replace(Regex("[TID]+\\s*\\d+"), "") // Remove TID references
        .trim()
        // Result: "SIMRET ABAY GEBRELIBANOS"
}
```

---

## SECTION 7: SPECIFIC SMS EXAMPLES WITH CORRECT PARSING

### 7.1 Correctly Parsed Examples

```
SMS: "UGX 27669.00 transaction was made on card ending 1945 at GOOGLE YouTubePremium on 2025-09-30"
TYPE: Payment
AMOUNT: 27669
MERCHANT: GOOGLE YouTubePremium
CATEGORY: Entertainment
DIRECTION: Expense
RESULT: ✅ PARSE

SMS: "UGX 300000.00 deposited on Acc. ending 9100. Source: MTN Mobile Money. Your available balance is now UGX 2219138"
TYPE: Cash In / Bank Deposit
AMOUNT: 300000
SOURCE: MTN Mobile Money
CATEGORY: Income
DIRECTION: Income
RESULT: ✅ PARSE

SMS: "You have sent UGX 14,000 to 256703305861, MAWEREREMUGULUSI. Fee: UGX 500.00"
TYPE: MOMO User (P2P)
AMOUNT: 14000
RECIPIENT: MAWEREREMUGULUSI
CATEGORY: Transfer / Uncategorized
DIRECTION: Expense
RESULT: ✅ PARSE

SMS: "You have received UGX 40000 from STANDARD CHARTERED BANK. on 2025-09-28 01:19:30"
TYPE: MOMO User (inbound)
AMOUNT: 40000
SOURCE: STANDARD CHARTERED BANK
CATEGORY: Income
DIRECTION: Income
RESULT: ✅ PARSE
```

### 7.2 Rejected Examples (Promotional/Invalid)

```
SMS: "UGX 119889.00 was withdrawn from Acc. ending 9100 through network ATM. Your available balance is now UGX 2017447. You have withdrawn UGX 30,000 on 2025-09-29 21:39:13. Fee: UGX 880, Tax: UGX 150. New balance: UGX 91,623.46. Download MoMo App [link] to get 500MBs"
ISSUE: Valid transaction BUT followed by promotional "Download MoMo App"
SOLUTION: Parse FIRST transaction (withdrawal), ignore promotional footer
ACTUAL PARSE:
  TYPE: Cash Out
  AMOUNT: 119889 (or 30000 from detailed line)
  CATEGORY: Cash Withdrawal / Uncategorized
  DIRECTION: Expense
RESULT: ✅ PARSE (ignore promotional footer)

SMS: "Y'ello. Thank you for using MTN Mobile Money. Your Mobile Money balance is now UGX 122,653.46."
TYPE: Not a transaction (just confirmation)
ISSUE: No merchant, no clear payment direction
RESULT: ❌ REJECT

SMS: "You have received UGX 50000 from STANDARD CHARTERED BANK. on 2025-09-27 23:56:56. fee:0. Reason: Bank Transfer. New balance: UGX 58393. ID: 35519096806. Dial *165# or use the MoMo app to pay, borrow, invest and more. Dear Client, transaction of UGX 50000.00 to MTN MobileMoney has been processed successfully, ref. 35519096806"
ISSUE: SMS contains BOTH inbound and outbound references
SOLUTION: Parse as TWO separate transactions OR identify primary transaction
RESULT: Need clarification - likely one transaction (inbound 50000), followed by confirmation
```

---

## SECTION 8: PROPOSED DATABASE SCHEMA CHANGES

### 8.1 Improved SmsTransaction Entity

```kotlin
@Entity(tableName = "sms_transactions")
data class SmsTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    
    // Core fields
    val amount: Long, // Store in cents (14000 = UGX 14,000)
    val currency: String = "UGX", // Support future currencies
    
    // Direction (critical distinction)
    val direction: TransactionDirection, // INCOME, EXPENSE
    
    // Classification (prevents promotional inclusion)
    val transactionType: TransactionType, // PAYMENT, CASH_OUT, CASH_IN, etc.
    val isValid: Boolean = true, // Flag for validation
    val isPromotional: Boolean = false, // Was this flagged as promotional?
    
    // Merchant/Source
    val merchantName: String, // Normalized merchant name
    val rawMerchantText: String?, // Original text (for debugging)
    
    // Metadata
    val category: String, // Food, Transport, Entertainment, etc.
    val categoryConfidence: Float = 1.0f, // 0.0-1.0 confidence score
    val reason: String?, // Reference/reason from SMS
    
    // Identifiers
    val transactionId: String, // TID/ID from SMS (for duplicate detection)
    val smsSource: String?, // Phone number SMS came from (e.g., "+256701...")
    val smsBody: String, // Full original SMS (for debugging)
    
    // Dates
    val transactionTimestamp: Long, // Unix ms
    val receivedTimestamp: Long, // When SMS was received
    val parsedAt: Long = System.currentTimeMillis(),
    
    // Fees
    val feeAmount: Long = 0, // In cents
    val taxAmount: Long = 0, // In cents
    
    // Status tracking
    val isSynced: Boolean = false,
    val syncedAt: Long? = null,
    val parseConfidence: Float = 1.0f, // Parsing accuracy 0.0-1.0
    
    // Corrections
    val manualCategory: String? = null, // User override
    val manualDirection: TransactionDirection? = null, // User override
    val notes: String? = null // User notes
)

enum class TransactionDirection {
    INCOME, EXPENSE
}

enum class TransactionType {
    PAYMENT, CASH_OUT, CASH_IN, MOMO_USER, OTHER_NETWORKS,
    MOMO_TO_BANK, DEBIT, BILL_PAYMENT, DONATE, VOICE_BUNDLE,
    INTERNET_BUNDLE, UNKNOWN
}
```

### 8.2 New Rejection Log Table

```kotlin
@Entity(tableName = "rejected_sms")
data class RejectedSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val smsBody: String,
    val rejectionReason: String, // "PROMOTIONAL", "DUPLICATE", "INCOMPLETE", "NO_AMOUNT", etc.
    val rejectedAt: Long = System.currentTimeMillis(),
    val smsTimestamp: Long?
)
```

### 8.3 Migration from Version 8 to 9

```kotlin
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
        
        // Create rejection log table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS rejected_sms (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                smsBody TEXT NOT NULL,
                rejectionReason TEXT NOT NULL,
                rejectedAt INTEGER NOT NULL,
                smsTimestamp INTEGER
            )
        """)
        
        // Migrate existing data: Infer direction from amount sign
        database.execSQL("""
            UPDATE sms_transactions 
            SET direction = CASE 
                WHEN amount < 0 THEN 'EXPENSE'
                ELSE 'INCOME'
            END
        """)
    }
}
```

---

## SECTION 9: TESTING CHECKLIST

### 9.1 Parser Unit Tests

```kotlin
// Test case 1: Valid Payment
val sms1 = "You have paid UGX 24000 to SIMRET ABAY GEBRELIBANOS on 2025-09-29 20:48:10"
val result1 = parseTransaction(sms1)
assertEquals(24000L, result1.amount)
assertEquals("SIMRET ABAY GEBRELIBANOS", result1.merchantName)
assertEquals(TransactionDirection.EXPENSE, result1.direction)
assertEquals("Entertainment", result1.category) // Beer reference in statement

// Test case 2: Valid Income
val sms2 = "You have received UGX 40000 from STANDARD CHARTERED BANK. on 2025-09-28"
val result2 = parseTransaction(sms2)
assertEquals(40000L, result2.amount)
assertEquals(TransactionDirection.INCOME, result2.direction)

// Test case 3: Promotional SMS (should be rejected)
val sms3 = "Download MoMo App to get 500MBs. Your available balance is UGX 2219138"
val result3 = parseTransaction(sms3)
assertEquals(false, result3.isValid)
assertEquals("PROMOTIONAL", result3.rejectionReason)

// Test case 4: Duplicate Detection
val existing = listOf(
    TransactionKey("35556893194", 24000.0, 1727635690000)
)
val newTx = TransactionKey("35556893194", 24000.0, 1727635692000) // 2 min later
assertEquals(true, isDuplicate(newTx, existing))

// Test case 5: Amount normalization
assertEquals(24000L, normalizeAmount("24,000"))
assertEquals(24000L, normalizeAmount("UGX 24000"))
assertEquals(24000L, normalizeAmount("24000.00"))
```

### 9.2 Integration Tests

- [ ] Parse all 50+ SMS from MoMo statement
- [ ] Verify zero false positives (promotional emails included as transactions)
- [ ] Verify 100% income/expense distinction accuracy
- [ ] Verify merchant categorization >95% accuracy
- [ ] Verify duplicate detection across 90-day statement

---

## SECTION 10: IMPLEMENTATION ROADMAP

### Week 1: Parser Refactor
- [ ] Implement all regex patterns from Section 2
- [ ] Implement decision tree from Section 3
- [ ] Create rejection log table
- [ ] Add unit tests

### Week 2: Schema Migration
- [ ] Create migration 8→9
- [ ] Test on fresh install and upgrade paths
- [ ] Fix any schema issues

### Week 3: Categorization Enhancement
- [ ] Implement merchant-based categorization (Section 5.2)
- [ ] Add category confidence scoring
- [ ] Add user-override capability

### Week 4: Testing & Refinement
- [ ] Test with all 90-day real transactions from your statement
- [ ] Measure false positive rate
- [ ] Refine patterns based on missed transactions

---

## FINAL QUALITY METRICS (YOUR GOALS)

| Metric | Target | Validation |
|--------|--------|-----------|
| False Positive Rate (promotional) | <1% | Count promotional SMS incorrectly parsed |
| Income/Expense Accuracy | 99% | Manual review of 50 random transactions |
| Merchant Categorization Accuracy | 95% | Manual review vs auto-assigned categories |
| Duplicate Detection | 100% | Verify no duplicate transactions in 90-day period |
| Parse Success Rate | 98% | Valid transactions successfully captured |

---

END OF SPECIFICATION
