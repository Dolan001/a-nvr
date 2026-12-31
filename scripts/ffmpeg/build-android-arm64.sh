#!/usr/bin/env bash
set -euo pipefail

# Official source: https://ffmpeg.org/releases/ffmpeg-9.1.tar.xz
# Build artifacts stay under build/ and are not committed.
expected_sha256=1a4d394ae63d190a526cd052eb4415c156b5c5e2df37efab41a7de0b8fde2433
source_archive=${1:?Pass the downloaded ffmpeg-9.1.tar.xz path}
repo_root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
android_sdk=${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK directory}
ndk_root="$android_sdk/ndk/28.2.13676358"
toolchain="$ndk_root/toolchains/llvm/prebuilt/darwin-x86_64/bin"
source_root="$repo_root/build/native/ffmpeg-9.1"
build_root="$repo_root/build/native/ffmpeg-arm64-build"
install_root="$repo_root/build/native/ffmpeg-arm64"

actual_sha256=$(shasum -a 256 "$source_archive" | awk '{print $1}')
if [[ "$actual_sha256" != "$expected_sha256" ]]; then
  echo 'FFmpeg source SHA-256 mismatch' >&2
  exit 1
fi
if [[ ! -x "$toolchain/aarch64-linux-android26-clang" ]]; then
  echo 'Pinned NDK r28.2 arm64 compiler is unavailable' >&2
  exit 1
fi

mkdir -p "$repo_root/build/native" "$build_root" "$install_root"
if [[ ! -d "$source_root" ]]; then
  tar -xJf "$source_archive" -C "$repo_root/build/native"
fi
if ! grep -q "A-NVR: bind the RTSP control socket" "$source_root/libavformat/rtsp.c"; then
  patch -d "$source_root" -p1 < "$repo_root/scripts/ffmpeg/rtsp-bind-local-address.patch"
fi
if ! grep -q "A-NVR: prove the connected native TCP socket" "$source_root/libavformat/rtsp.c"; then
  patch -d "$source_root" -p1 < "$repo_root/scripts/ffmpeg/rtsp-verify-local-address.patch"
fi
cd "$build_root"
"$source_root/configure" \
  --prefix="$install_root" \
  --target-os=android --arch=aarch64 --enable-cross-compile \
  --sysroot="$ndk_root/toolchains/llvm/prebuilt/darwin-x86_64/sysroot" \
  --cc="$toolchain/aarch64-linux-android26-clang" \
  --ld="$toolchain/aarch64-linux-android26-clang" \
  --ar="$toolchain/llvm-ar" --nm="$toolchain/llvm-nm" \
  --ranlib="$toolchain/llvm-ranlib" --strip="$toolchain/llvm-strip" \
  --disable-gpl --disable-nonfree --disable-version3 \
  --disable-autodetect --disable-doc --disable-programs \
  --disable-avdevice --disable-avfilter \
  --enable-swscale --disable-swresample \
  --disable-everything --enable-network \
  --enable-protocol=tcp --enable-protocol=udp --enable-protocol=file \
  --enable-demuxer=rtsp --enable-muxer=matroska \
  --enable-parser=h264 --enable-decoder=h264 --enable-encoder=mjpeg \
  --enable-shared --disable-static --enable-pic
if ! grep -q '^#define CONFIG_FILE_PROTOCOL 1$' config_components.h; then
  echo 'FFmpeg file protocol is required for local MKV output' >&2
  exit 1
fi
make -j4
make install
"$toolchain/llvm-readelf" -l "$install_root/lib/libavformat.so" > "$install_root/avformat-program-headers.txt"

package_root="$repo_root/build/native/jniLibs/arm64-v8a"
mkdir -p "$package_root"
cp "$install_root/lib/libavutil.so" "$install_root/lib/libavcodec.so" \
  "$install_root/lib/libavformat.so" "$install_root/lib/libswscale.so" "$package_root/"
