# APK Cloner

An Android starter app with two workflows:

- **Exact Duplicate (on-device):** copies a selected APK byte-for-byte.
- **Parallel Clone (GitHub Actions):** best-effort rebuild with a new package ID, app label and signing certificate.

## Build the cloner app

1. Upload this project to a GitHub repository.
2. Open **Actions → Build APK Cloner App**.
3. Run the workflow.
4. Download the `apk-cloner-debug` artifact and install it on Android.

## Exact duplicate

1. Open APK Cloner and select an APK.
2. Tap **Exact Duplicate — Export APK**.
3. Choose a destination.

The output is byte-identical to the source. It has the same package ID and signature, so Android treats it as the same app. It cannot be installed alongside the original.

## Parallel clone

1. Add the APK you own or are authorized to modify to the repository at `input/original.apk`.
2. Commit and push it. **This uploads the APK to your GitHub repository.**
3. Open **Actions → Build Parallel Clone → Run workflow**.
4. Enter a new launcher name (e.g. `Claude 1`) and unique package ID (e.g. `com.example.claude1`).
5. Download the `parallel-clone-apk` artifact.

The workflow uses Apktool, rewrites the manifest package and decoded textual package references, updates the launcher label, rebuilds, aligns and signs the APK.

### Important limitations

- Split APKs / `.apks` bundles are not supported; provide one standalone `.apk`.
- The package replacement is best-effort, not universal. Provider authorities, SDK configuration, deep links, permissions, native code, obfuscation, hard-coded package IDs, and server allowlists may need app-specific changes.
- Apps that verify their original signature, use Play Integrity, certificate-bound API keys, or anti-tamper checks may fail after re-signing.
- The workflow creates a temporary signing key and deletes it after the build. The output will not be update-compatible with a future build signed by a different key. Use a securely stored persistent keystore if you control the app and need repeat updates.
- Never use this to bypass licensing, access controls, anti-cheat, or security protections. Only modify APKs you own or have permission to modify.

## Structure

```text
APK-Cloner/
├── .github/workflows/build-app.yml
├── .github/workflows/parallel-clone.yml
├── app/src/main/AndroidManifest.xml
├── app/src/main/java/com/unknown/apkcloner/MainActivity.kt
├── app/build.gradle.kts
├── scripts/parallel_clone.py
├── input/.gitkeep
├── build.gradle.kts
├── gradle.properties
└── settings.gradle.kts
```
