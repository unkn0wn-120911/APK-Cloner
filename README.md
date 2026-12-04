# APK Cloner

## Project website

The public project website is designed for GitHub Pages:
<https://unkn0wn-120911.github.io/APK-Cloner/>. It includes a responsive
product overview, installation instructions, compatibility and safety notes,
developer contact information, and a download card that discovers the newest
APK asset published in GitHub Releases. Release metadata is fetched from the
public GitHub API; the APK itself downloads directly from GitHub.
If there is no release at least as new as the current app version, the Pages
deployment builds and hosts the current main-branch debug APK directly at the
download button. This debug APK is signed with the runner's debug key and may
need the previous APK uninstalled before installation. It is not a persistent
update channel; tagged release APKs require the persistent signing secrets
described below.

The `Deploy APK Cloner website` workflow publishes the `site/` directory and
builds the downloadable APK when site files or Android app sources change on
`main`. To enable it, open **Repository Settings → Pages** and select
**GitHub Actions** as the build and deployment source.
After the first successful deployment, GitHub Pages serves the website at the
URL above. No Vercel project or API is required.

APK Cloner can copy an APK byte-for-byte or attempt an on-device rebuild with a
new app label, package ID, optional launcher icon, and a new signature. It also
provides a best-effort GitHub Actions workflow. Only process APKs that you own
or are authorized to modify. Do not use this project to bypass licensing,
access controls, anti-cheat, anti-tamper, or signature-verification protections.

The Android app supports System, Light, and Dark appearance and includes a
custom launcher icon. Its Material 3 interface uses a dark-first palette,
Compose navigation, a `StateFlow`-backed ViewModel, and Android's Storage
Access Framework for selecting and exporting APKs. History is session-only and
is not persisted across process restarts.

The repository includes a locally built debug APK at
[`artifacts/apk-cloner-debug.apk`](./artifacts/apk-cloner-debug.apk). It is
debug-signed and intended for testing, not as a production release.

## Operations

### Exact APK duplicate

In the Android app, select an APK and tap **Copy APK**.
The app copies the selected APK bytes without decoding or modifying its
contents. The copy keeps the original package name and signing certificate, so
Android treats it as the same app; it cannot be installed alongside the
original or update an app signed with a different certificate.

### Parallel APK clone

In the Android app, select a source APK, enter a different package ID and app
name, optionally choose an image for the launcher icon, then tap **Build
parallel clone**. The app writes a separate output in private temporary
storage, verifies its signature, and lets you export it. The selected source
APK is not modified.

The Android UI provides a Home dashboard, Exact Duplicate, Parallel Clone,
Build Progress, Result, History, and Settings screens. Build progress reflects
the actual on-device engine stages; this path does not upload the input or run
the GitHub Actions workflow. There is no cancel action while a build is
running. Save, share, and system-install actions are only available for an
available output file. Android may require the user to allow APK Cloner to
request package installs; APK Cloner opens the relevant system settings screen
and never silently installs an APK.

The app uses ARSCLib for Android resource/manifest editing and apksig for APK
signing and verification. A signing key is generated in Android Keystore on
first use and reused on that device. The output has a different signing
certificate from the source; clearing APK Cloner's app data removes the local
key, so later builds then use a different certificate. This signature cannot
update the original app.

The app checks the latest public GitHub Release directly. It downloads only an
APK hosted in this repository's GitHub Releases and verifies its SHA-256,
package ID, version code, and signing certificate against the installed app
before offering Android's normal install confirmation. Update checks and APK
downloads require internet access; the app does not upload selected APKs.

On-device processing currently accepts standalone `.apk` files up to 150 MB
and limits their expanded ZIP contents to 512 MB / 20,000 entries. Split APKs,
`.apks` bundles, `.aab` files, malformed APKs, and some resource layouts are
unsupported. A custom icon requires an Android resource table. The image is
fitted into a square and written in common launcher-icon densities.

Changing the application ID does not rewrite DEX bytecode or arbitrary embedded
strings. Manifest-relative component class names are made fully qualified
against the original package, and package-prefixed provider authorities and
declared permission names are updated. Hard-coded IDs, SDK configuration, deep
links, native code, obfuscation, server allowlists, and signature-dependent
checks may still need app-specific changes or prevent the app from working.
There is no guarantee that a given APK can be rebuilt or will work after
rebuilding.

The **Build Parallel Clone** workflow remains an alternative for one checked-in
standalone APK. It decodes with Apktool, changes the manifest package and
launcher label, replaces applicable textual package references in decoded
files, rebuilds, aligns, signs, and verifies the result. It never writes over
the source APK and does not currently support a replacement launcher icon.

## GitHub Actions workflows

### Build APK Cloner App

Workflow: **Actions → Build APK Cloner App → Run workflow**. It also runs on
pushes to `main` that change the app, Gradle configuration, or this workflow.
It validates Gradle configuration, runs available unit tests, builds the debug
APK with JDK 17 / Android SDK 35 / Gradle 8.9, and uploads
`apk-cloner-debug`.

The app's **Appearance** controls let you follow the system setting or choose
Light or Dark mode. The APK Cloner launcher icon is included in the build.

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
Gradle configuration, compiles Kotlin, runs unit tests, checks Python syntax,
and parses the GitHub Actions YAML files. Unit tests cover the on-device
manifest/package rewriting and icon resource creation.

### Publish APK Cloner APK

The **Publish APK Cloner APK** workflow runs when a `vMAJOR.MINOR.PATCH` tag is
pushed. It builds a versioned debug APK, signs it with the persistent key,
verifies the APK signature, and publishes `app-debug.apk` as the latest GitHub
Release. For example:

```sh
git tag v1.2.0
git push origin v1.2.0
```

Before tagging, configure all four Actions secrets documented under
**Build Parallel Clone → Signing**. The workflow fails rather than publishing
an APK signed with a temporary key. Reusing the same key is required for
Android to install future updates over an existing installation. The debug
APK previously published in `v1.0.0` has a different certificate, so it
cannot be updated in place by this signing setup; uninstall it before
installing the first APK signed with the configured persistent key.

The update checker uses GitHub's public latest-release API and expects an
`app-debug.apk` asset with GitHub's SHA-256 asset digest. It does not need a
Vercel deployment or GitHub credentials.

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
