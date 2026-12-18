# Bucket — Android root battery control

## Goal and users

Bucket is a sideloaded Android utility for people running rooted AOSP-based ROMs, including Evolution X, AxionOS and DerpFest. It restricts selected apps' background battery usage and restores them later without digging through system settings.

Working means: a user can grant root once, see each installed app's real standby bucket and background AppOps state, restrict or restore one app, and run a bulk restriction preset that protects dialer, SMS, alarm and messaging apps. Every change is read back from Android to verify it took effect.

## Scope

In scope for Phase 1:
- Native Android app in Kotlin with Jetpack Compose, package `dev.mlai.bucket`, Android 10+.
- Root backend using `su -c`, with clear states for no root, denied root, timeout and command failure.
- ROM detection for Evolution X, AxionOS, DerpFest and other AOSP-based ROMs from system properties.
- Per-app list of user-installed apps (plus apps already marked Restricted) with label, icon, package, bucket and AppOps state.
- Restrict action: standby bucket `restricted` (45) plus `RUN_ANY_IN_BACKGROUND` and `RUN_IN_BACKGROUND` set to `ignore`.
- Restore action: standby bucket `active` (10) plus both AppOps set to `allow`.
- Read-back verification after every write; partial results are reported as partial, never as success.
- Bulk "Restrict user apps" preset with confirmation, protected-app detection and per-app results.
- Search, status filters, pull-to-refresh-style refresh control, empty/loading/error/success states.
- Dark utility design with bundled Barlow and IBM Plex Mono fonts.

Out of scope for Phase 1:
- Non-root operation through Shizuku or ADB.
- Automatic reapply on boot or package updates.
- Cloud sync, accounts, analytics or network permissions.
- Reading or editing OEM-specific settings databases.
- Play Store distribution (root tools are sideloaded).

## Architecture

- **UI:** Kotlin + Jetpack Compose + Material 3, single activity, one screen with dialogs. Compose gives fast state-driven rendering for long app lists and dialogs.
- **State:** `BucketViewModel` exposes one `UiState`; it performs blocking shell calls on `Dispatchers.IO`.
- **Root transport:** `RootShell` runs `su -c <script>` with drained stdout/stderr, a timeout and stdin closed. Each command batch uses one root invocation.
- **Android controls:** `BatteryController` builds scripts from validated package names, reads state back and returns parsed results. Standby buckets use `am set-standby-bucket` / `am get-standby-bucket`; background AppOps use `cmd appops set` / `cmd appops get`.
- **ROM detection:** `RomDetector` classifies `getprop` output and labels the compatibility profile. All three target ROMs use the same AOSP control path; the detected profile is shown so failures are diagnosable.
- **App inventory:** `InstalledAppsRepository` queries `PackageManager` for user-installed apps and apps currently in the Restricted bucket, and builds safeguard signals from dialer, SMS, alarm and messaging intent handlers plus common messaging package identifiers.
- **Safeguards:** `SafeguardPolicy` is pure Kotlin and unit-tested. Protected apps are skipped by the bulk preset and can still be changed individually with clear status.
- **Storage:** `RuleStore` persists saved rules, known app versions, pending items, auto-reapply/pause switches and the last reapply summary in Preferences DataStore. Live battery state is still read from Android on each refresh. No secrets or network access.
- **Reapply:** `RuleEvaluator` is pure Kotlin and unit-tested for rule drift, new/updated app detection and pending merging. `ReapplyCoordinator` applies pending items and verifies them through `BatteryController`. An opt-in `ReapplyService` (special-use foreground service) reapplies after boot via `BootReceiver` and on app changes via `PackageChangeReceiver`; pausing skips automatic runs.
- **Build:** Gradle 8.10.2, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compile/target SDK 35, min SDK 29.

## Risks and assumptions

- Root implementations differ (Magisk, KernelSU, APatch); `su -c` is the common interface. If a manager rejects it, the app reports the returned stderr.
- ROMs can restrict shell commands. Verification catches silent failures; the UI reports them per app.
- **Compatibility diagnostics:** a diagnostics screen runs probe commands against a throwaway package name, shows ROM/Android/root-manager info and pass/fail per command, and builds a copyable report where identifying properties are redacted. The same probe set documents known ROM differences below.
- `RUN_IN_BACKGROUND` is a legacy AppOp on newer Android. Restrict succeeds when the standby bucket and `RUN_ANY_IN_BACKGROUND` are verified; the legacy op is best-effort and reported separately if unavailable.
- Bulk restriction skips protected apps by design. Users can still restrict a protected app individually.
- No physical Android device or emulator is available in this workspace, so live root behavior is verified through parser/command tests and an APK build, not on-device. The README gives the one-line install command.

## Phase 1: Root-powered per-app control

Goal: an installable APK that detects the device, lists real app states, restricts or restores apps and runs a safeguarded bulk preset with verification.

- [x] Android project scaffold, manifest, adaptive icon and bundled fonts.
- [x] Root shell runner, ROM detector, package-name validation and output parsers with unit tests.
- [x] Battery controller for per-app inspect, restrict and restore with read-back verification.
- [x] Protected-app policy and bulk restriction preset, including policy unit tests.
- [x] Dark utility Compose screen with device card, stats, bulk panel, search, filters and app rows.
- [x] Loading, no-root, denied-root, timeout, empty, filtered-empty, partial-failure and success states.
- [x] Debug APK built successfully; unit tests and lint pass.
- [x] README with install command, safety notes and device troubleshooting.

Acceptance: the user can install `app/build/outputs/apk/debug/app-debug.apk`, grant root, see their ROM and installed apps, restrict or restore any app, run the protected bulk preset, and see the verified result for each change.

## Phase 2: Reapply rules

Goal: rules survive reboots and app updates.

- [x] Persist user-selected restriction rules with DataStore.
- [x] Add an opt-in foreground service or root boot hook that reapplies rules after boot.
- [x] Detect newly installed or updated apps and offer to apply saved rules.
- [x] Add a pending-reapply status and pause switch.

Acceptance: an app marked "keep restricted" returns to Restricted after a reboot, and a new app matching a saved rule is surfaced for one-tap application.

## Phase 3: Profiles and richer presets

Goal: let users switch between restriction sets for different situations.

- [x] Save named profiles (for example "Travel", "Work", "Gaming").
- [x] Add bulk Restore for apps restricted by Bucket.
- [x] Add per-profile protected-app overrides.
- [x] Add an undo window for bulk changes based on captured prior states.

Acceptance: a user can apply, switch and undo a profile without changing apps outside that profile.

## Phase 4: Compatibility diagnostics

Goal: make ROM-specific failures easy to report.

- [x] Add a diagnostic runner showing ROM, Android version, root manager and command availability.
- [x] Add a copyable compatibility report with secrets and personal data excluded.
- [x] Document known command differences for Evolution X, AxionOS and DerpFest.

Acceptance: a user on a ROM where a command fails can copy a report that names the failing command and the device profile.

## Phase 5: Guard watchdog

Goal: continuous enforcement so restricted apps stay restricted, with speed/battery profiles.

- [x] `GuardEvaluator` (pure): guarded set = RESTRICT rules minus active-profile overrides; drift = guarded app no longer fully restricted; foreground package parsed from `dumpsys activity activities` (topResumedActivity with ResumedActivity fallback).
- [x] `GuardCoordinator`: one cycle reads guarded apps' state via `BatteryController.inspect`, forces drifted apps back with a batched change, verifies by read-back, skips the app currently on screen, and records the last run summary.
- [x] `GuardService`: special-use foreground service looping cycles at the profile interval (Optimized 90 s default, Aggressive 30 s, Balanced 300 s); quiet notification, stops itself when Guard is switched off or paused.
- [x] Persistence in `RuleStore`: guard enabled, guard profile, last run time and summary; `BootReceiver` restarts Guard after reboot when enabled.
- [x] UI: GUARD WATCHDOG panel with on/off toggle, guarded-app count, profile picker with interval labels and last-run summary.
- [x] Unit tests for guarded-set math, drift detection, dumpsys parsing, profile defaults and summaries.

Acceptance: with Guard on, an app promoted out of the restricted bucket returns to restricted within the profile interval, verified by read-back, and the app on screen is never re-restricted mid-use.

## Phase 6: App cache cleaner

Goal: reclaim app cache space with root, without touching app data.

- [x] `CacheCommands` (pure): one-shot root script summing `/data/user/<u>/<pkg>/cache`, `code_cache`, `/data/user_de/<u>/<pkg>/cache` and `/storage/emulated/0/Android/data/<pkg>/cache` per app; clear script tries `pm clear --cache-only` (Android 12+) and falls back to removing cache directory contents as root on older releases.
- [x] `CacheCleaner`: runs the scripts through `RootShell` with root-denied and failure handling.
- [x] UI: CACHE CLEANER panel — scan app caches, total size, per-app cache size list with individual Clear buttons, Clear all, and freed-space notice after clearing.
- [x] Unit tests for script generation, size/cleared parsing and byte formatting; scripts exercised on the rooted Android 10 emulator (size read, cache cleared via fallback, app data kept).

Acceptance: scan lists each app's cache size; clearing removes cached files while app data (shared_prefs, databases) stays intact.
