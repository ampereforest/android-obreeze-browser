package org.chromium.chrome.browser.coui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;

/**
 * "Enable miuix navmenu": MIUIX icons everywhere and the menu in MIUIX layout.
 * Colours and corners are those of compose-miuix-ui/miuix (ListPopup, Colors); the menu is as compact as the standard one.
 */
final class MiuixStyle {
    static final float MENU_CORNER_DP = 16f;
    /** The size of the menu without MIUIX: 232 dp wide, 44 dp per row including its share of the dividers. */
    static final float MENU_WIDTH_DP = 232f;
    static final float MENU_BOTTOM_DP = 6f;
    static final float ROW_HEIGHT_DP = 42f;
    static final float ROW_SIDE_PADDING_DP = 18f;
    static final float ICON_DP = 22f;
    static final float ICON_GAP_DP = 14f;
    static final float DIVIDER_DP = 1f;
    static final float DIVIDER_GAP_DP = 2f;
    static final float TEXT_SP = 15.5f;

    /** The bottom bar has the measures of the one in MagicOS's Phone app. */
    static final float BAR_HEIGHT_DP = 52f;
    static final float BAR_SIDE_DP = 18f;

    private static final String PREFS_NAME = "coui_obreeze_customize";
    private static final String KEY_ENABLED = "magicui_nav_menu";
    private static volatile Boolean sEnabled;

    private MiuixStyle() {
    }

    static boolean isEnabled() {
        Boolean enabled = sEnabled;
        if (enabled == null) {
            Context context = application();
            if (context == null) return false;
            enabled = preferences(context).getBoolean(KEY_ENABLED, false);
            sEnabled = enabled;
        }
        return enabled;
    }

    static void setEnabled(Context context, boolean enabled) {
        sEnabled = enabled;
        preferences(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    static int surfaceContainer(boolean dark) {
        return dark ? 0xFF242424 : 0xFFFFFFFF;
    }

    static int onSurfaceContainer(boolean dark) {
        return dark ? 0xE6FFFFFF : 0xFF000000;
    }

    static int barIcon(boolean dark) {
        return dark ? 0xFFFFFFFF : 0xFF000000;
    }

    static int barSelection(boolean dark) {
        return dark ? 0x1FFFFFFF : 0x12000000;
    }

    static int dividerLine(boolean dark) {
        return dark ? 0xFF393939 : 0xFFE0E0E0;
    }

    static float windowDimming(boolean dark) {
        return dark ? 0.6f : 0.3f;
    }

    static Drawable rowBackground(boolean dark) {
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[] {android.R.attr.state_pressed}, new ColorDrawable(dark ? 0x1AFFFFFF : 0x1A000000));
        return background;
    }

    /** Every icon is drawn by its view, so each view has to draw again after a change. */
    static void redraw(View view) {
        view.invalidate();
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) redraw(group.getChildAt(i));
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static Context application() {
        try {
            return (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
