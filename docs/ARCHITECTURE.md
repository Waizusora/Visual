# Visual Architecture

## Product constraints

- Application ID: `com.waizusora.visual`
- Minimum supported Android version: Android 11 (API 30).
- Direct APK distribution.
- All Files Access is the sole shared-storage access model; no legacy storage-permission fallback.
- Devices below API 30 are unsupported and cannot install the app.
- No MediaStore or SAF as primary indexing/file access.
- Hidden files and directories are excluded; hidden directories prune their subtree.
- Do not follow symlinks.
- Include `Android/media`; exclude `Android/data`, `Android/obb`, and app cache/temp.
- Kotlin owns permission checks and file descriptor acquisition.
- For metadata JNI calls, Kotlin duplicates a descriptor with `ParcelFileDescriptor.dup`, detaches that duplicate, and transfers ownership to Rust; Rust wraps it in `OwnedFd`/`File` and closes it after extraction.
- The metadata JNI method returns a structured JSON payload containing dimensions and source-qualified EXIF fields; it never transfers pixel data.
- Pixel rendering uses Kotlin-owned DirectByteBuffer; Rust borrows its memory only during the JNI call and never retains its pointer.

## Storage permission runtime

- The manifest declares `MANAGE_EXTERNAL_STORAGE`.
- `AllFilesAccessManager` checks the grant using `Environment.isExternalStorageManager()` and delegates platform/API evaluation to `StorageAccessPolicy`.
- The app first opens the app-specific `ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION` Settings page.
- If that action is unavailable, it falls back to `ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION`.
- Permission state is refreshed in `onResume`, covering grant, denial, and revocation while returning from Settings.
- Legacy `READ_EXTERNAL_STORAGE` and `WRITE_EXTERNAL_STORAGE` permissions are not requested.
- Scanner startup must remain gated until the state is `GRANTED`.

## Storage volume discovery

- `StorageVolumeDiscovery` enumerates Android shared-storage volumes through `StorageManager.storageVolumes` only after All Files Access is granted.
- Primary internal storage uses the stable logical identity `primary`; non-primary volumes use their normalized filesystem UUID when available.
- A non-primary volume without a UUID receives an explicitly session-scoped canonical-path identity. It must not be treated as a durable database identity across remounts.
- Only mounted (`mounted`) and mounted read-only (`mounted_ro`) roots that exist, are directories, and are readable are exposed to the scanner.
- Volume roots that are symbolic links are rejected. File traversal continues to reject symlinks at every descendant entry.
- Discovery returns immutable snapshots. The scanner must call `isStillAvailable` before work and revalidate the volume/file descriptor while opening files.
- A removed volume, revoked permission, or interrupted traversal marks that scan incomplete. It must never trigger deletion of previously indexed records.

## Module boundary

- One Android Gradle module: `:app`.
- One Rust native library: `native/`.
- Kotlin/Compose owns UI, lifecycle, permission, Room, DataStore, paging, and cache policy.
- Rust owns image decoding, pixel processing, color transforms, metadata extraction, and rendering.
- JNI is a narrow boundary; UI must not call JNI directly.

## Storage volume persistence and scanner integration

- Room 3.0.3 stores storage volumes, scan state, image files, image folders, and source-qualified metadata. Schema version 3 is exported under `app/schemas`; migrations 1→2 and 2→3 are additive. Room uses the stable AndroidX `AndroidSQLiteDriver` (SQLite 2.7.1) and KSP2 (2.3.15).
- `StorageVolumeRepository` applies only successful discovery snapshots. Permission-required and discovery-failed results never mark previously known volumes unavailable.
- Applying a valid snapshot is transactional: prior volumes are first marked unavailable, then currently readable volumes are upserted while preserving first-seen and last-successful-scan timestamps.
- `StorageScanCoordinator.create(context)` builds the coordinator from the singleton Room database. A process-wide mutex serializes scan runs; the coordinator handles discovery → Room snapshot → volume revalidation → `StorageTreeWalker` → persisted scan outcome.
- Scan generations use a per-volume scan ID. A stale scan cannot overwrite the state of a newer generation.
- A scan is complete only when traversal terminates normally, no entries were inaccessible, All Files Access remains granted, and the same volume identity and mount path remain available after traversal.
- Permission revocation, removable-volume loss, inaccessible entries, cancellation, and callback failures produce non-success states. Permission loss is recorded separately from physical volume removal. Incomplete scans never purge volume or file-index records.
- `StorageImageIndexWriter` filters candidates by bounded file-header signatures (not extensions), stores image and folder records in bounded batches, and computes a sampled SHA-256 fingerprint from file size plus the first/last 8 KiB. The detector covers JPEG, PNG, GIF, WebP, BMP, TIFF, HEIF, AVIF, JPEG XL, SVG, PSD, ICO, and selected Fujifilm/Olympus/Panasonic/Canon RAW signatures. TIFF-based RAW formats without a unique container signature are classified as TIFF until metadata-based RAW identification is added.
- Image identity is a deterministic hash of volume identity plus normalized relative path. A move is recognized conservatively only when exactly one prior record has the same volume, size, format, and sampled fingerprint. Duplicate-content candidates are not guessed as moves.
- Stale image/folder rows are pruned only after a complete traversal and post-scan permission/volume revalidation. Interrupted, failed, inaccessible, cancelled, permission-revoked, or removed-volume scans never prune the previous index. Index writes are batched (128 images per batch) to bound memory.

## Photo Viewer

- Main viewer background is black in Light and Dark themes.
- Small images use full-frame rendering; large images use tiled rendering.
- RAW uses embedded preview first, then full RAW decode when opened.
- Pixel transfer uses Kotlin-owned DirectByteBuffer. Rust borrows the buffer only for the duration of a JNI call.
- Native sessions use opaque 64-bit handles; requests have independent IDs and cancellation.
- One active viewer session plus at most two temporary prefetch sessions.
- New image navigation resets zoom to Fit, pan to center, and manual rotation to 0 degrees.
- Viewer UI and native session state are separate state models.
- The folder grid and folder contents use two columns, square crop, 2 dp gap, and 0 dp corner radius.
- Folder Contents scroll position is restored when returning from the viewer.

## Resource and failure policy

- Native session release must safely coordinate in-flight requests.
- Cancellation is request-scoped and checked at safe decoder/render checkpoints.
- OOM recovery releases transient buffers and retries once at a lower target resolution.
- Metadata failure must not prevent image display.
- File removal, volume removal, and permission revocation must not purge indexes for incomplete scans.
- Original image files are read-only during viewing; rotation and color conversion are non-destructive.

## Persistence and cache

- Room stores the filesystem index and queryable metadata, not original image bytes.
- Thumbnail generation is lazy.
- RAM LRU and disk LRU caches are bounded and coordinated under a shared memory budget.
- Cache keys include file identity/change data, dimensions, and pipeline version.
- Scanner and repository work use bounded concurrency and batched database writes.

## Testing gates

1. Build and dependency audit.
2. Kotlin unit tests.
3. Rust unit tests.
4. JNI contract tests.
5. Rendering and pixel correctness.
6. Metadata and color management.
7. Lifecycle and memory stress tests.
8. Android integration.
9. Physical-device regression.
10. Final CI.
