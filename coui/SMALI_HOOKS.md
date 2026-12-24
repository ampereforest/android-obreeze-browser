# COUI Enhancer — Bytecode Hooks & Chromium 159 Rebase Reference

`coui/java/org/chromium/chrome/browser/coui/*.java` is compiled with `javac` + `d8` and merged into
`classes3.dex` alongside 34 surgically patched Chromium classes via `tools/build_obreeze_apk.py` and
`tools/DexReplaceClasses.java`.

Current verified baseline: **Chromium `159.0.8154.58`** (`versionCode=815405874` arm64-v8a / `815405800` armeabi-v7a, Android 17 / API 37).

## Chromium 159 Rebase & COUI ColorOS 17 Overhaul (34 Hook Groups)

### 1. ColorOS Hybrid Monet Bridge & Global Material You Disable
| Target (Chromium 159) | Patch | Purpose |
|---|---|---|
| `Lrz4.b()Z` (`DynamicColors.isDynamicColorAvailable`) | return `false` | Disables Material You dynamic surface tinting app-wide so every background, card, search bar, tab switcher, navmenu, and toast stays 100% neutral COUI Light/Dark. |
| `Lli2.m1()Z` (`ChromeBaseAppCompatActivity.shouldApplyDynamicColors`) | return `false` | Ensures `ChromeTabbedActivity` and `SettingsActivity` never overlay wallpaper tint onto canvases or surfaces. |
| `CouiThemeBridge.java` | Dynamic `system_accent1_600` (Light) / `system_accent1_200` (Dark) reader | Bridges **only** sliders (`Blur level`, Accessibility `Slider`) and toggle switches (`SwitchCompat` / Settings controls) to the live ColorOS system accent (fallback `#0066FF` / `#3385FF`). |

### 2. Zero-Loop Rust Core (`rust-core/` -> `libobreeze_rust.so`)
| Target (Chromium 159) | Patch | Purpose |
|---|---|---|
| `LoadUrlParams.<init>(ILjava/lang/String;)V` | `p2 = ObreezeRustBridge.sanitizeUrl(p2)` | Strips tracking query parameters (`utm_*`, `fbclid`, `gclid`, `igshid`, `mc_eid`, etc.) in native Rust with zero background threads and zero idle loops. |
| `coui/native/{arm64-v8a,armeabi-v7a,x86,x86_64}/libobreeze_rust.so` | 16 KB ELF (`PT_LOAD Align 0x4000`), `opt-level="z"`, LTO, stripped | Strictly event-driven JNI core: URL sanitizer, immutable `OnceLock` tracker domain suffix matcher, and search/history relevance scorer. |

### 3. Native COUI Navmenu, Search, Empty Tab Switcher & Sonner Toast
| Target (Chromium 159) | Patch | Purpose |
|---|---|---|
| `CouiBrowserUiEnhancer.java` (`CouiLiquidGlassNavBar`) | Native COUI `#FFFFFF`/`#242426` + `1px` hairline border; deleted moving gray droplet/spotlight circle | Clean ColorOS 17 navmenu, side buttons, and hamburger flyout with zero Liquid Glass rim; selection switches solely via `outline <-> filled` Fluent icons + micro-bounce. |
| `ObreezeCustomizeEngine.java` | 2 presets (`Default`, `User Custom`); removed `OBreeze Special` | Clean wallpaper picker with ColorOS accent-bridged `Blur level` slider. |
| `styleTabSwitcherEmptyState` (`id/empty_state_icon` = `0x7f0104ab`) | Replace pink-blob drawable with `CouiEmptyTabsFluentDrawable` (`res/drawable/ic_empty_tabs_fluent.xml`) | Renders crisp high-resolution vector modeled on `fluent:tab-desktop-multiple-24-regular` in neutral COUI slate with zero Monet blob. |
| `Lbwe.a()V` & `Lbwe.f(Ldve;Z)Z` (`SnackbarView`) | `adjustSonnerSnackbarBottomMargin` + `styleSonnerSnackbar` | Positions `"Closed <tab>"` toasts cleanly **above** the floating navmenu + system nav inset in a Sonner-style `999dp` max-rounded COUI capsule with capsule `Undo` button and spring slide-up. |

### 4. Lifecycle, Settings, Scroll Sync & Hub Hooks (Remapped for Chromium 159)
| Target (Chromium 159) | Patch |
|---|---|
| `ChromeTabbedActivity.onResume()` | `CouiBrowserUiEnhancer.attachToBrowser(this)` |
| `SettingsActivity.onResume()` / `onDestroy()` / `e(Lua6)` / `r1(Lc01, Lua6)` | `attachToSettings`, `onSettingsDestroyed`, `onSettingsBeforeForwardPush`, `onSettingsBeforeBackwardPop`, disable partial-pane slide (`r1`). *(Note: `SettingsActivity.f()Z` implements `Lk8e.f()Z` `SettingsInTab` in Chromium 159 and is intentionally left untouched as `false`.)* |
| `AboutChromeSettings.P1(String, Bundle)` | `onAboutSettingsCreated(pref)` (after `Preference.Z(CharSequence)`) |
| `MultiColumnSettings.X1` / `Lp7c.w` / `Lbue.{c,n,s}` / `Lpb6.{h,f}` | Full-screen ColorOS 17 Settings slide controller + `trySnapSlidingPaneImmediate` |
| `Lvc3.<init>` / `Lvc3.a` / `Lwc3` / `Lwri.f` / `Lrae.{G,K,k}` | 20 dp COUI Settings cards, zero double padding, persistent Search capsule |
| `SwitchCompat.{onDraw,toggle}` & `Slider.onDraw` | ColorOS 17 pill switches & thick capsule sliders using `CouiThemeBridge` live accent + haptic `302`/`308` |
| `ToolbarPhone.{m0,r0,s0,dispatchDraw}` / `ToolbarControlContainer.k` / `Ltih.d` | Edge-to-edge header chrome, clean capsule URL bar, compositor fill suppression |
| `Lioa.b` / `Lz6f.h` / `Ld25.c` / `Ll25.m` | Theme-color isolation & neutral status bar contrast lock |
| `Law1.{x,E}` / `Lgpf.a` / `GestureListenerManagerImpl` | Synchronized top+bottom bar auto-hide with zero top gap |
| `TabContentManager` / `Ltmg.i` / `Lldg.c` / `Lki5` / `Lbi5` | Clean Hub transitions, COUI tab-card context flyout, neutral omnibox suggestions |
| `Lbdi;->a` (`ViewDrawBlocker`) + lazy COUI startup | Unblocks Chromium's ~350 ms `AppLaunchDrawBlocker` Frame-1 hold and defers `ObreezeRustBridge`, `SurfaceViewBlurController`, `AudioManager`, `CouiExtBridge`, and `BrowserControls` reflection off `onResume()` (~200 ms true cold start with ART AOT) |
| `Ldla.b(Z)V` + debounce in `Lala.b` / `Lbla.onResult` (10 s / 5 s -> 2 s) | `ObreezeConnectivityToast.show`: offline and online toasts above the navmenu instead of the status indicator |
| `Lrt4.b(Context, I, Ltu4, I)` (`DownloadNotificationFactory`) | `ObreezeDownloadCapsule.decorate`: Magic Capsule data on running and paused downloads (Honor MagicOS only) |
| `resources.arsc` + `res/capsule/card.xml` | `tools/capsule_resources.py` appends two drawables and one layout behind the last ids of their types |

## Reproducible Multi-ABI Packaging

```bash
# Fast arm64-v8a iteration build (~35s full, ~20s --fast-java)
python3 tools/build_obreeze_apk.py --abi arm64-v8a

# Final slim per-ABI release APKs (zlib=9, 16KB-aligned, V1/V2/V3 signed)
python3 tools/build_obreeze_apk.py --abi all
```
