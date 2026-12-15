# AGENTS.md

## What this checkout contains

`archlinuxcn/` and `alarmcn/` are the Arch Linux CN package repository (the
repo's own CI runs `./pre-commit --all`, which only scans `archlinuxcn/`).

Two unrelated Android projects are built here with the Base44 compose file:

* `iosify-lsposed/` — LSPosed/Xposed module that restyles Launcher3 launchers.
* `HyperDialer/` — Kotlin/Jetpack Compose default-dialer app.

## Building the APKs

```bash
docker compose -f docker-compose.base44.yml up builder hyper-builder   # one-shot builds
docker compose -f docker-compose.base44.yml up -d                      # builds + download page on :3000
```

Both APKs land in `downloads/` (committed, so they can be downloaded) and
`web` (nginx) serves that folder on port 3000. Neither project has a UI of its
own. `up -d` re-runs both one-shot builders, so the APKs are rebuilt.

* Image `mingc/android-build-box` ships JDK 21 + Android SDK but **no Gradle**,
  so each builder downloads its own Gradle into a `*-gradle-dist` volume.
* `iosify-lsposed`: Gradle 8.9, AGP 8.5.2, compileSdk 34. Output
  `downloads/iosify-launcher-0.1-debug.apk`, debug-signed (what LSPosed needs).
* `HyperDialer`: Gradle 9.9.4, AGP 9.1.1, compileSdk 37 (targetSdk stays 36).
  Its 2026.12 Compose dependency set requires AGP >= 9.1 and compileSdk 37, so
  the compose command installs `platforms;android-37.0` with `sdkmanager`
  (not preinstalled in the image). AGP 9 has built-in Kotlin: do **not** add
  the `org.jetbrains.kotlin.android` plugin back; keep
  `org.jetbrains.kotlin.plugin.compose` and the `kotlin { compilerOptions }`
  block. Output `downloads/hyper-dialer-1.0.0-debug.apk` (package
  `com.hyperdialer.debug`).
* Source fixes made to get HyperDialer compiling (the zip never had been built):
  missing `getValue`/`setValue` imports in `MainActivity`, `android.app.ServiceInfo`
  → `android.content.pm.ServiceInfo`, missing `layout.offset` and
  `gestures.detectTapGestures` imports in `DialerScreen`, and `kotlinOptions`
  → `compilerOptions` DSL.

## Verifying a build

```bash
BT=/opt/android-sdk/build-tools/37.0.0
docker compose -f docker-compose.base44.yml run --rm --no-deps \
  -v "$PWD/downloads:/check:ro" --entrypoint bash hyper-builder -lc \
  "$BT/aapt dump badging /check/hyper-dialer-1.0.0-debug.apk | head -5 && $BT/apksigner verify --print-certs /check/hyper-dialer-1.0.0-debug.apk | head -3"
```

Expect `package: name='com.hyperdialer.debug' versionName='1.0.0'`,
`sdkVersion:'26'`, `targetSdkVersion:'36'`, and an `CN=Android Debug` signer.
For the iOSify module expect `com.example.iosify`, `sdkVersion:'26'`,
`assets/xposed_init` and the hook class `com.example.iosify.MainHook`.

Build outputs (`build/`, `app/build/`, `.gradle/`) are gitignored; only the
APKs in `downloads/` are kept in the repo.
