#!/usr/bin/env bash
set -euo pipefail

# Build 16KB-page-aligned, stripped libtitanium_rive.so for Android ABIs.
# Usage:
#   ./build_rive_native.sh                 # defaults to arm64-v8a
#   ./build_rive_native.sh --all-abis      # builds arm64-v8a, armeabi-v7a, x86, x86_64

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
SRC="$SCRIPT_DIR/titanium_rive_engine.cpp"
OUT_BASE="${OBREEZE_NATIVE_OUT:-$SCRIPT_DIR}"

if [ -z "${ANDROID_NDK_HOME:-}" ]; then
  echo "ERROR: ANDROID_NDK_HOME must be set" >&2
  exit 1
fi

TOOLCHAIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
LLVM_STRIP="$TOOLCHAIN/llvm-strip"
API_LEVEL="${ANDROID_API_LEVEL:-29}"

if [ "${1:-}" = "--all-abis" ]; then
  ABIS=("arm64-v8a" "armeabi-v7a" "x86" "x86_64")
elif [ $# -gt 0 ]; then
  ABIS=("$@")
else
  ABIS=("arm64-v8a")
fi

for abi in "${ABIS[@]}"; do
  case "$abi" in
    arm64-v8a)   cxx="$TOOLCHAIN/aarch64-linux-android${API_LEVEL}-clang++" ;;
    armeabi-v7a) cxx="$TOOLCHAIN/armv7a-linux-androideabi${API_LEVEL}-clang++" ;;
    x86)         cxx="$TOOLCHAIN/i686-linux-android${API_LEVEL}-clang++" ;;
    x86_64)      cxx="$TOOLCHAIN/x86_64-linux-android${API_LEVEL}-clang++" ;;
    *) echo "Unsupported ABI: $abi" >&2; exit 1 ;;
  esac
  mkdir -p "$OUT_BASE/$abi"
  out="$OUT_BASE/$abi/libtitanium_rive.so"
  echo "=== Building libtitanium_rive.so for $abi ==="
  "$cxx" -std=c++17 -Oz -fPIC -shared -fno-exceptions -fno-rtti \
    -ffunction-sections -fdata-sections \
    -Wl,--gc-sections -Wl,-z,max-page-size=16384 \
    "$SRC" -llog -lm -o "$out"
  "$LLVM_STRIP" --strip-unneeded "$out"
  echo "  -> $out ($(stat -c%s "$out") bytes)"
  readelf -lW "$out" | grep "LOAD"
done
