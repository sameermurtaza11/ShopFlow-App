# Bizora — Release Signing Guide

## Current Signing Configuration Status
`app/build.gradle.kts` preserves the existing `signingConfigs.release` configuration referencing:
- Keystore path: `/app/applet/my-upload-key.jks` (via `KEYSTORE_PATH`)
- Store password: `STORE_PASSWORD` environment secret
- Key password: `KEY_PASSWORD` environment secret

> **Blocker Notice:** During automated cloud builds in this container, `my-upload-key.jks` is **not present** on disk. All Kotlin, KSP, Compose, and resource tasks compile cleanly, but final APK/AAB signing (`:app:packageRelease` / `:app:signReleaseBundle`) requires your private upload keystore file.

## How to Sign a Commercial Release Build Locally
1. **Generate (once only) or retrieve your real upload keystore** and back it up in at least two secure offline locations (never commit it to Git):
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks \
     -alias bizora-upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. **Provide credentials via environment variables** (do not hardcode passwords or commit `local.properties`):
   ```bash
   export KEYSTORE_PATH=/secure/path/to/my-upload-key.jks
   export STORE_PASSWORD='your-store-password'
   export KEY_PASSWORD='your-key-password'
   ```
3. **Build signed Release APK and Play Store AAB:**
   ```bash
   ./gradlew :app:assembleRelease :app:bundleRelease
   ```
4. **Verify signature and artifacts:**
   ```bash
   apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
   ```
   - Direct install APK: `app/build/outputs/apk/release/app-release.apk`
   - Google Play Console AAB: `app/build/outputs/bundle/release/app-release.aab`

## Keystore Preservation
If you lose your upload keystore and are not enrolled in Google Play App Signing, you cannot publish updates to the same `com.bizora.retail` listing. Always back up the `.jks` file, alias, and passwords securely.
