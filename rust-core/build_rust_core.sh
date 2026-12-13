#!/usr/bin/env bash
set -euo pipefail

# Build 16KB-page-aligned, stripped zero-loop libobreeze_rust.so for Android ABIs.
# Usage:
#   ./build_rust_core.sh                   # defaults to arm64-v8a (fast iteration)
#   ./build_rust_core.sh --all-abis        # builds all 4 ABIs (arm64-v8a, armeabi-v7a, x86, x86_64)
#   ./build_rust_core.sh arm64-v8a armeabi-v7a

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
OUT_BASE="${OBREEZE_RUST_OUT:-$REPO_DIR/coui/native}"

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

build_one() {
  local abi="$1"
  local rust_target=""
  local cc_bin=""
  local env_key=""

  case "$abi" in
    arm64-v8a)
      rust_target="aarch64-linux-android"
      cc_bin="$TOOLCHAIN/aarch64-linux-android${API_LEVEL}-clang"
      env_key="AARCH64_LINUX_ANDROID"
      ;;
    armeabi-v7a)
      rust_target="armv7-linux-androideabi"
      cc_bin="$TOOLCHAIN/armv7a-linux-androideabi${API_LEVEL}-clang"
      env_key="ARMV7_LINUX_ANDROIDEABI"
      ;;
    x86)
      rust_target="i686-linux-android"
      cc_bin="$TOOLCHAIN/i686-linux-android${API_LEVEL}-clang"
      env_key="I686_LINUX_ANDROID"
      ;;
    x86_64)
      rust_target="x86_64-linux-android"
      cc_bin="$TOOLCHAIN/x86_64-linux-android${API_LEVEL}-clang"
      env_key="X86_64_LINUX_ANDROID"
      ;;
    *)
      echo "ERROR: Unsupported ABI: $abi" >&2
      exit 1
      ;;
  esac

  echo "=== Building libobreeze_rust.so for $abi ($rust_target) ==="
  export "CARGO_TARGET_${env_key}_LINKER=$cc_bin"
  export "CARGO_TARGET_${env_key}_RUSTFLAGS=-C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,--gc-sections"

  (
    cd "$SCRIPT_DIR"
    cargo build --release --target "$rust_target"
  )

  local target_dir="${CARGO_TARGET_DIR:-$SCRIPT_DIR/target}"
  local built="$target_dir/$rust_target/release/libobreeze_rust.so"
  local dst_dir="$OUT_BASE/$abi"
  mkdir -p "$dst_dir"
  cp "$built" "$dst_dir/libobreeze_rust.so"
  "$LLVM_STRIP" --strip-unneeded "$dst_dir/libobreeze_rust.so"

  echo "  -> $dst_dir/libobreeze_rust.so ($(stat -c%s "$dst_dir/libobreeze_rust.so") bytes)"
  readelf -lW "$dst_dir/libobreeze_rust.so" | grep "LOAD"
}

for abi in "${ABIS[@]}"; do
  build_one "$abi"
done
