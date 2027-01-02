# QA and acceptance test plan
**Current transport priority:** apply docs/18_WIFI_ONLY_SCOPE.md to the test IDs below. Manual-hotspot cases are future tests; existing Wi-Fi cases remain P0.

## Strategy
Unit: Kotlin policy/state machine, timestamps, redaction, URI builder, DAO queries, retention and gap math; C++ resource lifetime, timestamp rescale, keyframe selection and muxing with fixtures; Dart DTO parsing, providers, widgets, bridge failure states. Integration: local synthetic RTSP server, real FFmpeg JNI on Android, Room migrations, file recovery, native service and permission tests. Physical: Pixel 7 Android 17 primary, Moto G32 optional dedicated recorder, representative API 33–37 devices; test actual build and firmware. Use synthetic color/test-tone source, no household media in CI. Real tests recorded as manual with date, model, OS, firmware, app commit, settings, and measurements. Test failure is a release blocker for affected P0.

## Traceability and test matrix
| ID | Requirement | Scenario / expected evidence |
|---|---|---|
| T01 | FR-01 | Valid main URL probe reports actual stream; wrong credentials terminal, no repeated auth loop |
| T02 | FR-01/13 | Password with @ : / ? # % Unicode; encode once; redacted errors and diagnostic dump |
| T03 | FR-02 | Start from visible app; leave live screen, home, rotate, swipe recents; verify actual segment file timestamps and decode |
| T04 | FR-02/NFR-02 | Screen off 24h including idle/Doze, app not open; check continuous segments beyond 6h |
| T05 | FR-03/04 | 10+ segments synthetic H.264 with audio off; each starts decodable, video codec unchanged, PTS/DTS valid; duration near target plus GOP |
| T06 | FR-04/22 | H.264/AAC, G.711 and absent audio; explicit support warning; AV sync target <=200 ms on reference fixture; audio-off files have no audio |
| T07 | FR-04 | Long GOP, missing keyframe, codec parameter change, timestamp jumps; bounded rotation, new session and truthful gaps |
| T08 | FR-05 | Disable Wi-Fi 60 s, reconnect; camera off/on 60 s, router restart; actual gap and measured latency |
| T09 | FR-05 | LAN with no Internet and cellular enabled; record over selected LAN, no cloud |
| T10 | FR-05/11 | Packets stop but socket stays open; watchdog triggers, no duplicate worker |
| T11 | FR-06 | Preview attach/detach 50 times while recording; no capture stop, no leaked decoder; second session limit tested |
| T12 | FR-07 | Manual and interval snapshots with preview closed/screen off; image valid and frame timestamp correct; failure does not stop video |
| T13 | FR-07 | Snapshot worker overloaded/long GOP; bounded memory and no backlog; stop cancels snapshot |
| T14 | FR-08 | Multi-day playback, time-zone changes, day boundary overlap, cursor pagination, gap and recovered label; offline playback |
| T15 | FR-09 | Tiny quota and many segments; correct oldest eligible eviction; pinned and leased protected; free reserve honored |
| T16 | FR-09 | Actual disk-full/write failure via test volume or injected IO; pause, no false READY, safe recovery |
| T17 | FR-10 | Pin/delete/export, concurrent export vs retention; cancel SAF, no leaked lease or unintended overwrite |
| T18 | FR-11 | Verify notification Start/Open/Stop, last packet vs last saved media, prolonged outage alerts not spammed |
| T19 | FR-12 | Kill process at WRITING, FINALIZING, rename-before-DB-commit and DELETING; recover or quarantine correctly |
| T20 | FR-12 | Corrupt/missing file, orphan, duplicate file, truncated MKV; no unsafe auto-delete or false playback |
| T21 | FR-14 | Android 17 LAN deny/revoke/regrant; API 33 notification deny; FGS restricted background start; meaningful states |
| T22 | FR-02/13 | Task Manager stop and force-stop, verify no restart bypass; explicit manual restart reconciles and shows downtime |
| T23 | FR-13 | Static secret scan, log fuzz, path traversal, exported components, backup config, network capture no external traffic |
| T24 | FR-15 | Opt-in reboot after unlock; policy permitted restart or manual prompt; prior stop not overridden |
| T25 | FR-16 | ONVIF authorized LAN discovery and supported PTZ; unsupported firmware leaves manual RTSP operational |
| T26 | FR-17/18 | P0 camera-origin events and pre/post-roll; P1 schedule across clock changes; no silent fallback |
| T27 | NFR-06 | Scroll timeline 10k synthetic rows; no UI IO, paging works; concurrent start/stop commands idempotent |
| T28 | NFR-01/08 | 72h stable LAN dedicated-device soak; coverage, gap, ANR/crash, RSS, CPU, thermal, battery, disk recorded |
| T29 | NFR-04 | Stop during blocked open/read/write/retry; normal stop <=5 s target, no second writer after stuck native operation |
| T30 | NFR-09 | TalkBack, font scale 200%, dark mode, contrast, status not color-only |
| T31 | FR-14/NFR-10 | Native .so 16 KB compatibility, APK installation on supported devices, migration from previous schema |
| T32 | FR-11/12 | Clock set forward/back, DST/timezone changes, no negative durations; uncertain gap labeled |
| T33 | FR-21 | MP4 remux supported streams, incompatible audio explicit choice, cancellation and original unchanged |
| T34 | FR-19/20 | P0 two-camera load/fairness tests; VPN remains optional and requires separate ADR; no WAN port forwarding |

## Physical test runbook
1. Start at full charge or stable charger; note Wi-Fi, device temperature and battery settings. Camera main stream validated; app SD card independent. Use time-synchronized test scene or synthetic stream; export only anonymized measurements.
2. Record 30 min foreground, then 24h screen-off. Open app at end, compare stored intervals with requested coverage, validate random clips plus first/last clips. Stable-LAN target >=99.9% actual coverage, no unexplained gaps, no fatal failures. This is an engineering target, not guarantee. Repeat with faults and separate planned gaps.
3. Inject network disconnect and camera reboot; test exact intervals with external clock. Test 10 reconnects for initial latency distribution (larger sample for meaningful p95). Test task swipe separately from force-stop.
4. `adb shell dumpsys activity services <package>`; `adb shell dumpsys meminfo <package>`; `adb shell dumpsys batterystats`; `adb shell dumpsys deviceidle force-idle` then `adb shell dumpsys deviceidle unforce` (test device only). `adb shell cmd activity stop-app <package>` where supported; `adb shell am force-stop <package>` for explicit stop test. Never run destructive storage tests on primary phone without backup; use dedicated emulator/fixture or IO fault injection.
5. 72h soak: sample memory, thermal and disk hourly, compare after warmup; investigate upward trends, not fixed arbitrary power claims. Check available storage, lease handling and notification. Validate all completed clips via metadata and representative decoding; synthetic fixtures can be fully decoded. Record limitations and skipped tests.

## Evidence template
`phase | test ID | commit | device/OS | firmware | config | start/end UTC | expected | measured | PASS/FAIL/BLOCKED/NOT RUN | sanitized evidence path | follow-up`. No real camera credentials/media in repository. Test coverage threshold proposed 80% for policy, state and URI/redaction logic; quality of failure tests more important than aggregate percentage. No pass based solely on mocked tests for media/FGS.

## Offline acceptance matrix (v1.1)
| ID | Priority | Scenario and required evidence |
|---|---|---|
| OFF-01 | P0 Phase 0/2 | Provisioned camera, WAN disconnected at router, cellular off, local Wi-Fi on; valid real files and interval JPEGs over 30 min; no internet calls |
| OFF-02 | P0 Phase 0/2 | Unvalidated Wi-Fi plus working mobile data; prove native RTSP sockets reach LAN, no external fallback; toggle WAN only during recording, no unexplained gap/restart |
| OFF-03 | P0 Phase 2 | Screen off 8h+ without WAN, verify continuous valid media; include in 24h gate; record actual platform, route and coverage |
| OFF-04 | P0 Phase 2 | Disable Wi-Fi/restore, router reboot, camera power loss/recovery; truthful gap, resume first; distinguish no packets from storage failure |
| OFF-05 | P0 Phase 3 | Airplane mode: browse, play, seek, snapshot gallery, pin, delete, SAF local export; no network dependency or login |
| OFF-06 | P0 Phase 2 | No SD card / corrupt SD / blocked cloud with live RTSP still available: no dependency on edge history |
| OFF-07 | Conditional Phase 5 | Actual firmware history capability, healthy SD and known outage interval; search/replay with correct original UTC, validate content and provenance; unsupported -> disable, not fake pass |
| OFF-08 | Conditional Phase 5 | Partial/no SD coverage, overlapping clips, clock drift, wrong track, quota/pinned files, audio off, duplicate retry and process crash; only verified coverage changes, no overwrite |
| OFF-09 | Conditional Phase 5 | Live capture plus history; throttle/cancel history if live gaps, disk pressure or connection limit; Stop halts sync; no forbidden restart |
| OFF-10 | Conditional Phase 5 | Malicious/invalid URI, XML entity, huge payload, auth failure, untrusted imports; reject safely and redact |

P0 tests OFF-01–06 mandatory for MVP; edge tests independently gated, never imply Ranger 2 replay support without real evidence. Capture WAN-off proof and segment probes, sanitized logs, exact outage times. Device gates remain NOT RUN until actual tests.


## v1.2 mandatory QA gate
Execute all EV-01–12 and MC-01–07 in docs/14_EVENT_MULTI_CAMERA.md, including quiet overnight and simultaneous offline recording. Real-device test both Imou Ranger 2 and Meari S1 Plus; report exact firmware and actual event capabilities. Synthetic ONVIF/RTSP fixtures cover unsupported/error states but cannot substitute for real camera event success. At least one verified camera event feed required to pass the event gate; two concurrent real cameras required for supported-device multi-camera gate. Record blocked cases rather than claim brand compatibility. Verify 72h dual-camera soak and no unexplained coverage loss, including quiet and event-active intervals; thermal/storage/admission measurements recorded.

2 January 2027 evidence: the saved Imou on the S10e returned authenticated ONVIF Event Service, a TopicSet, and separate live PullPoint `MOTION_START` and `MOTION_END` results. This is a bounded source-interface PASS for that unit only; EV-01–12 event media, locked/no-WAN monitoring and quiet coverage are still NOT RUN. Meari event access and the two-camera physical cases remain BLOCKED by the owner's deferral. See docs/STATUS.md for commands and results.

## v1.4 network acceptance matrix
All physical tests NOT RUN. P0 NET-01,05–12,17 plus existing OFF/EV/MC and media gates. P1/P2 tests are deferred, not release blockers. Verify playable files/JPEG, independent events where supported, route evidence and timestamps. Use real owner cameras; never fake PASS.
| ID / priority | Acceptance case |
|---|---|
| NET-01 P0 | Existing Wi-Fi with WAN unplugged and mobile off; continuous/JPEG survive, events where supported. |
| NET-02 P2 | Direct Ethernet single camera router off, phone Wi-Fi/mobile off; compatible IPs, playable 60 min. |
| NET-03 P2 | Wired bad subnet/no DHCP: actionable error and supported recovery. |
| NET-04 P2 | Powered switch, two verified wired cameras, 2h recording, no router. |
| NET-05 P0 | Manually enable OS hotspot, configure one camera, router and mobile data off; prove host-to-client RTSP, 60 min video/JPEG, native event probe. |
| NET-06 P0 | Both owner cameras on manual hotspot; 2h simultaneous recording, independent modes, reconnect after camera power cycle, verified output. |
| NET-07 P0 | Wi-Fi and manual hotspot screen-off 8h feasibility then 24h/72h soak on claimed devices/topologies; temperature, charging, battery, storage and hotspot uptime. |
| NET-08 P0 | Hotspot stop or Wi-Fi loss: record actual gap/unknown events; resume after user restores path and camera joins, no false recording. |
| NET-09 P0 | Route exists but RTSP blocked or events unavailable: separate status and no silent fallback. |
| NET-10 P0 | Wi-Fi no WAN, mobile available; verify native/Kotlin paths, no cellular camera traffic. |
| NET-11 P0 | Permission denial/revoke, identity mismatch, hotspot unsupported/client isolation: safe blocked state and no secrets. |
| NET-12 P0 | Activity recreation/service lifecycle on supported paths; no duplicate sessions, honor Stop/force-stop, no automatic hotspot control. |
| NET-13 P2 | Ethernet alternative failover if P1 coordinator and P2 path implemented; record gap. |
| NET-14 P2 | Mixed Wi-Fi/Ethernet, overlapping subnet negative test, isolation proven. |
| NET-15 P1 | Opt-in preconfigured Wi-Fi/hotspot failover; reachable fallback resumes, camera not joined gives bounded retries and visible outage. |
| NET-16 P1 | Restore event subscription after failover; deduplicate, preserve unknown coverage, no continuous fallback. |
| NET-17 P0 | Manual hotspot settings/credentials controlled by user; no auto shutdown assumption, restart hotspot and validate changed address/identity; no internet or hardware purchase needed; offline playback during outage. |
| NET-18 P1 | App-controlled LocalOnlyHotspot, permission denial/conflict, reservation lifecycle, generated credentials, one/two clients, router/mobile off; 24h/72h soak before support claim. |

If either owner camera cannot join the hotspot or its local stream is unavailable, report exact blocker; owner must approve narrower release or separately authorize alternative hardware. A one-camera success does not prove two-camera support.

## v1.5 mandatory background and lightweight gates
All tests NOT RUN at planning baseline. Record actual media and device evidence, not just notifications. Run on claimed camera/device/topology pairs; repeat core transitions in continuous and camera-event modes, image-only and both where applicable. Fixture event tests supplement, never replace real camera proof.
| ID | Procedure and pass criteria |
|---|---|
| BG-01 | Start both cameras, leave live view; verify new playable segments and no preview decoder/surface remains. |
| BG-02 | Home, switch apps and rotate/recreate Activity 20 times; no gap on stable LAN, no duplicate native writer/subscription. |
| BG-03 | Swipe recent task away; wait >=30 min; verify files from interval, reopen and match session ID; UI unbind alone must not stop. |
| BG-04 | Lock screen overnight then extend to 24h; verify continuous media and configured interval JPEG timestamps, no 6h cutoff. |
| BG-05 | Quiet event mode locked >6h, then generate verified camera event; save event media only, quiet intervals not stored; independent event coverage. |
| BG-06 | Two cameras, one continuous and one event, phone locked; trigger event and verify both streams independently. |
| BG-07 | Repeat BG-03–06 on manual hotspot, router off and mobile data off, verify actual local route and hotspot uptime. |
| BG-08 | Ordinary Wi-Fi with WAN unplugged and phone locked; verify ongoing capture/event listener and no internet dependency. |
| BG-09 | Natural idle/Doze and controlled deviceidle test separately; report OS restrictions and actual media gaps; no fake success. |
| BG-10 | Explicit notification Stop, Task Manager Stop and force-stop separately; no unauthorized restart, release resources where callback possible, reconcile next launch. |
| BG-11 | Inject camera loss, service process death (not force-stop), storage pause; accurate gap and recovery only as permitted; never duplicate sessions. |
| BG-12 | 72h stable-power/LAN release soak including UI closed and locked, mixed mode and thermal/power measurements; report real media and event coverage. |
| UI-01 | Profile cold/warm dashboard startup against PERF-01 with default visible Live Grid; measure usable Home and first-frame time separately. Verify zero preview sessions when Home is hidden, locked or switched to List. |
| UI-02 | Profile scroll/navigation with 10k fixture entries, bounded paging/cache and PERF-02. |
| UI-03 | Release PSS budget and 24h/72h leak trend PERF-03/04; repeated preview attach/detach. |
| UI-04 | Ordinary status <=1 Hz, prompt critical state; no UI updates when detached; reopen authoritative snapshot; PERF-05. |
| UI-05 | Measure per-ABI APK size, CPU, battery and thermal across baseline, Wi-Fi and hotspot scenarios; dependency review PERF-06. |
Phase 0 feasibility: BG-03/04/05/07 with actual hardware as available (short preliminary runs are not final passes); Phase 2 native background gate; Phase 3 UI profiling; Phase 4 full matrix/soak. If device/event capability unavailable mark BLOCKED and do not advertise unsupported path.

## v1.6 UI and isolation gates (P0)
| ID | Acceptance test |
|---|---|
| UI-06 | Fresh install and migrated older install open visible Live Grid; verify supported live streams and correct camera labels. Switch to Camera List and verify zero live decoders, then restart and confirm List persists. |
| UI-07 | Grid/List switch 20 times; navigate to library/settings, background, lock and swipe; verify preview teardown and uninterrupted recording/quiet-event monitoring, same worker/session IDs. |
| UI-08 | Simulate unavailable substream, session/decoder cap and thermal pressure; truthful per-tile placeholder, bounded retries, recording unaffected; verify main fallback only if admitted. |
| UI-09 | Tap tile fullscreen, back, scroll/page with more than two fixtures; no hidden players, duplicate decoder leases or cross-camera frames; muted by default. |
| UI-10 | Seed two cameras with same timestamps and distinct video/JPEG/events; camera selector then each media screen shows only selected camera; no mixed timeline, thumbnails or playback-next. |
| UI-11 | Delay A query, switch to B, deliver A response; no A content in B. Reject A cursor in B and missing/unknown cameraId; verify pagination, date filters and empty states. |
| UI-12 | Attempt cross-camera playback/pin/delete/export and mixed bulk action; reject before file IO; valid scoped actions work offline. Rename/remove-with-retention camera, verify original UUID/archived library and no reassignment. |
| UI-13 | Both Home modes and camera libraries with WAN disconnected on Wi-Fi and manual hotspot; trigger camera-origin event while grid visible, then locked; video/image coverage and independent status verified. |
PERF-07: docs/16 live-grid workload. Phase 3 UI-06–13 on fixtures and physical devices as appropriate; Phase 4 repeat actual camera/network matrix. All new tests NOT RUN at planning time.
