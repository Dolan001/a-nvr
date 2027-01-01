# Roadmap, architecture decision records and risk register
**Owner amendment (29 December 2026):** docs/18_WIFI_ONLY_SCOPE.md supersedes manual-hotspot P0 phase/gate decisions below. Existing Wi-Fi LAN remains P0; manual hotspot is future work.

## Phases and gates
| Phase | Deliverables | Gate before proceeding |
|---|---|---|
| 0 Feasibility | Probe real camera; pin SDK/deps; minimal Kotlin FGS + native remux spike; test Media3 codec; FGS type/permission justification | Actual H.264 segment playback and cancel; LAN permission and valid FGS design; 8h screen-off test beyond 6h; if no real device mark BLOCKED, not pass |
| 1 Foundation | Flutter app shell, native controller/service state machine, Room schema, Keystore, bridge contracts, mock fixtures | Unit/contract tests, compile debug APK, no secret logs; mock clearly test-only |
| 2 Core recorder | Real FFmpeg JNI, segmentation, retention, gap tracker, reconnection, notifications, crash reconcile | T01–T05,T07–T10,T15–T16,T19–T23,T29; 24h real-device screen-off |
| 3 Product UX | Dashboard, camera setup, live preview, JPEG, timeline/playback, export/pin/settings | T06,T11–T14,T17–T18,T27,T30; independent recorder remains healthy |
| 4 Release hardening | Device matrix, 72h soak, thermal/power, migration, license and build checks, diagnostics docs | All P0 traceability gates, signed local APK, known limitations documented |
| 5 Optional P1 | Automatic ONVIF discovery, PTZ, reboot opt-in, schedules, compatible MP4 exports | Separate measured tests; don't destabilize P0 |
| 6 Optional P2 | Additional validated camera capacity, VPN, shared ingest preview, encryption | New ADR, security/performance review, explicit owner approval |

## Accepted planning decisions (implementation validation pending)
- ADR-001 Flutter UI + native Kotlin service: keeps familiar Flutter UI but native OS lifecycle and recording independent. Pure Flutter background isolate rejected for core reliability; all-Kotlin viable if owner later chooses.
- ADR-002 FFmpeg JNI stream copy: Media3 is player not a general-purpose recorder; MediaRecorder/CameraX are not RTSP demuxers; no video re-encode by default. Cost: native build/licensing/security responsibilities.
- ADR-003 MKV, 60s keyframe segments: recovery potential and audio flexibility, small interruption exposure; MP4 more shareable but ordinary MP4 trailer loss is risky. MKV does not guarantee recovery; test each segment.
- ADR-004 Single-process native service initially: simpler DB and control; process death still stops recorder. Separate process only after evidence and ADR.
- ADR-005 Separate preview session only if validated: lower implementation complexity; camera concurrent stream limit unknown; prioritize recorder and disable preview if needed.
- ADR-006 App-specific media + Room: no broad storage permission; explicit export required for permanence; reconcile files/DB after interruptions.
- ADR-007 LAN-only, no backend: local privacy, offline internet operation; remote access deferred to VPN; no Imou cloud scraping.
- ADR-008 Connected-device FGS candidate: ongoing interaction with external camera; Phase 0 confirm legitimate prerequisites and policy. No timeout workaround. If impossible, stop and reconsider dedicated hardware/local server.
- ADR-009 (superseded by ADR-014): first prove single-camera stream copy; P0 release requires dual-camera and native camera-event paths. Avoid unnecessary full-time decoding.

## Risks
| Risk | Severity | Mitigation / validation |
|---|---|---|
| OS kills service or user stops app | High | Truthful gaps; legal FGS; tests; no guarantee of uninterrupted capture |
| Camera model/firmware codec or RTSP differences | High | Probe actual camera; H.264 main target; custom URL; capability flags |
| Concurrent preview disconnects recorder | High | Test sessions, disable preview if unsafe; P1 shared ingestion |
| Native blocked read / JNI crash | High | Interrupt callback, bounded deadlines, RAII, sanitizers, no duplicate worker |
| Power/heat/storage wear | High | Stream copy, short files, quota, dedicated phone, monitor temperature; no exact lifetime claim |
| Disk/DB mismatch | High | State protocol + fault injection and reconcile |
| LAN permission revoked | High | Explicit permission flow, pause, no unauthorized retry |
| Native library alignment/license | High | Verified build, 16 KB test, LGPL notices/source, review distribution |
| Camera credential/footage exposure | High | Keystore, scoped files, no uploads, redaction, trusted LAN |
| Unsupported audio / HEVC preview | Medium | Explicit flags, video-only option with disclosure, test playback |
| Wall clock changes | Medium | Monotonic deadlines, UTC anchors, uncertain gaps |

## Open questions and owner decisions
Exact Ranger 2 firmware, stream codecs and available bitrate, concurrent sessions, preferred audio setting, real storage available, Android OS/build, distribution (personal sideload vs Play), actual app name/package ID, desired snapshot interval, desired retention. Defaults in PRD allow Phase 0 to proceed without blocking on cosmetic choices. Never infer actual compatibility or hardware reliability from documentation alone. Record decisions in STATUS and add ADR for changes.

## v1.1 offline phase amendments
Phase 0: OFF-01/02 feasibility (screen-off 8h includes no WAN where feasible); read-only edge capability probe separate and nonblocking. Phase 1: offline state contracts. Phase 2: OFF-01–04/06, native route and recovery. Phase 3: OFF-05 local library UX. Phase 4: include offline soak and verify P0 gate. Phase 5: separately approved, capability-gated history backfill OFF-07–10, manual import. No automatic sync by default.
ADR-012: local route and actual packets, not internet validation, govern recorder availability. ADR-013: edge sync is optional read-only history ingestion with independent jobs and verified timestamp provenance; unsupported replay or SD failure leaves explicit gaps, no impact to P0. Live recording takes priority.


## v1.2 phase amendments (normative)
Phase 0: separately probe both cameras for RTSP, offline events and exact firmware, and benchmark two streams; single-camera native spike first, then event feed and dual feasibility. Phase 1: supervisor, per-camera policy/DTO/Room and capability adapter contracts. Phase 2: single-camera reliability first, then P0 dual workers, camera-origin event listener/clip controller, event coverage tracking and admission/retention. Phase 3: multi-camera dashboard, per-camera mode and output switches, event library and unsupported states. Phase 4: EV/MC matrix, two-camera offline 72h soak, at least one real camera-native event path; no false PASS. Phase 5: optional history/exact event clip import, discovery/PTZ, schedule. Phase 6: capacity beyond validated limit, VPN or other separate ADR. ADR-014: camera events and two concurrent cameras are P0; brand-neutral RTSP transport + independent event provider, no automatic phone detection. ADR-015: event-triggered live clips are not vendor-native historical clips; exact replay requires separately verified capability. ADR-016: global quota coordinator plus per-camera isolated actors and bounded admission; no promises of unlimited streams.

## v1.4 network phases and ADR amendments
ADR-017 (amended): wireless-first; existing Wi-Fi and manual hotspot P0. App-owned hotspot P1; Ethernet direct/switch and mixed P2. ADR-018: route-specific sockets, generation ownership; no process-wide binding. ADR-019: user/OS provisioning, no privileged API. ADR-020: failover opt-in P1, preconfigured verified routes and logged discontinuities. ADR-021: avoid extra hardware and Codex work until manual hotspot feasibility tested; optional future extensions reuse transport abstraction.
Phase 0: verify both cameras over router Wi-Fi without WAN and manual hotspot without router/mobile data, native route, event support, one/two streams, screen-off and thermal behavior. Phase 1: minimal route entities, capability registry and wireless interfaces. Phase 2: wireless path recording, reconnect and P0 NET tests. Phase 3: manual setup guidance and route diagnostics. Phase 4: 24h/72h claimed topology/device soak and P0 evidence. Phase 5 (P1, separately approved): app-controlled hotspot and opt-in failover, NET-15/16/18. Phase 6 (P2, separately approved): direct/switch Ethernet and mixed paths, NET-02–04/13/14. Risks: client isolation, camera setup needs internet or second phone, hotspot timeout/heat, IP changes, unsupported native events, camera not joining fallback. Deferred hardware not P0 blockers.

## ADR-022 — lightweight UI and started service independence (v1.5)
Accepted planning decision: keep Flutter + Kotlin/JNI; native started service independent of UI binding; default static camera list, user-selected foreground live grid, lazy media lists, no background Flutter engine. P0 performance and BG gates in docs/16. No mandatory separate process or framework rewrite. Phase 0/2 prove headless capture before UI; Phase 3 profile; Phase 4 complete 72h matrix. Proposed numeric targets can change only by evidence-backed owner-approved ADR. Network priorities unchanged.

## ADR-023 — selectable Home and camera-isolated media (v1.6)
Accepted owner requirement: persistent List/Live Grid switch; List default to minimize cost; foreground-only bounded grid, preview lower priority than recording. Camera-specific libraries with native ownership validation; no aggregate media feed. Existing per-camera storage layout retained. Phase 0 probes dual preview feasibility when possible, not production UI; Phase 1 contracts; Phase 3 implementation and UI-06–13; Phase 4 PERF-07 and regression. Earlier no-live-grid decision superseded; other scope unchanged.

## ADR-024 — defer manual phone hotspot (29 December 2026)
Accepted owner instruction: manual phone hotspot moves to future development; existing Wi-Fi LAN with and without WAN is the P0 transport. Keep the route wire value and prototype isolated but remove hotspot selection from the Phase 0 UI and reject hotspot capture requests at the current native start boundary. Defer NET-05/06/17, BG-07 and hotspot-specific repeats; preserve all other camera, event, image, background and offline gates. docs/18_WIFI_ONLY_SCOPE.md is the priority map. This supersedes only the manual-hotspot P0 parts of ADR-017/021/022/023 and related phase text.

## ADR-025 — proceed with Imou continuous foundation while physical gates remain blocked
The owner explicitly directed implementation of Imou continuous NVR features before all Phase 0 gates can pass. Work may start on Phase 1/2 foundations that do not assert unsupported camera capabilities. Phase 0 remains BLOCKED, not waived: Imou camera-native events have no verified local endpoint, Meari local media access is deferred, dual-camera evidence is missing, and long physical reliability gates remain. Keep event/two-camera requirements for a later release decision and do not label a continuous-only build as the full P0 product or production ready. Maintain separate status for component tests, integration and release gates.

## ADR-026 — Imou-first full feature implementation (30 December 2026)
The owner directed completion of all implementable Imou features before retrying
Meari local access. This supersedes the earlier implementation order, not the
two-camera release requirement. Build and test single-camera recording, media
library, image capture, storage policy and UI on the verified Imou path. Keep
camera-native event mode unavailable until a real local event endpoint and
transition are proven; do not infer events from RTSP or OmniNVR notifications.
Meari and dual-camera gates stay BLOCKED/NOT RUN until the owner resumes them.
The owner deferred 24h/72h and large real-storage testing to later; those tests
remain NOT RUN and no production reliability claim follows from short runs.

## ADR-027 — Live Grid is the Home default (1 January 2027)
The owner directed live camera video on Home with Camera List as an option. This supersedes the list-default portions of ADR-022/023, FR-38/40 and the matching UX/performance test descriptions. A one-time private Home preference migration selects HOME_GRID for existing installs; subsequent List/Grid choices remain saved. Only foreground-visible, unlocked Home may hold up to two admitted preview players. List, other tabs, lock, navigation and background release them. Native recorder state is checked before tile admission and recording always has priority. Opening Home does not start recording. PERF-01's numeric startup target and PERF-07's grid/resource gates remain unchanged and require fresh profile/release evidence for the new default. No event, camera compatibility or background gate is waived.
