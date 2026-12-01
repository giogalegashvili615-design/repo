# AI App Blocker (Android / HyperOS)

Kotlin + Jetpack Compose. Real blocking via an AccessibilityService.

## Build
1. Open this folder in Android Studio (Koala+ / JDK 17) and let Gradle sync.
2. Run on a device or build the APK: Build > Build APK(s).

## First run (required)
1. Open the app > "Open settings" > Accessibility > Downloaded apps > AI App Blocker > turn on.
2. On HyperOS / MIUI also allow:
   - Settings > Apps > Manage apps > AI App Blocker > Autostart: ON
   - Battery saver: "No restrictions"
   - Other permissions > "Display pop-up windows while running in the background": ON
   - Lock the app in the Recents screen so it is not killed.

## How it works
- BlockerService gets a window-change event each time an app opens.
- Store.isBlocked() checks: manual block, block-time schedule (works across midnight), focus mode, 5-min unlock.
- If blocked, it sends the user Home and shows BlockActivity.
- Rules are saved on the device (SharedPreferences).
