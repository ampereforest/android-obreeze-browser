package org.chromium.chrome.browser.coui;

import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.provider.Settings;

/**
 * ColorOS 17 (COUI) Hybrid Monet Bridge.
 *
 * Strictly enforces ColorOS 17's visual contract observed in Settings > Sound & vibration:
 * 1. Backgrounds, canvases, cards, search bars, tab switcher, navmenu, flyout menus, and toasts
 *    remain 100% neutral COUI Light (#F0F1F3/#F7F8FA canvas, #FFFFFF cards) and COUI Dark
 *    (#000000 canvas, #1C1C1E/#242426 cards) — NEVER tinted by wallpaper/Monet.
 * 2. ONLY sliders and toggle switches (plus Settings radio/checkbox controls) dynamically read
 *    the live system Monet primary accent (android.R.color.system_accent1_600 in Light Mode /
 *    android.R.color.system_accent1_200 in Dark Mode), falling back to ColorOS signature blue
 *    (#0066FF Light / #3385FF Dark) when unavailable or when wallpaper accent overlay is disabled.
 */
public final class CouiThemeBridge {
    // 100% Neutral COUI ColorOS 17 Surface Tokens (zero Monet tint)
    public static final int CANVAS_LIGHT = 0xFFF0F1F3;
    public static final int CANVAS_LIGHT_ALT = 0xFFF7F8FA;
    public static final int CANVAS_DARK = 0xFF000000;

    public static final int CARD_LIGHT = 0xFFFFFFFF;
    public static final int CARD_DARK = 0xFF1C1C1E;
    public static final int SURFACE_ELEVATED_LIGHT = 0xFFFFFFFF;
    public static final int SURFACE_ELEVATED_DARK = 0xFF242426;

    public static final int BORDER_HAIRLINE_LIGHT = 0x14000000;
    public static final int BORDER_HAIRLINE_DARK = 0x1FFFFFFF;

    public static final int SONNER_BG_LIGHT = 0xFFFFFFFF;
    public static final int SONNER_BORDER_LIGHT = 0x18000000;
    public static final int SONNER_BG_DARK = 0xFF262629;
    public static final int SONNER_BORDER_DARK = 0x24FFFFFF;

    // ColorOS signature blue fallbacks
    public static final int FALLBACK_ACCENT_LIGHT = 0xFF0066FF;
    public static final int FALLBACK_ACCENT_DARK = 0xFF3385FF;

    // Android 12+ (API 31+) public framework resource IDs (verified via android.jar)
    private static final int RES_SYSTEM_ACCENT1_600 = android.R.color.system_accent1_600;
    private static final int RES_SYSTEM_ACCENT1_200 = android.R.color.system_accent1_200;

    private CouiThemeBridge() {}

    /** Returns 100% neutral COUI page canvas color (never Monet-tinted). */
    public static int getCanvasColor(boolean isDark) {
        return isDark ? CANVAS_DARK : CANVAS_LIGHT;
    }

    /** Returns 100% neutral COUI card surface color (never Monet-tinted). */
    public static int getCardColor(boolean isDark) {
        return isDark ? CARD_DARK : CARD_LIGHT;
    }

    /** Returns 100% neutral COUI floating bar / menu surface color (never Monet-tinted). */
    public static int getFloatingSurfaceColor(boolean isDark) {
        return isDark ? SURFACE_ELEVATED_DARK : SURFACE_ELEVATED_LIGHT;
    }

    /** Returns 1px hairline border for COUI floating bars / menus. */
    public static int getHairlineBorderColor(boolean isDark) {
        return isDark ? BORDER_HAIRLINE_DARK : BORDER_HAIRLINE_LIGHT;
    }

    /**
     * Resolves the bridged ColorOS Monet primary accent STRICTLY for sliders and toggle switches.
     * Reads android.R.color.system_accent1_600 (Light) / android.R.color.system_accent1_200 (Dark),
     * falling back cleanly to ColorOS blue (#0066FF / #3385FF) when unavailable or unset.
     */
    public static int getControlAccentColor(Context ctx, boolean isDark) {
        int fallback = isDark ? FALLBACK_ACCENT_DARK : FALLBACK_ACCENT_LIGHT;
        if (ctx == null || Build.VERSION.SDK_INT < 31) {
            return fallback;
        }
        try {
            // Respect ColorOS wallpaper color overlay toggle if explicitly disabled (0)
            int overlayOn = Settings.System.getInt(
                    ctx.getContentResolver(), "wallpaper_color_overlay_enable", 1);
            if (overlayOn == 0) {
                return fallback;
            }
        } catch (Throwable ignored) {}

        try {
            int resId = isDark ? RES_SYSTEM_ACCENT1_200 : RES_SYSTEM_ACCENT1_600;
            int resolved = ctx.getResources().getColor(resId, ctx.getTheme());
            // Guard against transparent, pure black, or pure white degenerate values
            if (Color.alpha(resolved) < 0xF0) {
                return fallback;
            }
            int rgb = resolved & 0x00FFFFFF;
            if (rgb == 0x000000 || rgb == 0xFFFFFF) {
                return fallback;
            }
            return resolved | 0xFF000000;
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
