# Working notes for this repository

This repository is the **archlinuxcn package collection** (`alarmcn/`, `archlinuxcn/`, `parse-pkgbuild`, `pre-commit`, …).
It has no web application of its own, so nothing here is "the app" — `docker-compose.base44.yml` only serves build
artifacts for the sandbox preview.

## GlassNotes (native Android, Jetpack Compose)

- Source: `glass_notes/` — Kotlin only, a single `app/src/main/java/com/example/glassnotes/MainActivity.kt`
  (all UI is Compose). The zip has no Gradle wrapper and no launcher icon; the icon added here lives in
  `app/src/main/res/`: adaptive `mipmap-anydpi-v26/ic_launcher{,_round}.xml` over the vector drawables
  `ic_launcher_background` (amber gradient), `ic_launcher_foreground` (white note sheet) and
  `ic_launcher_monochrome` (themed icons, API 33+). minSdk is 26, so the adaptive icon needs no PNG fallback.
  `glass_notes/dist/icon.png` (512 px, Play-Store size) is rasterized from an SVG copy of the same artwork with
  `apk add rsvg-convert && rsvg-convert -w 512 -h 512 icon.svg -o icon.png` (alpine already has `librsvg` but not
  the `rsvg-convert` package) and is what the download page shows.
- App name: `android:label="Notes"` in the manifest; the APK is `notes.apk`.
- Deliverable: `glass_notes/dist/notes.apk`, served by the nginx `web` service on host port 3000.
  `glass_notes/dist/builds.html` lists all three builds (`/builds.html`), a card each with its own
  `/assistant.apk`, `/notes.apk`, `/cluck_and_dash.apk` download link. The previous Cluck & Dash APK stays downloadable at `/cluck_and_dash.apk`
  (nginx `alias` to `cluck_and_dash/dist`, mounted at `/srv/cluck` — a file bind-mount into the read-only nginx
  root fails with "read-only file system", mount a directory instead).

## Assistant site (landing page on `/`)

- `assistant_site/index.html` is the single-file marketing site served at `/`: hero with the phone mock, three
  feature cards, the **$4 / month** pricing card, and the APK download button. No build step, no dependencies.
- Served by nginx as `location = / { root /srv/site; try_files /index.html =404; }` with
  `./assistant_site:/srv/site:ro` mounted in compose. **Do not use `alias` on the exact-match `location = /`** —
  nginx 1.31 concatenates index handling onto the alias and answers `500 "/srv/site/index.htmlindex.html" is not
  a directory`.
- **Checkout** (`payments/`, Node 22 + Express + `stripe`): `POST /api/checkout` creates a Stripe Checkout
  Session in `subscription` mode with inline `price_data` — $4.00 USD / month, so no Price ID has to be created
  in the dashboard. Stripe Checkout offers **Google Pay** (and Apple Pay) on supported devices once the Stripe
  account has wallets enabled. `success_url` / `cancel_url` are built from `BASE44_PUBLIC_HOST_SUFFIX`
  (`https://3000-<suffix>/`), so never hardcode them.
- nginx proxies `location /api/` to `http://payments:8000`, so the browser talks to the site's own origin.
  **Restart the `web` service after editing `nginx.conf`** — the file is bind-mounted, but nginx only reads it at
  start (`docker compose ... restart web`).
- Without `STRIPE_SECRET_KEY` the service still boots: `/api/health` reports `{"checkout":false}` and
  `/api/checkout` answers `503 {"error":"not_configured"}`, which the page turns into a friendly note. The key is
  delivered by the platform in `/run/base44/app.env` (`env_file`, listed last so a dashboard value wins).
- `npm install` runs from the compose command into the bind-mounted `payments/` dir (no lockfile committed).

### Rebuilding the APK

Toolchain: the `flutter-android-builder` image (JDK 17 + Android SDK with platforms 35/36 and build-tools 35/36)
plus a downloaded Gradle **8.9** — AGP 8.6.1 does not work on the Gradle 9.x that the Flutter build cached.
`gradle` is not in the image, so fetch the distribution once:

```bash
mkdir -p /tmp/glassbuild/gradlehome /tmp/glassbuild/out
cd /tmp/glassbuild && curl -sSLo gradle-8.9-bin.zip https://services.gradle.org/distributions/gradle-8.9-bin.zip
docker run --rm -v /tmp/glassbuild:/w alpine sh -c "apk add --no-cache unzip; cd /w && unzip -q gradle-8.9-bin.zip"
cp -r /app/glass_notes /tmp/glassbuild/src
docker run --rm -v /tmp/glassbuild:/work -w /work flutter-android-builder bash -lc '
  export GRADLE_USER_HOME=/work/gradlehome
  cd /work/src && /work/gradle-8.9/bin/gradle --no-daemon \
    -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g" assembleRelease'
```

- **Heap is the trap**: the default 512 MiB heap makes `:app:mergeDexRelease` die with
  `D8: java.lang.OutOfMemoryError`, which surfaces as the useless "Could not receive a message from the daemon".
  Always pass the `-Dorg.gradle.jvmargs` above.
- `assembleRelease` produces an **unsigned** APK (`app-release-unsigned.apk`) because the project has no signing
  config. Sign it with a debug keystore so it installs, then verify:

```bash
BT=/opt/android-sdk/build-tools/35.0.0
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
$BT/zipalign -f -p 4 src/app/build/outputs/apk/release/app-release-unsigned.apk out/aligned.apk
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --out out/notes.apk out/aligned.apk
```

- Debug-key signed is fine for sideloading; a Play Store upload needs a real keystore.
- There is no emulator here, so runtime behaviour is not exercised. The build is verified by
  `aapt dump badging` (`com.example.glassnotes`, minSdk 26, targetSdk 35, launchable `MainActivity`) and
  `apksigner verify --print-certs`.

## GlassAssistant (native Android, Jetpack Compose chat UI)

- Source: `glass_assistant/` — Kotlin + Compose (`MainActivity.kt` UI, `Gemini.kt` REST call to
  `generativelanguage.googleapis.com`). The zip as delivered did **not** compile: `MainActivity.kt` used
  `MutableInteractionSource` without `import androidx.compose.foundation.interaction.MutableInteractionSource`
  (fixed in the committed source).
- No API key is baked in: the app reads the Gemini key from its own *Settings* screen (SharedPreferences `cfg`)
  and answers in "Demo mode" while it is blank. Keep it that way — never embed `GEMINI_API_KEY` in the APK.
- Icon added the same way as the Notes app (`res/drawable/ic_launcher_{background,foreground,monochrome}.xml` +
  `res/mipmap-anydpi-v26/ic_launcher{,_round}.xml`): the glass sphere from the app's empty state. Manifest label
  `Assistant`, applicationId `com.example.glassassistant`, minSdk 26, targetSdk 35.
- Build: same toolchain as GlassNotes — `flutter-android-builder` + Gradle **8.9** + the `-Dorg.gradle.jvmargs`
  heap flag (AGP 8.7.3 needs Gradle ≥ 8.9 and dies on the default heap). Copy the source to a host-mounted work
  dir, `assembleRelease`, `zipalign`, `apksigner sign` with `/tmp/glassbuild/debug.keystore`.
- Deliverable: `glass_assistant/dist/assistant.apk` (10.7 MB, debug-key signed), served at `/assistant.apk` by
  the nginx `web` service — `location = /assistant.apk` aliased to `/srv/assistant`, bind-mounted from
  `glass_assistant/dist` (directories, not single files into the read-only root).
- No emulator here: verified with `aapt dump badging` (package, label `Assistant`, minSdk 26, targetSdk 35,
  launchable `MainActivity`, adaptive icon present) and `apksigner verify`. Runtime behaviour (Gemini round-trip,
  glass tab bar) is not exercised.

## Cluck & Dash 3D (Flutter game)

- Source: `cluck_and_dash/` (`lib/*.dart`, `pubspec.yaml`). The zip as delivered did **not** compile:
  `world_painter.dart` referred to `eggs` instead of `engine.eggs`; that is fixed in the committed source.
  Dart only, no asset files, single dependency
  `shared_preferences`. The 3D-ish visuals are painted with `CustomPainter` (`lib/world_painter.dart`).
- Deliverable: `cluck_and_dash/dist/cluck_and_dash.apk` (Flutter release build), still downloadable at
  `http://localhost:3000/cluck_and_dash.apk` through the nginx `web` service (its own `index.html` is not the
  preview landing page — `assistant_site/index.html` is).

### Rebuilding the APK

The zip this project came from has no `android/` platform folder, so the Android scaffold has to be generated once.
Flutter is **not** installed on the sandbox host — everything runs in a container. A toolchain image with
Flutter stable + Android SDK (cmdline-tools, platform 35/36, build-tools 35/36) + JDK 17 can be built from a
Dockerfile that only installs SDKs (never copy app source into the image):

```bash
mkdir -p /tmp/apkwork && \
docker run --rm -v /tmp/apkwork:/work -v /app/cluck_and_dash:/src:ro \
  -e GRADLE_USER_HOME=/work/gradle flutter-android-builder bash -lc '
  set -e
  cd /work
  flutter create --org com.cluckandash --project-name cluck_and_dash --platforms=android app
  cp -r /src/lib/. app/lib/
  cp /src/pubspec.yaml /src/analysis_options.yaml app/
  cd app && flutter pub get && flutter build apk --release
  cp build/app/outputs/flutter-apk/app-release.apk /work/cluck_and_dash.apk'
```

Smoke check without a device: a `flutter test` widget test that sets a 390×844 surface, taps *Start Run*, pumps frames
and renders `matchesGoldenFile` images for menu / playing / game over proves the game boots, ticks and paints.
Text shows as black boxes there (the test fonts are the Ahem placeholders) and the "Best run" capsule reports a
~12 px `RenderFlex` overflow — an artifact of those square fonts, not of real devices. `shared_preferences` needs
`SharedPreferences.setMockInitialValues({})` and the pub cache must be on a host-mounted path, otherwise the
ephemeral container's `/root/.pub-cache` paths in `.dart_tool/package_config.json` go stale between runs.

Notes learned the hard way:

- `flutter create` is run into an empty `app/` directory and the real `lib/` + `pubspec.yaml` are copied over it —
  running it inside the source directory risks the template overwriting files.
- The first `flutter build apk` downloads the Android NDK, Gradle and AGP artifacts (several hundred MB, ~5–10 min).
  Keep `GRADLE_USER_HOME` on a host-mounted path so a rebuild does not re-download Gradle.
- The release APK is debug-key signed (fine for sideloading); a Play Store upload would need a real keystore.
- `docker run` started in the background with `nohup … &` keeps going after `run_shell_command` returns, so a long
  build can be started once and watched with `tail -f` on its log.

## Blob Wallet (Android WebView wrapper)

- Source: `blob_wallet/` (from the uploaded zip): Kotlin `MainActivity` hosts a WebView over the local
  `app/src/main/assets/index.html` wallet UI (`https://appassets.androidplatform.net/assets/index.html` through
  `WebViewAssetLoader`), package `ge.blobwallet.app`, label `Blob Wallet`, minSdk 24.
- Build: the zip has no Gradle wrapper. Same toolchain as the other apps (`flutter-android-builder` + Gradle
  **8.9** + `-Dorg.gradle.jvmargs` heap flag). Only two build edits were needed: AGP 8.5.2 → **8.6.1** and
  compileSdk/targetSdk 34 → **35**, because the image only carries SDK platforms 35/36.
- Icon: the artwork is the user-supplied 512 px squircle, kept at `blob_wallet/icon-source.png` (and as
  `blob_wallet/dist/icon.png`). `mipmap-*/ic_launcher{,_round}.png` are that image scaled to 48/72/96/144/192;
  `mipmap-*/ic_foreground.png` is the same artwork **full-bleed** at 108/162/216/324/432 for the existing adaptive
  icon, whose background is `@color/ic_bg` (#B9AEFF). That colour is exactly the icon's own lavender, so the
  squircle's edge is invisible under the adaptive mask — do not add padding around the foreground, it only makes
  the blob shrink.
- The uploaded `BlobWallet-android1.zip` update (versionCode **2** / 1.1, same package) turned `index.html` into an
  account-gated app: a lavender sign-in overlay (`#auth`, email+password hashed with `crypto.subtle` and kept in
  `localStorage` under `bw3a`/`bw3u`, or a Google preview sheet when `GOOGLE_CLIENT_ID` is empty), a ₾0.00 starting
  balance, `#topb` top-up and Sign out on the profile tab. Its build files went back to AGP 8.5.2 / compileSdk 34;
  keep this repo's 8.6.1 / 35 bump. The zip's own mipmap PNGs are the original artwork — the committed icons stay
  the scaled user-supplied squircle described below.
- Deliverable: `blob_wallet/dist/blob_wallet.apk` (2.7 MB, debug-key signed), served at `/blob_wallet.apk`
  (nginx `alias` → `/srv/blobwallet`, bind-mounted from `blob_wallet/dist`), with a card on `/builds.html`.
- Verified: `aapt dump badging` (package, label, minSdk 24, targetSdk 35, launchable `MainActivity`, adaptive
  icon) and `apksigner verify`; the packaged 432×432 foreground compares byte-identical to the generated
  `mipmap-xxxhdpi/ic_foreground.png`. Runtime behaviour is not exercised — there is no emulator here.

## Wallet (native Android, Kotlin + Compose, NFC tap-to-pay demo)

- Source: `mumin_wallet/` (from `MuminWallet-Android.zip`): `MainActivity` drives NFC reader mode + biometrics,
  `PayService` is an HCE `HostApduService`, `Wallet.kt` holds the demo balance/token/HMAC, `Ui.kt` renders the
  Wallet / Terminal tabs. Package `ge.mumin.wallet`, minSdk 30, targetSdk **35**.
- **Name**: the zip shipped as "Mumin Wallet"; the manifest label and `strings.xml` `hce_desc` were changed to
  **Wallet** at the user's request. The package id, theme name (`Theme.Mumin`) and directory keep the original
  `mumin` naming — renaming them would change the app's identity and let it install alongside itself.
- Build edits, same as Blob Wallet: AGP 8.5.2 → **8.6.1** and compileSdk/targetSdk 34 → **35** (the image only
  has platforms 35/36). Compose compiler 1.5.14 pairs with Kotlin 1.9.24 — do not bump one alone.
- No launcher icon in the zip, so the APK uses the stock Android icon (the other apps got bespoke artwork; this
  one has none supplied).
- Deliverable: `mumin_wallet/dist/wallet.apk` (~40 MB — Compose + `material-icons-extended`), debug-key signed,
  served at `/wallet.apk` (nginx `alias` → `/srv/wallet`, bind-mounted from `mumin_wallet/dist`) with a card on
  `/builds.html`. The APK is a two-phone NFC demo: a real bank terminal will not accept it (see the project
  README), and there is no emulator here, so the tap-to-pay round trip is untested.

## Math Agent (native Android, Jetpack Compose)

- Source: `mathagent/` (from `MathAgent-Android.zip`): `MainActivity.kt` is the whole UI (Solve / Graph /
  Practice / History tabs), `Solver.kt` is offline maths. Package `com.mathagent`, label `Math Agent`,
  minSdk 26, compileSdk/targetSdk **34** (unchanged — platform 34 is installed below, so no 35 bump was needed).
- Icon: the user-supplied 1024 px glossy red square with a white Σ, kept at `mathagent/icon-source.png`
  (`dist/icon.png` is the 512 px version). `mipmap-*/ic_launcher{,_round}.png` are that image scaled to
  48/72/96/144/192 (round = circular crop); `mipmap-*/ic_foreground.png` is the same artwork **full-bleed** at
  108/162/216/324/432 with `@color/ic_bg` (#E63946) behind it, and `ic_launcher_monochrome.png` is the Σ alone
  (alpha from luminance above 190) for themed icons. The Σ spans 46% of the canvas, inside the 72/108 safe zone,
  so the foreground needs no padding. The zip had no icon at all; the manifest gained
  `android:icon` / `android:roundIcon`.
- Toolchain in this sandbox: the `flutter-android-builder` image from earlier sessions is **not** present.
  `eclipse-temurin:17-jdk-jammy` (apt `unzip curl`) + Android cmdline-tools + `sdkmanager "platform-tools"
  "platforms;android-34" "build-tools;34.0.0"` + Gradle **8.7** (matches the project's wrapper properties),
  all kept on a host-mounted `/tmp/mabuild` so a rebuild does not re-download. Keep the
  `-Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g"` heap flag.
- Deliverable: `mathagent/dist/mathagent.apk` (9.8 MB, debug-key signed), served at `/mathagent.apk`
  (nginx `alias` → `/srv/mathagent`, bind-mounted from `mathagent/dist`) with the first card on `/builds.html`.
- Verified: `aapt dump badging` (package, label, minSdk 26, targetSdk 34, launchable `MainActivity`, adaptive
  icon `res/BW.xml`) and `apksigner verify`; each packaged `ic_launcher.png` is pixel-identical to the generated
  one, and the 432 px foreground still has the white Σ at its centre. Runtime behaviour is not exercised —
  there is no emulator here.

## Music (iOS 26 style player, Android WebView wrapper)

- Source: `ios26music/` (from `iOS26Music-Android.zip`): Java `MainActivity` hosts the single-file
  `app/src/main/assets/index.html` (53 KB) in a WebView through `WebViewAssetLoader`
  (`https://appassets.androidplatform.net/assets/index.html`, so IndexedDB keeps the imported MP3s), opens the
  system file picker for "Add MP3", and sends the Back button to Now Playing / Up Next first. Package
  `com.ios26.music`, label `Music`, minSdk 26, compileSdk/targetSdk **34**.
- Build: AGP **8.7.3** needs Gradle **8.9** (the project's own wrapper version), so use `gradle-8.9` in
  `/tmp/mabuild`, not the 8.7 that Math Agent uses. Same `eclipse-temurin:17-jdk-jammy` + SDK (platform 34,
  build-tools 34/35) and `-Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g"` heap flag.
- The zip already carries its icon (adaptive only: `@color/ic_launcher_background` #FA2D48 + white note vector);
  minSdk 26 means no PNG fallback is needed. `app/build.gradle.kts` sets `signingConfig = debug` for release,
  so `assembleRelease` emits an **already signed** `app-release.apk` — no separate `zipalign`/`apksigner` step.
- Theme: the app has a **Dark Mode** switch in **Library → Settings** (`html.dark` / `html.light` on `<html>`,
  stored in `localStorage` under `theme` as `"dark"`/`"light"`; `system` — the default — follows
  `prefers-color-scheme`). All dark colours live in the `html.dark` variable block; the `@media` blocks are only
  the pre-JS fallback, so add new colours as variables there rather than new media queries.
- Deliverable: `ios26music/dist/music.apk` (0.4 MB), served at `/music.apk` (nginx `alias` → `/srv/music`,
  bind-mounted from `ios26music/dist`) with the first card on `/builds.html`.
- Verified: `apksigner verify` (CN=Android Debug), `aapt dump badging` (package, label `Music`, minSdk 26,
  targetSdk 34, launchable `MainActivity`, adaptive icon) and the packaged `assets/index.html` is 53,311 bytes.
  Runtime behaviour is not exercised — there is no emulator here.

## Chicken Run 3D (Android WebView game)

- Source: `chicken_run_3d/` (from `ChickenRun3D.zip`): `MainActivity` is a fullscreen immersive WebView over
  `file:///android_asset/index.html`; the game markup/JS is `app/src/main/assets/index.html`. Package
  `com.chickenrun.game`, label `Chicken Run 3D`, minSdk 24, compileSdk/targetSdk **34**. Groovy build
  (`build.gradle`, AGP **8.5.2**), so Gradle **8.7** matches — not the 8.9 used by Music/Assistant.
- The zip loads three.js r128 from cdnjs. `three.min.js` is now **bundled** in `app/src/main/assets/` (603 KB) and
  `MainActivity.shouldInterceptRequest` serves it from assets, so the game plays offline; the network fetch stays
  as the fallback when the asset is absent.
- No signing config in the zip: `assembleRelease` gives `app-release-unsigned.apk`, then `zipalign` + `apksigner
  sign` with `/tmp/mabuild/debug.keystore` (same toolchain/SDK/build-tools 34 as Math Agent).
- Icon is the zip's own vector `res/drawable/ic_launcher.xml` (sky/grass/white chicken); minSdk 24 renders it
  fine, no PNG densities were added.
- Deliverable: `chicken_run_3d/dist/chicken_run.apk` (0.2 MB), served at `/chicken_run.apk` (nginx `alias` →
  `/srv/chicken`, bind-mounted from `chicken_run_3d/dist`) with the first card on `/builds.html`.
- Verified: `apksigner verify` (CN=Android Debug), `aapt dump badging` (package, label, minSdk 24, targetSdk 34,
  launchable `MainActivity`), and both `assets/index.html` (16,882 B) and `assets/three.min.js` (603,445 B) are
  packaged. Runtime gameplay is not exercised — there is no emulator here.

## BeReal (WebView camera app, Kotlin)

- Source: `bereal/` (from `BeRealAndroid.zip`): Kotlin `MainActivity` (`AppCompatActivity`) hosts the single-file
  `app/src/main/assets/index.html` (51 KB) through `WebViewAssetLoader` — it must be served over
  `https://appassets.androidplatform.net/assets/…`, otherwise `getUserMedia` has no secure context. It maps the
  page's camera `PermissionRequest` onto the manifest `CAMERA` permission and implements a file chooser.
  Package `com.example.bereal`, label `BeReal`, minSdk 26, compileSdk/targetSdk **34**.
- Build: Kotlin 1.9.24 + AGP **8.5.2** → Gradle **8.7** (the same as Chicken Run / Math Agent), Compose is not
  used. No signing config: `assembleRelease` → `app-release-unsigned.apk`, then `zipalign` + `apksigner sign` with
  `/tmp/mabuild/debug.keystore`.
- Icon is the zip's own adaptive icon (black background, white camera circle vector).
- Deliverable: `bereal/dist/bereal.apk` (2.5 MB), served at `/bereal.apk` (nginx `alias` → `/srv/bereal`,
  bind-mounted from `bereal/dist`) with the first card on `/builds.html`.
- Verified: `apksigner verify` (CN=Android Debug), `aapt dump badging` (package, label, minSdk 26, targetSdk 34,
  launchable `MainActivity`, `CAMERA` permission, adaptive icon `res/BW.xml`) and the packaged
  `assets/index.html` is 51,159 bytes. Camera capture is not exercised — there is no emulator or camera here.

## Phone / Dialer26 (native Android, Kotlin + Jetpack Compose dialer)

- Source: `dialer26/` (from `Dialer26.zip`): `MainActivity` (keypad, recents, contacts, favorites),
  `InCallActivity` + `DialerInCallService` (in-call UI once the app holds the `ROLE_DIALER`), `Data.kt`
  (contacts/call log/TelecomManager), `CallManager.kt`. Package `com.example.dialer26`, label `Phone`,
  minSdk 29, compileSdk/targetSdk **34** (the zip said 35; only platform 34 is installed here).
- The zip as delivered did **not** compile; two fixes are in the committed source:
  `MainActivity.kt` used `isSystemInDarkTheme()` without
  `import androidx.compose.foundation.isSystemInDarkTheme`, and `InCallActivity.kt` aliased the Compose
  extension property `Icons.Filled.Call` (`import …filled.Call as CallIcon`) and then referenced it without a
  receiver — it now uses `Icons.Filled.Call` directly.
- Icon: the user-supplied artwork (green squircle with a translucent white handset on an off-white canvas) is
  `dialer26/icon-source.png`; `dist/icon.png` is the 512 px version on the artwork's own gradient. The squircle
  is cropped out of the canvas and its handset un-mixed from the green background into an alpha mask, so
  `mipmap-*/ic_foreground.png` is the white handset alone at 108/162/216/324/432 — **scaled to 42.5 %** of the
  canvas, because the handset spans 63.5 % of the artwork and would be clipped by circular launcher masks at
  full bleed. `drawable/ic_launcher_background.xml` is the same vertical gradient (#58F074 → #27C142) sampled
  from the image; `ic_launcher_monochrome.png` is the handset alone. `mipmap-*/ic_launcher{,_round}.png`
  (48/72/96/144/192) are the gradient squircle with the handset at the artwork's own 63.5 % (round: 46 %, so
  the tips survive the circular crop).
- Build: no Gradle wrapper in the zip → Gradle **8.7** (AGP 8.5.2) from `/tmp/mabuild`, SDK at
  `/tmp/mabuild/sdk` (JDK 17 in `eclipse-temurin:17-jdk-jammy`), with the
  `-Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g"` heap flag. No signing config: `assembleRelease` →
  `app-release-unsigned.apk`, then `zipalign` + `apksigner sign` with `/tmp/mabuild/debug.keystore`.
- **Size**: `material-icons-extended` alone is ~35 MB of dex, so the release build enables R8
  (`isMinifyEnabled` + `isShrinkResources`, rules in `app/proguard-rules.pro`) — the unused icons are stripped and
  the APK is ~2.0 MB instead of ~41 MB. Keep minification on: at 41 MB the APK is too big for this repo's git push
  limit, which is why only the minified build has a permanent GitHub URL.
- Deliverable: `dialer26/dist/dialer.apk` (~2.0 MB, R8-minified), served at
  `/dialer.apk` (nginx `alias` → `/srv/dialer`, bind-mounted from `dialer26/dist`) as the first card on
  `/builds.html`.
- Verified: `apksigner verify` (CN=Android Debug), `aapt dump badging` (package, label `Phone`, minSdk 29,
  targetSdk 34, launchable `MainActivity`, adaptive icon `res/BW.xml`), the APK carries all five icon
  densities plus the 108–432 px foreground/monochrome set, the served file is byte-identical to the committed
  APK, and every other `/…​.apk` route still answers 200. Runtime behaviour (placing calls, the dialer role,
  contacts/call-log permissions) is not exercised — there is no emulator or telephony here.

## Unipay (Android WebView card wallet)

- Source: `unipay/` (from `Unipay-Android.zip`): Kotlin `MainActivity` (`AppCompatActivity`) hosts the single-file
  `app/src/main/assets/index.html` (43.5 KB, light/dark card wallet with add / send / done sheets) through
  `WebViewAssetLoader` at `https://appassets.androidplatform.net/assets/index.html` — a secure context, so
  `crypto.subtle` and `localStorage` work. Back press closes an open sheet first (`backJs`), then exits.
  Package `com.unipay.wallet`, label `Unipay`, minSdk 26, compileSdk/targetSdk **34**.
- Build: the zip compiled as delivered (AGP **8.5.2**, Kotlin 1.9.24, no Gradle wrapper) → Gradle **8.7** from
  `/tmp/mabuild`, SDK platform 34 / build-tools 34 in `eclipse-temurin:17-jdk-jammy`, with the
  `-Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g"` heap flag. No signing config: `assembleRelease` →
  `app-release-unsigned.apk`, then `zipalign` + `apksigner sign` with `/tmp/mabuild/debug.keystore`.
- Icon is the zip's own adaptive icon (blue `@color/ic_bg` #1F5BFF + yellow-ring vector `ic_fg.xml`); minSdk 26
  needs no PNG fallback.
- Deliverable: `unipay/dist/unipay.apk` (2.5 MB, debug-key signed), served at `/unipay.apk` (nginx `alias` →
  `/srv/unipay`, bind-mounted from `unipay/dist`) with the first card on `/builds.html`.
- Verified: `apksigner verify` (CN=Android Debug), `aapt dump badging` (package, label `Unipay`, minSdk 26,
  targetSdk 34, launchable `MainActivity`, adaptive icon `res/BW.xml`) and `assets/index.html` is packaged.
  Runtime behaviour is not exercised — there is no emulator here.

## Tidebreaker (Android WebView 3D boat game)

- Source: `tidebreaker/` (from `Tidebreaker-Android.zip`): Kotlin `MainActivity` (plain `Activity`) is a
  fullscreen immersive WebView over `https://appassets.androidplatform.net/assets/index.html` via
  `WebViewAssetLoader`, landscape-locked (`sensorLandscape`), keeps the screen on, exposes a `quit()` JS bridge
  (`window.Android.quit()`), and forwards Back / pause to the page (`window.tbBack`, `window.tbPause`).
  Package `com.tidebreaker.game`, label `Tidebreaker`, minSdk 26, compileSdk/targetSdk **34**.
- The page (`assets/index.html`, 124 KB) loads three.js r128 from `three.min.js` and only falls back to the
  cdnjs URL when that is missing — the zip ships without it, so `assets/three.min.js` (603 KB, the same file as
  Chicken Run's) is committed here and the game plays offline. No code change was needed for that.
- Build: AGP **8.5.2**, Kotlin 1.9.24, project wrapper pins Gradle **8.7** → `/tmp/mabuild/gradle-8.7`, SDK
  platform 34 / build-tools 34 in `eclipse-temurin:17-jdk-jammy`, with the
  `-Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g"` heap flag. No signing config: `assembleRelease` →
  `app-release-unsigned.apk`, then `zipalign` + `apksigner sign` with `/tmp/mabuild/debug.keystore`.
- Icon is the zip's own adaptive icon (`@color/ic_bg` #0A1A26 + `ic_launcher_foreground.xml`: cyan wave, orange
  hull, pale foam line); minSdk 26 needs no PNG fallback.
- Deliverable: `tidebreaker/dist/tidebreaker.apk` (1.8 MB, debug-key signed), served at `/tidebreaker.apk`
  (nginx `alias` → `/srv/tidebreaker`, bind-mounted from `tidebreaker/dist`) as the first card on `/builds.html`.
- Verified: `apksigner verify` (CN=Android Debug), `aapt dump badging` (package, label `Tidebreaker`, minSdk 26,
  targetSdk 34, launchable `MainActivity`, adaptive icon `res/BW.xml`) and `assets/index.html` (123,781 B) plus
  `assets/three.min.js` (603,445 B) are packaged. Gameplay is not exercised — there is no emulator here.

## Ton (Android WebView AI chat shell)

- Source: `ton/` (from `TonAndroid.zip`): Kotlin `MainActivity` (`ComponentActivity`) hosts the single-file
  `app/src/main/assets/ton.html` (70 KB AI chat UI) through `WebViewAssetLoader` at
  `https://appassets.androidplatform.net/assets/ton.html` (secure context for IndexedDB/caches), opens external
  links in the browser, implements a file chooser for the attach button, and exposes a native speech-to-text
  bridge (`AndroidBridge.hasSpeech/listen/stop` → `window.__speech`/`__speechEnd`) because WebView has no Web
  Speech API. Package `com.ton.app`, label `Ton`, minSdk 26, compileSdk/targetSdk **35**.
- Build: AGP **8.7.3** + Kotlin **2.0.21** → Gradle **8.9** from `/tmp/mabuild`, and the SDK needs
  **platform 35** (`sdkmanager "platforms;android-35"`; only 34 was installed before). build-tools 35.0.0 for
  `zipalign`/`apksigner`, `eclipse-temurin:17-jdk-jammy`, `-Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g"`.
  No signing config: `assembleRelease` → `app-release-unsigned.apk`, then sign with `/tmp/mabuild/debug.keystore`.
- Icon is the zip's own adaptive icon (black background + white ring/plus vector); minSdk 26 needs no PNG fallback.
- Deliverable: `ton/dist/ton.apk` (1.9 MB, debug-key signed), served at `/ton.apk` (nginx `alias` → `/srv/ton`,
  bind-mounted from `ton/dist`) as the first card on `/builds.html`.
- Verified: `apksigner verify` (CN=Android Debug), `aapt dump badging` (package `com.ton.app`, label `Ton`,
  minSdk 26, targetSdk 35, launchable `MainActivity`, adaptive icon `res/BW.xml`, `RECORD_AUDIO` permission) and
  `assets/ton.html` is packaged. Runtime behaviour (speech, chat) is not exercised — there is no emulator here.

## AI App Blocker (native Android, Kotlin + Jetpack Compose)

- Source: `ai_app_blocker/` (from `AIAppBlocker-android.zip`): `MainActivity` (Compose app picker, block-time
  schedule, focus mode), `BlockerService` (AccessibilityService on `typeWindowStateChanged`), `BlockActivity`
  (full-screen block screen), `Store` (SharedPreferences rules). Package `com.aiblocker`, label
  `AI App Blocker`, minSdk 26, compileSdk/targetSdk **35**.
- **Icon fix**: the zip pointed `android:icon` at `@android:drawable/sym_def_app_icon`, which no longer resolves
  (aapt: "attribute value reference does not exist") and left the app icon-less. Committed here: adaptive icon
  `mipmap-anydpi-v26/ic_launcher{,_round}.xml` over `drawable/ic_launcher_background.xml` (blue→violet gradient
  #2F7BFF→#6A5CFF, the app's own `AC`/`AC2` colours) and `drawable/ic_launcher_foreground.xml` (white shield with
  a blue check, inside the 72dp safe zone), plus `monochrome` for themed icons. minSdk 26 needs no PNG fallback.
- Build: AGP **8.6.1** + Kotlin/Compose plugin **2.0.20** → Gradle **8.9** from `/tmp/mabuild`, SDK platform 35 /
  build-tools 35.0.0 in `eclipse-temurin:17-jdk-jammy`, with the
  `-Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g"` heap flag. No signing config: `assembleRelease` →
  `app-release-unsigned.apk`, then `zipalign` + `apksigner sign` with `/tmp/mabuild/debug.keystore`.
- Deliverable: `ai_app_blocker/dist/ai_app_blocker.apk` (6.3 MB, debug-key signed — Compose, not minified), served
  at `/ai_app_blocker.apk` (nginx `alias` → `/srv/aiblocker`, bind-mounted from `ai_app_blocker/dist`) as the first
  card on `/builds.html`.
- Verified: `apksigner verify` (CN=Android Debug) and `aapt dump badging` (package, label, minSdk 26, targetSdk 35,
  launchable `MainActivity`, `application-icon` now resolving to the packaged adaptive icon). Runtime behaviour
  (the accessibility service actually blocking an app) is not exercised — there is no emulator here, and it needs
  the user to enable the service in system settings on their device.

## Verifying the preview

`curl -sS http://localhost:3000/` must return the download page and
`curl -sSI http://localhost:3000/notes.apk` a `200` with `Content-Type: application/vnd.android.package-archive`
(`/cluck_and_dash.apk` and `/assistant.apk` must still answer the same way). Check the served bytes match the committed file:

```bash
curl -sS -o /tmp/dl.apk http://localhost:3000/notes.apk && sha256sum /tmp/dl.apk glass_notes/dist/notes.apk
```
