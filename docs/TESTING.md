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
- `Android/media` remains eligible for scanning.
- The path policy accepts both Unix and Windows path separators as relative separators.

### Scanner boundary

`StorageAccessPolicy` only evaluates the platform API level and the current All Files Access grant state; it does not launch Settings or perform filesystem access. `StorageScanPolicy` does not access the filesystem and does not determine whether an entry is a symlink or hidden. `StorageTreeWalker` obtains hidden and symlink information from the filesystem and applies the path policy during traversal. It does not follow symbolic links. Permission checks, Settings navigation, volume discovery, descriptor acquisition, file-signature detection, and scan recovery remain separate responsibilities and will be tested with their implementations.

### Planned test coverage as implementation lands

- Storage: volume discovery, permission revocation, Settings round-trip, hidden-directory pruning, symlink exclusion, Android/media inclusion, Android/data and Android/obb exclusion, interrupted scan recovery.
- Index: Room migrations, stable identities, move detection, stale-entry handling, and incomplete scan safety.
- Metadata: field provenance, conflicting tags, absent fields, and extraction failures.
- Cache: key invalidation, bounded eviction, atomic writes, cancellation, and concurrent access.
- Viewer state: navigation reset, zoom/pan transitions, stale-result suppression, and request cancellation.
- JNI: handle validation, DirectByteBuffer capacity/stride checks, descriptor ownership, cancellation, and release lifecycle.

Tests must exercise implemented production behavior. Do not add placeholder tests that merely assert constants or duplicate implementation logic.
