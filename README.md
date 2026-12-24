# OBreeze Browser for Android

[![Stars](https://img.shields.io/github/stars/ampereforest/android-obreeze-browser?label=Stars&logo=GitHub)](https://github.com/ampereforest/android-obreeze-browser)
[![Downloads](https://img.shields.io/github/downloads/ampereforest/android-obreeze-browser/total?label=Downloads&logo=GitHub)](https://github.com/ampereforest/android-obreeze-browser/releases)
[![License](https://img.shields.io/badge/License-GPLv2-blue.svg)](https://github.com/ampereforest/android-obreeze-browser/blob/main/LICENSE)
[![Build](https://img.shields.io/github/actions/workflow/status/ampereforest/android-obreeze-browser/build.yml)](https://github.com/ampereforest/android-obreeze-browser/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/ampereforest/android-obreeze-browser)](https://github.com/ampereforest/android-obreeze-browser/releases)

**OBreeze Browser** is a fast, clean, privacy-friendly Android web browser built on the latest Chromium (`159`) with full browser extension support and a native **ColorOS 17 (COUI)** look and feel.

[<img height="48" alt="Get it on GitHub" src="https://jqssun.github.io/images/badges/github.svg">](https://github.com/ampereforest/android-obreeze-browser/releases/latest)

<img alt="OBreeze Browser for Android" src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" />

---

## What Makes OBreeze Different

- **Clean ColorOS 17 Design (Light & Dark Mode):** Crisp neutral light surfaces and true OLED-friendly dark surfaces across your home page, search screen, tab switcher, menus, and settings — never muddy or tinted by your phone's wallpaper.
- **System-Matched Sliders & Toggles:** Just like ColorOS Settings, switches and sliders automatically pick up your phone's accent color while keeping every background clean and neutral.
- **Effortless Floating Navigation:** A sleek floating bottom bar with `Search`, `Home`, and `Tabs` that you can tap or swipe across smoothly, paired with crisp outline-to-filled icons and tactile feedback.
- **Floating Extension Circle & Full Extension Support:** Install extensions directly from the Chrome Web Store, Opera Add-ons, or Microsoft Edge Add-ons, and reach them quickly from the floating extension circle.
- **Built-In Privacy & Link Cleaner:** Automatically strips annoying tracking tags (like `utm_*`, `fbclid`, and `gclid`) from links as you browse, powered by a lightweight native engine that uses zero battery in the background.
- **Customizable Home Wallpaper:** Choose between the clean **Default** look or set your own photo under **Menu → Customize**, complete with an adjustable blur slider.
- **Clean Capsule Undo Notifications:** Closing a tab shows a rounded floating pill right above the bottom bar with a one-tap **Undo** button — never hidden behind navigation buttons.
- **Connection Toasts:** "No internet connection" and "Back online" appear in the same place above the bottom bar, not under the status bar, and turn green before they leave.
- **miuix Navmenu:** Turn on **Menu → Customize → Enable miuix navmenu** for a liquid-glass bottom bar and MIUIX icons throughout the app.
- **Downloads in the Magic Capsule:** On Honor MagicOS builds that allow it, a running download shows as a capsule with its percentage. Tap it for **Pause** and **Cancel**, tap again for the Downloads page.

---

## How to Install

### Step 1: Pick the right APK for your phone
Go to the [**Latest Releases**](https://github.com/ampereforest/android-obreeze-browser/releases/latest) page and download the file that matches your device:

| File | Which devices should pick this? |
|---|---|
| **`OBreezeBrowser-arm64-v8a-release.apk`** | **Almost all modern Android phones and tablets** (recommended for 99% of users). |
| **`OBreezeBrowser-armeabi-v7a-release.apk`** | Older 32-bit Android phones. |

> **Why separate APKs?** Shipping one slim file per phone architecture cuts the download size roughly in half compared to a single universal installer.

### Step 2: Install on your phone
1. Tap the downloaded `.apk` file in your phone's **Files** or **Downloads** app.
2. If Android asks for permission to install apps from your file manager or browser, tap **Allow**.
3. Tap **Install**, then open **OBreeze Browser** from your home screen.

---

## Installing Extensions

OBreeze supports desktop-class extensions right on your phone:
- [Chrome Web Store (Recommended)](https://chromewebstore.google.com/)
- [Opera Add-ons](https://addons.opera.com/)
- [Microsoft Edge Add-ons](https://microsoftedge.microsoft.com/addons/)

To enable an extension in **Incognito** mode, open **Menu → Extensions → Manage extensions**, tap **Details** on the extension, and turn on **Allow in Incognito**.

---

## Privacy Note

OBreeze includes strong Chromium security defaults, link-tracking cleanup, and WebRTC IP privacy options (under **Menu → Settings → Privacy and security**). For full OS-level hardening, check out [GrapheneOS](https://grapheneos.org) and [Vanadium](https://vanadium.app).

---

## Credits

OBreeze Browser is made possible by open-source projects and designers across the community:

- [**Fluent Icons**](https://icon-sets.iconify.design/fluent/) by **Microsoft** (via [Iconify](https://iconify.design/)) — crisp vector icons used across navigation, menus, and the empty tab switcher.
- [**Sonner**](https://github.com/emilkowalski/sonner) by **Emil Kowalski** — design inspiration for the clean, rounded floating Undo toast notifications.
- [**miuix**](https://github.com/compose-miuix-ui/miuix) by the **compose-miuix-ui** contributors — the MIUIX symbols (Apache-2.0), menu layout and switch style.
- [**AndroidLiquidGlass**](https://github.com/Kyant0/AndroidLiquidGlass) by **Kyant0** — the liquid-glass technique behind the bottom bar's pill.
- [**Vanadium**](https://github.com/GrapheneOS/Vanadium) by **GrapheneOS** — security and privacy hardening patches.
- [**Titanium Browser for Android**](https://github.com/jqssun/android-titanium-browser) & [**Titanium Extension**](https://github.com/jqssun/android-titanium-extension) — Chromium Android & extension foundation.

<details>
<summary>For Developers: Building & Verifying Releases</summary>

Releases can be verified with the GitHub CLI:
```bash
gh attestation verify OBreezeBrowser-*.apk -R ampereforest/android-obreeze-browser
```

- Single-ABI local build: `./build.sh` (defaults to `arm64-v8a`)
- Multi-ABI split release build: `./build.sh --split-abi`
- Native 16 KB-aligned Rust core (`rust-core/`) & Rive engine (`coui/native/`):
  `./rust-core/build_rust_core.sh --all-abis && ./coui/native/build_rive_native.sh --all-abis`
- Chromium 159 bytecode hooks & fast packager reference: [`coui/SMALI_HOOKS.md`](coui/SMALI_HOOKS.md)

</details>
