# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**Pixel IMS** is an Android application that enables VoLTE (Voice over LTE) functionality on Google Tensor-powered Pixel devices without requiring root access. The app leverages Android's internal `telephony.ICarrierConfigLoader.overrideConfig()` API through Shizuku to override carrier configurations and enable IMS features.

**Primary carriers supported:**
- LG U+ (Republic of Korea) - 1st tier support
- Various international carriers - 2nd tier (community-reported)

**Target devices:** Google Pixel 6/6a/6 Pro, 7/7a/7 Pro, 8/8 Pro, Pixel Fold (Tensor chipset)

## Build & Development Commands

### Prerequisites
This project requires a **patched android.jar** to compile successfully:
1. Download the [patched android.jar](https://github.com/Reginer/aosp-android-jar/raw/main/android-36/android.jar)
2. Place it under `$ANDROID_SDK/platforms/android-36/` (the project uses `compileSdk 36`)
3. This enables access to hidden Android APIs at compile-time

### Build Commands
```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Install debug build to connected device
./gradlew installDebug

# Lint, unit tests and debug build (what every change should pass)
./gradlew ktlintCheck testDebugUnitTest assembleDebug
```

The wrapper uses Gradle 9.9.3 (distribution SHA-256 pinned in `gradle-wrapper.properties`) with AGP 9.5.3. AGP 9 compiles Kotlin itself (built-in Kotlin): the app module applies no `org.jetbrains.kotlin.android` plugin and has no `kotlinOptions`. `jvmTarget` follows `compileOptions` (Java 11). The KGP version comes from `org.jetbrains.kotlin.plugin.compose` in the root `build.gradle`. Build scripts use `prop = value` assignments, because Gradle 10 drops the `prop value` form. Any JDK 17+ runs the build, including the Java 25 that Android Studio bundles. `gradle.properties` sets `android.r8.strictFullModeForKeepRules=false`. AGP 9's strict keep rules drop constructors that library rules expect to keep: WorkManager's Room database lost its constructor, and the app crashed at launch.

The release build runs R8 (`minifyEnabled`, `shrinkResources`) with `-dontobfuscate`: hidden APIs, the instrumentations and WorkManager workers are found by name. A class reached only by name (reflection, `Class.forName`, `startInstrumentation`) needs a keep rule in `app/proguard-rules.pro`, and R8 changes are checked on a device, since unit tests do not catch them.
Every release goes out through the release gate (see CI/CD). It runs forced bytecode verification on the signed APK on an emulator before publishing. The phone check in section 0 of `docs/plans/2026-12-04-2.2.0-device-checklist.md` still applies. 2.3.0 shipped a `VerifyError` at launch: `fuel-json` bundled `org.json:json`, R8 optimized against that copy, and Android loads its own `org.json`. Never let a dependency bundle a copy of a platform package.

### Testing
JVM unit tests live in `app/src/test/` (30 suites, 237 tests) and cover the pure logic: IMS extras, IMS stack detection, the IMS registration check, the satellite-SIM filter, the interface cache, the carrier-config echo guard, the IMS restart coalescer, Expert-mode input parsing, SIM binding, settings file import/export (files from 1.3.x on), write verification, the auto-apply failure notice and the IMS reset rate limit (interval gate, saved reset time, joining a queued reset), the per-screen carrier config snapshot, the color mode choice, release tag parsing, the once-per-process hidden API grant, the crash report (which exits it shows, redaction of numbers and e-mail), clearing another card's overrides left on a slot, what the Quick Settings tiles show, whether the phone is in a call and when to look again, the Backup calling status, what persistent VoLTE offers per IMS stack, the VoLTE status (config, IMS and voice over LTE apart), when a ready Shizuku restarts auto-apply and the golden set of keys applyAllSettings writes. Run them with `./gradlew testDebugUnitTest`.

Telephony behaviour is still checked by hand on a device:
- Installing the APK on a Tensor Pixel device
- Verifying Shizuku permission grant
- Toggling VoLTE settings
- Checking IMS registration status

## Architecture

### Core Components

**1. Moder Classes (`Moder.kt`)**
- `Moder`: Base class providing access to hidden Android telephony services via Shizuku
  - `carrierConfigLoader`: ICarrierConfigLoader interface for carrier config overrides
  - `telephony`: ITelephony interface for telephony operations
  - `phoneSubInfo`: IPhoneSubInfo for subscription info
  - `sub`: ISub for subscription management

- `CarrierModer`: Device-level operations
  - Get active subscriptions
  - Check device IMS support

- `SubscriptionModer`: Per-SIM operations
  - Override carrier configs (VoLTE, VoWiFi, VoNR, etc.)
  - Query current config values
  - Restart IMS registration

**2. Shizuku Integration (`Utils.kt`)**
- `checkShizukuPermission()`: Verifies Shizuku service is running and permission is granted
- Shizuku provides ADB-level privileges without root to call hidden system APIs

**3. UI Layer**
- Built with **Jetpack Compose** and Material 3
- `HomeActivity.kt`: Main entry point with bottom navigation
- Navigation structure:
  - `/home`: Overview page showing app status
  - `/config{subscriptionId}`: Per-SIM configuration page
  - `/config{subscriptionId}/dump`: Raw config dump viewer
  - `/config{subscriptionId}/edit`: Expert mode editor

**4. Hidden API Access**
- Uses `HiddenApiBypass` library to bypass Android's hidden API restrictions
- AIDL interfaces (`IPrivilegedService.aidl`) for Shizuku service binding

### Key Configuration Keys
The app primarily modifies these `CarrierConfigManager` keys:
- `KEY_CARRIER_VOLTE_AVAILABLE_BOOL`: Enable VoLTE
- `KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL`: Enable VoWiFi
- `KEY_CARRIER_VT_AVAILABLE_BOOL`: Enable Video Telephony
- `KEY_VONR_ENABLED_BOOL`: Enable VoNR (5G voice)
- `KEY_CARRIER_CROSS_SIM_IMS_AVAILABLE_BOOL`: Enable cross-SIM calling

## Important Development Notes

### Hidden API Bypass
`HiddenApiAccess.ensure()` (`HiddenApiAccess.kt`) adds the hidden API exemptions `"L"` (classes) and `"I"` (interfaces) once per process, in one `addHiddenApiExemptions("L", "I")` call (each call ends in its own `VMRuntime.setHiddenApiExemptions`). `PixelImsApplication.onCreate` calls it before any telephony call; the QS tiles call it too, which is then a no-op. Don't call `HiddenApiBypass.addHiddenApiExemptions` anywhere else: Android 17 warns that repeated grants may be ignored or refused.

### Quick Settings Tiles
`VoLTEConfigToggleQSTileService` and `IMSStatusQSTileService` (one class per SIM) extend `SimTileService` (`QsTiles.kt`); what a tile shows is decided by the pure `QsTileModel.kt`. Checked on a Pixel 11 (Android 17): SystemUI did not start non-active tiles when the shade opened and ignored `requestListeningState` from them, and the app's process is frozen once the shade closes. So the tiles are `ACTIVE_TILE`, the app asks for refreshes (`QsTiles.requestRefresh`: carrier config change, auto-apply, the Home IMS read, `AlarmManager` through `TileRefreshReceiver`), and a write or an IMS restart started by a tap is kept as a timestamp and judged when a tile is read, never waited on with a timer.

### Calls and Auto-apply
Nothing the app does by itself may disturb a call. `CallState.kt` reads the call state (`ITelecomService.isInCall`, `ITelephony.getCallStateForSubscription` as a fallback, then emergency callback mode, which counts as a call); an unreadable state does not block. `AutoApplyWorker` checks it before each SIM and before each IMS reset, and in a call queues the unique work `auto-apply-after-call`. The SIM screen writes at once and only puts the IMS reset off. Any new path that resets IMS without a direct tap goes through the `mayReset` check.

### Persistent VoLTE (VoIMS opt-in)
The opt-in survives a reboot, but AOSP ImsStack (Pixel 11) ignores it and decides by `carrier_volte_available_bool`, which lives in our in-memory override. So on the Pixel 11 there is no VoLTE after a reboot until Shizuku starts and auto-apply runs. `PersistentVoLte.kt` holds what each stack supports: `setPersistentVoLTE(true)` returns `BrokerResult.UNSUPPORTED` there (never `OK` for a skipped write), and nothing clears an existing opt-in without the user asking. The firmware refuses `overrideConfig(persistent=true)` from non-system apps; don't try it again. See `docs/research/persistent-volte/`.

### Backup Calling Flag
Since Android 15 the Pixel settings overwrite the per-SIM Backup calling flag with the state of "Automatic data switching" whenever a SIM page opens (two SIMs). `BackupCalling.kt` decides when to show the hint. The app never changes the data switching setting itself.

### Interface Caching
The `Moder` class implements `loadCachedInterface()` to cache Binder interfaces and avoid repeated service lookups, improving performance.

### Carrier Config Snapshot
Each `SubscriptionModer.get*Value` call fetches the whole carrier config over Binder. Code that reads many keys wraps them in `moder.withConfigSnapshot { ... }` (`ConfigSnapshot.kt`): one fetch for the block, held per thread. Write verification (`readConfig`) stays outside it and always reads fresh. Binder reads in the UI run on `Dispatchers.IO`.

### Subscription Handling
- The app dynamically generates navigation routes based on active SIM subscriptions
- Each SIM gets its own config page with unique subscription ID
- Uses `SubscriptionInfo.uniqueName` extension: `"${displayName} (SIM ${simSlotIndex + 1})"`

### IMS Registration Check
`VoLteStatus.kt` keeps three facts apart: VoLTE in the carrier config, IMS registration with its transport, and MMTEL voice over LTE (`ITelephony.isAvailable`). IMS registered over Wi-Fi does not mean VoLTE works.

VoLTE status is verified via:
1. `SubscriptionModer.isIMSRegistered`: Programmatic check using `ITelephony.isImsRegistered()`
2. User can also check via dialer codes: `*#*#4636#*#*` → Phone information → IMS Service Status

### Version Updates
The app checks the GitHub Releases API (`releases/latest`, so pre-releases and drafts are never offered) for updates:
```kotlin
getLatestAppVersion { latestVersion ->
    // Compare with BuildConfig.VERSION_NAME
}
```

## CI/CD

### GitHub Actions Workflows
The fork has one workflow, and nothing runs on push or PR. Lint, tests and builds run locally.
- **release-gate.yml** (manual, `workflow_dispatch`): the release gate. Releases are built and signed locally (the key never reaches CI) and uploaded as a **draft**: `gh release create X.Y.Z --draft …`. Then `gh workflow run release-gate.yml -R bkaganovich-stack/pixel-ims-x -f tag=X.Y.Z` downloads the draft's single APK and runs `scripts/release-apk-smoke.sh` on an API 36 emulator. The checks are the signature, the application ID, not debuggable, no bundled `org.json`/`org.apache.http`/`org.xmlpull` classes, forced bytecode verification and the `HomeActivity` launch. On PASS it publishes the draft, after checking that the APK's SHA-256 is unchanged. `-f publish=false` is a dry run. ShizuStore sees only published releases.
- The same script runs locally: `STATIC_ONLY=1` for the checks without an emulator, or in full on a throwaway AVD. It refuses to run against a phone.

### Linting
The project uses **ktlint 0.48.2**. Lint violations will fail CI checks on PRs affecting `app/src/**`.

## Distribution

This fork is **Pixel IMS X** (since 2.0.0), distributed as GitHub Releases and through ShizuStore. Since 2.3.3 the tag, the release title and the version are the same plain `X.Y.Z` and the asset is `PixelIMSX-X.Y.Z.apk`; 2.3.2 and older have tags `vX.Y.Z` and assets `PixelIMSX-<version>-v<code>.apk`, and stay as they are. `versionCode` goes up by one with every release and is not shown anywhere: Android needs it for updates. Patch (2.3.3 → 2.3.4) is for fixes and changes users do not notice, minor (2.4.0) for new features; a broken release is replaced by the next patch.
- `applicationId` is `io.github.bkaganovich_stack.pixelimsx`; the Kotlin namespace stays `dev.bluehouse.enablevolte` so upstream patches still apply.
- The old app (package `dev.bluehouse.enablevolte`: our 1.3.x and the original upstream app) can stay installed next to it. `migration/LegacyMigration.kt` copies its settings through `LegacyExportInstrumentation`, which runs inside the old app's process and only works when both are signed with the same key (1.3.10+). It then uninstalls the old app through Shizuku.

## Troubleshooting Development Issues

### Build Failures
- **Missing hidden API classes**: Ensure patched `android.jar` is installed at `$ANDROID_SDK/platforms/android-36/`
- **Shizuku not working**: Shizuku must be running via ADB or wireless debugging before launching the app

### Common Runtime Issues
- **Shizuku permission denied**: App will prompt for permission; grant "Allow all the time"
- **IMS not registering**: After toggling VoLTE, restart device 2-3 times with 5-minute intervals
- **Post-system update**: VoLTE configuration must be re-applied after Android system updates

## Code Style

Follow standard Kotlin conventions and ktlint rules. Use Jetpack Compose best practices for UI components.
