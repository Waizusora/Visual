# Changelog

All notable changes to Visual are documented in this file.

This project is currently under active development. Entries are recorded after the corresponding CI checks pass.

## [Unreleased]

### Added
- Added a pure Kotlin storage-scan path policy that excludes hidden paths, symbolic links, path traversal, absolute paths, and the `Android/data` and `Android/obb` subtrees while allowing `Android/media`.
- Added a filesystem tree walker that prunes hidden and protected subtrees, does not follow symbolic links, emits regular files, and records skipped and inaccessible entries.
- Added JVM unit tests for the storage-scan path policy and filesystem tree walker, and included them in the Android CI job.
- Added an All Files Access runtime manager that checks the actual platform grant and creates app-specific and general Settings intents.
- Added an onboarding screen that opens the All Files Access Settings page, uses a general Settings fallback when needed, and refreshes permission state when the activity resumes.
- Added StorageManager-based discovery of mounted readable internal and removable storage volumes, with fresh availability checks before scanning.
- Added primary-volume and UUID-based volume identities, plus an explicitly session-scoped fallback for UUID-less non-primary volumes.
- Added storage-volume eligibility and identity policy tests for mounted/read-only states, unavailable roots, and stale volume snapshots.
- Added Room 3.0.3 persistence for storage volumes and per-volume scan state, using KSP2 2.3.15 and the AndroidX AndroidSQLiteDriver 2.7.1.
- Added transactional discovery-snapshot updates that preserve first-seen and last-successful-scan timestamps and do not mark volumes unavailable after permission or discovery failures.
- Added a process-serialized scan coordinator connecting volume discovery, Room persistence, and filesystem traversal, with generation-token protection against stale scan completion.
- Added explicit scan outcomes for completed, incomplete, unavailable, cancelled, and failed scans; permission revocation is distinguished from physical volume removal.
- Added safe early termination support to the filesystem walker and tests for scan-completion policy and volume timestamp retention.
- Added the exported Room database schema version 1 and CI verification that the generated schema matches the committed schema.
- Added testing documentation describing the current test coverage and planned module-level regression coverage.

### Changed
- Set the minimum supported Android version to Android 11 (API 30), making All Files Access the sole shared-storage permission model.

### Verified
- CI run #29 passed: Kotlin unit tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #36 passed: storage policy and tree-walker Kotlin tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #45 passed: Android 11 minimum SDK configuration, Kotlin unit tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #51 passed: All Files Access runtime integration, Kotlin unit tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #61 passed: Storage volume discovery, Kotlin unit tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #96 passed: Room 3 persistence, KSP schema generation, Kotlin unit tests, schema drift verification, Android Debug build, Rust tests, Rust formatting, and Clippy.
