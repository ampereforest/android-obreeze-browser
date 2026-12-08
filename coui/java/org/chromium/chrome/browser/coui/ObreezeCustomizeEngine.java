package org.chromium.chrome.browser.coui;

import android.app.Activity;
import android.app.Fragment;
import android.app.FragmentManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.HardwareRenderer;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.HardwareBuffer;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * OBreeze Browser Procedural Liquid Glass Home Wallpaper ("OBreeze Special")
 * & Native ColorOS 17 (COUI) "Customize" Page Engine.
 *
 * - Default Home Screen (NTP) wallpaper: MODE_OBREEZE_SPECIAL (1).
 * - Zero background polling / zero idle battery drain: AGSL RuntimeShader renders on a static
 *   hardware-cached layer (with graceful Canvas fallback) and live blur (0-100) uses GPU RenderEffect.
 * - Modeled 1:1 after ColorOS 17 Screen Color Mode (screen-color-modee.png):
 *   Top swipeable 3-card preview (Default background | OBreeze Special | User custom),
 *   left-aligned subtle card label, COUI 18dp capsule Blur level (0-100) slider card,
 *   and bottom floating unified Liquid Glass [ ✓ | × ] action pill.
 */
public final class ObreezeCustomizeEngine {
    private static final String TAG = "ObreezeCustomize";
    private static final String PREFS_NAME = "coui_obreeze_customize";
    private static final String KEY_WP_MODE = "wp_mode";
    private static final String KEY_WP_BLUR = "wp_blur";
    private static final String KEY_BLUR_MIGRATED_V2 = "wp_blur_v2_default_100";
    private static final String KEY_BLUR_MIGRATED_V3 = "wp_blur_v3_calm_blue_0";
    private static final String CUSTOM_WP_FILENAME = "obreeze_custom_wallpaper.jpg";
    private static final String ASSET_CALM_BLUE_LIGHT = "obreeze_calm_blue_light.webp";
    private static final String ASSET_CALM_BLUE_DARK = "obreeze_calm_blue_dark.webp";
    public static final int DEFAULT_BLUR_LEVEL = 0;

    public static final String NTP_WALLPAPER_TAG = "coui_ntp_wallpaper_bg";
    public static final String CUSTOMIZE_OVERLAY_TAG = "coui_customize_overlay";
    private static final String PICKER_FRAG_TAG = "coui_obreeze_wp_picker";

    public static final int MODE_DEFAULT = 0;
    public static final int MODE_OBREEZE_SPECIAL = 1;
    public static final int MODE_USER_CUSTOM = 2;

    private static final String[] CARD_LABELS = {
        "Default background",
        "OBreeze Special",
        "User custom"
    };

    private static Bitmap sCachedCustomBitmap = null;
    private static long sCachedCustomMtime = -1L;
    private static Bitmap sSpecialLightBitmap = null;
    private static Bitmap sSpecialDarkBitmap = null;
    private static Bitmap sGlassBackdropBitmap = null;
    private static String sGlassBackdropCacheKey = null;
    private static int sWallpaperVersion = 1;
    private static Bitmap sUnifiedNtpBitmap = null;
    private static String sUnifiedNtpCacheKey = null;
    private static final java.util.WeakHashMap<View, Integer> sSavedHostTopMargins = new java.util.WeakHashMap<>();
    private static final java.util.WeakHashMap<View, Boolean> sHostLayoutGuarded = new java.util.WeakHashMap<>();

    private ObreezeCustomizeEngine() {}

    public static int getWallpaperVersion() {
        return sWallpaperVersion;
    }

    public static boolean isWallpaperActive(Context ctx) {
        return getSavedWallpaperMode(ctx) != MODE_DEFAULT;
    }

    public static boolean isOverlayOpen(Activity activity) {
        if (activity == null) return false;
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) return false;
        View existing = content.findViewWithTag(CUSTOMIZE_OVERLAY_TAG);
        if (existing instanceof CouiCustomizeOverlay) {
            CouiCustomizeOverlay ov = (CouiCustomizeOverlay) existing;
            return ov.isAttachedToWindow() && !ov.closing && ov.getVisibility() == View.VISIBLE;
        }
        return false;
    }

    public static void bringOverlayToFrontIfOpen(Activity activity) {
        if (activity == null) return;
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) return;
        View existing = content.findViewWithTag(CUSTOMIZE_OVERLAY_TAG);
        if (existing instanceof CouiCustomizeOverlay && !((CouiCustomizeOverlay) existing).closing) {
            existing.bringToFront();
        }
    }

    private static int dp(Context ctx, float v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    private static float dpF(Context ctx, float v) {
        return v * ctx.getResources().getDisplayMetrics().density;
    }

    public static int getSavedWallpaperMode(Context ctx) {
        if (ctx == null) return MODE_OBREEZE_SPECIAL;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int m = sp.getInt(KEY_WP_MODE, MODE_OBREEZE_SPECIAL);
        if (m < MODE_DEFAULT || m > MODE_USER_CUSTOM) return MODE_OBREEZE_SPECIAL;
        return m;
    }

    public static int getSavedBlurLevel(Context ctx) {
        if (ctx == null) return DEFAULT_BLUR_LEVEL;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!sp.getBoolean(KEY_BLUR_MIGRATED_V3, false)) {
            int curMode = sp.getInt(KEY_WP_MODE, MODE_OBREEZE_SPECIAL);
            int curBlur = sp.getInt(KEY_WP_BLUR, DEFAULT_BLUR_LEVEL);
            if (!sp.contains(KEY_WP_BLUR) || (curMode == MODE_OBREEZE_SPECIAL && curBlur == 100)) {
                sp.edit()
                        .putInt(KEY_WP_BLUR, DEFAULT_BLUR_LEVEL)
                        .putBoolean(KEY_BLUR_MIGRATED_V2, true)
                        .putBoolean(KEY_BLUR_MIGRATED_V3, true)
                        .apply();
                return DEFAULT_BLUR_LEVEL;
            }
            sp.edit().putBoolean(KEY_BLUR_MIGRATED_V3, true).apply();
        }
        return Math.max(0, Math.min(100, sp.getInt(KEY_WP_BLUR, DEFAULT_BLUR_LEVEL)));
    }

    public static void saveSettings(Context ctx, int mode, int blurLevel, Bitmap pendingCustomBitmap) {
        if (ctx == null) return;
        int clampedMode = Math.max(MODE_DEFAULT, Math.min(MODE_USER_CUSTOM, mode));
        int clampedBlur = Math.max(0, Math.min(100, blurLevel));
        if (pendingCustomBitmap != null && !pendingCustomBitmap.isRecycled()) {
            File dst = new File(ctx.getFilesDir(), CUSTOM_WP_FILENAME);
            try (FileOutputStream fos = new FileOutputStream(dst)) {
                pendingCustomBitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos);
                fos.flush();
                sCachedCustomBitmap = pendingCustomBitmap;
                sCachedCustomMtime = dst.lastModified();
            } catch (Throwable t) {
                Log.w(TAG, "Failed saving custom wallpaper", t);
            }
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_WP_MODE, clampedMode)
                .putInt(KEY_WP_BLUR, clampedBlur)
                .putBoolean(KEY_BLUR_MIGRATED_V2, true)
                .putBoolean(KEY_BLUR_MIGRATED_V3, true)
                .apply();
        sUnifiedNtpCacheKey = null;
        sGlassBackdropCacheKey = null;
        sWallpaperVersion++;
    }

    /**
     * Loads the full native 1200x2670 lossless Calm-Blue Liquid Wallpaper asset (float64 + TPDF dithered,
     * zero blockiness, zero color banding) once per theme and caches it statically.
     */
    public static Bitmap loadSpecialWallpaperBitmap(Context ctx, boolean isDark) {
        if (ctx == null) return null;
        Bitmap cached = isDark ? sSpecialDarkBitmap : sSpecialLightBitmap;
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        String assetName = isDark ? ASSET_CALM_BLUE_DARK : ASSET_CALM_BLUE_LIGHT;
        try (InputStream is = ctx.getAssets().open(assetName)) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            opts.inDither = false;
            Bitmap bmp = BitmapFactory.decodeStream(is, null, opts);
            if (bmp != null) {
                if (isDark) sSpecialDarkBitmap = bmp;
                else sSpecialLightBitmap = bmp;
                Log.i(TAG, "Loaded native Calm-Blue wallpaper " + assetName + " (" + bmp.getWidth() + "x" + bmp.getHeight() + ")");
                return bmp;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed loading Calm-Blue wallpaper asset " + assetName, t);
        }
        return null;
    }

    /**
     * Returns a cached softly frosted (~10dp GPU blur) half-res copy of the active NTP wallpaper
     * for zero-overhead AGSL Liquid Glass refraction inside NTP Search Pill & NTP Shortcut Circles.
     */
    public static Bitmap getActiveWallpaperForGlass(Context ctx, boolean isDark) {
        if (ctx == null) return null;
        int mode = getSavedWallpaperMode(ctx);
        if (mode == MODE_DEFAULT) return null;
        int blur = getSavedBlurLevel(ctx);
        String key = mode + ":" + (isDark ? 1 : 0) + ":" + blur + ":" + sWallpaperVersion;
        if (key.equals(sGlassBackdropCacheKey) && sGlassBackdropBitmap != null && !sGlassBackdropBitmap.isRecycled()) {
            return sGlassBackdropBitmap;
        }
        Bitmap src = (mode == MODE_USER_CUSTOM)
                ? loadSavedCustomBitmap(ctx)
                : loadSpecialWallpaperBitmap(ctx, isDark);
        if (src == null || src.isRecycled()) return null;
        int bw = Math.max(120, Math.min(600, src.getWidth() / 2));
        int bh = Math.max(120, Math.round(bw * ((float) src.getHeight() / Math.max(1, src.getWidth()))));
        Bitmap frosted = null;
        if (Build.VERSION.SDK_INT >= 31) {
            ImageReader ir = null;
            HardwareRenderer hr = null;
            Image img = null;
            try {
                ir = ImageReader.newInstance(
                        bw, bh, PixelFormat.RGBA_8888, 2,
                        HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE | HardwareBuffer.USAGE_GPU_COLOR_OUTPUT);
                hr = new HardwareRenderer();
                hr.setSurface(ir.getSurface());
                RenderNode rn = new RenderNode("obreeze-glass-bg");
                rn.setPosition(0, 0, bw, bh);
                Canvas rec = rn.beginRecording(bw, bh);
                try {
                    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                    rec.drawBitmap(src, null, new Rect(0, 0, bw, bh), p);
                } finally {
                    rn.endRecording();
                }
                float sigma = Math.max(8f, dpF(ctx, 10f + 0.14f * blur) * 0.5f);
                rn.setRenderEffect(RenderEffect.createBlurEffect(sigma, sigma, Shader.TileMode.MIRROR));
                hr.setContentRoot(rn);
                hr.createRenderRequest().setWaitForPresent(true).syncAndDraw();
                img = ir.acquireLatestImage();
                if (img != null) {
                    HardwareBuffer hb = img.getHardwareBuffer();
                    if (hb != null) {
                        try {
                            Bitmap hw = Bitmap.wrapHardwareBuffer(hb, null);
                            if (hw != null) {
                                frosted = hw.copy(Bitmap.Config.ARGB_8888, false);
                                hw.recycle();
                            }
                        } finally {
                            hb.close();
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "getActiveWallpaperForGlass GPU fallback", t);
            } finally {
                if (img != null) try { img.close(); } catch (Throwable ignored) {}
                if (hr != null) try { hr.destroy(); } catch (Throwable ignored) {}
                if (ir != null) try { ir.close(); } catch (Throwable ignored) {}
            }
        }
        if (frosted == null) {
            frosted = Bitmap.createScaledBitmap(src, bw, bh, true);
        }
        sGlassBackdropBitmap = frosted;
        sGlassBackdropCacheKey = key;
        return frosted;
    }

    public static Bitmap loadSavedCustomBitmap(Context ctx) {
        if (ctx == null) return null;
        File f = new File(ctx.getFilesDir(), CUSTOM_WP_FILENAME);
        if (!f.isFile() || f.length() <= 0) {
            sCachedCustomBitmap = null;
            sCachedCustomMtime = -1L;
            return null;
        }
        long mt = f.lastModified();
        if (sCachedCustomBitmap != null && !sCachedCustomBitmap.isRecycled() && sCachedCustomMtime == mt) {
            return sCachedCustomBitmap;
        }
        try {
            Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (bmp != null) {
                sCachedCustomBitmap = bmp;
                sCachedCustomMtime = mt;
            }
            return bmp;
        } catch (Throwable t) {
            Log.w(TAG, "Failed decoding custom wallpaper", t);
            return null;
        }
    }

    /**
     * Applies the persisted wallpaper mode & blur level directly to the active NTP hierarchy.
     * Returns true when an active wallpaper (OBreeze Special or User custom) is displayed so
     * caller keeps NTP scroll/content views transparent over the full-bleed wallpaper.
     */
    public static boolean applyNtpWallpaper(
            Activity activity, View root, View ntpContent, View ntpScroll, View feedRv,
            int edgeToEdgeBaseId, boolean isDark) {
        if (activity == null || root == null) return false;
        int mode = getSavedWallpaperMode(activity);
        int blur = getSavedBlurLevel(activity);
        boolean activeWp = (mode != MODE_DEFAULT);

        ViewGroup host = findNtpWallpaperHost(root, ntpContent, ntpScroll, feedRv, edgeToEdgeBaseId);
        if (host == null) return false;

        View existing = host.findViewWithTag(NTP_WALLPAPER_TAG);
        if (!activeWp) {
            if (existing != null && existing.getVisibility() != View.GONE) {
                existing.setVisibility(View.GONE);
            }
            Integer savedTop = sSavedHostTopMargins.remove(host);
            if (savedTop != null && savedTop > 0) {
                ViewGroup.LayoutParams hlp = host.getLayoutParams();
                if (hlp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) hlp;
                    if (mlp.topMargin != savedTop) {
                        mlp.topMargin = savedTop;
                        host.setLayoutParams(mlp);
                    }
                }
                View padTarget = (feedRv != null) ? feedRv : ntpScroll;
                if (padTarget != null && padTarget.getPaddingTop() == savedTop) {
                    padTarget.setPadding(padTarget.getPaddingLeft(), 0,
                            padTarget.getPaddingRight(), padTarget.getPaddingBottom());
                }
            }
            return false;
        }

        // Extend NTP host to y = 0 behind status bar while preserving scroll content offset,
        // AND attach a layout guard so Chromium can never push host back to topMargin=135 on Tab->Home!
        final View padTargetFinal = (feedRv != null) ? feedRv : ntpScroll;
        lockHostTopToZero(host, padTargetFinal);
        if (!Boolean.TRUE.equals(sHostLayoutGuarded.get(host))) {
            sHostLayoutGuarded.put(host, Boolean.TRUE);
            final ViewGroup guardedHost = host;
            final Context appCtx = activity.getApplicationContext();
            guardedHost.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                    if (getSavedWallpaperMode(appCtx) != MODE_DEFAULT) {
                        lockHostTopToZero(guardedHost, padTargetFinal);
                    }
                }
            });
        }

        ObreezeWallpaperView wpView;
        if (existing instanceof ObreezeWallpaperView) {
            wpView = (ObreezeWallpaperView) existing;
            if (host.indexOfChild(wpView) != 0) {
                host.removeView(wpView);
                host.addView(wpView, 0);
            }
        } else {
            wpView = new ObreezeWallpaperView(activity, true);
            wpView.setTag(NTP_WALLPAPER_TAG);
            wpView.setClickable(false);
            wpView.setFocusable(false);
            wpView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            ViewGroup.LayoutParams lp = (host instanceof FrameLayout)
                    ? new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    : new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            host.addView(wpView, 0, lp);
            Log.i(TAG, "Attached OBreeze NTP wallpaper to host=" + host.getClass().getSimpleName()
                    + " mode=" + mode + " blur=" + blur);
        }
        if (wpView.getVisibility() != View.VISIBLE) {
            wpView.setVisibility(View.VISIBLE);
        }
        Bitmap customBmp = (mode == MODE_USER_CUSTOM) ? loadSavedCustomBitmap(activity) : null;
        wpView.configure(mode, isDark, blur, customBmp);

        // Make NTP scroll/feed/content layers transparent so wallpaper bleeds edge-to-edge under status & nav bar
        View[] clearViews = {ntpContent, ntpScroll, feedRv};
        for (View v : clearViews) {
            if (v == null) continue;
            if (v.getBackground() != null) {
                v.setBackgroundColor(Color.TRANSPARENT);
            }
            ViewParent p = v.getParent();
            while (p instanceof View && p != host && p != root) {
                View pv = (View) p;
                if (pv.getBackground() != null) {
                    pv.setBackgroundColor(Color.TRANSPARENT);
                }
                p = pv.getParent();
            }
        }
        return true;
    }

    private static void lockHostTopToZero(ViewGroup host, View padTarget) {
        if (host == null) return;
        ViewGroup.LayoutParams hostLp = host.getLayoutParams();
        if (hostLp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams hmlp = (ViewGroup.MarginLayoutParams) hostLp;
            if (hmlp.topMargin > 0) {
                int origTop = hmlp.topMargin;
                sSavedHostTopMargins.put(host, origTop);
                hmlp.topMargin = 0;
                host.setLayoutParams(hmlp);
                if (padTarget != null && padTarget.getPaddingTop() < origTop) {
                    if (padTarget instanceof ViewGroup) {
                        ((ViewGroup) padTarget).setClipToPadding(false);
                    }
                    padTarget.setPadding(padTarget.getPaddingLeft(), origTop,
                            padTarget.getPaddingRight(), padTarget.getPaddingBottom());
                }
            }
        }
    }

    private static ViewGroup findNtpWallpaperHost(
            View root, View ntpContent, View ntpScroll, View feedRv, int edgeToEdgeBaseId) {
        View anchor = (feedRv != null && feedRv.isShown()) ? feedRv
                : ((ntpScroll != null && ntpScroll.isShown()) ? ntpScroll : ntpContent);
        if (anchor == null) return null;
        ViewGroup best = null;
        View cur = anchor;
        for (int depth = 0; depth < 6; depth++) {
            ViewParent p = cur.getParent();
            if (!(p instanceof ViewGroup)) break;
            ViewGroup pg = (ViewGroup) p;
            int pid = pg.getId();
            String clsName = pg.getClass().getName();
            if (pid == android.R.id.content || pid == edgeToEdgeBaseId || pg == root
                    || clsName.contains("Compositor")
                    || pg.findViewById(0x7f010366) != null
                    || pg.findViewWithTag("coui_liquid_glass_nav_bar") != null) {
                break;
            }
            if (pg instanceof FrameLayout || pg instanceof android.widget.RelativeLayout
                    || clsName.contains("CoordinatorLayout")) {
                best = pg;
            }
            cur = pg;
        }
        return best;
    }

    /** Opens (or reveals) the full-screen ColorOS 17 "Customize" overlay inside android.R.id.content. */
    public static void showCustomizeOverlay(
            Activity activity, boolean isDark, int statusBarH, int navBottomPad, Runnable onApplied) {
        showCustomizeOverlay(activity, isDark, statusBarH, navBottomPad, onApplied, null);
    }

    public static void showCustomizeOverlay(
            Activity activity, boolean isDark, int statusBarH, int navBottomPad,
            Runnable onApplied, Runnable onVisibilityChanged) {
        if (activity == null) return;
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) return;
        View existing = content.findViewWithTag(CUSTOMIZE_OVERLAY_TAG);
        if (existing instanceof CouiCustomizeOverlay) {
            content.removeView(existing);
        }
        CouiCustomizeOverlay ov = new CouiCustomizeOverlay(
                activity, isDark, statusBarH, navBottomPad, onApplied, onVisibilityChanged);
        ov.setTag(CUSTOMIZE_OVERLAY_TAG);
        content.addView(ov, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ov.bringToFront();
        ov.showAnimated();
        if (onVisibilityChanged != null) {
            onVisibilityChanged.run();
        }
    }

    // =========================================================================
    // Procedural AGSL Blue Liquid Glass Wallpaper View ("OBreeze Special" + Custom)
    // =========================================================================

    public static final class ObreezeWallpaperView extends View {
        // Sprint 4 (Fix D): Architectural Blue Liquid Glass AGSL shader inspired by liquidglassdesign.com/ui.
        // ZERO gummy/bubble spheres, ZERO purple/pink blobs — pure translucent sapphire/cerulean/azure/cyan
        // curved optical glass sheets with sweeping diagonal refraction, prism caustics, and crisp glass rims.
        // Two distinct palettes: Light Mode (airy glacial crystal-cerulean glass) & Dark Mode (deep obsidian-sapphire
        // & electric cobalt translucent glass) — auto-switches seamlessly on system theme change.
        // Zero time uniform / zero polling -> 0.00% idle CPU/battery.
        private static final String OBREEZE_LIQUID_GLASS_AGSL =
                "uniform float2 uRes;\n"
                + "uniform float uDark;\n"
                + "float glassRibbon(float2 p, float angle, float freq, float phase, float bend) {\n"
                + "    float c = cos(angle), s = sin(angle);\n"
                + "    float2 r = float2(c * p.x - s * p.y, s * p.x + c * p.y);\n"
                + "    float curve = r.x + bend * sin(r.y * 1.85 + phase);\n"
                + "    return sin(curve * freq + phase);\n"
                + "}\n"
                + "float glassField(float2 p) {\n"
                + "    // Sweeping architectural S-curved optical glass sheets (100% C-infinity smooth, zero bubbles)\n"
                + "    float s1 = glassRibbon(p, 0.52, 2.85, 0.35, 0.24);\n"
                + "    float s2 = glassRibbon(p, -0.34, 2.15, 1.55, 0.18);\n"
                + "    float s3 = glassRibbon(p, 0.78, 3.60, -0.80 + 0.35 * s1, 0.15);\n"
                + "    return 0.48 * s1 + 0.32 * s2 + 0.20 * s3;\n"
                + "}\n"
                + "float3 sampleBlueGlassPalette(float2 uv, float2 p, float h, float dark) {\n"
                + "    float2 w = clamp(uv, 0.0, 1.0);\n"
                + "    float band = clamp(h * 0.5 + 0.5, 0.0, 1.0);\n"
                + "    // Diagonal architectural glass light beam (top-left -> lower-right + secondary upper-right prism)\n"
                + "    float diag1 = exp(-pow((p.x * 0.78 - p.y * 0.52 - 0.06) * 2.15, 2.0));\n"
                + "    float diag2 = exp(-pow((p.x * 0.62 + p.y * 0.68 - 0.24) * 2.40, 2.0));\n"
                + "    float lowerSweep = exp(-pow((p.y - 0.38 - 0.22 * sin(p.x * 2.4)) * 2.05, 2.0));\n"
                + "    if (dark > 0.5) {\n"
                + "        // DARK MODE: Deep obsidian-navy glass -> royal sapphire -> electric cobalt -> luminous glacial cyan\n"
                + "        float3 obsidian = mix(float3(0.012, 0.028, 0.072), float3(0.028, 0.068, 0.155), w.y);\n"
                + "        float3 sapphire = float3(0.035, 0.205, 0.520);\n"
                + "        float3 cobalt   = float3(0.075, 0.385, 0.835);\n"
                + "        float3 iceCyan  = float3(0.115, 0.685, 0.945);\n"
                + "        float3 col = mix(obsidian, sapphire, smoothstep(0.14, 0.86, band) * 0.82);\n"
                + "        col = mix(col, cobalt, clamp(diag1 * 0.68 + lowerSweep * 0.36, 0.0, 0.85));\n"
                + "        col += iceCyan * (diag2 * 0.34 + smoothstep(0.58, 0.98, band) * diag1 * 0.32);\n"
                + "        return col;\n"
                + "    } else {\n"
                + "        // LIGHT MODE: Luminous glacial frost -> crisp sky cerulean -> vibrant crystal azure -> aqua mist\n"
                + "        float3 frost    = mix(float3(0.955, 0.980, 1.000), float3(0.865, 0.940, 0.996), w.y);\n"
                + "        float3 cerulean = float3(0.525, 0.800, 0.985);\n"
                + "        float3 azure    = float3(0.245, 0.615, 0.965);\n"
                + "        float3 aqua     = float3(0.475, 0.855, 0.975);\n"
                + "        float3 col = mix(frost, cerulean, smoothstep(0.18, 0.88, band) * 0.72);\n"
                + "        col = mix(col, azure, clamp(diag1 * 0.44 + lowerSweep * 0.34, 0.0, 0.64));\n"
                + "        col = mix(col, aqua, clamp(diag2 * 0.46 * (1.0 - w.y * 0.35), 0.0, 0.50));\n"
                + "        return col;\n"
                + "    }\n"
                + "}\n"
                + "half4 main(float2 fragCoord) {\n"
                + "    float2 uv = fragCoord / max(uRes, float2(1.0));\n"
                + "    float minDim = max(1.0, min(uRes.x, uRes.y));\n"
                + "    float2 p = (fragCoord - 0.5 * uRes) / minDim;\n"
                + "    float eps = 0.005;\n"
                + "    float h0 = glassField(p);\n"
                + "    float hx = glassField(p + float2(eps, 0.0));\n"
                + "    float hy = glassField(p + float2(0.0, eps));\n"
                + "    float3 N = normalize(float3(-(hx - h0) / eps * 0.38, -(hy - h0) / eps * 0.38, 1.0));\n"
                + "    // Subtle optical glass chromatic dispersion along curved prism folds\n"
                + "    float2 refrUv = uv + N.xy * 0.09;\n"
                + "    float2 disp = N.xy * 0.011;\n"
                + "    float3 col = float3(\n"
                + "        sampleBlueGlassPalette(refrUv + disp, p + disp, h0 + 0.035, uDark).r,\n"
                + "        sampleBlueGlassPalette(refrUv, p, h0, uDark).g,\n"
                + "        sampleBlueGlassPalette(refrUv - disp, p - disp, h0 - 0.035, uDark).b\n"
                + "    );\n"
                + "    // Architectural glass Fresnel & crisp specular ridge highlights\n"
                + "    float3 L1 = normalize(float3(-0.45, -0.68, 0.58));\n"
                + "    float3 H1 = normalize(L1 + float3(0.0, 0.0, 1.0));\n"
                + "    float spec = pow(max(dot(N, H1), 0.0), 22.0);\n"
                + "    float ridge = exp(-pow(h0 * 4.2, 2.0));\n"
                + "    float foldShadow = smoothstep(-0.18, -0.90, h0);\n"
                + "    float paneEdge = smoothstep(0.00, 0.016, abs(p.x * 0.72 - p.y * 0.44 - 0.04));\n"
                + "    float causticLine = (1.0 - paneEdge) * 0.45 + ridge * 0.30;\n"
                + "    if (uDark > 0.5) {\n"
                + "        col *= (0.94 - 0.22 * foldShadow);\n"
                + "        col += float3(0.38, 0.80, 1.00) * (spec * 0.48 + causticLine * 0.16);\n"
                + "        // Subtle top readability depth behind crisp white Search title\n"
                + "        float topVeil = exp(-pow((uv.y - 0.22) * 3.2, 2.0));\n"
                + "        col = mix(col, float3(0.020, 0.055, 0.130), topVeil * 0.22);\n"
                + "    } else {\n"
                + "        col = mix(col, float3(0.32, 0.68, 0.97), foldShadow * 0.16);\n"
                + "        col = mix(col, float3(1.00, 1.00, 1.00), clamp(spec * 0.52 + causticLine * 0.24, 0.0, 0.68));\n"
                + "        // Clean luminous frost breathing room behind crisp dark Search title\n"
                + "        float topVeil = exp(-pow((uv.y - 0.22) * 3.2, 2.0));\n"
                + "        col = mix(col, float3(0.955, 0.982, 1.000), topVeil * 0.26);\n"
                + "    }\n"
                + "    return half4(clamp(col, 0.0, 1.0), 1.0);\n"
                + "}\n";

        private final boolean useUnifiedCachedBitmap;
        private int mode = MODE_OBREEZE_SPECIAL;
        private boolean isDark = false;
        private int blurLevel = DEFAULT_BLUR_LEVEL;
        private Bitmap customBitmap = null;

        private RuntimeShader agslShader = null;
        private boolean agslFailed = false;
        private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint fbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix bmpMatrix = new Matrix();
        private final Rect dstRect = new Rect();
        private int lastShaderW = -1, lastShaderH = -1;
        private boolean lastShaderDark = false;
        private int lastAppliedBlur = -1;

        public ObreezeWallpaperView(Context ctx) {
            this(ctx, false);
        }

        public ObreezeWallpaperView(Context ctx, boolean useUnifiedCachedBitmap) {
            super(ctx);
            this.useUnifiedCachedBitmap = useUnifiedCachedBitmap;
            // Static hardware layer caches shader output on GPU (zero per-frame re-shading when idle)
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
        }

        public void configure(int mode, boolean isDark, int blurLevel, Bitmap customBitmap) {
            int b = Math.max(0, Math.min(100, blurLevel));
            boolean modeChanged = (this.mode != mode);
            boolean blurChanged = (this.blurLevel != b);
            boolean visualChanged = (modeChanged || blurChanged || this.isDark != isDark || this.customBitmap != customBitmap);
            this.mode = mode;
            this.isDark = isDark;
            this.blurLevel = b;
            this.customBitmap = customBitmap;

            if (useUnifiedCachedBitmap) {
                // Unified NTP mode: blur & AGSL are baked once into a GPU-rendered cached Bitmap
                // so live HWUI NTP, software TabContentManager thumbnails, and ShrinkExpandImageView
                // render 100.0% PIXEL-IDENTICAL with ZERO zoom/crop/blur jump!
                if (lastAppliedBlur != 0) {
                    lastAppliedBlur = 0;
                    if (Build.VERSION.SDK_INT >= 31) setRenderEffect(null);
                    setScaleX(1f);
                    setScaleY(1f);
                }
            } else if (lastAppliedBlur != b || modeChanged) {
                lastAppliedBlur = b;
                applyBlurEffect(b);
            }
            if (visualChanged) {
                lastShaderW = -1;
                invalidate();
            }
        }

        private void applyBlurEffect(int level) {
            if (Build.VERSION.SDK_INT < 31) return;
            setScaleX(1f);
            setScaleY(1f);
            if (level <= 0 || mode == MODE_DEFAULT) {
                setRenderEffect(null);
            } else {
                float sigma = Math.max(1f, dpF(getContext(), 0.36f * level));
                // Shader.TileMode.MIRROR eliminates edge vignette cleanly with ZERO 1.03x zoom distortion!
                setRenderEffect(RenderEffect.createBlurEffect(sigma, sigma, Shader.TileMode.MIRROR));
            }
        }

        private Bitmap ensureUnifiedNtpBitmap(int w, int h) {
            int custId = (customBitmap != null && !customBitmap.isRecycled()) ? System.identityHashCode(customBitmap) : 0;
            String key = mode + ":" + (isDark ? 1 : 0) + ":" + blurLevel + ":" + w + "x" + h + ":" + custId + ":" + sWallpaperVersion;
            if (key.equals(sUnifiedNtpCacheKey) && sUnifiedNtpBitmap != null && !sUnifiedNtpBitmap.isRecycled()) {
                return sUnifiedNtpBitmap;
            }
            // When blurLevel == 0 and MODE_OBREEZE_SPECIAL, return the full native 1200x2670 lossless
            // Calm-Blue Liquid Wallpaper directly with ZERO downscaling, ZERO banding, and ZERO offscreen pass!
            if (mode == MODE_OBREEZE_SPECIAL && blurLevel <= 0) {
                Bitmap nativeWp = loadSpecialWallpaperBitmap(getContext(), isDark);
                if (nativeWp != null && !nativeWp.isRecycled()) {
                    sUnifiedNtpBitmap = nativeWp;
                    sUnifiedNtpCacheKey = key;
                    return nativeWp;
                }
            }
            // Full native resolution GPU RenderEffect blur (zero half-res blockiness!)
            float scale = (blurLevel <= 25) ? 1.0f : 0.75f;
            int rw = Math.max(64, Math.round(w * scale));
            int rh = Math.max(64, Math.round(h * scale));
            Bitmap rendered = renderGpuOffscreen(rw, rh, scale);
            if (rendered == null) {
                rendered = renderSoftwareOffscreen(rw, rh, scale);
            }
            if (rendered != null) {
                sUnifiedNtpBitmap = rendered;
                sUnifiedNtpCacheKey = key;
            }
            return rendered;
        }

        private Bitmap renderGpuOffscreen(int rw, int rh, float scale) {
            if (Build.VERSION.SDK_INT < 31) return null;
            ImageReader ir = null;
            HardwareRenderer hr = null;
            Image img = null;
            try {
                ir = ImageReader.newInstance(
                        rw, rh, PixelFormat.RGBA_8888, 2,
                        HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE | HardwareBuffer.USAGE_GPU_COLOR_OUTPUT);
                hr = new HardwareRenderer();
                hr.setSurface(ir.getSurface());
                RenderNode rn = new RenderNode("obreeze-wp-cache");
                rn.setPosition(0, 0, rw, rh);
                Canvas rec = rn.beginRecording(rw, rh);
                try {
                    drawUnblurredContent(rec, rw, rh, true);
                } finally {
                    rn.endRecording();
                }
                if (blurLevel > 0 && mode != MODE_DEFAULT) {
                    float sigma = Math.max(1f, dpF(getContext(), 0.36f * blurLevel) * scale);
                    rn.setRenderEffect(RenderEffect.createBlurEffect(sigma, sigma, Shader.TileMode.MIRROR));
                }
                hr.setContentRoot(rn);
                hr.createRenderRequest().setWaitForPresent(true).syncAndDraw();
                img = ir.acquireLatestImage();
                if (img != null) {
                    HardwareBuffer hb = img.getHardwareBuffer();
                    if (hb != null) {
                        try {
                            Bitmap hwBmp = Bitmap.wrapHardwareBuffer(hb, null);
                            if (hwBmp != null) {
                                Bitmap swCopy = hwBmp.copy(Bitmap.Config.ARGB_8888, false);
                                hwBmp.recycle();
                                return swCopy;
                            }
                        } finally {
                            hb.close();
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "renderGpuOffscreen fallback", t);
            } finally {
                if (img != null) try { img.close(); } catch (Throwable ignored) {}
                if (hr != null) try { hr.destroy(); } catch (Throwable ignored) {}
                if (ir != null) try { ir.close(); } catch (Throwable ignored) {}
            }
            return null;
        }

        private Bitmap renderSoftwareOffscreen(int rw, int rh, float scale) {
            try {
                Bitmap bmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                drawUnblurredContent(c, rw, rh, false);
                if (blurLevel > 0 && mode != MODE_DEFAULT) {
                    int r = Math.max(1, Math.min(48, Math.round(dpF(getContext(), 0.24f * blurLevel) * scale)));
                    fastBoxBlurInPlace(bmp, r);
                }
                return bmp;
            } catch (Throwable t) {
                Log.w(TAG, "renderSoftwareOffscreen failed", t);
                return null;
            }
        }

        private static void fastBoxBlurInPlace(Bitmap bmp, int radius) {
            int w = bmp.getWidth(), h = bmp.getHeight();
            if (w <= 2 || h <= 2 || radius <= 0) return;
            int[] src = new int[w * h];
            int[] tmp = new int[w * h];
            bmp.getPixels(src, 0, w, 0, 0, w, h);
            int div = radius * 2 + 1;
            for (int pass = 0; pass < 2; pass++) {
                // Horizontal
                for (int y = 0; y < h; y++) {
                    int row = y * w;
                    int rSum = 0, gSum = 0, bSum = 0;
                    for (int i = -radius; i <= radius; i++) {
                        int px = src[row + Math.max(0, Math.min(w - 1, i))];
                        rSum += (px >> 16) & 0xFF;
                        gSum += (px >> 8) & 0xFF;
                        bSum += px & 0xFF;
                    }
                    for (int x = 0; x < w; x++) {
                        tmp[row + x] = 0xFF000000 | ((rSum / div) << 16) | ((gSum / div) << 8) | (bSum / div);
                        int pOut = src[row + Math.max(0, x - radius)];
                        int pIn = src[row + Math.min(w - 1, x + radius + 1)];
                        rSum += ((pIn >> 16) & 0xFF) - ((pOut >> 16) & 0xFF);
                        gSum += ((pIn >> 8) & 0xFF) - ((pOut >> 8) & 0xFF);
                        bSum += (pIn & 0xFF) - (pOut & 0xFF);
                    }
                }
                // Vertical
                for (int x = 0; x < w; x++) {
                    int rSum = 0, gSum = 0, bSum = 0;
                    for (int i = -radius; i <= radius; i++) {
                        int px = tmp[Math.max(0, Math.min(h - 1, i)) * w + x];
                        rSum += (px >> 16) & 0xFF;
                        gSum += (px >> 8) & 0xFF;
                        bSum += px & 0xFF;
                    }
                    for (int y = 0; y < h; y++) {
                        src[y * w + x] = 0xFF000000 | ((rSum / div) << 16) | ((gSum / div) << 8) | (bSum / div);
                        int pOut = tmp[Math.max(0, y - radius) * w + x];
                        int pIn = tmp[Math.min(h - 1, y + radius + 1) * w + x];
                        rSum += ((pIn >> 16) & 0xFF) - ((pOut >> 16) & 0xFF);
                        gSum += ((pIn >> 8) & 0xFF) - ((pOut >> 8) & 0xFF);
                        bSum += (pIn & 0xFF) - (pOut & 0xFF);
                    }
                }
            }
            bmp.setPixels(src, 0, w, 0, 0, w, h);
        }

        private void drawUnblurredContent(Canvas canvas, int w, int h, boolean allowAgsl) {
            if (mode == MODE_DEFAULT) {
                canvas.drawColor(isDark ? 0xFF000000 : 0xFFF0F1F3);
                return;
            }
            if (mode == MODE_USER_CUSTOM) {
                if (customBitmap != null && !customBitmap.isRecycled()) {
                    drawCenterCropBitmap(canvas, customBitmap, w, h);
                } else {
                    fbPaint.setShader(new LinearGradient(
                            0f, 0f, w, h,
                            isDark
                                    ? new int[]{0xFF0A1428, 0xFF122342, 0xFF0C1830}
                                    : new int[]{0xFFE6F1FC, 0xFFF4F9FF, 0xFFDCECFB},
                            new float[]{0f, 0.52f, 1f},
                            Shader.TileMode.CLAMP));
                    canvas.drawRect(0f, 0f, w, h, fbPaint);
                    fbPaint.setShader(null);
                }
                return;
            }
            // MODE_OBREEZE_SPECIAL: Prefer native 1200x2670 float64 lossless Calm-Blue Liquid Wallpaper!
            Bitmap specialBmp = loadSpecialWallpaperBitmap(getContext(), isDark);
            if (specialBmp != null && !specialBmp.isRecycled()) {
                drawCenterCropBitmap(canvas, specialBmp, w, h);
                return;
            }
            if (allowAgsl && Build.VERSION.SDK_INT >= 33 && !agslFailed) {
                try {
                    if (agslShader == null) {
                        agslShader = new RuntimeShader(OBREEZE_LIQUID_GLASS_AGSL);
                    }
                    if (w != lastShaderW || h != lastShaderH || isDark != lastShaderDark) {
                        agslShader.setFloatUniform("uRes", (float) w, (float) h);
                        agslShader.setFloatUniform("uDark", isDark ? 1.0f : 0.0f);
                        shaderPaint.setShader(agslShader);
                        lastShaderW = w;
                        lastShaderH = h;
                        lastShaderDark = isDark;
                    }
                    canvas.drawRect(0f, 0f, w, h, shaderPaint);
                    return;
                } catch (Throwable t) {
                    agslFailed = true;
                    Log.w(TAG, "OBreeze AGSL shader fallback", t);
                }
            }
            drawCanvasFallbackLiquidGlass(canvas, w, h, isDark);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (mode == MODE_DEFAULT) {
                canvas.drawColor(isDark ? 0xFF000000 : 0xFFF0F1F3);
                return;
            }

            if (useUnifiedCachedBitmap) {
                Bitmap unified = ensureUnifiedNtpBitmap(w, h);
                if (unified != null && !unified.isRecycled()) {
                    drawCenterCropBitmap(canvas, unified, w, h);
                    return;
                }
            }
            drawUnblurredContent(canvas, w, h, canvas.isHardwareAccelerated());
        }

        private void drawCenterCropBitmap(Canvas canvas, Bitmap bmp, int w, int h) {
            int bw = bmp.getWidth();
            int bh = bmp.getHeight();
            if (bw <= 0 || bh <= 0) return;
            float scale = Math.max((float) w / bw, (float) h / bh);
            float dx = (w - bw * scale) * 0.5f;
            float dy = (h - bh * scale) * 0.5f;
            bmpMatrix.reset();
            bmpMatrix.setScale(scale, scale);
            bmpMatrix.postTranslate(dx, dy);
            canvas.drawBitmap(bmp, bmpMatrix, bmpPaint);
        }

        private void drawCanvasFallbackLiquidGlass(Canvas canvas, int w, int h, boolean dark) {
            fbPaint.setShader(new LinearGradient(
                    0f, 0f, w, h,
                    dark ? new int[]{0xFF040B1B, 0xFF0B2F70, 0xFF08204B}
                         : new int[]{0xFFF3F9FF, 0xFFCCE7FD, 0xFF8CC9FA},
                    new float[]{0f, 0.54f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, fbPaint);

            // Sweeping diagonal optical blue glass beam (zero bubbles)
            fbPaint.setShader(new LinearGradient(
                    w * 0.10f, h * 0.15f, w * 0.90f, h * 0.82f,
                    dark ? new int[]{0x001264D6, 0x701678E8, 0x581DB4F0, 0x000A3C92}
                         : new int[]{0x004EA4F7, 0x604CA6F8, 0x5478D6FA, 0x00FFFFFF},
                    new float[]{0f, 0.38f, 0.68f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, fbPaint);
            fbPaint.setShader(null);
        }
    }

    // =========================================================================
    // Headless Photo Picker Fragment for Card 3 ("User custom")
    // =========================================================================

    @SuppressWarnings("deprecation")
    public static final class CouiWallpaperPickerFragment extends Fragment {
        private static final int REQ_PICK_IMAGE = 0x5B21;
        private static volatile PickerCallback sPendingCallback;

        interface PickerCallback {
            void onImagePicked(Bitmap bmp);
        }

        static void launch(Activity activity, PickerCallback cb) {
            if (activity == null) return;
            sPendingCallback = cb;
            try {
                FragmentManager fm = activity.getFragmentManager();
                Fragment old = fm.findFragmentByTag(PICKER_FRAG_TAG);
                if (old != null) {
                    fm.beginTransaction().remove(old).commitAllowingStateLoss();
                }
                CouiWallpaperPickerFragment frag = new CouiWallpaperPickerFragment();
                fm.beginTransaction().add(frag, PICKER_FRAG_TAG).commitAllowingStateLoss();
            } catch (Throwable t) {
                Log.w(TAG, "Failed launching CouiWallpaperPickerFragment", t);
            }
        }

        @Override
        public void onAttach(Context context) {
            super.onAttach(context);
            try {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                startActivityForResult(intent, REQ_PICK_IMAGE);
            } catch (Throwable t) {
                try {
                    Intent fb = new Intent(Intent.ACTION_GET_CONTENT);
                    fb.setType("image/*");
                    startActivityForResult(fb, REQ_PICK_IMAGE);
                } catch (Throwable t2) {
                    Log.w(TAG, "Photo picker launch failed", t2);
                    removeSelf();
                }
            }
        }

        @Override
        public void onActivityResult(int requestCode, int resultCode, Intent data) {
            super.onActivityResult(requestCode, resultCode, data);
            if (requestCode == REQ_PICK_IMAGE && resultCode == Activity.RESULT_OK
                    && data != null && data.getData() != null) {
                Uri uri = data.getData();
                Bitmap decoded = decodeScaledUri(getActivity(), uri, 1600);
                PickerCallback cb = sPendingCallback;
                sPendingCallback = null;
                if (decoded != null && cb != null) {
                    cb.onImagePicked(decoded);
                }
            } else {
                sPendingCallback = null;
            }
            removeSelf();
        }

        private void removeSelf() {
            try {
                Activity a = getActivity();
                if (a != null && !a.isDestroyed()) {
                    a.getFragmentManager().beginTransaction().remove(this).commitAllowingStateLoss();
                }
            } catch (Throwable ignored) {}
        }

        private static Bitmap decodeScaledUri(Context ctx, Uri uri, int maxSide) {
            if (ctx == null || uri == null) return null;
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                    if (is == null) return null;
                    BitmapFactory.decodeStream(is, null, bounds);
                }
                int sample = 1;
                int longest = Math.max(bounds.outWidth, bounds.outHeight);
                while (longest / sample > maxSide) sample *= 2;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                    if (is == null) return null;
                    return BitmapFactory.decodeStream(is, null, opts);
                }
            } catch (Throwable t) {
                Log.w(TAG, "decodeScaledUri failed", t);
                return null;
            }
        }
    }

    // =========================================================================
    // Native ColorOS 17 "Customize" Overlay (Modeled 1:1 on screen-color-modee.png)
    // =========================================================================

    public static final class CouiCustomizeOverlay extends FrameLayout {
        private final Activity activity;
        private final boolean isDark;
        private final Runnable onApplied;
        private final Runnable onVisibilityChanged;

        private int draftMode;
        private int draftBlur;
        private Bitmap draftCustomBitmap;

        private final PreviewPagerView previewPager;
        private final TextView cardLabelTv;
        private final TextView blurValueTv;
        private final SeekBar blurSeekBar;
        private final ObreezeWallpaperView[] cardWpViews = new ObreezeWallpaperView[3];
        private final LinearLayout[] cardMockupOverlays = new LinearLayout[3];
        private TextView customPickChipTv;
        private final View[] dotViews = new View[3];
        boolean closing = false;
        private Object onBackInvokedCb = null;

        public CouiCustomizeOverlay(
                Activity activity, boolean isDark, int statusBarH, int navBottomPad,
                Runnable onApplied, Runnable onVisibilityChanged) {
            super(activity);
            this.activity = activity;
            this.isDark = isDark;
            this.onApplied = onApplied;
            this.onVisibilityChanged = onVisibilityChanged;

            this.draftMode = getSavedWallpaperMode(activity);
            this.draftBlur = getSavedBlurLevel(activity);
            this.draftCustomBitmap = loadSavedCustomBitmap(activity);

            int canvasCol = isDark ? 0xFF000000 : 0xFFF0F1F3;
            int cardCol = isDark ? 0xFF1C1C1E : 0xFFFFFFFF;
            int titleCol = isDark ? 0xF2FFFFFF : 0xFF191919;
            int subCol = isDark ? 0xFF8E8E93 : 0xFF666666;

            setBackgroundColor(canvasCol);
            setElevation(dpF(activity, 48f));
            setTranslationZ(dpF(activity, 48f));
            setClickable(true);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClipChildren(false);
            setClipToPadding(false);

            LinearLayout rootCol = new LinearLayout(activity);
            rootCol.setOrientation(LinearLayout.VERTICAL);
            rootCol.setClipChildren(false);
            rootCol.setClipToPadding(false);
            int topPad = Math.max(dp(activity, 32), statusBarH) + dp(activity, 8);
            rootCol.setPadding(0, topPad, 0, Math.max(dp(activity, 104), navBottomPad + dp(activity, 90)));

            // 1. Top Header Bar matching "<- Screen color mode" in screen-color-modee.png 1:1
            LinearLayout header = new LinearLayout(activity);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setClipChildren(false);
            header.setClipToPadding(false);
            header.setPadding(dp(activity, 16), dp(activity, 4), dp(activity, 16), dp(activity, 14));

            GlassCircleBackButton backBtn = new GlassCircleBackButton(activity, isDark);
            backBtn.setContentDescription("Back");
            backBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    discardAndClose();
                }
            });
            header.addView(backBtn, new LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 40)));

            TextView titleTv = new TextView(activity);
            titleTv.setText("Customize");
            titleTv.setTextColor(titleCol);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
            titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = dp(activity, 14);
            header.addView(titleTv, tlp);
            rootCol.addView(header, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // 2. Large Rounded Swipeable 3-Card Wallpaper Preview (matching screen-color-modee.png hero preview)
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int cardH = Math.max(dp(activity, 260), Math.min(dp(activity, 340), Math.round(dm.heightPixels * 0.37f)));

            FrameLayout pagerWrap = new FrameLayout(activity);
            pagerWrap.setClipChildren(false);
            pagerWrap.setClipToPadding(false);

            previewPager = new PreviewPagerView(activity, draftMode, new PreviewPagerView.PageListener() {
                @Override
                public void onPageSelected(int page) {
                    draftMode = page;
                    syncSelectionUi();
                }
            });
            for (int i = 0; i < 3; i++) {
                previewPager.addView(buildPreviewCard(i));
            }
            pagerWrap.addView(previewPager, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, cardH));

            // Subtle capsule dot indicator floating inside bottom edge of preview card
            LinearLayout dotsRow = new LinearLayout(activity);
            dotsRow.setOrientation(LinearLayout.HORIZONTAL);
            dotsRow.setGravity(Gravity.CENTER);
            GradientDrawable dotPillBg = new GradientDrawable();
            dotPillBg.setShape(GradientDrawable.RECTANGLE);
            dotPillBg.setCornerRadius(dpF(activity, 12f));
            dotPillBg.setColor(isDark ? 0x58000000 : 0x58FFFFFF);
            dotsRow.setBackground(dotPillBg);
            dotsRow.setPadding(dp(activity, 8), dp(activity, 5), dp(activity, 8), dp(activity, 5));
            for (int i = 0; i < 3; i++) {
                View dot = new View(activity);
                dotViews[i] = dot;
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(activity, 6), dp(activity, 6));
                if (i > 0) dlp.leftMargin = dp(activity, 6);
                dotsRow.addView(dot, dlp);
            }
            FrameLayout.LayoutParams dotsLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            dotsLp.bottomMargin = dp(activity, 12);
            pagerWrap.addView(dotsRow, dotsLp);

            LinearLayout.LayoutParams pwLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, cardH);
            pwLp.leftMargin = dp(activity, 16);
            pwLp.rightMargin = dp(activity, 16);
            rootCol.addView(pagerWrap, pwLp);

            // 3. Card Label (exact "Screen color temperature" typography, subtle color & left alignment!)
            cardLabelTv = new TextView(activity);
            cardLabelTv.setText(CARD_LABELS[draftMode]);
            cardLabelTv.setTextColor(subCol);
            cardLabelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            cardLabelTv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lblLp.leftMargin = dp(activity, 32);
            lblLp.topMargin = dp(activity, 14);
            lblLp.bottomMargin = dp(activity, 16);
            rootCol.addView(cardLabelTv, lblLp);

            // 4. COUI "Blur level" (0-100) Slider Card (exact "Saturation" card from screen-color-modee.png)
            LinearLayout sliderCard = new LinearLayout(activity);
            sliderCard.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable scBg = new GradientDrawable();
            scBg.setShape(GradientDrawable.RECTANGLE);
            scBg.setCornerRadius(dpF(activity, 20f));
            scBg.setColor(cardCol);
            sliderCard.setBackground(scBg);
            sliderCard.setPadding(dp(activity, 18), dp(activity, 16), dp(activity, 18), dp(activity, 18));

            LinearLayout sliderTop = new LinearLayout(activity);
            sliderTop.setOrientation(LinearLayout.HORIZONTAL);
            sliderTop.setGravity(Gravity.CENTER_VERTICAL);

            TextView blurTitleTv = new TextView(activity);
            blurTitleTv.setText("Blur level");
            blurTitleTv.setTextColor(titleCol);
            blurTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            blurTitleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            sliderTop.addView(blurTitleTv, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            blurValueTv = new TextView(activity);
            blurValueTv.setTextColor(subCol);
            blurValueTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            blurValueTv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            sliderTop.addView(blurValueTv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            sliderCard.addView(sliderTop, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            blurSeekBar = new SeekBar(activity);
            blurSeekBar.setMax(100);
            blurSeekBar.setProgress(draftBlur);
            blurSeekBar.setSplitTrack(false);
            blurSeekBar.setPadding(0, dp(activity, 6), 0, dp(activity, 6));
            blurSeekBar.setThumbTintList(null);
            blurSeekBar.setThumb(new ColorDrawable(Color.TRANSPARENT));
            blurSeekBar.setThumbOffset(0);
            blurSeekBar.setProgressDrawable(new CouiCapsuleSliderDrawable(activity, blurSeekBar, isDark));
            blurSeekBar.setMinimumHeight(dp(activity, 32));
            blurSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                    draftBlur = Math.max(0, Math.min(100, progress));
                    updateBlurUi();
                }
                @Override public void onStartTrackingTouch(SeekBar sb) {}
                @Override public void onStopTrackingTouch(SeekBar sb) {}
            });
            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 32));
            sbLp.topMargin = dp(activity, 10);
            sliderCard.addView(blurSeekBar, sbLp);

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.leftMargin = dp(activity, 16);
            cardLp.rightMargin = dp(activity, 16);
            rootCol.addView(sliderCard, cardLp);

            addView(rootCol, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            // 5. Floating Unified Liquid Glass Action Pill [ ✓ | × ] at bottom
            FloatingActionPillView actionPill = new FloatingActionPillView(
                    activity, isDark,
                    new Runnable() {
                        @Override public void run() { applyAndClose(); }
                    },
                    new Runnable() {
                        @Override public void run() { discardAndClose(); }
                    });
            FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(
                    dp(activity, 152), dp(activity, 58), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            pillLp.bottomMargin = Math.max(dp(activity, 26), navBottomPad + dp(activity, 4));
            addView(actionPill, pillLp);

            syncSelectionUi();
            updateBlurUi();
        }

        private View buildPreviewCard(final int cardIndex) {
            FrameLayout card = new FrameLayout(activity);
            final float radiusPx = dpF(activity, 20f);
            card.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                }
            });
            card.setClipToOutline(true);

            ObreezeWallpaperView wp = new ObreezeWallpaperView(activity);
            cardWpViews[cardIndex] = wp;
            wp.configure(cardIndex, isDark, draftBlur, cardIndex == MODE_USER_CUSTOM ? draftCustomBitmap : null);
            card.addView(wp, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            // Crisp miniature NTP mockup overlay so user sees exact Search + glass shortcut circles preview
            LinearLayout mock = new LinearLayout(activity);
            cardMockupOverlays[cardIndex] = mock;
            mock.setOrientation(LinearLayout.VERTICAL);
            mock.setGravity(Gravity.CENTER_HORIZONTAL);
            mock.setPadding(dp(activity, 24), dp(activity, 34), dp(activity, 24), dp(activity, 32));

            int txtCol = isDark ? 0xF2FFFFFF : 0xFF191919;
            TextView mockTitle = new TextView(activity);
            mockTitle.setText("Search");
            mockTitle.setTextColor(txtCol);
            mockTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
            mockTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            mockTitle.setGravity(Gravity.CENTER);
            mock.addView(mockTitle, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // Mini glass search pill
            View mockPill = new View(activity);
            GradientDrawable mpBg = new GradientDrawable();
            mpBg.setShape(GradientDrawable.RECTANGLE);
            mpBg.setCornerRadius(dpF(activity, 13f));
            mpBg.setColor(isDark ? 0xC41E1E22 : 0xE6FFFFFF);
            mpBg.setStroke(Math.max(1, dp(activity, 0.7f)), isDark ? 0x36FFFFFF : 0x24000000);
            mockPill.setBackground(mpBg);
            LinearLayout.LayoutParams mpLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 26));
            mpLp.topMargin = dp(activity, 14);
            mpLp.leftMargin = dp(activity, 14);
            mpLp.rightMargin = dp(activity, 14);
            mock.addView(mockPill, mpLp);

            // 4 mini floating Liquid Glass shortcut circles
            LinearLayout circles = new LinearLayout(activity);
            circles.setOrientation(LinearLayout.HORIZONTAL);
            circles.setGravity(Gravity.CENTER);
            for (int c = 0; c < 4; c++) {
                View circ = new View(activity);
                GradientDrawable cb = new GradientDrawable();
                cb.setShape(GradientDrawable.OVAL);
                cb.setColor(isDark ? 0xC81C1C20 : 0xECFFFFFF);
                cb.setStroke(Math.max(1, dp(activity, 0.7f)), isDark ? 0x42FFFFFF : 0x20000000);
                circ.setBackground(cb);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 32));
                if (c > 0) clp.leftMargin = dp(activity, 16);
                circles.addView(circ, clp);
            }
            LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            crLp.topMargin = dp(activity, 18);
            mock.addView(circles, crLp);

            // Card 2 ("User custom"): sleek floating "Choose image" pill chip
            if (cardIndex == MODE_USER_CUSTOM) {
                TextView pickChip = new TextView(activity);
                customPickChipTv = pickChip;
                pickChip.setText(draftCustomBitmap != null ? "Change photo" : "Choose image");
                pickChip.setTextColor(isDark ? 0xF5FFFFFF : 0xFF141414);
                pickChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                pickChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                pickChip.setGravity(Gravity.CENTER);
                pickChip.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 8));
                GradientDrawable chipBg = new GradientDrawable();
                chipBg.setShape(GradientDrawable.RECTANGLE);
                chipBg.setCornerRadius(dpF(activity, 18f));
                chipBg.setColor(isDark ? 0xD826262A : 0xEEFFFFFF);
                chipBg.setStroke(Math.max(1, dp(activity, 0.8f)), isDark ? 0x48FFFFFF : 0x22000000);
                pickChip.setBackground(chipBg);
                pickChip.setClickable(true);
                pickChip.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        CouiWallpaperPickerFragment.launch(activity, new CouiWallpaperPickerFragment.PickerCallback() {
                            @Override
                            public void onImagePicked(final Bitmap bmp) {
                                post(new Runnable() {
                                    @Override
                                    public void run() {
                                        draftCustomBitmap = bmp;
                                        draftMode = MODE_USER_CUSTOM;
                                        if (customPickChipTv != null) {
                                            customPickChipTv.setText("Change photo");
                                        }
                                        updateBlurUi();
                                        syncSelectionUi();
                                        bringToFront();
                                        requestFocus();
                                        if (onVisibilityChanged != null) {
                                            onVisibilityChanged.run();
                                        }
                                    }
                                });
                            }
                        });
                    }
                });
                LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                chipLp.topMargin = dp(activity, 26);
                mock.addView(pickChip, chipLp);
            }

            card.addView(mock, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            // Subtle hairline border around preview card
            View border = new View(activity);
            GradientDrawable bDraw = new GradientDrawable();
            bDraw.setShape(GradientDrawable.RECTANGLE);
            bDraw.setCornerRadius(radiusPx);
            bDraw.setColor(Color.TRANSPARENT);
            bDraw.setStroke(Math.max(1, dp(activity, 0.8f)), isDark ? 0x28FFFFFF : 0x16000000);
            border.setBackground(bDraw);
            border.setClickable(false);
            card.addView(border, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            return card;
        }

        private void syncSelectionUi() {
            int idx = Math.max(0, Math.min(2, draftMode));
            cardLabelTv.setText(CARD_LABELS[idx]);
            for (int i = 0; i < 3; i++) {
                View dot = dotViews[i];
                if (dot == null) continue;
                boolean active = (i == idx);
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.RECTANGLE);
                gd.setCornerRadius(dpF(activity, 3f));
                gd.setColor(active ? (isDark ? 0xFFFFFFFF : 0xFF191919) : (isDark ? 0x55FFFFFF : 0x44191919));
                dot.setBackground(gd);
                ViewGroup.LayoutParams dlp = dot.getLayoutParams();
                int wantW = active ? dp(activity, 16) : dp(activity, 6);
                if (dlp != null && dlp.width != wantW) {
                    dlp.width = wantW;
                    dot.setLayoutParams(dlp);
                }
            }
        }

        private void updateBlurUi() {
            blurValueTv.setText(draftBlur == 0 ? "0 · Off" : String.valueOf(draftBlur));
            for (int i = 0; i < 3; i++) {
                if (cardWpViews[i] != null) {
                    cardWpViews[i].configure(i, isDark, draftBlur, i == MODE_USER_CUSTOM ? draftCustomBitmap : null);
                }
            }
        }

        void showAnimated() {
            setAlpha(0f);
            setTranslationX(dpF(activity, 36f));
            animate().alpha(1f).translationX(0f)
                    .setDuration(240L)
                    .setInterpolator(new DecelerateInterpolator(2.0f))
                    .start();
            requestFocus();
        }

        private void applyAndClose() {
            if (closing) return;
            closing = true;
            saveSettings(activity, draftMode, draftBlur, draftCustomBitmap);
            if (onApplied != null) {
                onApplied.run();
            }
            closeAnimated();
        }

        private void discardAndClose() {
            if (closing) return;
            closing = true;
            closeAnimated();
        }

        private void closeAnimated() {
            animate().alpha(0f).translationX(dpF(activity, 28f))
                    .setDuration(190L)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            ViewParent p = getParent();
                            if (p instanceof ViewGroup) {
                                ((ViewGroup) p).removeView(CouiCustomizeOverlay.this);
                            }
                            if (onVisibilityChanged != null) {
                                onVisibilityChanged.run();
                            }
                        }
                    })
                    .start();
        }

        @Override
        public void onWindowFocusChanged(boolean hasWindowFocus) {
            super.onWindowFocusChanged(hasWindowFocus);
            if (hasWindowFocus && !closing) {
                bringToFront();
                requestFocus();
                if (onVisibilityChanged != null) {
                    onVisibilityChanged.run();
                }
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    android.window.OnBackInvokedCallback cb = new android.window.OnBackInvokedCallback() {
                        @Override
                        public void onBackInvoked() {
                            discardAndClose();
                        }
                    };
                    onBackInvokedCb = cb;
                    activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                            android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, cb);
                } catch (Throwable ignored) {}
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            if (Build.VERSION.SDK_INT >= 33 && onBackInvokedCb != null) {
                try {
                    activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                            (android.window.OnBackInvokedCallback) onBackInvokedCb);
                } catch (Throwable ignored) {}
                onBackInvokedCb = null;
            }
            super.onDetachedFromWindow();
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                discardAndClose();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
    }

    /**
     * Smooth 3-page snapping horizontal swipe pager with 120Hz spring physics (zero external deps).
     */
    private static final class PreviewPagerView extends ViewGroup {
        interface PageListener {
            void onPageSelected(int page);
        }

        private final PageListener listener;
        private final int touchSlop;
        private int currentPage;
        private float scrollPos; // in page units 0..2
        private float scrollVel = 0f;
        private float scrollTarget;
        private boolean animRunning = false;
        private long lastNanos = 0L;

        private float downX, downY, lastX;
        private long lastMs;
        private float velPxPerSec = 0f;
        private boolean dragging = false;

        private final Choreographer.FrameCallback tick = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long nanos) {
                if (!animRunning) return;
                float dt = (lastNanos == 0L) ? 0.008f
                        : Math.max(0.004f, Math.min(0.025f, (nanos - lastNanos) / 1_000_000_000f));
                lastNanos = nanos;
                float accel = 420f * (scrollTarget - scrollPos) - 36f * scrollVel;
                scrollVel += accel * dt;
                scrollPos += scrollVel * dt;
                applyPageScroll();
                if (Math.abs(scrollTarget - scrollPos) < 0.002f && Math.abs(scrollVel) < 0.01f) {
                    scrollPos = scrollTarget;
                    scrollVel = 0f;
                    applyPageScroll();
                    animRunning = false;
                } else {
                    Choreographer.getInstance().postFrameCallback(this);
                }
            }
        };

        PreviewPagerView(Context ctx, int initialPage, PageListener listener) {
            super(ctx);
            this.listener = listener;
            this.touchSlop = Math.max(dp(ctx, 8), ViewConfiguration.get(ctx).getScaledTouchSlop());
            this.currentPage = Math.max(0, Math.min(2, initialPage));
            this.scrollPos = this.currentPage;
            this.scrollTarget = this.currentPage;
            setClipChildren(true);
        }

        private void startSpring() {
            if (!animRunning) {
                lastNanos = 0L;
                animRunning = true;
                Choreographer.getInstance().postFrameCallback(tick);
            }
        }

        private void applyPageScroll() {
            int w = getWidth();
            if (w <= 0) return;
            int gap = dp(getContext(), 12);
            int stride = w + gap;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                c.setTranslationX((i - scrollPos) * stride);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            int h = MeasureSpec.getSize(heightMeasureSpec);
            int cw = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY);
            int ch = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).measure(cw, ch);
            }
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int w = r - l;
            int h = b - t;
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).layout(0, 0, w, h);
            }
            applyPageScroll();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    lastX = downX;
                    lastMs = ev.getEventTime();
                    velPxPerSec = 0f;
                    dragging = false;
                    return false;
                case MotionEvent.ACTION_MOVE: {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.15f) {
                        dragging = true;
                        if (animRunning) {
                            animRunning = false;
                            Choreographer.getInstance().removeFrameCallback(tick);
                        }
                        return true;
                    }
                    return false;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    return false;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int w = Math.max(1, getWidth());
            int maxPage = Math.max(0, getChildCount() - 1);
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    lastX = downX;
                    lastMs = ev.getEventTime();
                    velPxPerSec = 0f;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    long now = ev.getEventTime();
                    long dtMs = now - lastMs;
                    if (dtMs > 0 && dtMs < 120) {
                        velPxPerSec = velPxPerSec * 0.4f + ((ev.getX() - lastX) * 1000f / dtMs) * 0.6f;
                    }
                    lastX = ev.getX();
                    lastMs = now;
                    float dx = ev.getX() - downX;
                    if (!dragging && Math.abs(dx) > touchSlop) {
                        dragging = true;
                        if (animRunning) {
                            animRunning = false;
                            Choreographer.getInstance().removeFrameCallback(tick);
                        }
                    }
                    if (dragging) {
                        float raw = currentPage - dx / w;
                        if (raw < 0f) raw *= 0.30f;
                        else if (raw > maxPage) raw = maxPage + (raw - maxPage) * 0.30f;
                        scrollPos = raw;
                        applyPageScroll();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (dragging) {
                        dragging = false;
                        float dx = ev.getX() - downX;
                        int target = currentPage;
                        if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                            if (dx < -w * 0.22f || velPxPerSec < -dpF(getContext(), 340f)) {
                                target = Math.min(maxPage, currentPage + 1);
                            } else if (dx > w * 0.22f || velPxPerSec > dpF(getContext(), 340f)) {
                                target = Math.max(0, currentPage - 1);
                            }
                        }
                        boolean changed = (target != currentPage);
                        currentPage = target;
                        scrollTarget = target;
                        scrollVel = -velPxPerSec / w;
                        startSpring();
                        if (changed && listener != null) {
                            listener.onPageSelected(currentPage);
                        }
                    }
                    return true;
                }
            }
            return true;
        }

        @Override
        protected void onDetachedFromWindow() {
            if (animRunning) {
                animRunning = false;
                Choreographer.getInstance().removeFrameCallback(tick);
            }
            super.onDetachedFromWindow();
        }
    }

    /** 40dp Floating Liquid Glass circular back button matching screen-color-modee.png top-left. */
    private static final class GlassCircleBackButton extends View {
        private final boolean isDark;
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        GlassCircleBackButton(Context ctx, boolean isDark) {
            super(ctx);
            this.isDark = isDark;
            setClickable(true);
            setFocusable(true);
            setElevation(dpF(ctx, 6f));
            if (Build.VERSION.SDK_INT >= 28) {
                setOutlineSpotShadowColor(isDark ? 0x50000000 : 0x26000000);
                setOutlineAmbientShadowColor(isDark ? 0x28000000 : 0x14000000);
            }
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int d = Math.min(view.getWidth(), view.getHeight());
                    if (d > 0) outline.setOval(0, 0, d, d);
                }
            });
            rimP.setStyle(Paint.Style.STROKE);
            iconP.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = Math.min(w, h) * 0.5f;
            rf.set(0.75f, 0.75f, w - 0.75f, h - 0.75f);
            fillP.setColor(isDark ? 0xE6222226 : 0xF5FFFFFF);
            canvas.drawRoundRect(rf, r, r, fillP);
            rimP.setStrokeWidth(dpF(getContext(), 0.75f));
            rimP.setColor(isDark ? 0x2CFFFFFF : 0x14000000);
            canvas.drawRoundRect(rf, r, r, rimP);
            iconP.setColor(isDark ? 0xF5FFFFFF : 0xFF141414);
            FluentIcons.drawCentered(canvas, FluentIcons.BACK, w * 0.5f, h * 0.5f, dpF(getContext(), 20f), iconP);
        }
    }

    /** 18dp ColorOS 17 capsule slider matching "Saturation" in screen-color-modee.png 1:1. */
    private static final class CouiCapsuleSliderDrawable extends Drawable {
        private final Context ctx;
        private final SeekBar sb;
        private final boolean isDark;
        private final Paint trackP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint activeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        CouiCapsuleSliderDrawable(Context ctx, SeekBar sb, boolean isDark) {
            this.ctx = ctx;
            this.sb = sb;
            this.isDark = isDark;
        }

        @Override
        protected boolean onLevelChange(int level) {
            invalidateSelf();
            return true;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float r = dpF(ctx, 9f);
            float cy = b.exactCenterY();
            float trackL = b.left + dpF(ctx, 2f);
            float trackR = Math.max(trackL + 2f * r, b.right - dpF(ctx, 2f));
            int max = Math.max(1, sb.getMax());
            float frac = Math.max(0f, Math.min(1f, (float) sb.getProgress() / max));
            float thumbCx = (trackL + r) + frac * Math.max(0f, (trackR - trackL) - 2f * r);

            trackP.setColor(isDark ? 0xFF2C2C2E : 0xFFE5E6EA);
            rf.set(trackL, cy - r, trackR, cy + r);
            canvas.drawRoundRect(rf, r, r, trackP);

            activeP.setColor(isDark ? 0xFF1A8CFF : 0xFF007AFF);
            rf.set(trackL, cy - r, Math.min(trackR, thumbCx + r), cy + r);
            canvas.drawRoundRect(rf, r, r, activeP);

            float thumbR = r - dpF(ctx, 2.2f);
            shadowP.setColor(isDark ? 0x38000000 : 0x26000000);
            canvas.drawCircle(thumbCx, cy + dpF(ctx, 0.7f), thumbR + dpF(ctx, 0.35f), shadowP);
            thumbP.setColor(0xFFFFFFFF);
            canvas.drawCircle(thumbCx, cy, thumbR, thumbP);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Bottom Floating Unified Liquid Glass Action Pill [ ✓ | × ]
     * matching the expanded Extension Pill 1:1 in glass surface, sheen, rim, hairline divider & elevation shadow.
     */
    private static final class FloatingActionPillView extends View {
        private final boolean isDark;
        private final Runnable onConfirm;
        private final Runnable onCancel;
        private final Paint surfaceP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint divP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pressP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final RectF hlRf = new RectF();
        private LinearGradient sheenGrad, rimGrad;
        private int lastW = -1, lastH = -1;
        private int pressedHalf = 0; // 0=none, 1=left(✓), 2=right(×)

        FloatingActionPillView(Context ctx, boolean isDark, Runnable onConfirm, Runnable onCancel) {
            super(ctx);
            this.isDark = isDark;
            this.onConfirm = onConfirm;
            this.onCancel = onCancel;
            setClickable(true);
            setElevation(dpF(ctx, 12f));
            if (Build.VERSION.SDK_INT >= 28) {
                setOutlineSpotShadowColor(0x38000000);
                setOutlineAmbientShadowColor(0x20000000);
            }
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int w = view.getWidth(), h = view.getHeight();
                    if (w > 0 && h > 0) {
                        outline.setRoundRect(0, 0, w, h, Math.min(w, h) * 0.5f);
                        outline.setAlpha(1.0f);
                    }
                }
            });
            borderP.setStyle(Paint.Style.STROKE);
            divP.setStyle(Paint.Style.STROKE);
            divP.setStrokeCap(Paint.Cap.ROUND);
            iconP.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = Math.min(w, h) * 0.5f;
            rf.set(0.75f, 0.75f, w - 0.75f, h - 0.75f);

            surfaceP.setColor(isDark ? 0xE61F1F24 : 0xF2FFFFFF);
            canvas.drawRoundRect(rf, r, r, surfaceP);

            if (w != lastW || h != lastH) {
                lastW = w;
                lastH = h;
                sheenGrad = new LinearGradient(
                        0, 0, w * 0.48f, h,
                        isDark ? new int[]{0x2CFFFFFF, 0x08FFFFFF, 0x10000000}
                               : new int[]{0x70FFFFFF, 0x1AFFFFFF, 0x14DCE4F0},
                        new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP);
                rimGrad = new LinearGradient(
                        0, 0, w, h,
                        isDark ? new int[]{0x84FFFFFF, 0x26FFFFFF, 0x58FFFFFF}
                               : new int[]{0xFFFFFFFF, 0x62FFFFFF, 0xF2FFFFFF},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            }
            sheenP.setShader(sheenGrad);
            canvas.drawRoundRect(rf, r, r, sheenP);

            borderP.setShader(null);
            borderP.setStrokeWidth(dpF(getContext(), 0.6f));
            borderP.setColor(isDark ? 0x28FFFFFF : 0x16000000);
            canvas.drawRoundRect(rf, r, r, borderP);

            float inset = dpF(getContext(), 0.8f);
            rf.inset(inset, inset);
            if (!CouiLiquidGlassShader.drawSpecularGlassRim(canvas, rf, r - inset, isDark, dpF(getContext(), 1.3f))) {
                borderP.setStrokeWidth(dpF(getContext(), 1.15f));
                borderP.setShader(rimGrad);
                canvas.drawRoundRect(rf, r - inset, r - inset, borderP);
            }

            float midX = w * 0.5f;
            float cy = h * 0.5f;
            float leftCx = w * 0.25f;
            float rightCx = w * 0.75f;

            // Hairline vertical divider matching expanded Extension pill 1:1
            divP.setColor(isDark ? 0x2CFFFFFF : 0x1C000000);
            divP.setStrokeWidth(dpF(getContext(), 1.0f));
            float halfDiv = dpF(getContext(), 11f);
            canvas.drawLine(midX, cy - halfDiv, midX, cy + halfDiv, divP);

            if (pressedHalf != 0) {
                float cx = (pressedHalf == 1) ? leftCx : rightCx;
                float hr = dpF(getContext(), 22f);
                hlRf.set(cx - hr, cy - hr, cx + hr, cy + hr);
                pressP.setColor(isDark ? 0x24FFFFFF : 0x14000000);
                canvas.drawRoundRect(hlRf, hr, hr, pressP);
            }

            int fg = isDark ? 0xF5FFFFFF : 0xFF141414;
            iconP.setColor(fg);
            float sL = (pressedHalf == 1) ? 0.90f : 1.0f;
            float sR = (pressedHalf == 2) ? 0.90f : 1.0f;
            FluentIcons.drawCentered(canvas, FluentIcons.CHECKMARK, leftCx, cy, dpF(getContext(), 22.5f) * sL, iconP);
            FluentIcons.drawCentered(canvas, FluentIcons.DISMISS, rightCx, cy, dpF(getContext(), 21.0f) * sR, iconP);
        }

        private int hitHalf(float x, float y) {
            float slop = dpF(getContext(), 10f);
            if (x < -slop || x > getWidth() + slop || y < -slop || y > getHeight() + slop) return 0;
            return (x < getWidth() * 0.5f) ? 1 : 2;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pressedHalf = hitHalf(ev.getX(), ev.getY());
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    int h = hitHalf(ev.getX(), ev.getY());
                    if (h != pressedHalf) {
                        pressedHalf = h;
                        invalidate();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    int h = hitHalf(ev.getX(), ev.getY());
                    int act = (h == pressedHalf) ? h : 0;
                    pressedHalf = 0;
                    invalidate();
                    if (act == 1 && onConfirm != null) onConfirm.run();
                    else if (act == 2 && onCancel != null) onCancel.run();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    pressedHalf = 0;
                    invalidate();
                    return true;
            }
            return true;
        }
    }
}
