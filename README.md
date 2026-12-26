# ZetCleaner 1.0 — candidate
Android 8+, Java, Shizuku 13.1.5. Application ID unchanged. 
- Automatic visible-window and recent-task protection (both on by default); per-app Auto / Always / Never, previous whitelist retained. Critical system apps, launcher and keyboard remain protected.
- Main screen and quick-settings tile share rules; guarded service rechecks tasks immediately before force-stop. Unavailable task data blocks automatic stops. Older Android may conservatively protect additional activity-stack entries; raw recents can include hidden tasks. Task changes between check and stop are not atomic.
- RAM uses RSS from process diagnostics, not unique PSS; shared memory can be counted more than once. Installed package size uses base/split APK sizes; optional Android usage-access permission enables full storage detail per app.
- Dedicated searchable permanent whitelist with immediate saving, protected-only filter, available without Shizuku. Turning off permanent protection restores Auto. Existing preferences retained.
- Unified muted dark UI, memory bar, remembered sorting, sort/search, all-installed view, individual protection, manual cleanup and before/after available RAM delta (not attributed uniquely to cleaner). No cleanup history and no automatic background cleaning.
- Force-stop can interrupt notifications and background work. Build: GitHub Actions / Build APK / ZetCleaner-1.0 artifact. Debug signing may differ from existing APK. Unit tests cover task parser and fail-closed rules. Device tests are required, particularly on OxygenOS.
