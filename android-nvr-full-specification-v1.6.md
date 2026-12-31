# A-NVR — Complete specification v1.6
**Owner amendment (29 December 2026):** docs/18_WIFI_ONLY_SCOPE.md supersedes manual-hotspot P0 priorities in this compiled baseline. Existing Wi-Fi LAN remains P0; manual hotspot is future work.

## File: .gitignore

.env
.env.*
!.env.example
local-test-recordings/
*.mkv
*.mp4
*.jpg.part
*.mkv.part
*.jks
*.keystore
key.properties
local.properties
.dart_tool/
build/
.gradle/

---

## File: AGENTS.md

# Agent instructions — A-NVR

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

---

## File: README.md

# A-NVR — Codex project specification
Version 1.6 · 26 December 2026 · Planning baseline (not implemented)

Project name and future Android app display name: **A-NVR**.

Build a local-first Android NVR for owner-authorized Imou Ranger 2, Meari S1 Plus and other compatible RTSP cameras. The recorder is independent of the Flutter UI and stores rolling video and JPEG snapshots on the phone. No cloud, backend, camera SD card or paid service is required for LAN operation.

## Start here
1. Extract this package into the root of an empty Git repository. Keep `AGENTS.md` at the root.
2. Open the repository in Codex; start with `prompts/00_MASTER_PROMPT.md`. Request **Phase 0 only** first. Do not paste all documentation into every turn.
3. Set up Android Studio, SDK/NDK and Flutter stable on the development machine. Follow `docs/08_BUILD_RELEASE.md`.
4. Test the real camera with the probe procedure. Do not commit its IP/password or household footage.
5. Use the phase prompts and gate results to advance incrementally. The documents are specifications, not working application code.

## Reading order
| File | Purpose |
|---|---|
| AGENTS.md | Persistent Codex operating rules |
| docs/01_PRD.md | Product scope and acceptance criteria |
| docs/02_TRD.md | Technical architecture and media implementation |
| docs/03_ANDROID_RELIABILITY.md | Service lifecycle, failure recovery, permissions |
| docs/04_DATA_AND_BRIDGE.md | Room schema, service APIs, platform channel contracts |
| docs/05_UX_DESIGN.md | Screen specifications and interaction states |
| docs/06_SECURITY_PRIVACY.md | Threat model, permissions, data handling |
| docs/07_TEST_PLAN.md | Test cases, acceptance targets, physical-device gates |
| docs/08_BUILD_RELEASE.md | Build, reproducibility, CI and release |
| docs/09_ROADMAP_ADR.md | Phases, risk register and architecture decisions |
| docs/10_CAMERA_COMPATIBILITY.md | Imou setup, RTSP probing, codec matrix |
| docs/11_OPERATIONS.md | Troubleshooting, recovery, daily operation |
| docs/13_OFFLINE_RECORDING.md | Offline LAN recording, recovery, optional edge sync and acceptance tests |
| docs/14_EVENT_MULTI_CAMERA.md | Normative camera event recording, capability adapters and concurrent operation |
| docs/15_NETWORK_TRANSPORTS.md | Wireless-first networking, hotspot and deferred wired options |
| docs/16_LIGHTWEIGHT_BACKGROUND.md | Performance and independent background lifecycle |
| docs/17_HOME_AND_CAMERA_LIBRARY.md | Selectable live grid/list and isolated camera media libraries |
| docs/12_REFERENCES.md | Primary documentation links |
| contracts/bridge-v1.schema.json | Machine-readable response/event envelope examples and validation |
| prompts/00_MASTER_PROMPT.md | Initial Codex instruction |
| prompts/01_PHASE_PROMPTS.md | Reusable milestone prompts |
| docs/STATUS.md | Initial project status; Codex maintains this |

## Fixed starting assumptions
Android-only; Flutter + Kotlin + native FFmpeg libraries via JNI; multi-camera MVP (two concurrent cameras on validated hardware); H.264 target, HEVC best-effort only after probing; recording to Matroska (MKV) with original compressed video; audio opt-in; JPEG snapshots on demand or interval (default off); foreground service with user-visible notification; app-specific files; LAN only by default. Android 17/API 37 compatibility is a target, with minSdk 26 proposed and SDK/toolchain availability verified at implementation time. Test on the Pixel 7 and optionally the Moto G32. Exact camera firmware, codecs, bitrate, concurrent session limit, and unattended background behavior must be measured. No guarantee of 24/7 recording under force-stop, OS termination, network loss, overheating or power failure.

## v1.1 offline contract
No WAN, cloud, DNS, account or validated internet network is required for provisioned LAN recording, JPEG capture and local playback. Physical camera-to-phone reachability remains required. Phase 0 verifies no-WAN operation and probes historical replay separately. Optional, opt-in edge backfill is Phase 5 only; unsupported or failed SD storage never blocks MVP. Read `docs/13_OFFLINE_RECORDING.md` in addition to the baseline documents.


## v1.2 scope
Per-camera OFF / CONTINUOUS / CAMERA_EVENT modes, native camera events only, video and/or JPEG, two simultaneous cameras as P0 acceptance target. Read docs/14_EVENT_MULTI_CAMERA.md before implementation. A camera with RTSP but no accessible local events supports continuous recording only; no silent substitution. Exact event clip import remains conditional on verified history access. v1.1 offline contract remains mandatory. Phase 0 first; all hardware capabilities untested.

## v1.4 wireless-first scope (current)
P0: existing Wi-Fi LAN (including no WAN) and user-managed Android phone hotspot, with one and two cameras tested. P1: app-controlled LocalOnlyHotspot and opt-in automatic failover. P2: direct USB Ethernet, switched Ethernet and mixed wired/wireless operation; no hardware purchase or wired test is a P0 prerequisite. All modes remain capability-gated; no automatic camera association or gap-free guarantee.
Read docs/15_NETWORK_TRANSPORTS.md. Start with the normal Wi-Fi and manual hotspot tests using both real cameras. Use Android Settings to enable a secure 2.4 GHz hotspot, configure cameras via supported vendor setup, and verify actual host-to-client RTSP and event access with the router and mobile data off. Camera provisioning may require another phone or internet initially. The app must not depend on hotspot automation for MVP. If hotspot fails, document the blocker; do not buy or implement wired hardware unless the owner separately approves. Phase 0 remains first. Prior offline, multi-camera and camera-native event requirements remain mandatory.

## v1.5 lightweight and background requirements
Read `docs/16_LIGHTWEIGHT_BACKGROUND.md` before Phase 0–4. Lightweight UI and independent background continuous/event capture (including snapshots) are P0 release gates. Normal Wi-Fi and manual hotspot remain P0, app hotspot/failover P1, wired P2. Background means Activity closed or screen locked, not explicit Android Stop/force-stop. Proposed performance budgets require real profile/release measurements. No app has been built or tested yet.

## v1.6 Home and camera libraries (current)
P0: Home provides persistent Camera List (default) and Live Grid modes, selectable by the user. Only visible foreground live tiles may decode; recording always takes priority. Recordings, Snapshots and camera-event history must open a camera first, never a mixed-camera feed. Both modes and per-camera browsing work without WAN. Read docs/17_HOME_AND_CAMERA_LIBRARY.md; it supersedes the v1.5 blanket prohibition on dashboard live previews. Other background, recording and network priorities unchanged.

---

## File: contracts/bridge-v1.schema.json

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "title": "A-NVR bridge v1 logical envelopes",
  "oneOf": [
    {
      "$ref": "#/$defs/request"
    },
    {
      "$ref": "#/$defs/success"
    },
    {
      "$ref": "#/$defs/failure"
    },
    {
      "$ref": "#/$defs/event"
    }
  ],
  "$defs": {
    "request": {
      "type": "object",
      "properties": {
        "v": {
          "const": 1
        },
        "requestId": {
          "type": "string",
          "minLength": 1
        },
        "args": {
          "type": "object"
        }
      },
      "required": [
        "v",
        "requestId",
        "args"
      ],
      "additionalProperties": false
    },
    "success": {
      "type": "object",
      "properties": {
        "v": {
          "const": 1
        },
        "requestId": {
          "type": "string",
          "minLength": 1
        },
        "ok": {
          "const": true
        },
        "data": {
          "type": "object"
        }
      },
      "required": [
        "v",
        "requestId",
        "ok",
        "data"
      ],
      "additionalProperties": false
    },
    "failure": {
      "type": "object",
      "properties": {
        "v": {
          "const": 1
        },
        "requestId": {
          "type": "string",
          "minLength": 1
        },
        "ok": {
          "const": false
        },
        "error": {
          "type": "object",
          "properties": {
            "code": {
              "type": "string",
              "minLength": 1
            },
            "message": {
              "type": "string",
              "minLength": 1
            },
            "retryable": {
              "type": "boolean"
            }
          },
          "required": [
            "code",
            "message",
            "retryable"
          ],
          "additionalProperties": false
        }
      },
      "required": [
        "v",
        "requestId",
        "ok",
        "error"
      ],
      "additionalProperties": false
    },
    "event": {
      "type": "object",
      "properties": {
        "v": {
          "const": 1
        },
        "generationId": {
          "type": "string",
          "minLength": 1
        },
        "seq": {
          "type": "integer",
          "minimum": 0
        },
        "type": {
          "enum": [
            "recorder.state",
            "recorder.health",
            "segment.completed",
            "snapshot.completed",
            "gap.changed",
            "storage.changed",
            "operation.completed",
            "permission.changed",
            "diagnostics.warning",
            "camera.capability",
            "camera.event",
            "episode.changed",
            "event.health",
            "network.paths",
            "network.route",
            "network.failover",
            "hotspot.state"
          ]
        },
        "utcMs": {
          "type": "integer"
        },
        "cameraId": {
          "type": [
            "string",
            "null"
          ]
        },
        "data": {
          "type": "object"
        }
      },
      "required": [
        "v",
        "generationId",
        "seq",
        "type",
        "utcMs",
        "data"
      ],
      "additionalProperties": false,
      "allOf": [
        {
          "if": {
            "properties": {
              "type": {
                "enum": [
                  "network.route",
                  "network.failover"
                ]
              }
            },
            "required": [
              "type"
            ]
          },
          "then": {
            "required": [
              "cameraId"
            ],
            "properties": {
              "cameraId": {
                "type": "string",
                "minLength": 1
              }
            }
          }
        },
        {
          "if": {
            "properties": {
              "type": {
                "const": "network.route"
              }
            },
            "required": [
              "type"
            ]
          },
          "then": {
            "properties": {
              "data": {
                "$ref": "#/$defs/routeStateData"
              }
            }
          }
        }
      ]
    },
    "networkPolicy": {
      "type": "object",
      "properties": {
        "cameraId": {
          "type": "string",
          "minLength": 1
        },
        "mode": {
          "enum": [
            "AUTO",
            "WIFI_LAN",
            "ETHERNET",
            "PHONE_HOTSPOT"
          ]
        },
        "primaryRouteId": {
          "type": [
            "string",
            "null"
          ]
        },
        "failoverEnabled": {
          "type": "boolean"
        }
      },
      "required": [
        "cameraId",
        "mode",
        "primaryRouteId",
        "failoverEnabled"
      ],
      "additionalProperties": false,
      "description": "v1.4: AUTO/WIFI_LAN/manual PHONE_HOTSPOT P0; ETHERNET P2; failoverEnabled true P1. Semantic capability checks required; enum is not proof of support."
    },
    "networkPath": {
      "type": "object",
      "properties": {
        "pathId": {
          "type": "string",
          "minLength": 1
        },
        "transport": {
          "enum": [
            "WIFI_LAN",
            "ETHERNET",
            "PHONE_HOTSPOT"
          ]
        },
        "topologyHint": {
          "enum": [
            "DIRECT",
            "SWITCH",
            "UNKNOWN"
          ]
        },
        "addressingStatus": {
          "enum": [
            "READY",
            "REQUIRED",
            "UNKNOWN"
          ]
        },
        "wanStatus": {
          "enum": [
            "AVAILABLE",
            "UNAVAILABLE",
            "UNKNOWN"
          ]
        },
        "state": {
          "enum": [
            "UNAVAILABLE",
            "ADDRESSING_REQUIRED",
            "PROBING",
            "READY",
            "LOST",
            "UNSUPPORTED",
            "NEEDS_PERMISSION",
            "IDENTITY_MISMATCH"
          ]
        },
        "hotspotOwner": {
          "enum": [
            "USER_MANAGED",
            "APP_MANAGED",
            "UNKNOWN"
          ],
          "description": "Optional for PHONE_HOTSPOT. APP_MANAGED reserved P1."
        }
      },
      "required": [
        "pathId",
        "transport",
        "topologyHint",
        "addressingStatus",
        "wanStatus",
        "state"
      ],
      "additionalProperties": false,
      "description": "P0 wireless paths only; Ethernet reserved P2."
    },
    "routeStateData": {
      "type": "object",
      "properties": {
        "routeId": {
          "type": [
            "string",
            "null"
          ]
        },
        "transport": {
          "enum": [
            "WIFI_LAN",
            "ETHERNET",
            "PHONE_HOTSPOT",
            null
          ]
        },
        "state": {
          "enum": [
            "UNAVAILABLE",
            "ADDRESSING_REQUIRED",
            "PROBING",
            "READY",
            "LOST",
            "UNSUPPORTED",
            "NEEDS_PERMISSION",
            "IDENTITY_MISMATCH"
          ]
        },
        "reason": {
          "type": [
            "string",
            "null"
          ]
        }
      },
      "required": [
        "routeId",
        "transport",
        "state",
        "reason"
      ],
      "additionalProperties": false
    }
  }
}
```

---

## File: docs/01_PRD.md

# PRD — A-NVR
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
| FR-38 | P0 | Lightweight UI; default static camera list, user-selected foreground live grid, paged camera-scoped media library | UI-01–05 and PERF-01/02/03/06; all existing P0 controls preserved |
| FR-39 | P0 | Both continuous and camera-event capture (video/JPEG) independent of UI, including lock and recents swipe | BG-01–12; real media across transitions, no duplicate workers; explicit OS Stop honored |
| NFR-11 | P0 | Measured bounded resource use, no unexplained stable-network coverage loss | PERF-01–06 and 24h/72h gates in docs/16; exceptions require owner-approved evidence-backed ADR |
Targets are proposed, not tested. No change to network priorities or capability gates.

## v1.6 mandatory Home and library requirements
| ID | Priority | Requirement | Acceptance |
|---|---|---|---|
| FR-40 | P0 | Home has user-selectable Camera List and Live Grid, saved locally; default List; foreground grid displays supported live camera streams; no preview affects recording | UI-06–09, UI-13, PERF-07 |
| FR-41 | P0 | Separate video, snapshot and event libraries per camera; camera selector before media, visible camera name, no mixed media views; camera-scoped filters/actions and offline browsing | UI-10–12, existing OFF-05 |
Both modes preserve per-camera recording controls and truthful native status. Grid resource limits are capability-gated, not permission to omit grid UI. See docs/17. No changes to recording modes, network priorities or background requirements.

---

## File: docs/02_TRD.md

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

---

## File: docs/03_ANDROID_RELIABILITY.md

# Android background recording and recovery

## Service model
Use `RecordingService : Service` with `android:exported="false"`, `android:stopWithTask="false"`, candidate `android:foregroundServiceType="connectedDevice"` for ongoing interaction with an external network camera. Confirm applicability and permissions against current Android documentation and distribution policy before release; not a workaround for another service type. Declare INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE and FOREGROUND_SERVICE_CONNECTED_DEVICE where required; satisfy the connected-device prerequisite through a legitimate network permission/use (e.g. CHANGE_WIFI_MULTICAST_STATE for implemented ONVIF discovery, or CHANGE_NETWORK_STATE for actual network selection). Do not add permissions merely to bypass service requirements. Phase 0 must demonstrate a legitimate qualifying implementation, or block continuous recording release and document alternatives. No camera/mic foreground service for remote stream. Do not use dataSync/mediaProcessing for ongoing 24-hour capture: Android applies time limits to these service types. See references.

Start from a visible Activity after explicit Start action and permission checks. Promote immediately with ServiceCompat.startForeground, notification channel, valid type, before heavy work. Handle ForegroundServiceStartNotAllowedException/SecurityException and report user action needed. Ongoing notification (camera name/state, elapsed time, storage warning, Open/Stop); explicit immutable PendingIntents, unique request codes; no secrets. On API 33+ request POST_NOTIFICATIONS; if denied, explain visibility and task-manager behavior; for MVP require grant before starting as a product choice. API 37 target needs ACCESS_LOCAL_NETWORK runtime grant for direct LAN connections, including native TCP; request on user action, no broad scan before grant. Android 16 opt-in restriction test. Test revocation while recording and require explicit regrant. Use no MANAGE_EXTERNAL_STORAGE.

## State machine
Persist `desiredRecording` (true only after explicit start), `sessionId`, `lastCheckpointUtc`, `lastDurableEndUtc`, last error and restart policy. Distinguish desired state from actual runtime.
```
IDLE -> CONNECTING -> WAIT_KEYFRAME -> RECORDING
RECORDING -> RECONNECT_WAIT -> CONNECTING
CONNECTING/WAIT_KEYFRAME -> RECONNECT_WAIT (transient)
any active -> PAUSED_STORAGE / NEEDS_PERMISSION / AUTH_FAILED / UNSUPPORTED / FAILED
any active -> STOPPING -> IDLE
process death -> INTERRUPTED (inferred at next launch/restart)
```
Stop clears desired flag transactionally before cancellation and finalization. Errors requiring correction do not spin; user explicitly retries after correction. State includes per-camera worker generation; drop stale callbacks. A `RECORDING` badge requires recent video and successful write, not a service alone. During segment switch or brief interruption show actual phase.

## Lifecycle behavior
| Event | Required behavior |
|---|---|
| UI disposed, Activity recreated, task swipe | Recorder unaffected under normal supported OS behavior; detach view/preview only |
| Screen lock/Doze | FGS and bounded partial wake lock; monitor packets; no guarantee OS/network will remain available; test physical device |
| Wi-Fi loss/camera reboot | Close current valid segment, open gap, await connectivity, retry; no camera SD dependency |
| Wi-Fi without internet | Use route to selected LAN, not NET_CAPABILITY_VALIDATED as a prerequisite; avoid routing through cellular by mistake |
| System process kill | If eligible START_STICKY restart, inspect desired state and exit history, reconcile, restart safely; cannot guarantee timing or restart |
| User task-manager Stop / force-stop | Honor stop, no watchdog re-launch; detect REASON_USER_REQUESTED when available; clear desire/require explicit restart if ambiguous; no jobs/alarms bypass |
| Reboot | P1 opt-in after unlock, verify permitted FGS launch and prior stop; otherwise notification/manual launch; no direct-boot credential workaround |
| App update | Reconcile next permitted start; no promise uninterrupted service |
| Low storage | Finalize or quarantine, release active lease, pause, alert; manual resume after space restored MVP |
| Thermal critical / battery critical | Warn, drop optional snapshot/preview first; stop safely at critical OS threshold; no ignore thermal protections |

## Network, locks, watchdog
Use ConnectivityManager callbacks with lifecycle unregister; select reachable user-approved LAN/VPN routes, native socket binding only if tested using NDK network APIs; avoid globally binding process if possible. Never switch to arbitrary cellular/public endpoint. For native timeout use monotonic deadline plus atomic cancel in AVIOInterruptCB, test open/read/close. Track last valid video packet and last successful disk write independently (e.g. 10 s threshold, validated per stream). If write stalls while video arrives, classify storage failure, not network. A service-owned watchdog observes heartbeat every 2–5 s; no concurrent frees, no duplicate native sessions. Partial wake lock held only during active work, released on pause/stop/error; optional Wi-Fi lock only if measured necessary and supported; document battery cost. Do not request battery exemption automatically; guide user to settings if tests indicate need and policy permits. Avoid periodic exact alarms.

## Gap model and restart rules
Gap starts when last successfully persisted media ends (provisional while active); on recovery reconcile actual recovered duration and finalize gap to next segment start. Process death can be detected using persisted checkpoint/unfinished rows; use last durable media rather than assuming entire interval was captured. Clock adjustments mark uncertainty. Show requested recording vs actual coverage. `ApplicationExitInfo` is best effort and not a definitive cause on all devices; if unclear after interruption require user restart, not stealth restart. Resume on boot disabled by default. Never store footage before user permission/intent.

## Offline LAN routing
Track WAN validation, network route and actual camera packet health separately; unvalidated Wi-Fi may be the correct network. Observe Wi-Fi callbacks without a VALIDATED requirement, select a user-approved route and prove native socket routing on the target device. Wi-Fi no-internet prompts are user-controlled; do not override system preferences. No new foreground service starts solely for history sync after force-stop/boot; only permitted user-visible actions or active authorized service. History work cancels on Stop; no indefinite wake locks or background start tricks. See offline specification.


## v1.2 armed sessions
Service foreground eligibility must also cover ongoing camera event subscriptions while no clip is being written. Verify on real Android builds; no fake active-recording notification. Maintain aggregate notification (armed/recording/offline counts) and camera-specific states; service remains until last camera stopped. Wake lock justified by active monitoring/transport, bounded by explicit intent and released on final stop. Stop one cancels its event subscription, buffer, retry and writer only; stop all cancels every session. Reboot opt-in (P1) restores individual intent/mode only where allowed. Test 24h quiet event listener screen-off and simultaneous cameras. Network callbacks may affect several workers but reconnect independently with jitter; no global route rebinding that breaks another camera.

## v1.4 connection lifecycle
P0: listen for supported Wi-Fi/route changes and poll bounded endpoint/packet health; manual hotspot is OS/user-owned, its lifetime independent of the app. Do not assume tethered client routes are app-visible Networks. Guide users to disable hotspot auto-shutdown if supported and keep the phone charged; test screen-off, thermal and reconnect behavior. Invalidate route generation on address/interface change, cancel blocked native I/O and release only affected camera resources. Event feed loss opens unknown coverage; continuous opens media gap. Honor explicit stop/force-stop and permission denial. P1 app-controlled LocalOnlyHotspot reservation belongs to service, not Activity; no unauthorized restart. P2 USB detach and switch outage handled only if wired transport implemented. No background policy bypass.

## v1.5 background acceptance
Started foreground service remains alive with zero bound UI clients; onTaskRemoved and Activity.onDestroy must not issue Stop or clear desired intent. Release UI player/timers independently. Validate continuous and event-armed states separately with screen locked, recents swipe, quiet >6h then event, and manual hotspot with WAN off. Monitor actual packets/writes/events rather than service liveness. Test Doze and normal screen lock separately, document device battery settings, release locks on final stop. Honor explicit system Stop/force-stop; no restart bypass. See docs/16 and BG tests.

---

## File: docs/04_DATA_AND_BRIDGE.md

# Data model and platform bridge v1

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
Existing listMedia/listGaps and event query methods require nonempty cameraId; missing/unknown id or wrong-kind cursor returns stable validation error (no wildcard/null/all). Cursor encodes cameraId, kind, date bounds, filters, ordering and last key; reject reuse under another scope. All detail/playback/pin/delete/export/bulk actions require cameraId and mediaId(s); native verifies each row belongs to cameraId before lease, file IO or mutation, and rejects entire cross-camera batch. Preserve camera UUIDs on rename/reconnect; retained media for removed cameras must remain under a distinct archived camera entry or be explicitly deleted with confirmation, never reassign automatically. Flutter provider keys include cameraId, kind and filters; cancel and generation-check asynchronous results when switching; no cache keyed solely by date/index. Native platform view creation uses cameraId for LIVE and both cameraId/mediaId for PLAYBACK. Preview status is separate from recorder status. Home preference HOME_LIST/HOME_LIVE_GRID stored in local UI preferences (default HOME_LIST); no recorder policy mutation; no wire envelope version change. Add method-level typed DTO tests for required scope and wrong-camera rejection. Global storage totals remain allowed; all UI media queries scoped. Existing generic bridge JSON schema covers envelopes, not method-specific args; enforce these in typed adapters and tests.

---

## File: docs/05_UX_DESIGN.md

# UX and screen specifications

Material 3, dark/light/system, English initially, localization-ready Bengali. No ads, login or cloud onboarding. Show exact recording state in text and icon, accessible contrast, 48dp controls, TalkBack descriptions. Avoid red/green-only states. Navigation: Dashboard | Recordings | Snapshots | Settings; live and camera details via dashboard. Preserve filters when navigating; clear sensitive fields after save. Native permission prompts only in context.

## Screen inventory
| Screen | Content and actions | Empty/error states |
|---|---|---|
| Welcome | Explain local storage, LAN, visible notification, uninstall loss, limitations; Add camera | No camera -> add; no permission -> explain |
| Camera setup | Name, host, port 554, profile/path, username, obscured password, Test, Save; manual entry always available | Auth, timeout, unsupported codec, LAN denied each with corrective action |
| Test result | actual codec, dimensions, audio support, bitrate estimate, concurrent preview capability unknown/tested, latency | Unknown values shown unknown, not zero |
| Dashboard | Camera card, recording state, start/stop, live, last packet/file, gap status, disk progress, retention estimate | Idle vs offline vs paused distinction, no false recording badge |
| Live | Native video surface, mute, fullscreen, snapshot, status overlay, back | Preview unavailable while recording -> explain, recording continues |
| Recordings | Date picker, timeline with coverage/gaps, list segment duration/size/recovered badge, filters, pin | No recordings vs gaps vs unavailable volume |
| Playback | Play/pause, seek within file, next/previous, timestamp, share/export, pin, delete | Corrupt/unsupported -> diagnostics/export option; no playback of active file |
| Snapshots | Date-filtered lazy grid, detail zoom, pin, share, delete | No snapshots -> enable interval/manual capture |
| Storage | Quota, free/reserved/owned/pinned/reclaimable, retention, delete oldest eligible preview, export warning | Quota blocked by pinned media -> user selects remediation |
| Settings | Camera management, segment interval, audio, snapshot policy, permissions, notification, theme, language readiness | Active setting changes that require stop show explicit instruction |
| Diagnostics | Last errors, state history, gaps, bitrate, reconnect count, export sanitized log | No raw RTSP URLs or footage, consent before sharing |

## Dashboard wireframe (functional, not final visual asset)
```
A-NVR                             Settings
Living room camera
● Recording                       00:32:17
Last video received: 1 sec ago
Last saved clip: 20:04:00
[ Live view ]                     [ Stop ]
Storage:  8.2 / 20 GiB
Estimated remaining:  ~13 hours (measured bitrate)
Today:  [coverage] [gap] [coverage]
[ Recordings ] [ Snapshots ] [ Diagnostics ]
```
Use actual values, never sample values in production. Notification states: Connecting / Recording / Reconnecting / Storage paused / Action required. Start action confirms chosen camera and policy, not every segment. Stop is immediate, UI shows finalizing and result; no misleading promise of saved partial. Protect/delete actions distinct; destructive confirmation names count and bytes; pinned deletion requires extra explicit consent. Export explains app-specific media removed on uninstall and format compatibility. Show recording in progress even with preview closed. On permission denial, no repeated automatic prompting. On app reopen, loading state until authoritative native snapshot, not cached green state.

## Offline UX
Dashboard: separate “Recording locally · No internet” (healthy packets/writes) from “Camera unreachable · Reconnecting” (gap), and “Storage paused”. Offline mode is not a toggle required for recording. Local timeline works in airplane mode. Show original live, recovered from camera, imported, uncertain-time, and missing intervals distinctly with text labels; show verified uncovered duration. Optional camera History Sync settings: capability check, unsupported reason, enable/disable, lookback and queue status, manual retry/cancel, no SD formatting action. No false success from a downloaded but invalid clip.


## v1.2 screens and states
Dashboard: selectable camera list/live grid of all cameras with independent mode, status, camera reachability, event health, media health, per-camera Start/Stop and global Stop all confirmation. Camera setup: manual generic RTSP, optional ONVIF service URL, Imou/Meari convenience presets, capability probe and detected event topics. Never label unknown events supported. Camera settings: OFF / CONTINUOUS / CAMERA_EVENT radio; independent Video and Images switches; event source fixed to Camera, topics default all verified, pre/post-roll default zero, pulse duration explained, optional interval snapshots only during active event; stop-and-apply flow. Unsupported event mode disabled with reason and re-probe button; no auto switch. Event library filters camera/type/date, links media, displays trigger interval vs captured interval, source and exact-replay availability. Timeline colors plus text: recorded, armed quiet, unknown monitoring coverage, capture gap, planned off. ARMED_IDLE = listening, not saving; RECORDING_EVENT = writer active and healthy; image-only = capturing images, never video recording. Distinguish event feed lost from RTSP lost and WAN offline. Storage estimates per camera and total; event estimates based on measured duty cycle, not guaranteed. Notification aggregate with actionable camera detail and Stop all.

## v1.4 network setup screens
P0 camera settings > Connection: Auto / Wi-Fi router / Phone hotspot (manual). Wizard: select connection, explain existing Wi-Fi or open Android settings by user action; choose secure compatible 2.4 GHz hotspot where supported, disable auto-shutdown if available, configure camera via vendor process, enter/discover authorized endpoint, test identity/stream/events, arm. No collection of manual hotspot password; no in-app hotspot start/stop button at P0. Explain that initial setup may need another phone/internet. Show actual route, last packet/write, separate event health and WAN status. Router off with hotspot not joined = unavailable, not recording. Local library remains usable. P1 add app-controlled hotspot controls and optional failover; P2 wired setup direct/switch and mixed routes. Hide or label deferred features unavailable; do not show inert working-looking controls. Dashboard and persistent notification report actual transport; TalkBack and non-color states.

## v1.5 lightweight UI rules
Default static camera list (cached thumbnail optional, timestamp/stale label). User-selected Live Grid shows foreground live tiles; players disposed on leaving/backgrounding or switching to List without stopping recorder. Four existing navigation destinations, no decorative animations/heavy assets; native notification exposes actual state. Use lazy paginated media grids/lists, bounded thumbnail cache, localized text and scoped provider rebuilds. Reopen shows authoritative state, no second worker. Profile on real phones against docs/16 and UI tests.

## v1.6 screen hierarchy
Home toolbar: segmented List / Live Grid control, Add Camera, settings; default List. List shows camera name, actual recording state, media policy, last health and controls Live, Recordings, Images, Start/Stop. Grid shows live tiles with same camera identity and concise state, expand to single-camera live, overflow links to camera-specific media/settings. Empty, reconnecting, unsupported preview and resource-paused tiles use truthful text; not fake live thumbnails. Home layout preference persists; no autoplay in list.
Bottom navigation: Home | Recordings | Images | Settings. Recordings and Images first show a camera selector (names/status/optional counts only, no mixed media thumbnails); after selecting camera show named header, switch-camera action, date and filters, and only that camera’s files. Recordings has timeline and event filter within that camera. Camera card shortcuts open its library directly. Back returns to selector or source screen. Empty camera library never falls back to another camera. Details and actions retain camera scope. See docs/17.

---

## File: docs/06_SECURITY_PRIVACY.md

# Security, privacy and threat model

Scope: authorized owner camera only, user-controlled local storage. Assets: camera credentials, home video/audio, snapshots, IP addresses, timeline and export files. Threats: LAN sniffing, stolen unlocked phone, malicious LAN device/RTSP payload, path traversal, accidental deletion, credential logging, dependency compromise, unintended recording. RTSP may be unencrypted even when credentials use digest; do not imply end-to-end encryption. Use trusted WPA2/WPA3 network or segregated camera LAN with necessary firewall rules. No public port forwarding; P2 VPN only.

| Threat | Required control |
|---|---|
| Credential theft | Android Keystore AES-GCM key; random unique IV, versioned ciphertext in private storage, associated camera ID; key not exportable; no plaintext Room fields/password preferences; clear UI fields; avoid secrets in command args or log output |
| Device backup | Exclude credentials, databases/recordings and sensitive logs from auto backup/device transfer via appropriate rules; document no account recovery; verify key invalidation path |
| Unauthorized access | App-specific files; private service/broadcast receivers except documented system receiver; explicit intents; immutable pending intents; optional P1 biometric viewing gate independent of recorder |
| Media leakage | No gallery auto-publish, uploads, advertising/analytics/crash SDK by default; explicit SAF/share export; limited URI grants; optionally disable sensitive-screen screenshots in P1 |
| Malicious input | Validate host/port, reject userinfo injection, encode credentials once, reject paths escaping storage root, bound media dimensions/buffers/timeouts, sanitize FFmpeg logs before crossing boundary; pin and update dependencies |
| LAN scanning | Manual address P0; discovery only opt-in and bounded to selected LAN P1; do not probe unrelated devices or brute-force credentials |
| Data destruction | Confirmation, retention excludes protected/leased/active, recoverable file protocol, reserve storage, explicit camera deletion semantics |
| Supply chain | Verified FFmpeg source/hash, SBOM, lockfiles, native reproducible build logs, license review, CVE review before release |

No need to request device CAMERA, RECORD_AUDIO, location or broad media/storage permission for core RTSP recording. API 37 local network permission and actual applicable FGS prerequisites required. Audio opt-in only and explain legal/consent obligations; advise user to record only places they are authorized to monitor. Do not attempt covert use, hide notification or bypass user stop. Recordings not separately encrypted at application level in MVP; Android device encryption and app sandbox are baseline, not protection against unlocked/rooted device. P1 encrypted-at-rest media ADR must address random access, recovery and export. Keep credentials accessible for permitted recording while device unlocked/locked after first unlock; no pre-unlock restart requirement. If Keystore invalidated, prompt re-entry. No real household footage in tests or reports; synthetic fixtures only. Diagnostic export redacts URLs, passwords, IPs, usernames, file paths and private names; test special characters, percent-encoded secrets and malformed error strings. No external destination without explicit user choice.

## Offline history boundary
No internet health probe, analytics, sign-in or external DNS service. Only owner-approved camera endpoints. Validate ONVIF-discovered replay URIs against authorized host/route and scheme; block redirects to unrelated hosts and external entity/XML expansion, cap response size/time; use supported authentication without logging tokens. Read-only replay, no SD format/delete/write or vendor private API scraping; no bypass of subscription or authorization. User-imported media via SAF, copy and validate with bounded parsers; never execute content. Apply audio opt-in to new replay/import copies; if audio cannot safely be excluded, refuse and explain.


## Event and multi-camera trust boundary
Authenticate each camera independently; never send credentials to an unverified discovery result or cross-origin redirect. Allow ONVIF service/subscription endpoints only on the authorized camera or explicitly approved LAN endpoint; bounded XML parser with DTD/external entities disabled, size/depth/time limits and no arbitrary callback listeners. No private vendor cloud scraping, notification interception, credential reuse across cameras or hidden fallback. Camera event settings are read-only by default. Keep camera events and video private; no upload; sanitize topic payloads and identifiers before logs. RAM pre-roll is opt-in and never persisted outside a triggered clip; release on stop, outage and mode change.

## v1.4 network security
Wi-Fi and phone hotspot (P0), and optional Ethernet (P2), are not inherently authenticated camera identities. Authorize endpoints per route, verify stable device identity where supported (ONVIF UUID/serial or owner-confirmed paired endpoint and credentials), reject mismatch and ambiguous duplicate IP on different interfaces. Do not trust MAC alone. No open hotspot; use OS-provided secure configuration, do not export credentials to logs/backup. No automatic forwarding, bridging, internet sharing, UPnP, or enabling mobile data. For P0 manual hotspot, do not collect Wi-Fi credentials or change tethering settings automatically; mobile data off for isolated tests. If using future P2 user-managed Ethernet tethering, explain it may share upstream and require mobile data off for isolated test. Native and event requests must enforce same authorized path, validate redirects and advertised URLs. Do not request root/device-owner privilege or silently alter camera network settings. No broad scan by default; scoped discovery only with explicit consent.

## v1.6 camera media isolation
Validate cameraId plus mediaId ownership in native code for list/detail/playback/export/pin/delete; reject stale or cross-camera cursor/action even if UI sends it accidentally. No raw paths from UI, no camera credentials in tile metadata, no preview captures from another camera. Camera labels are display only; UUID scope is authoritative. This is local data isolation, not a claim of multi-user access control.

---

## File: docs/07_TEST_PLAN.md

# QA and acceptance test plan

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
| UI-01 | Profile cold/warm dashboard startup against PERF-01; verify no default RTSP preview session. |
| UI-02 | Profile scroll/navigation with 10k fixture entries, bounded paging/cache and PERF-02. |
| UI-03 | Release PSS budget and 24h/72h leak trend PERF-03/04; repeated preview attach/detach. |
| UI-04 | Ordinary status <=1 Hz, prompt critical state; no UI updates when detached; reopen authoritative snapshot; PERF-05. |
| UI-05 | Measure per-ABI APK size, CPU, battery and thermal across baseline, Wi-Fi and hotspot scenarios; dependency review PERF-06. |
Phase 0 feasibility: BG-03/04/05/07 with actual hardware as available (short preliminary runs are not final passes); Phase 2 native background gate; Phase 3 UI profiling; Phase 4 full matrix/soak. If device/event capability unavailable mark BLOCKED and do not advertise unsupported path.

## v1.6 UI and isolation gates (P0)
| ID | Acceptance test |
|---|---|
| UI-06 | Fresh install opens List with no live sessions; switch to Grid, verify actual two supported live streams, correct labels and persisted choice after restart. |
| UI-07 | Grid/List switch 20 times; navigate to library/settings, background, lock and swipe; verify preview teardown and uninterrupted recording/quiet-event monitoring, same worker/session IDs. |
| UI-08 | Simulate unavailable substream, session/decoder cap and thermal pressure; truthful per-tile placeholder, bounded retries, recording unaffected; verify main fallback only if admitted. |
| UI-09 | Tap tile fullscreen, back, scroll/page with more than two fixtures; no hidden players, duplicate decoder leases or cross-camera frames; muted by default. |
| UI-10 | Seed two cameras with same timestamps and distinct video/JPEG/events; camera selector then each media screen shows only selected camera; no mixed timeline, thumbnails or playback-next. |
| UI-11 | Delay A query, switch to B, deliver A response; no A content in B. Reject A cursor in B and missing/unknown cameraId; verify pagination, date filters and empty states. |
| UI-12 | Attempt cross-camera playback/pin/delete/export and mixed bulk action; reject before file IO; valid scoped actions work offline. Rename/remove-with-retention camera, verify original UUID/archived library and no reassignment. |
| UI-13 | Both Home modes and camera libraries with WAN disconnected on Wi-Fi and manual hotspot; trigger camera-origin event while grid visible, then locked; video/image coverage and independent status verified. |
PERF-07: docs/16 live-grid workload. Phase 3 UI-06–13 on fixtures and physical devices as appropriate; Phase 4 repeat actual camera/network matrix. All new tests NOT RUN at planning time.

---

## File: docs/08_BUILD_RELEASE.md

# Build, CI, dependencies and release

## Development setup (MacBook Air M1 friendly)
Install Flutter stable, Android Studio, SDK platform/build tools, supported JDK for chosen AGP, NDK and CMake. Use arm64 emulator or physical device via USB debugging; confirm `flutter doctor -v`, `flutter --version`, `java -version`, `adb devices`, `./gradlew --version` (inside android). Verify exact stable compatibility matrix before pinning; do not guess latest version numbers. Compile/target API 37 proposed; minSdk 26. If toolchain unavailable, document temporary development target and keep API 37 as release gate; never lower target to evade restrictions. Select JDK/AGP/Gradle/Kotlin/KSP/Room/Media3/NDK compatible versions. Use reproducible dependency lockfiles and checksum verification.

## Native FFmpeg integration
Phase 0: native feasibility spike for open, remux, cancel and MKV playback. Build pinned FFmpeg source with NDK clang toolchain, shared libraries, minimal needed protocol/demux/mux/parser/decoder components. For recording need RTSP/RTP TCP networking (and tested dependencies), Matroska, H.264 parser/decoder for validation/snapshot; audio support as measured; JPEG encoder and scaling; optional HEVC decoder, MP4 muxer P1. Keep build enablement manifest derived from actual configure output. Do not blindly copy flags from a blog. Disable GPL/nonfree dependencies; no libx264 in shipping build (desktop synthetic fixture generator may use it separately); document LGPL compliance. Prefer NDK r28+ when compatible for 16 KB page-size support; verify both ELF LOAD alignment and APK zip alignment according to official Android guide. Build arm64-v8a and x86_64, optional other ABI after demand. Native libs packaged as versioned artifacts generated by checked-in scripts; record commit, SHA256, toolchain, configure command, license, SBOM and build logs. Avoid downloadable executable code at runtime. CMake links versioned shared libraries and thin JNI layer; release symbols separately, not raw private logs. FFmpegKit original is archived; its successor is a candidate only after evaluation, not a required dependency.

## Suggested command sequence (once code exists)
```sh
flutter pub get
flutter analyze
flutter test
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest  # device required
cd ..
flutter build apk --debug
flutter build apk --release --split-per-abi
flutter build appbundle --release  # only if distributing via Play
```
Native build and fixture scripts are deliverables, not present in this documentation package. Add `scripts/ffmpeg/build.sh`, `scripts/fixtures/start.sh`, `scripts/ci/check.sh` during relevant phases; define prerequisites, verify hashes and return nonzero on errors. Synthetic RTSP server e.g. a pinned MediaMTX release plus desktop FFmpeg; generate test pattern/tone, bind to test interface only, use test credentials; no production camera in CI. For Android device on LAN use development machine reachable address, not emulator localhost. CI separate lint/unit, native builds, APK packaging, emulator smoke and manual physical gates. Caching keyed by pinned SDK/NDK/FFmpeg hash. Do not mark physical tests passed in CI.

## Release readiness
- Debug install, reproducible release APK signature, upgrade/migration test, clean install, uninstallation warning and export workflow. Signing key outside Git; use environment/CI secret store; never send keystore to AI.
- License notices and corresponding source/build scripts accessible to recipients, verify FFmpeg actual LGPL/GPL status and codec patent considerations; no blanket legal clearance. Generate SBOM and check CVEs.
- If Play distribution chosen, review latest target SDK, 16 KB alignment, foreground service declarations/use-case justification, data safety and privacy policy, permission requirements. No assumed approval. For personal sideload, retain OS restrictions and signing/security practices; install only trusted APK. Do not publish automatically.
- Release gates: tests T01–T23/T27–T32 applicable P0, physical 24h + 72h evidence, camera matrix, no critical data-loss/security bug, documentation updated. P1 features separately gated.

## v1.4 build and release gates
P0 builds and tests Wi-Fi LAN and manual hotspot only, including local network runtime permission, route verification and device soak. No USB Ethernet hardware, privileged tethering or app-controlled hotspot permission dependency. Reproducible pinned FFmpeg/NDK route integration; any native patch includes source/version/license and tests of actual socket binding/reconnect. P1 app-controlled hotspot and failover require their own permissions and gates; P2 wired/mixed require separate hardware matrix. Release notes list each topology/device/camera as PASS/BLOCKED/UNSUPPORTED/DEFERRED. Do not call untested modes supported. Add current NET gates to CI traceability and physical checklist.

## v1.5 release performance evidence
Use Flutter profile builds on physical devices for UI traces, release per-ABI builds for APK size/PSS/soak. Audit native ABI libraries and asset/dependency size; no new heavy UI library without measured need. Collect PERF and BG reports per docs/16; no release-ready claim while P0 gates blocked. Do not confuse debug memory or emulator timing with device results.

## v1.6 release additions
Include UI-06–13 and PERF-07 evidence in release checklist. Test both Home layouts and per-camera libraries offline; verify preview cleanup and actual video coverage. No claim of dual live preview support without real camera/session/decoder tests. Preserve all v1.5 gates.

---

## File: docs/09_ROADMAP_ADR.md

# Roadmap, architecture decision records and risk register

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

---

## File: docs/10_CAMERA_COMPATIBILITY.md

# Camera setup and compatibility

Imou Ranger 2 is a family of devices, not one verified firmware/codec configuration. Use the known working local RTSP connection; do not depend on camera SD card or cloud API. Main profile common Dahua/Imou-style URL:
```
rtsp://admin:<URL_ENCODED_PASSWORD>@<CAMERA_IP>:554/cam/realmonitor?channel=1&subtype=0
rtsp://admin:<URL_ENCODED_PASSWORD>@<CAMERA_IP>:554/cam/realmonitor?channel=1&subtype=1
```
These are candidate templates, not guaranteed manufacturer-specific endpoints for every variant. Use camera's authorized local/device password (not assume cloud login password). Substream may not work; default main, custom path allowed. Do not reset camera or update firmware simply to test unless user authorizes. Router DHCP reservation recommended for stable address. Camera and phone must be on reachable LAN; guest/client isolation can block access. No public port forwarding. If the password contains @ or other reserved characters, encode userinfo exactly once.

## Desktop feasibility probe
Install trusted desktop FFmpeg/ffprobe (development only). Use a private local terminal, no screen sharing; avoid storing secret URL in shell history. Read URL from prompt into shell variable using `read -rs RTSP_URL` (bash/zsh syntax may vary); shell expansion still passes URL to process args, so other local privileged processes may see it. Never commit output with secret; error output may contain URL, sanitize before sharing. Use a synthetic camera for automated tests.
```sh
ffprobe -v error -rtsp_transport tcp -show_entries stream=index,codec_type,codec_name,width,height,avg_frame_rate,bit_rate -of json "$RTSP_URL"
mkdir -p local-test-recordings
ffmpeg -hide_banner -loglevel warning -rtsp_transport tcp -i "$RTSP_URL" -t 180 -map 0:v:0 -c copy -f segment -segment_time 60 -reset_timestamps 1 local-test-recordings/clip-%03d.mkv
ffprobe -v error -show_format -show_streams local-test-recordings/clip-000.mkv
ffmpeg -v error -i local-test-recordings/clip-000.mkv -f null -
unset RTSP_URL
```
Commands are desktop checks, not Android implementation. Stop if connection hangs; native implementation requires tested deadlines. Ignore local-test-recordings/ in Git. Repeat with authorized audio opt-in and `-map '0:a:0?'` if checking audio; test mux and decoder compatibility. Estimate bitrate over actual 60+ seconds if reported unknown. Validate every segment and note first-frame/seek behavior. Test a second preview session while recording; if recorder fails or camera limits sessions, disable simultaneous preview in P0.

## Compatibility worksheet (fill actual results)
| Item | Target | Actual |
|---|---|---|
| Camera model/firmware | Ranger 2 | NOT TESTED |
| Main RTSP TCP | required | NOT TESTED |
| Sub RTSP TCP | optional | NOT TESTED |
| Codec, resolution, FPS, GOP | H.264 P0; others probe | NOT TESTED |
| Audio | off by default; probe AAC/G.711 etc. | NOT TESTED |
| Average/peak bitrate | measured | NOT TESTED |
| 2 concurrent sessions | optional preview | NOT TESTED |
| LAN no Internet | required | NOT TESTED |
| Camera SD removed/failed | independent recording | NOT TESTED |
| Camera power restart | auto reconnect and gap | NOT TESTED |
| Media3 live/recorded MKV | supported real device | NOT TESTED |
| ONVIF event capability | P0 probe; supported firmware only | NOT TESTED |
| Automatic discovery/PTZ | optional P1 | NOT TESTED |

Never claim a codec is supported merely because FFmpeg demuxes it. Test output container, real device decoding, seeking, AV sync and export separately. If main stream HEVC-only, gate P0 release on tested alternative H.264 configuration or documented extension to HEVC with actual hardware playback support.

## Offline capability probe
Test exact provisioned Ranger 2 firmware with router WAN disconnected and mobile data off, then on (verify local route). Record both RTSP and snapshots; no claim of offline initial provisioning. For optional history probe, check ONVIF conformant product listing and firmware, GetServices/capabilities, search and replay support; test known stored interval using authorized credentials and a healthy SD card. Generic ONVIF and SD slot do not imply Profile G. Never format the SD card automatically. Unsupported history or corrupt card: report unavailable, keep normal RTSP recording. See offline spec.


## v1.2 Meari S1 Plus and generic cameras
Manufacturer lists RTSP, motion/sound and person detection for S1 Plus; public page does not establish local ONVIF event API or event clip download. Some variants are advertised with ONVIF by retailers; exact firmware must be tested. Do not guess Meari URL, port, login or private protocol. Use authorized local settings, ONVIF GetProfiles/GetStreamUri if available, or manually supplied RTSP URL. Probe Imou and Meari separately using the worksheet; record model suffix, firmware, local auth, ONVIF GetServices, GetEventProperties, subscription and actual triggered events (motion/person/sound/pet as available), idle/clear semantics, renew, no-WAN behavior, camera app comparison and SD history capability. A camera may expose a live stream but not camera events. For other brands (e.g. Hikvision, Dahua, Reolink, Tapo) generic standard support is conditional on actual model and firmware, not blanket compatibility. See docs/14_EVENT_MULTI_CAMERA.md. Sources: https://www.meari.com/en/products/S1Plus/ ; https://www.imou.com/eu/product/specs/ranger2 ; https://www.onvif.org/profiles/profile-t/ .

## v1.4 physical interface and topology worksheet
P0 test actual Imou Ranger 2 and Meari S1 Plus firmware over normal Wi-Fi and manually enabled Android hotspot (2.4 GHz where compatible). Record phone OS, hotspot security, camera provisioning/rejoin method, assigned IP, host-to-client reachability, RTSP/JPEG/native events without WAN, dual-stream capacity, screen-off stability. Do not infer event support from RTSP or guess Meari credentials/URL. Initial camera setup may require vendor app/another phone/internet; avoid destructive resets. P1 test app-controlled hotspot separately. P2 only: manufacturer lists Meari RJ45/RTSP; Imou port varies; inspect exact unit, DHCP/static controls, adapter/PD compatibility and wired/switch tests if approved. No wired gate or hardware purchase required for P0. All physical tests NOT RUN.

## v1.5 background matrix
For each verified model/firmware, repeat local stream and camera-native event probes with UI dismissed and screen locked, Wi-Fi WAN off and manual hotspot. Test delayed real event after >6h quiet, JPEG capture and simultaneous peers. Report capability and background result separately; generic RTSP or ONVIF claim does not prove event capability.

## v1.6 live grid compatibility
Probe per-camera low-bitrate substream, main plus preview session limits and two-camera decoder capacity; report actual profile, firmware and route. If substream unavailable, test main preview admission; if unsupported, show tile limitation without interrupting recording. Recording and event support remain separate from preview capability.

---

## File: docs/11_OPERATIONS.md

# Operations, storage sizing and troubleshooting

## Daily use
Connect phone and camera to trusted Wi-Fi, grant LAN/notification permissions, test camera, set quota, start recording, verify last saved clip after one segment. Lock screen; check later that clips really continued. Dedicated phone on stable power and good ventilation recommended for prolonged recording; monitor battery health and heat. Do not rely on a phone alone for critical evidence. Export protected important clips to another trusted destination; pinned files are not backup. Uninstall or clear app data can delete all local recordings.

## Storage estimates
Decimal GB/day = total average Mbps × 10.8 for continuous 24h. Actual quota in GiB (1 GiB = 1,073,741,824 bytes); use measured bitrate including audio and overhead. JPEG storage = count × average JPEG bytes; 60s interval produces 1,440 images/day (e.g. 100 KB each ≈144 MB/day). Examples exclude overhead and reserve:
| Mbps | GB/day | 20 GiB quota approximate duration |
|---:|---:|---:|
| 0.5 | 5.4 | 3.98 days |
| 1 | 10.8 | 1.99 days |
| 2 | 21.6 | 0.99 days |
| 4 | 43.2 | 0.50 days |
No bitrate guarantee for Ranger 2; measure source and available storage. If quota limited, choose verified substream or camera bitrate setting only with explicit user choice; never silently lower original recording quality.

## Troubleshooting
| Symptom | Check and remedy |
|---|---|
| RTSP 401 | Correct device password, username, encode special characters; no brute force; edit credentials while stopped |
| No preview, recorder working | Media3 codec/SDP or concurrent session limit; verify file playback; do not stop recorder automatically |
| Preview works, no clips | Inspect recorder state, last write, storage/permissions, native errors; preview does not prove capture |
| No data after screen off | FGS notification, device battery/thermal restrictions, LAN permission, network route; compare actual clips and gap, rerun test |
| Camera offline after outage | Router DHCP address, camera power, Wi-Fi isolation; wait for bounded retries; manually update address if changed |
| Storage paused | Export/delete unprotected or explicitly selected clips, increase quota safely; keep reserve; resume manually |
| Corrupt latest clip | Preserve previous completed files, reconcile partial, quarantine if invalid; do not overwrite or silently label recovered |
| Reboot or force-stop | App may not restart; reopen, check gap, explicitly start. P1 reboot opt-in only where allowed |
| Keystore invalidated | Re-enter password; never recover from logs or plaintext fallback |

## Incident report template
Local UTC time and timezone; device/OS; camera firmware; last durable clip; state/error; network/permission/thermal/storage status; expected/actual gap; reproducible steps; sanitized diagnostic export; whether restart required. No secrets or household footage unless owner deliberately shares privately. Before escalating to hardware NVR, compare 72h evidence and power/network stability. A hardware NVR or always-on local server may be more reliable if phone OS restrictions block the target.

## Offline use
Leave camera powered and connected to the same reachable Wi-Fi LAN. Disconnecting ISP/WAN alone should not stop recording after setup; if Android prompts about Wi-Fi without internet, choose to stay connected if appropriate. Reserve camera IP on router; disable AP/client isolation for authorized devices. If router fails, a compatible independently powered access point may help after setup; phone hotspot compatibility is not assumed. If camera unreachable, review gaps after reconnection. Optional SD history sync only if supported; never assume missing video is recoverable. Local library works with all radios off.


## v1.2 troubleshooting
If event mode unavailable, re-probe exact firmware with authorized credentials, confirm camera detection enabled in its own settings and verify local event feed. RTSP success or official app push notifications are not proof. If ARMED_IDLE, generate a permitted test event and inspect last event/heartbeat; do not infer outage from silence. If event feed unhealthy, show coverage unknown and attempt bounded recovery; no silent 24h fallback. If one camera fails, inspect its individual route/auth/stream/events without restarting others. If capacity exhausted, stop a camera or lower verified bitrate manually; do not silently reduce resolution. For no-WAN testing, retain LAN and disconnect router WAN only.

## v1.4 router-independent runbook
P0 manual hotspot: keep camera powered; use Android Settings to enable secure 2.4 GHz hotspot where supported, disable auto-off if offered, provision one camera using vendor setup (another phone/internet may be needed initially). Determine assigned IP via supported UI or authorized discovery, verify camera identity, RTSP and event feed, arm. Switch main router physically off and mobile data off; verify playable recording on hotspot host, then repeat with both cameras. Check screen-off, charging and heat. If no route, check camera association, client isolation, IP changes and permissions; do not blindly scan or reset cameras. If hotspot stops, recording pauses and gap is shown; restore manually, then auto reconnect on same approved path. Restore original camera network deliberately. P1 app-managed hotspot and automatic alternate-path failover only after approval. P2 optional Ethernet: powered camera RJ45 -> Cat5e/6 -> Android-compatible USB Ethernet adapter; switch may connect more cameras, but does not supply DHCP. Supported static/DHCP configuration and separate power needed; no wired purchases for MVP. Phone/camera power loss means no new footage on phone.

## v1.5 background troubleshooting
If lock/recents causes a gap, inspect service lifecycle, system exit reason, battery policy, actual local route, event and packet/write counters, and native resource ownership. Distinguish user force-stop/Task Manager Stop from ordinary UI dismissal. Never instruct bypass of explicit stop. If UI sluggish, profile preview lifecycle, list paging, image cache, bridge frequency and native CPU/PSS; no need to keep live view open. See docs/16.

## v1.6 Home and media troubleshooting
Choose List to minimize phone load; select Live Grid for active previews. If a tile pauses due to resources, recordings may still be healthy; inspect native status. Grid releases previews on lock/exit. To find footage choose Recordings or Images, select the correct camera, then date; a camera rename does not move footage. No mixed-camera gallery. Check archived camera entry for retained media after removal.

---

## File: docs/12_REFERENCES.md

# References and verification notes
Checked public documentation on 26 December 2026. Recheck version-sensitive rules at implementation and release; the spec does not certify platform policy or camera firmware compatibility.

- Android foreground service types (connectedDevice definition/prerequisites): https://developer.android.com/develop/background-work/services/fgs/service-types
- Android foreground service timeout (dataSync/mediaProcessing six-hour limits): https://developer.android.com/develop/background-work/services/fgs/timeout
- Android 17 target behavior and local-network permission: https://developer.android.com/about/versions/17/behavior-changes-17
- Android local network permission: https://developer.android.com/privacy-and-security/local-network-permission
- User-initiated FGS stop: https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping
- Android app-specific storage: https://developer.android.com/training/data-storage/app-specific
- Media3 RTSP support: https://developer.android.com/media/media3/exoplayer/rtsp
- Media3 supported formats: https://developer.android.com/media/media3/exoplayer/supported-formats
- FFmpeg protocol documentation: https://www.ffmpeg.org/ffmpeg-protocols.html
- FFmpeg segment/muxer and tool documentation: https://www.ffmpeg.org/ffmpeg-all.html
- FFmpeg licensing: https://www.ffmpeg.org/legal.html
- FFmpegKit archived original: https://github.com/arthenica/ffmpeg-kit
- FFmpegKit Next candidate (not selected): https://github.com/arthenica/ffmpeg-kit-next

Additional implementation references to verify in Phase 0: Android 16 KB page-size guide, Android Keystore, Room migrations, Flutter platform channels, Android SDK/NDK and Flutter/Gradle compatibility docs, Play distribution requirements if relevant. Exact Ranger 2 main/sub endpoints are candidate templates based on common RTSP integration and prior working user setup, not verified on the physical camera in this planning session.

## Offline additions (checked 26 December 2026)
- Imou Ranger 2 product specs: https://www.imou.com/product/specs/Ranger2 — general ONVIF and SD support, not proof of Profile G.
- ONVIF Profile G: https://www.onvif.org/profiles/profile-g/ — edge storage/retrieval.
- ONVIF profiles and conformance: https://www.onvif.org/profiles/ and https://www.onvif.org/conformant-products/ — verify exact firmware.
- Android NetworkCapabilities: https://developer.android.com/reference/android/net/NetworkCapabilities — validation is not equivalent to LAN reachability.
- Android Network: https://developer.android.com/reference/android/net/Network — selected network sockets/resolution; verify native integration.
- NDK networking: https://developer.android.com/ndk/reference/group/networking — verify binding and resolver at Phase 0.


## v1.2 references (manufacturer claims, not hardware test results)
- Meari S1 Plus official product specifications: https://www.meari.com/en/products/S1Plus/
- Imou Ranger 2 official specifications: https://www.imou.com/eu/product/specs/ranger2
- ONVIF Profile T (motion/tamper event support): https://www.onvif.org/profiles/profile-t/
- ONVIF profiles and interoperability: https://www.onvif.org/blog/2023/11/13/how-to-use-onvif-profiles-to-ensure-interoperability/
- ONVIF specifications (Core/event service): https://www.onvif.org/profiles/specifications/
- ONVIF conformant product lookup: https://www.onvif.org/conformant-products/
No exact installed firmware event API verified.

## Network primary references (retained from v1.3; reviewed 26 December 2026)
- Android local-only hotspot: https://developer.android.com/develop/connectivity/wifi/localonlyhotspot and https://developer.android.com/reference/android/net/wifi/WifiManager — reservation, callbacks, permissions, supported configuration varies by API; user may stop it.
- Android NetworkCapabilities: https://developer.android.com/reference/android/net/NetworkCapabilities — Ethernet/Wi-Fi transport distinct from validated internet.
- Android ConnectivityManager: https://developer.android.com/reference/android/net/ConnectivityManager — network-specific sockets and DNS preferred over process-wide binding.
- Android NDK networking: https://developer.android.com/ndk/reference/group/networking — `android_setsocknetwork` and network-specific resolution; requires correct integration into actual socket creation.
- Android TetheringManager: https://developer.android.com/reference/android/net/TetheringManager — capability/API/permission restrictions; no assumption app can configure Ethernet or provide DHCP on all devices.
- Meari S1 Plus: https://www.meari.com/en/products/S1Plus/ — manufacturer lists RJ45 and RTSP, private interface protocol; exact firmware and local event support not verified.
These sources establish APIs and advertised product features, not physical compatibility or successful implementation.

Scope note (v1.4): manual Android hotspot and Wi-Fi routing are P0. LocalOnlyHotspot API is a P1 reference; Ethernet/tethering documentation is retained for P2 only. These sources are not proof of actual hotspot or Ethernet compatibility.

## v1.5 additional official references (reviewed 26 Dec 2026)
- Android services overview: https://developer.android.com/develop/background-work/services
- Android service manifest, stopWithTask: https://developer.android.com/guide/topics/manifest/service-element
- Android user-initiated foreground-service Stop: https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping
- Flutter performance best practices: https://docs.flutter.dev/perf/best-practices
- Flutter integration profiling: https://docs.flutter.dev/cookbook/testing/integration/profiling
- Flutter build modes: https://docs.flutter.dev/testing/build-modes
These document platform behavior, not measured compatibility of owner devices.

---

## File: docs/13_OFFLINE_RECORDING.md

# Offline recording and optional history sync — normative v1.1

## 1. Product contract
P0: continuous live RTSP remux and periodic JPEG while camera and phone have a working local network route, even when ISP/WAN, cloud and mobile data are unavailable. Previously saved library and local settings work without any network. P1 conditional (Phase 5): retrieve genuine historical media from functioning camera edge storage after reconnection, where firmware supports authorized history access. No new footage is possible when camera is unpowered; phone cannot receive live footage without a route, and cannot write when powered off. Offline initial provisioning, hotspot compatibility, zero gaps, SD reliability and history support are not guaranteed. Keep normal recording independent of SD.

| Condition | Required behavior |
|---|---|
| WAN cut; LAN working | Continue current writer, snapshots and local notifications; no reconnect based solely on WAN |
| Unvalidated Wi-Fi; mobile data available | Select correct authorized LAN route; no cellular/public fallback |
| No route / camera power loss | Close valid segment, track gap, wait/retry at capped rate |
| Phone unavailable | Camera may record on functioning SD if preconfigured; no promise |
| LAN returns | Resume live first, then optional edge jobs; unavailable history stays a gap |
| All radios off | Local library and local export still available |

## 2. Native network and lifecycle implementation (P0)
- Separate WAN validation (informational), local network availability, endpoint reachability and durable write health. Do not use ping to a public host, internet reachability plugin, DNS health or cloud API as a recording precondition. Use Android ConnectivityManager callbacks for Wi-Fi/authorized Ethernet/VPN without requiring VALIDATED; initial route discovery must handle unvalidated networks and multiple active networks. Android INTERNET manifest permission still required for sockets despite no WAN; apply LAN runtime permission rules from Android reliability spec.
- Choose user-authorized camera endpoint; support numeric IP and selected-network hostname resolution. Use NDK socket network binding (`android_setsocknetwork`) and selected-network resolver where feasible; prove compatibility with FFmpeg RTSP interleaved TCP and all relevant sockets. A plain Java socket binding does not bind FFmpeg-created sockets. Investigate supported native integration/patch or a narrowly scoped isolated recorder process bound to selected network, with explicit ADR and test of process/preview impact. Avoid globally binding UI app process. Do not use arbitrary public network fallback; if no safe proven path, report route unavailable and block release gate. Do not mistake `NET_CAPABILITY_INTERNET` for local reachability; no cloud dependencies in UI or DB.
- On route changes, retain healthy socket; if route lost or packet timeout, cancel bounded native read, finalize valid prefix, persist gap and reconnect with existing backoff policy. Connection state is based on packets and write health, not preview. Keep last known route metadata redacted. Camera host changes require user edit or verified same-device rediscovery; never silently reconnect to a different camera using saved credentials.
- Android may disconnect Wi-Fi without internet depending on user/device settings; provide guidance rather than manipulating settings. Support user-selected Wi-Fi with no internet. Local notifications do not need push service. Start/stop, service permissions, wake locks and process death behavior remain governed by docs/03. Offline snapshots only when frames actually arrive; record skipped interval count and never make synthetic snapshots.

## 3. Local offline library (P0)
Room queries, timeline, settings, playback and JPEG thumbnails use app storage; local playback does not instantiate RTSP or require LAN permission. Pin/delete/export to local SAF target work without internet. Remote/cloud SAF providers may fail: report destination-specific error. Show truthful camera state even when library is playable. No mandatory login, remote config, license check, external font fetch or analytics. Validate clean installation with locally available APK and no WAN; camera setup may require official provisioning first.

## 4. Optional edge history capability (P1 conditional)
Imou publishes ONVIF and SD support; exact Ranger 2 model/firmware Profile G and recording search/replay remain UNKNOWN. Check authorized ONVIF GetServices/capabilities and conformance listing. Implement an `EdgeHistoryProvider` interface with `probe`, `findCoverage`, `openReplay`, `cancel` and typed errors. ONVIF implementation must verify search/replay services using a known recording (e.g., FindRecordings, GetRecordingSearchResults, EndSearch, GetReplayUri and time-bounded replay as supported). Verify track mapping, UTC interpretation, codec/audio, random access and concurrent stream limits. Do not assume basic FFmpeg live RTSP URL supports historical time ranges; prove exact RTSP replay request and clock-range handling in a spike before coding production support. No proprietary API guessing, paid service bypass, camera config writes or SD formatting. No history provider if support cannot be established. Manual SAF import from user-exported recordings is a separate optional fallback, not equivalent to automatic sync.

## 5. Backfill algorithm and job lifecycle
1. While user-authorized continuous recording active, persist requested interval and actual outage gap based on last durable media. Reconcile partially recovered live segments before scheduling. Reconnection starts live writer first. Wait at least 30s of stable live recording before optional history starts.
2. Only if explicitly enabled, verified provider and healthy edge storage available: intersect unresolved gaps with configured lookback (24h default, max 168h), requested recording intent, and reported camera recording coverage. Do not backfill planned stops automatically. Do not search unrelated intervals or cameras. Jobs are durable, stable-keyed and bounded; default one worker, 512 MiB per run, 5-minute requested chunks, with per-chunk checkpoint. Exact limits are proposed and tunable based on bench; cap scan/results and all I/O deadlines. Prefer earliest eligible footage before camera overwrites it.
3. Query coverage and select correct track. Open time-bounded authorized replay. Preserve original capture UTC and source track; ingest UTC is separate. Derive verified absolute frame interval only from trustworthy replay timestamps/clock anchors, not phone download time or file modification time. If clock drift or timestamp ambiguity prevents reliable mapping, mark UNCERTAIN, keep unresolved gap and allow user review. Handle stream discontinuities/keyframe boundaries with same validation discipline as live. Never claim requested interval as actual captured interval. If audio opt-in is false, omit audio; if unable to do so safely, refuse import.
4. Use independent native mux contexts; remux to local MKV, no live writer interference. Reuse atomic .part/Room reservation/finalization protocol, quota and leases; validate decodable samples and timestamps. Keep immutable original outage and provenance. Reconcile verified interval intersection against gap; subtract union of verified available coverage, do not double count overlap. Do not replace live clips or trim without verified keyframe-safe handling; overlapping history may be stored but display/metrics deduplicate coverage. Cancel duplicate jobs using stable key and persisted committed chunks; on crash reconcile DB/files before retry. Unknown or corrupt data cannot count as verified coverage.
5. Monitor live writer health and disk reserve; stop/pause history on packet/write stall, thermal/battery pressure, session limits, permission or network loss. No parallel replay if camera cannot serve live plus history; default leave gap, offer explicit manual historical retrieval only when user has stopped live recording. Bounded retry with backoff for transient failures, no loop on auth/unsupported/SD unavailable. Stop or disable sync cancels worker; never start service after user force-stop. Resume permitted jobs only in user-authorized context. Retention can delete eligible recovered media by original capture time; show missing/expired coverage accurately, no endless redownload after eviction. Manual user retry can override completed/no-coverage job only within quotas and explicit consent.
6. Report actual result: full verified coverage, partial coverage, unavailable/overwritten SD, unsupported, cancelled, failed or time uncertain. Preserve uncovered gaps. Optional manual import uses user-picked SAF file, validates and remuxes, stores claimed vs verified timestamps and source; do not close gaps on unverified user time alone. No automatic recovery of JPEGs during outage unless explicitly derived from verified recovered video in a future feature (label derived images, never pretend captured live).

## 6. UI and diagnostics
Separate status labels: Recording locally (No internet); Reconnecting (Camera unreachable); Recording paused (Storage/permission); History sync available / unsupported / queued / syncing / partial / failed. Timeline: live footage, verified historical footage, imported or uncertain media, unresolved gaps. Distinguish original outage from available playback coverage. Show last durable end, last packet, job progress bytes, requested interval, verified recovered duration, remaining uncovered duration, retry/cancel. No cloud or remote push notification dependency. Offline capabilities must not expose credentials, full URL, source tokens, footage or household details in diagnostics.

## 7. Testing and gates
OFF-01–06 are mandatory P0 tests (see docs/07). Test actual camera with WAN disconnected at router, mobile data disabled and enabled, screen locked, DHCP changes, no DNS, no SD, camera power and Wi-Fi failure; verify route, files and exact gaps using external timestamps. Repeat no-WAN recording beyond 6h and in soak. Local library in airplane mode. No physical test evidence means NOT RUN. OFF-07–10 gate optional edge feature independently; tests use mock provider only for logic and exact camera/firmware for supported history claims. Test overwritten/corrupt SD, partial intervals, clock uncertainty, overlap, retries, crash reconciliation, live priority, quota, audio privacy, malicious URI/XML. Release P0 even if history unsupported only after all P0 gates pass. See reference links in docs/12.


## v1.2 event-aware offline rules
No-WAN event recording requires a working local camera event feed in addition to RTSP. Test both independently; WAN validation never gates either. A lost event feed creates unknown monitoring coverage even if RTSP is healthy; do not record continuously as fallback. Quiet time is intentional, not a missing recording. In event mode optional historical backfill is restricted to verified camera-event windows, never the entire offline gap; when an event log is unavailable keep unknown coverage rather than import continuous footage. Exact camera clip replay is P1 capability-gated. Per-camera route/reconnect, queue isolation and live-first scheduling apply with multiple cameras; a single unreachable camera cannot block healthy ones.

## v1.4 router-independent offline paths
Main router OFF does not stop recording if camera(s) remain reachable via a user-managed phone hotspot (P0). WAN and mobile data are not required. Actual RTSP and event reachability remain necessary; initial camera provisioning may require internet. App-controlled hotspot and optional failover are P1, wired direct/switch/mixed P2. If no path exists, mark gaps and retry within authorized path. Previous local library and optional edge history behavior unchanged. See docs/15 and P0 NET tests.

## v1.5 background offline gate
Offline recording and camera-event monitoring must remain independent of UI and screen state. Verify WAN-off Wi-Fi and manual hotspot with UI dismissed/locked, actual media and event coverage; no internet validation or UI timers required. See BG-07/08 and docs/16.

## v1.6 offline library navigation
Home List/Grid and camera-specific Recordings, Images and event library require no WAN. Saved camera selector and local metadata work when camera is unreachable; live tiles show actual unavailable state, not fake footage. No mixed-camera media fallback. See docs/17.

---

## File: docs/14_EVENT_MULTI_CAMERA.md

# Camera-native event recording and multi-camera NVR — normative v1.2

## 1. Scope and user intent
P0 must support owner-authorized Imou Ranger 2, Meari S1 Plus and arbitrary compatible IP cameras through generic RTSP and independently verified local event interfaces. Two simultaneous real cameras on a validated phone are the minimum acceptance target, not a promise of unlimited devices. Each saved camera has independent recording intent and settings. Preserve offline-first, no-account, no-cloud requirements and existing file recovery rules. This document overrides older single-camera MVP and optional-motion scope. A camera's own detections are authoritative; phone-based detection is out of scope. A camera's official app event list may include cloud-only, filtered, delayed or differently grouped events. Never claim exact parity until compared with real firmware.

## 2. Policy and capture semantics
- OFF: no automatic event/continuous video or snapshots; live preview and explicit manual snapshot remain available. Stop cancels intent, event subscription and buffers.
- CONTINUOUS: save video while armed and reachable if Video enabled; save interval JPEGs if Images enabled (default 60 s); both can be enabled. Existing default video on, images off. JPEG-only does not write continuous video. No idle gap when intentionally stopped.
- CAMERA_EVENT: camera-origin verified detection topics only. Default all verified detection topics; optional subset filter. Save video and/or images for accepted event episodes only. No periodic idle snapshots, continuous disk video, or phone-motion substitute. Explicit manual snapshot outside armed event is separately user-initiated, tagged MANUAL. At least one automatic output required when armed. Event mode disabled until verified local feed and selected topics; if supported but currently unavailable show reason and retry/reprobe, never silently switch.
- Detection settings on camera are read-only by default; user changes in official camera UI may alter exposed topics. Reprobe after firmware or settings change. Do not claim ability to set camera SD record mode, person sensitivity or cloud filters. Event mode of phone is distinct from camera's own storage mode.
- Default pre-roll=0 s, post-roll=0 s to respect event-only preference. Optional pre-roll 0–10 s, post-roll 0–60 s with explicit UI explanation that additional context outside trigger interval is included. Pulse-only events without end use configurable 15 s default window; record this as estimated end, not actual camera event duration. One JPEG per episode by default, optional interval JPEG only while episode active. Repeated triggers merge/extend as specified below. Segment rotation 60 s target still applies inside long episodes. Mode/output change requires stopping affected session, saving policy and rearming explicitly, never other cameras. Switching to OFF ends affected session.

## 3. Distinguish two event capture mechanisms
P0 camera-triggered live recording: subscribe to camera events and record its live RTSP stream locally during detected activity. Does not require camera SD or internet. Actual first/last frame can differ from vendor clip due to notification latency, camera timing, keyframes, vendor pre/post-roll or proprietary filtering. No guarantee of exact same length, files or event grouping. Display trigger and captured intervals separately. P1 optional exact historical event replay/import: only if the actual camera exposes authorized event-linked clips via ONVIF search/replay or documented local vendor API and valid storage. Verify timestamps and event identity; preserve origin and avoid duplicate media. If no accessible event-indexed clips, mark exact clip import unsupported. Do not import the entire gap or silently use continuous recordings in event mode. If the user demands literal exact camera files, P0 trigger recording is not equivalent; exact retrieval must be validated first.

## 4. Provider design and capability handshake
Interfaces (conceptual Kotlin; implement typed results):
- CameraTransport.probe(profile, route, deadline), openPackets(profile, route, cancel)
- CameraEventProvider.probe(camera, route, deadline): capability with verified topics and semantics; subscribe(cancel): flow of normalized source events and health; renew, resubscribe, close
- EdgeHistoryProvider remains separate read-only optional adapter from offline spec.
- Registry: generic RTSP plus ONVIF event adapter as first implementation; documented authorized vendor adapter only if independently verified and approved. Brand presets help onboarding, not forced protocols. Generic RTSP-only cameras still usable continuously. No cloud scraping, phone notification interception or invented credentials/endpoints.
ONVIF: optional scoped WS-Discovery; manual service URL also supported in P0. Probe authenticated device GetServices/GetCapabilities, media GetProfiles/GetStreamUri, event GetEventProperties, then CreatePullPointSubscription/PullMessages if supported; Renew before expiry, Unsubscribe best-effort; use advertised service and subscription endpoints validated to authorized host. Use bounded pull timeout, cancellation and subscription expiry; retry with backoff, renew/recreate on auth/session failures, never spin. XML bounded and XXE disabled, validate topics by namespace URI and qualified path not prefix string, distinguish source/data SimpleItem fields, property operation Initialized/Changed/Deleted and notification types. A discovery response alone is not trusted. Establish supported detection topics by observed actual transitions with real camera in controlled test. Ignore heartbeat, initial false, unrelated status, PTZ and device events. Initial active state on reconnect may indicate ongoing event: mark uncertain start and capture from now only if explicitly mapped to detection state; never invent original start time. Initialization snapshots alone are not new pulses. Vendor-specific semantics must be documented and tested. Use known camera time only after clock comparison; preserve original timestamp and receive UTC separately; monotonic time controls timers. Unsupported source/topics vs temporary outage must remain distinct.

## 5. Native event controller and state machine
Each CameraActor owns intent, event provider, transport, clip state, snapshot schedule and cancellation generation. No dependency on Flutter lifecycle. Independent dimensions: transport (IDLE/CONNECTING/REACHABLE/RETRY_WAIT/ERROR), monitoring (OFF/ARMING/ARMED_IDLE/ACTIVE/DEGRADED/UNSUPPORTED), media (NONE/WAIT_KEYFRAME/WRITING/FINALIZING/PAUSED/ERROR). Healthy quiet subscription is ARMED_IDLE, not recording; a quiet stream is not a monitoring gap. Health derives from successful pulls/renewals or documented provider heartbeat, not time since last detection. On provider failure, open event-monitoring unknown interval at last reliable evidence, close on validated recovery; continue retrying even if WAN absent. If video unreachable during known event, record actual media gap; if events unknown, distinguish unknown surveillance coverage. Never claim no event happened during unknown interval.
Normalize event as cameraId, provider instance/generation, topic key, source identity, source event ID if available, START/END/PULSE, camera timestamp, received timestamp, certainty. Dedupe stable source IDs when available; otherwise bounded state/TTL cache of normalized transition identity, never suppress independent cameras or legitimate repeated events. Serialize transitions; track active (topic, source) keys. First START/PULSE opens episode, following overlapping triggers attach metadata and extend window. END closes only matching active key; finalize once all keys inactive and post-roll elapsed. PULSE adds timed active key; renew same key on genuine new trigger. Out-of-order/duplicate END ignored or flagged; no negative durations. Bound unclosed START with configurable watchdog (proposed 5 min), mark uncertain and finalize when no reliable active state; if provider supports reliable state, refresh at deadline and continue segmenting if still active. Do not silently treat watchdog as confirmed end. Long verified events rotate segments, not unbounded file growth. On source outage finalize safely within bounded deadline (default immediate stop after current valid packet), mark unresolved event termination and unknown monitoring; reconnect without guessing missed triggers. On stop, finalize and drop uncommitted buffer; no late event may resurrect old session (generation guard).

## 6. Media path and timing
Default on-demand RTSP connection during event if no preview or pre-roll; first usable keyframe may arrive after trigger. If strict latency target cannot be met, offer explicit warm stream mode (compressed packets held in bounded RAM, discarded when idle, no disk recording). Pre-roll opt-in keeps only current/previous usable GOPs with codec parameters/timestamps, bounded by both 10 s and 16 MiB per camera (global 32 MiB initial cap); drop oldest whole GOP, clear on route/codec changes or stop. If no random-access frame, wait for one and show actual start; never fabricate pre-roll. Start remux from suitable keyframe, preserve AV sync, use existing MKV rotation/file state protocol. On-demand no pre-roll still may wait for network setup/keyframe. Do not continuously decode solely for event recognition. Capture one JPEG from verified frame after trigger, optionally interval while active; image-only decode from bounded packet sequence without writing video, manual separate. If video/JPEG output fails, report per output and preserve successful other output; no fake completed item. Stop on end/window; actual final packet may differ slightly due to mux ordering. Use durable metadata for every episode, including zero-media failures. Preview separate or shared after validation; prioritize recorder. Capture mode and provenance stored with media; timeline event library links segments/snapshots to episodes, supports retention/protection and export.

## 7. Multi-camera resource architecture
One legal Android foreground service hosts supervisor and isolated actors, native contexts and event subscriptions. Use per-camera generation IDs, cancellable I/O, isolated retry and status; never global singleton RTSP URL, muxer or active camera. One writer per camera, one serialized global storage coordinator. Start camera A/B independently; stopping A cannot stop B; stop all explicit. One global notification shows number armed, actively writing, offline or action required, and per-camera detail via dashboard. Service stops when no active intent remains; explicit user stop respected. Reattach UI fetches full authoritative state.
Admission: P0 initially cap two concurrent armed cameras, includes event idle because they may trigger simultaneously. Validate worst-case combined bitrate, JNI contexts, buffers, snapshot decode, FGS and power/thermal; lower capacity only with clear blocked acceptance gate, never silently drop camera or change mode/quality. Additional capacity future, based on benchmark. Camera IDs scope file paths, policy, events, credentials, deduplication, diagnostics and playback. Global quota and free-space reserve enforced atomically for simultaneous writers, per-camera optional quotas/fairness. Reserve before file growth, avoid starving healthy peers; per-camera quota violation pauses only that actor, global space shortage pauses affected/all as required, notify and retry only after safe correction. Retention selects oldest eligible media within policy/global cap; never delete pinned/active/leased media. Snapshot decode/conversion uses bounded worker pool and fair per-camera queue, avoid memory growth; drop optional interval jobs if overloaded and report count. No public RTSP forwarding. Select per-camera authorized network routes; no process-wide rebinding while another actor active. Optional edge sync low priority and paused when live capacity constrained.

## 8. Acceptance tests (all physical tests pending)
| ID | Scenario | Required result |
|---|---|---|
| EV-01 | RTSP works, event service missing | Continuous works; CAMERA_EVENT unavailable with clear reason; no false supported state |
| EV-02 | Real controlled camera event with WAN disconnected | Native camera event received and valid video/JPEG saved, source verified; compare to official event list when available |
| EV-03 | Quiet armed period >= 2h and overnight screen-off | Healthy event feed, no idle video/JPEG, no false gap, no FGS timeout |
| EV-04 | START/END, overlapping topics, repeated pulses | Correct coalescing/termination, no duplicate clips from retransmit; actual intervals shown |
| EV-05 | Initial false/active state, unrelated status, duplicate/out-of-order events | No false trigger; uncertain active start explicit; bounded state |
| EV-06 | Feed lost but RTSP healthy; WAN loss separately | Unknown monitoring coverage on actual feed loss only; no silent continuous fallback; reconnect/re-subscribe |
| EV-07 | RTSP fails during accepted event | Known event with incomplete capture/gap; recover next usable frame without invented media |
| EV-08 | Zero and optional pre/post-roll, missing keyframe | Default no extra configured roll; RAM cap enforced; actual interval and missing pre-roll shown |
| EV-09 | Video-only, JPEG-only, both, OFF/manual snapshot | Only requested automatic outputs; manual separately tagged; stop-and-apply policy |
| EV-10 | Process crash, event writer partial, stale generation | Recover valid media only; missing intervals visible; no ghost restart after user stop |
| EV-11 | Camera event clock skew / no END | Preserve camera/receive times; uncertain pulse/watchdog end, no infinite stale clip |
| EV-12 | Optional exact history supported/unsupported | Verified event-linked import only; duplicate protection; unsupported remains explicit (P1 actual retrieval) |
| MC-01 | Add both Imou and Meari plus generic fixture | Independent credentials/capabilities/policies; no brand lock; no assumed support |
| MC-02 | Two concurrent continuous camera streams, 24h screen off | Both valid footage independently, measured bitrate/power/thermal; stable quota |
| MC-03 | One continuous, other camera event; both event simultaneously | Correct independent modes/outputs; no cross-camera media or event mixup |
| MC-04 | Disconnect/reboot camera A, stop A or change A policy | B continues; A gaps/health accurate, bounded recovery |
| MC-05 | Concurrent writes near quota, protected clips and export leases | Atomic reservations/fairness; no overwrite/deletion of protected or active; explicit capacity pause |
| MC-06 | Exceed camera capacity, thermal or memory pressure | Explicit admission/health status, bounded resources, no silent quality downgrade |
| MC-07 | 72h dual-camera soak with WAN off, outages and UI closed | All unexplained gaps investigated; quiet vs lost event coverage, actual files, notification and battery measurements verified |

## 9. Hardware worksheet and release gate
Record for each exact model/firmware: local RTSP profile and codec, actual resolution/GOP/bitrate; ONVIF services/topics and proof of real event transitions, no-WAN result, event timestamp/END semantics, vendor clip comparison, concurrent sessions, preview/playback, optional history; mark UNKNOWN/UNSUPPORTED/FAIL/PASS individually. Initial values for both Imou Ranger 2 and Meari S1 Plus are NOT TESTED in this project. P0 requires both cameras tested for live streaming and event capabilities, two concurrent real streams on the target phone, at least one real verified camera-origin event path and all applicable EV/MC P0 cases. If one model's events are unsupported, disclose exact limitation; if neither supports a local event feed, event gate is BLOCKED, not a success. If both event paths are supported, test simultaneous camera-native events on both. No claims of guaranteed exact event clip parity, universal brand compatibility, continuous recording with no LAN, or OS-proof 24/7 operation.

## v1.4 transport integration
Each CameraActor retains its own route lease and recording policy across normal Wi-Fi and manual phone hotspot (P0). Verify two cameras simultaneously on both paths. Events, RTSP, JPEG and history use authorized route. If local event interface fails, mark unknown coverage rather than substituting phone detection or continuous mode. On route change cancel stale listener, resubscribe, deduplicate and preserve gaps; do not claim exact camera clip. P1 app-controlled hotspot/failover, P2 wired/mixed share this architecture when approved. No wired acceptance gate for MVP. See docs/15.

## v1.5 lightweight event/multi-camera gate
Quiet event listener belongs to native service; test >6h locked then camera-generated event, both image/video outputs, mixed continuous/event peers, no UI player needed. No live tiles in default List; user-selected foreground Live Grid previews yield to recorders. Keep bounded per-camera/global buffers and report missed capture. See docs/16.

---

## File: docs/15_NETWORK_TRANSPORTS.md

# Network transports and router-independent recording — normative v1.4

## 1. Scope and guarantees
P0: existing Wi-Fi LAN (including no WAN) and user-managed Android phone hotspot, with one and two cameras tested. P1: app-controlled LocalOnlyHotspot and opt-in automatic failover. P2: direct USB Ethernet, switched Ethernet and mixed wired/wireless operation; no hardware purchase or wired test is a P0 prerequisite. All modes remain capability-gated; no automatic camera association or gap-free guarantee. Router independence requires powered reachable cameras; initial setup may require vendor app/internet. No cloud/SD/WAN dependency at recording time after setup. Existing event, capture and retention requirements unchanged. No zero-gap guarantee.

## 2. Supported topologies
| Topology | Hardware / addressing | Expected behavior |
|---|---|---|
| WIFI_LAN (P0) | Camera(s) and phone on accessible existing AP, DHCP or supported static IP | No WAN needed; main router off means this path unavailable. |
| ETHERNET direct (P2) | One RJ45 camera, powered camera, USB-C OTG Ethernet adapter, Cat5e/6 | Router off; phone and camera must have compatible IPs, no DHCP assumed. |
| ETHERNET switch (P2) | Two RJ45 cameras, powered Ethernet switch, USB-C Ethernet adapter, cables | Independent of router; switch only provides L2 connectivity, addressing required. |
| PHONE_HOTSPOT (P0 manual; P1 app-controlled) | User-managed secure Android hotspot first; app-owned LocalOnlyHotspot only later | No WAN; host-to-client traffic must work, user can stop hotspot. |
| Mixed wired (P2) / wireless failover (P1) | Verified concurrent interfaces or preconfigured alternate paths | Independent routes; no promise same camera supports both interfaces or automatically reconnects. |

Direct Ethernet means RJ45 network data, not a USB charging cable to camera. Camera has separate power unless explicit documented PoE-capable equipment and camera. Use only supported adapters and normal power supplies. USB-C PD passthrough may not work on all phones; measure actual battery behavior. No hardware purchase required for initial normal Wi-Fi/hotspot test. Meari S1 Plus manufacturer lists RJ45 and RTSP; exact firmware unknown. Imou port variant unknown. Pixel 7/Moto G32 and existing UGREEN dock compatibility must be physically established.

## 3. Addressing and commissioning
### P0 wireless setup (first)
1. Test both cameras on the existing Wi-Fi with WAN physically disconnected and mobile data off. Keep Wi-Fi joined despite Android no-internet warning; confirm real RTSP, JPEG and native events independently.
2. Enable normal secure phone hotspot manually in Android Settings, use compatible 2.4 GHz if available and disable auto-off if supported. Turn off mobile data and main router. Use vendor setup (possibly second phone/initial internet), verify actual association and IP through supported UI/authorized discovery. Do not collect hotspot password or assume host access to clients.
3. Prove host-to-client route from the same recorder phone, one camera then both, verify identities, playable media, event capability and screen-off behavior. Reconnect after camera and hotspot restart; record changed addresses, missing footage and thermal/battery behavior. No automatic SSID changes or same-SSID failover assumption. If not supported, report BLOCKED and seek owner approval for fallback, not automatic wired development.

### P2 wired commissioning (deferred; reference only)
1. User selects topology and confirms device ownership. Verify adapter link and power. For direct/switch test turn main router physically off; disable phone Wi-Fi and mobile data (except hotspot mode requires Wi-Fi radio). Do not use airplane mode if it disables required interface.
2. DHCP option: use supported OS Ethernet tethering/local downstream DHCP if device exposes it, with explicit user action. No assumption that tethering is available, accessible via API or works without upstream. Do not enable sharing automatically. Identify the actual leases/addresses using supported UI/vendor tooling or scoped user-authorized discovery. An unmanaged switch provides no DHCP.
3. Static option: where phone settings and camera vendor UI permit, set unique addresses on the same unused private subnet, e.g. phone 192.168.77.1/24, camera A .10, camera B .11. This is illustrative only; check for conflicts with existing routes. No gateway/DNS needed for local IP connectivity; if vendor UI requires them, follow supported setup without advertising nonexistent internet. Do not assume Android exposes static Ethernet UI or camera static setting. If neither supported DHCP nor static works, mark topology BLOCKED; an independent DHCP-capable AP/travel router is a separate hardware alternative, not a direct cable success.
4. Test endpoint over actual selected route, authentication, expected camera identity and RTSP first keyframe. Probe local camera events and snapshot independently; do not infer from RTSP. Verify persisted video/JPEG. Avoid destructive reset or changes to detection settings. Record current configuration and rollback instructions.
5. If camera IP changes, require rediscovery/reverification on approved interface. No arbitrary address scanning, no auto-trust of another device at same address. Same IP on two interfaces is not same camera.

## 4. Native transport architecture
`NetworkConnectionManager` lives in Kotlin recording service; registers scoped ConnectivityManager callbacks, tracks transient Network/LinkProperties and permissions. NetworkRequest must not require INTERNET or VALIDATED for local traffic. `RouteRegistry` maps authorized saved route IDs to live candidate paths with generation and topology hint. `CameraRouteResolver` tests each candidate using route-specific sockets and identity checks. `RouteLease` holds cameraId, routeId, generation, runtime path handle or verified local interface strategy, cancel token, capability status. Handles never stored across restarts. `BoundSocketFactory` provides Java/Kotlin and native route-aware TCP, UDP/discovery only where authorized, and DNS when needed. Use literal local IP where possible. Java Network.getSocketFactory/bindSocket and Network.getAllByName for app-visible networks; native android_setsocknetwork(handle, fd) before connect and network-specific DNS for actual FFmpeg-created sockets. Prove integration by inspecting pinned FFmpeg RTSP TCP and nested protocol paths; a custom AVIO read callback alone does not guarantee RTSP control/media sockets use selected route. If necessary maintain minimal reviewed native patch; test every socket/reconnect. No process-wide bind for multi-camera operation. For local hotspot/tether downstream interfaces not exposed as Network, prove supported route selection and endpoint reachability through OS route; do not invent handle or use privileged interfaces. If route cannot be isolated reliably, block affected mode. Do not silently use mobile data/default route.

Route policy independent from capture policy: AUTO selects best verified approved route at initial arm; explicit WIFI_LAN/PHONE_HOTSPOT selects that type at P0; ETHERNET reserved P2. Manual hotspot uses OS/user control; no app-owned reservation at P0. P0 reconnect stays within selected approved path. P1 alternative-path failover requires separate opt-in. Native recorder, preview, event provider, ONVIF history and snapshots must use consistent authorized route or explicitly mark their individual capability unavailable. Ensure no global network state mutation breaks another actor. Each new route generation cancels old sockets, stale callbacks, event subscriptions, and provisional file before opening new ones. Preserve last durable media end, gaps and unknown event intervals. Use existing bounded retry/backoff, cancellation and quota admission. Distinguish path UP, route READY, valid packets and durable recording. A transport failure in one actor does not stop other actors unless shared physical link fails.

## 5. Local-only hotspot controller (P1, deferred)
Use public WifiManager.startLocalOnlyHotspot and LocalOnlyHotspotReservation; require CHANGE_WIFI_STATE and appropriate runtime permissions (NEARBY_WIFI_DEVICES for target API 33+; older version location requirements as documented), plus applicable local network runtime permission. Check SDK and device support, permission denial, hotspot conflict and failure callbacks. API-specific custom configuration only if public supported; default generated SSID/passphrase may change after restart. Never promise fixed hotspot credentials, unattended camera reassociation or AP+station concurrency. User initiates start in visible UI; reservation owned by service while authorized dependent sessions need it. Keep state OFF/STARTING/ACTIVE/STOPPING/FAILED/UNSUPPORTED. ACTIVE means AP started only, not camera connection. Show credentials only on explicit local setup screen; no secret logs or events. User configures camera via supported process; setup may require another device or vendor app. Verify actual phone-to-camera local traffic and 1/2 clients. User stop honored; explain recording consequence; close reservation appropriately on stop/service destruction, no background permission bypass. If OS-managed hotspot alternative is used, user controls settings and must verify upstream disabled; distinguish from app local-only hotspot.

## 6. Failover (P1 wireless, opt-in; Ethernet/mixed P2)
Persist ordered approved alternate routes per camera; never assume camera maintains simultaneous Ethernet/Wi-Fi or joins hotspot automatically. Default disabled. On primary route/packet failure, finalize/recover segment, open gap or unknown event interval, cancel old generation, try verified alternatives in order with bounded timeouts and capped backoff. Require identity match (stable supported identifier or owner-confirmed endpoint binding; ambiguous identity blocked). Check RTSP/auth and event feed independently; retain camera recording policy. On success start new segment at usable keyframe, reestablish event listener, avoid duplicates, record transition and observed gap. No silent continuous recording in event mode. Avoid flapping: prefer current healthy path; optional failback only after stable preferred path for configurable hold-down (default 60s proposed) and explicit policy. No router reconfiguration or automatic camera SSID changes. If none reachable show unavailable and retry at capped rate until user stops. P2 mixed transports require proof of independent sockets, overlapping subnet handling and device simultaneous capability. Never report recovery before durable media or verified event monitoring.

## 7. UI, contracts and errors
See docs/04 for methods/schema and docs/05 for UI. P0 exposes wireless/manual hotspot only; future transport enums are reserved, not capabilities. Persist camera routes and policy separately; use opaque transient path IDs and route generation. NetworkPath summaries include transport, topology hint, addressing status, WAN status (AVAILABLE/UNAVAILABLE/UNKNOWN), route readiness. Distinguish `NO_ADAPTER`, `LINK_DOWN`, `ADDRESSING_REQUIRED`, `SUBNET_MISMATCH`, `NO_ROUTE`, `NETWORK_PERMISSION_REQUIRED`, `NATIVE_ROUTE_UNSUPPORTED`, `HOTSPOT_UNSUPPORTED`, `HOTSPOT_CONFLICT`, `HOTSPOT_STOPPED`, `IDENTITY_MISMATCH`, `CAMERA_UNREACHABLE`, `EVENT_UNSUPPORTED`, `EVENT_UNAVAILABLE`. All sanitized. No full URL or secret in diagnostics. UI separates internet, physical connection, RTSP, events and actual recorded output. Local library always accessible regardless of transport. Stop affects only selected camera unless user explicitly stops all/hotspot.

## 8. Verification, gates and decisions
Phase 0: both actual cameras on normal Wi-Fi with no WAN and manual hotspot with router/mobile off; first one then two clients, 60min/2h probes, native routing, independent event access, screen-off and battery/thermal evidence. Synthetic fixtures do not establish real capability. P0 release requires NET-01,05–12,17 plus OFF/EV/MC/media gates and 24h/72h soak on claimed device/topology. P1 NET-15/16/18 only after approval, including app-owned reservation and opt-in wireless failover. P2 NET-02–04/13/14 only after approval, including real adapter/IP/charging/switch tests. No mandatory Ethernet hardware or tests for P0; do not fake PASS for failed hotspot or missing camera events. Explicit owner approval required for narrower P0 release. All tests NOT RUN. See docs/07 and docs/12.

## v1.5 background transport gate
Manual hotspot remains P0 and user/OS-owned. Verify two cameras, router and mobile data off, recents swipe and long lock; record actual route, hotspot uptime, thermal and media gaps. P1/P2 unchanged. UI detach must not cancel native route/event leases. See BG-07 and docs/16.

---

## File: docs/16_LIGHTWEIGHT_BACKGROUND.md

# Lightweight UI and independent background recording — v1.5

## Scope and mandatory invariants
P0 for both continuous and camera-origin event modes, video and images, on ordinary Wi-Fi (WAN optional) and user-managed hotspot. Support two independently configured cameras subject to physical capability and admission testing. No change to v1.4 network priorities, event sources, audio defaults or storage policy. A lightweight UI must not remove any existing P0 function. The following numerical budgets are proposed engineering targets, not measured claims. Phase 0 records device baselines; revisions require an evidence-backed ADR and owner approval, not silent relaxation.

## UI design and ownership
- Keep existing Material 3 navigation (Dashboard, Recordings, Snapshots, Settings); camera detail/live view on demand. Use text/status icons, static or cached thumbnail cards by default. No live previews for list cards; user-selected Live Grid may attach at most two visible foreground previews initially, subject to resource admission and docs/17. Show thumbnail time and stale state. No animated backgrounds, decorative video, heavy chart libraries, webviews, custom font bundles or redundant packages. System light/dark themes; accessibility preserved.
- Use feature-scoped Riverpod selectors and small const widgets; avoid rebuilding the whole screen on heartbeat updates. ListView.builder/GridView.builder and keyset/paged Room queries (default 50 records/page, max 100); thumbnail decode to actual display size, bounded cache (initial target 16 MiB), never load full-resolution media in grid. Playback and export stream files rather than reading whole files. No disk/network/native waits on the UI thread.
- Status: coalesce ordinary updates to at most 1 Hz per visible subscription, emit important state changes promptly; no per-packet/decoded-frame bridge events. Do not poll every camera from Flutter. A detached listener stops UI-only updates; native monitoring continues. On reattach request authoritative snapshot, then apply events with generation/sequence handling or refresh on gaps as defined by bridge contract. No new recording worker on UI attach.
- Close preview/player, UI timers, page subscriptions and thumbnail work on exit/background; release platform surfaces and decoders with lifecycle-aware cleanup; resume only for an explicitly selected preview screen or saved Live Grid while visible/unlocked, never restart the recorder. No hidden Flutter engine/isolate used for recording. Avoid prewarming preview; no hidden live decoding. UI process separation is not required and must not be assumed; separate process only after ADR covering IPC, Room ownership and resource costs.

## Native service lifecycle and power
- Explicit Start/Arm from visible Activity starts an Android started foreground service with legitimate connectedDevice eligibility validated in Phase 0. Service owns CameraSupervisor, each actor, event subscriptions, JNI writer, notification, locks, retention and gap tracking. Binding is optional and only for UI commands/status. No dependency on Activity, FlutterEngine, player, Dart isolate, MethodChannel, WorkManager or periodic alarm to keep recording active. android:stopWithTask=false. onTaskRemoved must not stop active work or launch alarm loops. UI lifecycle callbacks never call Stop or clear desired intent. Unbinding last UI client does not stop the started service.
- Continuous video remuxes encoded packets without re-encoding or video decode solely for writing. Image capture uses bounded on-demand decoding. Event mode retains local event listener while quiet, with optional bounded compressed pre-roll in RAM; no persistent video during quiet interval. Apply per-camera/global resource ceilings from docs/14; drop optional preview/snapshot workloads first under pressure, report missed images truthfully. No dropping promised event/video coverage silently. Explicit notification Stop/per-camera stop releases resources and clears intent. FGS stays while any camera is armed, including quiet event mode.
- Screen off/lock: no screen-on flag or dummy UI; use justified partial wake lock only while needed for active monitoring/recording, release on stop/terminal pause, bound retry work; Wi-Fi lock only if supported and measurements justify. Test Doze separately from normal screen lock. Maintain network without requiring internet validation. Manual hotspot remains user/OS controlled; app cannot guarantee hotspot availability or override user choice. Handle loss of route, permission, camera or disk with accurate states and gaps. Thermal critical/battery critical safety overrides coverage; no policy bypass. Guide user to battery settings only if needed and policy permits. Do not rely on exemption to fake a passing default-settings test.
- Android/OEM may kill service or remove network; record process death gaps and recover only through permitted paths. Force-stop and Android Task Manager Stop are explicit user stops: do not restart via watchdog, jobs, alarms or reboot. Require manual Start if intent ambiguous. Reboot recovery remains P1 opt-in. Phone off cannot record. No guarantee of 24/7 uptime independent of OS/power/network.

## Proposed performance budgets and measurement
| ID | Target | Measurement |
|---|---|---|
| PERF-01 | Cold dashboard usable p95 <= 2.5 s; warm return p95 <= 1 s | 20 cold and 20 warm starts per reference device; cached local metadata, default List mode, no live preview; separately report permission/onboarding and camera connection latency |
| PERF-02 | At 60 Hz, p95 UI frame time <= 16.7 ms, <= 5% frames over 16.7 ms | Flutter profile timeline during dashboard navigation and scroll of 10,000 fixture metadata entries (paged); report build/raster and device refresh rate; do not use debug mode |
| PERF-03 | Recorder-only total app PSS <= 150 MiB for two 1080p H.264 streams at 2 Mbps each, audio/snapshots/preview off; UI-open List total <= 250 MiB | Release build, after 15 min warm-up, sample every 5 min for 1h; sum app processes; report p95, peaks and actual codec/bitrate, repeat with events/snapshots enabled as separate workloads |
| PERF-04 | No sustained upward PSS trend; final 3h median <= first stable 3h median + 20 MiB | 24h and 72h soak, hourly samples; investigate cache stabilization, leaks and native allocations |
| PERF-05 | No ANR/crash; no unexplained gap on stable LAN/power; <= 1 ordinary UI status batch/s | Verify file timestamps, packet/write counters, event fixture truth; critical state changes exempt from rate cap |
| PERF-06 | Report app CPU, battery %/h, thermal state and installed/download size, with/without hotspot; no sustained severe thermal state in supported stable deployment | Compare screen-off baseline to one/two-camera remux, quiet event, snapshots and UI preview; measure charging separately; initial per-ABI compressed APK target <= 40 MiB, review size breakdown and dependency cost |

Measure on Pixel 7 and Moto G32 where available, specify Android build, hardware, camera firmware, stream profile, resolution/bitrate, snapshot policy, Wi-Fi/hotspot mode, ambient conditions and charger. Budgets are conditional on the stated workload; no invented results. If device unavailable record BLOCKED; unsupported codec or event access is separate from performance. Report pass/fail per target and gate owner acceptance of any exception. Use Flutter DevTools/profile integration traces, release Android meminfo/batterystats and native allocation tools; avoid attaching profiler during final unattended soak. Report native/Flutter memory where measurable; account for retained engine after task dismissal without claiming it is unloaded. Test two active writers and mixed continuous/event mode.

## Release gates
Physical-device tests BG-01–BG-12 and UI-01–UI-05 in docs/07 are P0 for claimed configurations. No app UI completion, successful preview or synthetic test alone proves reliability. Check playable media and image timestamps across test transitions, native event fixture truth/coverage, last durable segment, gaps, and single writer per camera. Stable-network 24h locked/closed run and 72h release soak required; no force-stop bypass. Test quiet event mode beyond 6 hours, then provoke a real camera event while locked. No claim that either owner camera has event or hotspot capability until verified. Evidence in STATUS, with sanitized reports.

## v1.6 live grid workload
PERF-07 is additional: benchmark two active recorders with two visible live tiles (substream where verified), on both reference devices as available, for at least 30 minutes per supported network. Report actual streams, PSS p95/peak, CPU, dropped frames, thermal state, startup/first-frame latency and recording coverage. Proposed grid PSS p95 <= 350 MiB, no ANR or unexplained recording gap, no sustained severe thermal state; resource admission may reduce preview quality or pause tiles with explanation, not reduce recording coverage. Repeat 20 layout switches and 10 lock/unlock cycles; confirm zero preview leases/decoders after lifecycle cleanup, no worker restart and no accumulating memory. Report deviations for owner approval; existing recorder-only/List budgets unchanged. Grid is optional user choice but P0 UI feature; no hidden/background live players.

---

## File: docs/17_HOME_AND_CAMERA_LIBRARY.md

# Home layouts and camera-isolated libraries — v1.6

## Scope
P0, FR-40/41. Owner selects live grid or connected-camera list on Home. Every video, image and camera event belongs to its original camera UUID and is browsed separately. This supersedes only the v1.5 blanket restriction against live dashboard previews. All background recording, offline, native-event and network scope remain intact.

## Home layouts
- Default HOME_LIST on first launch. Persistent List / Live Grid segmented control in Home toolbar, accessible labels and selected state. Store preference locally; restore after restart; changing it never starts/stops/arms a recording or modifies camera policy.
- List: all configured cameras (connected, offline or disabled) with text status, optional cached timestamped thumbnail, recording mode, output policy, health, Live, Recordings, Images and Start/Stop actions. No live decode for list. Add Camera and settings available in both modes.
- Live Grid: portrait two-column responsive layout when two cameras fit, adapt to screen width and orientation; one camera fills available width. Stable tile identity keyed by camera UUID; visible live stream, name, independent recording/event status, expand/overflow actions. Mute grid audio by default. Tap tile for single-camera live; return restores layout. Use actual live frames only; loading, disconnected, unsupported, resource-paused and stale states explicit. Never label cached thumbnails as live. Additional cameras appear with bounded visible/paged admission; initial max two active previews.
- Preview policy: user choice of grid counts as opt-in to foreground previews, even when returning to saved layout. Only visible, unlocked, resumed Home may decode. List switch, background, lock, navigation, offscreen and disposal release preview leases and sockets/decoders. Re-entering visible grid may reacquire after fresh state and capability check. Do not restart recorder. No automatic recording because user opened live view. Use low-bitrate verified substream first; main only if tested/admitted. If no separate stream session supported, keep recorder healthy and display reason, with shared ingest preview deferred unless separately approved. Bound retries and honor camera resource admission. Under pressure pause or degrade previews first, never sacrifice required footage. No hidden Flutter engine.

## Navigation map
Home (List/Grid) -> Camera live/details -> Camera Recordings / Images / Events.
Recordings tab -> Camera selector -> Selected camera timeline/list -> Playback.
Images tab -> Camera selector -> Selected camera gallery -> Image detail.
Settings remains fourth tab. Camera selectors list identity/status/counts (no mixed thumbnails). Direct shortcuts skip selector but never scope. Header always shows camera name and switch action. Back navigates within route history; switching camera cancels pending loads and selects only new scope. Persist filters per camera if desired; on removal clear invalid selection. No All Cameras media option, merged timeline, mixed gallery or global playback queue. Storage dashboard may show totals/counts only.

## Recording and image libraries
Video: per-camera date/calendar, timeline, gaps, armed quiet vs missing, continuous/event filters, source/provenance, lazy paging, playback next/previous only within current camera and filter. Event list camera scoped, links only its own media. Images: per-camera date, source (manual/interval/camera event), paginated thumbnails, detail, zoom/share/pin/delete. Empty/error states refer to selected camera; never substitute other camera's footage. Offline browsing remains functional even if camera is down. Display real file availability; no active partial playback.

## Data boundaries and lifecycle
Room canonical. Existing storage paths partition by camera UUID/video or image. Native query WHERE cameraId = :cameraId with kind/date/event predicates, stable cursor bound to filters. All media actions and platform player args carry cameraId plus mediaId, ownership checked before any IO/lease. Reject unscoped or mismatched query/action, including bulk operations. No reliance on name, IP or list index for identity. Retain camera UUID on rename; archive removed camera with retained media under its own entry; explicit confirmed delete follows storage coordinator. No silent reassignment. Flutter state provider keys include camera UUID and kind/filter; cancel async operations on switch and discard stale generations even if cancel fails. Native status source is authoritative; preview health and writer health separate. User-visible layout preference not stored in recorder desired intent.

## Resource budgets and gates
Existing PERF-01–06 remain; List is default baseline. PERF-07 measures active grid separately (see docs/16). Profile dual recorders plus dual tiles, switch and lock/unlock tests, release of surfaces/leases, verify no unexplained gaps and no duplicate workers. UI-06–13 in docs/07 cover persistence, lifecycle, admission, scope, pagination, stale results, wrong-camera actions and WAN-off operation. Physical Imou and Meari preview compatibility remains unknown until measured; fake fixture success is not device evidence. If grid resource or camera support blocks actual preview, disclose; owner must approve any narrower release. No new backend/cloud, no change to wired priorities.

---

## File: docs/STATUS.md

# Implementation status
Planning baseline — 26 December 2026. No app code, APK, camera test, device test or build has been performed by this documentation author.

Project name and planned Android app display name: **A-NVR**. Naming documented; app implementation and naming verification NOT RUN because no app code exists.

| Phase | Status | Evidence |
|---|---|---|
| 0 | NOT RUN | pending camera and device feasibility |
| 1 | NOT RUN | pending |
| 2 | NOT RUN | pending |
| 3 | NOT RUN | pending |
| 4 | NOT RUN | pending |
| 5–6 | DEFERRED | optional |

## Current next action
Phase 0 only. Verify toolchain, camera capabilities, foreground service applicability, real native remux and screen-off behavior. Use a synthetic RTSP server where the real device is unavailable, but mark hardware gates BLOCKED/NOT RUN. Do not proceed to production UI until core feasibility confirmed.

## Decisions / change log
Initial planning decisions: Flutter + Kotlin + JNI; single camera, MKV, 60s default, audio off, snapshots off, local-only; see ADR and PRD. Owner can amend defaults. All physical assumptions unverified.

## v1.1 change
Offline LAN and library requirements added (FR-23/24, OFF-01–06); optional edge sync (FR-25, OFF-07–10). All implementation, device and camera tests NOT RUN. Exact Profile G support UNKNOWN. No existing code assumed; Phase 0 remains next action.


## v1.2 change
Owner requested camera-origin event recording and other IP cameras including Meari S1 Plus. Scope now P0 multi-camera and camera event recording; original single-camera decision superseded for release (spike remains single camera first). New FR-26–29, updated FR-18/19, EV/MC gates. All implementation and physical camera/device tests NOT RUN. Actual event support UNKNOWN on both devices; exact-history support UNKNOWN. Phase 0 remains next.

## v1.3 change
Owner requested optional wired connection so recording can continue when main router is off, at least one camera and preferably multiple. FR-30–36, NET-01–16, ADR-017–020 and network bridge DTOs added. Direct/switch/local hotspot are P0 capability-gated; automatic failover/mixed transport P1. All app code, physical devices, actual Ethernet adapter, DHCP/static setup, native route binding, event support, hotspot and failover tests NOT RUN. Meari RJ45/RTSP manufacturer claim reviewed, not tested; Imou RJ45 variant unknown. Phase 0 remains next; record blocked gates honestly.

## v1.4 change — current scope
Owner approved wireless-first simplification. P0: existing Wi-Fi LAN (including no WAN) and user-managed Android phone hotspot, with one and two cameras tested. P1: app-controlled LocalOnlyHotspot and opt-in automatic failover. P2: direct USB Ethernet, switched Ethernet and mixed wired/wireless operation; no hardware purchase or wired test is a P0 prerequisite. All modes remain capability-gated; no automatic camera association or gap-free guarantee. FR-37, NET-17/18, ADR-021 added; older v1.3 priority decisions superseded. No physical test, code or APK produced. Manual hotspot and camera native events remain UNKNOWN on both cameras. Phase 0 next; no wired hardware purchase or P1/P2 implementation without separate approval.

## v1.5 change — current scope
Owner requires lightweight UI and capture with app closed/phone locked. FR-38/39, NFR-11, ADR-022, BG-01–12, UI-01–05, PERF-01–06 and docs/16 added. Background and lightweight targets P0; previous network priorities retained. No app code/APK/device measurements or physical capability tests performed; all new gates NOT RUN. Bridge wire schema unchanged. Phase 0 next; actual lock/recents/hotspot/event results required before declaring support.

## v1.6 change — current scope
Owner requested selectable live-grid or connected-camera list on Home and separate recordings/images for each camera. FR-40/41, ADR-023, UI-06–13, PERF-07 and docs/17 added; v1.5 blanket prohibition of live dashboard tiles superseded. List default and two-preview initial cap are proposed implementation defaults. Camera-scoped native queries/actions strengthened; existing envelope schema unchanged. No code, APK, physical test or benchmark performed; all new gates NOT RUN. Phase 0 remains next. Earlier requirements retained.

---

## File: prompts/00_MASTER_PROMPT.md

# Master Codex prompt — run from repository root

You are the lead Android/Flutter/native media engineer for A-NVR. Implement the app specified in this repository for my authorized Imou Ranger 2, Meari S1 Plus and other compatible IP cameras. Read AGENTS.md, README.md, docs/STATUS.md, docs/01_PRD.md, docs/02_TRD.md, docs/03_ANDROID_RELIABILITY.md, docs/09_ROADMAP_ADR.md and the relevant phase documents. Do not repeat the full specs in your output. Prioritize reliability and truthful recording coverage over UI polish.

For this first session execute **Phase 0 only**. Inspect repository and installed toolchain; do not overwrite existing work. Verify current official Android 17 LAN permission, foreground service eligibility/prerequisites, Flutter/Android toolchain and native FFmpeg build/licensing. Produce a pinned version plan and minimal real native feasibility spike: authorized RTSP TCP connect, stream-copy H.264 to keyframe-aligned MKV, stop/cancel, actual file playback, foreground recording with notification. Use synthetic local RTSP fixture if real camera/device unavailable. Add scripts and tests. Never invent a camera credential or upload media. Obtain credentials through local UI or private runtime input only. Never use retired FFmpegKit binaries, shell-based recorder in production or fake recording success. Do not use misleading FGS types, evade OS restrictions or auto-restart user-stopped app.

Make small verifiable changes, run available tests and report actual outputs. Phase 0 gate requires real-device screen-off recording beyond 6h (8h target), supported service type, actual camera codec/preview capability, and valid recorded files; if physical access unavailable document exact manual procedure and mark gate BLOCKED/NOT RUN. Do not perform later phases until gate reviewed by owner. Maintain docs/STATUS.md, add ADRs only for material deviations, and provide concise final report with requirement IDs, changed files, test evidence, remaining issues and next command. Never claim work was completed if not tested.

If subagents available, delegate native build, Android lifecycle and QA review with narrow context; otherwise execute sequentially. Keep secrets out of Git and logs. Ask only for genuinely blocking decisions after inspecting repo; use proposed defaults for nonblocking choices. No external publishing or paid services.

## v1.1 mandatory amendment
Read docs/13_OFFLINE_RECORDING.md. Include OFF-01 and OFF-02 in Phase 0 real-camera feasibility and test screen-off no-WAN operation. Check native socket selection with unvalidated Wi-Fi plus mobile data, no requirement for WAN, cloud, login or public DNS. Probe read-only ONVIF history support if available but do not implement backfill now or block MVP on unsupported history. Mark all untested hardware cases honestly.


## v1.2 mandatory amendment
Read docs/14_EVENT_MULTI_CAMERA.md. Phase 0: probe both actual cameras separately for RTSP, ONVIF or documented local event support, exact firmware, event types and start/end semantics; trigger controlled events with WAN disconnected, compare against camera app where possible. Prove event feed and dual stream feasibility (including aggregate bitrate and thermal limits); do not implement full UX in Phase 0. P0 later includes per-camera OFF/CONTINUOUS/CAMERA_EVENT, independent video/JPEG, two concurrent cameras, explicit unsupported status and native event-only recording. Do not silently use phone motion or import whole gaps for event policy. Report exact missing hardware gates and no fake pass. Read v1.2 phase amendments before advancing.

## v1.4 mandatory amendment
Read docs/15 and NET matrix. Phase 0 only: test both cameras on existing Wi-Fi without WAN and user-managed Android hotspot with router/mobile data off; start single camera, then dual streams. Verify real phone-to-camera route, FFmpeg socket routing, independent event access, playable video/JPEG, screen-off/thermal behavior. Manual hotspot via Android Settings; no app-owned hotspot implementation, Ethernet hardware purchase/probe, switch or mixed-network work required for P0. P1 app-controlled hotspot/failover, P2 direct/switch Ethernet/mixed require separate owner approval. No root, hidden APIs, fake pass, production UI or silent continuous fallback. Document actual results or BLOCKED in STATUS; preserve earlier offline/event requirements.

## v1.5 mandatory amendment
Read docs/16_LIGHTWEIGHT_BACKGROUND.md. Phase 0 only: prove started native FGS independent of Activity/Flutter, legitimate service type, actual file writes after recents swipe/lock, camera-native event after quiet interval, and manual hotspot without WAN; measure baseline resource cost. Do not claim hardware passes from synthetic tests; record BLOCKED if unavailable. Do not build a polished UI before native feasibility. All PERF targets are proposed, report actual evidence. Existing P0/P1/P2 boundaries unchanged.

## v1.6 mandatory amendment
Read docs/17_HOME_AND_CAMERA_LIBRARY.md. Phase 0 only: probe actual stream/session/decoder feasibility for optional foreground grid alongside recording if hardware available; record baseline and blockers. Do not implement full UI now. Later P0 Home List/Live Grid, locally persisted choice, native camera-scoped video/image/event libraries and ownership guards. Preserve v1.5 independent background capture, all network priorities and resource budgets; add PERF-07 and UI-06–13. No mixed-camera media feed or hidden preview. See phase prompts.

---

## File: prompts/01_PHASE_PROMPTS.md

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
