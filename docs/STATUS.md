# Implementation status
Initial planning baseline — 26 December 2026. Phase 0 implementation began on the `dolan` branch; current evidence is below.

Project and Android launcher display name: **A-NVR**. The launcher label is set in the Android manifest; device display verification is NOT RUN.

| Phase | Status | Evidence |
|---|---|---|
| 0 | BLOCKED | Shell build and widget checks pass; native remux, FGS and physical gates remain NOT RUN |
| 1 | NOT RUN | pending |
| 2 | NOT RUN | pending |
| 3 | NOT RUN | pending |
| 4 | NOT RUN | pending |
| 5–6 | DEFERRED | optional |

## Current next action
Phase 0 only. Integrate the locally source-built LGPL FFmpeg libraries with a JNI remux spike and legitimate native started foreground service, then test synthetic and authorized real RTSP sources. Verify camera capabilities, actual socket route, playback, cancellation and screen-off operation. Do not proceed to production UI until the gate has evidence.

## Phase 0 evidence — 26 December 2026

| Check | Status | Evidence / remaining work |
|---|---|---|
| Android-only Flutter scaffold and launcher name | PASS | `lib/main.dart`, `android/app/src/main/AndroidManifest.xml`; app states recording is unavailable |
| Temporary Android API probe | PASS (compile only) | `a_nvr/phase0` channel in `MainActivity.kt`; UI has no recording command or writer |
| Flutter widget tests | PASS | `flutter test`, exit 0, two tests |
| Dart analysis | PASS | `flutter analyze`, exit 0 |
| arm64 debug APK compile | PASS (build only) | `env JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home ./gradlew assembleDebug --offline -Ptarget-platform=android-arm64 --console=plain`, exit 0; `build/app/outputs/apk/debug/app-debug.apk` (ignored local artifact) |
| Full default debug build | NOT RUN to completion | `flutter build apk --debug` was interrupted during Gradle setup; an online Gradle retry was interrupted during artifact download; offline all-ABI Gradle build failed because Flutter debug jars for armeabi-v7a and x86_64 were absent from cache |
| Flutter and Android toolchain | BLOCKED | `flutter doctor -v`, exit 0: Flutter 3.44.6, Dart 3.12.2, Android SDK 36, NDK 28.2.13676358, Java 17; some Android licenses unaccepted; API 37 SDK unavailable locally. Scaffold pins compile/target 36 and min 26 pending API 37 verification |
| Native FFmpeg remux, MKV validation, cancellation, playback, FGS | NOT RUN | No JNI recorder or recording service yet; no production fake recorder |
| Real camera, route, offline/event/dual-camera, screen-off/BG/PERF | BLOCKED | Samsung S10e connected in later check, but no writer or camera access path in app. All recording gates remain unverified |

## Phase 0 continuation — Samsung S10e and native source build

| Check | Status | Evidence / remaining work |
|---|---|---|
| Connected phone | PASS | `adb devices -l`, exit 0: Samsung SM-G970U1 over USB; Android 12 / API 31, security patch 2023-03-01, build ID SP1A.210812.016. Battery was 5% and USB charging, so no long soak was attempted |
| Feasibility shell install and launch | PASS (shell only) | `adb install -r build/app/outputs/apk/debug/app-debug.apk`, exit 0; `adb shell am start -n com.example.a_nvr/.MainActivity`, exit 0; app process and focused activity observed. Screen was dozing; visual text was not verified |
| Official FFmpeg 9.1 source acquisition | PASS (hash recorded) | Downloaded `https://ffmpeg.org/releases/ffmpeg-9.1.tar.xz` to `/private/tmp`; SHA-256 `1a4d394ae63d190a526cd052eb4415c156b5c5e2df37efab41a7de0b8fde2433`. Independent signature verification NOT RUN |
| Minimal arm64 FFmpeg build | PASS | `ANDROID_HOME=... scripts/ffmpeg/build-android-arm64.sh /private/tmp/a-nvr-ffmpeg-9.1.tar.xz`, exit 0. Build enables RTSP demux, TCP/UDP, H.264 parser and Matroska mux, with GPL/nonfree disabled; configure reported LGPL 2.1 or later. Artifacts under ignored `build/native/ffmpeg-arm64/`; the three shared libraries are now packaged in the local arm64 debug APK |
| 16 KB native ELF/APK alignment | PASS (build check) | NDK `llvm-readelf -l` shows `LOAD` alignment `0x4000` for libavcodec, libavformat and libavutil. Android build-tools `zipalign -c -P 16 -v 4 build/app/outputs/apk/debug/app-debug.apk` reported `Verification successful` |
| Source hash and build-script guard | PASS | `bash -n scripts/ffmpeg/build-android-arm64.sh`, exit 0; passing `README.md` as source archive was rejected with SHA-256 mismatch, exit 1 |
| Packaged native library load on S10e | PASS (load only) | Rebuilt `assembleDebug` with JDK 17 and local FFmpeg libraries, exit 0; `adb install -r`, exit 0; on-device UI hierarchy confirmed `Native FFmpeg libraries loaded`, `Android API 31`, `Recording unavailable`. Temporary UI dump removed from phone. No stream opened |

The source build initially failed because FFmpeg 9.1 no longer accepts `--disable-postproc`; the script was corrected and rerun successfully. The first APK packaging attempt failed because JNI libraries were not under an ABI directory; the script now stages them in `build/native/jniLibs/arm64-v8a/`. `third_party/notices/` contains the LGPL text and source/build notice. Full release license/component review, native socket routing and actual media tests remain open. The owner's same-LAN camera availability was confirmed verbally; no camera address, credential or media was collected.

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
