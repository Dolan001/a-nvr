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
