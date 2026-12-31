# Owner scope amendment — existing Wi-Fi first (29 December 2026)

The owner moved manual Android phone hotspot support to future development. This amendment supersedes every earlier P0/manual-hotspot priority or acceptance statement in AGENTS.md, README, the full specification, docs/01, 04, 07, 09, 13–17 and prompts. It changes only transport priority; recording, offline LAN, background, camera-native events, snapshots, camera isolation and security requirements remain in force.

## Current release and Phase 0

- P0 uses an existing Wi-Fi LAN, with or without WAN. A reachable local camera must not require validated internet, DNS, cloud or mobile data for recording. Prove actual native socket route and truthful media coverage.
- Manual phone hotspot setup, route selection and its physical gates are **FUTURE / NOT RUN**. Keep `PHONE_HOTSPOT` wire values and existing prototype code reserved; do not expose it as a supported Phase 0 capture route or infer support from the prototype.
- App-controlled LocalOnlyHotspot and automatic failover remain future work. Wired transports remain future work. Their relative future release order will be set when planned; none is a P0 gate.
- Imou and Meari camera compatibility, two concurrent cameras, native event recording and JPEG remain separate P0 requirements. The owner's decision to try Meari later does not count its gates as passed.

## Requirement and test priority mapping

| Item | Current priority / interpretation |
|---|---|
| FR-30, FR-34 | P0 existing Wi-Fi setup, route visibility and diagnostics; hotspot-specific clauses FUTURE |
| FR-33, FR-37 | FUTURE; no hotspot launch gate |
| NET-01, NET-09, NET-12 | P0 on existing Wi-Fi |
| NET-07 | P0 screen-off and soak on existing Wi-Fi; hotspot repeat FUTURE |
| NET-08, NET-11 | P0 Wi-Fi outage, permission and identity cases; hotspot cases FUTURE |
| NET-10 | P0 when a suitable mobile-data-capable test device/service is available; current S10e setup BLOCKED for that branch |
| NET-05, NET-06, NET-17, NET-18 | FUTURE / NOT RUN |
| BG-07 and hotspot repeats of UI-05, UI-13, PERF-06/07 | FUTURE / NOT RUN; existing Wi-Fi cases stay P0 |
| FR-31/32/35/36 and NET-02–04/13–16 | Future as previously deferred; no P0 claim |

This scope change removes only the hotspot blocker from P0. Do not mark Phase 0 or release PASS while the other physical gates lack evidence. Preserve unsupported states, do not silently switch routes, and do not claim router-independent recording when the router is off.
