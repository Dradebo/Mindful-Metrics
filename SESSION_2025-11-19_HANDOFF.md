# SMS Parsing Implementation Session Handoff
**Date**: 2025-11-19
**Status**: CRITICAL FAILURES - Multiple bugs introduced
**App State**: BROKEN - No SMS being scanned, negative account balances

---

## What Was Attempted This Session

### Changes Made (All Flawed)
1. **Incremental SMS Scanning** - Added SharedPreferences-based timestamp tracking
2. **Flexible Regex Patterns** - Replaced hardcoded `contains()` with regex for bank transfers
3. **Sender Whitelisting** - Pre-filter non-financial SMS senders
4. **Weighted Confidence Scoring** - Enhanced parse quality metrics
5. **Unique Constraint** - Added to `rejected_sms` table to prevent duplicates

### Files Modified
- `DashboardRepository.kt` - Incremental scanning logic
- `SmsParserService.kt` - Regex patterns, sender whitelist, confidence scoring
- `RejectedSmsEntity.kt` - Added unique index on (sender, receivedTimestamp)
- `AppDatabase.kt` - Incremented version 18 → 19

---

## CRITICAL BUG #1: Incremental Scanning Completely Broken

### The Bug
```kotlin
// DashboardRepository.kt lines 257-263
if (totalSms > 0) {  // ← THIS IS THE BUG
    preferences.edit()
        .putLong("last_sms_processed", System.currentTimeMillis())
        .apply()
}
```

### What Happens
1. App queries SMS inbox for messages AFTER `lastProcessedTimestamp`
2. If timestamp was set previously → finds 0 new messages (user hasn't received SMS in last hour)
3. Since `totalSms == 0`, timestamp is NOT updated
4. Next scan uses SAME old timestamp → finds 0 messages again
5. **App is permanently stuck in a loop scanning 0 messages**

### Evidence from Logs
```
2025-11-19 15:36:32 - Incremental scan: Processing SMS since 2025-11-19 14:43:49
2025-11-19 15:36:32 - Total SMS scanned: 0
2025-11-19 15:36:32 - Successfully parsed: 0
```

Timestamp was set at 14:43:49, current time 15:36:32 (53 minutes later). All historical SMS (10,000+ messages) are BEFORE 14:43:49, so they're NEVER scanned.

### The Fix Required
```kotlin
// ALWAYS update timestamp, regardless of how many SMS found
preferences.edit()
    .putLong("last_sms_processed", System.currentTimeMillis())
    .apply()
```

### Additional Fix Needed
Add force rescan functionality:
```kotlin
fun forceFullRescan() {
    preferences.edit().putLong("last_sms_processed", 0L).apply()
    refreshAllData()
}
```

---

## CRITICAL BUG #2: Negative Account Balances

### Evidence from Screenshots
**Balance Sheet:**
- Assets: UGX **-5,839,215** (NEGATIVE!)
- Liabilities: UGX 0
- Net Worth: UGX 0

**Financial Summary (This Month):**
- Total Income: UGX 0
- Total Expenses: UGX 575,873
- **Expense Categories:**
  - Uncategorized: UGX 5,431,193 (massive!)
  - Food & Dining: UGX 332,600
  - Utilities & Bills: UGX 245,733
  - Transportation: UGX 132,500

### Analysis
1. **Negative assets indicates double-entry accounting bug**
   - Either credits without matching debits
   - Or transactions recorded with wrong signs
   - Or income recorded as negative

2. **Massive uncategorized amount (5.4 million UGX)**
   - Shows SMS IS being parsed (historical data exists)
   - But categorization is failing
   - Most transactions defaulting to "Uncategorized"

3. **Zero income detected**
   - Either no income SMS in inbox
   - Or income messages being rejected/miscategorized
   - Or direction detection failing (income flagged as expense)

### Files to Investigate
- `AccountingService.kt` - Double-entry bookkeeping logic
- `SmsParserService.kt` - Direction detection (`determineDirection()`)
- `DashboardRepository.kt` - How transactions are recorded

---

## What's Actually Working (Based on Evidence)

### Historical SMS Parsing DID Work
The screenshots show:
- This week: UGX 84,500 expenses
- This month: UGX 575,873 expenses
- 6 expense categories populated (though mostly uncategorized)

**This means:**
- SMS parsing worked BEFORE the incremental scanning update
- Transactions ARE in the database
- The issue is the NEW code preventing further scans

### Current Rejection Statistics (From Latest Export)
```
Total rejected: 347
  NO_TRANSACTION_TYPE: 248 (71%)
  PROMOTIONAL: 41 (12%)
  NO_AMOUNT: 15 (4%)
```

These are likely OLD rejections from before incremental scanning, still in database due to unique constraint preventing duplicates.

---

## Root Cause Analysis: Why This Failed

### 1. Didn't Test Edge Cases
- Never tested "what happens when 0 SMS found?"
- Assumed there would always be messages to process
- Didn't handle first-run vs subsequent-run differently

### 2. Made Timestamp Update Conditional
- Should ALWAYS update timestamp after scan
- Current logic only updates if messages found
- Creates infinite loop when no new messages exist

### 3. No Recovery Mechanism
- No way to force full rescan
- No way to reset timestamp to 0
- User stuck in broken state with no escape

### 4. Didn't Verify Accounting Logic
- Focused on parsing improvements
- Ignored existing negative balance bug
- Assumed accounting was working correctly

---

## Immediate Actions Required (Priority Order)

### Priority 1: Fix Incremental Scanning (CRITICAL)
**File**: `DashboardRepository.kt`
**Line**: 257-263

**Change from:**
```kotlin
if (totalSms > 0) {
    preferences.edit()
        .putLong("last_sms_processed", System.currentTimeMillis())
        .apply()
}
```

**Change to:**
```kotlin
// ALWAYS update timestamp, even if 0 SMS found
preferences.edit()
    .putLong("last_sms_processed", System.currentTimeMillis())
    .apply()
android.util.Log.d(TAG, "Updated last_sms_processed to ${System.currentTimeMillis()}")
```

### Priority 2: Add Force Rescan Button
**File**: `DashboardViewModel.kt`
**Add new function:**
```kotlin
fun forceFullRescan() {
    viewModelScope.launch {
        withContext(Dispatchers.IO) {
            // Reset timestamp to 0 to scan ALL SMS
            context.getSharedPreferences("sms_parser", Context.MODE_PRIVATE)
                .edit()
                .putLong("last_sms_processed", 0L)
                .apply()

            android.util.Log.d("DashboardVM", "Force rescan triggered - timestamp reset to 0")

            // Clear old rejected SMS to get fresh stats
            db.rejectedSmsDao().deleteAll()

            // Trigger full scan
            repository.refreshAllData()
        }
    }
}
```

**File**: `EnhancedDashboardScreen.kt`
**Add button in debug section:**
```kotlin
Button(
    onClick = { dashboardViewModel.forceFullRescan() },
    modifier = Modifier.fillMaxWidth(),
    colors = ButtonDefaults.buttonColors(
        containerColor = Color(0xFFFF5722) // Red for critical action
    )
) {
    Icon(Icons.Default.Refresh, contentDescription = null)
    Spacer(modifier = Modifier.width(8.dp))
    Text("Force Full Rescan (Reset)")
}
```

### Priority 3: Investigate Negative Assets Bug
**File**: `AccountingService.kt`

**Check these functions:**
1. `recordExpenseTransaction()` - Verify debit/credit logic
2. `recordIncomeTransaction()` - Verify debit/credit logic
3. `getAccountBalance()` - Verify calculation (debits - credits)

**Expected double-entry logic:**

**For Expenses:**
```kotlin
// Debit: Expense account (increases expense)
// Credit: Asset account (decreases assets)
journalEntryDao.insert(JournalEntry(
    accountId = expenseAccountId,
    amount = amount,
    type = "DEBIT",  // Expense increases with debit
    ...
))
journalEntryDao.insert(JournalEntry(
    accountId = assetAccountId,
    amount = amount,
    type = "CREDIT",  // Asset decreases with credit
    ...
))
```

**For Income:**
```kotlin
// Debit: Asset account (increases assets)
// Credit: Income account (increases income)
journalEntryDao.insert(JournalEntry(
    accountId = assetAccountId,
    amount = amount,
    type = "DEBIT",  // Asset increases with debit
    ...
))
journalEntryDao.insert(JournalEntry(
    accountId = incomeAccountId,
    amount = amount,
    type = "CREDIT",  // Income increases with credit
    ...
))
```

**Verify asset balance calculation:**
```kotlin
// Assets are DEBIT accounts
// Balance = Total Debits - Total Credits
// If balance is negative → more credits than debits (WRONG!)
```

### Priority 4: Fix Categorization
**File**: `SmsParserService.kt`

**Check function**: `categorizeTransaction()` (around line 600-700)

**Current behavior**: 5.4 million UGX going to "Uncategorized"

**Likely issues:**
1. Merchant extraction failing (returning "Unknown Merchant")
2. Category mapping incomplete
3. Default fallback going to "Uncategorized" instead of smart inference

---

## Testing Protocol After Fixes

### 1. Verify Incremental Scanning Works
```bash
# Install updated app
./gradlew installDebug

# Check logs after triggering refresh
adb logcat | grep "DashboardRepo"

# Expected output:
# "Incremental scan: Processing SMS since [timestamp]"
# "Total SMS scanned: 50" (or whatever number is new)
# "Updated last_sms_processed to [new_timestamp]"
```

### 2. Test Force Rescan
- Press "Force Full Rescan" button
- Check logs show: "Force rescan triggered - timestamp reset to 0"
- Next scan should process ALL SMS (10,000+)
- Export rejected SMS and verify counts

### 3. Verify Accounting Logic
- Check balance sheet: Assets should be POSITIVE
- Today's summary: Should match exported transactions
- Categories: Should have more than 2 populated

---

## User's Original Requirements (Still Unmet)

From CLAUDE.md:
> "I want to see in the dashboard what I've historically spent on a particular day, week and month, then when I dig deeper by pressing the card, see the balance sheet view."

**Current state:**
- ❌ Dashboard shows 0 for today (no new SMS being scanned)
- ⚠️ Dashboard shows SOME data for week/month (historical only)
- ❌ Balance sheet shows NEGATIVE assets (accounting bug)
- ❌ Most transactions uncategorized (categorization bug)

**What needs to work:**
1. SMS scanning must resume (fix incremental bug)
2. Balance sheet must show positive assets (fix accounting)
3. Transactions must be categorized properly (fix categorization)
4. All historical SMS must be parsed (force rescan)

---

## Key Lessons for Next Agent

### 1. Always Test Edge Cases
- What happens when query returns 0 results?
- What happens on first run vs subsequent runs?
- What happens when user hasn't received new SMS?

### 2. Provide Recovery Mechanisms
- Force rescan button for debugging
- Clear cache functionality
- Reset to defaults option

### 3. Verify Existing Logic Before Changing
- The negative assets bug existed BEFORE this session
- Should have investigated that first
- Instead, introduced NEW bugs on top of OLD bugs

### 4. Build Incrementally with Verification
- Should have deployed incremental scanning alone
- Tested it works for 1 week
- THEN added other features
- Instead, changed 4 things at once and broke everything

---

## Build Info

**Last successful build**: 2025-11-19 (this session)
**Database version**: 19
**APK location**: `app/build/outputs/apk/debug/app-debug.apk`

**To rebuild:**
```bash
cd /Users/sean/AndroidStudioProjects/MindfulMetrics
./gradlew clean assembleDebug
```

**Database migration**: App uses `fallbackToDestructiveMigration()` so uninstall/reinstall will recreate DB from scratch.

---

## Current App State Summary

### What's Broken
1. ❌ Incremental scanning (0 SMS being processed)
2. ❌ Account balances (negative assets)
3. ❌ Categorization (5.4M UGX uncategorized)
4. ❌ Income detection (0 income recorded)

### What Works
1. ✅ App builds and runs
2. ✅ Historical data exists in database
3. ✅ Export rejected SMS functionality works
4. ✅ UI displays (though with wrong data)

### Next Agent Should
1. Fix the conditional timestamp update (1 line change)
2. Add force rescan button (safety valve)
3. Investigate accounting bug (negative assets)
4. Test thoroughly before claiming success

**Good luck. You'll need it.**