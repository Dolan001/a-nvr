# Agent instructions — A-NVR

## Owner Imou-first implementation amendment (30 December 2026)
Build the complete Imou path first, including continuous recording, UI, images,
storage and camera-native events only where a real local event feed is verified.
Meari connection and dual-camera physical tests are deferred until the Imou path
is implemented. This changes implementation order, not the evidence required to
claim Meari support or a full two-camera release. Long-duration soak and large
real-storage tests are deferred by the owner; keep those gates NOT RUN.

## Owner transport scope amendment (29 December 2026)
Read docs/18_WIFI_ONLY_SCOPE.md. The owner moved manual phone hotspot and its physical gates to future development. Existing Wi-Fi LAN with and without WAN remains P0. This supersedes only earlier manual-hotspot P0 priority statements below; retain reserved values and do not claim hotspot support. Other P0 camera, event, image, background and security gates remain.

## Contract
Read README, docs/STATUS.md, current phase requirements and relevant docs. PRD defines behavior, TRD and contracts define interfaces; ADR explains choices. If a conflict exists, stop the affected change, record it and propose a resolution. Do not silently widen scope. Implement one phase at a time; never mark a gate passed without evidence.

## Non-negotiable rules
- The native Android foreground service owns recording, sessions, persistence and recovery. No Flutter widget, Dart isolate, Activity, player or MethodChannel connection may be required to keep recording alive.
- No re-encoding video for ordinary recording; no continuous decode solely to write files. Never substitute preview screenshots for the actual stream recording. No production fake recorder.
- Start foreground services only using permitted lifecycle paths. Honor Stop, force-stop and user permission denial; never use alarm/job loops to defeat Android policy. Use no misleading service type. Never declare device camera/microphone permissions for remote camera access.
- No credentials, RTSP userinfo, real camera IPs, media, tokens or raw native logs in Git, analytics, screenshots or CI artifacts. Sanitize before crossing JNI or platform channel. Avoid network exposure, UPnP and port forwarding.
- Native resource ownership must be explicit and cancellable; one worker per camera; bounded queues; no blocking UI thread. No unbounded retries or buffers; retries can continue with capped rate but stop on user action or terminal errors.
- Filesystem and database are not a single atomic transaction: implement recoverable state transitions and reconciliation. Never delete pinned, in-use, unknown or active files automatically. Never mark incomplete recordings as healthy.
- Use stable, compatible pinned toolchains and dependencies; no retired FFmpegKit binaries. Prefer minimal dynamically linked LGPL FFmpeg build; verify notices, corresponding source obligations and 16 KB alignment. No GPL/nonfree components without explicit approval.
- Add tests with every behavioral change. Real-device tests are mandatory; emulator success is not proof of background recording. Report commands actually run, exit codes, and skipped tests.
- Use existing repo conventions, avoid unnecessary dependencies, generated code churn and unrelated changes. Prefer small commits; do not overwrite user changes. Do not deploy, publish, send media, or use paid services without authorization.

## Workflow and roles
Planning agent: break requirement IDs into small tasks; read only relevant docs. Android agent: lifecycle/permissions/Room/storage. Native media agent: FFmpeg/JNI, timestamps, build. Flutter agent: screens, bridge, view state. QA agent: test fixtures, failure injection, traceability. Security/review agent: credential handling, lifecycle, leaks, release check. These are responsibilities, not a requirement for parallel subagents; if unavailable, perform them sequentially. Shared interfaces must be agreed before parallel work. Only one agent edits a given file or migration at a time.

## Completion report
Summarize phase, requirements implemented, files changed, checks and results, unresolved risks, manual device steps and next gate. Update docs/STATUS.md with status PASS/FAIL/BLOCKED/NOT RUN, evidence paths and remaining work. Never claim a working APK until a build succeeds or reliable recording until real tests pass.

## Offline rules (v1.1)
Read docs/13_OFFLINE_RECORDING.md. No WAN/validated internet requirement for reachable LAN. Test with mobile data on/off and WAN cut. Never fake or fill gaps with generated frames. Edge history is optional Phase 5 after real capability proof, explicit user approval and live recording regression tests. No private cloud scraping, camera SD mutations, or silent time substitution. Treat source provenance and verified coverage as separate from download success.


## v1.2 mandatory rules
Read docs/14_EVENT_MULTI_CAMERA.md. P0 includes independently configurable simultaneous cameras (two real cameras target), camera-native event recording and video/image switches. Single camera spike is not final scope. Do not infer events from RTSP or implement phone motion as a silent fallback. Never write idle video in CAMERA_EVENT, never label quiet as a gap or event feed outage as quiet. Exact camera event clip import conditional only. Use isolated per-camera workers and central quota/admission; do not claim universal model compatibility. Update PRD/QA evidence for both owner cameras. Later v1.2 amendments supersede older single-camera or optional-motion scope statements; earlier offline/security rules remain.

## v1.4 mandatory network rules
P0: existing Wi-Fi LAN (including no WAN) and user-managed Android phone hotspot, with one and two cameras tested. P1: app-controlled LocalOnlyHotspot and opt-in automatic failover. P2: direct USB Ethernet, switched Ethernet and mixed wired/wireless operation; no hardware purchase or wired test is a P0 prerequisite. All modes remain capability-gated; no automatic camera association or gap-free guarantee.
Read docs/15_NETWORK_TRANSPORTS.md before networking tasks. Implement only the current phase: no P1 hotspot controller, automatic failover or P2 Ethernet drivers/UI/tests as MVP deliverables. Retain extensible transport abstractions and reserved wire values without claiming support. Manual hotspot belongs to the user/OS; guide setup and detect reachable endpoints, do not start/stop it silently. Use per-camera route-specific sockets for native RTSP, events, snapshots and history; no process-wide binding, hidden APIs, root, silent cellular fallback or camera/router reconfiguration. Prove actual native socket route, not merely Java reachability or WAN status. No silent event-to-continuous fallback; preserve gaps. Unsupported camera or phone capabilities must be documented, not marked PASS. An owner-approved narrower release is required if a P0 physical gate cannot pass.

## v1.5 non-negotiable lightweight/background rules
Read docs/16_LIGHTWEIGHT_BACKGROUND.md. Native started foreground service is the sole owner; UI detach, last unbind, task swipe, screen lock and player disposal must not issue Stop. No Flutter background engine, UI polling, live tiles in list mode or background, continuous decode for ordinary remux or needless dependencies. Use bounded lazy media lists and coalesced status; preserve all P0 UX. Honor explicit system/user stop. Phase 0/2/4 require real-device BG and PERF evidence, including locked event capture and dual camera manual hotspot. Phase 3 profiles UI in profile/release; no unsupported hardware or budget claims. No scope increase to P1/P2.

## v1.6 mandatory UI and camera isolation rules
Read docs/17_HOME_AND_CAMERA_LIBRARY.md. Camera List is default; selecting Live Grid explicitly opts into live previews while Home is visible and unlocked. Restore choice, release previews on list/navigation/lock, and reacquire only on foreground-visible grid. Bound preview sessions; recorder priority, no hidden players, no auto-recording or Stop from layout changes. Native queries and media actions require immutable cameraId and matching media ownership; no all-camera media fallback, mixed gallery or mixed event feed. Maintain keyed pagination, stale response rejection and per-camera UI state. Phase 3 implements FR-40/41 and UI-06–13; Phase 4 verifies PERF-07 plus all earlier gates. Phase 0 remains technical feasibility only.
