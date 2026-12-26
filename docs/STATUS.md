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
