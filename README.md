# APK Cloner

APK Cloner provides an on-device exact APK copy and a best-effort GitHub Actions
workflow for rebuilding an APK with a different app label and package ID. Only
process APKs that you own or are authorized to modify. Do not use this project
to bypass licensing, access controls, anti-cheat, anti-tamper, or signature
verification protections.

## Operations

### Exact APK duplicate

In the Android app, select an APK and tap **Exact Duplicate — Export APK**.
The app copies the selected APK bytes without decoding or modifying its
contents. The copy keeps the original package name and signing certificate, so
Android treats it as the same app; it cannot be installed alongside the
original or update an app signed with a different certificate.

### Parallel APK clone

The **Build Parallel Clone** workflow decodes one standalone APK with Apktool,
changes the manifest package and launcher label, replaces applicable textual
package references in decoded files, rebuilds, aligns, signs, and verifies the
result. It never writes over the source APK.

This is best-effort, not universal: split APKs / `.apks` bundles and `.aab`
files are unsupported. Provider authorities, permissions, SDK configuration,
deep links, native code, obfuscation, hard-coded package IDs, server allowlists,
or signature-dependent checks may require app-specific changes or prevent the
app from working. Cloning does not preserve the source signing certificate.

## GitHub Actions workflows

### Build APK Cloner App

Workflow: **Actions → Build APK Cloner App → Run workflow**. It also runs on
pushes to `main` that change the app, Gradle configuration, or this workflow.
It validates Gradle configuration, runs available unit tests, builds the debug
APK with JDK 17 / Android SDK 35 / Gradle 8.9, and uploads
`apk-cloner-debug`.

### Build Parallel Clone

1. Add your authorized, standalone APK to the repository. The default location
   is `input/original.apk`; because `input/*.apk` is gitignored, force-add it
   if using that location (for example, `git add -f input/original.apk`).
2. Open **Actions → Build Parallel Clone → Run workflow**.
3. Enter `app_name`, `new_package_id`, and `source_apk_path`. The APK path must
   be repository-relative and point to a checked-in `.apk` file.
4. Download the `parallel-clone-apk` artifact.

The workflow rejects missing files, paths outside the checked-out repository,
non-APK formats, and corrupt archives or archives without an Android manifest.
It requires the APK to be present in the repository checkout; workflow inputs
do not upload a file. Be aware that committing an APK makes it available to
users with repository access.

#### Signing

With no signing secrets configured, the workflow creates a random temporary key
for that run. Such output is test-only and cannot be update-signed by a later
run using a different temporary key.

For repeatable signing, configure all four repository or environment secrets:

- `KEYSTORE_BASE64` — base64-encoded keystore file.
- `KEYSTORE_PASSWORD` — keystore password.
- `KEY_ALIAS` — signing key alias.
- `KEY_PASSWORD` — signing key password.

For example, produce a single-line base64 value locally with
`base64 -w 0 release.jks` and add it as the `KEYSTORE_BASE64` secret. Do not
commit keystores or passwords. The workflow fails if only some of these
secrets are configured and does not print their values.

### Validate Project

Runs on pull requests, pushes to `main`, or manual dispatch. It validates
Gradle configuration, compiles Kotlin, runs the available unit-test task,
checks Python syntax, and parses the GitHub Actions YAML files. This project
currently has no dedicated unit-test source files.

## Local validation

With JDK 17 and Android SDK platform 35 installed, run:

```sh
gradle --no-daemon help
gradle --no-daemon compileDebugKotlin
gradle --no-daemon testDebugUnitTest
gradle --no-daemon assembleDebug
python3 -m py_compile scripts/parallel_clone.py
```

The generated debug APK is at
`app/build/outputs/apk/debug/app-debug.apk`.
