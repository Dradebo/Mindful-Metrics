# Mindful Metrics

A comprehensive Android application for tracking and analyzing personal digital consumption patterns, including financial spending, app usage analytics with categorization, and daily media consumption metrics.

## Features

### 📱 Enhanced App Usage Analytics
- **Smart Categorization**: Automatically categorizes apps into 19 predefined categories (Productivity, Social Media, Entertainment, Communication, etc.)
- **Productivity Scoring**: Calculates productivity scores based on time spent in productive vs non-productive apps
- **Category Breakdown**: Visual analytics showing usage distribution across app categories
- **Individual App Insights**: Detailed usage statistics for each tracked application
- **Custom Classification**: Ability to customize app categories and names
- **Weekly Trends**: Track usage patterns and productivity trends over time

### 💰 Financial Tracking with Double-Entry Accounting
- **SMS Transaction Parsing**: Automatically extracts spending data from SMS messages (MPESA format)
- **Double-Entry Bookkeeping**: Professional accounting system with balance sheets and income statements
- **Transaction Categorization**: Automatic classification of income vs expense transactions
- **Duplicate Prevention**: Smart detection to prevent processing the same transaction multiple times
- **Goal Tracking**: Set and monitor daily/weekly spending goals

### 📸 Media Consumption Monitoring
- **Daily Image Tracking**: Monitors new images in specific folders (Instagram, Screenshots, Downloads)
- **Timestamp-Based Accuracy**: Only counts images added since last scan
- **Folder-Specific Monitoring**: Configurable target folders for image tracking

### 🎯 Comprehensive Onboarding System
- **SMS Template Configuration**: Set up custom SMS parsing patterns for different financial services
- **App Selection**: Choose which apps to track for usage analytics
- **Folder Selection**: Configure which image folders to monitor
- **Smart Defaults**: Pre-configured templates for popular services and apps

### 📊 Multi-Screen Analytics Interface
- **Enhanced Dashboard**: Central hub with all key metrics and quick actions
- **Spending Analysis**: Detailed financial breakdown with goal tracking
- **App Usage Analysis**: Comprehensive app categorization and productivity insights
- **Media Analysis**: Image consumption patterns and folder monitoring
- **Settings Management**: User preferences and configuration options

## Architecture

### MVVM Pattern
- **UI Layer**: Jetpack Compose with Material Design 3
- **ViewModel Layer**: State management and UI coordination
- **Repository Layer**: Data collection and business logic
- **Data Layer**: Room database with comprehensive entities

### Key Components

#### App Usage Analytics System
- `AppUsageService`: Enhanced analytics and categorization engine
- `AppCategory`: Categorization model with 100+ pre-mapped popular apps
- `AppUsageAnalytics`: Detailed usage tracking with productivity metrics
- `AppUsageAnalysisScreen`: Comprehensive analytics UI with productivity insights

#### Financial System
- `AccountingService`: Double-entry bookkeeping implementation
- `SmsTransaction`: Transaction parsing and storage
- `Account` & `JournalEntry`: Professional accounting entities

#### Database (Room)
- **Version 8** with enhanced schema
- Comprehensive entities for analytics, accounting, and tracking
- Complex queries for category summaries and productivity insights

#### Navigation & UI Structure
- **Single Activity Architecture**: MainActivity with Jetpack Navigation
- **Onboarding Flow**: SMS Template → App Selection → Folder Selection
- **Main Application**: Dashboard → Analysis Screens (Spending/App Usage/Media) → Settings
- **Responsive Design**: Material Design 3 with adaptive layouts

## App Categorization

### Predefined Categories
- **Productive**: Productivity, Education, Business, Health & Fitness, Finance
- **Social**: Social Media, Communication
- **Entertainment**: Entertainment, Games, Music
- **Utilities**: News, Utilities, Photography, Shopping, Travel, Food & Drink, Lifestyle, Sports

### Auto-Classification
100+ popular apps are automatically categorized, including:
- **Social Media**: Facebook, Instagram, Twitter, TikTok, LinkedIn
- **Productivity**: Microsoft Office, Google Docs, Notion, Todoist, Trello
- **Communication**: WhatsApp, Telegram, Zoom, Discord, Slack
- **Entertainment**: Netflix, YouTube, Spotify, Prime Video, Disney+

## Permissions Required

- `READ_SMS`: Parse transaction data from SMS messages
- `READ_MEDIA_IMAGES`: Count daily images (API 33+)
- `READ_EXTERNAL_STORAGE`: Image access on older Android versions
- `PACKAGE_USAGE_STATS`: Track app usage time (requires manual Settings grant)

## Technical Requirements

- **Minimum SDK**: 26 (Android 8.0)
- **Target SDK**: 34
- **Language**: Kotlin
- **Architecture**: MVVM with Jetpack Compose
- **Database**: Room with KSP annotation processing
- **Background Sync**: WorkManager (4-hour intervals)

## Key Features in Detail

### Productivity Analytics
- **Productivity Score**: 0-100 score based on time spent in productive vs non-productive apps
- **Time Breakdown**: Visual breakdown of productive vs non-productive screen time
- **Category Distribution**: Percentage-based usage across all app categories
- **App Rankings**: Individual app usage with productivity indicators

### Manual Data Controls
- **Individual Refresh Buttons**: Separate manual triggers for SMS, images, and app usage
- **Full Data Refresh**: Complete synchronization of all data sources
- **Background Sync**: Automated WorkManager scheduling every 4 hours

### Data Accuracy Features
- **SMS Duplicate Prevention**: Unique constraints prevent reprocessing transactions
- **Image Timestamp Tracking**: MediaStore timestamps ensure accurate daily counts
- **App Usage Integration**: Real-time usage statistics from Android's UsageStatsManager

## Development

### Build Commands
```bash
# Clean build
./gradlew clean

# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Run tests
./gradlew test

# Run lint checks
./gradlew lint
```

### Adding New Features

#### New App Categories
Modify `AppCategoryMapper` in `AppCategory.kt` to add new app mappings or categories.

#### Custom SMS Patterns
Update regex patterns in `DashboardRepository.kt` for different financial service formats.

#### Additional Tracked Folders
Modify `targetFolders` in `DashboardRepository.kt` to monitor new image directories.

## Database Schema

### Core Entities
- `AppUsageAnalytics`: Enhanced usage tracking with categories and productivity metrics
- `AppCategory`: App classification and tracking preferences
- `SmsTransaction`: Financial transactions from SMS parsing
- `Account` & `JournalEntry`: Double-entry accounting system
- `DailyImageCount`: Daily image consumption tracking

### Analytics Capabilities
- Category-based usage summaries
- Productivity insights and scoring
- Weekly usage trends and patterns
- Individual app usage history

## Privacy & Security

- All data stored locally using Room database
- No external data transmission
- SMS parsing operates on device only
- Usage statistics remain private to the device
- Accounting data uses standard double-entry principles

## Known Considerations & Current Issues

### Database Schema Migration
- **Current Issue**: Room database schema integrity error requiring version update
- **Impact**: App may crash on first launch after schema changes
- **Solution**: Database version management and proper migration handling

### Feature Limitations
- SMS parsing optimized for MPESA format (adjustable for other services)
- App usage requires special permission grant in Android Settings (`PACKAGE_USAGE_STATS`)
- Image counting accuracy depends on MediaStore timestamp reliability
- Productivity scoring based on predefined category classifications

### Performance Considerations
- Background sync runs every 4 hours via WorkManager
- Large SMS databases may impact initial parsing performance
- App usage statistics require system permission that users must grant manually
- Database operations use Room with coroutines for non-blocking UI