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
| ONVIF event capability | P0 probe; supported firmware only | PASS for bounded same-LAN Imou service, topics and motion START/END on S10e (2 January 2027); event-only media, locked/no-WAN event monitoring and other firmware NOT RUN |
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
