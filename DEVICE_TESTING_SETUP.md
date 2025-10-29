# Device Testing Setup Guide

This guide will help you set up your Android device to test the Mindful Metrics app.

## Prerequisites

1. **Android Studio** - Ensure Android Studio is installed with Android SDK
2. **USB Cable** - For connecting your device to your computer
3. **Android Device** - Running Android 8.0 (API 26) or higher

## Device Setup

### Step 1: Enable Developer Options

1. Go to **Settings** > **About phone**
2. Find **Build number** and tap it **7 times**
3. You'll see "You are now a developer!" message
4. Developer options are now enabled in Settings

### Step 2: Enable USB Debugging

1. Go to **Settings** > **System** > **Developer options**
   (Location may vary: **Settings** > **Developer options**)
2. Enable **USB debugging**
3. Enable **Install via USB** (if available)
4. Enable **USB debugging (Security settings)** (if available)

### Step 3: Connect Device

1. Connect your Android device to your computer via USB
2. On your device, you'll see a popup asking to "Allow USB debugging?"
3. Check **"Always allow from this computer"**
4. Tap **OK**

## Android Studio Setup

### Step 1: Verify Device Connection

1. Open Android Studio
2. Open the Mindful Metrics project
3. Look for your device in the device selector (top toolbar)
4. If device doesn't appear, try:
   - Disconnect and reconnect USB cable
   - Restart ADB: `./gradlew clean` or Tools > SDK Manager > SDK Tools > Android SDK Platform-Tools

### Step 2: Run Configuration

The project is already configured with a debug run configuration. To run:

1. Select your device from the device dropdown
2. Click the **Run** button (green triangle) or press `Shift + F10`
3. The app will build and install on your device

## Build Commands for Device Testing

```bash
# Build and install debug APK on connected device
./gradlew installDebug

# Build debug APK only (manual install)
./gradlew assembleDebug

# Uninstall from device
./gradlew uninstallDebug

# Run tests on connected device
./gradlew connectedAndroidTest
```

## Testing the App Features

### Required Permissions Testing

When you first run the app, you'll need to grant permissions:

1. **SMS Permission**: Grant to test spending tracking
2. **Media/Storage Permission**: Grant to test image counting
3. **Usage Stats Permission**:
   - Tap "Grant Usage Stats Permission" button
   - Navigate to **Settings** > **Special app access** > **Usage access**
   - Find "Mindful Metrics" and enable it
   - Return to the app

### Feature Testing Checklist

- [ ] **App launches successfully**
- [ ] **Permissions requested and granted**
- [ ] **"Refresh SMS Data" button works** (checks for MPESA/spending messages)
- [ ] **"Check for New Images" button works** (scans target folders)
- [ ] **"Refresh App Usage" button works** (requires Usage Stats permission)
- [ ] **"Refresh Data" button works** (updates all data sources)
- [ ] **Data displays correctly** in the three dashboard cards

### Manual Testing Data

To test the features:

1. **SMS Testing**: Send yourself a test SMS with "spent Ksh 100.00" to test parsing
2. **Image Testing**: Save an image to Downloads or take a screenshot
3. **App Usage**: Use Twitter, WhatsApp, or Pinterest, then refresh app usage

## Troubleshooting

### Device Not Detected

```bash
# Check if device is detected by ADB
adb devices

# If no devices listed:
# 1. Check USB cable and connection
# 2. Ensure USB debugging is enabled
# 3. Try different USB port
# 4. Restart ADB: adb kill-server && adb start-server
```

### App Install Fails

```bash
# Check for conflicting installations
adb uninstall com.ash.mindfulmetrics.debug
adb uninstall com.ash.mindfulmetrics

# Clear ADB cache
adb kill-server
adb start-server
```

### Permissions Issues

If the app crashes due to permissions:
1. Go to **Settings** > **Apps** > **Mindful Metrics**
2. Go to **Permissions** and manually grant all required permissions
3. For Usage Stats: **Settings** > **Special app access** > **Usage access**

### Performance Issues

- Use debug build configuration for testing
- Check Android Studio's Logcat for error messages
- Monitor memory usage in Android Studio Profiler

## Logs and Debugging

### View App Logs
```bash
# View all logs
adb logcat

# Filter for app logs only
adb logcat | grep "MindfulMetrics"

# Clear logs
adb logcat -c
```

### Debug in Android Studio
1. Set breakpoints in code
2. Run in debug mode (Debug button or Shift + F9)
3. Use step-through debugging when app hits breakpoints

## Production Testing

When ready to test the release version:

```bash
# Build release APK
./gradlew assembleRelease

# Install release version
./gradlew installRelease
```

The release version will have:
- No debug suffix in package name
- Optimized performance
- No debugging capabilities