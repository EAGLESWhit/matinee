# Matinee — Native Android TV / Fire TV Streaming App

**Matinee** (`com.matinee.tv`) is a native Android TV / Fire TV application built in Kotlin with Jetpack Compose for TV (`androidx.tv`) and embedded LibVLC (`VLCVideoLayout`), designed for 100% D-pad remote navigation on Amazon Fire TV Sticks (Fire OS 6 / API 25 and Fire OS 8 / API 30).

---

## 1. Configuration (In-App Settings or `local.properties`)

API keys (**TMDB**, **Trakt**, and **MDBList**) can be entered directly in-app under **Settings → API Keys** (stored encrypted at rest via DataStore + Tink AES256-GCM), **or** pre-configured at build time in `local.properties` at the repository root as defaults (never commit `local.properties` to version control):

```properties
# Required: The Movie Database (TMDB) v3 API key or v4 Read Access Token
TMDB_API_KEY=your_tmdb_api_key_or_read_access_token

# Optional: Trakt.tv OAuth application credentials (for TV Device Code Flow sync & scrobbling)
TRAKT_CLIENT_ID=your_trakt_client_id
TRAKT_CLIENT_SECRET=your_trakt_client_secret

# Optional: MDBList API key (for Rotten Tomatoes Critic/Audience & Letterboxd community scores)
MDBLIST_API_KEY=your_mdblist_api_key

# Optional: Public Letterboxd profile URL for "Matt's Score" & "Matt's Most Recently Reviewed"
LETTERBOXD_PROFILE_URL=https://boxd.it/16UQT

# Optional: GitHub Releases manifest URL for 1-click in-app updates
UPDATE_MANIFEST_URL=https://github.com/EAGLESWhit/matinee/releases/latest/download/version.json
```

> **Note:** Easynews credentials and Trakt OAuth tokens are never configured in `local.properties`—they are entered once on the TV, encrypted at rest with Jetpack DataStore + Google Tink (`AES256_GCM`), and read in memory only when communicating over HTTPS.

---

## 2. Building & Testing on an Android TV Emulator (API 30 ARM64) in Android Studio on macOS

`app/build.gradle.kts` configures `ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }`, making the APK lean and natively compatible with both Fire TV Sticks and Apple Silicon (`arm64`) Android TV emulators.

### Create the Emulator in Android Studio
1. Open the project in **Android Studio** on macOS.
2. Open **Tools → Device Manager** and click **Create Virtual Device** (`+`).
3. Choose the **TV** category, select **Android TV (1080p)**, and click **Next**.
4. Select the **Android 11.0 (R) — API Level 30** system image with ABI **`arm64-v8a`** (click the download icon if not yet installed) and click **Next → Finish**.

### Build & Run
- **From Android Studio:** Select the `app` configuration and your **Android TV (API 30)** emulator, then click **Run (`▶`)**.
- **From the terminal:**
  ```bash
  # Build debug APK and run unit tests
  ./gradlew testDebugUnitTest assembleDebug --no-daemon

  # Install onto the running emulator (or Fire TV Stick over ADB)
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  ```

### D-Pad Remote Navigation in the Emulator
- Use your Mac keyboard **Arrow Keys** (`↑` `↓` `←` `→`) for D-pad navigation.
- Press **Enter / Return** for D-pad Center (`OK` / `Select`).
- Press **Escape** for the Remote **Back** button.
- Use the emulator's side-panel **Extended Controls (`...`) → Remote** for Play/Pause media key testing.

---

## 3. Publishing a New Release via GitHub CLI (`gh release create`)

Matinee includes a 1-click in-app auto-updater (`AppUpdater`) that polls `UPDATE_MANIFEST_URL` (e.g., `https://github.com/EAGLESWhit/matinee/releases/latest/download/version.json`) and downloads `matinee.apk` directly from the release assets.

### One-Time Release Signing Setup (Required for In-App Updates)
Android and Fire TV require every update to be signed with the **same release keystore** as the installed APK.
1. Generate a persistent release keystore once (keep `matinee-release.jks` backed up safely; it is ignored by `.gitignore`):
   ```bash
   keytool -genkeypair -v -keystore matinee-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias matinee
   ```
2. Copy `keystore.properties.example` to `keystore.properties` and fill in your keystore passwords (ignored by `.gitignore`). `app/build.gradle.kts` will automatically sign `matinee.apk` whenever `keystore.properties` (or `KEYSTORE_PATH` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` env vars) is present.

### Step-by-Step Release Workflow
1. **Bump the version** in `app/build.gradle.kts`:
   ```kotlin
   versionCode = 2        // Increment integer (must be > previous versionCode)
   versionName = "1.1.0"  // Update human-readable version string
   ```
2. **Build the signed release APK** (outputs `app/build/outputs/apk/release/matinee.apk`):
   ```bash
   ./gradlew assembleRelease --no-daemon
   ```
3. **Update `version.json`** at the repository root with the matching `versionCode`, `versionName`, `apkUrl`, and `releaseNotes`:
   ```json
   {
     "versionCode": 2,
     "versionName": "1.1.0",
     "apkUrl": "https://github.com/EAGLESWhit/matinee/releases/latest/download/matinee.apk",
     "releaseNotes": "Faster Easynews search and improved subtitle support."
   }
   ```
4. **Publish the release with GitHub CLI**:
   ```bash
   gh release create v1.1.0 \
     app/build/outputs/apk/release/matinee.apk \
     version.json \
     --title "Matinee v1.1.0" \
     --notes "Faster Easynews search and improved subtitle support."
   ```

Once published, Fire TV Sticks running an older `versionCode` will display the **"Update Available (v1.1.0)"** prompt on launch or when pressing **Check for Updates** in Settings.
