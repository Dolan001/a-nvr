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
Home defaults to a foreground-only Live Grid; the static Camera List is a saved option with no live decoder. Players are disposed on leaving/backgrounding or switching to List without stopping recorder. Four existing navigation destinations, no decorative animations/heavy assets; native notification exposes actual state. Use lazy paginated media grids/lists, bounded thumbnail cache, localized text and scoped provider rebuilds. Reopen shows authoritative state before admitting preview, no second worker. Profile on real phones against docs/16 and UI tests.

## v1.6 screen hierarchy
Home toolbar: segmented Live Grid / Camera List control, Add Camera, settings; default Live Grid. List shows camera name, actual recording state, media policy, last health and controls Live, Recordings, Images, Start/Stop. Grid shows live tiles with same camera identity and concise state, expand to single-camera live, overflow links to camera-specific media/settings. Empty, reconnecting, unsupported preview and resource-paused tiles use truthful text; not fake live thumbnails. Home layout preference persists; no autoplay in list.
Bottom navigation: Home | Recordings | Images | Settings. Recordings and Images first show a camera selector (names/status/optional counts only, no mixed media thumbnails); after selecting camera show named header, switch-camera action, date and filters, and only that camera’s files. Recordings has timeline and event filter within that camera. Camera card shortcuts open its library directly. Back returns to selector or source screen. Empty camera library never falls back to another camera. Details and actions retain camera scope. See docs/17.
