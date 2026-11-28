# Ton for Android

Native Android (Kotlin) shell around the Ton web app. The whole UI lives in
`app/src/main/assets/ton.html`; edit that file to change the app.

## Open and run
1. Android Studio (Ladybug or newer) -> **Open** -> select this folder.
2. Let Gradle sync (it downloads Gradle 8.9 and dependencies on first run, internet needed).
3. Pick a device or emulator (Android 8.0 / API 26+) and press **Run**.
4. Build an APK: **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**.

If Studio offers to upgrade the Android Gradle Plugin, accepting is fine.

## What the shell adds
- Serves the page from `https://appassets.androidplatform.net` (secure context, so IndexedDB, caching and WebGPU work).
- Native speech-to-text for the **Speak** button (WebView has no Web Speech API).
- Image picker for the attach button.
- Back button closes dialogs / returns to chat before exiting.
- Links in answers open in your browser.

## Known limits
- "Export chats" and "Save" in the image viewer use browser downloads, which a WebView does not perform.
- Add your Gemini key in Settings, or use the free / local models.
