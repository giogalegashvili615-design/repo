# iOSify Launcher (LSPosed module)
1. Open in Android Studio, Build > Build APK.
2. Install, enable in LSPosed, tick your launcher in scope, reboot (the icon mask is read at zygote start).
3. Force-stop the launcher.
Works on Launcher3-based launchers (AOSP / Pixel). Check `adb logcat | grep iOSify` for hook failures.

## Building without Android Studio

```
docker compose -f ../docker-compose.base44.yml up builder
```

Gradle compiles the module in an Android SDK container and copies the result to
`apk/iosify-launcher-0.1-debug.apk`. `docker compose -f ../docker-compose.base44.yml up -d`
also starts `web` on port 3000, which serves that folder as a download page.

The build needs JDK 17 (AGP 8.5.2), the Android SDK platform 34 + build-tools 34,
and network access to `google()` / `api.xposed.info` for dependencies.
