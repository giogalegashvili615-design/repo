# AGENTS.md

## What this checkout contains

`archlinuxcn/` and `alarmcn/` are the Arch Linux CN package repository (the
repo's own CI runs `./pre-commit --all`, which only scans `archlinuxcn/`).

`iosify-lsposed/` is an Android Studio project: an LSPosed/Xposed module that
restyles Launcher3-based launchers. It is unrelated to the package repo and is
built with the Base44 compose file.

## Building the APK

```bash
docker compose -f docker-compose.base44.yml up builder    # one-shot build
docker compose -f docker-compose.base44.yml up -d         # build + download page on :3000
```

* Image `mingc/android-build-box` ships JDK 21 + Android SDK (platforms 34/35/36,
  build-tools 34.0.0) but **no Gradle**, so the compose command downloads Gradle
  8.9 into the `gradle-dist` volume on first run (AGP 8.5.2 needs Gradle >= 8.7).
* Gradle caches live in the `gradle-home` volume; dependencies come from
  `google()`, `mavenCentral()` and `api.xposed.info`.
* Output: `iosify-lsposed/apk/iosify-launcher-0.1-debug.apk` (debug-signed, which
  is what LSPosed needs for a module). `web` (nginx) serves that folder on port
  3000 as a download page — the project has no UI of its own.
* `up -d` re-runs the one-shot `builder` each time, so the APK is rebuilt.

## Verifying a build

```bash
BT=/opt/android-sdk/build-tools/34.0.0
docker compose -f docker-compose.base44.yml run --rm --no-deps \
  -v "$PWD/iosify-lsposed/apk:/check:ro" --entrypoint bash builder -lc \
  "$BT/aapt dump badging /check/iosify-launcher-0.1-debug.apk && $BT/apksigner verify --print-certs /check/iosify-launcher-0.1-debug.apk"
```

Expect package `com.example.iosify`, `sdkVersion:'26'`, `targetSdkVersion:'34'`,
`assets/xposed_init` in the APK and a `CN=Android Debug` signer. The hook class
is `com.example.iosify.MainHook` (declared in `assets/xposed_init`).

Build outputs (`build/`, `app/build/`, `.gradle/`) are gitignored; only the APK
in `iosify-lsposed/apk/` is kept in the repo so it can be downloaded.
