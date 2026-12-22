# 11 — Android Build and Distribution

## 1. Gradle & SDK Configuration

| Setting | Value | File Reference |
|---|---|---|
| `applicationId` | `com.bizora.retail` | `app/build.gradle.kts:16` |
| `namespace` | `com.example` | `app/build.gradle.kts:12` |
| `versionCode` | `1` | `app/build.gradle.kts:19` |
| `versionName` | `1.0` | `app/build.gradle.kts:20` |
| `minSdk` | `24` (Android 7.0) | `app/build.gradle.kts:17` |
| `compileSdk` / `targetSdk` | `37` (minor `0`) | `app/build.gradle.kts:13,18` |
| Java compatibility | `JavaVersion.VERSION_11` | `app/build.gradle.kts:59-60` |
| AGP | `9.1.1` | `gradle/libs.versions.toml` |
| Kotlin | `2.4.21` | `gradle/libs.versions.toml` |
| KSP | `2.3.14` | `gradle/libs.versions.toml` |
| Compose BOM | `2026.06.01` | `gradle/libs.versions.toml` |
| Room | `2.7.0` | `gradle/libs.versions.toml` |
| DataStore Preferences | `1.1.7` | `gradle/libs.versions.toml` |
| Coroutines | `1.10.2` | `gradle/libs.versions.toml` |
| Build features | `compose = true`, `buildConfig = true` | `app/build.gradle.kts:62-65` |
| `dependenciesInfo` | `includeInApk = false`, `includeInBundle = true` | `app/build.gradle.kts:67-70` |

---

## 2. Active vs. Unused / Commented Dependencies (`app/build.gradle.kts`)

- **Active dependencies:** Compose BOM (`material3`, `ui`, `ui-graphics`, `ui-tooling-preview`, `material-icons-core`, `material-icons-extended`), `activity-compose`, `core-ktx`, `datastore-preferences`, `lifecycle-runtime-compose`, `lifecycle-runtime-ktx`, `lifecycle-viewmodel-compose`, **`navigation-compose` (UNUSED — custom backstack in `MainActivity.kt`!)**, `room-ktx`, `room-runtime`, `ksp room-compiler`, `kotlinx-coroutines-android`, `kotlinx-coroutines-core`.
- **Commented-out template dependencies (not compiled):** Firebase BOM, `firebase-ai`, `firebase-firestore`, `firebase-auth`, `firebase-appcheck-*`, `credentials`, `googleid`, CameraX (`camera-*`), `coil-compose`, `accompanist-permissions`, `play-services-location`, `retrofit`, `okhttp`, `logging-interceptor`, `moshi-kotlin`, `converter-moshi`.
- **Unused applied plugins:** `secrets` and `google-services` are applied (`app/build.gradle.kts:7-8`) with `missingGoogleServicesStrategy = WARN` and `googleServices.missing.passthrough=true` (`gradle.properties`).

---

## 3. Signing, Minification & Distribution Blockers

| Item | Current State | Release Impact |
|---|---|---|
| **Debug signing** | Uses `${rootDir}/debug.keystore` (`debugConfig`) | Builds cleanly; existing `.build-outputs/app-debug.apk` present. |
| **Release signing** | Expects `KEYSTORE_PATH` env var or `${rootDir}/my-upload-key.jks` + `STORE_PASSWORD`, `KEY_PASSWORD`, alias `"upload"` | **Blocker:** `my-upload-key.jks` is **absent** (`KEYSTORE_EXISTS=NO`) in this environment. No signed release `.aab`/`.apk` has been generated or verified. |
| **R8 / ProGuard minification** | `isMinifyEnabled = false` (`app/build.gradle.kts:46`) | **High:** Release build ships unobfuscated bytecode and unused code (`navigation-compose`, `material-icons-extended`). |
| **PNG crunching** | `isCrunchPngs = false` (`app/build.gradle.kts:45`) | Slightly larger APK/AAB resource size. |
| **ProGuard rules** | `app/proguard-rules.pro` has template comments only | Must add/verify Room/Compose/serialization keep rules before enabling `isMinifyEnabled = true`. |
| **Launcher icon** | Adaptive icon (`#102A25` background + `bizora_monogram_b_1797687110120.jpg` foreground + vector monochrome `B`) + legacy PNG mipmaps | Ready visually; verify foreground JPG framing on circular/squircle OEM masks on real devices. |
| **Legacy XML theme name** | `Theme.MyApplication` (`AndroidManifest.xml:15,21`, `res/values/themes.xml:4`) | Cosmetic internal naming cleanup recommended before commercial release. |

> **Security note:** Keystore passwords and secret values were not read or included in this documentation.
