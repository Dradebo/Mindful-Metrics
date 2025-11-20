# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Mindful Metrics is a comprehensive Android application built with Kotlin and Jetpack Compose that tracks personal digital consumption patterns including:
- **Financial Tracking**: SMS transaction parsing with double-entry accounting
- **App Usage Analytics**: Smart categorization with productivity scoring across 19 categories
- **Media Consumption**: Daily image tracking across configurable folders

## Architecture

The project follows **MVVM (Model-View-ViewModel)** with a service layer:

### Layer Structure
- **UI Layer**: Jetpack Compose with Material Design 3, single activity architecture
- **ViewModel Layer**: State management and coordination (`DashboardViewModel`, `OnboardingViewModel`, `SettingsViewModel`)
- **Repository Layer**: Data orchestration (`DashboardRepository`, `SettingsRepository`)
- **Service Layer**: Business logic services
  - `AccountingService`: Double-entry bookkeeping with automatic account creation
  - `AppUsageService`: Enhanced app usage analytics with categorization
  - `SmsParserService`: Intelligent SMS transaction auto-detection
- **Data Layer**: Room database (version 14) with 14 entities and comprehensive DAOs

### Navigation Flow

**Onboarding (First Launch)**:
```
SmsTemplateScreen → AppSelectionScreen → FolderSelectionScreen → Dashboard
```
- User configures SMS parsing templates, tracked apps, and monitored folders
- Configuration stored in database tables: `SmsTemplate`, `TrackedApp`, `TrackedFolder`
- **Critical**: Dashboard data collection depends on this onboarding configuration existing

**Main Application**:
```
Dashboard (EnhancedDashboardScreen)
├── Spending Analysis (SpendingAnalysisScreen)
├── App Usage Analysis (AppUsageAnalysisScreen)
├── Media Analysis (MediaAnalysisScreen)
└── Settings (SettingsScreen)
    ├── SMS Template Settings
    ├── App Selection Settings
    └── Folder Selection Settings
```

### Key Architectural Components

**MainActivity.kt**
- Single activity with Jetpack Navigation Compose
- Handles permission requests (SMS, media, usage stats)
- Schedules background sync via WorkManager (4-hour intervals)
- Routes to onboarding or dashboard based on completion status

**Database Architecture (AppDatabase.kt - Version 14)**

Core entities organized by function:

*Financial System (Double-Entry Accounting)*:
- `SmsTransaction`: Raw parsed SMS transaction data
- `Account`: Chart of accounts (Assets, Liabilities, Income, Expense, Equity)
- `JournalEntry`: Double-entry journal with debit/credit entries

*App Usage Analytics*:
- `AppUsageStat`: Basic daily app usage time
- `AppCategory`: App classification with 19 categories and tracking preferences
- `AppUsageAnalytics`: Enhanced analytics with productivity metrics

*Media Tracking*:
- `DailyImageCount`: Overall daily image counts with scan timestamps
- `FolderImageCount`: Per-folder image counts for breakdown analysis

*Onboarding Configuration*:
- `OnboardingState`: Completion status tracking
- `SmsTemplate`: User-configured SMS parsing patterns with regex
- `TrackedApp`: Selected apps for usage monitoring
- `TrackedFolder`: Selected folders for image tracking

*Legacy Entities*:
- `SmsPattern`, `PhotoFolder`: Deprecated, replaced by onboarding system

### Data Processing Pipeline

**SMS Transaction Processing**:
1. `DashboardRepository.parseAndSaveSmsTransactions()`:
   - First attempts auto-detection via `SmsParserService` (supports MPESA, Airtel, bank SMS)
   - Falls back to user-configured templates from onboarding
   - Extracts amount, merchant, transaction type using regex patterns
2. `AccountingService.recordExpenseTransaction()` or `recordIncomeTransaction()`:
   - Creates double-entry journal entries
   - Automatically creates missing accounts based on name inference
   - Prevents duplicates using `sourceTransactionId`
3. Data flows to `SmsTransactionDao` and `JournalEntryDao` for persistence

**App Usage Analytics**:
1. `DashboardRepository.trackAndSaveAppUsage()`:
   - Queries Android `UsageStatsManager` for today's usage
   - Filters by tracked apps from onboarding configuration
2. `AppUsageService.collectAndSaveUsageAnalytics()`:
   - Categorizes apps using `AppCategoryMapper` (100+ pre-mapped apps)
   - Calculates productivity metrics (productive vs non-productive time)
   - Supports 19 categories: Productivity, Social Media, Entertainment, Communication, Games, etc.
3. Data stored in `AppUsageAnalyticsDao` with category and productivity flags

**Image Tracking**:
1. `DashboardRepository.countAndSaveNewImages()`:
   - Queries `MediaStore` for images newer than `lastScanTimestamp`
   - Filters by tracked folders from onboarding (e.g., Instagram, Screenshots, Downloads)
   - Tracks per-folder counts in `FolderImageCountDao`
2. Updates cumulative daily count and scan timestamp

## Build Commands

```bash
# Clean build
./gradlew clean

# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Install debug build on connected device
./gradlew installDebug

# Run unit tests
./gradlew test

# Run lint checks
./gradlew lint
```

### Development Requirements
- **Minimum SDK**: 26 (Android 8.0 Oreo)
- **Target SDK**: 34 (Android 14)
- **Compile SDK**: 36
- **Kotlin**: With KSP for Room annotation processing
- **Gradle Plugin**: 8.2.0+

## Required Permissions

**Runtime Permissions**:
- `READ_SMS`: Parse financial transactions from SMS messages
- `READ_MEDIA_IMAGES` (API 33+) / `READ_EXTERNAL_STORAGE` (older): Count images in folders

**Special Permissions** (requires manual grant in Settings):
- `PACKAGE_USAGE_STATS`: Track app foreground time via UsageStatsManager
  - User must enable in Settings → Special app access → Usage access

## App Categorization System

The app automatically categorizes 100+ popular apps into 19 predefined categories:

**Productive Categories**: Productivity, Education, Business, Health & Fitness, Finance
**Social Categories**: Social Media, Communication
**Entertainment Categories**: Entertainment, Games, Music
**Utility Categories**: News, Utilities, Photography, Shopping, Travel, Food & Drink, Lifestyle, Sports

Categorization is defined in `AppCategoryMapper.kt` with mappings for popular apps like:
- Social: Instagram, Facebook, TikTok, Twitter, LinkedIn
- Productivity: Google Docs, Microsoft Office, Notion, Trello, Todoist
- Communication: WhatsApp, Telegram, Zoom, Discord, Slack
- Entertainment: Netflix, YouTube, Spotify, Disney+, Prime Video

**Productivity Scoring**: 0-100 score based on time ratio of productive to non-productive app usage.

## Double-Entry Accounting System

Financial transactions use professional double-entry bookkeeping:

**Account Types**: Asset, Liability, Equity, Income, Expense

**Default Chart of Accounts**:
- Assets: Mobile Money, Bank Account, Cash
- Income: Salary, Business Income, Other Income
- Expenses: 15 categories including Food, Transportation, Shopping, Entertainment, etc.

**Transaction Recording**:
- Expenses: Debit expense account, Credit asset account (payment method)
- Income: Debit asset account (receiving account), Credit income account

**Duplicate Prevention**: Uses `sourceTransactionId` based on SMS metadata to prevent reprocessing.

## Critical Data Dependencies

**Dashboard Displays Empty Data If**:
1. Onboarding not completed (`OnboardingState.isCompleted = false`)
2. No SMS templates configured (`onboardingDao.getAllSmsTemplates()` empty)
3. No tracked apps selected (`onboardingDao.getAllTrackedApps()` empty)
4. No tracked folders selected (`onboardingDao.getAllTrackedFolders()` empty)
5. Missing permissions (SMS, storage, or usage stats)

**Data Flow Requirement**:
```
User completes onboarding → Configuration saved to database
→ DashboardRepository queries configuration
→ Processes data sources using configuration
→ Dashboard displays real metrics
```

If onboarding data is missing, `DashboardRepository` methods return early with no data processed.

## Background Processing

**DataSyncWorker** (via WorkManager):
- Runs every 4 hours automatically
- Calls `DashboardRepository.refreshAllData()`
- Processes SMS, app usage, and image data in background
- Configured in `MainActivity.onCreate()`

## Database Migration Notes

**Current Version**: 14
**Migration Strategy**: `fallbackToDestructiveMigration()` - database recreated on schema changes

When adding new entities or modifying schema:
1. Add/modify entity in `data/model/`
2. Create/update DAO in `data/`
3. Add DAO to `AppDatabase.kt` abstract methods
4. Increment database version in `@Database` annotation
5. Test migration by installing over previous version

## Key Dependencies

**UI & Framework**:
- Jetpack Compose with Material3
- Navigation Compose for screen routing
- Compose Charts (`io.github.ehsannarmani:compose-charts`)

**Data & Persistence**:
- Room with KSP annotation processing
- Kotlin Coroutines for async operations

**Background Processing**:
- WorkManager for periodic sync

## Known Limitations and Considerations

**SMS Parsing**:
- Auto-detection optimized for Kenyan mobile money (MPESA, Airtel Money) and common bank formats
- Custom templates support any SMS format but require user configuration
- Regex patterns use double backslashes for escape sequences in Kotlin strings

**App Usage Statistics**:
- Requires special `PACKAGE_USAGE_STATS` permission that users must manually grant in Android Settings
- Without this permission, app usage data will be empty
- Permission cannot be requested via standard runtime dialog

**Image Counting**:
- Relies on `MediaStore` timestamps for accuracy
- Only counts images added since last scan (incremental tracking)
- Folder paths are case-insensitive matched against full image paths

**Performance**:
- Large SMS inboxes may slow initial parsing
- Background sync runs every 4 hours by default
- Database operations use coroutines to avoid blocking UI thread

## Testing

Project uses standard Android testing setup:
- JUnit for unit tests
- Espresso for instrumented tests
- Test files in `app/src/test/` and `app/src/androidTest/`

Key areas requiring test coverage:
- ViewModel state management and data flows
- Repository data collection logic with mocked system services
- DAO database operations
- Service layer business logic (accounting, analytics, parsing)
- use the bd tool to track the issues and progress of the app

## SMS Parsing - Context-Aware Architecture (As of 2025-11-19)

**STATUS**: ✅ Context-aware parsing implemented and ready for testing

### Implementation Summary

**Problem Solved**: 64% of SMS (7,820 messages) rejected due to `NO_TRANSACTION_TYPE`. Root cause: simple keyword matching failed to distinguish context.

**Solution**: Implemented context-aware parsing that analyzes message structure, not just keywords.

### Key Files Modified

1. **`SmsParserService.kt`** - Context-aware parsing engine
   - `isCompletedTransaction()` (lines 253-263): Detects completed vs initiated transactions
   - `isInitiatedTransaction()` (lines 268-273): Filters "initiated"/"pending" messages
   - `isPromotionalSMS()` (lines 279-316): **Multi-context detection**:
     - Context 1: OTP detection (requires "OTP" AND "do not share")
     - Context 2: Withdrawal initiation (requires "withdrawal" + "initiated" + "secret code")
     - Context 3: Pure promotional (only when NO transaction context exists)
   - `detectTransactionType()` (lines 317-410): **Enhanced patterns**:
     - Bank→MoMo transfers: "transaction of UGX...to Airtel Money...processed successfully"
     - Bundle subscriptions: "subscribed to...bundle at"
     - Initiation exclusion: Rejects "withdrawal...initiated" before type detection

2. **PROMOTIONAL_KEYWORDS** (lines 62-76): Streamlined to pure marketing terms only

### Testing Protocol

**Step 1**: Install updated app
```bash
./gradlew installDebug
```

**Step 2**: Export rejected SMS (press orange button in dashboard)

**Step 3**: Retrieve export file
```bash
adb pull /storage/emulated/0/Android/data/com.ash.mindfulmetrics/files/rejected_sms_*.txt .
```

**Step 4**: Expected Results
| Metric | Before | Expected After |
|--------|--------|----------------|
| NO_TRANSACTION_TYPE | 7,968 (64%) | ~3,500 (28%) |
| PROMOTIONAL | 1,846 | ~3,500 (+90%) |
| Successfully Parsed | ~800 (18%) | ~3,500 (77%) |

**Success Criteria**:
- ✅ OTP messages filtered to PROMOTIONAL (not NO_TRANSACTION_TYPE)
- ✅ "Withdrawal initiated" filtered to PROMOTIONAL
- ✅ StanChart bank transfers parsed as EXPENSE/MOMO_TO_BANK
- ✅ "Subscribed to BOONA bundle" parsed as EXPENSE/VOICE_BUNDLE

### Context-Aware Patterns Added

**1. OTP/Verification** (promotional):
- Requires BOTH: OTP indicator + security warning
- Prevents false positives from bank disclaimers containing "do not share"

**2. Withdrawal Initiation** (promotional):
- Detects: "withdrawal" + "initiated" + "secret code"
- Prevents parsing code generation as actual withdrawals

**3. Bank Transfers** (transaction):
- Pattern: "transaction of UGX" + "to Airtel/MTN" + "processed successfully"
- Type: MOMO_TO_BANK (bank → mobile money)

**4. Bundle Subscriptions** (transaction):
- Pattern: "subscribed to" + "bundle" OR "boona bundle"
- Type: VOICE_BUNDLE or INTERNET_BUNDLE

### Next Session Tasks

1. **Test context-aware parsing** - Export and analyze results
2. **Iterate on remaining rejections** - Address patterns not yet covered
3. **Add more senders** - Extend context patterns to new banks/providers
4. **Implement double-ledger UI** - Display financial data in accounting format

## Previous Debugging Issues (Archived)

**CRITICAL: SMS Parsing Completely Broken (See beads: MM-6)**

Despite extensive consolidation work and multiple fixes, SMS parsing remains at 0% success rate:

```
Logs from 2025-10-23 18:14:
- Total SMS scanned: 4332
- Successfully parsed: 0 (0.0% success rate)
  - Via auto-detection: 0
  - Via template matching: 0
- Duplicates skipped: 1885
- Failed to parse: 2447
```

**Configuration Present:**
- 9 SMS templates configured (MTNMobMoney x3, STANCHART, StanChart, AirtelMoney x3, MPESA)
- All UGX templates use same generic pattern: `(UGX|USh)\s*([0-9,]+\.?[0-9]*)`
- 11 tracked apps selected (Chrome, Facebook, Instagram, Netflix, Outlook, Slack, Spotify, Twitter, WhatsApp, YouTube, + app itself)
- 13 tracked folders selected (Camera, Downloads, Instagram, Screenshots, etc.)
- User in Uganda, uses UGX currency primarily

**Additional Issues:**
- SMS parsing retriggering unnecessarily (scanning same 4332 messages multiple times)
- Very verbose logging output
- 1885 duplicates being skipped suggests repeated scanning of already-processed messages
- Financial data shows: Expenses: 0.0, Income: 0.0, Net: 0.0

**Recent Fixes Completed (Context of Previous Session):**
1. ✅ Fixed SQL LEFT JOIN bug in JournalEntryDao (moved date filter from WHERE to JOIN condition)
2. ✅ Removed duplicate SMS template screen (SimplifiedSmsTemplateScreen.kt)
3. ✅ Removed duplicate refresh function in DashboardViewModel
4. ✅ Fixed AppUsageService to query correct table (onboardingDao instead of appCategoryDao)
5. ✅ Fixed broken onboarding SMS scanning methods to call working repository methods
6. ✅ Fixed field name references (appPackageName → packageName)

**Outstanding Codebase Decluttering (See beads: MM-7):**
- ❌ Duplicate helper functions still exist:
  - `determineTransactionType()` in DashboardRepository.kt:338 AND OnboardingViewModel.kt:277
  - `isMessageSimilar()` in DashboardRepository.kt:329 AND OnboardingViewModel.kt:248
- ❌ Account name fragmentation - each merchant becomes separate account instead of category normalization
- ❌ Overengineered architecture - three service layers for what user needs as simple tracking
- ❌ Database version 17 (was 14 in docs) - indicates many migrations and schema churn

**Root Cause Investigation Needed:**
1. Why does SmsParserService auto-detection return 0 results?
2. Why does template matching with 9 configured templates return 0 results?
3. Is the regex pattern correct for actual SMS message format?
4. Is AccountingService.recordTransaction() being called but failing silently?
5. Why are 1885 duplicates being skipped - is the duplicate detection broken?
6. Why is SMS parsing being retriggered so frequently?

**User's Core Requirement:**
"I want this app codebase decluttered. I don't want to see enhanced version of anything, just the thing itself, every feature stack simply with the files required and no bloat. This is the most important part of making the code easily debuggable. I want to see in the dashboard what I've historically spent on a particular day, week and month, then when I dig deeper by pressing the card, see the balance sheet view."

**Debugging Status:** Just beginning comprehensive debugging of SMS parsing pipeline.

**Phase 1-5 SMS Parsing Improvements Completed:**
1. ✅ Phase 1: Reduced log verbosity - only financial messages logged in detail
2. ✅ Phase 2: Fixed sender detection with short codes (166, 185, 188)
3. ✅ Phase 3: Added body-based financial message detection with keyword filtering
4. ✅ Phase 4: Added smart amount extraction fallback patterns
5. ⏳ Phase 5: Build and test on device (pending)

## Phase 6 Plan: Transaction Classification and Filtering (See beads: MM-8)

**Objective:** Improve SMS parsing intelligence for accurate transaction classification, date extraction, and promotional message filtering.

### Part 1: Accurate Income vs Expense Detection
- Review classification logic in `SmsParserService` methods
- Verify keywords: "received", "deposit" → INCOME; "paid", "sent", "withdrawn" → EXPENSE
- Validate template-based classification uses correct `transactionType` field
- Add validation to ensure transaction type matches message intent

### Part 2: Tighten Date Detection
- Extract transaction dates from SMS message body when available
- Support formats: "2024-10-23", "23/10/2024", "23 Oct 2024", "on YYYY-MM-DD"
- Add `DATE_PATTERNS` to `SmsParserService`
- Update `ParsedTransaction` data class with `transactionDate: Long?` field
- Fall back to SMS timestamp if date not found in message body

### Part 3: Discard Promotional Messages
- Filter promotional messages that contain monetary amounts but aren't transactions
- Promotional indicators: "win", "you've won", "prize", "borrow up to", "loan of up to", "offer", "promo", "bonus", "free", "% off", "discount"
- Examples to skip: "Win UGX 100,000!", "Borrow up to UGX 50,000"
- Apply filter BEFORE parsing to prevent false journal entries
- Balance edge cases: "bonus" in actual income messages vs promotional offers

### Files to Modify
- `SmsParserService.kt` - Add date patterns, promotional filter function
- `DashboardRepository.kt` - Apply promotional filter, use extracted dates
- `ParsedTransaction.kt` - Add `transactionDate` field

### Success Criteria
- Income/expense classification: 100% accuracy on test cases
- Date extraction works for common formats with graceful fallback
- Promotional messages filtered (0 false transactions)
- Real transactions still captured (no false negatives)