# PRD — A-NVR
**Current transport priority:** docs/18_WIFI_ONLY_SCOPE.md supersedes P0 manual-hotspot clauses below. Existing Wi-Fi LAN remains P0; manual hotspot is future work.
Version 1.4 | Proposed scope | Product owner: repository owner

Project and Android app display name: **A-NVR**.

## 1. Problem and objective
An IP camera may provide a healthy live stream even when its SD card stops recording or becomes corrupt. Some mobile NVR apps stop saving when the preview is closed. Provide a phone-based independent recording destination that keeps working during normal background use and makes missing footage immediately visible. The initial cameras are Imou Ranger 2 and Meari S1 Plus; design around standard RTSP and optional ONVIF rather than proprietary cloud APIs.

## 2. Users and journeys
Primary user: homeowner operating a personally owned camera. Secondary: person using an older phone as a dedicated recorder. Onboarding: authorize LAN access, enter camera address and credentials, test, inspect discovered stream capability, choose storage and capture policy, start recording, observe notification, exit UI, reopen later and review timeline. Incident: receive local camera-offline alert, see gap, reconnect automatically, protect/export a clip. Maintenance: view disk, adjust quota, delete unprotected media, inspect redacted diagnostics.

## 3. Scope and release priorities
P0 = MVP; P1 = release hardening after P0 gates; P2 = optional future work. P0 is a usable multi-camera NVR with independent per-camera recording modes, not a demo. No account, remote server, paid cloud, internet dependency, root, mandatory camera SD access, covert recording, public RTSP port, iOS, web, AI person recognition or audio talkback. Two simultaneous cameras, camera-origin event recording and capability probing are P0. Automatic discovery, PTZ, schedules and optional phone-origin detection are P1/P2; phone-origin detection is not a substitute for camera events. Never imply ONVIF availability on every firmware.

## 4. Functional requirements and acceptance
| ID | Priority | Requirement | Acceptance criterion |
|---|---|---|---|
| FR-01 | P0 | Camera setup: name, IP/hostname, port, path, username/password, main/sub profile, test | Valid credentials probe returns actual codec/resolution/bitrate estimate; invalid credentials show auth error; no secret shown in results |
| FR-02 | P0 | Start/stop continuous recording independently of UI | With preview closed, home pressed, recent-task swipe on supported device, and screen off, completed segments continue; stop finalizes current valid segment and releases resources |
| FR-03 | P0 | Original video capture over RTSP TCP | Video packet stream is remuxed without encoding; compare source codec and decoded sample frames; no fake or preview-based capture |
| FR-04 | P0 | Segment rotation | 60 s default, configurable 30/60/120/300 s while stopped; boundary at suitable keyframe, duration recorded accurately; previous segments remain readable after interruption |
| FR-05 | P0 | Connectivity recovery | Detect stale stream, classify reason, reconnect with bounded backoff; after restored LAN resumes at next usable keyframe; record actual gap |
| FR-06 | P0 | Live view | Start/stop preview without affecting recorder; display independent live/recording states; unsupported codec message; mute by default |
| FR-07 | P0 | Image capture | Manual JPEG snapshot with timestamp, camera ID and gallery entry; interval option off by default, configurable 10/30/60/300 s; interval continues in native service during recording |
| FR-08 | P0 | Timeline and playback | Date/camera filters, completed and recoverable media, duration, gap indicator; offline playback works without camera; clear error for unsupported/corrupt files |
| FR-09 | P0 | Storage quota and rolling retention | Configurable quota/age; delete only oldest eligible files; reserve free space; if pinned/active files prevent cleanup, pause safely and alert; never fabricate recording status |
| FR-10 | P0 | Protect/delete/export | Pin/unpin clips; confirm destructive actions; export selected clip/image via system picker/share; exported files independent of app quota |
| FR-11 | P0 | Recording health | Persistent notification with state and Stop/Open actions; dashboard shows last video packet, last durable file, bytes, error and gaps; local alerts for prolonged outage/storage/permission issues |
| FR-12 | P0 | Crash recovery | Reconcile pending files and DB on next start; finalized media remains indexed, unknown/invalid files quarantined; recovery never marks unvalidated file complete |
| FR-13 | P0 | Credentials and privacy | Keystore-backed credential encryption; no cloud/network telemetry; audio off initially; user can delete camera and optionally media |
| FR-14 | P0 | Permissions and onboarding | Handle LAN permission denial/revocation, notification denial, and storage unavailable without crashing; explain limitations and provide settings path |
| FR-15 | P1 | Reboot recovery | Explicit opt-in; attempt restart after unlock only if platform permits; otherwise prompt user to restart; log downtime; respect prior user stop |
| FR-16 | P1 | ONVIF discovery and PTZ | Opt-in discovery within LAN, choose authorized camera, capability-based controls; manual RTSP still works |
| FR-17 | P1 | Schedules | Time-zone-aware schedules, DST handling, exact timing not guaranteed; user-visible limitation; no prohibited background starts |
| FR-18 | P0 | Camera-triggered event mode | Select CAMERA_EVENT per camera only after verified local event feed; no idle media; save chosen video/JPEG on camera events; no silent fallback; test offline and event outages |
| FR-19 | P0 | Multi-camera | Add arbitrary compatible RTSP cameras; two concurrent active cameras on validated phone; independent modes, recovery, quotas and UI; reject excess load explicitly |
| FR-20 | P2 | Remote access | Only via user-managed secure VPN, no direct WAN exposure or cloud by default |
| FR-21 | P1 | Export compatibility | Lossless video remux to MP4 if codecs supported; otherwise export MKV or offer explicit conversion; never silently drop audio |
| FR-23 | P0 | Record and capture snapshots over reachable LAN without WAN, DNS or mobile data | Disconnect WAN, disable mobile data; record and capture with screen off; verify media and no false gap due to internet status |
| FR-24 | P0 | Offline library, distinguish WAN failure from camera outage | Browse, play, pin, delete and export saved media with all networking disabled; label LAN recording vs camera unreachable accurately |
| FR-25 | P1 conditional | Optional edge history retrieval and gap backfill | Prove authorized historical replay on exact firmware, retrieve only requested missing intervals, validate files and preserve unresolved gaps; unsupported or corrupt SD never blocks live recording |
| FR-22 | P0 | Audio opt-in | Store audio only when enabled and codec supported; show codec warning and explicitly report video-only operation if incompatible |

## 5. Defaults and configurable policy
| Setting | Default |
|---|---|
| Camera count | 2 concurrent acceptance target; actual limit measured, no unlimited guarantee |
| Transport | RTSP interleaved TCP |
| Profile | Main stream, manual fallback to verified substream |
| Video container | MKV |
| Rotation | 60 s target; keyframe aligned |
| Audio recording | Off |
| Periodic JPEG | Off; when enabled 60 s, 1280 px max width, JPEG quality 80 |
| Quota | min(20 GiB, 50% of initial usable free space after reserve); if insufficient space ask user |
| Free-space reserve | max(2 GiB, 5% of volume capacity) |
| Age retention | Off by default; optional 1/3/7/14 days, applied to eligible files only |
| Network reconnect | Automatic except terminal failures/user stop |
| Auto start after reboot | Off, P1 |
| Theme | System |
| Locale | English MVP; strings localization-ready for Bengali |

## 6. Nonfunctional requirements
All are targets pending physical testing. NFR-01: 72-hour dedicated-device soak, no unexplained gaps under stable power/LAN, no ANR, no unbounded memory/storage. NFR-02: 24h screen-off run with no 6h timeout; log actual Android build and battery settings. NFR-03: on stable reachable LAN first usable video within 15 s p95; reconnect within 30 s p95 after reachability returns, subject to keyframes; outage times measured. NFR-04: stop requested to release within 5 s normally, bounded finalization; stuck native call watchdog tested. NFR-05: completed video segments survive process death; current segment may be lost or partially salvaged; do not promise zero loss. NFR-06: UI responsive, list paging, no heavy IO on main thread. NFR-07: no unapproved outbound traffic, no secrets in diagnostics, scoped storage. NFR-08: benchmark power, CPU, thermal and memory versus screen-off baseline; do not claim exact battery life. NFR-09: talkback labels, scalable type, explicit text not color-only status. NFR-10: Android API 26+ proposal; primary acceptance on Pixel 7 Android 17; API 33–37 representative tests.

## 7. Metrics and launch gates
Local only: recorded coverage = union of valid recorded intervals / requested time window (report planned pauses separately); total and longest gap; startup/reconnect p50/p95; complete/recovered/failed segments; storage high-water; crashes, ANRs, thermal state, power and memory. Metrics must be computed from persisted media/monotonic counters, not player UI. MVP exit: FR-01–14, FR-18–19, FR-22–24, FR-26–29 implemented, applicable QA cases passing including real camera and overnight, critical security and data-loss issues closed. 72h soak required for release candidate. No public guarantee of uninterrupted security evidence; document known gaps.

## 8. Offline defaults (v1.1)
Offline LAN operation always enabled; no internet status gate. Edge sync off by default, explicitly enabled per supported camera; automatic gap backfill only while user-authorized recording service is active. Manual retrieval/import is a separate user action. No camera provisioning/reset without internet is promised. See docs/13_OFFLINE_RECORDING.md for normative details.


## 9. v1.2 additional P0 requirements
| ID | Requirement | Acceptance |
|---|---|---|
| FR-26 | Independent capture policy | OFF, CONTINUOUS, CAMERA_EVENT; video and/or JPEG, at least one enabled when armed; persistent per-camera selection, stop/reconfigure/re-arm explicitly. |
| FR-27 | Camera event fidelity | Follow camera-origin event topics and enabled detections; default all verified detection topics; distinguish triggers from status/sync messages; camera settings read-only unless explicitly authorized. |
| FR-28 | Event health and history | ARMED_IDLE is not RECORDING; show event source, last event, source health, lost coverage, event clips and snapshots, exact-history availability; distinguish quiet time from unknown coverage. |
| FR-29 | Brand-neutral onboarding | Manual RTSP plus optional ONVIF service URL; capability probe independent of brand; Imou/Meari profiles are convenience presets not hardcoded protocol assumptions. |

Normative details: docs/14_EVENT_MULTI_CAMERA.md. Default CONTINUOUS video on, JPEG off; event mode opt-in only. Event recordings are locally generated clips from camera triggers, not necessarily byte-identical to vendor clips; exact import optional. P0 accepts explicit unsupported event capability on a particular camera, but requires successful end-to-end camera-origin event recording on at least one real supported camera plus tests of both owner cameras. If neither exposes events, P0 event hardware gate is BLOCKED, not PASS.

## 10. v1.4 wireless-first router-independent requirements
| ID | Priority | Requirement |
|---|---|---|
| FR-30 | P0 | Per-camera AUTO, WIFI_LAN or PHONE_HOTSPOT (user-managed). AUTO chooses an authorized reachable path when arming; no automatic alternate-path failover. Display actual transport. ETHERNET reserved for P2. |
| FR-31 | P2 | Direct USB Ethernet to one compatible powered RJ45 camera, main router off; supported addressing, video/JPEG and native events where exposed. |
| FR-32 | P2 | Switched Ethernet, two compatible cameras, independent switch power and supported addressing. |
| FR-33 | P0 | User-managed secure Android hotspot: cameras provisioned to phone, router physically off, mobile data off; one and two real cameras recording independently; no app-controlled hotspot required. |
| FR-34 | P0 | Guided Wi-Fi/hotspot setup, addressing and separate stream/event/recording health; clear diagnostics and unsupported states. No mandatory adapter or forced system changes. |
| FR-35 | P1 | Opt-in automatic failover among preconfigured, identity-verified supported paths, initially Wi-Fi/hotspot; preserve mode and log gaps. |
| FR-36 | P2 | Mixed Ethernet/Wi-Fi or hotspot operation, verified independent routing. |
| FR-37 | P1 | App-controlled LocalOnlyHotspot via public APIs, user initiated, tested credential lifecycle and camera reassociation. |

P0 gate: FR-30/33/34 and NET-01,05–12,17 in docs/07 (plus earlier OFF/EV/MC and media gates). P1 NET-15/16/18; P2 NET-02–04/13/14. Default WIFI_LAN or migrated AUTO; failover disabled. No wired purchases, code or physical tests needed for MVP. P1/P2 only with separate owner approval; missing P0 capability is BLOCKED, not PASS. No lossless switching guarantee.

## v1.5 P0 requirements (supersede weaker NFR-06/08 wording)
| ID | Priority | Requirement | Acceptance |
|---|---|---|---|
| FR-38 | P0 | Lightweight UI; foreground-only Home live grid by default, static Camera List option, paged camera-scoped media library | UI-01–05 and PERF-01/02/03/06; all existing P0 controls preserved; ADR-027 overrides the earlier list default |
| FR-39 | P0 | Both continuous and camera-event capture (video/JPEG) independent of UI, including lock and recents swipe | BG-01–12; real media across transitions, no duplicate workers; explicit OS Stop honored |
| NFR-11 | P0 | Measured bounded resource use, no unexplained stable-network coverage loss | PERF-01–06 and 24h/72h gates in docs/16; exceptions require owner-approved evidence-backed ADR |
Targets are proposed, not tested. No change to network priorities or capability gates.

## v1.6 mandatory Home and library requirements
| ID | Priority | Requirement | Acceptance |
|---|---|---|---|
| FR-40 | P0 | Home has user-selectable Live Grid and Camera List, saved locally; default Live Grid; foreground grid displays supported live camera streams; no preview affects recording | UI-06–09, UI-13, PERF-07 |
| FR-41 | P0 | Separate video, snapshot and event libraries per camera; camera selector before media, visible camera name, no mixed media views; camera-scoped filters/actions and offline browsing | UI-10–12, existing OFF-05 |
Both modes preserve per-camera recording controls and truthful native status. Grid resource limits are capability-gated, not permission to omit grid UI. See docs/17. No changes to recording modes, network priorities or background requirements.
