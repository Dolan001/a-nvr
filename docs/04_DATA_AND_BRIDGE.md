# Data model and platform bridge v1
**Transport priority override:** docs/18_WIFI_ONLY_SCOPE.md reserves `PHONE_HOTSPOT` for future work. P0 bridge capture requests admit existing Wi-Fi only; wire values stay reserved.

## Ownership and schema
Room is canonical; Flutter has no second SQLite database. UUID strings generated on Kotlin side, UTC epoch ms as signed 64-bit integers, sizes in bytes; enums as stable strings. Foreign keys with explicit deletion workflow (not cascading media without file coordination). Index all timeline and retention query keys. Export Room schema JSON and test migrations.

| Table | Fields (minimum) | Constraints/indexes |
|---|---|---|
| camera | id, name, host, port, path, username, credentialRef, profile, audioEnabled, createdUtc, updatedUtc, enabled | unique id; port 1–65535; no plaintext password |
| camera_capability | cameraId, checkedUtc, videoCodec, width, height, fpsNullable, audioCodecNullable, estimatedBitrateNullable, mainOk, subOkNullable, concurrentPreviewStatus | PK cameraId; nullable unknown values |
| policy | cameraId, segmentSeconds, snapshotIntervalSecondsNullable, quotaBytes, retentionDaysNullable, reserveBytes, restartOptIn | valid ranges; global volume cap enforced too |
| session | id, cameraId, desired, state, startedUtc, endedUtcNullable, lastCheckpointUtc, lastDurableEndUtcNullable, errorCodeNullable | at most one active session per camera, transactional |
| segment | id, cameraId, sessionId, relativePath, state, startUtc, endUtcNullable, durationMsNullable, byteSize, videoCodec, audioCodecNullable, pinned, createdUtc, recoveryNoteNullable | unique path; index(cameraId,startUtc,id), (state,pinned,startUtc) |
| snapshot | id, cameraId, sessionIdNullable, relativePath, state, capturedUtc, byteSize, width, height, pinned, source | unique path; index(cameraId,capturedUtc,id) |
| gap | id, cameraId, sessionId, startUtc, endUtcNullable, reason, certainty | index(cameraId,startUtc) |
| event | id, cameraIdNullable, sessionIdNullable, utc, severity, code, sanitizedDetail | bounded retention; index utc |

Media state: WRITING, FINALIZING, READY, RECOVERED, QUARANTINED, DELETING, MISSING. Only READY/RECOVERED eligible for normal playback. Quarantine counted in quota but not auto-deleted without explicit policy/confirmation. `pinned` protects retention not user-confirmed explicit deletion. Runtime leases protect playback/export; serialize lease acquisition and deletion. After process death old process leases expire; no other process assumed. Keep missing metadata/gaps visible.

## File layout
```
<app-specific media>/v1/<camera-uuid>/video/2026/12/26/<utc-ms>_<uuid>.mkv
<app-specific media>/v1/<camera-uuid>/image/2026/12/26/<utc-ms>_<uuid>.jpg
<app-specific media>/v1/quarantine/<uuid>.<ext>
```
Store relative paths only. Resolve canonical path under owned root; reject symlinks/traversal; no user-entered filename in native path. Temporary file same parent as final; create exclusively. Directory names UTC. Active file excluded from timeline playback and deletion.

## Commit and recovery protocol
1. DB WRITING reservation with expected path and UUID. Create exclusive `.part`, write and check errors.
2. Finalize trailer/flush/fsync/close, validate metadata and first independently decodable frame, persist FINALIZING with observed duration/size.
3. Atomic rename same volume; sync parent directory if supported. Transaction mark READY and update session checkpoint. Emit completed event only after transaction.
4. Startup reconcile: WRITING/FINALIZING plus valid final -> validate then RECOVERED or READY with provenance; valid partial -> attempt bounded remux into new temp, validate then publish RECOVERED; invalid partial -> quarantine; missing -> MISSING and gap. If both exist never overwrite final; quarantine duplicate. Unknown files -> quarantine inventory, no automatic delete. READY row missing file -> MISSING. Never assume trailer absence is recoverable. Reconciliation incremental, before new recording for affected camera, cancellable.
5. Deletion: acquire coordinator lock, check lease/pinned/state and free policy, mark DELETING, remove exact owned file, then DB delete or tombstone and timeline update; retry after crash. Failed delete remains visible and counted. Export lease spans copying; destination chosen through SAF; never report success before output closes; cancellation cleans partial destination where possible. Avoid broad URI grants.

## Flutter bridge
MethodChannel `local_nvr/methods/v1`, EventChannel `local_nvr/events/v1`, PlatformView `local_nvr/player/v1`. Codec StandardMessageCodec; JSON schema documents logical representation (integers, maps, lists). Use typed adapter and explicit version. Native calls use coroutine dispatchers and deliver each result exactly once; no file descriptors, password or raw URL in response/events. `requestId` UUID on every request; mutating operations idempotent (deduplicate in-flight IDs; rely on durable intent and stable entity IDs after restart). Never assume event delivery; UI fetches snapshot after attaching/resume, on sequence gap or new process generation. Events carry `generationId` and monotonically incrementing `seq` per generation, not persisted exactly-once. Long calls return operationId immediately; terminal event + getOperation polling fallback. Cancellation best effort, explicit. Timeouts documented per method; Flutter timeout does not silently stop a live recording.

| Method | Input args | Success data / semantics |
|---|---|---|
| getCapabilities | {} | sdk, permission flags, supported features/containers |
| requestPermission | kind | granted / denied / settingsRequired; UI-visible only |
| saveCamera | cameraId optional, name, host, port, path, username, password optional, profile, audioEnabled | cameraId; no password echoed; reject edits during active session |
| listCameras | {} | sanitized camera views |
| testCamera | cameraId or unsaved fields | operationId; 15s nominal timeout; capability or stable failure |
| deleteCamera | cameraId, deleteMedia, confirmed | operationId; reject if active/leased |
| getRecorderState | cameraId | full authoritative state, desired, lastPacketUtc, lastDurableEndUtc, lastWriteUtc, gap, error |
| startRecording | cameraId | sessionId + CONNECTING; duplicate returns same session |
| stopRecording | cameraId | operationId; idempotent; terminal completion separately |
| captureSnapshot | cameraId | operationId; result imageId or error |
| listMedia | cameraId, fromUtc, toUtc, kind, cursor?, limit | items, nextCursor; limit default 50 max 100 |
| listGaps | cameraId, fromUtc, toUtc, cursor?, limit | intervals, nextCursor |
| getMedia | mediaId, kind | sanitized metadata + availability |
| setPinned | mediaId, kind, pinned | metadata |
| deleteMedia | mediaIds, kind, confirmed | operationId; per-item result; reject leased/active |
| exportMedia | mediaId, kind | operationId; open system destination picker; result URI only on explicit export |
| getStorage | {} | capacityBytes, freeBytes, reserveBytes, ownedBytes, pinnedBytes, quotaBytes, reclaimableBytes |
| updatePolicy | cameraId, policy | saved policy; rotation/profile/audio changes require stopped session |
| getDiagnostics | cursor?, limit | redacted event page |
| getOperation | operationId | pending/succeeded/failed/cancelled/unknown |
| cancelOperation | operationId | cancellation requested; not equivalent to Stop recording |

Timeline uses stable cursor (startUtc DESC, id DESC) opaque versioned token; filter camera/kind/date; overlap query includes clips crossing start of day; pagination refresh on mutations. Media3 view creation args contain cameraId or mediaId only, mode LIVE/PLAYBACK; Kotlin resolves credentials privately and obtains lease. Expose player play/pause/seek/mute commands using view instance ID and dispose safely. Do not make recorder depend on player state.

## Envelope examples
```json
{"v":1,"requestId":"req-1","ok":true,"data":{"sessionId":"s-1","state":"CONNECTING"}}
{"v":1,"requestId":"req-2","ok":false,"error":{"code":"AUTH_FAILED","message":"Camera authentication failed","retryable":false}}
{"v":1,"generationId":"g-1","seq":12,"type":"segment.completed","utcMs":1798286400000,"cameraId":"c-1","data":{"segmentId":"m-1","state":"READY","byteSize":123456}}
```
Request envelope `{v:1, requestId, args:{...}}`; unsupported version -> VERSION_UNSUPPORTED. Stable error codes: INVALID_INPUT, PERMISSION_DENIED, FGS_NOT_ALLOWED, NOT_FOUND, BUSY, AUTH_FAILED, NETWORK_UNREACHABLE, CONNECT_TIMEOUT, STREAM_STALE, CODEC_UNSUPPORTED, KEYFRAME_TIMEOUT, WRITE_FAILED, STORAGE_FULL, VOLUME_UNAVAILABLE, MEDIA_CORRUPT, CANCELLED, INTERNAL, VERSION_UNSUPPORTED. Event types recorder.state, recorder.health, segment.completed, snapshot.completed, gap.changed, storage.changed, operation.completed, permission.changed, diagnostics.warning. Data per event typed in Kotlin/Dart with fixture parity tests. Schema in contracts validates envelopes, not complete per-method semantic rules; phase 1 adds DTO fixtures and schema tests. Do not introduce conflicting wire formats.

## Offline schema and bridge extension (v1.1, logical wire v1)
Additive fields; Phase 1 implements P0 network state DTOs, Phase 5 migration adds edge entities (no destructive migrations).
- `getRecorderState`: `lanReachability` UNKNOWN/REACHABLE/UNREACHABLE, `wanValidation` UNKNOWN/VALIDATED/NOT_VALIDATED, `routeKind` WIFI/ETHERNET/VPN/NONE/UNKNOWN; WAN validation is informational, not recorder health. `lastPacketUtc` remains authoritative.
- Extend `camera_capability` with `edgeHistoryStatus` UNKNOWN/UNSUPPORTED/SUPPORTED/UNAVAILABLE and `edgeHistoryCheckedUtc`; firmware changes invalidate cached proof. Extend policy with `edgeSyncEnabled` default false, `edgeLookbackHours` default 24 (1–168), `edgeMaxBytesPerRun` default 512 MiB. These fields never enable cloud access.
- Extend segment with `origin` LIVE_RTSP/EDGE_REPLAY/USER_IMPORT (legacy default LIVE_RTSP), `captureTimeCertainty` VERIFIED/UNCERTAIN, `ingestedUtc`, nullable `sourceRecordingTokenHash`, `sourceTrackKey`; keep media state separate from origin. Import can have uncertain capture time; exclude from verified gap coverage until evidence exists. Historical session ID references the original gap session where known, otherwise a dedicated historical session, never active live session.
- `edge_sync_job`: id, cameraId, gapId nullable, requestedStartUtc, requestedEndUtc, state, attempts, nextEligibleUtc, bytesWritten, createdUtc, updatedUtc, lastError, cursorNullable; unique stable request key (camera, source track, requested interval); states QUEUED/RUNNING/PAUSED/COMPLETED/PARTIAL/UNAVAILABLE/FAILED/CANCELLED. Persist chunks before checkpoint. Recovery reconciles files before retry. Retain job metadata for diagnostics with bounded policy.
- `gap_resolution`: gapId, segmentId, verifiedStartUtc, verifiedEndUtc; FK; immutable outage interval retained separately from effective uncovered intervals; timeline union avoids double counting; missing/deleted files remove current available coverage, not historical outage audit. Keep original cause.

| Method | Input | Result |
|---|---|---|
| getOfflineStatus | cameraId | route, LAN reachability, WAN validation, last packet, edge capability, queue summary |
| probeEdgeHistory | cameraId | operationId; sanitized verified capability or reason |
| listEdgeJobs | cameraId, cursor?, limit | paginated jobs |
| requestGapSync | cameraId, gapId | operationId/jobId; bounded request, explicit authorization |
| cancelGapSync | jobId | cancel requested; no change to live recording |
| importLocalMedia | cameraId, user-selected SAF URI, optional declared capture interval | operationId; explicit import with provenance and timestamp certainty |

New event types `network.changed`, `edge.capability`, `edge.job.changed`; stable errors EDGE_UNSUPPORTED, EDGE_UNAVAILABLE, EDGE_TIME_UNVERIFIED, EDGE_BUSY, EDGE_NO_COVERAGE. Existing generic JSON envelope schema accepts additive payloads; extend typed Kotlin/Dart fixtures and validators, not a new wire protocol. Never echo replay URL, raw tokens, credentials or external paths.


## v1.2 additive event and multi-camera DTOs
Wire v1 retained; envelope schema extended with event types. Room migration additive; existing policy defaults CONTINUOUS/video=true, image=true only when existing interval configured; preserve legacy snapshot settings. New per-camera policy: mode OFF/CONTINUOUS/CAMERA_EVENT, videoEnabled, imageEnabled, selectedTopicKeys (empty means all verified detection topics), preRollSeconds (0 default; 0–10), postRollSeconds (0 default; 0–60), pulseSeconds (15 default; 1–120), eventSnapshotIntervalSeconds nullable (default null, one image per episode). Persist desired intent separately from mode. OFF forbids automatic media. Camera capability adds eventStatus UNKNOWN/UNSUPPORTED/SUPPORTED/UNAVAILABLE, verifiedTopics, providerKind, checkedUtc, firmwareFingerprint, eventEndSemantics and last probe result. Use separate detection_event table (not diagnostic event): id, cameraId, sessionId, source, topicKey, sourceEventKeyNullable, cameraUtcNullable, receivedUtc, timeCertainty, edge START/END/PULSE, episodeIdNullable; dedupe scoped by camera and provider generation. event_episode: id, cameraId, sessionId, triggerStartUtc, triggerEndUtcNullable, requestedStartUtc, requestedEndUtcNullable, actualStartUtcNullable, actualEndUtcNullable, state, terminationReason, timeCertainty, source; relation episode_media(episodeId, mediaId, kind) with unique composite key; retain metadata when media expires, show unavailable. Monitoring outages tracked independently from media gaps: event_health_interval(cameraId, sessionId, startUtc,endUtcNullable,reason). Quiet time is not a gap. No destructive migration.

New methods: probeEventCapabilities(cameraId) -> operationId; listDetectionEvents(cameraId, fromUtc, toUtc, cursor?, limit) -> items/page; listEventEpisodes(same filters) -> episodes/page; getEventEpisode(episodeId) -> metadata/media; getAllRecorderStates() -> authoritative list and aggregate; stopAllRecording() -> operationId; startRecording(cameraId) arms saved policy, rejects OFF or unverified CAMERA_EVENT; updatePolicy requires stopped camera for mode/source/capture changes. `getRecorderState` adds mode, monitoringState, mediaState, eventSourceHealth, lastEventUtcNullable, lastEventHeartbeatUtcNullable, activeEpisodeIdNullable, activeTopics, degradedReason; existing state remains transport/lifecycle status. No raw SOAP, credentials or subscription URL in DTOs. Add `camera.capability`, `camera.event`, `episode.changed`, `event.health` to event types and fixtures; seq global per generation, cameraId mandatory for camera-specific messages. Aggregate errors include CAPACITY_LIMIT, EVENT_UNSUPPORTED, EVENT_SOURCE_UNAVAILABLE, EVENT_CLOCK_UNCERTAIN. Native semantic tests enforce these beyond envelope schema.

## v1.4 network DTOs (additive wire v1)
Room migration: `camera_route` (id, cameraId FK, transport enum WIFI_LAN/ETHERNET/PHONE_HOTSPOT, endpointHost, rtspPort, rtspPath, eventEndpointNullable, credentialRef, priority, enabled, expectedIdentityRefNullable, verifiedUtcNullable), unique(cameraId,id), index(cameraId,priority). `network_policy` (cameraId PK, mode AUTO/WIFI_LAN/ETHERNET/PHONE_HOTSPOT, primaryRouteIdNullable, failoverEnabled=false). `route_transition` (id,cameraId,fromRouteIdNullable,toRouteIdNullable,startedUtc,endedUtcNullable,reason,result), bounded retention. Migrate existing endpoint to WIFI_LAN route; keep original endpoint columns until tested migration; no delete media. Never persist OS network handles, raw SSID/password in diagnostics; manual hotspot credentials are managed by OS/user and not collected; P1 app-controlled hotspot credentials may be ephemeral and exposed only in explicit local setup UI. `topologyHint` DIRECT/SWITCH/UNKNOWN is user-supplied diagnostic metadata, never inferred from Ethernet alone.

| Method | Args | Result |
|---|---|---|
| listNetworkPaths | {} | paths: networkPath summaries, transient opaque path IDs |
| listCameraRoutes | cameraId | sanitized saved route views |
| saveCameraRoute | cameraId, routeId optional, transport, host, port, path, eventEndpoint optional, priority | routeId; owner-authorized endpoint; reject edits while armed |
| deleteCameraRoute | cameraId, routeId | ok; reject active/referenced primary |
| setNetworkPolicy | cameraId, mode, primaryRouteId nullable, failoverEnabled | policy; reject active changes or require explicit stop/re-arm |
| testCameraRoute | cameraId, routeId, pathId optional | operationId; return identity/RTSP/event results independently |
| startLocalHotspot (P1) | {} | operationId; user initiated permission and capability checks |
| getLocalHotspotSetup (P1) | {} | setup-only SSID/security/passphrase if permitted; never emitted in events/logs, require visible UI |
| stopLocalHotspot (P1) | confirmed | operationId; explain affected recordings, explicit confirmation |
| getNetworkDiagnostics | cameraId | sanitized route state, transport, WAN state, packet/write/event health, errors |

Events `network.paths`, `network.route`, `network.failover`, `hotspot.state` carry generation/seq and sanitized data; cameraId required for route/failover. Route state enum UNAVAILABLE, ADDRESSING_REQUIRED, PROBING, READY, LOST, UNSUPPORTED, NEEDS_PERMISSION, IDENTITY_MISMATCH. READY is reachability/capability only, not recording. Hotspot state OFF/STARTING/ACTIVE/STOPPING/FAILED/UNSUPPORTED; active does not imply camera joined. See schema `$defs/networkPolicy`, `$defs/networkPath`, `$defs/routeStateData`; generate typed method-level parity tests. Existing envelope remains compatible; method-specific validation required in addition.

Scope enforcement: P0 accepts AUTO/WIFI_LAN/PHONE_HOTSPOT with user-managed hotspot only; ETHERNET is reserved P2, failoverEnabled=true is P1. Reject deferred operations with explicit FEATURE_DEFERRED (non-retryable); do not claim capability based on enum availability. P0 methods list/test/save authorized routes and show manual settings instructions; no hotspot start/stop permission required solely for P0. `networkPath.hotspotOwner` optional enum USER_MANAGED/APP_MANAGED/UNKNOWN (only relevant to PHONE_HOTSPOT); APP_MANAGED reserved P1. `network.failover` and app-managed `hotspot.state` emission P1; manual hotspot reachability uses network.paths/network.route. Wire envelope remains v1.

## v1.5 bridge performance/lifecycle (wire-compatible)
No envelope or method changes. UI connection is optional: listener cancel detaches UI delivery only, never stops service/actors. Reattach uses existing authoritative snapshot and sequence/generation rules; stale results ignored. Coalesce routine status <=1 batch/s per visible subscription, prompt critical transitions; no per-packet or bitmap streaming over channels. Use existing paginated queries with default 50/max 100 where supported; add backward-compatible optional limit only if existing contract requires an ADR. Do not fetch full media into Dart memory. See docs/16.

## v1.6 camera-scoped media contract
Existing listMedia/listGaps and event query methods require nonempty cameraId; missing/unknown id or wrong-kind cursor returns stable validation error (no wildcard/null/all). Cursor encodes cameraId, kind, date bounds, filters, ordering and last key; reject reuse under another scope. All detail/playback/pin/delete/export/bulk actions require cameraId and mediaId(s); native verifies each row belongs to cameraId before lease, file IO or mutation, and rejects entire cross-camera batch. Preserve camera UUIDs on rename/reconnect; retained media for removed cameras must remain under a distinct archived camera entry or be explicitly deleted with confirmation, never reassign automatically. Flutter provider keys include cameraId, kind and filters; cancel and generation-check asynchronous results when switching; no cache keyed solely by date/index. Native platform view creation uses cameraId for LIVE and both cameraId/mediaId for PLAYBACK. Preview status is separate from recorder status. Home preference HOME_LIST/HOME_GRID stored in local UI preferences (default HOME_GRID, with one-time migration of the earlier HOME_LIST default); no recorder policy mutation; no wire envelope version change. Add method-level typed DTO tests for required scope and wrong-camera rejection. Global storage totals remain allowed; all UI media queries scoped. Existing generic bridge JSON schema covers envelopes, not method-specific args; enforce these in typed adapters and tests.
