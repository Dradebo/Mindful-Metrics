# MINDFUL METRICS - COMPREHENSIVE APPLICATION AUDIT

**Date:** 2025-11-20
**Database Version:** 20
**Build Version:** 1.0 (Debug)
**Status:** ❌ **CRITICAL ISSUES DETECTED**

---

## EXECUTIVE SUMMARY

The MindfulMetrics Android application is experiencing **severe functionality issues** across all three primary tracking systems. While the architecture is sound and follows MVVM patterns with Room database persistence, **the implementation is either incomplete or misconfigured**, resulting in zero or minimal data collection despite extensive codebase development.

### Critical Findings:
1. **SMS Parsing**: Context-aware parser implemented but likely rejecting most messages
2. **App Usage Tracking**: Fully implemented but requires special system permission that may not be granted
3. **Media Tracking**: Implemented but using incremental scanning that may prevent historical data from showing
4. **Database Version Churn**: Version 20 indicates significant schema instability
5. **UI/Data Disconnect**: Dashboard shows 0.0 for all metrics despite parsing infrastructure existing

---

## 1. SMS PARSING & FINANCIAL TRACKING

### 1.1 Expected Behavior
- Scan SMS inbox for financial messages from banks/mobile money providers
- Parse transaction details (amount, merchant, type, direction)
- Create double-entry journal entries for accounting
- Display daily/weekly financial summaries
- Support both auto-detection and user-configured templates

### 1.2 Actual Implementation

#### **Data Flow Pipeline:**
```
SMS Inbox
  → DashboardRepository.parseAndSaveSmsTransactions() [Lines 103-268]
  → SmsParserService.parseMessage() [Lines 185-288]
  → ParseResult.Success/Rejected
  → AccountingService.recordExpenseTransaction() or recordIncomeTransaction()
  → JournalEntry table + Account table
  → Dashboard displays TransactionSummary
```

#### **Incremental Scanning Mechanism (CRITICAL ISSUE #1):**
- **File:** `DashboardRepository.kt` Lines 128-138
- **Behavior:** Only processes SMS **NEWER than last scan timestamp**
- **Problem:** If `last_sms_processed` SharedPreference is set to recent timestamp, ALL historical SMS are skipped
- **Code Evidence:**
  ```kotlin
  val lastProcessedTimestamp = preferences.getLong("last_sms_processed", 0L)

  val cursor: Cursor? = context.contentResolver.query(
      Telephony.Sms.Inbox.CONTENT_URI,
      arrayOf(...),
      "${Telephony.Sms.DATE} > ?",  // ❌ ONLY NEW SMS
      arrayOf(lastProcessedTimestamp.toString()),
      "${Telephony.Sms.Inbox.DATE} DESC LIMIT 500"
  )
  ```
- **Impact:** User sees 0.0 for all financials because parser skips historical messages
- **Workaround Available:** "Force Full Rescan" button (Line 264 in `DashboardViewModel.kt`) resets timestamp to 0L

#### **Context-Aware SMS Parser (829 lines):**
- **File:** `SmsParserService.kt`
- **Status:** ✅ Fully implemented with sophisticated logic
- **Features:**
  1. **Sender Whitelisting** (Lines 157-179): Only processes messages from known financial senders (MTN, Airtel, MPESA, banks)
  2. **Promotional Filtering** (Lines 319-356): Multi-context detection for OTP, initiated transactions, pure marketing
  3. **Transaction Type Detection** (Lines 362-454): 11 different transaction types with context checks
  4. **Amount Extraction** (Lines 460-471): Multiple regex patterns for UGX/USh amounts
  5. **Merchant Extraction** (Lines 552-595): Transaction-type-specific patterns
  6. **Direction Detection** (Lines 614-653): INCOME vs EXPENSE classification
  7. **Category Assignment** (Lines 668-729): Merchant-based categorization with 6 category groups

#### **Rejection Tracking System:**
- **File:** `RejectedSmsEntity.kt` + `RejectedSmsDao.kt`
- **Purpose:** Debug why SMS aren't parsing
- **Storage:** All rejected messages saved to database with reason codes
- **Export:** Orange "Export Rejected SMS" button writes to `/Android/data/.../files/rejected_sms_*.txt`
- **Rejection Reasons:**
  - `NON_FINANCIAL_SENDER`: Not from known provider
  - `PROMOTIONAL`: Detected as marketing/OTP/initiated transaction
  - `NO_TRANSACTION_TYPE`: Couldn't determine transaction type
  - `NO_AMOUNT`: No UGX amount found in message

#### **Double-Entry Accounting System:**
- **File:** `AccountingService.kt`
- **Status:** ✅ Fully implemented
- **Chart of Accounts:** 23 default accounts across 5 types (Asset, Liability, Equity, Income, Expense)
- **Account Types:**
  - **Assets** (3): Mobile Money, Bank Account, Cash
  - **Income** (3): Salary, Business Income, Other Income
  - **Expenses** (17): Food & Dining, Transportation, Utilities, Shopping, Health, Entertainment, Software, etc.
- **Transaction Recording:**
  - **Expense:** Debit expense account, Credit asset account (e.g., Debit "Food & Dining", Credit "Mobile Money")
  - **Income:** Debit asset account, Credit income account (e.g., Debit "Mobile Money", Credit "Salary")
- **Duplicate Prevention:** Uses `sourceTransactionId` (TID from SMS or generated hash) to skip already-recorded transactions
- **Auto-Account Creation:** If merchant name doesn't match existing account, creates new expense account automatically (Lines 91-100)

#### **Balance Calculations (SQL):**
- **File:** `JournalEntryDao.kt` Lines 39-77
- **Formula:**
  - **ASSET/EXPENSE:** Balance = Debits - Credits (positive = debit balance)
  - **LIABILITY/INCOME/EQUITY:** Balance = Credits - Debits (positive = credit balance)
- **Known Issue:** Complex CASE statements in SQL may produce unexpected results for LIABILITY/INCOME/EQUITY accounts
- **Evidence:** Dashboard shows negative balances in some scenarios (mentioned in docs)

### 1.3 Current State

**Status:** ❌ **BROKEN - Zero transactions displayed**

**Evidence from Logs (CLAUDE.md archived logs):**
```
Total SMS scanned: 4332
Successfully parsed: 0 (0.0% success rate)
  Via auto-detection: 0
  Via template matching: 0
Duplicates skipped: 1885
Failed to parse: 2447
```

**Root Causes:**
1. **Incremental Scanning:** `last_sms_processed` timestamp set to recent date, skipping all historical SMS
2. **Overly Aggressive Filtering:** Context-aware parser may be rejecting valid transactions as PROMOTIONAL
3. **Template System Unused:** Despite 15 SMS templates configured in database, auto-detection takes precedence
4. **Sender Detection Issues:** Short codes (166, 185, 188) may not match whitelisted senders properly

**User Impact:**
- Dashboard shows **Expenses: 0.0, Income: 0.0, Net: 0.0** for today
- Dashboard shows **Expenses: 0.0, Income: 0.0, Net: 0.0** for this week
- No financial transaction history available
- User cannot track spending patterns or budget

### 1.4 Data Dependencies

**SMS Parsing requires:**
1. ✅ `READ_SMS` permission (requested in `MainActivity.kt` Line 79)
2. ✅ SMS templates configured OR auto-detection enabled (both present)
3. ❌ `last_sms_processed` timestamp = 0 to scan ALL messages (currently set to recent date)
4. ❌ SMS matching parser patterns (currently 0% success rate)

**Accounting System requires:**
1. ✅ Default accounts initialized (`AccountingService.initializeDefaultAccounts()`)
2. ❌ Successful SMS parsing to create journal entries
3. ✅ Database tables: `accounts`, `journal_entries`

### 1.5 Known Bugs & Issues

**Bug #1: Incremental Scanning Prevents Historical Data**
- **Location:** `DashboardRepository.kt` Line 129
- **Impact:** User must press "Force Full Rescan" to see any historical transactions
- **Fix:** Default `last_sms_processed` to 0L or prompt user on first install

**Bug #2: 0% Success Rate Despite 4332 SMS**
- **Location:** Parser rejecting ALL messages
- **Symptoms:** 1885 duplicates suggests some messages were processed previously but not showing in DB
- **Fix:** Need to export rejected SMS and analyze rejection reasons

**Bug #3: Duplicate Detection Broken**
- **Evidence:** 1885 duplicates skipped but 0 successfully parsed
- **Theory:** Duplicates detected in database but not visible in UI queries
- **Location:** `JournalEntryDao.getJournalEntryBySourceId()` returning false positives

**Bug #4: SQL Balance Calculation Issues**
- **Location:** `JournalEntryDao.kt` Lines 39-77
- **Symptom:** Negative balances for asset accounts
- **Cause:** Complex CASE statement logic for different account types

**Bug #5: Auto-Created Accounts Creating Clutter**
- **Location:** `AccountingService.recordTransaction()` Lines 91-100
- **Impact:** Each merchant becomes separate account (e.g., "JOY BAR", "BAR & LIQUOR" instead of "Food & Dining")
- **Category Normalization Missing:** Should map to predefined categories, not create new accounts

---

## 2. APP USAGE TRACKING

### 2.1 Expected Behavior
- Track foreground time for selected apps using `UsageStatsManager`
- Categorize apps into 19 predefined categories (Productivity, Social Media, Entertainment, etc.)
- Calculate productivity score (productive time / total time * 100)
- Display top 5 apps on dashboard with usage time
- Show detailed analytics in App Usage Analysis screen

### 2.2 Actual Implementation

#### **Data Flow Pipeline:**
```
UsageStatsManager (Android System)
  → AppUsageService.collectAndSaveUsageAnalytics() [Lines 65-114]
  → Filter by tracked apps from onboarding
  → Lookup app category from AppCategoryDao
  → Save to AppUsageAnalytics table
  → Dashboard displays via ViewModel
```

#### **App Categorization System:**
- **File:** `AppCategoryMapper.kt` (referenced but not read - part of model package)
- **Categories:** 19 types including Productivity, Social Media, Entertainment, Communication, Games, etc.
- **Pre-mapped Apps:** 100+ popular apps with category assignments
- **Productivity Scoring:**
  - **Productive Categories:** Productivity, Education, Business, Health & Fitness, Finance
  - **Non-Productive:** Social Media, Entertainment, Games
  - **Score:** (Productive Time / Total Time) * 100

#### **Tracked Apps Configuration:**
- **Storage:** `TrackedApp` entity in database
- **Selection:** User selects which apps to monitor during onboarding
- **Default Apps:** 10 pre-configured (WhatsApp, Instagram, Facebook, Chrome, YouTube, etc.)
- **Filter Logic:** Only apps where `isSelected = true` are tracked

#### **Data Collection:**
- **Frequency:** Every 4 hours via `DataSyncWorker` + manual refresh
- **Time Range:** Start of today (00:00:00) to current time
- **Query:** `usageStatsManager.queryUsageStats(INTERVAL_DAILY, startTime, endTime)`
- **Storage:** `AppUsageAnalytics` table with daily granularity

### 2.3 Current State

**Status:** ⚠️ **PARTIALLY WORKING - Requires special permission**

**Evidence from Dashboard:**
- Total Screen Time: Shows formatted time or "0h 0m"
- Top 5 apps listed from tracked apps
- Shows "No usage today" for apps without data

**Critical Dependency:**
- **Permission:** `PACKAGE_USAGE_STATS` - Cannot be requested via standard runtime dialog
- **User Action Required:** Must manually grant in **Settings → Special app access → Usage access**
- **Default State:** Denied (app cannot access usage data)
- **Verification:** `MainActivity.kt` does NOT request this permission (only SMS and Media)

**Configuration Dependencies:**
1. ✅ Tracked apps selected in onboarding (11 default apps)
2. ❌ `PACKAGE_USAGE_STATS` permission granted manually by user
3. ✅ `AppCategory` table initialized with app mappings
4. ✅ `AppUsageAnalytics` table exists for storage

**User Impact:**
- If permission NOT granted: Dashboard shows "0h 0m" for all apps, "No usage today" placeholders
- If permission granted: Should show actual usage data

### 2.4 Data Dependencies

**App Usage Collection requires:**
1. ✅ Tracked apps configured (`OnboardingDao.getAllTrackedApps()`)
2. ❌ **CRITICAL:** `PACKAGE_USAGE_STATS` permission granted manually
3. ✅ `AppCategoryDao` initialized with category mappings
4. ✅ `AppUsageAnalyticsDao` table created

**Dashboard Display requires:**
1. ✅ `TrackedApp` entries in database
2. ❌ `AppUsageAnalytics` entries with today's date
3. ✅ ViewModel query: `repository.getTodayAppUsage()`

### 2.5 Known Issues

**Issue #1: Permission Never Requested**
- **Location:** `MainActivity.kt` only requests `READ_SMS` and `READ_MEDIA_IMAGES`
- **Impact:** User may never know they need to grant special permission
- **Fix:** Add UI prompt or onboarding step to direct user to Settings

**Issue #2: No Fallback UI for Missing Permission**
- **Dashboard:** Shows "0h 0m" with no explanation why
- **Fix:** Check permission status and show informative message

**Issue #3: Launch Count Simplified**
- **Location:** `AppUsageService.kt` Line 104
- **Code:** `launchCount = usageStat.lastTimeUsed.let { if (it > 0) 1 else 0 }`
- **Problem:** Not actually counting launches, just binary "used today or not"

---

## 3. IMAGE/MEDIA TRACKING

### 3.1 Expected Behavior
- Count new images added to selected folders (Instagram, Screenshots, Downloads, Camera, etc.)
- Track daily image counts with incremental scanning
- Show folder-specific breakdown
- Display today's count on dashboard

### 3.2 Actual Implementation

#### **Data Flow Pipeline:**
```
MediaStore.Images.Media.EXTERNAL_CONTENT_URI
  → DashboardRepository.countAndSaveNewImages() [Lines 377-393]
  → getAllImagesFromStartOfToday() [Lines 421-499]
  → Query images WHERE date_added >= start_of_today
  → Filter by tracked folders
  → Save to DailyImageCount + FolderImageCount tables
```

#### **Folder Selection:**
- **Configuration:** `TrackedFolder` entities from onboarding
- **Default Folders:** 5 pre-configured (Instagram, Screenshots, Downloads, WhatsApp Images, Camera)
- **Path Matching:** Uses `isImageInFolder()` helper (Lines 409-419) for case-insensitive path comparison

#### **Incremental Counting:**
- **Strategy:** Only count images from START OF TODAY (00:00:00), not since last scan
- **Timestamp:** `lastScanTimestamp` updated on each scan but NOT used for filtering
- **Code Evidence:**
  ```kotlin
  // Lines 382-383
  val startOfTodayTimestamp = getStartOfTodayTimestamp()
  val totalCountToday = getAllImagesFromStartOfToday(startOfTodayTimestamp)
  ```

#### **Storage:**
- **DailyImageCount:** Overall daily count for all tracked folders
- **FolderImageCount:** Per-folder breakdown (separate table)
- **Date Format:** `yyyy-MM-dd` string for grouping

### 3.3 Current State

**Status:** ⚠️ **WORKING but May Show Zero**

**Reasons for Zero Count:**
1. **No New Images Today:** If user hasn't saved any images since 00:00:00 today, count = 0 (WORKING AS DESIGNED)
2. **Permission Denied:** `READ_MEDIA_IMAGES` (API 33+) or `READ_EXTERNAL_STORAGE` not granted
3. **No Folders Configured:** `TrackedFolder` table empty (should have 5 defaults)
4. **Path Mismatch:** Folder paths don't match actual image locations

**Dashboard Display:**
- Shows integer count (e.g., "42" images today)
- Manual refresh button available
- "This Week" shows "Loading..." (not implemented)

### 3.4 Data Dependencies

**Image Counting requires:**
1. ✅ `READ_MEDIA_IMAGES` (API 33+) or `READ_EXTERNAL_STORAGE` permission
2. ✅ Tracked folders configured (`OnboardingDao.getAllTrackedFolders()`)
3. ✅ MediaStore access via ContentResolver
4. ❌ Images saved to tracked folders today (user-dependent)

**Dashboard Display requires:**
1. ✅ `DailyImageCount` entry for today's date
2. ✅ ViewModel query: `repository.getDailyImageCountToday()`

### 3.5 Known Issues

**Issue #1: Zero Count is Normal Behavior**
- **Reason:** Only counts images from START OF TODAY, not cumulative
- **User Confusion:** "Why does it say 0 when I have thousands of photos?"
- **Clarification Needed:** UI should indicate "New images today" not just "Images today"

**Issue #2: Weekly Count Not Implemented**
- **Location:** `EnhancedDashboardScreen.kt` Line 371
- **Code:** `value = "Loading..." // TODO: Add weekly count`
- **Impact:** Incomplete feature visible to user

**Issue #3: Historical Data Not Accessible**
- **Problem:** No way to view past daily counts in UI
- **Database:** `DailyImageCount` table stores historical data but no screen displays it
- **Missing:** Media Analysis screen implementation incomplete

---

## 4. ONBOARDING SYSTEM

### 4.1 Expected Behavior
- Guide new users through 3 configuration screens
- Configure SMS templates for transaction parsing
- Select apps to track for usage monitoring
- Select folders to monitor for media counting
- Initialize database with user's choices
- Mark onboarding as complete to show dashboard

### 4.2 Actual Implementation

#### **Onboarding Flow:**
```
MainActivity checks OnboardingState.isCompleted
  → If false: Navigate to "sms_template" screen
  → SmsTemplateScreen: Configure SMS parsing
    → User selects sample SMS or auto-detects patterns
    → Save to SmsTemplate table
    → Navigate to "app_selection"
  → AppSelectionScreen: Choose apps to track
    → Select from installed apps
    → Save to TrackedApp table
    → Navigate to "folder_selection"
  → FolderSelectionScreen: Choose folders to monitor
    → Select from media folders
    → Save to TrackedFolder table
    → Call OnboardingViewModel.completeOnboarding()
      → Set OnboardingState.isCompleted = true
      → Trigger DashboardRepository.refreshAllData()
    → Navigate to "dashboard"
```

#### **Onboarding State Storage:**
- **Entity:** `OnboardingState` (single row, id=1)
- **Fields:**
  - `isCompleted`: Overall onboarding status
  - `smsTemplateConfigured`: SMS screen completed
  - `appsSelected`: App selection screen completed
  - `foldersSelected`: Folder selection screen completed
  - `lastUpdated`: Timestamp of last change

#### **Default Data Initialization:**
- **Location:** `DashboardRepository.initializeDefaultTrackingDataIfNeeded()` Lines 273-340
- **Trigger:** Called during `refreshAllData()` if ALL tracking lists are empty
- **Defaults:**
  - **SMS Template:** 1 MPESA template
  - **Tracked Apps:** 10 popular apps (WhatsApp, Instagram, Facebook, Twitter, YouTube, Spotify, Netflix, Chrome, Outlook, Slack)
  - **Tracked Folders:** 5 common folders (Instagram, Screenshots, Downloads, WhatsApp Images, Camera)

#### **Settings Integration:**
- **Settings Screen:** Allows re-configuration post-onboarding
- **Reuses Onboarding Screens:** Same `SmsTemplateScreen`, `AppSelectionScreen`, `FolderSelectionScreen`
- **Navigation:** Settings → SMS Settings/App Settings/Folder Settings → Same onboarding UI

### 4.3 Current State

**Status:** ✅ **WORKING**

**Evidence:**
- User has completed onboarding (dashboard showing, not onboarding screens)
- 11 tracked apps configured
- 13 tracked folders configured
- 15 SMS templates configured

**Configuration Snapshot (from logs):**
```
SMS Templates: 15
Tracked Apps: 11
Tracked Folders: 13
```

### 4.4 Data Dependencies

**Onboarding Navigation requires:**
1. ✅ `OnboardingState` table exists
2. ✅ `OnboardingDao.getOnboardingState()` query works
3. ✅ Navigation graph in `MainActivity.kt` configured correctly

**Dashboard Access requires:**
1. ✅ `OnboardingState.isCompleted = true`
2. ⚠️ Configuration data present (templates, apps, folders) - **present but not producing data**

### 4.5 Known Issues

**Issue #1: Default Data May Overwrite User Choices**
- **Location:** `initializeDefaultTrackingDataIfNeeded()` Line 280
- **Condition:** Only initializes if ALL lists are empty
- **Risk:** If user deletes all entries, defaults overwrite without warning

**Issue #2: No Validation of User Patterns**
- **SMS Templates:** User can enter invalid regex that will never match
- **No Testing:** No way to test template against SMS before saving

**Issue #3: Onboarding Can Be Bypassed**
- **Settings:** User can access settings and reconfigure without completing onboarding
- **Impact:** May lead to inconsistent state

---

## 5. DASHBOARD & UI

### 5.1 Expected Behavior
- Single screen displaying 3 metric cards (Money, App Usage, Media)
- Pull-to-refresh gesture triggers data sync
- Manual refresh buttons per card
- Tap card to navigate to detailed analysis screen
- Action buttons for debug, settings, and data management

### 5.2 Actual Implementation

#### **Dashboard Architecture:**
```
EnhancedDashboardScreen (Composable)
  ↓ viewModel: DashboardViewModel
  ↓ repository: DashboardRepository
  ↓ service layer: AccountingService, AppUsageService, SmsParserService
  ↓ DAOs: JournalEntryDao, AppUsageAnalyticsDao, DailyImageCountDao, etc.
  ↓ Database: Room (11 entities, version 20)
```

#### **Data Refresh Mechanism:**
1. **Pull-to-Refresh:** Sets `isRefreshing = true`, calls `refreshDashboardData()`
2. **Manual Refresh per Card:** Individual refresh buttons call specific methods
3. **Auto-Refresh:** None (only refreshes when user initiates)
4. **Background Sync:** `DataSyncWorker` runs every 4 hours via WorkManager

#### **State Management:**
- **ViewModel StateFlows:**
  - `todayFinancials: TransactionSummary?`
  - `weekFinancials: TransactionSummary?`
  - `newImageCountToday: Int?`
  - `appUsageAnalytics: List<AppUsageAnalytics>`
  - `trackedApps: List<TrackedApp>`
- **Null Handling:** Uses `?:` Elvis operator with defaults (e.g., `0.0`, `emptyList()`)

#### **Spending Card:**
- **Displays:**
  - Today: Money Out (Spent), Money In (Received), Net
  - This Week: Money Out (Spent), Money In (Received), Net
- **Color Coding:**
  - Green: Net > 0 (positive cash flow)
  - Red: Net < 0 (negative cash flow)
  - Neutral: Net = 0
- **Data Source:** `TransactionSummary` from `AccountingService.getSimpleTransactionSummary()`

#### **App Usage Card:**
- **Displays:**
  - Total Screen Time (sum of all apps)
  - Top 5 tracked apps with usage time or "No usage today"
- **Data Source:** `List<AppUsageAnalytics>` filtered by tracked apps
- **Format:** Hours and minutes (e.g., "2h 34m")

#### **Media Card:**
- **Displays:**
  - Images Today (integer count)
  - This Week: "Loading..." (not implemented)
- **Data Source:** `DailyImageCount` for today's date

#### **Action Buttons:**
1. **Refresh All:** Calls `refreshDashboardData()` - re-scans SMS, app usage, images
2. **Settings:** Navigates to settings screen
3. **Export Rejected SMS:** ⚠️ Writes rejected SMS to file for debugging
4. **Force Full Rescan:** ⚠️ Resets `last_sms_processed` to 0 and re-parses ALL SMS
5. **Debug:** Prints configuration state to console
6. **Clear Data:** ⚠️ **DANGEROUS** - Calls `db.clearAllTables()`, wipes entire database

### 5.3 Current State

**Status:** ✅ **UI WORKING** but ❌ **DATA NOT SHOWING**

**Observed Behavior:**
- Dashboard loads successfully
- Pull-to-refresh works (animation shows)
- Cards render correctly
- Buttons are clickable
- **BUT:** All metrics show zero or empty

**Display Values:**
```
Money Tracking:
  Today:
    💸 Money Out (Spent): UGX 0
    💰 Money In (Received): UGX 0
    📊 Net Today: UGX 0
  This Week:
    💸 Money Out (Spent): UGX 0
    💰 Money In (Received): UGX 0
    📊 Net This Week: UGX 0

App Usage Analysis:
  Total Screen Time: 0h 0m
  [List of tracked apps with "No usage today"]

Media Activity Analysis:
  Images Today: 0
  This Week: Loading...
```

### 5.4 Navigation Structure

**Main Navigation:**
```
dashboard (start)
  → spending_analysis (SpendingAnalysisScreen)
  → app_usage_analysis (AppUsageAnalysisScreen)
  → media_analysis (MediaAnalysisScreen)
  → settings (SettingsScreen)
    → settings_sms (reuses SmsTemplateScreen)
    → settings_apps (reuses AppSelectionScreen)
    → settings_folders (reuses FolderSelectionScreen)
```

**Onboarding Navigation:**
```
sms_template (start if not completed)
  → app_selection
  → folder_selection
  → dashboard (after completeOnboarding())
```

### 5.5 Known Issues

**Issue #1: Clear Data Button Too Dangerous**
- **Location:** `DashboardViewModel.clearBadTransactionData()` Line 143
- **Action:** `db.clearAllTables()` - **WIPES ENTIRE DATABASE**
- **No Confirmation:** User can accidentally tap and lose all data
- **Should:** Clear only specific tables or require confirmation dialog

**Issue #2: No Loading States**
- **Problem:** When data is loading, cards show 0.0 with no spinner/indicator
- **User Experience:** Can't tell if loading or actually zero

**Issue #3: Error Handling Missing**
- **No Error Messages:** If refresh fails, no feedback to user
- **Silent Failures:** Permission denials, parse errors, DB errors are invisible

**Issue #4: "This Week" Not Implemented for Media**
- **Location:** `MediaMetricsCard` Line 371
- **Code:** `value = "Loading..." // TODO: Add weekly count`
- **Should:** Either implement or remove label

---

## 6. SETTINGS & CONFIGURATION

### 6.1 Expected Behavior
- Central settings screen with navigation to sub-screens
- Reconfigure SMS templates without full onboarding reset
- Modify tracked app list
- Change monitored folder list
- Persist all changes to database

### 6.2 Actual Implementation

#### **Settings Screen:**
- **File:** `SettingsScreen.kt` (referenced but not read fully)
- **Navigation Options:**
  1. SMS Template Settings → `SmsTemplateScreen`
  2. App Selection Settings → `AppSelectionScreen`
  3. Folder Selection Settings → `FolderSelectionScreen`
- **Reuses Onboarding UI:** Same screens, different navigation context

#### **Settings Persistence:**
- **ViewModel:** `SettingsViewModel` manages state
- **Repository:** `SettingsRepository` handles data operations
- **DAOs:** Reuses `OnboardingDao` for configuration data

### 6.3 Current State

**Status:** ⚠️ **PARTIALLY IMPLEMENTED**

**Available Settings:**
- ✅ SMS template management
- ✅ App selection modification
- ✅ Folder selection modification
- ❌ No general app settings (currency, date format, etc.)
- ❌ No backup/restore functionality
- ❌ No data export (except rejected SMS debug export)

### 6.4 Known Issues

**Issue #1: No General Settings**
- **Missing:** App theme, language, currency selection
- **Hardcoded:** Currency is always "UGX", dates always device locale

**Issue #2: No Data Management**
- **Missing:** Clear specific data (e.g., just SMS transactions)
- **Dangerous:** Only option is "Clear Data" which wipes everything

---

## 7. BACKGROUND PROCESSING

### 7.1 Expected Behavior
- Automatically sync data every 4 hours
- Parse new SMS transactions
- Collect app usage stats
- Count new images
- No user interaction required

### 7.2 Actual Implementation

#### **DataSyncWorker:**
- **File:** `workers/DataSyncWorker.kt`
- **Trigger:** WorkManager periodic work request (4-hour interval)
- **Scheduled In:** `MainActivity.scheduleBackgroundDataSync()` Lines 97-107
- **Policy:** `KEEP` - doesn't replace existing work

#### **Worker Execution:**
```kotlin
class DataSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val db = DatabaseProvider.getDatabase(applicationContext)
        val repository = DashboardRepository(applicationContext, db)
        repository.refreshAllData()
        return Result.success()
    }
}
```

### 7.3 Current State

**Status:** ⚠️ **LIKELY NOT RUNNING**

**Reasons:**
1. **Battery Optimization:** Android may restrict background work
2. **Doze Mode:** Device in sleep mode disables periodic work
3. **No Verification:** No way to check if worker actually ran
4. **No Logs:** Worker doesn't log execution times

**Evidence:**
- Dashboard data only updates on manual refresh
- No automatic population of data over time

### 7.4 Known Issues

**Issue #1: No Background Work Verification**
- **Missing:** Last sync timestamp display
- **User Feedback:** Can't tell if background sync is working

**Issue #2: Battery Impact Unknown**
- **No Metrics:** Don't know how much battery worker consumes
- **4-Hour Interval:** May be too frequent for battery life

**Issue #3: Constraint Not Configured**
- **Missing:** Network constraints, charging constraints
- **Risk:** Worker may run on metered connection or low battery

---

## 8. DATABASE ARCHITECTURE

### 8.1 Schema Overview

**Database Version:** 20 (as of 2025-11-20)
**Migration Strategy:** `fallbackToDestructiveMigration()` - **WIPES DATA ON SCHEMA CHANGE**

#### **Entities (11 total):**

1. **DailyImageCount** - Daily image counts
   Fields: `date, count, timestamp, lastScanTimestamp`

2. **OnboardingState** - Onboarding completion status
   Fields: `id, isCompleted, smsTemplateConfigured, appsSelected, foldersSelected, lastUpdated`

3. **SmsTemplate** - User-configured SMS parsing templates
   Fields: `id, originalMessage, sender, amountPattern, recipientPattern, sourcePattern, balancePattern, transactionType, defaultDebitAccount, defaultCreditAccount, isActive, createdAt`

4. **TrackedApp** - Apps selected for usage monitoring
   Fields: `packageName (PK), appName, isSelected, addedAt`

5. **TrackedFolder** - Folders selected for image counting
   Fields: `folderPath (PK), displayName, isSelected, addedAt`

6. **Account** - Chart of accounts for double-entry bookkeeping
   Fields: `id, name, accountType, description, isActive, parentAccountId, createdAt`

7. **JournalEntry** - Double-entry journal transactions
   Fields: `id, debitAccountId, creditAccountId, amount, description, transactionDate, sourceTransactionId, createdAt`

8. **AppCategory** - App category metadata
   Fields: `packageName (PK), appName, category, isProductive, isTracked, customName, createdAt`

9. **AppUsageAnalytics** - Enhanced app usage data
   Fields: `id, packageName, date, totalForegroundTimeMs, launchCount, category, isProductiveTime, createdAt`

10. **FolderImageCount** - Per-folder image breakdown
    Fields: `id, date, folderPath, folderName, count, createdAt`

11. **RejectedSmsEntity** - Rejected SMS for debugging
    Fields: `id, sender, smsBody, rejectionReason, receivedTimestamp, createdAt`

### 8.2 Database Version History

**Version 20:** Fixed balance calculation for LIABILITY/INCOME/EQUITY accounts
**Version 17:** (mentioned in logs) - Unknown change
**Version 14:** (mentioned in docs) - Original schema

**⚠️ CRITICAL ISSUE:** **Version jumped from 14 → 17 → 20 in short time**
**Impact:** Indicates significant schema instability and frequent migrations
**Risk:** User data lost multiple times during development

### 8.3 DAOs (8 total)

1. `DailyImageCountDao` - Daily image count queries
2. `OnboardingDao` - Onboarding configuration queries
3. `AccountDao` - Account CRUD operations
4. `JournalEntryDao` - Journal entry queries and balance calculations
5. `AppCategoryDao` - App category metadata queries
6. `AppUsageAnalyticsDao` - App usage analytics queries
7. `FolderImageCountDao` - Folder-specific image count queries
8. `RejectedSmsDao` - Rejected SMS tracking queries

### 8.4 Complex Queries

**Most Complex:** `JournalEntryDao.getAccountBalancesByType()` Lines 50-77
**Purpose:** Calculate balances for each account of a specific type
**Complexity:** Nested CASE statements for different account types
**Risk:** SQL logic errors causing incorrect balances

### 8.5 Known Issues

**Issue #1: Destructive Migrations**
- **Location:** `AppDatabase.kt` - No manual migrations defined
- **Impact:** Every schema change wipes user data
- **Should:** Implement proper migration paths

**Issue #2: No Indices**
- **Missing:** Indices on frequently queried columns
- **Columns needing indices:**
  - `journal_entries.transactionDate`
  - `journal_entries.sourceTransactionId`
  - `app_usage_analytics.date`
  - `daily_image_counts.date`

**Issue #3: No Foreign Key Constraints**
- **Risk:** Orphaned records (e.g., journal entries referencing deleted accounts)
- **Should:** Add `@ForeignKey` annotations

**Issue #4: Schema Version Churn**
- **14 → 20 in short time:** Suggests design instability
- **User Impact:** Lost data during development testing

---

## 9. PERMISSIONS

### 9.1 Required Permissions

#### **Manifest Permissions:**
```xml
<uses-permission android:name="android.permission.READ_SMS" />
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
<uses-permission android:name="android.permission.PACKAGE_USAGE_STATS"
                 tools:ignore="ProtectedPermissions"/>
```

#### **Permission Breakdown:**

| Permission | Type | Request Location | Required For | Status |
|------------|------|------------------|--------------|--------|
| `READ_SMS` | Dangerous | `MainActivity.kt` L79 | SMS parsing | ✅ Requested |
| `READ_MEDIA_IMAGES` | Dangerous (API 33+) | `MainActivity.kt` L84 | Image counting | ✅ Requested |
| `READ_EXTERNAL_STORAGE` | Dangerous (<API 33) | `MainActivity.kt` L88 | Image counting | ✅ Requested |
| `PACKAGE_USAGE_STATS` | Signature/System | ❌ NOT REQUESTED | App usage tracking | ❌ **MISSING** |

### 9.2 Permission Request Flow

**Location:** `MainActivity.onCreate()` Lines 63, 77-95

```kotlin
private fun requestPermissions() {
    val permissionsToRequest = mutableListOf<String>()

    // SMS permission
    if (ContextCompat.checkSelfPermission(this, READ_SMS) != GRANTED) {
        permissionsToRequest.add(READ_SMS)
    }

    // Media permission (API level dependent)
    if (Build.VERSION.SDK_INT >= TIRAMISU) {
        if (ContextCompat.checkSelfPermission(this, READ_MEDIA_IMAGES) != GRANTED) {
            permissionsToRequest.add(READ_MEDIA_IMAGES)
        }
    } else {
        if (ContextCompat.checkSelfPermission(this, READ_EXTERNAL_STORAGE) != GRANTED) {
            permissionsToRequest.add(READ_EXTERNAL_STORAGE)
        }
    }

    if (permissionsToRequest.isNotEmpty()) {
        requestPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
    }
}
```

**❌ CRITICAL BUG:** `PACKAGE_USAGE_STATS` never requested!

### 9.3 Special Permission Requirements

**PACKAGE_USAGE_STATS:**
- **Type:** Signature/System permission
- **Cannot:** Be requested via `ActivityResultContracts.RequestMultiplePermissions()`
- **Must:** Direct user to Settings app manually
- **Intent:** `Settings.ACTION_USAGE_ACCESS_SETTINGS`
- **User Action:** Manually find app in list and toggle permission

**Current Implementation:** ❌ **COMPLETELY MISSING**

**Should Implement:**
```kotlin
fun requestUsageStatsPermission() {
    if (!hasUsageStatsPermission()) {
        showDialog("Usage Stats Required") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    }
}

fun hasUsageStatsPermission(): Boolean {
    val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = appOps.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        packageName
    )
    return mode == AppOpsManager.MODE_ALLOWED
}
```

### 9.4 Current State

**SMS Permission:** ✅ Likely granted (user can read SMS in onboarding)
**Media Permission:** ✅ Likely granted (no error messages about media)
**Usage Stats Permission:** ❌ **LIKELY NOT GRANTED** - explains zero app usage data

### 9.5 Impact Analysis

| Permission | If Denied | User Impact |
|------------|-----------|-------------|
| `READ_SMS` | ❌ SMS parsing fails | No financial tracking, dashboard shows 0.0 |
| `READ_MEDIA_IMAGES` | ❌ Image counting fails | Media card shows 0 |
| `PACKAGE_USAGE_STATS` | ❌ App usage tracking fails | App usage card shows "0h 0m", "No usage today" |

**User Cannot Tell Why Data Is Zero:**
- No error messages
- No permission status indicators
- No prompts to grant missing permissions

---

## 10. ARCHITECTURE & CODE STRUCTURE

### 10.1 Architecture Pattern

**Pattern:** MVVM (Model-View-ViewModel) with Repository and Service layers

**Layer Breakdown:**
```
UI Layer (Compose)
  ↓
ViewModel Layer
  ↓
Repository Layer
  ↓
Service Layer
  ↓
DAO Layer
  ↓
Database (Room)
```

### 10.2 Package Structure

```
com.ash.mindfulmetrics
├── data/
│   ├── model/                    // Entities and enums
│   ├── repository/               // DashboardRepository, SettingsRepository
│   ├── service/                  // AccountingService, AppUsageService, SmsParserService
│   ├── *Dao.kt                   // Room DAOs (8 files)
│   └── AppDatabase.kt            // Room database definition
├── ui/
│   ├── onboarding/               // Onboarding screens
│   ├── theme/                    // Material Design theme
│   ├── EnhancedDashboardScreen.kt
│   ├── SpendingAnalysisScreen.kt
│   ├── AppUsageAnalysisScreen.kt
│   ├── MediaAnalysisScreen.kt
│   └── SettingsScreen.kt
├── viewmodel/                    // DashboardViewModel, OnboardingViewModel, SettingsViewModel
├── workers/                      // DataSyncWorker
└── MainActivity.kt               // Single activity entry point
```

### 10.3 Service Layer Responsibilities

#### **AccountingService:**
- Double-entry bookkeeping operations
- Account initialization and management
- Balance sheet and income statement generation
- Transaction recording with duplicate prevention

#### **AppUsageService:**
- App usage data collection from `UsageStatsManager`
- App categorization and productivity scoring
- Usage analytics aggregation
- Category breakdown calculations

#### **SmsParserService:**
- SMS content-first parsing
- Transaction type detection
- Amount, merchant, and category extraction
- Promotional message filtering

### 10.4 Code Quality Observations

**Strengths:**
- ✅ Clean separation of concerns
- ✅ Consistent naming conventions
- ✅ Comprehensive documentation in service layer
- ✅ Kotlin coroutines for async operations
- ✅ StateFlow for reactive UI updates

**Weaknesses:**
- ❌ No unit tests
- ❌ No integration tests
- ❌ Minimal error handling
- ❌ No logging framework (using `android.util.Log` and `println`)
- ❌ Magic numbers and hardcoded values
- ❌ Complex SQL queries without comments

### 10.5 Code Duplication

**Duplicate Logic Removed:**
- ✅ SMS parsing methods consolidated in `DashboardRepository`
- ✅ Old `SimplifiedSmsTemplateScreen.kt` deleted
- ✅ Duplicate refresh functions removed from `DashboardViewModel`

**Remaining Duplication:**
- ⚠️ Permission checking logic duplicated across screens
- ⚠️ Date formatting duplicated in multiple files

### 10.6 Technical Debt

**High Priority:**
1. **Missing Permission Handling:** `PACKAGE_USAGE_STATS` not requested
2. **Incremental Scanning Issue:** SMS parser skips historical data by default
3. **No Error Handling:** Silent failures everywhere
4. **Destructive Migrations:** Data loss on schema changes

**Medium Priority:**
1. **No Unit Tests:** Zero test coverage
2. **Complex SQL Queries:** Balance calculations hard to verify
3. **Auto-Account Creation:** Creates too many fragmented accounts

**Low Priority:**
1. **Code Duplication:** Minor duplication in formatting logic
2. **Missing Indices:** Performance optimization needed
3. **No Foreign Keys:** Data integrity risk

---

## 11. CRITICAL ISSUES SUMMARY

### Issue #1: SMS Parsing Shows 0% Success Rate
**Severity:** 🔴 CRITICAL
**Impact:** User cannot track any financial data
**Root Cause:** Incremental scanning skips historical SMS + aggressive promotional filtering
**Evidence:** Logs show 4332 SMS scanned, 0 parsed, 1885 duplicates
**Fix:**
1. Reset `last_sms_processed` to 0L by default
2. Export rejected SMS to analyze rejection reasons
3. Adjust promotional keyword filters

### Issue #2: PACKAGE_USAGE_STATS Permission Never Requested
**Severity:** 🔴 CRITICAL
**Impact:** App usage tracking completely broken
**Root Cause:** Special permission requires manual Settings navigation, not implemented
**Evidence:** `MainActivity.kt` only requests SMS and Media permissions
**Fix:**
1. Add permission check on app launch
2. Show dialog directing user to Settings
3. Add "Grant Permission" button in App Usage card when denied

### Issue #3: Media Tracking Shows Zero (Working as Designed but Confusing)
**Severity:** 🟡 MEDIUM
**Impact:** User confusion about why count is zero
**Root Cause:** Only counts images from START OF TODAY, not cumulative
**Evidence:** Query filters by `date_added >= startOfToday`
**Fix:**
1. Change UI label to "New images today" for clarity
2. Add historical graph showing daily counts over time

### Issue #4: Database Version Churn (14 → 20)
**Severity:** 🟠 HIGH
**Impact:** User data lost multiple times during development
**Root Cause:** No migration paths defined, using destructive migrations
**Evidence:** Database version comments in `AppDatabase.kt`
**Fix:**
1. Implement proper migration paths
2. Freeze schema for production release
3. Add backup/restore functionality

### Issue #5: Clear Data Button Too Dangerous
**Severity:** 🟠 HIGH
**Impact:** User can accidentally wipe entire database
**Root Cause:** `db.clearAllTables()` called without confirmation
**Evidence:** `DashboardViewModel.clearBadTransactionData()` Line 143
**Fix:**
1. Add confirmation dialog with red warning
2. Rename to "Clear All Data (Dangerous)"
3. Consider removing entirely or limiting to specific tables

### Issue #6: Balance Calculations May Be Incorrect
**Severity:** 🟡 MEDIUM
**Impact:** Negative balances for asset accounts reported
**Root Cause:** Complex CASE statements in SQL for different account types
**Evidence:** `JournalEntryDao.getAccountBalancesByType()` Lines 50-77
**Fix:**
1. Add unit tests for balance calculations
2. Simplify SQL logic
3. Verify against test data set

### Issue #7: No Background Sync Verification
**Severity:** 🟡 MEDIUM
**Impact:** User doesn't know if background sync is working
**Root Cause:** No logging or UI feedback for `DataSyncWorker`
**Evidence:** Worker exists but no execution tracking
**Fix:**
1. Add "Last synced" timestamp to dashboard
2. Log worker execution times
3. Add notification on sync completion (optional)

### Issue #8: Auto-Created Accounts Create Clutter
**Severity:** 🟡 MEDIUM
**Impact:** Too many accounts, hard to track spending by category
**Root Cause:** Each merchant becomes separate account instead of mapping to categories
**Evidence:** `AccountingService.recordTransaction()` Lines 91-100
**Fix:**
1. Use `SmsParserService` category assignment to map to existing accounts
2. Normalize merchant names to category accounts
3. Limit auto-creation to exceptional cases

---

## 12. USER-FACING IMPACT

### What User Sees:
```
Dashboard:
  Money Tracking:
    Today: Spent: UGX 0, Received: UGX 0, Net: UGX 0
    This Week: Spent: UGX 0, Received: UGX 0, Net: UGX 0

  App Usage Analysis:
    Total Screen Time: 0h 0m
    [List of tracked apps all showing "No usage today"]

  Media Activity Analysis:
    Images Today: 0
    This Week: Loading...
```

### Why User Sees Zeros:

1. **Financial Data (0.0):**
   - ❌ SMS parser using incremental scanning, skips historical messages
   - ❌ Context-aware parser rejecting valid transactions as PROMOTIONAL
   - ❌ User must press "Force Full Rescan" to see any data
   - ⚠️ 15 SMS templates configured but auto-detection takes precedence

2. **App Usage (0h 0m):**
   - ❌ `PACKAGE_USAGE_STATS` permission not granted (requires manual Settings access)
   - ❌ No UI prompt to grant permission
   - ❌ User has no idea permission is missing

3. **Media Count (0):**
   - ✅ Actually working correctly - counts images added since 00:00:00 today
   - ⚠️ Confusing label - should say "New images today" not "Images today"
   - ⚠️ If user hasn't saved images today, count IS zero (correct behavior)

### User Frustration Points:
1. **"Nothing works"** - All three metrics show zero
2. **"I've configured everything"** - Onboarding completed, templates saved, apps selected
3. **"No error messages"** - Silent failures, no feedback
4. **"I have thousands of SMS"** - But parser shows 0% success rate
5. **"Why does it say 0 images when I have 10,000 photos?"** - Doesn't understand "new images today" concept

---

## 13. RECOMMENDED FIXES (PRIORITY ORDER)

### P0 (CRITICAL - Fix Immediately):

1. **Fix SMS Incremental Scanning Default**
   - **File:** `DashboardRepository.kt` Line 129
   - **Change:** Default `last_sms_processed` to 0L on first launch
   - **Impact:** User sees historical financial data immediately

2. **Request PACKAGE_USAGE_STATS Permission**
   - **File:** `MainActivity.kt`
   - **Add:** Permission check and Settings intent
   - **Impact:** App usage tracking starts working

3. **Add Permission Status Indicators to Dashboard**
   - **File:** `EnhancedDashboardScreen.kt`
   - **Add:** Warning banners when permissions missing
   - **Impact:** User knows why data is zero

### P1 (HIGH - Fix Soon):

4. **Add Confirmation to Clear Data Button**
   - **File:** `DashboardViewModel.kt` Line 143
   - **Change:** Require user confirmation before `clearAllTables()`
   - **Impact:** Prevent accidental data loss

5. **Export and Analyze Rejected SMS**
   - **Action:** Press orange "Export Rejected SMS" button
   - **Review:** `/Android/data/.../rejected_sms_*.txt` file
   - **Adjust:** Parser patterns based on rejection reasons

6. **Fix Media Label Clarity**
   - **File:** `EnhancedDashboardScreen.kt` Line 365
   - **Change:** "Images Today" → "New Images Today"
   - **Impact:** Reduce user confusion

### P2 (MEDIUM - Fix When Possible):

7. **Implement Proper Database Migrations**
   - **File:** `AppDatabase.kt`
   - **Add:** Migration paths instead of destructive migrations
   - **Impact:** User data preserved on updates

8. **Add Unit Tests for Core Logic**
   - **Files:** `SmsParserService.kt`, `AccountingService.kt`
   - **Coverage:** Transaction parsing, balance calculations
   - **Impact:** Prevent regressions

9. **Add Last Sync Timestamp to Dashboard**
   - **File:** `EnhancedDashboardScreen.kt`
   - **Display:** "Last updated: 2 minutes ago"
   - **Impact:** User knows if data is fresh

10. **Normalize Merchant to Category Mapping**
    - **File:** `AccountingService.kt` Lines 91-100
    - **Change:** Map parsed category to existing account instead of creating new
    - **Impact:** Cleaner account structure

---

## 14. FILE LOCATIONS REFERENCE

### Core Application Files:
- **MainActivity:** `/app/src/main/java/com/ash/mindfulmetrics/MainActivity.kt`
- **Manifest:** `/app/src/main/AndroidManifest.xml`
- **Build Config:** `/app/build.gradle.kts`

### Database Layer:
- **Database:** `/app/src/main/java/com/ash/mindfulmetrics/data/AppDatabase.kt`
- **DAOs:** `/app/src/main/java/com/ash/mindfulmetrics/data/*Dao.kt` (8 files)
- **Entities:** `/app/src/main/java/com/ash/mindfulmetrics/data/model/` (11 entities)

### Service Layer:
- **SMS Parser:** `/app/src/main/java/com/ash/mindfulmetrics/data/service/SmsParserService.kt` (829 lines)
- **Accounting:** `/app/src/main/java/com/ash/mindfulmetrics/data/service/AccountingService.kt`
- **App Usage:** `/app/src/main/java/com/ash/mindfulmetrics/data/service/AppUsageService.kt`

### Repository Layer:
- **Dashboard Repo:** `/app/src/main/java/com/ash/mindfulmetrics/data/repository/DashboardRepository.kt` (763 lines)
- **Settings Repo:** `/app/src/main/java/com/ash/mindfulmetrics/data/repository/SettingsRepository.kt`

### ViewModel Layer:
- **Dashboard VM:** `/app/src/main/java/com/ash/mindfulmetrics/viewmodel/DashboardViewModel.kt`
- **Onboarding VM:** `/app/src/main/java/com/ash/mindfulmetrics/viewmodel/OnboardingViewModel.kt`
- **Settings VM:** `/app/src/main/java/com/ash/mindfulmetrics/viewmodel/SettingsViewModel.kt`

### UI Layer:
- **Dashboard:** `/app/src/main/java/com/ash/mindfulmetrics/ui/EnhancedDashboardScreen.kt` (707 lines)
- **Onboarding:** `/app/src/main/java/com/ash/mindfulmetrics/ui/onboarding/*.kt` (3 screens)
- **Analysis:** `/app/src/main/java/com/ash/mindfulmetrics/ui/*AnalysisScreen.kt` (3 screens)
- **Settings:** `/app/src/main/java/com/ash/mindfulmetrics/ui/SettingsScreen.kt`

### Worker:
- **Background Sync:** `/app/src/main/java/com/ash/mindfulmetrics/workers/DataSyncWorker.kt`

---

## 15. CONCLUSION

The MindfulMetrics application has a **well-architected foundation** with proper MVVM separation, Room database persistence, and comprehensive service layers. However, **critical implementation gaps and configuration issues** prevent it from functioning correctly:

### What's Working:
✅ UI renders correctly
✅ Database schema defined
✅ Onboarding flow functional
✅ Service layer implemented
✅ Navigation structure complete

### What's Broken:
❌ SMS parsing shows 0% success rate (incremental scanning + aggressive filtering)
❌ App usage tracking not working (missing permission request)
❌ Media tracking confusing (shows zero for "new images today" correctly but unclear to user)
❌ No error messages or permission status indicators
❌ Background sync not verifiable

### Root Cause Analysis:
The app is **technically functional** but **misconfigured**:
1. Incremental scanning prevents historical data from showing
2. Special permissions not requested properly
3. No user feedback for failures
4. SMS parser may be over-filtering valid transactions

### Immediate Actions Required:
1. **Press "Force Full Rescan"** to reset SMS timestamp
2. **Press "Export Rejected SMS"** to analyze why messages rejected
3. **Grant PACKAGE_USAGE_STATS** permission manually in Android Settings
4. **Check Media folder paths** match actual image locations

The codebase shows **significant development effort** (829-line SMS parser, comprehensive accounting system, 19 app categories) but needs **debugging and user experience fixes** to deliver value to the user.

---

**End of Comprehensive Audit Report**
