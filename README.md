# ZetCleaner 2.0 Final — candidate
Android 8+, Shizuku, Java. versionCode 1400, applicationId unchanged.
AMOLED, compact rows, optional technical details, searchable whitelist with icons and protected-only filter, whitelist count, custom icons. System and updated system apps cannot be stopped through the main screen. Tile retains user-app-only cleanup and rechecks whitelist. Force-stop is not cache deletion and may interrupt messages, alarms and background work. Shizuku must be running. No permanent cleaner notification.

## Build
Extract into repository root, including .github. GitHub Actions / Build APK / artifact Force-Cleaner-2.0 (legacy workflow name). Debug signing may differ from previous builds. If so, uninstalling old version removes local whitelist/settings. No SDK or Gradle available locally; compilation and device tests pending.

## Test checklist
- Open with Shizuku disabled, then grant permission and refresh.
- Protect an app, save, reopen whitelist and search/filter.
- Verify protected app survives main and tile cleanup; verify system apps cannot be stopped.
- Verify details toggle, empty search, tile feedback and no persistent cleaner notification.
- Verify APK version 2.0 and update signature compatibility.
