#!/bin/bash
set -euo pipefail

# OBreeze Browser build script
# Supports single-ABI iteration (default: arm64-v8a) and multi-ABI split release builds (--split-abi).
# Usage:
#   ./build.sh                 # fast single-ABI build (arm64-v8a)
#   ./build.sh --split-abi     # multi-ABI split release build (4-ABI Rust/Rive + per-ABI slim APKs)

SPLIT_ABI="${OBREEZE_SPLIT_ABI:-false}"
for arg in "$@"; do
  case "$arg" in
    --split-abi) SPLIT_ABI="true" ;;
  esac
done

source common.sh
set_keys

# Build 16KB-page-aligned native libraries (zero-loop Rust core + Rive spring engine)
if [ -n "${ANDROID_NDK_HOME:-}" ]; then
  if [ "$SPLIT_ABI" = "true" ]; then
    "$SCRIPT_DIR/rust-core/build_rust_core.sh" --all-abis
    "$SCRIPT_DIR/coui/native/build_rive_native.sh" --all-abis
  else
    "$SCRIPT_DIR/rust-core/build_rust_core.sh" arm64-v8a
    "$SCRIPT_DIR/coui/native/build_rive_native.sh" arm64-v8a
  fi
fi

export VERSION=$(grep -m1 -o '[0-9]\+\(\.[0-9]\+\)\{3\}' vanadium/args.gn)
export CHROMIUM_SOURCE=https://chromium.googlesource.com/chromium/src.git
export DEBIAN_FRONTEND=noninteractive
sudo apt-get update
sudo apt-get install -y sudo lsb-release file nano git curl python3 python3-pillow imagemagick librsvg2-bin
sudo dpkg --add-architecture i386; sudo apt-get update; sudo apt-get install -y libgcc-s1:i386

git clone --depth 1 https://chromium.googlesource.com/chromium/tools/depot_tools.git
export PATH="$PWD/depot_tools:$PATH"
mkdir -p chromium/src/out/Default; cd chromium/src
git init
git remote add origin $CHROMIUM_SOURCE
git fetch --depth 1 $CHROMIUM_SOURCE +refs/tags/$VERSION:chromium_$VERSION
git checkout $VERSION
cp $SCRIPT_DIR/.gclient ../.gclient

# https://grapheneos.org/build#browser-and-webview
rm -rf $SCRIPT_DIR/vanadium/patches/*trichrome-{apk-build-targets,browser-apk-targets}.patch
rm -rf $SCRIPT_DIR/vanadium/patches/*{detailed,supported}-language*.patch
rm -rf $SCRIPT_DIR/vanadium/patches/*javascript-optimizer-{site-setting,settings-UI}.patch
rm -rf $SCRIPT_DIR/vanadium/patches/*component-updates.patch
rm -rf $SCRIPT_DIR/vanadium/patches/*{pdf,PDF,for-content-public,toolbar-button,configs-from-config-app,config-app-parsing,new-tab-card,predictive-back}*.patch
replace "$SCRIPT_DIR/vanadium/patches" "VANADIUM" "TITANIUM"
replace "$SCRIPT_DIR/vanadium/patches" "Vanadium" "Titanium"
replace "$SCRIPT_DIR/vanadium/patches" "vanadium" "titanium"
git am --whitespace=nowarn --keep-non-patch $SCRIPT_DIR/vanadium/patches/*.patch

gclient sync -D --no-history --nohooks
gclient runhooks
./build/install-build-deps.sh --no-prompt

source $SCRIPT_DIR/patch.sh
cp $SCRIPT_DIR/args.gn out/Default/args.gn
mkdir -p out/tmp out/release

if [ "$SPLIT_ABI" = "true" ]; then
  TARGET_ABIS=("arm64-v8a" "armeabi-v7a" "x86" "x86_64")
else
  TARGET_ABIS=("${OBREEZE_ABI:-arm64-v8a}")
fi

export PATH=$PWD/third_party/jdk/current/bin/:$PATH
export ANDROID_HOME=$PWD/third_party/android_sdk/public

for abi in "${TARGET_ABIS[@]}"; do
  case "$abi" in
    arm64-v8a)   gn_cpu="arm64" ;;
    armeabi-v7a) gn_cpu="arm" ;;
    x86)         gn_cpu="x86" ;;
    x86_64)      gn_cpu="x64" ;;
  esac
  sed -i "s/^target_cpu = .*/target_cpu = \"$gn_cpu\"/" out/Default/args.gn
  gn gen out/Default
  autoninja -C out/Default chrome_public_apk
  mv "$(find out/Default/apks -name 'Chrome*.apk' | head -n1)" "out/tmp/OBreezeBrowser-${abi}-unsigned.apk"
  sign_apk "out/tmp/OBreezeBrowser-${abi}-unsigned.apk" "out/release/OBreezeBrowser-${abi}-release.apk"
done

rm -rf $SCRIPT_DIR/keys
