# BEHAVIORAL FLOW MAP - Mindful Metrics App

*Generated: 2025-01-25*

## CRITICAL ANALYSIS: Why Dashboard Shows Placeholder Data

### ROOT CAUSE HYPOTHESIS
The app is displaying placeholder/default values instead of real data because:
1. **Onboarding data collection may not be persisting correctly**
2. **Dashboard data retrieval may not be finding saved onboarding configurations**
3. **Permission issues preventing data access**
4. **Timing issues with data processing**

## COMPLETE USER JOURNEY & DATA FLOW ANALYSIS

### 1. APP STARTUP FLOW

**File:** `MainActivity.kt`
```kotlin
// STEP 1: App launches, permissions requested
onCreate() {
    requestPermissions()  // SMS, Storage, Usage Stats
    scheduleBackgroundDataSync()  // WorkManager every 4 hours
    setContent { MindfulMetricsApp() }
}

// STEP 2: Navigation decision based on onboarding status
MindfulMetricsApp() {
    LaunchedEffect(Unit) {
        isOnboardingComplete = onboardingViewModel.isOnboardingComplete()
    }

    // CRITICAL ROUTING DECISION
    startDestination = if (isOnboardingComplete == true) "dashboard" else "sms_template"
}
```

**⚠️ POTENTIAL ISSUE:** If `onboardingViewModel.isOnboardingComplete()` returns false when it should be true, user gets stuck in onboarding loop.

---

### 2. ONBOARDING FLOW (When Fresh Install)

#### 2A. SMS Template Selection Screen

**File:** `ui/onboarding/SmsTemplateScreen.kt`
```kotlin
// STEP 1: Load SMS messages with broadened detection
LaunchedEffect(Unit) {
    val cursor = contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, ...)
    // Filter for financial messages using comprehensive criteria:
    // Ksh, KES, USD, $, paid, received, sent, balance, transaction, transfer,
    // withdraw, deposit, account, bank, mobile money, mpesa, airtel,
    // purchase, payment, bill, amount, ANY_MESSAGE_WITH_NUMBERS
}

// STEP 2: User selects SMS OR clicks Skip
OutlinedButton(onClick = { onNext() }) // Skip - FIXED ✅
Button(onClick = {
    onboardingViewModel.processSmsTemplate(selectedMessage)
    onNext()
}) // Analyze & Continue
```

**⚠️ DATA PERSISTENCE CRITICAL PATH:**
```kotlin
// OnboardingViewModel.kt
processSmsTemplate(message) {
    val template = analyzeSmsMessage(message)  // Creates regex patterns
    onboardingDao.insertSmsTemplate(template)  // DATABASE WRITE #1
    scanAllSmsMessages(template)               // Processes historical SMS
    onboardingDao.updateOnboardingState(      // DATABASE WRITE #2
        currentState.copy(smsTemplateConfigured = true)
    )
}
```

#### 2B. App Selection Screen
**File:** `ui/onboarding/AppSelectionScreen.kt`
```kotlin
// User selects apps to track usage for
onboardingViewModel.addTrackedApp(app) {
    onboardingDao.insertTrackedApp(app)        // DATABASE WRITE #3
    scanAppUsageStats(listOf(app.packageName)) // Historical usage scan
    onboardingDao.updateOnboardingState(      // DATABASE WRITE #4
        currentState.copy(appsSelected = true)
    )
}
```

#### 2C. Folder Selection Screen
**File:** `ui/onboarding/FolderSelectionScreen.kt`
```kotlin
// User selects folders to monitor for new images
onboardingViewModel.addTrackedFolder(folder) {
    onboardingDao.insertTrackedFolder(folder)  // DATABASE WRITE #5
    scanFolderImages(folder.folderPath)        // Historical image count
    onboardingDao.updateOnboardingState(      // DATABASE WRITE #6
        currentState.copy(foldersSelected = true)
    )
}
```

#### 2D. Onboarding Completion
```kotlin
// FolderSelectionScreen -> onNext
onboardingViewModel.completeOnboarding() {
    onboardingDao.updateOnboardingState(      // DATABASE WRITE #7
        currentState.copy(
            isCompleted = true,
            lastUpdated = System.currentTimeMillis()
        )
    )
    dashboardRepository.refreshAllData()       // TRIGGER DATA REFRESH
}

// Navigation: popUpTo("sms_template") { inclusive = true }
// Navigate to "dashboard"
```

---

### 3. DASHBOARD DISPLAY FLOW

#### 3A. Dashboard Screen Initialization
**File:** `ui/EnhancedDashboardScreen.kt`
```kotlin
// StateFlow data binding from ViewModel
val totalSpentToday by dashboardViewModel.totalSpentToday.collectAsState()
val totalSpentThisWeek by dashboardViewModel.totalSpentThisWeek.collectAsState()
val newImageCountToday by dashboardViewModel.newImageCountToday.collectAsState()
val appUsageStatsToday by dashboardViewModel.appUsageStatsToday.collectAsState()

// Display in UI cards:
SpendingMetricsCard(todayAmount = totalSpentToday ?: 0.0, ...)
AppUsageMetricsCard(appUsageStats = appUsageStatsToday, ...)
MediaMetricsCard(todayCount = newImageCountToday ?: 0, ...)
```

#### 3B. Dashboard ViewModel Data Loading
**File:** `viewmodel/DashboardViewModel.kt`
```kotlin
class DashboardViewModel {
    init {
        initializeDefaults()           // Setup default goals
        loadGoals()                   // Load spending goals
        refreshDashboardData()        // ⭐ CRITICAL DATA LOAD
    }

    fun refreshDashboardData() {
        repository.refreshAllData()    // Delegate to repository
        updateDashboardValues()       // Update StateFlow values
    }

    private suspend fun updateDashboardValues() {
        _totalSpentToday.value = repository.getTotalSpentToday()         // ⭐ SMS DATA
        _totalSpentThisWeek.value = repository.getTotalSpentThisWeek()   // ⭐ SMS DATA
        _newImageCountToday.value = repository.getDailyImageCountToday() // ⭐ IMAGE DATA
        _appUsageStatsToday.value = repository.getAppUsageStatsForToday()// ⭐ USAGE DATA
    }
}
```

#### 3C. Dashboard Repository Data Collection
**File:** `data/repository/DashboardRepository.kt`
```kotlin
suspend fun refreshAllData() {
    parseAndSaveSmsTransactions()     // ⭐ SMS PROCESSING
    countAndSaveNewImages()          // ⭐ IMAGE PROCESSING
    trackAndSaveAppUsage()           // ⭐ USAGE PROCESSING
}

// ⚠️ CRITICAL: SMS Processing depends on onboarding data
private suspend fun parseAndSaveSmsTransactions() {
    val smsTemplates = onboardingDao.getAllSmsTemplates()  // DATABASE READ #1
    if (smsTemplates.isEmpty()) {
        return // ⚠️ NO TEMPLATES = NO SMS PROCESSING
    }

    // Process SMS messages using templates
    val cursor = contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, ...)
    for (template in smsTemplates) {
        if (isMessageSimilar(body, template.originalMessage)) {
            val amount = extractAmountUsingTemplate(body, template.amountPattern)
            if (amount != null) {
                smsTransactionDao.insertSmsTransaction(...)  // DATABASE WRITE #8
            }
        }
    }
}

// ⚠️ CRITICAL: Image processing depends on onboarding data
private suspend fun countAndSaveNewImages() {
    val trackedFolders = onboardingDao.getAllTrackedFolders()  // DATABASE READ #2
    if (trackedFolders.isEmpty()) {
        return // ⚠️ NO FOLDERS = NO IMAGE PROCESSING
    }

    // Count new images since last scan
    val newImageCount = getNewImageCountSinceLastCheck(lastScanTimestamp)
    dailyImageCountDao.insertDailyImageCount(...)  // DATABASE WRITE #9
}

// ⚠️ CRITICAL: App usage depends on onboarding data
private suspend fun trackAndSaveAppUsage() {
    val trackedApps = onboardingDao.getAllTrackedApps().map { it.packageName }  // DATABASE READ #3

    usageStatsList.filter { it.packageName in trackedApps }.forEach {
        appUsageStatDao.insertAppUsageStat(...)  // DATABASE WRITE #10
    }
}
```

---

## CRITICAL FAILURE POINTS ANALYSIS

### 🚨 **FAILURE POINT #1: Onboarding State Persistence**
**Location:** `OnboardingViewModel.completeOnboarding()`
```kotlin
// If this fails silently, user will be stuck in onboarding loop
onboardingDao.updateOnboardingState(
    currentState.copy(isCompleted = true)
)
```

### 🚨 **FAILURE POINT #2: Template/App/Folder Configuration Loss**
**Location:** Various onboarding screens
```kotlin
// If ANY of these fail, dashboard will show zeros:
onboardingDao.insertSmsTemplate(template)    // No SMS processing
onboardingDao.insertTrackedApp(app)         // No app usage
onboardingDao.insertTrackedFolder(folder)   // No image counting
```

### 🚨 **FAILURE POINT #3: Permission Issues**
**Permissions required but not verified during data processing:**
- `READ_SMS` - For SMS transaction parsing
- `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` - For image counting
- `PACKAGE_USAGE_STATS` - For app usage tracking (requires manual grant)

### 🚨 **FAILURE POINT #4: Data Retrieval Chain**
**Location:** `DashboardRepository` → DAOs
```kotlin
// If onboarding data exists but queries fail:
val smsTemplates = onboardingDao.getAllSmsTemplates()     // Empty = no SMS data
val trackedApps = onboardingDao.getAllTrackedApps()       // Empty = no usage data
val trackedFolders = onboardingDao.getAllTrackedFolders() // Empty = no image data
```

---

## DIAGNOSTIC STRATEGY

### Step 1: Database State Verification
```kotlin
// Added to DashboardViewModel.debugCurrentState()
val templates = onboardingDao.getAllSmsTemplates()        // Should show configured templates
val apps = onboardingDao.getAllTrackedApps()              // Should show selected apps
val folders = onboardingDao.getAllTrackedFolders()        // Should show selected folders
val todayTransactions = smsTransactionDao.getTotalSpentToday()     // Should show spending
val todayImages = dailyImageCountDao.getDailyImageCount(today)     // Should show images
val todayAppUsage = appUsageStatDao.getAppUsageStatsForToday(today) // Should show usage
```

### Step 2: Permission Status Check
- Verify SMS permission granted
- Verify storage permission granted
- **CRITICAL:** Check Usage Access permission in Android Settings

### Step 3: Data Processing Verification
- Check if SMS messages exist that match detection criteria
- Verify image files exist in monitored folders
- Confirm app usage data available for tracked apps

---

## EXPECTED BEHAVIOR vs CURRENT BEHAVIOR

### EXPECTED (Working Correctly):
1. User completes onboarding → Configuration saved to database
2. Dashboard loads → Retrieves configuration from database
3. Repository processes data → Uses configuration to collect real metrics
4. UI displays → Shows actual spending, usage, image counts

### CURRENT (Broken):
1. User completes onboarding → ❓ Configuration may/may not persist
2. Dashboard loads → ❓ May not find configuration
3. Repository processes data → ❓ Falls back to empty results
4. UI displays → Shows placeholder zeros/empty data

---

## NEXT DIAGNOSTIC STEPS

1. **Install app and complete onboarding flow**
2. **Tap "Debug Data State" button on dashboard**
3. **Check Android Studio Logcat for debug output**
4. **Analyze what data is actually in the database**
5. **Identify exact failure point in the data flow chain**

This will tell us whether the issue is:
- Onboarding data not saving
- Dashboard not finding saved data
- Permissions preventing data collection
- Data processing logic failing