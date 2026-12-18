# Bucket — root battery control for AOSP-based ROMs

Bucket is a sideloaded Android app for rooted phones running **Evolution X**, **AxionOS**, **DerpFest** and other AOSP-based ROMs. It shows each installed app's real Android standby bucket and background AppOps state, lets you restrict or restore background battery usage per app, and offers a bulk "restrict user apps" preset that skips protected apps (dialer, SMS, alarm, launcher, messaging and authenticator apps).

Every change is read back from Android and only reported as verified when the system reports the new state.

## Requirements

- Android 10 (API 29) or newer.
- Root via Magisk, KernelSU, APatch or another manager that provides `su -c`.
- USB debugging only for the one-time `adb install` (the app itself needs no PC).

## Install

Build the debug APK (or use an existing `app/build/outputs/apk/debug/app-debug.apk`), then install it over USB:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

To build it yourself you need JDK 17 and the Android SDK (platform 35, build-tools):

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## First run

1. Open **Bucket** and grant the root prompt from your root manager.
2. The device card shows the detected ROM, build version, Android version and model.
3. Pull down or tap refresh after installing or updating apps to reload the list.
4. Tap an app row to restrict or restore it individually. Use the search field and status filters to find apps.
5. Open the bulk panel to restrict all non-protected user apps at once. Protected apps are listed and skipped; you can still change any app individually.
6. Tap the star on an app row to save a rule keeping its current state (kept restricted or kept active). The row shows `SAVED RULE · RESTRICT` or `RESTORE`.

## Profiles

The **PROFILES** panel saves the current restriction set under a name (Travel, Work, Gaming).

- **Save** captures which apps are restricted, which are active, and the protected apps you have overridden; each profile lists its counts.
- **Apply** switches Android to that set in one run: it restricts or restores every app the profile covers, using each app's verified result. Applying again later re-syncs drifted apps. A profile stays "Active" until another is applied.
- **Delete** removes the profile; saved rules and app states are untouched.
- **Per-profile overrides** — a profile remembers which protected apps were changed, so bulk actions and applying that profile may touch those apps, never other protected ones.
- **Undo** — after a bulk restrict, a 15-second banner offers Undo, which restores every changed app to the bucket and AppOps state captured before the run, verified the same way.

## ROM command differences

Evolution X, AxionOS and DerpFest all ship the AOSP `am`/`cmd` tools, so the commands in this app are the same on all three. Known differences seen in the wild:

- **Doze allowlist** — `cmd deviceidle whitelist +<pkg>` needs no extra permission on the three ROMs, but some vendor ROMs (not these three) ship a modified `deviceidle` service that rejects it. Bucket does not rely on it.
- **Legacy AppOps** — `RUN_IN_BACKGROUND` is deprecated since Android 12 and prints a warning or is a no-op on recent AOSP; Bucket treats it as best-effort and never reports failure from it alone.
- **`am set-standby-bucket` exit codes** — all three ROMs return exit code 0 on success and non-zero with a message on failure; Bucket verifies by reading back, so silent no-ops are still caught.
- **Root manager binaries** — Magisk, KernelSU and APatch all provide `su -c`; KernelSU on some kernels needs "enable superuser" for the shell. The diagnostics screen shows which manager answers.
- If a command fails only on your ROM, run **Compatibility diagnostics** from the app's main screen, mark the failing check and copy the report; it names the exact command and device profile without personal data.

## Reapply rules

The **REAPPLY RULES** panel shows whether saved rules are in sync or how many items are pending.

- **PENDING / Apply all / Apply** — a saved rule that no longer matches Android's state, a newly installed app, or an updated app is listed with its reason and suggested action. Tap an item to apply it or dismiss it; **Apply all** runs every pending item. Each change is read back and verified.
- **Auto-reapply on boot & updates** — opt-in switch (off by default). When on, a short special-use foreground service reapplies saved rules after reboot and after app updates via `BootReceiver` and `PackageChangeReceiver`. Without root or with root denied, the run fails silently and the status line shows the last result in the app.
- **Restrict newly installed apps** — optional saved rule for new non-protected user apps; they appear as pending so you can apply with one tap. Protected and system apps are skipped.
- **Pause automatic reapply** — pauses boot and app-change runs while keeping rules and pending items. Manual **Apply** still works.

The data stays in the app's private Preferences DataStore (`bucket_rules`); it is not backed up or sent anywhere.

## Guard watchdog

The **GUARD WATCHDOG** panel turns on continuous enforcement: a low-importance foreground service re-checks every app with a "Keep restricted" rule and forces back any app Android promoted out of the restricted bucket (background alarms, JobScheduler work, push-triggered wakeups).

- **Profile picker** — three check intervals: **Optimized** (every 90 s, default; best balance), **Aggressive** (every 30 s; catches background launches fastest, highest guard overhead) and **Balanced** (every 5 min; least overhead).
- **Foreground protection** — the app currently on screen is never re-restricted mid-use; the Guard picks it up on the next cycle after you leave it.
- **Overrides respected** — a guarded app that the active profile protects is not guarded at all.
- **Survives reboot** — with Guard enabled, it restarts after boot alongside the reapply service.
- **Last run** — the panel shows the most recent cycle result, e.g. `Guard: re-restricted 2 apps, verified.`

The Guard's own battery cost is one batched root read plus (when something drifted) one batched change per cycle — negligible at Optimized interval with a normal guarded list, but it is not zero: prefer Optimized or Balanced over Aggressive unless you need instant catch.


## What it changes

For a **Restrict** action Bucket runs, as root:

```sh
am set-standby-bucket --user 0 <package> restricted   # bucket 45
cmd appops set --user 0 <package> RUN_ANY_IN_BACKGROUND ignore
cmd appops set --user 0 <package> RUN_IN_BACKGROUND ignore
```

For **Restore** it sets the standby bucket back to `active` (10) and both AppOps to `allow`.

Bucket then reads the state back with `am get-standby-bucket` and `cmd appops get` and marks the change verified only if the standby bucket and `RUN_ANY_IN_BACKGROUND` match the target. Safety-relevant apps are skipped by the bulk preset using intent queries and known messaging package names. The legacy `RUN_IN_BACKGROUND` op is best-effort on newer Android versions and is reported separately if the ROM ignores it.

## Safety notes

- **Do not restrict alarm, dialer, SMS, messenger, VoIP or authenticator apps** unless you accept that calls, texts, alarms, notifications or sign-in prompts may not arrive. The bulk preset protects them, but individual actions are always allowed.
- Restricting an app stops background sync, background location, background downloads and push notifications for that app. Some apps will show Android's own "background activity restricted" notice.
- Bucket does not touch OEM settings databases (for example Samsung SmartManager or vendor game/performance modes); it only uses AOSP shell commands. On some ROMs a few system apps are exempt from standby buckets and will show as "Not fully verified" instead of success.
- Prefer restoring an app from Bucket (or Android Settings > Apps > Battery) rather than deleting Bucket while rules are active, so you can confirm each app returns to Active.
- The app has no INTERNET permission and sends nothing off the device. It requests `QUERY_ALL_PACKAGES` only so it can list every installed app on Android 11+, and `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE` for the opt-in reapply service.

## Compatibility

Evolution X, AxionOS and DerpFest all expose the AOSP `am` and `cmd appops` commands used here. The device card names the detected ROM so you can tell which profile is in effect.

## Troubleshooting

- **"Root access unavailable"** — install or enable Magisk, KernelSU or APatch. Some managers hide `su` from newly installed apps; open the manager, enable root for Bucket (or temporarily disable DenyList/root hiding for it) and retry.
- **"Root access denied"** — the root prompt was dismissed or timed out. Open your root manager, grant superuser access to Bucket, then tap Retry.
- **Timeout** — the ROM is slow or a root prompt is waiting. Unlock the phone, answer the prompt and retry; each command batch has a bounded timeout and is not left running in the background.
- **"Android state unavailable"** — the ROM blocks or renames `am`/`cmd appops` for root/shell. Update to a current build of your ROM and check that `su -c 'am get-standby-bucket --user 0 <package>'` works in a terminal app.
- **An app shows "Partial" or "Not fully verified"** — one control took effect and the other did not, or the ROM exempts that app (common for system and protected packages). Tap refresh to re-read the real state.
- **A restricted app still gets notifications** — the app may hold an exemption (battery optimization allowlist or a foreground service). Check Android Settings > Apps > Battery > Unrestricted, or remove it from the battery optimization list.
- **An app was updated or you rebooted and it is no longer restricted** — mark the app with the star to save a rule, then enable **Auto-reapply on boot & updates**. For continuous enforcement (not just boot/updates), enable **Guard** in the GUARD WATCHDOG panel. Check the status line and pending list in the REAPPLY RULES panel; if the phone's ROM blocks the foreground service at boot, open Bucket and tap **Apply all**. Some ROMs also block starting services from boot until the device is unlocked; unlock once after reboot.
- **App list is empty** — refresh; if it stays empty, root is still connecting or the ROM blocks package queries. Check the error banner at the top of the screen.

## Cache cleaner

The **CACHE CLEANER** panel reads each app's cache size through root (internal cache, `code_cache`, device-encrypted cache and external `Android/data/<pkg>/cache`) and shows the total plus a per-app list with a Clear button. **Clear all** empties every listed app's cache and reports how much space was freed.

Clearing touches cached files only — never app data, logins or settings. It tries `pm clear --cache-only` first (Android 12+) and falls back to deleting the cache-directory contents as root on older Android versions.
