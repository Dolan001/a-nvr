# FFmpeg source and build notice (Phase 0)

The optional local arm64 feasibility build uses FFmpeg 9.1, downloaded from
https://ffmpeg.org/releases/ffmpeg-9.1.tar.xz . The source archive SHA-256 is
`1a4d394ae63d190a526cd052eb4415c156b5c5e2df37efab41a7de0b8fde2433`.
It is configured with GPL, nonfree, and version-3 features disabled and reports
"LGPL version 2.1 or later". The accompanying LGPL text is in
`FFmpeg-LGPL-2.1.txt`.

Rebuild the corresponding shared libraries with
`scripts/ffmpeg/build-android-arm64.sh /path/to/ffmpeg-9.1.tar.xz` using Android
NDK 28.2.13676358. The checked-in script holds the complete configure options and applies
`scripts/ffmpeg/rtsp-bind-local-address.patch` for per-socket route binding
and same-origin RTSP redirects, then
`scripts/ffmpeg/rtsp-verify-local-address.patch` to reject a connected RTSP
socket whose numeric local address differs from the selected route.
The build's `build/native/ffmpeg-arm64-build/config.mak` and generated
`build/native/ffmpeg-arm64-build/config_components.h` record the effective
components, including RTSP input, Matroska output, the local file protocol,
H.264 decode, MJPEG still-image encode and libswscale. Ordinary recording still
remuxes compressed packets without decoding or re-encoding video; the decoder
and MJPEG encoder are used only for an explicitly requested still image.
Build output and source are ignored by Git; no downloaded executable binaries
are accepted as a substitute for the source build.

This is a feasibility configuration, not a completed release license review.
Before any distributable release, review enabled components, dependency and
copyright notices, corresponding source availability, replacement/relinking
instructions, and 16 KB APK zip and ELF alignment for every shipped ABI.
