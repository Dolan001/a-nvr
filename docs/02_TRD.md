# TRD — Architecture and recording engine
Version 1.4 | Proposed implementation

## 1. Architecture
```mermaid
flowchart TD
 C[Authorized IP camera] -->|RTSP TCP| N[Native FFmpeg demux and remux JNI]
 N --> W[Keyframe-aligned segment writer]
 N --> J[Bounded snapshot decoder]
 W --> F[App-specific media files]
 J --> F
 S[Kotlin foreground recorder service] --> N
 S --> R[Room and repository]
 W --> S
 J --> S
 S --> Q[Quota, gap tracker, watchdog]
 Q --> F
 Q --> R
 U[Flutter screens / Riverpod] <-->|Versioned platform bridge| B[Kotlin app controller]
 B --> S
 B --> R
 U --> P[Native Media3 player surface]
 C -->|Separate preview session if validated| P
 F --> P
```
Native service and Activity share app process initially, but lifecycle is independent. UI detach only unbinds listeners/player. Use an application-scoped controller and explicit service intents/binder; service is sole writer of recording state. Do not run a separate process until an ADR resolves Room multiprocess coordination and crash handling. JNI is C++ RAII over libavformat/libavcodec/libavutil/libswscale (and optional libswresample for conversion). Use Kotlin coroutines with structured ownership; Room and filesystem on dedicated IO; no long work in binder callbacks. Flutter owns only presentation, never authoritative recording state.

## 2. Toolchain and dependencies
Flutter stable + Dart; Riverpod; Kotlin Android/AndroidX lifecycle, Room (KSP), Media3 ExoPlayer/RTSP; Android NDK + CMake; FFmpeg pinned stable maintained release built from verified source. Prefer a self-built thin JNI adapter over executing a shell command or legacy wrapper. If a maintained wrapper is considered, prove cancellation, segmentation callbacks, reproducible LGPL build, ABI and 16 KB compatibility before changing ADR. Android compile/target API 37 proposed (verify available stable SDK and toolchain compatibility); min 26; arm64-v8a primary, x86_64 emulator, armeabi-v7a optional if needed and tested. Gradle wrapper, version catalog and pubspec.lock committed; exact versions established Phase 0, not guessed. No HTTP backend. WorkManager for deferrable maintenance only, not live capture.

## 3. Repository layout
```text
a-nvr/
  AGENTS.md
  docs/ contracts/ prompts/
  lib/
    app/ core/{bridge,errors,theme,models}/
    features/{onboarding,cameras,dashboard,live,recordings,snapshots,storage,diagnostics,settings}/
  android/app/src/main/
    kotlin/<namespace>/{bridge,service,media,network,data,storage,security,notifications,playback}/
    cpp/{jni,rtsp,muxer,snapshot,common}/
  android/app/src/test/ android/app/src/androidTest/
  scripts/{ffmpeg,fixtures,ci}/
  test/ integration_test/ fixtures/ third_party/notices/
```
Set the Android launcher label to `A-NVR`. Use package namespace selected by owner or documented placeholder `com.example.localnvr`. Do not commit real user data. Flutter uses typed repositories/adapters, immutable models, providers for view states, cursor paging for lists. Kotlin packages may be Gradle modules later; avoid premature modularization.

## 4. Recording session algorithm
1. Validate persisted user intent, storage, network permission and service start eligibility. Allocate unique session/worker ID, cancellation flag and monotonic clock. Acquire partial wake lock only for active recording/retry policy; publish connecting notification immediately.
2. Build URL from separately validated host/port/path and percent-encoded credentials. Reject non-RTSP scheme, malformed URL and unsupported endpoints. Native opens input with `avformat_open_input`, `avformat_find_stream_info`, `rtsp_transport=tcp`; configure tested socket timeout and interrupt callback BEFORE open; never log URL or unsanitized FFmpeg messages. Timeouts proposed 10 s connect, 10 s video inactivity; measure on real camera. No TLS assumption.
3. Identify selected video and optional audio streams; support H.264 P0, capability-gate HEVC and audio. Copy codec parameters and required extradata into output context; no encoding. Wait for decodable video random-access point and parameter sets. For cameras with broken timestamps or missing keyframes, report reason; do not invent PTS. Begin gap tracking until first usable packet.
4. Open segment `.mkv.part` in private media directory, create DB WRITING row, write container header using explicitly selected Matroska format. Map input streams to output, rescale PTS/DTS/duration using input and output time bases after header, preserve relative audio/video timing; handle B-frames and missing DTS with tested policy; do not independently zero each stream. Use `av_interleaved_write_frame` and check each return. Serialize one writer per camera. No packet copied into unbounded buffer.
5. Rotate at first suitable video keyframe at/after target; finalize preceding segment before new segment receives the boundary keyframe. Audio packets around boundary use deterministic bounded routing; validate AV sync and independently decodable segments. If no usable keyframe after 2x target, report degraded stream; configurable hard deadline (default 3x) closes prior segment and reconnects rather than growing endlessly. Codec parameter changes or timestamp discontinuity cause segment/session boundary and explicit gap if needed. Monotonic elapsed time controls deadlines; UTC wall time indexes footage.
6. At stop or disconnect, attempt trailer, flush, close, fsync file (where supported), validate nonempty/decode first keyframe and metadata; then atomic same-directory rename and DB update using recovery protocol in data doc. Failed validation = quarantine, not READY. Track disk-write heartbeat separately from packet heartbeat. Fsync cadence chosen after power/throughput tests; promise only validated finalized clips, not arbitrary in-flight data.
7. Retry transient errors with jittered 1/2/4/8/16/30 s cap; while no route, wait for network callback plus bounded periodic verification. Stop retries for auth failure, permission denied, unsupported stream or quota exhausted until corrected. Reset backoff after 30 s stable recording. Record outage start/end and reason. Stop signal interrupts FFmpeg calls; join worker off UI thread. Release format/codec contexts, packets/frames, handles, locks and callbacks on every path. No unsafe concurrent free; if native worker cannot stop, expose fatal failure, do not start a second writer; design bounded I/O and document recovery.

## 5. Snapshots
Manual while recording uses current recorder stream, not a UI screenshot. Keep a small bounded reference-counted GOP/packet cache only when snapshot feature enabled (proposed cap 8 MiB/one GOP, drop on overflow). Decode from valid random-access frame through target frame with FFmpeg, convert to JPEG using supported encoder/scaler, bound size and quality, save atomic `.jpg.part` to final; snapshot timestamp from chosen frame, not request if different. No promise of every video frame as image. If cache unavailable, wait for next valid keyframe with 10 s deadline. Periodic snapshots use monotonic scheduler, do not queue missed captures; one outstanding snapshot, drop with metric if overloaded. Manual snapshot when recorder stopped may use short independent RTSP session with same limits; never silently start continuous recording. JPEG failures must not stop video. No full-time decoding solely to capture periodically; evaluate hardware/CPU impact.

## 6. Preview and playback
MVP uses Media3 native PlatformView with lifecycle-managed surface; RTSP over TCP when supported. Media3 live support is narrower than FFmpeg; validate actual H.264 SDP parameter sets and audio format. Preview may open second camera session only after compatibility test; if camera supports only one, prioritize recording, disable simultaneous live preview with clear reason (P1 shared single-ingest decoder/render surface ADR). Preview failure must never restart or stop recorder. Player releases network/decoder on navigation or background. Playback opens finalized MKV using Media3; H.264 supported target, actual audio/HEVC decoder compatibility tested. If audio incompatible with playback, offer video-only playback warning or P1 optional software audio decode; do not silently mislabel audio. Timeline spans independent segments and explicit gaps; do not present continuous coverage across missing files. No active `.part` playback MVP. MP4 export optional P1, codec-compatible remux only unless explicit user conversion.

## 7. Storage and concurrency
Single writer per camera; one serialized storage coordinator for quota, file state and export leases; separate playback/snapshot threads; bounded queues and timeouts. Avoid reading whole video into memory. Quota includes active, ready, recovered and quarantined owned bytes, plus snapshots; exported outside app quota. Reserve space before starting and periodically (e.g. every 5 s or 16 MiB written), including segment growth margin; actual free space via StatFs. If volume unavailable, stop safely, do not silently move files. Use age/size policy oldest first, skip protected/leased/active; pause if no eligible files. Avoid recording to cache. Default app-specific external files on internal shared volume for media, internal files for credentials and DB; if unavailable ask explicit storage change. Uninstall removes app-specific files; export important media.

## 8. Observability and timing
Use sealed errors with stable code, retryability, sanitized detail. Health = desired intent + service state + recent video + successful disk write; UI cannot infer from preview. UTC epoch ms for timeline; elapsedRealtime for deadlines; session anchors for wall-clock changes and clock discontinuity detection; preserve measured durations and flag clock changes. Device timezone only for formatting. Ring buffer diagnostics with max 2 MiB/7 days, no raw FFmpeg logs. State/event emissions coalesced to max 1 Hz for telemetry, transitions immediate. Persist gap intervals and checkpoints without DB write per packet. Expose actual bitrate from byte delta, no guessed FPS.

## Offline architecture (v1.1)
NetworkRouteResolver selects an authorized local route regardless of NET_CAPABILITY_VALIDATED; native socket route selection must be verified with mobile data on/off. Do not disconnect healthy RTSP when WAN validation changes. Numeric IP works without DNS; hostnames use selected-network resolution. Recorder, snapshots, Room, settings and local player require no WAN. Optional EdgeHistoryProvider (Phase 5) is a separate, cancellable read-only history adapter, with low-priority replay/mux worker, persisted jobs, source provenance, validated capture timestamps and interval reconciliation. Live recording always wins; history must never share mutable live muxer state. See docs/13_OFFLINE_RECORDING.md.


## v1.2 multi-camera and event architecture
The one-camera spike is incremental only. Production service owns a CameraSupervisor keyed by UUID, independent CameraActor (serialized commands, connection and event states, cancellation generation) per active camera, and one global admission/storage coordinator. All events, writes, snapshots and network routing carry camera ID. The FGS stays active while any camera is armed (including quiet event mode), and exits when all are stopped; Stop all and per-camera stop are distinct. A camera failure never stops healthy peers except global OS/volume failures. Event mode uses a capability-probed CameraEventProvider and keyframe-aware EventClipController; optional bounded RAM pre-roll; no disk writes during quiet time except metadata/diagnostics. Continuous mode uses same remux engine; JPEG-only mode avoids writing video. No independent phone detector in P0. See docs/14_EVENT_MULTI_CAMERA.md for timing, state, contracts, fairness and failure rules.

## v1.4 transport-independent architecture
P0 service-owned NetworkConnectionManager, RouteRegistry, CameraRouteResolver and BoundSocketFactory support existing Wi-Fi and user-managed phone hotspot. Each CameraActor gets a generation-scoped RouteLease and authorized endpoint. No persistent OS network handles, global process binding or silent cellular fallback. Hotspot downstream may not be exposed as an app-visible Network; prove host-to-client routing using supported OS routes and native RTSP sockets, or mark blocked. Phase 0 verifies actual FFmpeg socket paths before connect and Kotlin event/snapshot traffic; use a reviewed pinned native patch if needed, not an AVIO-only assumption. P0 reconnect stays within authorized current path; preserve gaps and event uncertainty. HotspotController (app-owned reservation) and FailoverCoordinator are P1, not required by foundation or recorder. P2 Ethernet and mixed paths use the same interfaces if separately approved; no wired adapter dependencies or native drivers for P0. See docs/15.

## v1.5 lifecycle and performance contract
Implement started (not solely bound) FGS; UI clients attach/detach with no session ownership. Do not instantiate a recording FlutterEngine; no dependency on Dart. No preview in default camera-list dashboard; user-selected live grid may automatically attach visible foreground previews only. Separate recording/event and optional preview/snapshot scheduling, prioritize durable writes, bound cache/queue, paged queries and status coalescing per docs/16. Release player on background/exit; retain native workers and notification. Reattach obtains authoritative snapshot; do not create duplicate recorder. Use profile/release metrics and actual file coverage as release criteria. Process isolation is optional only with ADR; no claim that Flutter memory is immediately unloaded.

## v1.6 preview coordinator and camera library boundaries
Add UI-owned PreviewCoordinator (native players, lifecycle-aware leases) separate from service CameraSupervisor. The grid uses validated low-bitrate substreams when available; main fallback only under measured admission, otherwise explicit tile unavailable state. Initial max two simultaneous live tiles, further cameras paginated/visible admission; mute tiles by default and release on background, lock, navigation, list switch or offscreen. Reject stale callbacks by cameraId and view generation. If recorder or event health degrades, evict preview first. Preview may not change recording policy or source quality. Player commands remain view-scoped; do not open duplicate sessions on reattach. See docs/17 for lifecycle and layout.
Use repository queries with non-null cameraId, kind and date/cursor; no unscoped library endpoint. Require cameraId plus mediaId for detail, playback, protection, deletion and export; native validates row ownership and lease. UI navigation arguments carry cameraId, never camera label/index. Keep global retention/quota internal; aggregate storage counts are allowed, mixed media presentation is not. Implement typed validation in bridge and Room repositories; see docs/04 and docs/17.
