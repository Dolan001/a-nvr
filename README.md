# A-NVR — Codex project specification
Current owner transport scope: existing Wi-Fi LAN is P0; manual phone hotspot is future development. See `docs/18_WIFI_ONLY_SCOPE.md`, which supersedes earlier hotspot priority text in this planning baseline.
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
| docs/18_WIFI_ONLY_SCOPE.md | Owner-approved transport scope amendment; existing Wi-Fi P0, manual hotspot future |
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
Read `docs/16_LIGHTWEIGHT_BACKGROUND.md` before Phase 0–4. Lightweight UI and independent background continuous/event capture (including snapshots) are P0 release gates. Normal Wi-Fi and manual hotspot remain P0, app hotspot/failover P1, wired P2. Background means Activity closed or screen locked, not explicit Android Stop/force-stop. Proposed performance budgets require real profile/release measurements. A Phase 0 test APK exists; recording and background gates remain unverified. See `docs/STATUS.md`.

## v1.6 Home and camera libraries (current)
P0: Home opens in Live Grid when a saved camera is available; Camera List remains a persistent selectable mode. Only visible foreground live tiles may decode; recording always takes priority. Recordings, Snapshots and camera-event history must open a camera first, never a mixed-camera feed. Both modes and per-camera browsing work without WAN. Read docs/17_HOME_AND_CAMERA_LIBRARY.md and ADR-027; these supersede the earlier static-list default. Other background, recording and network priorities unchanged.
