# Implementation status
Initial planning baseline — 26 December 2026. Phase 0 implementation began on the `dolan` branch; current evidence is below.

Project and Android launcher display name: **A-NVR**. The launcher label is set in the Android manifest; device display verification is NOT RUN.

| Phase | Status | Evidence |
|---|---|---|
| 0 | BLOCKED | Owner identified the played Imou view; fresh S10e tests passed bounded capture, route source check, metadata, visual playback, short locked-screen capture and explicit Stop. Long background/event/dual-camera/offline gates remain unverified |
| 1 | NOT RUN | pending |
| 2 | NOT RUN | pending |
| 3 | NOT RUN | pending |
| 4 | NOT RUN | pending |
| 5–6 | DEFERRED | optional |

## Current next action
Phase 0 only. Keep the private `.mkv.part` files untrusted; fresh clips passed bounded native capture, socket source check, metadata and owner-observed visual playback on the S10e, including one short locked-screen and one task-swipe capture. Explicit Stop and controlled process-death classification passed; seeking and file repair remain unverified. Next test no-WAN Wi-Fi, then the second camera and required concurrent/event/manual-hotspot gates. The one-shot service does not publish completed recordings. Do not proceed to production UI until the gate has evidence.

The owner confirmed the video played in A-NVR was the Imou Ranger 2 view. This is owner-observed identity evidence for that endpoint, not an authenticated device-identity handshake or proof of Meari capability.

## Phase 0 evidence — 26 December 2026

| Check | Status | Evidence / remaining work |
|---|---|---|
| Android-only Flutter scaffold and launcher name | PASS | `lib/main.dart`, `android/app/src/main/AndroidManifest.xml`; app states recording is unavailable |
| Temporary Android API probe | PASS (compile only) | `a_nvr/phase0` channel in `MainActivity.kt`; see writer and discovery increments below for current behavior |
| Flutter widget tests | PASS | `flutter test`, exit 0, three tests |
| Dart analysis | PASS | `flutter analyze`, exit 0 |
| arm64 debug APK compile | PASS (build only) | `env JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home ./gradlew assembleDebug --offline -Ptarget-platform=android-arm64 --console=plain`, exit 0; `build/app/outputs/apk/debug/app-debug.apk` (ignored local artifact) |
| Full default debug build | NOT RUN to completion | `flutter build apk --debug` was interrupted during Gradle setup; an online Gradle retry was interrupted during artifact download; offline all-ABI Gradle build failed because Flutter debug jars for armeabi-v7a and x86_64 were absent from cache |
| Flutter and Android toolchain | BLOCKED | `flutter doctor -v`, exit 0: Flutter 3.44.6, Dart 3.12.2, Android SDK 36, NDK 28.2.13676358, Java 17; some Android licenses unaccepted; API 37 SDK unavailable locally. Scaffold pins compile/target 36 and min 26 pending API 37 verification |
| Native FFmpeg remux and FGS implementation | PASS (compile only) | One-shot arm64 JNI H.264 RTSP/TCP to MKV `.part` writer and native started connected-device service compiled; real write, cancellation and lifecycle behavior NOT RUN |
| MKV validation, playback and recovery | NOT RUN | No file has been recorded, decoded or published as healthy; `.part` output is deliberately left for review |
| Real camera, route, offline/event/dual-camera, screen-off/BG/PERF | BLOCKED | Samsung S10e is connected on the owner's camera LAN; on-device RTSP details have not yet been supplied for a capture test. All recording gates remain unverified |

## Phase 0 continuation — Samsung S10e and native source build

| Check | Status | Evidence / remaining work |
|---|---|---|
| Connected phone | PASS | `adb devices -l`, exit 0: Samsung SM-G970U1 over USB; Android 12 / API 31, security patch 2023-03-01, build ID SP1A.210812.016. Battery was 5% and USB charging, so no long soak was attempted |
| Feasibility shell install and launch | PASS (shell only) | `adb install -r build/app/outputs/apk/debug/app-debug.apk`, exit 0; `adb shell am start -n com.example.a_nvr/.MainActivity`, exit 0; app process and focused activity observed. Screen was dozing; visual text was not verified |
| Official FFmpeg 9.1 source acquisition | PASS (hash recorded) | Downloaded `https://ffmpeg.org/releases/ffmpeg-9.1.tar.xz` to `/private/tmp`; SHA-256 `1a4d394ae63d190a526cd052eb4415c156b5c5e2df37efab41a7de0b8fde2433`. Independent signature verification NOT RUN |
| Minimal arm64 FFmpeg build | PASS | `ANDROID_HOME=... scripts/ffmpeg/build-android-arm64.sh /private/tmp/a-nvr-ffmpeg-9.1.tar.xz`, exit 0. Build enables RTSP demux, TCP/UDP, H.264 parser and Matroska mux, with GPL/nonfree disabled; configure reported LGPL 2.1 or later. Artifacts under ignored `build/native/ffmpeg-arm64/`; the three shared libraries are now packaged in the local arm64 debug APK |
| 16 KB native ELF/APK alignment | PASS (build check) | NDK `llvm-readelf -l` shows `LOAD` alignment `0x4000` for libavcodec, libavformat and libavutil. Android build-tools `zipalign -c -P 16 -v 4 build/app/outputs/apk/debug/app-debug.apk` reported `Verification successful` |
| Source hash and build-script guard | PASS | `bash -n scripts/ffmpeg/build-android-arm64.sh`, exit 0; passing `README.md` as source archive was rejected with SHA-256 mismatch, exit 1 |
| Packaged native library load on S10e | PASS (load only) | Rebuilt `assembleDebug` with JDK 17 and local FFmpeg libraries, exit 0; `adb install -r`, exit 0; on-device UI hierarchy confirmed `Native FFmpeg libraries loaded` and `Android API 31`. The initial shell showed `Recording unavailable`; a later APK adds the bounded writer test. No stream opened |

The source build initially failed because FFmpeg 9.1 no longer accepts `--disable-postproc`; the script was corrected and rerun successfully. The first APK packaging attempt failed because JNI libraries were not under an ABI directory; the script now stages them in `build/native/jniLibs/arm64-v8a/`. `third_party/notices/` contains the LGPL text and source/build notice. Full release license/component review, native socket routing and actual media tests remain open. The owner's same-LAN camera availability was confirmed verbally; no camera address, credential or media was collected.

## Phase 0 writer increment — 26 December 2026

| Check | Status | Evidence / remaining work |
|---|---|---|
| Per-socket RTSP route source patch | PASS (build only) | `scripts/ffmpeg/rtsp-bind-local-address.patch` passes FFmpeg's `localaddr` to initial TCP socket and rejects cross-origin RTSP redirects; rebuilt FFmpeg 9.1 arm64, exit 0; patch dry-run against clean FFmpeg 9.1 source, exit 0. Actual socket source/route proof NOT RUN |
| JNI writer and native started service | PASS (compile only) | `android/app/src/main/cpp/recording_spike.cpp` and `PhaseZeroRecordingService.kt` built into APK with JDK 17 Gradle `assembleDebug`, exit 0. Writer uses H.264 packet copy, first-keyframe start, bounded 30-second test, explicit cancel and no automatic healthy-file rename. Service starts only from visible user action, owns worker, private output and notification Stop; no Flutter engine needed after start |
| Flutter camera test form | PASS (widget tests) | `flutter test`, exit 0, three tests; `flutter analyze`, exit 0. Input is local to phone; password field obscured and cleared after accepted start; no secret in Intent or status response |
| Writer APK packaging | PASS (build check) | `liba_nvr_writer.so` plus FFmpeg arm64 libs present in local APK; NDK `llvm-readelf` shows `0x4000` LOAD alignment and `zipalign -c -P 16 -v 4` reports `Verification successful` |
| Samsung S10e install | PASS (install only) | Updated debug APK `adb install -r`, exit 0; `am start`, exit 0; device was USB charging at 10% when last checked. No camera test or long screen-lock run yet |
| FR-02/FR-03 and T03–T05 | BLOCKED | Await owner-entered authorized camera IP/path/credentials on the phone, then verify service and output. `.part` must be validated and played before any coverage claim |

The Phase 0 form accepts only private numeric LAN IPv4 endpoints. This spike supports one Wi-Fi camera and one H.264 video stream for at most 30 seconds; dual-camera, event capture, full segment state machine, Keystore persistence, notification permission flow on API 33+, API 37 LAN permission and production recovery remain future work. Keep the phone powered and charging for screen-off tests; screen-off does not mean power-off.

## Phase 0 camera discovery increment — 26 December 2026

| Check | Status | Evidence / remaining work |
|---|---|---|
| Explicit local discovery | PASS (build and widget test) | `OnvifDiscovery.kt` performs a bounded Wi-Fi WS-Discovery probe; `NsdRtspDiscovery.kt` listens briefly for `_rtsp._tcp.` services. Both return only private IPv4 candidates. The UI requires the owner to select a candidate before filling host and port; username and password remain manual. No address sweep or automatic association |
| Flutter and arm64 APK | PASS (build and install only) | After Imou candidate path default: `flutter test`, exit 0, three tests; `flutter analyze`, exit 0; offline Gradle `assembleDebug -Ptarget-platform=android-arm64`, exit 0; `zipalign -c -P 16 -v 4`, exit 0, verification successful; updated APK installed and reopened on Samsung S10e with `adb install -r` and `am start`, both exit 0 |
| Imou Ranger 2 discovery on owner Wi-Fi | BLOCKED | On-device ONVIF probe returned no candidate. After adding mDNS RTSP discovery, the device UI reported `No ONVIF or RTSP service replied`. This establishes only that these two discovery methods did not receive an answer in this test; RTSP reachability and camera capabilities remain UNKNOWN. No camera address or credentials were recorded |
| Real RTSP writer and background gates | NOT RUN | Owner needs to identify the Imou's private IPv4 in the router's connected-device/DHCP list, then enter the address and credentials on the phone and explicitly start the 30-second test. Port/path can be adjusted if the device's local RTSP settings differ. Do not send secrets in chat |

Standard local discovery is a convenience in this Phase 0 test, not a release claim that all Imou models can be auto-detected. The owner must confirm a discovered candidate before use. The form proposes port 554 and an Imou RTSP path, which may require correction for this camera's firmware. No RTSP recording, route or locked-screen behavior has been verified yet.

## Phase 0 owner-requested LAN endpoint probe — 27 December 2026

The owner reports that OmniNVR finds the camera on the same Wi-Fi and requests automatic IP detection in A-NVR. This adds an explicit Phase 0 diagnostic probe only; production automatic discovery remains the optional later feature in `docs/10_CAMERA_COMPATIBILITY.md`. It does not authorize camera association without confirmation or change P0 recording gates.

| Check | Status | Evidence / remaining work |
|---|---|---|
| Scoped Wi-Fi RTSP endpoint probe | PASS (compile only) | `LanRtspDiscovery.kt` checks ports 554 and 8554 on at most the phone's own private Wi-Fi /24 using that Android `Network`'s socket factory; 12 workers, 250 ms connect timeout, 12 s overall deadline, 16-candidate cap. An open port is only a candidate; owner selection remains required. Offline Gradle `assembleDebug -Ptarget-platform=android-arm64`, exit 0 |
| Initial scanner APK install | PASS (install only) | `adb install -r build/app/outputs/apk/debug/app-debug.apk`, exit 0 on Samsung S10e. The next ADB action to open/test the scanner was rejected by automatic approval review because its usage limit was reached; the reviewer stated this was not a safety determination |
| Owner-operated scanner result | PASS (candidate display only) | The owner tapped Detect on the S10e and reported the `Select your camera candidate` screen with an IP candidate. Exact address was not shared or recorded. Camera identity, RTSP service, credentials, media and native route are still NOT VERIFIED; owner was asked to match the candidate locally against OmniNVR before starting capture |
| Owner-requested candidate autofill | PASS (UI and widget test) | Selecting a discovered endpoint fills host, discovered RTSP port and an editable Imou candidate path. Username and password are left empty and cleared on new selection; a widget test confirms even previously entered credentials are cleared. Four Flutter widget tests passed (`flutter test`, exit 0); `flutter analyze`, exit 0. The path is a template, not a verified camera setting |
| Updated scanner APK on S10e | PASS (build, install and UI selection only) | Offline arm64 Gradle `assembleDebug`, exit 0; `zipalign -c -P 16 -v 4`, exit 0, verification successful; `adb install -r`, exit 0; `am start`, exit 0. On-device UI showed `Endpoint filled` after candidate selection. Temporary UI dump removed from phone. Selected camera identity, RTSP authentication, output and native route remain NOT VERIFIED |

No camera address, credentials or media were recorded in the repository. A failed port probe does not prove the camera absent: it may use another port, have RTSP disabled or be separated by Wi-Fi client isolation. No actual capture or route evidence yet.

## Phase 0 two-camera discovery check — 27 December 2026

The owner reports both cameras powered and the Meari S1 Plus listed among router clients. [OmniNVR's Play listing](https://play.google.com/store/apps/details?id=com.omninvr.cctv.ipcamera.nvr) says its discovery uses ONVIF WS-Discovery and subnet sweeps. [Meari's S1 Plus page](https://www.meari.com/en/products/S1Plus/) advertises RTSP but does not state this unit's active port or accessible stream URI. Neither statement proves that this firmware exposes a reachable local endpoint.

| Check | Status | Evidence / remaining work |
|---|---|---|
| Broader ONVIF probe | PASS (build and device attempt only) | `OnvifDiscovery.kt` now sends bounded unfiltered, `tds:Device`, and `dn:NetworkVideoTransmitter` WS-Discovery probes. Offline arm64 Gradle `assembleDebug`, exit 0; installed on S10e with `adb install -r`, exit 0. The subsequent A-NVR scan still showed one endpoint, so two-camera discovery is NOT VERIFIED |
| Persistent candidate list | PASS (widget and device display) | A-NVR now keeps found endpoint rows and count visible after selection; selecting one fills endpoint fields while clearing credentials. `flutter test`, exit 0, five tests after a scroll-position test correction; `flutter analyze`, exit 0; offline arm64 Gradle `assembleDebug`, exit 0; `zipalign -c -P 16 -v 4`, exit 0, verification successful; `adb install -r`, exit 0. Final S10e scan showed `Found 1 possible endpoint` and one `Camera endpoint` row. This confirms UI behavior only, not camera identity |
| OmniNVR comparison on same S10e | PASS (UI inspection only) | An owner-requested temporary screenshot of OmniNVR's full detection view showed a badge of two entries. One entry reported a model in the [Imou Ranger 2 family](https://files.asbis.com/IMOU/BG/Camera/IPC-K2ECP-3H1W.pdf); the other was the TP-Link router gateway presented as a generic device, so the badge is not proof of two cameras. An existing RTSP tile was marked offline/unreachable. The screenshot was deleted from temporary storage and no address, serial, password or media was copied into Git. The earlier count-only UI inspection saw only part of the list and incorrectly suggested one total entry; this row supersedes that interpretation |
| Identify candidate and locate second camera | BLOCKED | OmniNVR's screen identified one Imou-family ONVIF result and one router false positive; the Meari S1 Plus was not identified there. Owner reported Meari in router client list but could not open the admin page to compare addresses. S10e Wi-Fi prefix length was `/24`; A-NVR scans at most that private /24. Meari's route, local RTSP port/service and identity remain unverified. Do not claim model identity from an open port |
| Meari app and local protocol check | BLOCKED | Owner uses the Meari app for S1 Plus. The [official Android app](https://play.google.com/store/apps/details?id=com.ppstrong.weeye) package was not installed for the connected S10e user (`adb shell pm path com.ppstrong.weeye`, exit 1), so its camera settings could not be inspected there. Owner checked the Meari camera settings on their other phone and found no RTSP, ONVIF or NVR switch. The [S1 Plus specification](https://www.meari.com/en/products/S1Plus/) lists RTSP and NVR storage, but calls its interface protocol private and does not document an enabled RTSP endpoint or ONVIF service. Actual local stream capability remains UNKNOWN; no credentials or addresses were requested for Git |
| Router administration reachability | FAIL (HTTP/HTTPS only) | The owner-supplied router address matched the S10e Wi-Fi default gateway and the phone's `/24`. An on-phone ping succeeded; TCP connect probes to ports 80 and 443 each failed. Router management access may be disabled, filtered or on another port; this result does not show camera LAN traffic failing. No router page contents or credentials were read |
| Real capture and dual-camera gates | NOT RUN | No RTSP authentication, first keyframe, `.mkv.part` validation, route proof, background or two-camera capture test has passed |

## Phase 0 Start feedback — 27 December 2026

The owner reported that tapping `Start 30-second test` appeared to do nothing, while OmniNVR connected to the Imou camera again. A-NVR previously showed the state only above the long form and refreshed it only immediately after the asynchronous service request. The prior tap's native outcome is UNKNOWN; a private output-directory check found zero test files but does not identify the failure point. No camera credentials, addresses, raw logs or media were collected.

| Check | Status | Evidence / remaining work |
|---|---|---|
| Visible Start feedback and manual result refresh | PASS (build and UI tests) | `lib/main.dart` now shows request acceptance or a sanitized error beside Start, with `Refresh test result` nearby. `test/widget_test.dart` covers accepted and rejected requests. `dart format`, exit 0; `flutter test`, exit 0, six tests; `flutter analyze`, exit 0 |
| Updated arm64 APK on S10e | PASS (build/install only) | Offline Gradle `assembleDebug -Ptarget-platform=android-arm64`, exit 0; `adb install -r`, exit 0; `am start`, exit 0. Sanitized UI inspection showed `Capture state: IDLE` on the installed app. The new Refresh control is below the current visible viewport, so physical interaction with it is pending |
| Imou capture after feedback update | FAIL | Owner entered camera details on the S10e and started the test; the result was `CAPTURE_FAILED`. A-NVR still has no validated RTSP media, socket-route or background result |

The owner then started the test on S10e. The visible state reached `CONNECTING`; after refreshing, it became `CAPTURE_FAILED`. Counting the app-private Phase 0 directory found zero files. This proves the Start request reached the native service but does not identify whether RTSP open, stream inspection or an earlier media step failed. OmniNVR connected to the camera separately, which does not establish that A-NVR used the same endpoint, path or camera credentials.

| Check | Status | Evidence / remaining work |
|---|---|---|
| First owner-entered capture attempt | FAIL | S10e A-NVR UI showed `CONNECTING`, then `CAPTURE_FAILED` on manual refresh. Private output file count: 0. No validated clip or socket-route evidence |
| Sanitized native failure stages | PASS (build and UI tests) | `recording_spike.cpp` now returns distinct integer outcomes for RTSP open failure, stream-info failure and no video packets written. The service exposes only fixed state codes; the UI explains them without forwarding URL, address, credentials or native parser logs. `flutter test`, exit 0, seven tests; `flutter analyze`, exit 0; offline arm64 Gradle `assembleDebug`, exit 0; `zipalign -c -P 16 -v 4`, exit 0, verification successful; `adb install -r` and `am start`, both exit 0. A repeat camera test is pending |

## Phase 0 first private clip — 27 December 2026

The repeat Imou test reached the native writer and ended with `CLIP_PENDING_VALIDATION`. A-NVR retained two private `.mkv.part` files (about 8.2 and 8.3 MB); neither was renamed, deleted, copied to Git, or published. The `CAPTURING_UNVERIFIED` state in that build was set before native RTSP open, so it did not itself prove video arrival; it is replaced by `RUNNING_UNVERIFIED` in the next APK. The nonzero file sizes plus the completed writer result are evidence of written bytes, not proof of full playback or background reliability.

| Check | Status | Evidence / remaining work |
|---|---|---|
| FFmpeg local file output | PASS (build and device write) | The earlier minimal build had `CONFIG_FILE_PROTOCOL 0`, explaining why `avio_open` could not create a file. `scripts/ffmpeg/build-android-arm64.sh` now enables `file` and checks `CONFIG_FILE_PROTOCOL 1`; pinned FFmpeg 9.1 rebuild exit 0. RTSP demuxer and Matroska muxer remain enabled; libavformat ELF LOAD alignment remains `0x4000`. Packaged libavformat SHA-256 matched rebuilt library; offline arm64 Gradle `assembleDebug`, exit 0; APK `zipalign -c -P 16 -v 4`, exit 0 |
| Bounded owner-entered Imou test | PASS (write only) | S10e service ended in `CLIP_PENDING_VALIDATION`; private directory contained two retained `.mkv.part` files, both nonzero (about 8.2 and 8.3 MB). No file is marked healthy. Duration, actual native socket route, full decode/playback, screen-lock behavior and recovery remain NOT RUN |
| Host clip inspection | BLOCKED | Automatic approval review rejected USB transfer of private camera footage from S10e to development computer for `ffprobe`, because that sensitive movement was not specifically authorized. No clip was transferred. A local host `ffprobe` was built from pinned source for diagnostics but never run on camera media; initial `make ffmpeg ffprobe` exited 2 because ffmpeg target was unavailable, subsequent `make ffprobe` exited 0. Host playback check NOT RUN |
| On-device metadata inspection | PASS (limited) | `PhaseZeroClipProbe.kt` uses Android `MediaExtractor` on the newest retained private `.part`, checks H.264 video track dimensions and two nonempty samples with nondecreasing timestamps, and reports only a fixed result. The S10e displayed `Newest private clip metadata passed on this phone. Playback remains unverified.` No media transfer, rename, deletion or full decode occurred. With two retained files, the check chooses newest by modification time (filename breaks ties); older file remains uninspected |
| UI/service wording and tests | PASS (build and device check) | Pre-open `CAPTURING_UNVERIFIED` replaced by `RUNNING_UNVERIFIED`; the status cannot imply confirmed packets. UI can check newest private clip without reentering credentials. `flutter test`, exit 0, nine tests; `flutter analyze`, exit 0; offline arm64 Gradle `assembleDebug`, exit 0; S10e `adb install -r` and launch, exit 0. Final APK alignment check exit 0 |

## Phase 0 visible state correction — 27 December 2026

The owner saw `RUNNING_UNVERIFIED` after the test. On the connected S10e, the visible label still showed that prior state until `Refresh test result` was tapped; the actual service state then displayed `CONTAINER_METADATA_OK`. This was stale UI, not a new native capture failure. `RUNNING_UNVERIFIED` means the one-shot writer is active, before any clip is considered validated.

| Check | Status | Evidence / remaining work |
|---|---|---|
| Native-to-visible-UI state updates | PASS (widget/build; live transition NOT RUN) | The service now publishes only fixed state codes to optional listeners; `MainActivity` attaches a listener while resumed and removes it on pause. Flutter receives an event and updates the state without polling. The started native service continues independently of the Activity or MethodChannel. `flutter test`, exit 0, ten tests including a native-to-Dart state event; `flutter analyze`, exit 0; offline arm64 Gradle `assembleDebug`, exit 0; S10e install/launch, exit 0; APK 16 KB zip alignment check, exit 0. A new camera test is needed to verify a physical `RUNNING_UNVERIFIED` to terminal-state transition while the screen stays open |

## Phase 0 motion notification clarification — 28 December 2026

Owner confirmed that a movement alert labeled `LC` is issued by **OmniNVR** (the Android notification settings page identified the app). This is independent of A-NVR. The Phase 0 A-NVR APK has only a foreground `A-NVR capture test` notification and a bounded continuous RTSP writer; no camera event subscription, motion detector, phone notification interception or event-only recording is implemented. The prior S10e result after manual Refresh was `CONTAINER_METADATA_OK`; `RUNNING_UNVERIFIED` is a temporary writer state, not an error or proof of event capture. Do not use OmniNVR notifications as evidence for EV gates or substitute them for authenticated camera-native events.

| Check | Status | Evidence / remaining work |
|---|---|---|
| Notification source attribution | PASS (owner check) | Owner long-pressed the movement alert and identified OmniNVR on Android's notification settings page. No notification content, address, credential or media was copied into Git |
| Fresh S10e inspection and end-to-end event test | BLOCKED (event only) | Initial ADB metadata-only check was rejected before execution because automatic approval review hit a usage limit; no alternate route was used. A later normal-path `adb get-state`, install and sanitized UI checks succeeded. A-NVR capture was retested below. Native camera event capability and actual event media remain NOT RUN |
| Progress wording and return-to-app refresh | PASS (local tests and device result) | `lib/main.dart` now explicitly says `RUNNING_UNVERIFIED` is test progress with no clip result, and that other camera apps' motion alerts do not control the 30-second test. Flutter refreshes the native state once on resume as well as receiving visible native events; there is no UI polling or recorder dependency. `flutter test`, exit 0, 11 tests; `flutter analyze`, exit 0; offline arm64 Gradle `assembleDebug`, exit 0; APK `zipalign -c -P 16 -v 4`, exit 0. Later ADB install/launch on S10e both exit 0. Owner started another camera test; without agent tapping Refresh the top status showed `CONTAINER_METADATA_OK` when inspected after the bounded interval. Agent did not observe the precise transition moment; automatic event delivery versus owner refresh is not independently isolated. Home/reopen returned to `CONTAINER_METADATA_OK` without starting another test. Lower-form progress explanation was not physically inspected during the active interval |
| Latest private file evidence | PASS (metadata only) | After owner-started test, the S10e app-private Phase 0 directory contained six retained `.mkv.part` files of about 7.9–9.0 MB each, versus two observed earlier. Exact ownership of the four additional files and full media duration/playback were not established. No media was opened, copied, deleted or marked healthy. No route, screen-lock or camera-event gate passed |

## Phase 0 decoder and native route increment — 28 December 2026

| Check | Status | Evidence / remaining work |
|---|---|---|
| On-phone full decode of retained clip | PASS (device, limited scope) | `PhaseZeroClipDecoder.kt` runs a bounded one-shot Android `MediaExtractor` + `MediaCodec` H.264 decode on the newest private `.mkv.part`; ordinary recording remains compressed-packet copy. It requires decoder end-of-stream, at least two decoded frames and >=25 s video timestamp span. S10e UI returned `DECODE_OK` after tapping `Decode newest private clip on phone`. No media left the phone and no file was renamed/deleted. Visual playback, seeking, audio and other clips NOT RUN. Flutter widget tests 12/12 and `flutter analyze` exit 0; offline arm64 Gradle `assembleDebug`, APK `zipalign -c -P 16 -v 4`, S10e install/launch all exit 0 |
| Connected native RTSP socket source check | PASS (build; physical route pending) | New `scripts/ffmpeg/rtsp-verify-local-address.patch` compares `getsockname` of the connected TCP RTSP socket against the route-selected local IPv4 and fails closed without logging either address. Patch dry-run, script syntax check, pinned FFmpeg 9.1 rebuild, offline arm64 Gradle build, packaged libavformat SHA match and APK alignment all exit 0. Rebuilt APK installed on S10e. The next owner-started capture is pending; only that run can establish the positive native route evidence |
| Short capture classification | PASS (unit/build; device NOT RUN) | `phase0_completion.h` requires both wall-clock and source timestamp span of at least 25 s for a requested 30 s test, plus at least one packet and a successful trailer; cancellation and write failure remain distinct. Short output stays `.part` and reports `SHORT_CAPTURE`, never completed. Host `c++ -std=c++17 -Wall -Wextra -Werror` completion assertions exited 0 after switching to available C headers; earlier two compiler attempts failed on unavailable C++ standard headers. Flutter tests 13/13 and analysis exit 0; offline arm64 Gradle build and APK alignment exit 0. Physical short-stream injection NOT RUN |
| Private visual playback check | PASS (build/install only) | New non-exported `PhaseZeroPlaybackActivity` explicitly opens only the newest app-private `.mkv.part` through a file descriptor after a user tap, uses Android `MediaPlayer`/surface, shows fixed started/completed/failed status, and never starts/stops the recorder. Flutter tests 14/14, analysis, offline arm64 build and APK alignment exit 0; combined APK installed and launched on S10e (`adb install -r` / `am start`, both exit 0). Visual playback/seek NOT RUN: the phone was on Android's notification shade and the owner had not yet tapped the visible playback action. No media left the phone |

Automatic approval review rejected a proposed Android UI dump intended only to count filled form fields: the full hierarchy could transfer camera addresses or credentials to the host before filtering. That check was not executed or retried through another route. The pending owner-started route test remains the next physical action.

## Phase 0 visible refresh and latest S10e run — 28 December 2026

| Check | Status | Evidence / remaining work |
|---|---|---|
| Latest owner-started capture lifecycle | PASS (limited metadata) | `adb devices -l`, exit 0; A-NVR MainActivity was focused. The app-private Phase 0 directory gained a 4,416,356-byte `.mkv.part` file modified at 11:43 local time, and `dumpsys activity services` found no active A-NVR capture service afterward. File size does not prove duration, complete muxing, camera identity, or healthy coverage. No footage or credentials left the phone |
| Latest capture terminal result | BLOCKED | Owner reported that tapping `Refresh test result` appeared to do nothing. The prior APK showed no acknowledgment when the returned code was unchanged. The exact terminal state of the 11:43 run was not retrieved before installing the revised APK; it must not be inferred from file size. A fresh owner-started run is pending |
| Visible refresh feedback | PASS (widget/build/install; physical result pending) | Manual refresh now displays `Latest native result: <fixed code>` even when unchanged, plus an unavailable message on bridge failure. `flutter test`, exit 0, 15 tests including unchanged-state refresh; `flutter analyze`, exit 0; offline arm64 Gradle `assembleDebug`, exit 0; APK 16 KB `zipalign`, exit 0; S10e `adb install -r` and launch, exit 0. The new button's actual on-device text has not yet been owner-confirmed |
| Unexpected worker exit classification | PASS (build; fault injection NOT RUN) | `PhaseZeroRecordingService` now publishes sanitized `CAPTURE_FAILED` on an unexpected exception and, in `finally`, resolves any remaining transient state to `STOPPED` or `CAPTURE_FAILED` before stopping the service. Kotlin APK compile exit 0. Physical exception injection and locked/background lifecycle remain NOT RUN |

The refreshed UI requires the owner to rerun the camera test with device credentials entered on the phone. The app does not retain the password after an accepted Start. Route-positive proof on the patched FFmpeg build and visual playback remain pending. Keep every `.mkv.part` untrusted.

A fresh owner-started run then began on the revised APK at about 11:50 local time. While it ran, Android reported the A-NVR foreground capture service active and the new app-private `.mkv.part` at 524,288 bytes. Roughly 30 seconds later, the service was absent and the file had grown to 9,038,005 bytes. A local, temporary Android debugger attachment read only the allowlisted fixed `PhaseZeroRecordingService.state` value and returned `CONTAINER_METADATA_OK` (Java tool exit 0); the debugger port was removed. Since this APK includes the connected RTSP TCP socket source-address check, the successful native writer result is positive evidence that the RTSP socket's local address matched the selected Wi-Fi address for this run. The result establishes a bounded RTSP packet-copy test and container metadata. It does not prove the endpoint is specifically the Imou or any background, event or dual-camera gate. No footage, credentials or camera address was read through the debugger or copied to the host.

The owner then opened A-NVR's private playback screen. Android's focused Activity was `PhaseZeroPlaybackActivity`; a separate temporary debugger attachment read only its allowlisted status text, `Playback completed` (Java tool exit 0), and the owner independently reported that video visibly played and completed. The debugger port was removed. This is a PASS for visual playback of the newest private test clip on the S10e, not a production healthy-file publish, seeking test, recording library or long-run reliability result. The next owner-started test will lock the screen during capture to check service independence.

The owner started another capture for a background check at about 11:58 local time. A-NVR's foreground service was observed active about 24 seconds after its start; an ADB power-key action was sent near the end of the bounded run. Afterward the service had stopped, a new private `.mkv.part` was 6,775,556 bytes, and the fixed native state again read `CONTAINER_METADATA_OK` (Java debugger tool exit 0; temporary port removed). The later power check reported `mWakefulness=Awake` and the screen on. Because the screen's noninteractive state was not observed during capture, mark this locked-screen gate **NOT RUN conclusively**, despite the successful clip result. A follow-up test asks the owner to lock immediately after Start and leave it locked for 45 seconds.

The owner completed that immediate-lock test at about 12:00 local time and confirmed the S10e stayed locked for 45 seconds. During the run, `dumpsys power` reported `mWakefulness=Dozing` while Android still reported `PhaseZeroRecordingService` as an active foreground service (about 26 seconds after its start). Its newest private `.mkv.part` was 6,291,456 bytes at that observation; after the service stopped, the phone was still Dozing, the file was 7,860,838 bytes, and the fixed native state read `CONTAINER_METADATA_OK` (temporary Java debugger tool exit 0; port removed). The owner opened this newest clip and reported visible playback to completion; a separate allowlisted debugger check observed `Playback started` then `Playback completed` (both Java tool calls exit 0; port removed). This is PASS for bounded Phase 0 locked-screen capture, metadata and visual playback on this S10e/Wi-Fi path. Task swipe, longer unattended recording, no-WAN/manual hotspot, event capture and dual-camera background tests remain NOT RUN; no general background reliability claim is made.

Automatic approval review rejected an attempt to print and temporarily store the actual OmniNVR camera addresses for comparison, citing private-IP exposure. The safer count-only comparison above completed; no addresses were shared or committed.

## Phase 0 Stop and fixed-state recovery increment — 28 December 2026

| Check | Status | Evidence / remaining work |
|---|---|---|
| Fixed state policy and private journal | PASS (unit/build/device inspection) | `PhaseZeroStatePolicy` maps unfinished states after process restart to `INTERRUPTED` and preserves terminal results. The service stores only a fixed state code in app-private preferences; S10e inspection showed `IDLE` after install and `STOPPED` after the owner test, with no endpoint or credential. Pure Java policy assertions compiled and ran, both exit 0; Flutter widget tests 16/16, exit 0; offline arm64 Gradle `assembleDebug`, exit 0; 16 KB APK alignment check exit 0; S10e install/launch exit 0. Physical process death during active capture NOT RUN |
| Stop before worker and duplicate Start guard | PASS (code/build; early race injection NOT RUN) | Stop now clears pending work and reaches `STOPPED` when no worker exists. A repeated Start without a new request leaves an active test alone. Unexpected service destruction maps transient state to `INTERRUPTED`. Kotlin and Java APK compile exit 0; direct race injection still pending |
| Real Imou Stop while writing | PASS (bounded Phase 0 test) | Owner tapped Stop shortly after Start and reported `STOPPED`. During run Android showed the foreground service and private journal `RUNNING_UNVERIFIED`; afterward no A-NVR service remained, journal held `STOPPED`, and the newest app-private output was a 1,166,972-byte `.mkv.part`. It was not renamed, published or copied to the host. This does not verify every native cancellation race |
| Force-stop after completed Stop | PASS (limited lifecycle) | `adb shell am force-stop com.example.a_nvr`, exit 0, left no app process or capture service. Reopening MainActivity, exit 0, restored private fixed result `STOPPED` and did not start a service. This tests explicit stop behavior after an already stopped run, not active-recording process death |

The Imou identity for the played test clip is owner-confirmed visually. The Phase 0 spike still supports only one bounded 30-second camera test; dual ingest, camera-native event feed, manual hotspot and long unattended background tests remain open.

## Phase 0 recent-task swipe and stale-state reconciliation — 28 December 2026

| Check | Status | Evidence / remaining work |
|---|---|---|
| Owner recent-task swipe during Imou capture | PASS (short capture and playback) | Owner started a 30-second Imou test, swiped only A-NVR from Recents, waited about 40 seconds and reopened it. The screen reported `CONTAINER_METADATA_OK`; later app-private journal held the same fixed code, no capture service remained, and a new 6,857,116-byte `.mkv.part` was present. Owner then opened the newest clip and reported visible video through `Playback completed`. An earlier journal read caught `RUNNING_UNVERIFIED` before the final result; that was an intermediate observation and does not establish a failure. No long task-swipe reliability claim |
| Stale transient state on status request | PASS (unit/build/install; physical fault injection below) | New policy maps a transient `CONNECTING`/`RUNNING_UNVERIFIED`/`STOPPING` state to `INTERRUPTED` if the native service is absent; `QUEUED` is exempt during legal startup. Flutter shows an explicit interrupted/partial-file message. Pure Java policy assertions compiled/ran, exit 0; Flutter tests 16/16 and analysis exit 0; offline arm64 Gradle build, APK 16 KB alignment, S10e install and launch exit 0 |

## Phase 0 controlled process-death check — 28 December 2026

The first test-only `run-as kill` command returned `unknown pid` (exit 1) and did not interrupt the 30-second run. No result was attributed to that failed injection. For the next owner-started test, a bounded local script watched only the app-private fixed state code and issued Android's package-targeted `am crash com.example.a_nvr` immediately when it reached `RUNNING_UNVERIFIED`; the command exited 0. After the crash no A-NVR capture service remained, the private journal still held `RUNNING_UNVERIFIED`, and the new 6,627,041-byte output remained `.mkv.part`. On reopening, the owner observed `INTERRUPTED`; the private journal also held `INTERRUPTED`, and no recorder service restarted. This is PASS for one controlled process-death classification and explicit-restart policy, not proof of automatic file repair, valid playback of the interrupted prefix or long-run recovery. No media or credentials left the phone.

### Router model evidence — 27 December 2026

The owner supplied a router-label photo identifying **TP-Link TL-WR850N Ver. 3.0**. The photo contains wireless access details and is kept outside the repository; no label identifiers or passwords are transcribed here. The [TP-Link V3 guide](https://static.tp-link.com/2019/201910/20191011/TL-WR850N%28SP%29_3.0_UG.pdf) documents `tplinkwifi.net`, client information under `Basic > Network Map` and `Advanced > Wireless > Statistics`, and a Local Management setting that can restrict management by device or change the HTTP/HTTPS ports. On the S10e, the router gateway answered ping but TCP ports 80 and 443 did not accept connections; router administration and Meari endpoint verification remain BLOCKED. No router reset, firmware change, network configuration change or login attempt was made.

Android 17/API 37 direct LAN access requires the `ACCESS_LOCAL_NETWORK` runtime permission when targeting 37; this scaffold targets 36 until SDK 37 is installed and the permission path is implemented. `connectedDevice` is only a candidate FGS type and must meet its prerequisites before a service is started. Sources: [Android local network permission](https://developer.android.com/privacy-and-security/local-network-permission), [foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types).

For the physical gate, connect an Android test phone and the two authorized cameras. Record device build and camera firmware privately; test one then two RTSP sources on Wi-Fi with WAN disconnected and on a user-managed hotspot, verify native socket route and camera-origin events, then inspect actual playable MKV/JPEG outputs. Repeat with mobile data on/off, screen locked and task swiped; run the required long screen-off and thermal checks. Keep credentials, IPs and media out of Git.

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
