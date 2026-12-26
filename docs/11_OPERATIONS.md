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
