# Phase-by-phase Codex prompts

Copy one prompt at a time after reviewing the previous gate in docs/STATUS.md. Every prompt inherits AGENTS.md and PRD/TRD. Run tests, report evidence, stop at gate. Avoid rereading unrelated docs for routine tasks.

## Phase 0 — feasibility
Use 00_MASTER_PROMPT.md. If toolchain/camera absent, provide executable setup steps and synthetic tests; no false PASS. Resolve FGS applicability before calling this a 24h recorder.

## Phase 1 — foundation
Read PRD, TRD, data/bridge, Android reliability, security and status. Confirm Phase 0 gate evidence or explicitly identify blocked work. Scaffold Flutter Android-only project, native controller and foreground-service state machine, Room entities/DAO/migrations, Keystore store, typed channels, fixture tests and notification controls. Test-only fake allowed only behind test dependency injection; production cannot report recording without real writer. Pin dependencies, commit lockfiles, add schema parity tests. Verify compile and state/permission tests. Update status and stop.

## Phase 2 — recorder
Read TRD, Android reliability, data, test plan and camera probe. Implement FFmpeg JNI real input/output, cancellation, timestamp handling, keyframe MKV rotation, recovery protocol, quota and leases, transient reconnect, gap accounting, packet/write watchdog. Handle audio opt-in with explicit codec status. Add synthetic RTSP tests, fault injection at every file state and permission/network tests. Run 24h real-device screen-off gate and record actual evidence. No UI-dependent lifecycle. Update status and stop.

## Phase 3 — complete MVP UX
Read UX, PRD, data/bridge, TRD snapshot/preview and QA. Build all P0 screens, camera setup/test, truthful dashboard, Media3 view, snapshots, timeline/gaps, playback, pin/export/delete, policy and diagnostics. Preview must be optional and independent; disable simultaneous preview if unsupported. Verify TalkBack, paging, bridge reattach, auth errors, interval snapshots during screen-off, export vs retention. No new cloud or login. Update status and stop.

## Phase 4 — hardening and release
Read security, operations, build/release, test plan, roadmap. Run lint/unit/integration/native tests, real camera and device matrix, 72h soak, 16 KB checks, migration, signing/local APK, license/SBOM review. Address critical data-loss, reliability and privacy findings. Produce sanitized report, remaining known limitations and install instructions. Do not publish. If a gate cannot run, mark it and do not label release production-ready.

## Phase 5 — optional features
Only on owner approval: add automatic ONVIF discovery/PTZ, reboot opt-in, schedules or MP4 export one feature per task. Validate Android start restrictions, capability and audio behavior. Keep main recorder regression suite passing. For phase 6 additional camera capacity/VPN/shared ingest require separate ADR and load/security tests.

## Bugfix template
Read status, affected FR/T IDs, architecture and relevant code. Reproduce with sanitized fixture; explain root cause based on evidence; add failing regression test, minimal fix and rerun. Do not rewrite unrelated code. If native failure, check ownership/interrupt/timestamps before adding retry. Update status and known limits. Report actual commands and results.

## v1.1 offline amendments (apply within each existing phase)
Phase 0: read offline spec; run OFF-01/02 and record real route evidence, optional history probe only. Phase 1: add offline network DTOs, source-independent local store. Phase 2: implement verified native LAN routing, OFF-01–04/06, gap/reconnect and snapshot continuity. Phase 3: implement offline library and separate LAN/WAN states, OFF-05. Phase 4: include offline acceptance and soak in release gates. Phase 5 (only separately approved): implement optional EdgeHistoryProvider and persistent gap job queue, read-only ONVIF search/replay, exact time verification, live-first scheduling, import and provenance; run OFF-07–10 on supported hardware. If unsupported, expose that state and retain gaps; no fake history, private API scraping, or automatic SD formatting. Update STATUS.


## v1.2 mandatory phase amendments
Phase 0: both physical cameras, event capability and dual ingest feasibility; use fixtures only for synthetic proof. Phase 1: CameraSupervisor/CameraActor, adapter interfaces, policy and event entities, typed bridge parity. Phase 2: implement continuous first then native event listener, subscription recovery, bounded pre-roll, event-only video/JPEG, quiet vs unknown coverage, admission and two independent writers; run EV/MC regression. Phase 3: per-camera modes, unsupported reasons, event clips/timeline and aggregate controls. Phase 4: full offline dual-camera soak and event gate. Phase 5: optional exact historical event retrieval only if supported; never overwrite missing evidence. All follow docs/14_EVENT_MULTI_CAMERA.md. No app-level detection unless separately requested in future.

## v1.4 network amendments
Phase 0: real Wi-Fi and manual hotspot tests on both owner cameras per docs/15; no wired hardware prerequisite. Phase 1: route DTOs, migration, wireless NetworkConnectionManager and route leases; no HotspotController implementation yet. Phase 2: native verified wireless socket routing, independent reconnect, P0 NET-01,05–12,17. Phase 3: manual hotspot setup instructions, per-camera selectors and actual health, no app hotspot buttons or Ethernet setup in MVP. Phase 4: supported device/topology soak and P0 matrix. Phase 5 only on separate owner approval: app-controlled hotspot and opt-in wireless failover, NET-15/16/18. Phase 6 only on separate approval: Ethernet direct/switch and mixed, NET-02–04/13/14. Preserve all earlier offline/event/media gates. Mark unsupported paths truthfully; do not silently expand scope.

## v1.5 mandatory lightweight/background amendments
Phase 0: docs/16, BG feasibility and baseline measurements. Phase 1: started service independent of UI bind; no recording FlutterEngine, scoped subscriptions and pagination. Phase 2: background continuous/event and image capture, zero UI binding, BG-01–11, 24h physical gate. Phase 3: selectable list/live grid, foreground-only preview, lifecycle cleanup, lazy lists/grids and UI-01–05 profile measurements. Phase 4: BG-12 72h soak and all PERF gates; report evidence or blocked; no force-stop bypass. Phase 5/6 unchanged, approval required. Preserve earlier tests.

## v1.6 phase amendments
Phase 0: probe dual camera preview capacity separately from recording and event feasibility, document real results. Phase 1: typed camera-scoped media queries/actions, cursor validation and local Home preference; tests. Phase 2: keep recorder independent, prove preview load cannot control or starve writers. Phase 3: implement docs/17, List/Grid switch, camera selector, separate media and event views, native ownership checks and UI-06–13. Phase 4: PERF-07 plus all earlier gates and offline/locked capture regression. Phase 5/6 unchanged. Do not advance without gate review.
