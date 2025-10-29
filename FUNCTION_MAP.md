# MINDFUL METRICS - COMPLETE FUNCTION MAP

## APPLICATION ARCHITECTURE OVERVIEW
- **Pattern**: MVVM (Model-View-ViewModel)
- **UI Framework**: Jetpack Compose
- **Database**: Room with SQLite
- **Background Processing**: WorkManager
- **Navigation**: Navigation Compose

## CRITICAL ARCHITECTURAL FINDING
**UNUSED CODE IDENTIFIED**: `DashboardScreen()` function in MainActivity.kt (lines 200-322) is NEVER called by navigation. App uses `EnhancedDashboardScreen` instead.

---

## ACTIVE CODE FLOW (What Actually Runs)

### 1. APPLICATION ENTRY POINT
```
MainActivity.onCreate() → requestPermissions() + scheduleBackgroundDataSync() → MindfulMetricsApp()
```

**MainActivity.onCreate()** (line 77-91)
- **Trigger**: App launch
- **Purpose**: Initialize app with permissions and background sync
- **Calls**: `requestPermissions()`, `scheduleBackgroundDataSync()`, `setContent(MindfulMetricsApp())`

**requestPermissions()** (line 93-111)
- **Trigger**: Called from onCreate()
- **Purpose**: Request SMS and media storage permissions
- **Process**: Checks permissions, launches system dialogs if needed

**scheduleBackgroundDataSync()** (line 113-123)
- **Trigger**: Called from onCreate()
- **Purpose**: Set up 4-hour periodic background data collection
- **Output**: WorkManager schedules DataSyncWorker

### 2. NAVIGATION CONTROLLER
```
MindfulMetricsApp() → checks onboarding → NavHost routing
```

**MindfulMetricsApp()** (line 127-197)
- **Trigger**: Called from onCreate() setContent
- **Purpose**: Main app navigation controller
- **Process**:
  - Creates Room database instance
  - Checks `OnboardingViewModel.isOnboardingComplete()`
  - Routes to onboarding OR dashboard based on completion
- **Critical Decision Point**: `startDestination = if (isOnboardingComplete == true) "dashboard" else "sms_template"`

### 3. ACTIVE DASHBOARD (What User Actually Sees)
```
Navigation("dashboard") → EnhancedDashboardScreen() → DashboardViewModel → DashboardRepository
```

**EnhancedDashboardScreen()** (EnhancedDashboardScreen.kt:36)
- **Trigger**: Navigation to "dashboard" route
- **Purpose**: Main dashboard UI with pull-to-refresh
- **Data Sources**:
  - `totalSpentToday`, `totalSpentThisWeek` (from SMS transactions)
  - `newImageCountToday` (from photo folder scanning)
  - `appUsageStatsToday` (from usage stats)
  - `weeklySpendingGoal`, `dailySpendingGoal` (from goals)
- **Components**:
  - `DashboardHeader()` - App title and branding
  - `SpendingMetricsCard()` - Shows spending with progress bars
  - `AppUsageMetricsCard()` - Shows top 3 apps with refresh button
  - `MediaMetricsCard()` - Shows photo count with refresh button
  - `ActionButtonsRow()` - Global refresh and settings

### 4. VIEW MODEL DATA PROCESSING
```
DashboardViewModel.init() → refreshDashboardData() → repository.refreshAllData() → updateDashboardValues()
```

**DashboardViewModel** (DashboardViewModel.kt:16)
- **Initialization Flow**:
  1. `initializeDefaults()` - Sets up default spending goals if none exist
  2. `loadGoals()` - Loads user goals from database
  3. `refreshDashboardData()` - Triggers initial data collection
- **StateFlows** (UI data binding):
  - `totalSpentToday`, `totalSpentThisWeek` (Double?)
  - `newImageCountToday` (Int?)
  - `appUsageStatsToday` (List<AppUsageStat>)
  - `weeklySpendingGoal`, `dailySpendingGoal` (UserGoal?)
- **Manual Refresh Methods**:
  - `manualRefreshSmsData()`, `manualCheckForNewImages()`, `manualRefreshAppUsage()`
  - Each calls specific repository method then updates UI state

### 5. DATA REPOSITORY (Core Data Collection)
```
DashboardRepository.refreshAllData() → parseAndSaveSmsTransactions() + countAndSaveNewImages() + trackAndSaveAppUsage()
```

**DashboardRepository.refreshAllData()** (DashboardRepository.kt:28-34)
- **Purpose**: Orchestrates all data collection from device sources
- **Process**: Runs all three data collection methods in parallel
- **Critical Dependency**: All methods depend on onboarding data existing

**parseAndSaveSmsTransactions()** (line 54-96)
- **Trigger**: Called from refreshAllData()
- **Purpose**: Extract financial transactions from SMS messages
- **Critical Failure Point**: `if (smsTemplates.isEmpty()) return` (line 57-59)
- **Process** (if templates exist):
  1. Query SMS inbox ordered by date
  2. Match messages against user's SMS templates
  3. Extract amounts using regex patterns from templates
  4. Determine transaction type (spent/received)
  5. Save to SmsTransaction table with duplicate prevention
- **Dependencies**: `onboardingDao.getAllSmsTemplates()` must return data

**countAndSaveNewImages()** (line 160-179)
- **Purpose**: Track new images in selected folders since last scan
- **Critical Dependency**: `onboardingDao.getAllTrackedFolders()` must return data
- **Process**:
  1. Get tracked folders from onboarding
  2. Query MediaStore for images newer than lastScanTimestamp
  3. Filter images by folder paths
  4. Add count to existing daily total
  5. Update lastScanTimestamp

**trackAndSaveAppUsage()** (line 231-261)
- **Purpose**: Record app usage time for selected apps
- **Critical Dependency**: `onboardingDao.getAllTrackedApps()` must return data
- **Process**:
  1. Get tracked apps from onboarding
  2. Query UsageStatsManager for today's usage
  3. Filter by tracked app package names
  4. Save daily usage stats

### 6. ONBOARDING FLOW (Data Setup)
```
OnboardingScreens → OnboardingViewModel → saves to OnboardingDao → enables DashboardRepository
```

**SmsTemplateScreen** (navigation: "sms_template")
- **Purpose**: User selects actual SMS messages as templates
- **Process**: Scans SMS inbox, filters financial messages, user selects template
- **Output**: Calls `OnboardingViewModel.processSmsTemplate()`

**AppSelectionScreen** (navigation: "app_selection")
- **Purpose**: User selects apps to track for usage monitoring
- **Process**: Scans installed non-system apps, user selects apps
- **Output**: Calls `OnboardingViewModel.addTrackedApp()`

**FolderSelectionScreen** (navigation: "folder_selection")
- **Purpose**: User selects photo folders to monitor
- **Process**: User selects folders from predefined list
- **Output**: Calls `OnboardingViewModel.addTrackedFolder()` + `completeOnboarding()`

**OnboardingViewModel** (OnboardingViewModel.kt:23)
- **processSmsTemplate()** (line 37-54):
  - Analyzes SMS message to extract amount/recipient/source patterns
  - Saves SmsTemplate to database
  - Scans all SMS using template to populate historical data
  - Sets `onboardingState.smsTemplateConfigured = true`
- **addTrackedApp()/addTrackedFolder()**:
  - Saves selections to database
  - Scans historical data for immediate population
  - Updates onboarding completion flags

---

## UNUSED/DEAD CODE IDENTIFIED FOR REMOVAL

### 1. UNUSED FUNCTIONS IN MAIN APP
**MainActivity.kt:**
- `DashboardScreen()` (lines 200-322) - NEVER called, navigation uses EnhancedDashboardScreen
- `hasUsageStatsPermission()` (lines 324-332) - Only used by unused DashboardScreen
- `requestUsageStatsPermission()` (lines 334-336) - Only used by unused DashboardScreen

### 2. ORPHANED IMPORTS
**MainActivity.kt unused imports:**
- Lazy column components (only used in unused DashboardScreen)
- Various UI components not used in active navigation

### 3. POTENTIAL REDUNDANT METHODS
**DashboardViewModel:**
- `debugDataStatus()` (lines 133-183) - Added for debugging but not accessible from active UI
- May have unused goal management methods if goals aren't fully implemented

### 4. REPOSITORY REDUNDANCY
**DashboardRepository:**
- `extractAmountUsingPatterns()` (line 128-148) - Appears unused, superseded by template-based extraction
- Various debug methods that may not be accessible

---

## DATA FLOW DEPENDENCIES

### Critical Chain: OnboardingDao → DashboardRepository → DashboardViewModel → EnhancedDashboardScreen

```
If OnboardingDao.getAllSmsTemplates() == empty:
  → parseAndSaveSmsTransactions() returns early
  → No transactions saved
  → getTotalSpentToday() returns null
  → totalSpentToday StateFlow shows 0.0
  → UI displays "Ksh 0.00"
```

**This explains why dashboard shows placeholders if onboarding data is missing.**

---

## BACKGROUND PROCESSING

**DataSyncWorker** (workers/DataSyncWorker.kt)
- **Trigger**: WorkManager every 4 hours
- **Purpose**: Automatic background data refresh
- **Process**: Creates DashboardRepository instance and calls refreshAllData()

---

## DATABASE SCHEMA

**Room Entities:**
- `SmsTransaction` - Financial transactions from SMS
- `AppUsageStat` - Daily app usage time
- `DailyImageCount` - Daily image counts per folder
- `UserGoal` - Spending goals with target values
- `OnboardingState` - Completion status of setup flow
- `SmsTemplate` - User-selected SMS patterns
- `TrackedApp` - Apps selected for monitoring
- `TrackedFolder` - Photo folders selected for monitoring

**Critical Relationship**: Dashboard functionality depends entirely on onboarding data existing in OnboardingDao tables.