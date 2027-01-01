# Testing Strategy

## Kotlin unit tests

Run local JVM tests with:

```sh
gradle :app:testDebugUnitTest
```

The CI Android job runs this task before assembling the debug APK.

### Current tested production logic

- `StorageAccessPolicy`: API 30 (Android 11) is the minimum supported platform. API levels below 30 are unsupported; API 30 and newer require All Files Access, with no legacy-permission fallback.
- `StorageScanPolicy`: deterministic filtering for hidden entries, hidden ancestors, symbolic links, absolute/traversal paths, and protected Android directories.
- `StorageTreeWalker`: filesystem traversal that prunes hidden/protected subtrees, emits regular files only, does not follow symbolic links, and counts inaccessible entries.
- `AllFilesAccessManager`: Android platform adapter that reads the All Files Access grant and creates app-specific and general Settings intents.
- `StorageVolumeIdentityPolicy`: primary-volume and UUID identities, with explicit session-only fallback for UUID-less non-primary volumes.
- `StorageVolumePolicy`: mounted/read-only state, root readability, and stale-snapshot identity checks.
- `StorageVolumeDiscovery`: Android `StorageManager` adapter that filters mounted readable volumes and revalidates availability; device-level removable-volume behavior still requires physical-device testing.
- `Android/media` remains eligible for scanning.

### Scanner and permission boundary

`StorageAccessPolicy` evaluates API level and grant state. `AllFilesAccessManager` obtains the real grant state from `Environment.isExternalStorageManager()`. The activity opens the app-specific All Files Access Settings page, falls back to the general page if the app-specific action cannot be handled, and refreshes the permission state in `onResume`. No legacy storage permission fallback is present.

`StorageScanPolicy` does not access the filesystem and does not determine whether an entry is a symlink or hidden. `StorageTreeWalker` obtains hidden and symlink information from the filesystem and applies the path policy during traversal. It does not follow symbolic links. `StorageVolumeDiscovery` provides a fresh immutable snapshot of currently mounted readable roots; it does not itself start a scan or persist volume records. Descriptor acquisition, file-signature detection, Room persistence, and scan recovery remain separate responsibilities.

### Planned test coverage as implementation lands

- Storage: device-level Settings round-trip, permission revocation, internal/SD-card discovery and removal, remount identity behavior, hidden-directory pruning, symlink exclusion, Android/media inclusion, Android/data and Android/obb exclusion, interrupted scan recovery.
- Index: Room migrations, stable identities, move detection, stale-entry handling, and incomplete scan safety.
- Metadata: field provenance, conflicting tags, absent fields, and extraction failures.
- Cache: key invalidation, bounded eviction, atomic writes, cancellation, and concurrent access.
- Viewer state: navigation reset, zoom/pan transitions, stale-result suppression, and request cancellation.
- JNI: handle validation, DirectByteBuffer capacity/stride checks, descriptor ownership, cancellation, and release lifecycle.

Tests must exercise implemented production behavior. Do not add placeholder tests that merely assert constants or duplicate implementation logic.
