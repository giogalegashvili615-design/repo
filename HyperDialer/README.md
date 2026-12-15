# Hyper Dialer

A native Kotlin and Jetpack Compose default-phone-app starter with a HyperOS-inspired interface. Open this directory in Android Studio and let Gradle sync. The project uses JDK 17+, Android SDK 37 (compileSdk 37, targetSdk 36) and minSdk 26.

## Included

- Android default dialer role request and `ACTION_DIAL` handling
- `InCallService`, reactive call state, full-screen incoming call notification, and call actions
- Call log and contacts readers, T9 contact matching, dual account call controls
- Compose Material 3 light/dark surfaces, spring-driven keypad, Haze blur surfaces, haptics, and proximity screen-off behavior
- Optional runtime permissions requested in context

The call screen includes saved notes and an optional microphone-only voice memo. Ordinary third-party Android apps cannot record both sides of a carrier call through the public SDK; the memo is clearly labeled as mic-only and does not claim to capture call audio.

Before publishing, configure a signing key, privacy policy, app branding, and Play policy disclosures for call-log and contacts access.

## Building from the command line

```
docker compose -f ../docker-compose.base44.yml up hyper-builder
```

Gradle 9.9.4 + AGP 9.1.1 in an Android SDK container (it installs the android-37
platform on first run) produce `../downloads/hyper-dialer-1.0.0-debug.apk`, which
`docker compose -f ../docker-compose.base44.yml up -d` serves on port 3000.
The debug variant carries the `.debug` application id suffix and the debug
signing key; a release build needs your own keystore.
