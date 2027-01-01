# Changelog

All notable changes to Visual are documented in this file.

This project is currently under active development. Entries are recorded after the corresponding CI checks pass.

## [Unreleased]

### Added
- Added a Rust JNI metadata bridge using jni 0.22.5. Kotlin duplicates the source FileDescriptor, transfers ownership of the detached duplicate to Rust, and receives dimensions plus EXIF fields as structured metadata.
- Added native extraction from owned file descriptors, best-effort EXIF parsing, JSON escaping tests, and persistence of extracted dimensions and EXIF fields into the source-aware Room metadata tables.
- Added Gradle cargo-ndk integration for ARM64, ARMv7, and x86_64; the pinned Android NDK 30.0.16248370 builds and packages the Rust shared library into the APK.
- CI run #115 passed: Android dependency audit, Kotlin unit tests, Room schema verification, Android Debug APK build with all configured native ABIs, Rust tests, formatting, and Clippy.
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

### Added

- Added source-aware Room metadata storage for EXIF, XMP, IPTC-IIM, ICC, RAW, and derived fields, preserving conflicting values with explicit provenance.
- Added per-image, per-source extraction status records and an atomic replacement path that retains other metadata sources.
- Added an explicit additive Room migration from schema version 2 to version 3 and mapper tests for unknown tags, empty values, and cross-source conflicts.
- CI run #107 passed: metadata persistence models, Room schema version 3 export verification, Kotlin unit tests, Android Debug build, Rust tests, formatting, and Clippy.

### Changed
- Set the minimum supported Android version to Android 11 (API 30), making All Files Access the sole shared-storage permission model.

### Verified
- CI run #29 passed: Kotlin unit tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #36 passed: storage policy and tree-walker Kotlin tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #45 passed: Android 11 minimum SDK configuration, Kotlin unit tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #51 passed: All Files Access runtime integration, Kotlin unit tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #61 passed: Storage volume discovery, Kotlin unit tests, Android Debug build, Rust tests, Rust formatting, and Clippy.
- CI run #96 passed: Room 3 persistence, KSP schema generation, Kotlin unit tests, schema drift verification, Android Debug build, Rust tests, Rust formatting, and Clippy.

## Unreleased

### Added
- Detect supported image formats from bounded file headers instead of relying on file extensions, including common raster formats, HEIF/AVIF, JPEG XL, SVG, PSD, ICO, and selected RAW signatures.
- Add Room image and folder index entities with an explicit schema migration from version 1 to version 2.
- Persist image candidates in bounded batches and use sampled content fingerprints for conservative unique-match move detection.

### Changed
- Connect storage scanning to the persistent image index and preserve first-seen timestamps when an image remains at the same path or is uniquely identified after a move.
- Prune stale image and folder records only after a fully completed scan of a still-available volume; interrupted and failed scans retain previous index entries.

### Added
### Added
- Added native XMP packet parsing with canonical serialization, IPTC-IIM parsing with dataset order and raw-byte preservation, and ICC profile header validation/inspection primitives.
- Added Rust unit coverage for XMP parsing/canonicalization, IPTC-IIM dataset preservation, and invalid ICC profile handling. These are parser primitives only; container extraction, metadata persistence, and ICC color transforms remain pending.

- Added a bounded background metadata extraction queue that schedules EXIF extraction for newly discovered or changed image files without blocking scan completion.
- Added two-worker concurrency and a 256-item pending queue limit, with retry eligibility for deferred or failed extraction work on later scans.
- Added incremental metadata reuse for unchanged image identity, size, modification time, and sampled fingerprint; existing metadata remains available while refresh is pending or fails.
- Added file and volume revalidation before extraction, preserving prior metadata when storage access is revoked or a removable volume becomes unavailable.

### Changed
- Restricted Android native APK ABI packaging and Rust cross-compilation targets to ARM64 (arm64-v8a) and x86-64 (x86_64); removed 32-bit ARM (armeabi-v7a).
- Corrected the Android CLI APT repository configuration used by CI.

### Verified
- CI run #120 passed: Android dependency audit, Kotlin unit tests, Room schema verification, Android Debug APK build for ARM64 and x86-64, Rust tests, formatting, and Clippy.
- CI run #123 passed: Android dependency audit, Kotlin unit tests, Room schema verification, Android Debug APK build for ARM64 and x86-64, Rust tests (11 passed), Rust formatting, and Clippy.
