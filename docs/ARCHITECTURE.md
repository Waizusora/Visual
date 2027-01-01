# Visual Architecture

## Product constraints

- Application ID: `com.waizusora.visual`
- Minimum supported Android version: Android 11 (API 30).
- Direct APK distribution.
- Native Android ABIs: ARMv8 64-bit (`arm64-v8a`) and x86-64 (`x86_64`) only.
- All Files Access is the sole shared-storage access model; no legacy storage-permission fallback.
- Devices below API 30 are unsupported and cannot install the app.
- No MediaStore or SAF as primary indexing/file access.
- Hidden files and directories are excluded; hidden directories prune their subtree.
- Do not follow symlinks.
- Include `Android/media`; exclude `Android/data`, `Android/obb`, and app cache/temp.
- Kotlin owns permission checks and file descriptor acquisition.
- For metadata JNI calls, Kotlin duplicates a descriptor with `ParcelFileDescriptor.dup`, detaches that duplicate, and transfers ownership to Rust; Rust wraps it in `OwnedFd`/`File` and closes it after extraction.
- The metadata JNI method returns dimensions and source-qualified EXIF fields as structured metadata; it never transfers pixel data.
- Pixel rendering uses Kotlin-owned DirectByteBuffer; Rust borrows its memory only during the JNI call and never retains its pointer.

## Storage permission runtime

- The manifest declares `MANAGE_EXTERNAL_STORAGE`.
- `AllFilesAccessManager` checks the grant using `Environment.isExternalStorageManager()`.
- The app opens the app-specific All Files Access Settings page, with a general Settings fallback.
- Permission state is refreshed in `onResume`, covering grant, denial, and revocation.
- Legacy `READ_EXTERNAL_STORAGE` and `WRITE_EXTERNAL_STORAGE` permissions are not requested.
- Scanner startup remains gated until access is granted.

## Storage volume discovery

- `StorageVolumeDiscovery` enumerates mounted readable volumes through `StorageManager.storageVolumes`.
- Primary internal storage uses the stable logical identity `primary`; non-primary volumes use filesystem UUID where available.
- UUID-less non-primary volumes receive session-scoped path identities, not durable identities.
- Only mounted and mounted-read-only readable roots are scanned.
- Volume roots and descendants that are symbolic links are rejected.
- A removed volume, revoked permission, or interrupted traversal makes the scan incomplete and never purges prior index records.

## Module boundary

- One Android Gradle module: `:app`.
- One Rust native library: `native/`.
- Kotlin/Compose owns UI, lifecycle, permission, Room, paging, and cache policy.
- Rust owns image decoding, pixel processing, color transforms, metadata extraction, and rendering.
- JNI is a narrow boundary; UI does not call JNI directly.

## Storage volume persistence and scanner integration

- Room 3.0.3 stores storage volumes, scan state, image files, folders, and source-qualified metadata. Schema version 3 uses additive migrations.
- `StorageScanCoordinator` connects discovery, Room persistence, and filesystem traversal. A process-wide mutex serializes scans; generation tokens prevent stale completion from overwriting newer state.
- A scan is complete only after normal traversal, zero inaccessible entries, continued All Files Access, and post-scan volume revalidation.
- Incomplete, failed, cancelled, permission-revoked, and removed-volume scans never prune previous index entries.
- `StorageImageIndexWriter` detects formats from bounded signatures, batches up to 128 records, and computes sampled SHA-256 fingerprints for conservative move detection.
- Image identity is a deterministic hash of volume identity and normalized relative path.
- Existing image dimensions are retained when size, modification time, and format are unchanged. Changed images invalidate the cached EXIF extraction state without deleting the prior metadata payload until a replacement succeeds.
- `MetadataExtractionPolicy` queues only new/changed images or images whose EXIF extraction is missing, stale, failed, or outdated. An unchanged image with current successful metadata is not reprocessed on every scan.
- `MetadataExtractionQueue` is process-scoped, uses a bounded 256-item channel and two IO workers, and is independent of scan completion. Queue saturation leaves work retryable on the next scan; a scan never waits for metadata extraction.
- Workers recheck All Files Access, volume availability, normalized path containment, symlink status, and file size/modification time before opening a descriptor. Kotlin duplicates the descriptor for JNI; Rust owns and closes only the duplicate.
- Extraction failures update the EXIF state while retaining the last metadata payload; cancellation and volume loss do not mark a scan incomplete or prune the index.
- Stale image/folder rows are pruned only after a fully completed traversal and post-scan checks.

## Photo Viewer

- Viewer background is black in Light and Dark themes.
- Small images use full-frame rendering; large images use tiled rendering.
- RAW uses embedded preview first, then full RAW decode when opened.
- Pixel transfer uses Kotlin-owned DirectByteBuffer; Rust borrows the buffer only for the duration of a JNI call.
- Native sessions use opaque 64-bit handles; requests have independent IDs and cancellation.
- One active viewer session plus at most two temporary prefetch sessions.
- New image navigation resets zoom to Fit, pan to center, and manual rotation to 0 degrees.
- Folder and photo grids use two columns, square crop, 2 dp gap, and 0 dp corner radius.

## Resource and failure policy

- Native session release coordinates safely with in-flight requests.
- Cancellation is request-scoped and checked at safe decoder/render checkpoints.
- OOM recovery releases transient buffers and retries once at a lower target resolution.
- Metadata failure never prevents image display.
- File removal, volume removal, and permission revocation never purge indexes for incomplete scans.
- Original image files remain read-only during viewing.

## Persistence and cache

- Room stores the filesystem index and queryable metadata, not original image bytes.
- Thumbnail generation is lazy.
- RAM LRU and disk LRU caches are bounded and coordinated under a shared memory budget.
- Cache keys include file identity/change data, dimensions, and pipeline version.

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
