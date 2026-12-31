package org.chromium.chrome.browser.coui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlendMode;
import android.graphics.BlendModeColorFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.BlurMaskFilter;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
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
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Spannable;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.SearchEvent;
import android.view.SurfaceControl;
import android.view.SurfaceView;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EdgeEffect;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * ColorOS 17 (COUI 17) & Liquid Glass UI Engine for Titanium Browser (Round 2).
 *
 * Implements:
 * 1. 3-Piece Floating Liquid Glass Navigation Bar (1:1 ColorOS 17 Gallery parity):
 *    - Detached Left Glass Circle (56x56dp): Back
 *    - Floating Center Frosted Glass Pill (56dp tall, 12dp side gaps): 3 items (Search, Home, Tabs),
 *      filled solid black active icon + bold label (no permanent blob at rest), clean outline inactive icons,
 *      transient frosted glass sliding feedback strictly during active touch/drag.
 *    - Detached Right Glass Circle (58x58dp): Menu (tap opens bottom-right anchored ColorOS 17 Glass Flyout Menu;
 *      hold + small swipe-up reveals matching 58x58dp Liquid Glass floating Extensions circle).
 *    - Real 120fps SurfaceFlinger hardware blur over Chromium's live SurfaceView via
 *      SurfaceControl.Builder.setEffectLayer() + setBackgroundBlurRadius() + setCornerRadius()
 *      (InstaGlass VideoBlur technique), with clean bright frosted glass tint & specular rim.
 * 2. Bottom-Right Anchored ColorOS 17 Frosted Liquid Glass Flyout Menu:
 *    - 20dp squircle frosted glass card anchored directly above the bottom-right Menu glass circle,
 *      with SurfaceControl hardware blur, spring/bounce scale/fade animation from bottom-right pivot,
 *      quick action row (Forward, Bookmark, Download, Reload) and 10 browser actions wired natively
 *      to ChromeTabbedActivity.R2 (onMenuOrKeyboardAction).
 * 3. 100% ColorOS 17 Settings UI Parity:
 *    - Seamless status bar matching #F0F1F3 (Light) / #000000 (Dark) with proper icon contrast.
 *    - Floating 40dp Liquid Glass circular back button (coui_back_arrow_normal vector, ambient shadow, rim).
 *    - Scroll-under progressive frosted top-bar blur (RenderNode + Blur + AGSL vertical smoothstep feather)
 *      so preference cards scroll smoothly underneath the back button and title with zero hard seam.
 *    - Unified 20dp #FFFFFF / #1C1C1E squircle grouped cards, 16dp-inset 1dp dividers, text-only rows,
 *      COUI '>' chevrons, 44x24dp #0080FF/#D8DADC switches with ROM haptic 302, and COUI overscroll.
 */
public final class CouiBrowserUiEnhancer {
    private static final String TAG = "CouiBrowserUi";
    private static final String NAV_TAG = "coui_liquid_glass_nav_bar";
    private static final String FLYOUT_TAG = "coui_glass_flyout_overlay";
    private static final String EXTENSION_QUICK_TAG = "coui_extension_quick_overlay";
    private static final String TAB_CTX_FLYOUT_TAG = "coui_tab_ctx_flyout_overlay";
    private static final String CLOSE_ALL_DIALOG_TAG = "coui_close_all_dialog_overlay";
    private static final String HUB_TOP_BLUR_TAG = "coui_hub_top_blur";
    private static final String SETTINGS_BACK_TAG = "coui_settings_back_btn";
    private static final String SETTINGS_TOP_BLUR_TAG = "coui_settings_top_blur";
    private static final String OVERSCROLL_TAG = "coui_overscroll_attached";
    private static final String SWITCH_TAG = "coui_switch_styled";
    public static final String REPO_URL = "https://github.com/ampereforest/android-obreeze-browser";

    // Chromium view resource IDs in TitaniumBrowser.apk
    private static final int ID_HOME_BUTTON = 0x7f010673;
    private static final int ID_TOOLBAR_BUTTONS = 0x7f010dcf;
    private static final int ID_EXTENSIONS_BUTTON = 0x7f0104fb;
    private static final int ID_EXTENSIONS_CONTAINER = 0x7f010531;
    private static final int ID_TAB_SWITCHER_BUTTON = 0x7f010d2e;
    private static final int ID_FAKE_TAB_SWITCHER_BUTTON = 0x7f01053a;
    private static final int ID_OPTIONAL_BUTTON = 0x7f010939;
    private static final int ID_OPTIONAL_CONTAINER = 0x7f01093a;
    private static final int ID_MENU_BUTTON = 0x7f0107b0;
    private static final int ID_MENU_BUTTON_CONTAINER = 0x7f0107b1;
    private static final int ID_MENU_BUTTON_WRAPPER = 0x7f0107b2;
    private static final int ID_URL_BAR = 0x7f010e46;
    private static final int ID_LOCATION_BAR = 0x7f01074e;
    private static final int ID_LOCATION_BAR_BG = 0x7f010750;
    private static final int ID_LOCATION_BAR_STATUS = 0x7f010755;
    private static final int ID_LOCATION_BAR_STATUS_ICON = 0x7f010756;
    private static final int ID_LOCATION_BAR_STATUS_ICON_VIEW = 0x7f010758;
    private static final int ID_LOCATION_BAR_ATTACHMENTS = 0x7f01074f;
    private static final int ID_DELETE_BUTTON = 0x7f0103df;
    private static final int ID_NAVIGATE_BUTTON = 0x7f010881;
    private static final int ID_MIC_BUTTON = 0x7f0107e6;
    private static final int ID_LENS_BUTTON = 0x7f010722;
    private static final int ID_FUSEBOX_PLUS_BUTTON = 0x7f0105de;
    private static final int ID_FUSEBOX_REQUEST_TYPE = 0x7f0105e2;
    private static final int ID_FUSEBOX_CHIP = 0x7f0105c9;
    private static final int ID_CONTROL_CONTAINER = 0x7f010376;
    private static final int ID_TOOLBAR = 0x7f010dca;
    private static final int ID_TOOLBAR_CONTAINER = 0x7f010dd1;
    private static final int ID_TOOLBAR_HAIRLINE = 0x7f010dd4;
    private static final int ID_TOOLBAR_BOTTOM_HAIRLINE = 0x7f010dce;
    private static final int ID_TAB_SWITCHER_HOLDER = 0x7f010d34;

    // Round 13: Tab Switcher (Hub + TabListRecyclerView + TabGridView) resource IDs
    private static final int ID_HUB_MAIN_CONTAINER = 0x7f010683;
    private static final int ID_HUB_PANE_HOST = 0x7f010685;
    private static final int ID_HUB_PANE_HOST_CONTAINER = 0x7f010686;
    private static final int ID_HUB_PANE_HOST_FRAME = 0x7f01097c;
    private static final int ID_HUB_PANE_SNACKBAR_CONT = 0x7f01097e;
    private static final int ID_HUB_TOOLBAR = 0x7f010687;
    private static final int ID_HUB_NEW_TAB_BUTTON_WRAP = 0x7f010dcc;
    private static final int ID_HUB_NEW_TAB_BUTTON = 0x7f010dcd;
    private static final int ID_HUB_NEW_TAB_TEXT_BTN = 0x7f010dcb;
    private static final int ID_HUB_PANE_SWITCHER = 0x7f01097f;
    private static final int ID_HUB_PANE_SWITCHER_CARD = 0x7f010980;
    private static final int ID_TAB_LIST_CONTAINER = 0x7f010cfc;
    private static final int ID_TAB_LIST_RECYCLER_VIEW = 0x7f010d0d;
    private static final int ID_TAB_CARD_VIEW = 0x7f010263;
    private static final int ID_TAB_CARD_SECONDARY = 0x7f010265;
    private static final int ID_TAB_CARD_BORDER = 0x7f0101a7;
    private static final int ID_TAB_CARD_CONSTRAINT = 0x7f01031b;
    private static final int ID_TAB_TITLE = 0x7f010d37;
    private static final int ID_TAB_THUMBNAIL = 0x7f010d36;
    private static final int ID_TAB_CLOSE_BTN = 0x7f010080;
    // Sprint 2 (v9.4): Archived / Inactive Tabs Card (res/G1.xml, ArchivedTabsCardView)
    private static final int ID_ARCHIVED_CARD_VIEW = 0x7f010251;
    private static final int ID_ARCHIVED_INNER = 0x7f010314;
    private static final int ID_ARCHIVED_START_IMAGE = 0x7f010c83;
    private static final int ID_ARCHIVED_TITLE = 0x7f010da6;
    private static final int ID_ARCHIVED_SUBTITLE = 0x7f010ca6;
    private static final int ID_ARCHIVED_END_IMAGE = 0x7f0104bc;
    private static final String HUB_SEARCH_SWIPE_TAG = "coui_hub_search_swipe";

    // Chromium 159 empty-state, omnibox suggestions, and Sonner snackbar resource IDs
    private static final int ID_EMPTY_STATE_CONTAINER = 0x7f0104a9;
    private static final int ID_EMPTY_STATE_CONTENT = 0x7f0104aa;
    private static final int ID_EMPTY_STATE_ICON = 0x7f0104ab;
    private static final int ID_EMPTY_STATE_IMAGE = 0x7f0104ac;
    private static final int ID_EMPTY_STATE_TEXT_TITLE = 0x7f0104b0;
    private static final int ID_EMPTY_STATE_TEXT_DESCRIPTION = 0x7f0104af;
    private static final int ID_OMNIBOX_SUGGESTIONS_CONTAINER = 0x7f0108fa;
    private static final int ID_OMNIBOX_SUGGESTIONS_DROPDOWN = 0x7f0108fc;
    private static final int ID_SNACKBAR = 0x7f010c40;
    private static final int ID_SNACKBAR_BUTTON = 0x7f010c42;
    private static final int ID_SNACKBAR_CONTAINER = 0x7f010c43;
    private static final int ID_SNACKBAR_MESSAGE = 0x7f010c44;

    private static final ColorStateList CSL_TAB_LIGHT_UNFOCUSED = ColorStateList.valueOf(0xFFFFFFFF);
    private static final ColorStateList CSL_TAB_LIGHT_FOCUSED = ColorStateList.valueOf(0xFF191919);
    private static final ColorStateList CSL_TAB_DARK_UNFOCUSED = ColorStateList.valueOf(0xFF1C1C1E);
    private static final ColorStateList CSL_TAB_DARK_FOCUSED = ColorStateList.valueOf(0xFFF0F1F3);
    private static final ColorStateList CSL_CLOSE_LIGHT_UNFOCUSED = ColorStateList.valueOf(0xFF555555);
    private static final ColorStateList CSL_CLOSE_LIGHT_FOCUSED = ColorStateList.valueOf(0xFFFFFFFF);
    private static final ColorStateList CSL_CLOSE_DARK_UNFOCUSED = ColorStateList.valueOf(0xB3FFFFFF);
    private static final ColorStateList CSL_CLOSE_DARK_FOCUSED = ColorStateList.valueOf(0xFF191919);

    // Round 12 & 16: New Tab Page (NTP) & Search Engine Settings resource IDs
    private static final int ID_NTP_CONTENT = 0x7f0108d3;
    private static final int ID_NTP_SCROLLVIEW = 0x7f0108e8;
    private static final int ID_FEED_STREAM_RV = 0x7f010549;
    private static final int ID_NTP_LOGO_CONTAINER = 0x7f01075f;
    private static final int ID_NTP_LOGO_VIEW = 0x7f010b61;
    private static final int ID_NTP_LOGO_STUB = 0x7f010761;
    private static final int ID_NTP_SEARCH_BOX_BG = 0x7f010b4a;
    private static final int ID_NTP_SEARCH_BOX_CONTAINER = 0x7f010b4b;
    private static final int ID_NTP_SEARCH_ENGINE_ICON = 0x7f010b4c;
    private static final int ID_NTP_SEARCH_PLUS_BTN = 0x7f010b4d;
    private static final int ID_NTP_SEARCH_AI_CHIP = 0x7f010b49;
    private static final int ID_NTP_SEARCH_SHADOW = 0x7f010b4e;
    private static final int ID_NTP_SEARCH_BOX_TEXT = 0x7f010b50;
    private static final int ID_NTP_VOICE_BTN = 0x7f010e95;
    private static final int ID_NTP_MV_TILES_CONTAINER = 0x7f010873;
    private static final int ID_NTP_MV_TILES_LAYOUT = 0x7f010874;
    private static final int ID_NTP_TILE_TEXT_CONTAINER = 0x7f010d95;
    private static final int ID_NTP_TILE_HIGHLIGHT = 0x7f010d96;
    private static final int ID_NTP_TILE_ICON = 0x7f010d97;
    private static final int ID_NTP_TILE_ICON_BG = 0x7f010d98;
    private static final int ID_NTP_TILE_TITLE = 0x7f010d99;
    private static final int ID_CUSTOMIZE_BUTTON = 0x7f0103bb;
    private static final int ID_SE_RADIO_BUTTON = 0x7f010a8a;
    private static final int ID_SE_NAME = 0x7f010878;
    private static final int ID_SE_URL = 0x7f010e45;
    private static final int ID_SE_CARD_CONTAINER = 0x7f010314;
    private static final int ID_SEARCH_CLEAR_BTN = 0x7f0102c5;
    private static final String SETTINGS_OBSERVER_TAG = "coui_settings_frag_observer";
    private static final String SETTINGS_LARGE_TITLE_TAG = "coui_settings_large_title";
    private static final String SETTINGS_SLIDE_STAGE_TAG = "coui_settings_slide_stage";
    private static final String TAB_HOLDER_GUARD_TAG = "coui_tab_holder_hierarchy_guard";
    private static final String NTP_SEARCH_HEADING_TAG = "coui_ntp_search_heading";
    private static final String RADIO_TAG = "coui_radio_styled";

    // Chromium native menu item IDs dispatched via ChromeTabbedActivity.R2(int, boolean, Bundle, Lpo9)
    private static final int MENU_NEW_TAB = 0x7f0108a9;
    private static final int MENU_NEW_INCOGNITO = 0x7f01089c;
    private static final int MENU_BOOKMARKS = 0x7f0100eb;
    private static final int MENU_HISTORY = 0x7f010904;
    private static final int MENU_DOWNLOADS = 0x7f010458;
    private static final int MENU_EXTENSIONS = 0x7f01077c; // manage_extensions_menu_id -> chrome://extensions/
    private static final int MENU_CUSTOMIZE = 0x7f99c001;  // OBreeze native COUI Customize overlay
    private static final int MENU_SHARE = 0x7f010bdc;
    private static final int MENU_FIND_IN_PAGE = 0x7f010560;
    private static final int MENU_DESKTOP_SITE = 0x7f010ac5;
    private static final int MENU_SETTINGS = 0x7f010a06;
    private static final int MENU_FORWARD = 0x7f0105a8;
    private static final int MENU_BOOKMARK_PAGE = 0x7f0101ee;
    private static final int MENU_DOWNLOAD_PAGE = 0x7f010451;
    private static final int MENU_RELOAD = 0x7f010ab5;

    // Round 20: Tab Switcher long-press context menu item IDs (from Ltnf.h())
    private static final int TAB_MENU_ADD_NEW_GROUP = 0x7f0100c4;
    private static final int TAB_MENU_ADD_GROUP = 0x7f0100c6;
    private static final int TAB_MENU_ADD_TO_GROUP = 0x7f0100c1;
    private static final int TAB_MENU_ADD_BOOKMARK = 0x7f0100be;
    private static final int TAB_MENU_EDIT_BOOKMARK = 0x7f01047a;
    private static final int TAB_MENU_SHARE = 0x7f010be2;
    private static final int TAB_MENU_SEND_TO_DEVICE = 0x7f010bbe;
    private static final int TAB_MENU_PIN_TAB = 0x7f0109df;
    private static final int TAB_MENU_UNPIN_TAB = 0x7f010e3e;
    private static final int TAB_MENU_MUTE_SITE = 0x7f010871;
    private static final int TAB_MENU_UNMUTE_SITE = 0x7f010e3b;
    private static final int TAB_MENU_SELECT_TAB = 0x7f010ba7;
    private static final int TAB_MENU_CLOSE_TAB = 0x7f0102db;

    // Settings view resource IDs in TitaniumBrowser.apk
    private static final int ID_EDGE_TO_EDGE_BASE = 0x7f010478;
    private static final int ID_SETTINGS_TOOLBAR = 0x7f010076;
    private static final int ID_SETTINGS_APP_BAR = 0x7f010110;
    private static final int ID_SETTINGS_ACTIVITY = 0x7f010bc6;
    private static final int ID_SETTINGS_CONTENT = 0x7f010bc7;
    private static final int ID_SEARCH_BOX = 0x7f010b48;
    private static final int ID_SEARCH_BOX_ICON = 0x7f010b59;
    private static final int ID_SEARCH_QUERY_CONTAINER = 0x7f010b63;
    private static final int ID_SEARCH_BACK_ICON = 0x7f010199;
    private static final int ID_SEARCH_EDIT_TEXT = 0x7f010b62;
    private static final int ID_ADDRESS_BAR_RADIO_GROUP = 0x7f0100ca;
    private static final int ID_ADDRESS_BAR_TOP = 0x7f0100cb;
    private static final int ID_ADDRESS_BAR_BOTTOM = 0x7f0100c9;
    private static final int ID_RADIO_BUTTON = 0x7f010a82;
    private static final int ID_RADIO_PRIMARY = 0x7f010a25;
    private static final int ID_RADIO_DESC = 0x7f0103e8;
    private static final int ID_HOMEPAGE_RADIO_TITLE = 0x7f010da6;
    private static final int ID_PREFERENCES_HEADER = 0x7f010a05;
    private static final int ID_PREFERENCES_DETAIL = 0x7f010a03;
    private static final int ID_PAGE_ZOOM_SECTION = 0x7f010978;
    private static final int ID_PAGE_ZOOM_PREVIEW_CARD = 0x7f010a0e;
    private static final int ID_PAGE_ZOOM_VALUE_TEXT = 0x7f01096c;
    private static final int ID_PAGE_ZOOM_DEC = 0x7f01096e;
    private static final int ID_PAGE_ZOOM_INC = 0x7f010970;
    private static final int ID_PAGE_ZOOM_PREVIEW_IMG = 0x7f010972;
    private static final int ID_PAGE_ZOOM_PREVIEW_LARGE = 0x7f010973;
    private static final int ID_PAGE_ZOOM_PREVIEW_MED = 0x7f010974;
    private static final int ID_PAGE_ZOOM_PREVIEW_SMALL = 0x7f010975;
    private static final int ID_PAGE_ZOOM_SLIDER = 0x7f010979;
    private static final int ID_TEXT_CONTRAST_SECTION = 0x7f010d71;
    private static final int ID_TEXT_CONTRAST_VALUE_TEXT = 0x7f010d6d;
    private static final int ID_TEXT_CONTRAST_DEC = 0x7f010d6e;
    private static final int ID_TEXT_CONTRAST_INC = 0x7f010d6f;
    private static final int ID_TEXT_CONTRAST_SLIDER = 0x7f010d72;

    // ColorOS 17 ROM Haptic Feedback constants
    private static final int COUI_HAPTIC_SWITCH = 302;
    private static final int COUI_HAPTIC_OVERSCROLL = 307;
    private static final int COUI_HAPTIC_SLIDER = 308;

    private static final Paint DIVIDER_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint CHEVRON_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint SWITCH_TRACK_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint SWITCH_THUMB_SHADOW_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint SWITCH_THUMB_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF SWITCH_RECT = new RectF();
    private static final Path CHEVRON_PATH = new Path();
    private static Field sSwitchThumbPosField;
    private static boolean sSwitchThumbPosResolved = false;
    private static java.lang.ref.WeakReference<CouiLiquidGlassNavBar> sActiveNavBar;
    private static boolean sSettingsSlideActive = false;
    private static boolean sSettingsSlideAnimating = false;
    private static int sCachedRootAppBarBottom = 0;
    private static int sCachedSubAppBarBottom = 0;
    private static final WeakHashMap<Activity, CouiSettingsPageSlideController> sSettingsSlideControllers = new WeakHashMap<>();
    private static final WeakHashMap<ViewGroup, CouiOverscrollController> sOverscrollControllers = new WeakHashMap<>();
    private static final WeakHashMap<View, Float> sLastSliderValues = new WeakHashMap<>();
    private static final Paint SLIDER_TRACK_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint SLIDER_ACTIVE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint SLIDER_SHADOW_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint SLIDER_THUMB_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF SLIDER_RECT = new RectF();
    private static Field sSliderValueFromField;
    private static Field sSliderValueToField;
    private static Field sSliderValuesField;
    private static Field sSliderTrackWidthField;
    private static Field sSliderSidePaddingField;
    private static Method sSliderCenterYMethod;
    private static boolean sSliderReflectInit = false;
    private static Field sFmHostField;
    private static Field sHostActivityField;
    private static Method sFmBackStackCountMethod;
    private static boolean sFmReflectInit = false;

    static {
        DIVIDER_PAINT.setStyle(Paint.Style.FILL);
        CHEVRON_PAINT.setStyle(Paint.Style.FILL);
        SWITCH_TRACK_PAINT.setStyle(Paint.Style.FILL);
        SWITCH_THUMB_SHADOW_PAINT.setStyle(Paint.Style.FILL);
        SWITCH_THUMB_PAINT.setStyle(Paint.Style.FILL);
        SLIDER_TRACK_PAINT.setStyle(Paint.Style.FILL);
        SLIDER_ACTIVE_PAINT.setStyle(Paint.Style.FILL);
        SLIDER_SHADOW_PAINT.setStyle(Paint.Style.FILL);
        SLIDER_THUMB_PAINT.setStyle(Paint.Style.FILL);
    }

    /**
     * Smali hook (LocationBarLayout.E(View, boolean)):
     * Suppresses Chromium 156's Fusebox '+' button (0x7f0105de), request-type chip (0x7f0105e2),
     * activation chip (0x7f0105c9), attachments strip (0x7f01074f), blue '>' navigate pill (0x7f010881),
     * mic & lens buttons so typing a long query stays ultra-clean: [Search Icon] + [Single-line URL] + [X].
     */
    public static boolean shouldAllowOmniboxButton(View v, boolean wantVisible) {
        if (!wantVisible || v == null) return false;
        int id = v.getId();
        if (id == ID_NAVIGATE_BUTTON
                || id == ID_FUSEBOX_PLUS_BUTTON
                || id == ID_FUSEBOX_REQUEST_TYPE
                || id == ID_FUSEBOX_CHIP
                || id == ID_LOCATION_BAR_ATTACHMENTS
                || id == ID_MIC_BUTTON
                || id == ID_LENS_BUTTON) {
            return false;
        }
        return true;
    }

    /**
     * Smali hook (SwitchCompat.onDraw(Canvas)):
     * Renders EVERY SwitchCompat & MaterialSwitch across Titanium Settings & sub-settings as an
     * authentic borderless ColorOS 17 44x24dp pill switch (#E2E4E8/#48484A off, #0080FF/#1A8CFF on,
     * crisp 20dp white circular thumb with 2dp inset, subtle shadow, and 1.26x mid-toggle liquid stretch).
     */
    public static boolean drawCouiSwitch(CompoundButton sw, Canvas canvas) {
        if (sw == null || canvas == null) return false;
        try {
            Context ctx = sw.getContext();
            boolean dark = isDarkMode(ctx);
            int w = sw.getWidth();
            int h = sw.getHeight();
            if (w <= 0 || h <= 0) return false;

            float pos = sw.isChecked() ? 1.0f : 0.0f;
            if (!sSwitchThumbPosResolved) {
                sSwitchThumbPosResolved = true;
                try {
                    Class<?> sc = Class.forName("androidx.appcompat.widget.SwitchCompat");
                    sSwitchThumbPosField = sc.getDeclaredField("Q");
                    sSwitchThumbPosField.setAccessible(true);
                } catch (Throwable ignored) {}
            }
            if (sSwitchThumbPosField != null) {
                try {
                    pos = Math.max(0f, Math.min(1f, sSwitchThumbPosField.getFloat(sw)));
                } catch (Throwable ignored) {}
            }
            return drawCouiSwitch(sw, canvas, pos);
        } catch (Throwable t) {
            return false;
        }
    }

    /** @param pos thumb position, 0 = off, 1 = on */
    static boolean drawCouiSwitch(CompoundButton sw, Canvas canvas, float pos) {
        try {
            Context ctx = sw.getContext();
            boolean dark = isDarkMode(ctx);
            int w = sw.getWidth();
            int h = sw.getHeight();
            if (sw.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
                pos = 1.0f - pos;
            }

            float trackW = dpF(ctx, 44f);
            float trackH = dpF(ctx, 24f);
            float inset = dpF(ctx, 2.2f);
            float thumbD = trackH - inset * 2f; // ~19.6dp crisp white circle matching ColorOS 17

            float cx = w - trackW * 0.5f;
            if (w < trackW + dpF(ctx, 2f)) cx = w * 0.5f;
            float cy = h * 0.5f;
            float left = cx - trackW * 0.5f;
            float top = cy - trackH * 0.5f;
            float right = cx + trackW * 0.5f;
            float bottom = cy + trackH * 0.5f;
            float trackR = trackH * 0.5f;

            float alphaScale = sw.isEnabled() ? 1.0f : 0.42f;
            int offCol = dark ? 0xFF48484A : 0xFFE2E4E8;
            int onCol = CouiThemeBridge.getControlAccentColor(ctx, dark);
            int trackCol = blendArgb(offCol, onCol, pos);
            if (alphaScale < 0.99f) {
                trackCol = (trackCol & 0x00FFFFFF) | (Math.round(Color.alpha(trackCol) * alphaScale) << 24);
            }

            SWITCH_RECT.set(left, top, right, bottom);
            SWITCH_TRACK_PAINT.setColor(trackCol);
            canvas.drawRoundRect(SWITCH_RECT, trackR, trackR, SWITCH_TRACK_PAINT);

            // ColorOS 17 liquid thumb stretch (1.26x horizontal stretch peaking at mid-toggle)
            float stretch = 1.0f + 0.26f * (float) Math.sin(Math.PI * pos);
            float thumbW = thumbD * stretch;
            float travel = (trackW - inset * 2f) - thumbW;
            float thumbLeft = left + inset + travel * pos;
            float thumbTop = top + inset;
            float thumbR = thumbD * 0.5f;

            // Subtle ambient thumb shadow
            SWITCH_RECT.set(thumbLeft, thumbTop + dpF(ctx, 0.8f), thumbLeft + thumbW, thumbTop + thumbD + dpF(ctx, 0.8f));
            SWITCH_THUMB_SHADOW_PAINT.setColor(Color.argb(Math.round((dark ? 64 : 34) * alphaScale), 0, 0, 0));
            canvas.drawRoundRect(SWITCH_RECT, thumbR, thumbR, SWITCH_THUMB_SHADOW_PAINT);

            // Crisp white circular/pill thumb
            SWITCH_RECT.set(thumbLeft, thumbTop, thumbLeft + thumbW, thumbTop + thumbD);
            SWITCH_THUMB_PAINT.setColor(Color.argb(Math.round(255 * alphaScale), 255, 255, 255));
            canvas.drawRoundRect(SWITCH_RECT, thumbR, thumbR, SWITCH_THUMB_PAINT);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Typeface sCouiSansRegular;
    private static Typeface sCouiSansMedium;

    static Typeface getCouiSansTypeface(boolean medium) {
        if (medium) {
            if (sCouiSansMedium == null) {
                try {
                    sCouiSansMedium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
                } catch (Throwable t) {
                    sCouiSansMedium = Typeface.DEFAULT_BOLD;
                }
            }
            return sCouiSansMedium;
        }
        if (sCouiSansRegular == null) {
            try {
                sCouiSansRegular = Typeface.create("sans-serif", Typeface.NORMAL);
            } catch (Throwable t) {
                sCouiSansRegular = Typeface.DEFAULT;
            }
        }
        return sCouiSansRegular;
    }

    private static int blendArgb(int c0, int c1, float t) {
        int a = Math.round(Color.alpha(c0) + (Color.alpha(c1) - Color.alpha(c0)) * t);
        int r = Math.round(Color.red(c0) + (Color.red(c1) - Color.red(c0)) * t);
        int g = Math.round(Color.green(c0) + (Color.green(c1) - Color.green(c0)) * t);
        int b = Math.round(Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * t);
        return Color.argb(a, r, g, b);
    }

    private CouiBrowserUiEnhancer() {}

    public static void performCouiHaptic(View view) {
        performCouiHapticCode(view, COUI_HAPTIC_SWITCH);
    }

    public static void performCouiHapticCode(View view, int code) {
        if (view == null || !view.isAttachedToWindow()) return;
        try {
            if (!view.performHapticFeedback(code)) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
        } catch (Throwable ignored) {}
    }

    public static boolean isDarkMode(Context ctx) {
        int uiMode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    static int dp(Context ctx, float v) {
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        return Math.round(v * dm.density);
    }

    static float dpF(Context ctx, float v) {
        return v * ctx.getResources().getDisplayMetrics().density;
    }

    /**
     * Applies native ColorOS 17 hardware backdrop blur & G2 material params to a floating glass View,
     * extracted 1:1 from OppoGallery2.apk (COUIMaterialBlurEffect + COUIMaterialEffect + OplusMaterialUtil).
     * Returns true if OplusViewBackgroundRenderEffect succeeded on this ROM.
     */
    static boolean applyOplusLiquidGlass(View view, boolean isDark, boolean isCircle, float radiusPx) {
        if (view == null || Build.VERSION.SDK_INT < 31) return false;
        boolean renderOk = false;
        Context ctx = view.getContext();
        try {
            Class<?> oplusViewCls = Class.forName("com.oplus.view.OplusView");
            Method setShadowClip = oplusViewCls.getMethod("setShadowClippingEnabled", View.class, boolean.class);
            setShadowClip.invoke(null, view, true);
        } catch (Throwable ignored) {}

        try {
            float blurPx = dpF(ctx, 25f); // TYPE_FRAMEWORK_BOTTOM_BAR = 25dp blur
            RenderEffect blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.MIRROR);
            int c1 = isDark ? 0x80666666 : 0xB3666666;
            BlendMode b1 = isDark ? BlendMode.OVERLAY : BlendMode.COLOR_DODGE;
            int c2 = isDark ? 0xB3262626 : 0x8CF5F5F5;
            BlendMode b2 = BlendMode.LUMINOSITY;
            RenderEffect r1 = RenderEffect.createColorFilterEffect(new BlendModeColorFilter(c1, b1), blur);
            RenderEffect r2 = RenderEffect.createColorFilterEffect(new BlendModeColorFilter(c2, b2), r1);
            RenderEffect finalEff = CouiLiquidGlassShader.chainRefractionEffect(
                    ctx, r2, view.getWidth(), view.getHeight(), radiusPx > 0f ? radiusPx : dpF(ctx, 28f), isDark);

            Class<?> bgEffectCls = Class.forName("com.oplus.view.OplusViewBackgroundRenderEffect");
            Method setBgEffect = bgEffectCls.getMethod("setBackgroundRenderEffect", RenderEffect.class, View.class);
            setBgEffect.invoke(null, finalEff, view);
            renderOk = true;
        } catch (Throwable t) {
            Log.w(TAG, "OplusViewBackgroundRenderEffect unavailable", t);
        }

        if (radiusPx > 0f) {
            try {
                Class<?> utilCls = Class.forName("com.oplus.view.material.OplusMaterialUtil");
                Class<?> cornerCls = Class.forName("com.oplus.view.material.OplusMaterialCornerParams");
                Constructor<?> cornerCtor = cornerCls.getConstructor(float.class, float.class);
                Object cornerParams = cornerCtor.newInstance(radiusPx, isCircle ? 2.0f : 1.0f);
                Method setCorner = utilCls.getMethod("setCornerParams", View.class, cornerCls);
                setCorner.invoke(null, view, cornerParams);

                Class<?> edgeCls = Class.forName("com.oplus.view.material.OplusMaterialEdgeParams");
                Constructor<?> edgeCtor = edgeCls.getConstructor(int.class, float.class, float.class, float.class);
                Object edgeParams = edgeCtor.newInstance(1, dpF(ctx, 2.2f), isDark ? 0.72f : 0.28f, 0.0f);
                Method setEdge = utilCls.getMethod("setEdgeParams", View.class, edgeCls);
                setEdge.invoke(null, view, edgeParams);

                Class<?> shadowCls = Class.forName("com.oplus.view.material.OplusMaterialShadowParams");
                Constructor<?> shadowCtor = shadowCls.getConstructor(int.class, float.class, float.class, float.class);
                Object shadowParams = shadowCtor.newInstance(1, isDark ? 0.03f : 0.10f, 1.0f, 1.0f);
                Method setShadow = utilCls.getMethod("setShadowParams", View.class, shadowCls);
                setShadow.invoke(null, view, shadowParams);
            } catch (Throwable ignored) {}
        }

        if (renderOk) {
            view.setBackground(new ColorDrawable(Color.TRANSPARENT));
        }
        return renderOk;
    }

    /** Draws stock ColorOS 17 coui_back_arrow_normal (24x24 viewport: M10.1,4.4L2.5,12M2.5,12L10.1,19.6M2.5,12L21.5,12.001). */
    static void drawCouiBackArrow(Canvas canvas, float cx, float cy, float sizePx, Paint paint) {
        if (MiuixStyle.isEnabled()) {
            Paint fill = new Paint(paint);
            fill.setStyle(Paint.Style.FILL);
            FluentIcons.drawCentered(canvas, FluentIcons.BACK, cx, cy, sizePx, fill);
            return;
        }
        float scale = sizePx / 24.0f;
        float ox = cx - 12.0f * scale;
        float oy = cy - 12.0f * scale;
        Path p = new Path();
        p.moveTo(ox + 10.1f * scale, oy + 4.4f * scale);
        p.lineTo(ox + 2.5f * scale, oy + 12.0f * scale);
        p.lineTo(ox + 10.1f * scale, oy + 19.6f * scale);
        p.moveTo(ox + 3.0f * scale, oy + 12.0f * scale);
        p.lineTo(ox + 21.5f * scale, oy + 12.0f * scale);
        canvas.drawPath(p, paint);
    }

    // =========================================================================
    // Round 11: Edge-to-edge status bar frosted blur for the tabbed browser
    // =========================================================================

    /** Last status bar top inset (px) dropped from EdgeToEdgeBaseLayout for ChromeTabbedActivity. */
    private static volatile int sTopInsetPx = 0;
    private static volatile Class<?> sTabbedActivityClass;
    private static final String TABBED_ACTIVITY_CLASS = "org.chromium.chrome.browser.ChromeTabbedActivity";

    static boolean isTabbedBrowser(Context ctx) {
        Activity a = unwrapActivity(ctx);
        if (a == null) return false;
        Class<?> ac = a.getClass();
        if (ac == sTabbedActivityClass) return true;
        for (Class<?> c = ac; c != null && c != Activity.class; c = c.getSuperclass()) {
            if (TABBED_ACTIVITY_CLASS.equals(c.getName())) {
                sTabbedActivityClass = ac;
                return true;
            }
        }
        return false;
    }

    private static int systemStatusBarHeight(Context ctx) {
        try {
            int id = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
            return id != 0 ? ctx.getResources().getDimensionPixelSize(id) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * Smali hook (Lo05.c, Chromium's edge-to-edge insets listener) replacing
     * EdgeToEdgeBaseLayout.setPadding(l, t, r, b). For ChromeTabbedActivity the top (status bar) inset is
     * dropped so the compositor SurfaceView + control_container start at y = 0 and web content can scroll
     * (and be hardware-blurred) behind the transparent status bar. The inset is re-applied as top padding
     * on toolbar_container, and added to the top controls height by {@link #extraTopControlsHeight}.
     */
    public static void onEdgeToEdgePadding(View base, int l, int t, int r, int b) {
        int top = t;
        int bottom = b;
        try {
            // The page, not a bar-coloured strip, belongs behind the gesture handle: drop the navigation bar
            // inset. A larger inset is the keyboard's and stays. The floating nav bar pads itself.
            if (b > 0 && base != null && isTabbedBrowser(base.getContext()) && b <= navigationBarInset(base)) {
                bottom = 0;
            }
            if (t > 0 && base != null && isTabbedBrowser(base.getContext())) {
                if (sTopInsetPx != t) {
                    int sys = systemStatusBarHeight(base.getContext());
                    Log.i(TAG, "edge-to-edge top inset " + sTopInsetPx + " -> " + t + " (system dimen " + sys + ")");
                    sTopInsetPx = t;
                }
                top = 0;
                View tc = base.findViewById(ID_TOOLBAR_CONTAINER);
                if (tc != null && tc.getPaddingTop() != t) {
                    tc.setPadding(tc.getPaddingLeft(), t, tc.getPaddingRight(), tc.getPaddingBottom());
                }
            }
        } catch (Throwable ignored) {}
        if (base != null) base.setPadding(l, top, r, bottom);
    }

    private static int navigationBarInset(View view) {
        WindowInsets insets = view.getRootWindowInsets();
        if (insets == null) return 0;
        return Build.VERSION.SDK_INT >= 30
                ? insets.getInsets(WindowInsets.Type.navigationBars()).bottom
                : insets.getStableInsetBottom();
    }

    /** Smali hook added to ToolbarControlContainer.k() (top controls height). */
    public static int extraTopControlsHeight(View controlContainer) {
        try {
            if (controlContainer == null || !isTabbedBrowser(controlContainer.getContext())) return 0;
            int t = sTopInsetPx;
            if (t <= 0) t = systemStatusBarHeight(controlContainer.getContext());
            return Math.max(0, t);
        } catch (Throwable t) {
            return 0;
        }
    }

    /** EdgeToEdgeBaseLayout's paints: status bar, navigation bar, its divider, display cutout. */
    private static final String[] EDGE_PAINT_FIELDS = {"C", "D", "E", "F"};
    private static Field[] sEdgePaintFields;

    /** Makes every system bar paint of EdgeToEdgeBaseLayout transparent for the tabbed browser. */
    private static void clearEdgeToEdgePaints(Activity activity) {
        try {
            View e2e = activity.findViewById(ID_EDGE_TO_EDGE_BASE);
            if (e2e == null) return;
            if (sEdgePaintFields == null) {
                Field[] fields = new Field[EDGE_PAINT_FIELDS.length];
                for (int i = 0; i < fields.length; i++) {
                    fields[i] = e2e.getClass().getDeclaredField(EDGE_PAINT_FIELDS[i]);
                    fields[i].setAccessible(true);
                }
                sEdgePaintFields = fields;
            }
            boolean changed = false;
            for (Field field : sEdgePaintFields) {
                Object paint = field.get(e2e);
                if (paint instanceof Paint && ((Paint) paint).getColor() != Color.TRANSPARENT) {
                    ((Paint) paint).setColor(Color.TRANSPARENT);
                    changed = true;
                }
            }
            if (changed) e2e.invalidate();
        } catch (Throwable ignored) {}
    }

    /** Smali hook (iwi.a and iwi.b): the tabbed browser never fills the navigation bar or its divider. */
    public static int overrideNavigationBarColor(Window window, int color) {
        try {
            if (window != null && isTabbedBrowser(window.getContext())) return Color.TRANSPARENT;
        } catch (Throwable ignored) {}
        return color;
    }

    /** Smali hook (n25.l): no contrast scrim behind the gesture handle of the tabbed browser. */
    public static boolean overrideNavigationBarContrast(Window window, boolean enforced) {
        try {
            if (window != null && isTabbedBrowser(window.getContext())) return false;
        } catch (Throwable ignored) {}
        return enforced;
    }

    // =========================================================================
    // Round 12: Smali hooks for BrandedColorScheme, StatusBar contrast, and
    //           Echo-Music directional auto-hide of top & bottom Liquid Glass bars
    // =========================================================================

    /**
     * Smali hook (Lula.b / ThemeUtils.getBrandedColorScheme):
     * Neutralizes website <meta name="theme-color"> dark/light overrides so URL emphasis spans
     * and omnibox icons ALWAYS match our Light/Dark Liquid Glass pill (0 = LIGHT_BRANDED_THEME
     * with dark text on light glass; 1 = DARK_BRANDED_THEME with light text on dark glass).
     * Fixes white-on-white URL text on keybox.tryigit.dev & github.com in Light & Dark modes.
     */
    public static int getBrandedColorScheme(Context ctx) {
        try {
            if (ctx != null && isDarkMode(ctx)) {
                return 1; // DARK_BRANDED_THEME -> crisp white domain + subtle light path
            }
        } catch (Throwable ignored) {}
        return 0; // LIGHT_BRANDED_THEME -> crisp dark domain + subtle grey path
    }

    /**
     * Smali hook (Lz2f.h / StatusBarColorController.setStatusBarColor):
     * Prevents dark website theme-color from flipping status bar icons white on our light glass
     * header (and vice versa in Dark Mode) by pinning the luminance-evaluated status bar color
     * to our Light (#FFECEDF0) / Dark (#FF101012) header tint for ChromeTabbedActivity.
     */
    public static int overrideStatusBarColor(Activity activity, int color) {
        try {
            if (activity != null && isTabbedBrowser(activity)) {
                clearEdgeToEdgePaints(activity);
                return isDarkMode(activity) ? 0xFF101012 : 0xFFECEDF0;
            }
        } catch (Throwable ignored) {}
        return color;
    }

    /**
     * Smali hook (Lw05.m / EdgeToEdgeSystemBarColorHelper):
     * Keeps EdgeToEdgeBaseLayout's status bar fill paint (field C) 100% transparent on the tabbed
     * browser so edge-to-edge SurfaceControl blur behind the status bar is never occluded, while
     * Lw05.m still uses Ld71.r (from overrideStatusBarColor) to set APPEARANCE_LIGHT_STATUS_BARS.
     */
    public static int overrideEdgeToEdgeStatusBarFill(Window window, int color) {
        try {
            if (window != null && isTabbedBrowser(window.getContext())) {
                return Color.TRANSPARENT;
            }
        } catch (Throwable ignored) {}
        return color;
    }

    /**
     * Smali hook (Law1.x / BrowserControlsManager.notifyControlOffsetChanged):
     * Receives Chromium's BrowserControlsManager instance and live compositor scroll offset
     * (0 at top down to -topControlsHeight) and drives synchronized Echo-Music auto-hide
     * with pixel-locked zero-gap clamping for BOTH top header and bottom 3-piece nav bar.
     */
    public static void onBrowserControlsOffset(View controlContainer, int topControlOffsetPx) {
        onBrowserControlsOffset(null, controlContainer, topControlOffsetPx);
    }

    public static void onBrowserControlsOffset(Object browserControlsManager, View controlContainer, int topControlOffsetPx) {
        if (controlContainer == null) return;
        try {
            CouiLiquidGlassNavBar nav = resolveActiveNavBar(controlContainer);
            if (nav != null) {
                nav.onChromiumControlsOffset(browserControlsManager, controlContainer, topControlOffsetPx);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Smali hook (Ltkf.a / TabBrowserControlsConstraintsHelper.getConstraints):
     * Keeps Chromium's BrowserControlsState synchronized to HIDDEN (2) whenever our Echo-Music
     * auto-hide has hidden the top address bar on a scrollable web tab, eliminating the ~317px
     * top blank white band caused by Blink's post-load SHOWN lock or <50% scroll snap-back.
     */
    public static int adjustBrowserControlsConstraints(Object tab, int origConstraints) {
        if (origConstraints == 2) return 2; // Never interfere with fullscreen HIDDEN
        try {
            CouiLiquidGlassNavBar nav = resolveActiveNavBar(null);
            if (nav != null) {
                return nav.adjustBrowserControlsConstraintsForTab(tab, origConstraints);
            }
        } catch (Throwable ignored) {}
        return origConstraints;
    }

    private static CouiLiquidGlassNavBar resolveActiveNavBar(View hintView) {
        if (hintView != null) {
            Activity act = unwrapActivity(hintView.getContext());
            if (act != null) {
                ViewGroup content = act.findViewById(android.R.id.content);
                if (content != null) {
                    View nav = content.findViewWithTag(NAV_TAG);
                    if (nav instanceof CouiLiquidGlassNavBar) return (CouiLiquidGlassNavBar) nav;
                }
            }
            View root = hintView.getRootView();
            if (root != null) {
                View nav = root.findViewWithTag(NAV_TAG);
                if (nav instanceof CouiLiquidGlassNavBar) return (CouiLiquidGlassNavBar) nav;
            }
        }
        java.lang.ref.WeakReference<CouiLiquidGlassNavBar> ref = sActiveNavBar;
        CouiLiquidGlassNavBar nav = (ref != null) ? ref.get() : null;
        return (nav != null && nav.isAttachedToWindow()) ? nav : null;
    }

    /**
     * Smali hook (GestureListenerManagerImpl.f(FFF) — native Viz/Blink scroll offset in physical px).
     * Immune to Android 15+ InputOnViz (InputVizard) touch transfer; fires on EVERY webpage scroll frame!
     */
    public static void onWebScrollChanged(View containerView, int newScrollYPx, int oldScrollYPx) {
        if (newScrollYPx == oldScrollYPx) return;
        try {
            if (containerView != null && !containerView.isAttachedToWindow()) return;
            CouiLiquidGlassNavBar nav = resolveActiveNavBar(containerView);
            if (nav != null) {
                nav.onWebPageScrollChanged(newScrollYPx, oldScrollYPx);
            }
        } catch (Throwable t) {
            Log.w(TAG, "onWebScrollChanged err", t);
        }
    }

    /** Smali hook (GestureListenerManagerImpl.onScrollBegin(Z)) — native scroll start & direction. */
    public static void onWebScrollBegin(View containerView, boolean isDirectionUp) {
        try {
            if (containerView != null && !containerView.isAttachedToWindow()) return;
            CouiLiquidGlassNavBar nav = resolveActiveNavBar(containerView);
            if (nav != null) {
                nav.onWebPageScrollBegin(isDirectionUp);
            }
        } catch (Throwable ignored) {}
    }

    /** Smali hook (GestureListenerManagerImpl.updateOnTouchDown()) — native touch down even under InputVizard. */
    public static void onWebTouchDown(View containerView) {
        try {
            if (containerView != null && !containerView.isAttachedToWindow()) return;
            CouiLiquidGlassNavBar nav = resolveActiveNavBar(containerView);
            if (nav != null) {
                nav.onWebPageTouchState(true);
            }
        } catch (Throwable ignored) {}
    }

    /** Smali hook (GestureListenerManagerImpl.updateOnTouchUp()) — native touch up even under InputVizard. */
    public static void onWebTouchUp(View containerView) {
        try {
            if (containerView != null && !containerView.isAttachedToWindow()) return;
            CouiLiquidGlassNavBar nav = resolveActiveNavBar(containerView);
            if (nav != null) {
                nav.onWebPageTouchState(false);
            }
        } catch (Throwable ignored) {}
    }

    // =========================================================================
    // Sprint 4 (Fixes B & C): Pixel-locked NTP Hub thumbnail & ShrinkExpand hooks
    // =========================================================================

    private static Field sRigFieldB;
    private static Field sMjgFieldD;
    private static Field sWhaFieldS;
    private static Method sTabModelGetTabById;
    private static Method sTabIsNativePage;
    private static Method sTabGetUrl;
    private static Field sGurlFieldA;
    private static boolean sHubTabReflectInit = false;

    // v9.6 Section 3: TabContentManager thumbnail sync for live blur/wallpaper/theme updates
    private static WeakReference<Object> sTabContentManagerRef;
    private static final WeakHashMap<Object, Integer> sCapturedNtpSigMap = new WeakHashMap<>();
    private static volatile boolean sNtpDarkForThumb = false;
    private static volatile boolean sNtpThumbNeedsRefresh = false;

    /**
     * Smali hook (TabContentManager.<init>):
     * Stashes a WeakReference to Chromium's TabContentManager so OBreeze Customize can evict and
     * immediately re-capture the active NTP thumbnail on Confirm (zero stale blur in Tab Switcher).
     */
    public static void onTabContentManagerCreated(Object tcm) {
        if (tcm != null) {
            sTabContentManagerRef = new WeakReference<>(tcm);
        }
    }

    /**
     * Smali hook (TabContentManager.b / cacheTabThumbnailWithCallback):
     * Overrides NewTabPage.shouldCaptureThumbnail() (Lxy7;->d()Z) when OBreeze wallpaper/blur/theme
     * version changed since the last capture for this NativePage instance.
     */
    public static boolean shouldForceNativeThumbnailCapture(Object nativePage, boolean origShouldCapture) {
        try {
            int sig = (ObreezeCustomizeEngine.getWallpaperVersion() << 1) | (sNtpDarkForThumb ? 1 : 0);
            synchronized (sCapturedNtpSigMap) {
                Integer prev = (nativePage != null) ? sCapturedNtpSigMap.get(nativePage) : null;
                if (origShouldCapture || sNtpThumbNeedsRefresh || prev == null || prev.intValue() != sig) {
                    if (nativePage != null) {
                        sCapturedNtpSigMap.put(nativePage, sig);
                    }
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return origShouldCapture;
    }

    private static boolean isTabObjNtp(Object tab) {
        if (tab == null) return false;
        try {
            if (sTabIsNativePage == null) {
                sTabIsNativePage = tab.getClass().getMethod("isNativePage");
            }
            if (!Boolean.TRUE.equals(sTabIsNativePage.invoke(tab))) {
                return false;
            }
            if (sTabGetUrl == null) {
                sTabGetUrl = tab.getClass().getMethod("getUrl");
            }
            Object gurl = sTabGetUrl.invoke(tab);
            if (gurl == null) return true;
            if (sGurlFieldA == null) {
                sGurlFieldA = gurl.getClass().getDeclaredField("a");
                sGurlFieldA.setAccessible(true);
            }
            Object specObj = sGurlFieldA.get(gurl);
            String spec = (specObj instanceof String) ? (String) specObj : "";
            return spec.isEmpty() || spec.contains("newtab");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Evicts stale ETC1/JPEG thumbnails for all open NTP tabs and immediately re-captures the
     * currently active visible NTP tab with the freshly applied wallpaper/blur level.
     */
    static void invalidateAndRecaptureNtpThumbnails(Activity activity) {
        if (activity == null) return;
        sNtpDarkForThumb = isDarkMode(activity);
        synchronized (sCapturedNtpSigMap) {
            sCapturedNtpSigMap.clear();
        }
        sNtpThumbNeedsRefresh = true;
        Object tcm = (sTabContentManagerRef != null) ? sTabContentManagerRef.get() : null;
        if (tcm == null) return;
        try {
            Class<?> tcmCls = tcm.getClass();
            Field fi = tcmCls.getDeclaredField("i");
            fi.setAccessible(true);
            Object plg = fi.get(tcm);
            if (plg == null) return;

            int winIdx = 0;
            try {
                Method mg = plg.getClass().getDeclaredMethod("g", Activity.class);
                mg.setAccessible(true);
                Object idxObj = mg.invoke(plg, activity);
                if (idxObj instanceof Integer && ((Integer) idxObj).intValue() >= 0) {
                    winIdx = ((Integer) idxObj).intValue();
                }
            } catch (Throwable ignored) {}

            Method mj = plg.getClass().getDeclaredMethod("j", int.class);
            mj.setAccessible(true);
            Object selector = mj.invoke(plg, winIdx);
            if (selector == null) return;

            Class<?> tabIface = Class.forName("org.chromium.chrome.browser.tab.Tab");
            Method mEvict = tcmCls.getMethod("g", int.class, boolean.class);
            Method mCapture = tcmCls.getMethod("a", tabIface);
            Method mNotify = tcmCls.getMethod("notifyListenersOfThumbnailChange", int.class);
            Method mGetId = tabIface.getMethod("getId");

            // 1. Evict stale ETC1/JPEG thumbnails for every open NTP tab across normal + incognito models
            int evicted = 0;
            try {
                Method mk = selector.getClass().getMethod("l", boolean.class);
                for (int m = 0; m < 2; m++) {
                    Object model = mk.invoke(selector, m == 1);
                    if (model == null) continue;
                    Method mCount = model.getClass().getMethod("getCount");
                    Method mTabAt = model.getClass().getMethod("getTabAt", int.class);
                    int cnt = ((Integer) mCount.invoke(model)).intValue();
                    for (int i = 0; i < cnt; i++) {
                        Object t = mTabAt.invoke(model, i);
                        if (isTabObjNtp(t)) {
                            int tid = ((Integer) mGetId.invoke(t)).intValue();
                            mEvict.invoke(tcm, tid, Boolean.TRUE);
                            mNotify.invoke(tcm, tid);
                            evicted++;
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "NTP batch evict fallback", t);
            }

            // 2. Immediately capture fresh bitmap for the currently active visible NTP tab
            Method mi = selector.getClass().getMethod("j");
            Object activeTab = mi.invoke(selector);
            boolean recaptured = false;
            if (activeTab != null && isTabObjNtp(activeTab)) {
                int tid = ((Integer) mGetId.invoke(activeTab)).intValue();
                mEvict.invoke(tcm, tid, Boolean.TRUE);
                mCapture.invoke(tcm, activeTab);
                mNotify.invoke(tcm, tid);
                sNtpThumbNeedsRefresh = false;
                recaptured = true;
            }
            Log.i(TAG, "Synced NTP thumbnails ver=" + ObreezeCustomizeEngine.getWallpaperVersion()
                    + " blur=" + ObreezeCustomizeEngine.getSavedBlurLevel(activity)
                    + " evicted=" + evicted + " recaptured=" + recaptured);
        } catch (Throwable t) {
            Log.w(TAG, "invalidateAndRecaptureNtpThumbnails err", t);
        }
    }

    private static boolean isTabIdWallpaperedNtp(Context ctx, Object paneCoord, int tabId, boolean isShrink) {
        if (ctx == null || !ObreezeCustomizeEngine.isWallpaperActive(ctx)) return false;
        if (paneCoord != null && tabId >= 0) {
            try {
                if (!sHubTabReflectInit) {
                    sHubTabReflectInit = true;
                    sRigFieldB = paneCoord.getClass().getDeclaredField("B");
                    sRigFieldB.setAccessible(true);
                }
                Object mjg = (sRigFieldB != null) ? sRigFieldB.get(paneCoord) : null;
                if (mjg != null) {
                    if (sMjgFieldD == null) {
                        sMjgFieldD = mjg.getClass().getDeclaredField("D");
                        sMjgFieldD.setAccessible(true);
                    }
                    Object wha = sMjgFieldD.get(mjg);
                    if (wha != null) {
                        if (sWhaFieldS == null) {
                            sWhaFieldS = wha.getClass().getDeclaredField("s");
                            sWhaFieldS.setAccessible(true);
                        }
                        Object tabModel = sWhaFieldS.get(wha);
                        if (tabModel != null) {
                            if (sTabModelGetTabById == null) {
                                sTabModelGetTabById = tabModel.getClass().getMethod("getTabById", int.class);
                            }
                            Object tab = sTabModelGetTabById.invoke(tabModel, tabId);
                            if (tab != null) {
                                if (sTabIsNativePage == null) {
                                    sTabIsNativePage = tab.getClass().getMethod("isNativePage");
                                }
                                Object nat = sTabIsNativePage.invoke(tab);
                                if (Boolean.TRUE.equals(nat)) {
                                    if (sTabGetUrl == null) {
                                        sTabGetUrl = tab.getClass().getMethod("getUrl");
                                    }
                                    Object gurl = sTabGetUrl.invoke(tab);
                                    if (gurl != null) {
                                        if (sGurlFieldA == null) {
                                            sGurlFieldA = gurl.getClass().getDeclaredField("a");
                                            sGurlFieldA.setAccessible(true);
                                        }
                                        Object specObj = sGurlFieldA.get(gurl);
                                        String spec = (specObj instanceof String) ? (String) specObj : "";
                                        if (spec.isEmpty() || spec.contains("newtab")) {
                                            return true;
                                        }
                                    } else {
                                        return true;
                                    }
                                }
                                return false;
                            }
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "isTabIdWallpaperedNtp reflect fallback", t);
            }
        }
        if (isShrink) {
            CouiLiquidGlassNavBar nav = resolveActiveNavBar(null);
            return nav != null && nav.isInNtp();
        }
        return false;
    }

    /**
     * Smali hook (TabContentManager.smali):
     * When capturing a wallpapered NTP's thumbnail, zero out Chromium's topControlsHeight crop so
     * the captured bitmap covers exact [0, 0, width, height] matching our full-bleed y=0 NTP layout.
     */
    public static float adjustNativeThumbnailTopCrop(Object nativePage, View view, float origTopCrop) {
        try {
            if (view != null && ObreezeCustomizeEngine.isWallpaperActive(view.getContext())) {
                if (view.findViewWithTag(ObreezeCustomizeEngine.NTP_WALLPAPER_TAG) != null
                        || view.findViewById(ID_NTP_CONTENT) != null) {
                    return 0f;
                }
            }
        } catch (Throwable ignored) {}
        return origTopCrop;
    }

    /**
     * Smali hook (rhg.smali / TabSwitcherPaneBase ShrinkExpandAnimationData):
     * 1. Fix B: For wallpapered NTP tabs, aligns fullscreenRect.top = 0 so ShrinkExpandImageView (Ljfe)
     *    covers exact [0, 0, w, h] with ZERO #F0F1F3 top strip, ZERO vertical shift, ZERO crop/zoom!
     * 2. Fix C: Fires frame-0 nav pill spring slide & '+' <-> '<-' morph on Hub enter/exit start!
     */
    public static void adjustHubFullscreenRect(
            Context ctx, Object paneCoord, int tabId, boolean isShrink, Rect fullscreenRect) {
        try {
            boolean isWpNtp = isTabIdWallpaperedNtp(ctx, paneCoord, tabId, isShrink);
            if (isWpNtp && fullscreenRect != null && fullscreenRect.top > 0) {
                fullscreenRect.top = 0;
            }
            CouiLiquidGlassNavBar nav = resolveActiveNavBar(null);
            if (nav != null) {
                nav.onHubTransitionStarting(isShrink, isWpNtp);
            }
        } catch (Throwable t) {
            Log.w(TAG, "adjustHubFullscreenRect err", t);
        }
    }

    /**
     * Round 12 + Round 13: Ensures Tab Switcher container (ID_TAB_SWITCHER_HOLDER) clears the status bar
     * by 1.30x AND restyles the entire Tab Switcher (Hub toolbar, '+' button, '[count | grid]' switcher,
     * 'Search your tabs' bar, and focused vs. unfocused tab cards) to 100% ColorOS 17 COUI neutral tokens
     * with ZERO Material You blue tint.
     */
    private static void applyTabSwitcherTopInset(Activity activity, View root, boolean isDark) {
        if (activity == null || root == null) return;
        View tabHolder = root.findViewById(ID_TAB_SWITCHER_HOLDER);
        if (tabHolder == null) return;
        // Sprint 3: ALWAYS keep tabHolder paddingTop=0 and transparent background so:
        //  (1) HubContainerView & ShrinkExpandImageView never start shifted down on frame 0,
        //  (2) tabHolder never flashes solid #F0F1F3 before ShrinkExpand starts or lingers at y=0..317 on exit.
        if (tabHolder.getPaddingTop() != 0) {
            tabHolder.setPadding(tabHolder.getPaddingLeft(), 0,
                    tabHolder.getPaddingRight(), tabHolder.getPaddingBottom());
        }
        if (tabHolder.getBackground() != null) {
            tabHolder.setBackground(null);
        }
        boolean visible = (tabHolder.getVisibility() == View.VISIBLE
                && tabHolder instanceof ViewGroup && ((ViewGroup) tabHolder).getChildCount() > 0);
        if (visible) {
            styleTabSwitcherColors(activity, tabHolder, isDark);
        }
    }

    /**
     * Round 13: Eliminates all blue Material You dynamic colors inside the Tab Switcher:
     * 1. Seamless #F0F1F3 (Light) / #000000 (Dark) canvas across Hub containers, toolbar & search_box_background.
     * 2. Top-left '+' button: COUI 14dp squircle (#FFFFFF / #1C1C1E) with crisp #191919 / #E6FFFFFF '+' icon.
     * 3. Top-center '[count | grid]' pane switcher: neutral #E3E4E7 / #1C1C1E track, #FFFFFF / #2C2C2E active pill,
     *    and #191919 / #E6FFFFFF icons (preserving TabSwitcherDrawable stroke+number via setTintList).
     * 4. 'Search your tabs' pill: COUI 24dp neutral #E3E4E7 / #1C1C1E pill with #7F7F7F / #8AFFFFFF hint & lens.
     * 5. Tab grid cards (res/GV.xml):
     *    - Light Mode: Unfocused = #FFFFFF card & header, #191919 title, #555555 'X';
     *                  Focused/active = #191919 dark charcoal/black card & header, #FFFFFF title & 'X'.
     *    - Dark Mode:  Unfocused = #1C1C1E dark grey card & header, #E6FFFFFF title, #B3FFFFFF 'X';
     *                  Focused/active = #F0F1F3 bright COUI neutral card & header, #191919 title & 'X'.
     */
    static void styleTabSwitcherColors(Activity activity, View tabHolder, boolean isDark) {
        if (activity == null || tabHolder == null) return;
        int canvasCol = isDark ? 0xFF000000 : 0xFFF0F1F3;

        // Round 20 + Sprint 3: Keep tabHolder paddingTop = 0 AND background transparent so
        // HubContainerView / ShrinkExpandImageView align 1:1 with CompositorViewHolder and
        // fading hub_main_container cleanly reveals live NTP wallpaper / top address bar at y=0..317!
        if (tabHolder.getPaddingTop() != 0) {
            tabHolder.setPadding(tabHolder.getPaddingLeft(), 0,
                    tabHolder.getPaddingRight(), tabHolder.getPaddingBottom());
        }
        if (tabHolder.getBackground() != null) {
            tabHolder.setBackground(null);
        }

        // Base canvas color lives ONLY on hub_main_container; pane host, inner pane roots,
        // RecyclerView, and hub_toolbar stay transparent so #F0F1F3 (Light) / #000000 (Dark)
        // shows cleanly behind tab cards AND under the live blurred top header!
        enforceTabSwitcherCanvasNeutral(tabHolder, isDark);

        View hubMain = tabHolder.findViewById(ID_HUB_MAIN_CONTAINER);
        // Kill Chromium's hardcoded opaque white search_box_background (0x7f010b4a, sibling of hub_toolbar!)
        View sbBg = tabHolder.findViewById(ID_NTP_SEARCH_BOX_BG);
        if (sbBg != null) {
            if (sbBg.getVisibility() != View.GONE) sbBg.setVisibility(View.GONE);
            if (sbBg.getAlpha() != 0f) sbBg.setAlpha(0f);
            if (sbBg.getBackground() != null) sbBg.setBackground(null);
        }

        // Expand hub_pane_host_container to full screen height (y = 0) & hide its top Space placeholder
        // so scrolling tab cards pass directly underneath '+' / switcher pill / 'Search your tabs'!
        View paneHostCont = tabHolder.findViewById(ID_HUB_PANE_HOST_CONTAINER);
        if (paneHostCont != null) {
            ViewGroup.LayoutParams phLp = paneHostCont.getLayoutParams();
            if (phLp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) phLp;
                if (mlp.topMargin != 0) {
                    mlp.topMargin = 0;
                    paneHostCont.setLayoutParams(mlp);
                }
            }
            if (paneHostCont instanceof ViewGroup) {
                ViewGroup phg = (ViewGroup) paneHostCont;
                for (int i = 0; i < phg.getChildCount(); i++) {
                    View c = phg.getChildAt(i);
                    if (c instanceof android.widget.Space && c.getVisibility() != View.GONE) {
                        c.setVisibility(View.GONE);
                    }
                }
            }
        }

        int sb = sTopInsetPx > 0 ? sTopInsetPx : systemStatusBarHeight(activity);
        if (sb <= 0) sb = dp(activity, 36);
        int wantTop = Math.round(sb * 1.15f);

        View hubToolbar = tabHolder.findViewById(ID_HUB_TOOLBAR);
        if (hubToolbar instanceof ViewGroup) {
            if (hubToolbar.getPaddingTop() != wantTop) {
                hubToolbar.setPadding(hubToolbar.getPaddingLeft(), wantTop,
                        hubToolbar.getPaddingRight(), hubToolbar.getPaddingBottom());
            }
            if (hubToolbar.getElevation() != 0f) hubToolbar.setElevation(0f);
            if (hubToolbar.getTranslationZ() != 0f) hubToolbar.setTranslationZ(0f);
            if (hubToolbar.getVisibility() == View.INVISIBLE) hubToolbar.setVisibility(View.VISIBLE);

            // Clear wrapper elevation/bg so ShrinkExpandImageView always paints cleanly ON TOP during transitions
            ViewParent tp = hubToolbar.getParent();
            if (tp instanceof View && tp != hubMain) {
                View wrapper = (View) tp;
                if (wrapper.getBackground() != null) wrapper.setBackground(null);
                if (wrapper.getElevation() != 0f) wrapper.setElevation(0f);
                if (wrapper.getTranslationZ() != 0f) wrapper.setTranslationZ(0f);
            }

            ViewGroup htg = (ViewGroup) hubToolbar;
            for (int i = 0; i < htg.getChildCount(); i++) {
                View c = htg.getChildAt(i);
                if (c instanceof ViewGroup && c.getId() == View.NO_ID) {
                    if (c.getBackgroundTintList() != null) c.setBackgroundTintList(null);
                    if (c.getBackground() != null) c.setBackground(null);
                }
            }

            // Ensure real-time progressive top backdrop blur sits inside hub_main_container right behind hubToolbarWrapper
            ensureHubTopBlurView(activity, tabHolder, hubMain, paneHostCont, hubToolbar, isDark);

            // 1. Minimal Top Header (v9.4 Sprint 2): hide top-row '+' button, '[count | grid]' pane switcher pill,
            //    and all horizontally aligned top-row buttons by collapsing toolbar_action_container (0x7f010dcc).
            //    Keeping it View.GONE (not detached) preserves programmatic pane switching & new-tab actions.
            View newTabWrap = hubToolbar.findViewById(ID_HUB_NEW_TAB_BUTTON_WRAP);
            if (newTabWrap != null) {
                if (newTabWrap.getVisibility() != View.GONE) {
                    newTabWrap.setVisibility(View.GONE);
                }
                if (newTabWrap.getBackgroundTintList() != null) newTabWrap.setBackgroundTintList(null);
                if (newTabWrap.getBackground() != null) newTabWrap.setBackground(null);
            }

            // 2. 'Search your tabs' pill ONLY — translucent frosted glass over live top backdrop blur,
            //    with horizontal swipe gesture switching cleanly between Regular Tabs & Tab Group Management.
            View searchBox = hubToolbar.findViewById(ID_SEARCH_BOX);
            if (searchBox != null) {
                searchBox.setBackgroundTintList(null);
                styleCouiHubSearchBox(searchBox, isDark);
                ViewGroup.LayoutParams sblp = searchBox.getLayoutParams();
                if (sblp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) sblp;
                    int wantMt = dp(activity, 4);
                    int wantMb = dp(activity, 8);
                    if (mlp.topMargin != wantMt || mlp.bottomMargin != wantMb) {
                        mlp.topMargin = wantMt;
                        mlp.bottomMargin = wantMb;
                        searchBox.setLayoutParams(mlp);
                    }
                }
                View searchTv = searchBox.findViewById(ID_NTP_SEARCH_BOX_TEXT);
                if (searchTv instanceof TextView) {
                    TextView tv = (TextView) searchTv;
                    int hintCol = isDark ? 0x99FFFFFF : 0xFF6B6E75;
                    tv.setTextColor(isDark ? 0xF0FFFFFF : 0xFF191919);
                    tv.setHintTextColor(hintCol);
                }
                attachHubSearchBarSwipe(searchBox, tabHolder);
            }
        }

        // Hide any toolbar_bottom_hairline / shadow ImageView inside tabHolder so no 1px divider line
        // cuts across the top of the tab cards below 'Search your tabs'
        if (tabHolder instanceof ViewGroup) {
            hideHairlinesRecursive((ViewGroup) tabHolder);
        }

        // 4. Tab Grid Cards & Inactive Items Card inside tab_list_recycler_view (0x7f010d0d)
        View tabRv = tabHolder.findViewById(ID_TAB_LIST_RECYCLER_VIEW);
        if (tabRv instanceof ViewGroup) {
            ViewGroup rvg = (ViewGroup) tabRv;
            syncHubRecyclerPadding(activity, rvg, hubToolbar, wantTop);
            rvg.setOverScrollMode(View.OVER_SCROLL_NEVER);
            attachCouiOverscroll(rvg);
            int count = rvg.getChildCount();
            for (int i = 0; i < count; i++) {
                View cardItem = rvg.getChildAt(i);
                if (cardItem != null && cardItem.getVisibility() == View.VISIBLE) {
                    if (isArchivedTabsCard(cardItem)) {
                        styleArchivedTabsCard(cardItem, isDark);
                    } else {
                        styleTabGridCardItem(cardItem, isDark);
                    }
                }
            }
        }

        // 5. Empty State ("You'll find your tabs here"): zero Monet blob, crisp Fluent vector icon
        styleTabSwitcherEmptyState(activity, tabHolder, isDark);
    }

    /**
     * Replaces Chromium's pink-Monet-blob empty tab switcher illustration with a crisp, razor-sharp
     * vector modeled directly on Fluent Icons (fluent:tab-desktop-multiple-24-regular) in neutral COUI tones.
     */
    private static void styleTabSwitcherEmptyState(Activity activity, View tabHolder, boolean isDark) {
        if (activity == null || tabHolder == null) return;
        View searchRoot = tabHolder;
        View emptyCont = searchRoot.findViewById(ID_EMPTY_STATE_CONTAINER);
        if (emptyCont == null && activity.getWindow() != null) {
            View decor = activity.getWindow().getDecorView();
            if (decor != null) {
                emptyCont = decor.findViewById(ID_EMPTY_STATE_CONTAINER);
                if (emptyCont != null) searchRoot = emptyCont;
            }
        }
        if (emptyCont != null) {
            if (emptyCont.getBackgroundTintList() != null) emptyCont.setBackgroundTintList(null);
            if (emptyCont.getBackground() != null) emptyCont.setBackground(null);
        }
        View emptyContent = searchRoot.findViewById(ID_EMPTY_STATE_CONTENT);
        if (emptyContent != null) {
            if (emptyContent.getBackgroundTintList() != null) emptyContent.setBackgroundTintList(null);
            if (emptyContent.getBackground() != null) emptyContent.setBackground(null);
        }
        int[] iconIds = { ID_EMPTY_STATE_ICON, ID_EMPTY_STATE_IMAGE };
        for (int iconId : iconIds) {
            View emptyImgV = searchRoot.findViewById(iconId);
            if (emptyImgV instanceof ImageView) {
                ImageView iv = (ImageView) emptyImgV;
                if (iv.getBackground() != null) iv.setBackground(null);
                if (iv.getBackgroundTintList() != null) iv.setBackgroundTintList(null);
                if (iv.getImageTintList() != null) iv.setImageTintList(null);
                iv.clearColorFilter();
                Drawable cur = iv.getDrawable();
                if (cur instanceof CouiEmptyTabsFluentDrawable) {
                    ((CouiEmptyTabsFluentDrawable) cur).setDarkMode(isDark);
                } else {
                    iv.setImageDrawable(new CouiEmptyTabsFluentDrawable(activity, isDark));
                    iv.setScaleType(ImageView.ScaleType.CENTER);
                }
                int wantBox = dp(activity, 96);
                ViewGroup.LayoutParams ilp = iv.getLayoutParams();
                if (ilp != null && (ilp.width != wantBox || ilp.height != wantBox)) {
                    ilp.width = wantBox;
                    ilp.height = wantBox;
                    iv.setLayoutParams(ilp);
                }
            }
        }
        View titleV = searchRoot.findViewById(ID_EMPTY_STATE_TEXT_TITLE);
        if (titleV instanceof TextView) {
            TextView tv = (TextView) titleV;
            int col = isDark ? 0xF2FFFFFF : 0xFF191919;
            if (tv.getCurrentTextColor() != col) tv.setTextColor(col);
        }
        View descV = searchRoot.findViewById(ID_EMPTY_STATE_TEXT_DESCRIPTION);
        if (descV instanceof TextView) {
            TextView tv = (TextView) descV;
            int col = isDark ? 0x99FFFFFF : 0xFF6E7177;
            if (tv.getCurrentTextColor() != col) tv.setTextColor(col);
        }
    }

    /** High-resolution Fluent tab-desktop-multiple-24-regular GPU vector for empty Tab Switcher. */
    private static final class CouiEmptyTabsFluentDrawable extends Drawable {
        private final int boxPx;
        private final float glyphPx;
        private boolean isDark;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        CouiEmptyTabsFluentDrawable(Context ctx, boolean isDark) {
            this.boxPx = dp(ctx, 96);
            this.glyphPx = dpF(ctx, 84f);
            this.isDark = isDark;
            this.paint.setStyle(Paint.Style.FILL);
        }

        void setDarkMode(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                invalidateSelf();
            }
        }

        @Override public int getIntrinsicWidth() { return boxPx; }
        @Override public int getIntrinsicHeight() { return boxPx; }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            paint.setColor(isDark ? 0xFF63656C : 0xFF9EA3AC);
            FluentIcons.drawCentered(
                    canvas, FluentIcons.TABS_REGULAR, b.exactCenterX(), b.exactCenterY(), glyphPx, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Round 20b: GradientDrawable subclass immune to Chromium's PorterDuff.Mode.SRC ColorFilter
     * (l77.smali:284 on pane_switcher_card) and mutate()/setColor() (HubToolbarView.smali:458 on search_box).
     * Preserves instanceof GradientDrawable so Chromium's check-cast never throws ClassCastException.
     */
    private static final class CouiHubPillGradientDrawable extends GradientDrawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final float radiusPx;
        private final float strokePx;
        private final int lightFill;
        private final int lightStroke;
        private final int darkFill;
        private final int darkStroke;
        private boolean isDark;

        CouiHubPillGradientDrawable(Context ctx, float radiusDp, boolean isDark,
                int lightFill, int lightStroke, int darkFill, int darkStroke, float strokeDp) {
            this.radiusPx = dpF(ctx, radiusDp);
            this.strokePx = Math.max(1f, dpF(ctx, strokeDp));
            this.isDark = isDark;
            this.lightFill = lightFill;
            this.lightStroke = lightStroke;
            this.darkFill = darkFill;
            this.darkStroke = darkStroke;
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokePx);
        }

        void setDarkMode(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float half = strokePx * 0.5f;
            rf.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
            float r = Math.min(radiusPx, Math.min(rf.width(), rf.height()) * 0.5f);
            fillPaint.setColor(isDark ? darkFill : lightFill);
            strokePaint.setColor(isDark ? darkStroke : lightStroke);
            canvas.drawRoundRect(rf, r, r, fillPaint);
            canvas.drawRoundRect(rf, r, r, strokePaint);
        }

        @Override public Drawable mutate() { return this; }
        @Override public void setColor(int argb) {}
        @Override public void setColor(ColorStateList colorStateList) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public void setTint(int tintColor) {}
        @Override public void setTintList(ColorStateList tint) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void styleCouiHubSearchBox(View box, boolean dark) {
        if (box == null) return;
        Context ctx = box.getContext();
        Drawable curBg = box.getBackground();
        if (curBg instanceof CouiHubPillGradientDrawable) {
            ((CouiHubPillGradientDrawable) curBg).setDarkMode(dark);
        } else {
            box.setBackground(new CouiHubPillGradientDrawable(
                    ctx, 22f, dark,
                    0xA6FFFFFF, 0x1E000000,
                    0x9E242428, 0x2AFFFFFF, 0.85f));
        }
        box.setElevation(0f);
        box.setMinimumHeight(dp(ctx, 42));
        if (box instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) box;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                if (c instanceof ImageView) {
                    ((ImageView) c).setColorFilter(dark ? 0x99FFFFFF : 0xFF6B6E75, PorterDuff.Mode.SRC_IN);
                } else if (c instanceof TextView) {
                    TextView tv = (TextView) c;
                    tv.setTextColor(dark ? 0x99FFFFFF : 0xFF6B6E75);
                    tv.setHintTextColor(dark ? 0x99FFFFFF : 0xFF6B6E75);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                    tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                }
            }
        }
    }

    static void syncHubRecyclerPadding(Context ctx, ViewGroup rvg, View hubToolbar, int fallbackTopInset) {
        if (rvg == null || ctx == null) return;
        if (rvg.getClipToPadding()) rvg.setClipToPadding(false);
        rvg.setClipChildren(false);
        int hdrH = (hubToolbar != null && hubToolbar.getHeight() > dp(ctx, 44))
                ? hubToolbar.getHeight() : (fallbackTopInset + dp(ctx, 56));
        int wantTop = hdrH + dp(ctx, 4);
        int wantBot = Math.max(rvg.getPaddingBottom(), dp(ctx, 96));
        int curTop = rvg.getPaddingTop();
        if (curTop != wantTop || rvg.getPaddingBottom() != wantBot) {
            boolean wasUnpaddedAtTop = (curTop < dp(ctx, 40) && rvg.getChildCount() > 0
                    && rvg.getChildAt(0) != null && rvg.getChildAt(0).getTop() < dp(ctx, 32));
            rvg.setPadding(rvg.getPaddingLeft(), wantTop, rvg.getPaddingRight(), wantBot);
            if (wasUnpaddedAtTop) {
                try {
                    Method scrollTo = rvg.getClass().getMethod("scrollToPosition", int.class);
                    scrollTo.invoke(rvg, 0);
                } catch (Throwable ignored) {}
            }
        }
    }

    private static CouiHubTopBlurView ensureHubTopBlurView(
            Activity activity, View tabHolder, View hubMain, View paneHostCont, View hubToolbar, boolean isDark) {
        if (!(hubMain instanceof ViewGroup) || hubToolbar == null) return null;
        ViewGroup mainGroup = (ViewGroup) hubMain;
        View existing = mainGroup.findViewWithTag(HUB_TOP_BLUR_TAG);
        if (existing instanceof CouiHubTopBlurView) {
            CouiHubTopBlurView bv = (CouiHubTopBlurView) existing;
            bv.updateBindings(paneHostCont, hubToolbar, tabHolder, isDark);
            return bv;
        }
        // Insert directly before hubToolbarWrapper inside hub_main_container so Z-order is:
        //   hub_pane_host_container (cards) < CouiHubTopBlurView < hubToolbarWrapper < ShrinkExpandImageView!
        View wrapper = hubToolbar;
        while (wrapper.getParent() instanceof View && wrapper.getParent() != mainGroup) {
            wrapper = (View) wrapper.getParent();
        }
        int insertIdx = mainGroup.indexOfChild(wrapper);
        if (insertIdx < 0) insertIdx = mainGroup.getChildCount();
        CouiHubTopBlurView bv = new CouiHubTopBlurView(activity, paneHostCont, hubToolbar, tabHolder, isDark);
        bv.setTag(HUB_TOP_BLUR_TAG);
        int sb = sTopInsetPx > 0 ? sTopInsetPx : systemStatusBarHeight(activity);
        int initH = hubToolbar.getHeight() > dp(activity, 44)
                ? (hubToolbar.getHeight() + dp(activity, 24))
                : (Math.round(sb * 1.15f) + dp(activity, 80));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, initH, Gravity.TOP);
        mainGroup.addView(bv, insertIdx, blp);
        return bv;
    }

    /**
     * Round 20: Real-time hardware RenderNode backdrop blur behind the Tab Switcher top header
     * ('+' New Tab button, switcher pill, and 'Search your tabs' bar).
     * Records ONLY hub_pane_host_container (scrolling card grid) -> 14dp Gaussian blur + vibrancy
     * ColorMatrix + AGSL smoothstep bottom alpha feather + balanced translucent scrim so colorful
     * tab cards visibly blur gliding underneath the top search area with zero hard seam.
     */
    public static final class CouiHubTopBlurView extends View {
        private static final float SCALE = 0.5f;
        private View sourceView;
        private View hubToolbarView;
        private View tabHolderView;
        private boolean isDark;
        private final RenderNode backdropNode = (Build.VERSION.SDK_INT >= 31)
                ? new RenderNode("coui-hub-top-blur") : null;
        private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] srcLoc = new int[2];
        private final int[] myLoc = new int[2];
        private boolean isRecording = false;
        private boolean effectFailed = false;
        private int lastEffectW = -1;
        private int lastEffectH = -1;
        private boolean lastEffectDark = false;
        private int lastScrimH = -1;
        private boolean lastScrimDark = false;
        private LinearGradient cachedScrim = null;

        private final View.OnLayoutChangeListener toolbarLayoutListener = new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                syncGeometry();
            }
        };

        public CouiHubTopBlurView(Context ctx, View sourceView, View hubToolbarView, View tabHolderView, boolean isDark) {
            super(ctx);
            this.sourceView = sourceView;
            this.hubToolbarView = hubToolbarView;
            this.tabHolderView = tabHolderView;
            this.isDark = isDark;
            setClickable(false);
            setFocusable(false);
            setElevation(0f);
            setTranslationZ(0f);
        }

        void updateBindings(View sourceView, View hubToolbarView, View tabHolderView, boolean dark) {
            if (this.hubToolbarView != hubToolbarView) {
                if (this.hubToolbarView != null) {
                    this.hubToolbarView.removeOnLayoutChangeListener(toolbarLayoutListener);
                }
                this.hubToolbarView = hubToolbarView;
                if (isAttachedToWindow() && this.hubToolbarView != null) {
                    this.hubToolbarView.addOnLayoutChangeListener(toolbarLayoutListener);
                }
            }
            this.sourceView = sourceView;
            this.tabHolderView = tabHolderView;
            if (this.isDark != dark) {
                this.isDark = dark;
                lastEffectH = -1;
                lastScrimH = -1;
                invalidate();
            }
            syncGeometry();
        }

        void syncGeometry() {
            Context ctx = getContext();
            int sb = sTopInsetPx > 0 ? sTopInsetPx : systemStatusBarHeight(ctx);
            if (sb <= 0) sb = dp(ctx, 36);
            int wantTop = Math.round(sb * 1.15f);
            int barH = (hubToolbarView != null && hubToolbarView.getHeight() > dp(ctx, 44))
                    ? hubToolbarView.getHeight() : (wantTop + dp(ctx, 56));
            int targetH = barH + dp(ctx, 24);
            ViewGroup.LayoutParams lp = getLayoutParams();
            if (lp != null && lp.height != targetH) {
                lp.height = targetH;
                setLayoutParams(lp);
            }
            if (tabHolderView != null) {
                View tabRv = tabHolderView.findViewById(ID_TAB_LIST_RECYCLER_VIEW);
                if (tabRv instanceof ViewGroup) {
                    syncHubRecyclerPadding(ctx, (ViewGroup) tabRv, hubToolbarView, wantTop);
                }
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (hubToolbarView != null) {
                hubToolbarView.addOnLayoutChangeListener(toolbarLayoutListener);
            }
            syncGeometry();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (hubToolbarView != null) {
                hubToolbarView.removeOnLayoutChangeListener(toolbarLayoutListener);
            }
            super.onDetachedFromWindow();
        }

        /**
         * Sprint 3: Zero-brightness-shift saturation boost for CouiHubTopBlurView so uncolored
         * #F0F1F3 (Light) / #000000 (Dark) canvas pixels stay bit-exact with ZERO white band at
         * scroll top, while colorful tab thumbnails gliding underneath stay vibrant & frosted!
         */
        private static ColorMatrixColorFilter createHubBlurColorFilter(boolean dark) {
            float sat = dark ? 1.16f : 1.26f;
            float invSat = 1.0f - sat;
            float r = 0.213f * invSat;
            float g = 0.715f * invSat;
            float b = 0.072f * invSat;
            ColorMatrix cm = new ColorMatrix(new float[]{
                r + sat, g,       b,       0f, 0f,
                r,       g + sat, b,       0f, 0f,
                r,       g,       b + sat, 0f, 0f,
                0f,      0f,      0f,      1f, 0f
            });
            return new ColorMatrixColorFilter(cm);
        }

        void refreshBackdrop() {
            if (effectFailed || Build.VERSION.SDK_INT < 31 || backdropNode == null
                    || isRecording || !isShown() || sourceView == null || !sourceView.isShown()) {
                return;
            }
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            int rw = Math.max(1, Math.round(w * SCALE));
            int rh = Math.max(1, Math.round(h * SCALE));
            isRecording = true;
            try {
                sourceView.getLocationInWindow(srcLoc);
                getLocationInWindow(myLoc);
                backdropNode.setPosition(0, 0, rw, rh);
                Canvas rec = backdropNode.beginRecording(rw, rh);
                try {
                    rec.drawColor(isDark ? 0xFF000000 : 0xFFF0F1F3);
                    rec.scale(SCALE, SCALE);
                    rec.translate(srcLoc[0] - myLoc[0], srcLoc[1] - myLoc[1]);
                    sourceView.draw(rec);
                } finally {
                    backdropNode.endRecording();
                }

                if (rw != lastEffectW || rh != lastEffectH || isDark != lastEffectDark) {
                    float blurPx = dpF(getContext(), 15f) * SCALE;
                    RenderEffect blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP);
                    RenderEffect eff = RenderEffect.createColorFilterEffect(
                            createHubBlurColorFilter(isDark), blur);
                    if (Build.VERSION.SDK_INT >= 33) {
                        try {
                            RuntimeShader feather = new RuntimeShader(CouiTopProgressiveBlurView.FEATHER_AGSL);
                            feather.setFloatUniform("uHeight", (float) rh);
                            feather.setFloatUniform("uFadeStart", rh * 0.62f);
                            eff = RenderEffect.createChainEffect(
                                    RenderEffect.createRuntimeShaderEffect(feather, "content"), eff);
                        } catch (Throwable ignored) {}
                    }
                    backdropNode.setRenderEffect(eff);
                    lastEffectW = rw;
                    lastEffectH = rh;
                    lastEffectDark = isDark;
                }
                invalidate();
            } catch (Throwable t) {
                effectFailed = true;
                Log.w(TAG, "CouiHubTopBlurView refreshBackdrop failed", t);
            } finally {
                isRecording = false;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            boolean hasBlur = !effectFailed && Build.VERSION.SDK_INT >= 31 && backdropNode != null
                    && canvas.isHardwareAccelerated() && backdropNode.hasDisplayList();
            if (hasBlur) {
                canvas.save();
                canvas.scale(1f / SCALE, 1f / SCALE);
                canvas.drawRenderNode(backdropNode);
                canvas.restore();
            }

            if (hasBlur) {
                if (h != lastScrimH || isDark != lastScrimDark || cachedScrim == null) {
                    lastScrimH = h;
                    lastScrimDark = isDark;
                    int[] cols = isDark
                            ? new int[]{0x66000000, 0x38000000, 0x10000000, 0x00000000}
                            : new int[]{0x4AF0F1F3, 0x26F0F1F3, 0x08F0F1F3, 0x00F0F1F3};
                    float[] stops = new float[]{0.0f, 0.52f, 0.84f, 1.0f};
                    cachedScrim = new LinearGradient(0f, 0f, 0f, h, cols, stops, Shader.TileMode.CLAMP);
                }
                scrimPaint.setShader(cachedScrim);
                canvas.drawRect(0f, 0f, w, h, scrimPaint);
            } else {
                // Frame-0 pre-record fallback: exact canvas tone (#F0F1F3 / #000000) feathered smoothly
                int[] fbCols = isDark
                        ? new int[]{0xC8000000, 0x80000000, 0x24000000, 0x00000000}
                        : new int[]{0xC8F0F1F3, 0x80F0F1F3, 0x24F0F1F3, 0x00F0F1F3};
                float[] fbStops = new float[]{0.0f, 0.56f, 0.86f, 1.0f};
                scrimPaint.setShader(new LinearGradient(0f, 0f, 0f, h, fbCols, fbStops, Shader.TileMode.CLAMP));
                canvas.drawRect(0f, 0f, w, h, scrimPaint);
            }
        }
    }

    private static void hideHairlinesRecursive(ViewGroup vg) {
        int maxHairH = dp(vg.getContext(), 6);
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            int id = c.getId();
            boolean isHairline = (id == ID_TOOLBAR_BOTTOM_HAIRLINE || id == ID_TOOLBAR_HAIRLINE)
                    || (c.getHeight() > 0 && c.getHeight() <= maxHairH && c.getWidth() > dp(vg.getContext(), 200))
                    || (c instanceof ImageView && id != ID_HUB_NEW_TAB_BUTTON
                        && (vg.getId() == ID_HUB_TOOLBAR || vg.getId() == ID_HUB_MAIN_CONTAINER
                            || vg.getId() == ID_HUB_PANE_HOST_CONTAINER || vg.getId() == ID_HUB_PANE_HOST));
            if (isHairline) {
                if (c.getAlpha() != 0f) c.setAlpha(0f);
                if (c.getScaleY() != 0f) c.setScaleY(0f);
                if (c.getBackground() != null) c.setBackground(null);
                if (c instanceof ImageView && ((ImageView) c).getDrawable() != null) {
                    ((ImageView) c).setImageDrawable(null);
                }
            } else if (c instanceof ViewGroup && id != ID_TAB_LIST_RECYCLER_VIEW) {
                hideHairlinesRecursive((ViewGroup) c);
            }
        }
    }

    /**
     * Round 17: Tint-immune COUI 14dp squircle background for Tab Switcher's '+' New Tab button.
     * Deliberately ignores setTint / setTintList / setColorFilter so Chromium's HubToolbarViewBinder
     * cannot re-paint Material You slate-blue onto the button on any frame.
     */
    private static final class CouiHubNewTabBgDrawable extends Drawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final float radiusPx;
        private final float strokePx;
        private boolean isDark;

        CouiHubNewTabBgDrawable(Context ctx, boolean isDark) {
            this.isDark = isDark;
            this.radiusPx = dpF(ctx, 14f);
            this.strokePx = Math.max(1f, dpF(ctx, 0.75f));
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokePx);
        }

        void setDarkMode(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float half = strokePx * 0.5f;
            rf.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
            fillPaint.setColor(isDark ? 0xBC1C1C1E : 0xCCFFFFFF);
            strokePaint.setColor(isDark ? 0x24FFFFFF : 0x16000000);
            canvas.drawRoundRect(rf, radiusPx, radiusPx, fillPaint);
            canvas.drawRoundRect(rf, radiusPx, radiusPx, strokePaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public void setTint(int tintColor) {}
        @Override public void setTintList(ColorStateList tint) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void enforceHubNewTabButtonNeutral(
            Activity activity, View btn, boolean isDark, int plusIconCol, ColorStateList plusIconCsl) {
        if (btn == null) return;
        if (btn.getBackgroundTintList() != null) {
            btn.setBackgroundTintList(null);
        }
        Drawable curBg = btn.getBackground();
        if (curBg instanceof CouiHubNewTabBgDrawable) {
            ((CouiHubNewTabBgDrawable) curBg).setDarkMode(isDark);
        } else {
            btn.setBackground(new CouiHubNewTabBgDrawable(activity, isDark));
        }
        if (btn instanceof ImageView) {
            ImageView iv = (ImageView) btn;
            iv.clearColorFilter();
            if (iv.getImageTintList() != null) iv.setImageTintList(null);
            Drawable curD = iv.getDrawable();
            if (curD instanceof CouiPlusIconDrawable) {
                ((CouiPlusIconDrawable) curD).setDarkMode(isDark);
            } else {
                iv.setImageDrawable(new CouiPlusIconDrawable(activity, isDark));
                iv.setScaleType(ImageView.ScaleType.CENTER);
            }
        } else if (btn instanceof TextView) {
            TextView tv = (TextView) btn;
            if (tv.getCurrentTextColor() != plusIconCol) tv.setTextColor(plusIconCol);
            tv.setCompoundDrawableTintList(plusIconCsl);
            Drawable[] cds = tv.getCompoundDrawables();
            if (cds != null) {
                for (Drawable d : cds) {
                    if (d != null) {
                        d.setTintList(plusIconCsl);
                        d.setColorFilter(plusIconCol, PorterDuff.Mode.SRC_IN);
                    }
                }
            }
            Drawable[] cdrs = tv.getCompoundDrawablesRelative();
            if (cdrs != null) {
                for (Drawable d : cdrs) {
                    if (d != null) {
                        d.setTintList(plusIconCsl);
                        d.setColorFilter(plusIconCol, PorterDuff.Mode.SRC_IN);
                    }
                }
            }
        }
    }

    /**
     * Round 17: Unthrottled O(1) pre-draw guard called on EVERY frame while Tab Switcher is visible.
     * Eliminates the 2-3 frame (~85ms) Material You slate-blue flash on the '+' New Tab button and
     * newly bound tab cards BEFORE ViewRootImpl.performDraw() rasterizes frame 0.
     */
    /**
     * Sprint 16: Guarantees the Tab Switcher canvas is exact COUI Homescreen neutral
     * (#F0F1F3 Light / #000000 Dark) by pinning hub_main_container and clearing every
     * intermediate HubPaneHost / TabSwitcherPane / TabList wrapper background that Chromium
     * re-paints opaque #FFFFFF on pane bind or layout.
     */
    private static void enforceTabSwitcherCanvasNeutral(View tabHolder, boolean isDark) {
        if (tabHolder == null) return;
        int canvasCol = isDark ? 0xFF000000 : 0xFFF0F1F3;
        View hubMain = tabHolder.findViewById(ID_HUB_MAIN_CONTAINER);
        if (hubMain != null) {
            if (hubMain.getBackgroundTintList() != null) hubMain.setBackgroundTintList(null);
            Drawable bg = hubMain.getBackground();
            if (!(bg instanceof ColorDrawable) || ((ColorDrawable) bg).getColor() != canvasCol) {
                hubMain.setBackgroundColor(canvasCol);
            }
        }
        int[] transparentIds = {
            ID_HUB_PANE_HOST_CONTAINER,
            ID_HUB_PANE_HOST,
            ID_HUB_PANE_HOST_FRAME,
            ID_HUB_PANE_SNACKBAR_CONT,
            ID_HUB_TOOLBAR,
            ID_TAB_LIST_CONTAINER,
            ID_TAB_LIST_RECYCLER_VIEW
        };
        for (int id : transparentIds) {
            View v = tabHolder.findViewById(id);
            if (v != null) {
                if (v.getBackgroundTintList() != null) v.setBackgroundTintList(null);
                if (v.getBackground() != null) v.setBackground(null);
            }
        }
        // Clear opaque #FFFFFF backgrounds on Chromium's dynamically inflated pane root View(s)
        // inside hub_pane_host / hub_pane_host_frame (without touching cards or snackbar views)
        int[] paneHosts = { ID_HUB_PANE_HOST, ID_HUB_PANE_HOST_FRAME };
        for (int hostId : paneHosts) {
            View host = tabHolder.findViewById(hostId);
            if (host instanceof ViewGroup) {
                clearPaneRootOpaqueBg((ViewGroup) host, 0);
            }
        }
        // Walk up from tab_list_recycler_view to hub_main_container to strip any intermediate opaque wrapper
        View rv = tabHolder.findViewById(ID_TAB_LIST_RECYCLER_VIEW);
        if (rv != null) {
            ViewParent p = rv.getParent();
            int guard = 0;
            while (p instanceof View && p != hubMain && p != tabHolder && guard++ < 8) {
                View pv = (View) p;
                if (pv.getBackgroundTintList() != null) pv.setBackgroundTintList(null);
                if (pv.getBackground() != null) pv.setBackground(null);
                p = pv.getParent();
            }
        }
    }

    private static void clearPaneRootOpaqueBg(ViewGroup vg, int depth) {
        if (vg == null || depth > 3) return;
        int n = vg.getChildCount();
        for (int i = 0; i < n; i++) {
            View c = vg.getChildAt(i);
            if (c == null) continue;
            int id = c.getId();
            if (id == ID_SNACKBAR || id == ID_SNACKBAR_CONTAINER
                    || id == ID_TAB_CARD_VIEW || id == ID_ARCHIVED_CARD_VIEW
                    || id == ID_SEARCH_BOX || HUB_TOP_BLUR_TAG.equals(c.getTag())) {
                continue;
            }
            if (c instanceof ViewGroup && id != ID_TAB_LIST_RECYCLER_VIEW) {
                Drawable d = c.getBackground();
                if (d != null && !(d instanceof CouiHubPillGradientDrawable)) {
                    c.setBackgroundTintList(null);
                    c.setBackground(null);
                }
                if (depth < 2) {
                    clearPaneRootOpaqueBg((ViewGroup) c, depth + 1);
                }
            }
        }
    }

    static void enforceTabSwitcherNoBlueFast(Activity activity, View tabHolder, boolean isDark) {
        if (activity == null || tabHolder == null || tabHolder.getVisibility() != View.VISIBLE) return;
        // Sprint 3: Keep tabHolder transparent & paddingTop = 0 so fading hub_main_container reveals
        // live NTP wallpaper / frosted top address bar cleanly at y=0..317 with zero white-bar snap!
        if (tabHolder.getBackground() != null) {
            tabHolder.setBackground(null);
        }
        if (tabHolder.getPaddingTop() != 0) {
            tabHolder.setPadding(tabHolder.getPaddingLeft(), 0,
                    tabHolder.getPaddingRight(), tabHolder.getPaddingBottom());
        }
        enforceTabSwitcherCanvasNeutral(tabHolder, isDark);
        // Kill Lo67-driven opaque search_box_background (0x7f010b4a) on EVERY frame so it can never flash white!
        View sbBg = tabHolder.findViewById(ID_NTP_SEARCH_BOX_BG);
        if (sbBg != null) {
            if (sbBg.getVisibility() != View.GONE) sbBg.setVisibility(View.GONE);
            if (sbBg.getAlpha() != 0f) sbBg.setAlpha(0f);
            if (sbBg.getBackground() != null) sbBg.setBackground(null);
        }
        // Keep hub_pane_host_container at topMargin = 0 so tab cards slide smoothly behind top blur
        View paneHostCont = tabHolder.findViewById(ID_HUB_PANE_HOST_CONTAINER);
        if (paneHostCont != null) {
            if (paneHostCont.getBackground() != null) paneHostCont.setBackground(null);
            ViewGroup.LayoutParams phLp = paneHostCont.getLayoutParams();
            if (phLp instanceof ViewGroup.MarginLayoutParams && ((ViewGroup.MarginLayoutParams) phLp).topMargin != 0) {
                ((ViewGroup.MarginLayoutParams) phLp).topMargin = 0;
                paneHostCont.setLayoutParams(phLp);
            }
        }
        int sb = sTopInsetPx > 0 ? sTopInsetPx : systemStatusBarHeight(activity);
        if (sb <= 0) sb = dp(activity, 36);
        int wantTop = Math.round(sb * 1.15f);

        View hubToolbar = tabHolder.findViewById(ID_HUB_TOOLBAR);
        if (hubToolbar != null) {
            boolean needsFullStyle = false;
            if (hubToolbar.getPaddingTop() != wantTop) {
                hubToolbar.setPadding(hubToolbar.getPaddingLeft(), wantTop,
                        hubToolbar.getPaddingRight(), hubToolbar.getPaddingBottom());
                needsFullStyle = true;
            }
            if (hubToolbar.getBackground() != null) {
                hubToolbar.setBackground(null);
                needsFullStyle = true;
            }
            if (hubToolbar.getElevation() != 0f) hubToolbar.setElevation(0f);
            if (hubToolbar.getTranslationZ() != 0f) hubToolbar.setTranslationZ(0f);

            View hubMain = tabHolder.findViewById(ID_HUB_MAIN_CONTAINER);
            if (hubMain != null && hubMain.findViewWithTag(HUB_TOP_BLUR_TAG) == null) {
                needsFullStyle = true;
            }
            View wrap = hubToolbar.findViewById(ID_HUB_NEW_TAB_BUTTON_WRAP);
            if (wrap != null) {
                if (wrap.getVisibility() != View.GONE) {
                    wrap.setVisibility(View.GONE);
                    needsFullStyle = true;
                }
                if (wrap.getBackground() != null || wrap.getBackgroundTintList() != null) {
                    wrap.setBackgroundTintList(null);
                    wrap.setBackground(null);
                }
            }
            View sBox = hubToolbar.findViewById(ID_SEARCH_BOX);
            if (sBox != null && (!(sBox.getBackground() instanceof CouiHubPillGradientDrawable)
                    || !HUB_SEARCH_SWIPE_TAG.equals(sBox.getTag()))) {
                needsFullStyle = true;
            }
            if (needsFullStyle) {
                styleTabSwitcherColors(activity, tabHolder, isDark);
                return;
            }
        }
        // Check visible tab cards & inactive items card for freshly bound Material You tints
        View tabRv = tabHolder.findViewById(ID_TAB_LIST_RECYCLER_VIEW);
        if (tabRv instanceof ViewGroup) {
            ViewGroup rvg = (ViewGroup) tabRv;
            if (rvg.getBackground() != null) rvg.setBackground(null);
            syncHubRecyclerPadding(activity, rvg, hubToolbar, wantTop);
            int n = rvg.getChildCount();
            for (int i = 0; i < n; i++) {
                View item = rvg.getChildAt(i);
                if (item == null || item.getVisibility() != View.VISIBLE) continue;
                if (isArchivedTabsCard(item)) {
                    styleArchivedTabsCard(item, isDark);
                    continue;
                }
                View card = item.findViewById(ID_TAB_CARD_VIEW);
                if (card != null) {
                    ColorStateList cur = card.getBackgroundTintList();
                    boolean isOurs = (cur == CSL_TAB_LIGHT_UNFOCUSED || cur == CSL_TAB_LIGHT_FOCUSED
                            || cur == CSL_TAB_DARK_UNFOCUSED || cur == CSL_TAB_DARK_FOCUSED);
                    if (!isOurs) {
                        styleTabGridCardItem(item, isDark);
                    }
                }
            }
        }
        styleTabSwitcherEmptyState(activity, tabHolder, isDark);
    }

    /**
     * Sprint 2 (v9.4): Horizontal swipe on Tab Switcher's 'Search your tabs' bar switches
     * between Regular Tabs and Tab Group Management while preserving normal tap -> Tab Search.
     */
    private static void attachHubSearchBarSwipe(final View searchBox, final View tabHolder) {
        if (searchBox == null || tabHolder == null) return;
        if (HUB_SEARCH_SWIPE_TAG.equals(searchBox.getTag())) return;
        searchBox.setTag(HUB_SEARCH_SWIPE_TAG);

        final float touchSlop = Math.max(dpF(searchBox.getContext(), 8f),
                ViewConfiguration.get(searchBox.getContext()).getScaledTouchSlop());
        final float triggerPx = dpF(searchBox.getContext(), 36f);
        final float maxShiftPx = dpF(searchBox.getContext(), 22f);

        final class SwipeState {
            float downRawX;
            float downRawY;
            boolean swiping;
        }
        final SwipeState st = new SwipeState();

        View.OnTouchListener listener = new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        st.downRawX = ev.getRawX();
                        st.downRawY = ev.getRawY();
                        st.swiping = false;
                        searchBox.animate().cancel();
                        return false; // Let normal tap open Tab Search unless horizontal drag begins
                    case MotionEvent.ACTION_MOVE: {
                        float dx = ev.getRawX() - st.downRawX;
                        float dy = ev.getRawY() - st.downRawY;
                        if (!st.swiping && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.15f) {
                            st.swiping = true;
                            ViewParent p = searchBox.getParent();
                            if (p != null) p.requestDisallowInterceptTouchEvent(true);
                            v.setPressed(false);
                            searchBox.setPressed(false);
                        }
                        if (st.swiping) {
                            float damped = (float) (Math.signum(dx) * maxShiftPx
                                    * Math.tanh(Math.abs(dx) / (maxShiftPx * 2.2f)));
                            searchBox.setTranslationX(damped);
                            return true;
                        }
                        return false;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (st.swiping) {
                            float dx = ev.getRawX() - st.downRawX;
                            boolean commit = (ev.getActionMasked() == MotionEvent.ACTION_UP)
                                    && Math.abs(dx) >= triggerPx;
                            st.swiping = false;
                            searchBox.animate()
                                    .translationX(0f)
                                    .setDuration(220)
                                    .setInterpolator(new OvershootInterpolator(1.25f))
                                    .start();
                            if (commit) {
                                int dir = (dx < 0f) ? 1 : -1;
                                if (switchHubPaneBySwipe(tabHolder, dir)) {
                                    performCouiHaptic(searchBox);
                                }
                            }
                            return true; // Consume so tap-to-search does not trigger after swipe
                        }
                        return false;
                }
                return false;
            }
        };
        attachTouchListenerRecursive(searchBox, listener);
    }

    private static void attachTouchListenerRecursive(View v, View.OnTouchListener l) {
        if (v == null) return;
        v.setOnTouchListener(l);
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                attachTouchListenerRecursive(vg.getChildAt(i), l);
            }
        }
    }

    /**
     * ProGuard-proof Hub pane switcher: iterates direct children of TabLayout's SlidingTabIndicator
     * (child 0 of ID_HUB_PANE_SWITCHER), finds current selected tab via isSelected(), and clicks
     * adjacent pane (dir > 0 -> Tab Group Management, dir < 0 -> Regular Tabs).
     */
    private static boolean switchHubPaneBySwipe(View tabHolder, int dir) {
        if (tabHolder == null) return false;
        View switcher = tabHolder.findViewById(ID_HUB_PANE_SWITCHER);
        if (!(switcher instanceof ViewGroup)) return false;
        ViewGroup swGroup = (ViewGroup) switcher;
        if (swGroup.getChildCount() <= 0) return false;
        View strip = swGroup.getChildAt(0);
        if (!(strip instanceof ViewGroup)) return false;
        ViewGroup stripVg = (ViewGroup) strip;
        int n = stripVg.getChildCount();
        if (n < 2) return false;

        int curIdx = -1;
        for (int i = 0; i < n; i++) {
            View tabChild = stripVg.getChildAt(i);
            if (tabChild != null && tabChild.isSelected()) {
                curIdx = i;
                break;
            }
        }
        if (curIdx < 0) curIdx = 0;
        int targetIdx = curIdx + (dir > 0 ? 1 : -1);
        if (targetIdx < 0) targetIdx = 0;
        if (targetIdx >= n) targetIdx = n - 1;
        if (targetIdx == curIdx) {
            Log.i(TAG, "hubSearchSwipe at boundary dir=" + dir + " cur=" + curIdx + " count=" + n);
            return false;
        }
        View targetTab = stripVg.getChildAt(targetIdx);
        if (targetTab == null) return false;
        Log.i(TAG, "hubSearchSwipe dir=" + dir + " cur=" + curIdx + " -> target=" + targetIdx
                + " count=" + n + " desc=" + targetTab.getContentDescription());
        targetTab.performClick();
        return true;
    }

    /** Crisp monochrome Fluent UI icon Drawable immune to Android/Chromium ImageView tint overrides. */
    private static final class CouiFluentIconDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int iconId;
        private final int sizePx;
        private final int lightCol;
        private final int darkCol;
        private boolean isDark;

        CouiFluentIconDrawable(Context ctx, int iconId, boolean isDark, float sizeDp, int lightCol, int darkCol) {
            this.iconId = iconId;
            this.isDark = isDark;
            this.sizePx = dp(ctx, sizeDp);
            this.lightCol = lightCol;
            this.darkCol = darkCol;
            paint.setStyle(Paint.Style.FILL);
        }

        void setDarkMode(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                invalidateSelf();
            }
        }

        @Override public int getIntrinsicWidth() { return sizePx; }
        @Override public int getIntrinsicHeight() { return sizePx; }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            paint.setColor(isDark ? darkCol : lightCol);
            float sz = Math.min(sizePx, Math.min(b.width(), b.height()));
            FluentIcons.drawCentered(canvas, iconId, b.exactCenterX(), b.exactCenterY(), sz, paint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public void setTint(int tintColor) {}
        @Override public void setTintList(ColorStateList tint) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static boolean isArchivedTabsCard(View itemView) {
        if (itemView == null) return false;
        return itemView.findViewById(ID_ARCHIVED_CARD_VIEW) != null
                || itemView.getClass().getName().contains("ArchivedTabsCardView");
    }

    /**
     * Sprint 2 (v9.4): Restyles Chromium's '(N) inactive item / Unused or duplicate tabs and groups'
     * card (ArchivedTabsCardView, res/G1.xml) to authentic ColorOS 17 (COUI):
     * 20dp rounded pure #FFFFFF (Light) / #1C1C1E (Dark) card, subtle 0.75dp border,
     * crisp Fluent TABS_REGULAR + CHEVRON_RIGHT icons, and clean COUI padding & typography.
     */
    private static void styleArchivedTabsCard(View itemView, boolean isDark) {
        if (itemView == null) return;
        Context ctx = itemView.getContext();
        View card = itemView.findViewById(ID_ARCHIVED_CARD_VIEW);
        View inner = itemView.findViewById(ID_ARCHIVED_INNER);
        String wantTag = "coui_archived_styled_" + (isDark ? "d" : "l");
        boolean already = wantTag.equals(itemView.getTag())
                && (card == null || card.getBackgroundTintList() == null)
                && (inner == null || inner.getBackground() instanceof CouiHubPillGradientDrawable);
        if (already) return;
        itemView.setTag(wantTag);

        final float radiusPx = dpF(ctx, 20f);
        itemView.setBackground(null);
        itemView.setBackgroundTintList(null);

        if (card != null) {
            card.setBackgroundTintList(null);
            card.setElevation(0f);
            card.setTranslationZ(0f);
            try {
                Method setCardBg = card.getClass().getMethod("setCardBackgroundColor", int.class);
                setCardBg.invoke(card, Color.TRANSPARENT);
            } catch (Throwable ignored) {}
            try {
                Method setCardElev = card.getClass().getMethod("setCardElevation", float.class);
                setCardElev.invoke(card, 0f);
            } catch (Throwable ignored) {}
            try {
                Method setRad = card.getClass().getMethod("setRadius", float.class);
                setRad.invoke(card, radiusPx);
            } catch (Throwable ignored) {}
            card.setBackground(null);
            card.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View v, Outline outline) {
                    outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radiusPx);
                }
            });
            card.setClipToOutline(true);
            ViewGroup.LayoutParams clp = card.getLayoutParams();
            if (clp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) clp;
                int wantH = dp(ctx, 2);
                int wantV = dp(ctx, 6);
                if (mlp.leftMargin != wantH || mlp.rightMargin != wantH
                        || mlp.topMargin != wantV || mlp.bottomMargin != wantV) {
                    mlp.leftMargin = wantH;
                    mlp.rightMargin = wantH;
                    mlp.topMargin = wantV;
                    mlp.bottomMargin = wantV;
                    card.setLayoutParams(mlp);
                }
            }
        }

        View surfaceTarget = (inner != null) ? inner : card;
        if (surfaceTarget != null) {
            surfaceTarget.setBackgroundTintList(null);
            Drawable cur = surfaceTarget.getBackground();
            if (cur instanceof CouiHubPillGradientDrawable) {
                ((CouiHubPillGradientDrawable) cur).setDarkMode(isDark);
            } else {
                surfaceTarget.setBackground(new CouiHubPillGradientDrawable(
                        ctx, 20f, isDark,
                        0xFFFFFFFF, 0x0F000000,
                        0xFF1C1C1E, 0x1AFFFFFF, 0.75f));
            }
            int padH = dp(ctx, 14);
            int padV = dp(ctx, 14);
            if (surfaceTarget.getPaddingLeft() != padH || surfaceTarget.getPaddingRight() != padH
                    || surfaceTarget.getPaddingTop() != padV || surfaceTarget.getPaddingBottom() != padV) {
                surfaceTarget.setPadding(padH, padV, padH, padV);
            }
        }

        View startV = itemView.findViewById(ID_ARCHIVED_START_IMAGE);
        if (startV instanceof ImageView) {
            ImageView iv = (ImageView) startV;
            iv.clearColorFilter();
            iv.setImageTintList(null);
            Drawable d = iv.getDrawable();
            if (d instanceof CouiFluentIconDrawable) {
                ((CouiFluentIconDrawable) d).setDarkMode(isDark);
            } else {
                iv.setImageDrawable(new CouiFluentIconDrawable(
                        ctx, FluentIcons.TABS_REGULAR, isDark, 22f, 0xFF191919, 0xF0FFFFFF));
                iv.setScaleType(ImageView.ScaleType.CENTER);
            }
        }

        View titleV = itemView.findViewById(ID_ARCHIVED_TITLE);
        if (titleV instanceof TextView) {
            TextView tv = (TextView) titleV;
            tv.setTextColor(isDark ? 0xF2FFFFFF : 0xFF191919);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }

        View subV = itemView.findViewById(ID_ARCHIVED_SUBTITLE);
        if (subV instanceof TextView) {
            TextView tv = (TextView) subV;
            tv.setTextColor(isDark ? 0xFF8E8E93 : 0xFF666666);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }

        View endV = itemView.findViewById(ID_ARCHIVED_END_IMAGE);
        if (endV instanceof ImageView) {
            ImageView iv = (ImageView) endV;
            iv.clearColorFilter();
            iv.setImageTintList(null);
            Drawable d = iv.getDrawable();
            if (d instanceof CouiFluentIconDrawable) {
                ((CouiFluentIconDrawable) d).setDarkMode(isDark);
            } else {
                iv.setImageDrawable(new CouiFluentIconDrawable(
                        ctx, FluentIcons.CHEVRON_RIGHT, isDark, 18f, 0xFF8E8E93, 0xFF636366));
                iv.setScaleType(ImageView.ScaleType.CENTER);
            }
        }
    }

    /** Crisp official Microsoft Fluent UI 24dp '+' vector icon for the Tab Switcher top-left New Tab button. */
    private static final class CouiPlusIconDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int sizePx;
        private boolean isDark;

        CouiPlusIconDrawable(Context ctx, boolean isDark) {
            this.isDark = isDark;
            this.sizePx = dp(ctx, 22f);
            paint.setStyle(Paint.Style.FILL);
        }

        void setDarkMode(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                invalidateSelf();
            }
        }

        @Override public int getIntrinsicWidth() { return sizePx; }
        @Override public int getIntrinsicHeight() { return sizePx; }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            paint.setColor(isDark ? 0xE6FFFFFF : 0xFF191919);
            FluentIcons.drawCentered(canvas, FluentIcons.ADD, b.exactCenterX(), b.exactCenterY(), sizePx, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void stylePaneSwitcherChildrenRecursive(ViewGroup vg, ColorStateList iconCsl, ColorStateList indCsl) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c.getBackgroundTintList() != null && c.getBackgroundTintList() != indCsl) {
                c.setBackgroundTintList(indCsl);
            }
            if (c instanceof ImageView) {
                ImageView iv = (ImageView) c;
                iv.clearColorFilter();
                iv.setImageTintList(iconCsl);
                Drawable d = iv.getDrawable();
                if (d != null) {
                    d.setTintList(iconCsl);
                }
            } else if (c instanceof TextView) {
                ((TextView) c).setTextColor(iconCsl);
            } else if (c instanceof ViewGroup) {
                stylePaneSwitcherChildrenRecursive((ViewGroup) c, iconCsl, indCsl);
            }
        }
    }

    private static float colorLuminance(int color) {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f;
    }

    private static void styleTabGridCardItem(View itemView, boolean isDark) {
        View cardView = itemView.findViewById(ID_TAB_CARD_VIEW);
        if (cardView == null) return;
        TextView titleTv = itemView.findViewById(ID_TAB_TITLE);
        ImageView closeBtn = itemView.findViewById(ID_TAB_CLOSE_BTN);
        View thumbView = itemView.findViewById(ID_TAB_THUMBNAIL);
        View borderView = itemView.findViewById(ID_TAB_CARD_BORDER);
        View secView = itemView.findViewById(ID_TAB_CARD_SECONDARY);

        ColorStateList curTint = cardView.getBackgroundTintList();
        boolean isOurTint = (curTint == CSL_TAB_LIGHT_UNFOCUSED
                || curTint == CSL_TAB_LIGHT_FOCUSED
                || curTint == CSL_TAB_DARK_UNFOCUSED
                || curTint == CSL_TAB_DARK_FOCUSED);

        boolean isFocused;
        if (!isOurTint && curTint != null) {
            // Chromium's TabGridViewBinder just bound or updated this card's selection state!
            // In Light Mode, Chromium sets selected tab card background to dark blue (#415578, lum ~0.33 < 0.55)
            // vs unselected light grey-blue (#DCE1EC, lum ~0.88).
            // In Dark Mode, Chromium sets selected tab card background to bright accent blue (lum > 0.38)
            // vs unselected dark surface (#282A2F, lum ~0.17).
            int defCol = curTint.getDefaultColor();
            float bgLum = colorLuminance(defCol);
            if (!isDark) {
                isFocused = (bgLum < 0.55f);
            } else {
                isFocused = (bgLum > 0.38f);
            }
            cardView.setTag(isFocused ? "coui_tab_focused" : "coui_tab_unfocused");
        } else if (titleTv != null) {
            int curTextCol = titleTv.getCurrentTextColor();
            boolean isOurTextCol = (curTextCol == 0xFF191919 || curTextCol == 0xFFFFFFFF || curTextCol == 0xE6FFFFFF);
            if (!isOurTextCol) {
                // Chromium updated title text color on selection change
                float tLum = colorLuminance(curTextCol);
                isFocused = !isDark ? (tLum > 0.55f) : (tLum < 0.45f);
                cardView.setTag(isFocused ? "coui_tab_focused" : "coui_tab_unfocused");
            } else {
                isFocused = "coui_tab_focused".equals(cardView.getTag());
            }
        } else {
            isFocused = "coui_tab_focused".equals(cardView.getTag());
        }

        ColorStateList wantCardCsl = isDark
                ? (isFocused ? CSL_TAB_DARK_FOCUSED : CSL_TAB_DARK_UNFOCUSED)
                : (isFocused ? CSL_TAB_LIGHT_FOCUSED : CSL_TAB_LIGHT_UNFOCUSED);
        int wantTitleCol = isDark
                ? (isFocused ? 0xFF191919 : 0xE6FFFFFF)
                : (isFocused ? 0xFFFFFFFF : 0xFF191919);
        ColorStateList wantCloseCsl = isDark
                ? (isFocused ? CSL_CLOSE_DARK_FOCUSED : CSL_CLOSE_DARK_UNFOCUSED)
                : (isFocused ? CSL_CLOSE_LIGHT_FOCUSED : CSL_CLOSE_LIGHT_UNFOCUSED);

        if (cardView.getBackgroundTintList() != wantCardCsl) {
            cardView.setBackgroundTintList(wantCardCsl);
        }
        Drawable cbg = cardView.getBackground();
        if (cbg != null) {
            cbg.setTintList(wantCardCsl);
        }
        if (borderView != null) {
            if (borderView.getBackgroundTintList() != wantCardCsl) {
                borderView.setBackgroundTintList(wantCardCsl);
            }
            if (borderView instanceof ImageView) {
                ImageView biv = (ImageView) borderView;
                if (biv.getImageTintList() != wantCardCsl) {
                    biv.setImageTintList(wantCardCsl);
                }
            }
        }
        if (secView != null && secView.getBackgroundTintList() != wantCardCsl) {
            secView.setBackgroundTintList(wantCardCsl);
        }
        if (titleTv != null && titleTv.getCurrentTextColor() != wantTitleCol) {
            titleTv.setTextColor(wantTitleCol);
        }
        if (closeBtn != null) {
            closeBtn.clearColorFilter();
            closeBtn.setImageTintList(null);
            int wantCloseCol = wantCloseCsl.getDefaultColor();
            Drawable cd = closeBtn.getDrawable();
            if (cd instanceof FluentIcons.FluentDrawable) {
                ((FluentIcons.FluentDrawable) cd).setColor(wantCloseCol);
            } else {
                closeBtn.setImageDrawable(new FluentIcons.FluentDrawable(
                        closeBtn.getContext(), FluentIcons.DISMISS, 16.5f, wantCloseCol));
                closeBtn.setScaleType(ImageView.ScaleType.CENTER);
            }
        }
        if (thumbView != null) {
            int thumbPlaceholderCol = isDark
                    ? (isFocused ? 0xFFE3E4E7 : 0xFF262629)
                    : (isFocused ? 0xFF28282B : 0xFFF3F4F6);
            ColorStateList thumbCsl = ColorStateList.valueOf(thumbPlaceholderCol);
            thumbView.setBackgroundTintList(thumbCsl);
            // Neutralize any internal blue Paint inside TabThumbnailView when thumbnail is a placeholder
            neutralizeTabThumbnailBluePaints(thumbView, thumbPlaceholderCol);
        }
    }

    private static void neutralizeTabThumbnailBluePaints(View thumbView, int neutralCol) {
        try {
            Class<?> cls = thumbView.getClass();
            for (Field f : cls.getDeclaredFields()) {
                if (Paint.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object val = f.get(thumbView);
                    if (val instanceof Paint) {
                        Paint p = (Paint) val;
                        int c = p.getColor();
                        if (Color.alpha(c) > 0 && (Color.blue(c) > Color.red(c) + 10 || Color.blue(c) > Color.green(c) + 10)) {
                            p.setColor(neutralCol);
                            thumbView.invalidate();
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Round 16: Redesigned ColorOS 17 New Tab Page (NTP):
     * - Hides Google "G" search engine logo & Doodle container completely.
     * - Renders a horizontally centered h1-scale "Search" display heading (36sp Bold/SemiBold) above the pill.
     * - Styles NTP id/search_box to match Address Bar & Settings search capsule 1:1 (44dp height, full capsule
     *   radius, 16dp side margins, Fluent search-24-regular icon, translucent Liquid Glass surface + specular rim).
     * - Keeps the 20dp squircle shortcuts card cleanly spaced below with exact 16dp horizontal gutters.
     */
    private static boolean styleNtpColors(Activity activity, View root, boolean isDark) {
        if (activity == null || root == null) return false;
        View ntpContent = root.findViewById(ID_NTP_CONTENT);
        View ntpScroll = root.findViewById(ID_NTP_SCROLLVIEW);
        View feedRv = root.findViewById(ID_FEED_STREAM_RV);
        if (ntpContent == null && ntpScroll == null && feedRv == null) return false;

        int canvasCol = isDark ? 0xFF000000 : 0xFFF0F1F3;
        int cardCol = isDark ? 0xFF1C1C1E : 0xFFFFFFFF;
        int tileCircleCol = isDark ? 0xFF2C2C2E : 0xFFF0F1F3;
        int titleCol = isDark ? 0xF5FFFFFF : 0xFF141414;
        int hintCol = isDark ? 0x8AFFFFFF : 0xFF8C8C8C;

        // Sprint 2 (v9.4): Apply OBreeze Special / User custom Home Screen wallpaper (default: OBreeze Special)
        boolean hasWallpaper = ObreezeCustomizeEngine.applyNtpWallpaper(
                activity, root, ntpContent, ntpScroll, feedRv, ID_EDGE_TO_EDGE_BASE, isDark);

        View[] canvases = {ntpContent, ntpScroll, feedRv};
        for (View v : canvases) {
            if (v == null) continue;
            if (!hasWallpaper) {
                Drawable bg = v.getBackground();
                if (!(bg instanceof ColorDrawable) || ((ColorDrawable) bg).getColor() != canvasCol) {
                    v.setBackgroundColor(canvasCol);
                }
            }
            if (v instanceof ScrollView || v.getClass().getName().contains("RecyclerView")) {
                v.setOverScrollMode(View.OVER_SCROLL_NEVER);
                if (v instanceof ViewGroup) attachCouiOverscroll((ViewGroup) v);
            }
            if (!hasWallpaper) {
                ViewParent p = v.getParent();
                if (p instanceof View) {
                    View pv = (View) p;
                    int pid = pv.getId();
                    if (pid != android.R.id.content && pid != ID_EDGE_TO_EDGE_BASE) {
                        Drawable pbg = pv.getBackground();
                        if (pbg != null && (!(pbg instanceof ColorDrawable) || ((ColorDrawable) pbg).getColor() != canvasCol)) {
                            pv.setBackgroundColor(canvasCol);
                        }
                    }
                }
            }
        }

        // 1. Hide Google "G" Logo / Doodle container so our centered "Search" heading owns the focal space
        if (ntpContent != null) {
            View logoCont = ntpContent.findViewById(ID_NTP_LOGO_CONTAINER);
            if (logoCont != null && logoCont.getVisibility() != View.GONE) logoCont.setVisibility(View.GONE);
            View logoView = ntpContent.findViewById(ID_NTP_LOGO_VIEW);
            if (logoView != null && logoView.getVisibility() != View.GONE) logoView.setVisibility(View.GONE);
            View logoStub = ntpContent.findViewById(ID_NTP_LOGO_STUB);
            if (logoStub != null && logoStub.getVisibility() != View.GONE) logoStub.setVisibility(View.GONE);
            View customizeBtn = ntpContent.findViewById(ID_CUSTOMIZE_BUTTON);
            if (customizeBtn != null && customizeBtn.getVisibility() != View.GONE) customizeBtn.setVisibility(View.GONE);
            if (ntpContent.getPaddingTop() != 0) {
                ntpContent.setPadding(ntpContent.getPaddingLeft(), 0,
                        ntpContent.getPaddingRight(), ntpContent.getPaddingBottom());
            }
        }
        View rootCustomizeBtn = root.findViewById(ID_CUSTOMIZE_BUTTON);
        if (rootCustomizeBtn != null && rootCustomizeBtn.getVisibility() != View.GONE) {
            rootCustomizeBtn.setVisibility(View.GONE);
        }

        // 2. Inject / sync horizontally centered h1-scale "Search" display heading directly above NTP search box
        //    Round 17: Enlarged by ~40% (36sp -> 50sp) with balanced hero spacing above the 44dp search capsule.
        View searchBox = ntpContent != null ? ntpContent.findViewById(ID_SEARCH_BOX) : root.findViewById(ID_SEARCH_BOX);
        View searchBoxBg = ntpContent != null ? ntpContent.findViewById(ID_NTP_SEARCH_BOX_BG) : root.findViewById(ID_NTP_SEARCH_BOX_BG);
        View searchBoxCont = ntpContent != null ? ntpContent.findViewById(ID_NTP_SEARCH_BOX_CONTAINER) : root.findViewById(ID_NTP_SEARCH_BOX_CONTAINER);
        View searchBoxShadow = ntpContent != null ? ntpContent.findViewById(ID_NTP_SEARCH_SHADOW) : root.findViewById(ID_NTP_SEARCH_SHADOW);

        if (ntpContent instanceof LinearLayout) {
            LinearLayout ntpLinear = (LinearLayout) ntpContent;
            View existingHeading = ntpLinear.findViewWithTag(NTP_SEARCH_HEADING_TAG);
            TextView headingTv;
            int sbH = getStatusBarHeight(activity);
            int wantTopMargin = sbH + dp(activity, 52);
            int wantBotMargin = dp(activity, 26);
            if (existingHeading instanceof TextView) {
                headingTv = (TextView) existingHeading;
            } else {
                headingTv = new TextView(activity);
                headingTv.setTag(NTP_SEARCH_HEADING_TAG);
                headingTv.setText("Search");
                headingTv.setGravity(Gravity.CENTER);
                headingTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 50f);
                headingTv.setLetterSpacing(-0.02f);
                headingTv.setIncludeFontPadding(false);
                if (Build.VERSION.SDK_INT >= 28) {
                    headingTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, 650, false));
                } else {
                    headingTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                }
                // Insert directly before the search box child so it sits right above the search pill
                int insertIdx = 0;
                if (searchBox != null) {
                    View sbBranch = searchBox;
                    while (sbBranch.getParent() instanceof View && sbBranch.getParent() != ntpLinear) {
                        sbBranch = (View) sbBranch.getParent();
                    }
                    int idx = ntpLinear.indexOfChild(sbBranch);
                    if (idx >= 0) insertIdx = idx;
                }
                LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hlp.topMargin = wantTopMargin;
                hlp.bottomMargin = wantBotMargin;
                hlp.leftMargin = dp(activity, 16);
                hlp.rightMargin = dp(activity, 16);
                ntpLinear.addView(headingTv, insertIdx, hlp);
            }
            float wantTextPx = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP, 50f, activity.getResources().getDisplayMetrics());
            if (Math.abs(headingTv.getTextSize() - wantTextPx) > 1f) {
                headingTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 50f);
            }
            if (headingTv.getCurrentTextColor() != titleCol) {
                headingTv.setTextColor(titleCol);
            }
            if (hasWallpaper) {
                headingTv.setShadowLayer(dpF(activity, 4f), 0f, dpF(activity, 1.2f),
                        isDark ? 0x66000000 : 0x44FFFFFF);
            } else {
                headingTv.setShadowLayer(0f, 0f, 0f, 0);
            }
            if (headingTv.getVisibility() != View.VISIBLE) {
                headingTv.setVisibility(View.VISIBLE);
            }
            ViewGroup.LayoutParams hlp = headingTv.getLayoutParams();
            if (hlp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams hmlp = (ViewGroup.MarginLayoutParams) hlp;
                if (hmlp.topMargin != wantTopMargin || hmlp.bottomMargin != wantBotMargin) {
                    hmlp.topMargin = wantTopMargin;
                    hmlp.bottomMargin = wantBotMargin;
                    headingTv.setLayoutParams(hmlp);
                }
            }
        }

        // 3. Restyle NTP search box to unified ColorOS 17 Liquid Glass capsule (44dp, 16dp margins, Fluent search icon)
        int pillH = dp(activity, 44);
        if (searchBoxCont != null && searchBoxCont.getBackground() != null) {
            searchBoxCont.setBackground(null);
        }
        if (searchBoxShadow != null) {
            if (searchBoxShadow.getBackground() != null) searchBoxShadow.setBackground(null);
            if (searchBoxShadow.getMinimumHeight() != 0) searchBoxShadow.setMinimumHeight(0);
            if (searchBoxShadow instanceof LinearLayout) {
                ((LinearLayout) searchBoxShadow).setGravity(Gravity.CENTER_VERTICAL);
            }
            int innerPadH = dp(activity, 14);
            if (searchBoxShadow.getPaddingLeft() != innerPadH || searchBoxShadow.getPaddingRight() != innerPadH
                    || searchBoxShadow.getPaddingTop() != 0 || searchBoxShadow.getPaddingBottom() != 0) {
                searchBoxShadow.setPadding(innerPadH, 0, innerPadH, 0);
            }
            ViewGroup.LayoutParams shLp = searchBoxShadow.getLayoutParams();
            if (shLp != null) {
                boolean shDirty = (shLp.height != pillH);
                shLp.height = pillH;
                if (shLp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams shMlp = (ViewGroup.MarginLayoutParams) shLp;
                    if (shMlp.topMargin != 0 || shMlp.bottomMargin != 0) {
                        shMlp.topMargin = 0;
                        shMlp.bottomMargin = 0;
                        shDirty = true;
                    }
                }
                if (shDirty) searchBoxShadow.setLayoutParams(shLp);
            }
        }
        if (searchBoxBg != null && searchBoxBg != searchBox && searchBoxBg.getBackground() != null) {
            searchBoxBg.setBackground(null);
        }

        View pillTarget = (searchBox != null) ? searchBox : searchBoxBg;
        if (pillTarget != null) {
            if (pillTarget instanceof ViewGroup) {
                stripNtpSearchBoxChildrenBg((ViewGroup) pillTarget);
            }
            int marginH = dp(activity, 16);
            if (pillTarget.getPaddingLeft() != 0 || pillTarget.getPaddingRight() != 0
                    || pillTarget.getPaddingTop() != 0 || pillTarget.getPaddingBottom() != 0) {
                pillTarget.setPadding(0, 0, 0, 0);
            }
            if (pillTarget.getMinimumHeight() != pillH) {
                pillTarget.setMinimumHeight(pillH);
            }
            pillTarget.setElevation(0f);
            ViewGroup.LayoutParams slp = pillTarget.getLayoutParams();
            if (slp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams smlp = (ViewGroup.MarginLayoutParams) slp;
                if (smlp.height != pillH || smlp.leftMargin != marginH || smlp.rightMargin != marginH
                        || smlp.topMargin != 0) {
                    smlp.height = pillH;
                    smlp.leftMargin = marginH;
                    smlp.rightMargin = marginH;
                    smlp.topMargin = 0;
                    pillTarget.setLayoutParams(smlp);
                }
            }
            // Clear any horizontal padding on intermediate wrappers between pillTarget and ntpContent
            ViewParent wp = pillTarget.getParent();
            while (wp instanceof View && wp != ntpContent && wp != root) {
                View wv = (View) wp;
                if (wv.getPaddingLeft() != 0 || wv.getPaddingRight() != 0) {
                    wv.setPadding(0, wv.getPaddingTop(), 0, wv.getPaddingBottom());
                }
                wp = wv.getParent();
            }
            String pillTag = "coui_ntp_matte_v4_" + (isDark ? "d" : "l");
            if (!pillTag.equals(pillTarget.getTag())) {
                pillTarget.setBackground(new CouiNtpGlassPillDrawable(activity, pillTarget, isDark));
                pillTarget.setTag(pillTag);
            }
        }

        // Replace Google "G" search engine icon with Microsoft Fluent search-24-regular & hide mic/lens/plus clutter
        if (searchBox != null) {
            View engineIcon = searchBox.findViewById(ID_NTP_SEARCH_ENGINE_ICON);
            if (engineIcon instanceof ImageView) {
                ImageView iv = (ImageView) engineIcon;
                String icTag = "coui_ntp_fluent_search_" + (isDark ? "d" : "l");
                if (!icTag.equals(iv.getTag())) {
                    iv.clearColorFilter();
                    iv.setImageTintList(null);
                    iv.setScaleType(ImageView.ScaleType.CENTER);
                    iv.setImageDrawable(new CouiSearchGlassIconDrawable(activity, isDark));
                    iv.setTag(icTag);
                }
                int icSize = dp(activity, 20);
                ViewGroup.LayoutParams ilp = iv.getLayoutParams();
                if (ilp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams imlp = (ViewGroup.MarginLayoutParams) ilp;
                    boolean dirty = (imlp.width != icSize || imlp.height != icSize || imlp.getMarginEnd() != dp(activity, 10));
                    if (imlp instanceof LinearLayout.LayoutParams) {
                        LinearLayout.LayoutParams lllp = (LinearLayout.LayoutParams) imlp;
                        if (lllp.gravity != Gravity.CENTER_VERTICAL) {
                            lllp.gravity = Gravity.CENTER_VERTICAL;
                            dirty = true;
                        }
                    }
                    if (dirty) {
                        imlp.width = icSize;
                        imlp.height = icSize;
                        imlp.setMarginStart(0);
                        imlp.setMarginEnd(dp(activity, 10));
                        iv.setLayoutParams(imlp);
                    }
                }
                if (iv.getVisibility() != View.VISIBLE) iv.setVisibility(View.VISIBLE);
            }
            int[] hideNtpIds = {ID_NTP_SEARCH_PLUS_BTN, ID_NTP_SEARCH_AI_CHIP, ID_NTP_VOICE_BTN, ID_LENS_BUTTON};
            for (int hid : hideNtpIds) {
                View hv = searchBox.findViewById(hid);
                if (hv != null && hv.getVisibility() != View.GONE) {
                    hv.setVisibility(View.GONE);
                }
            }
        }

        View searchText = ntpContent != null ? ntpContent.findViewById(ID_NTP_SEARCH_BOX_TEXT) : root.findViewById(ID_NTP_SEARCH_BOX_TEXT);
        if (searchText instanceof TextView) {
            TextView tv = (TextView) searchText;
            if (tv.getCurrentHintTextColor() != hintCol) tv.setHintTextColor(hintCol);
            if (tv.getCurrentTextColor() != titleCol) tv.setTextColor(titleCol);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tv.setIncludeFontPadding(false);
            tv.setMinimumHeight(0);
            tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            if (tv.getPaddingTop() != 0 || tv.getPaddingBottom() != 0
                    || tv.getPaddingLeft() != 0 || tv.getPaddingRight() != 0) {
                tv.setPadding(0, 0, 0, 0);
            }
            ViewGroup.LayoutParams tlp = tv.getLayoutParams();
            if (tlp != null && tlp.height != pillH) {
                tlp.height = pillH;
                tv.setLayoutParams(tlp);
            }
            ViewParent tp = tv.getParent();
            if (tp instanceof View) {
                View pv = (View) tp;
                if (pv.getMinimumHeight() != 0) pv.setMinimumHeight(0);
                if (pv.getPaddingTop() != 0 || pv.getPaddingBottom() != 0) {
                    pv.setPadding(pv.getPaddingLeft(), 0, pv.getPaddingRight(), 0);
                }
                ViewGroup.LayoutParams plp = pv.getLayoutParams();
                if (plp != null && plp.height != pillH) {
                    plp.height = pillH;
                    pv.setLayoutParams(plp);
                }
            }
        }

        // 4. Most Visited shortcuts: remove large rounded card container; render each shortcut inside
        //    its own standalone 58dp floating Liquid Glass circle (matching bottom <- / ≡ buttons) with crisp logo & label.
        View mvCont = ntpContent != null ? ntpContent.findViewById(ID_NTP_MV_TILES_CONTAINER) : root.findViewById(ID_NTP_MV_TILES_CONTAINER);
        if (mvCont != null) {
            if (ntpContent instanceof ViewGroup) {
                ((ViewGroup) ntpContent).setClipChildren(false);
                ((ViewGroup) ntpContent).setClipToPadding(false);
            }
            int marginH = dp(activity, 16);
            int mvTop = dp(activity, 14);
            int mvBot = dp(activity, 8);
            ViewGroup.LayoutParams mlp = mvCont.getLayoutParams();
            if (mlp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mmlp = (ViewGroup.MarginLayoutParams) mlp;
                if (mmlp.leftMargin != marginH || mmlp.rightMargin != marginH || mmlp.topMargin != mvTop || mmlp.bottomMargin != mvBot) {
                    mmlp.leftMargin = marginH;
                    mmlp.rightMargin = marginH;
                    mmlp.topMargin = mvTop;
                    mmlp.bottomMargin = mvBot;
                    mvCont.setLayoutParams(mmlp);
                }
            }
            int padTop = dp(activity, 10);
            int padBot = dp(activity, 10);
            if (mvCont.getPaddingLeft() != 0 || mvCont.getPaddingRight() != 0
                    || mvCont.getPaddingTop() != padTop || mvCont.getPaddingBottom() != padBot) {
                mvCont.setPadding(0, padTop, 0, padBot);
            }
            if (mvCont.getBackground() != null) {
                mvCont.setBackground(null);
            }
            mvCont.setElevation(0f);
            if (mvCont instanceof HorizontalScrollView) {
                HorizontalScrollView hsv = (HorizontalScrollView) mvCont;
                if (!hsv.isFillViewport()) hsv.setFillViewport(true);
                hsv.setHorizontalScrollBarEnabled(false);
                hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            }
            if (mvCont instanceof ViewGroup) {
                ViewGroup mvGroup = (ViewGroup) mvCont;
                mvGroup.setClipChildren(false);
                mvGroup.setClipToPadding(false);
                View tilesLayout = mvCont.findViewById(ID_NTP_MV_TILES_LAYOUT);
                if (tilesLayout instanceof ViewGroup) {
                    styleNtpShortcutsRow(activity, (ViewGroup) tilesLayout, isDark, titleCol);
                } else {
                    styleNtpTilesRecursive(mvGroup, activity, isDark, tileCircleCol, titleCol);
                }
            }
        }
        // 5. Homescreen Magic Stack cards ("Safety Check" + siblings): restyle to authentic COUI ColorOS 17
        //    neutral surface (#FFFFFF Light / #1C1C1E Dark + 1px hairline + 24dp squircle), Microsoft Fluent
        //    shield-checkmark-24-regular icon inside neutral rounded tile, and COUI neutral capsule CTA button.
        styleNtpMagicStackCards(activity, ntpContent != null ? ntpContent : root, isDark, hasWallpaper);

        boolean ntpVisible = (ntpContent != null && ntpContent.isShown())
                || (ntpScroll != null && ntpScroll.isShown())
                || (feedRv != null && feedRv.isShown());
        return hasWallpaper && ntpVisible;
    }

    private static volatile int sIdHomeModulesRv = 0;
    private static volatile int sIdMsHeader = 0;
    private static volatile int sIdMsIcon = 0;
    private static volatile int sIdMsTitle = 0;
    private static volatile int sIdMsSummary = 0;
    private static volatile int sIdMsButton = 0;
    private static volatile Method sRoundedImgSetFillColor = null;
    private static volatile boolean sRoundedImgReflectDone = false;

    private static void ensureMagicStackIds(Context ctx) {
        if (sIdHomeModulesRv != 0 || ctx == null) return;
        String pkg = ctx.getPackageName();
        android.content.res.Resources res = ctx.getResources();
        sIdHomeModulesRv = res.getIdentifier("home_modules_recycler_view", "id", pkg);
        sIdMsHeader = res.getIdentifier("header", "id", pkg);
        sIdMsIcon = res.getIdentifier("icon", "id", pkg);
        sIdMsTitle = res.getIdentifier("title", "id", pkg);
        sIdMsSummary = res.getIdentifier("summary", "id", pkg);
        sIdMsButton = res.getIdentifier("button", "id", pkg);
    }

    private static ViewGroup findHomeModulesRecyclerView(View scope) {
        if (scope == null) return null;
        if (sIdHomeModulesRv != 0) {
            View v = scope.findViewById(sIdHomeModulesRv);
            if (v instanceof ViewGroup) return (ViewGroup) v;
        }
        if (scope instanceof ViewGroup) {
            if (scope.getClass().getName().endsWith("HomeModulesRecyclerView")) {
                return (ViewGroup) scope;
            }
            ViewGroup vg = (ViewGroup) scope;
            for (int i = 0; i < vg.getChildCount(); i++) {
                ViewGroup found = findHomeModulesRecyclerView(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void styleNtpMagicStackCards(final Activity activity, View scope, final boolean isDark, final boolean hasWallpaper) {
        if (activity == null || scope == null) return;
        ensureMagicStackIds(activity);
        final ViewGroup rv = findHomeModulesRecyclerView(scope);
        if (rv == null) return;

        if (rv.getBackground() != null) rv.setBackground(null);
        rv.setClipToPadding(false);
        rv.setClipChildren(false);
        rv.setOverScrollMode(View.OVER_SCROLL_NEVER);

        for (int i = 0; i < rv.getChildCount(); i++) {
            styleMagicStackCard(activity, rv.getChildAt(i), isDark, hasWallpaper);
        }

        // Keep newly bound / recycled Magic Stack cards 100% COUI-styled on attach (zero polling!)
        final String listenerTag = "coui_ms_hl_" + (isDark ? "d" : "l") + (hasWallpaper ? "w" : "s");
        if (!listenerTag.equals(rv.getTag(0x52455332))) {
            rv.setTag(0x52455332, listenerTag);
            rv.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, final View child) {
                    if (child == null) return;
                    styleMagicStackCard(activity, child, isDark, hasWallpaper);
                    child.post(new Runnable() {
                        @Override
                        public void run() {
                            styleMagicStackCard(activity, child, isDark, hasWallpaper);
                        }
                    });
                }
                @Override
                public void onChildViewRemoved(View parent, View child) {}
            });
        }
    }

    private static void clearRoundedCornerImageFill(ImageView iv) {
        if (iv == null) return;
        if (!sRoundedImgReflectDone) {
            sRoundedImgReflectDone = true;
            try {
                Class<?> cur = iv.getClass();
                while (cur != null && cur != ImageView.class) {
                    for (Method m : cur.getDeclaredMethods()) {
                        if ("setRoundedFillColor".equals(m.getName()) && m.getParameterTypes().length == 1
                                && m.getParameterTypes()[0] == int.class) {
                            m.setAccessible(true);
                            sRoundedImgSetFillColor = m;
                            break;
                        }
                    }
                    if (sRoundedImgSetFillColor != null) break;
                    cur = cur.getSuperclass();
                }
            } catch (Throwable ignored) {}
        }
        if (sRoundedImgSetFillColor != null && sRoundedImgSetFillColor.getDeclaringClass().isInstance(iv)) {
            try {
                sRoundedImgSetFillColor.invoke(iv, Integer.valueOf(Color.TRANSPARENT));
            } catch (Throwable ignored) {}
        }
    }

    private static void styleMagicStackCard(Activity activity, View card, boolean isDark, boolean hasWallpaper) {
        if (card == null) return;
        ensureMagicStackIds(activity);
        String styleKey = "coui_ms_card_" + (isDark ? "d" : "l") + (hasWallpaper ? "w" : "s");

        // 1. Card container: authentic COUI ColorOS 17 squircle surface (#FFFFFF / #1C1C1E + 1px hairline + 24dp radius)
        card.setElevation(0f);
        card.setBackgroundTintList(null);
        if (!(card.getBackground() instanceof CouiMagicStackCardDrawable) || !styleKey.equals(card.getTag(0x52455333))) {
            card.setBackground(new CouiMagicStackCardDrawable(activity, isDark, hasWallpaper));
            final float cardRadiusPx = dpF(activity, 24f);
            card.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    if (view.getWidth() > 0 && view.getHeight() > 0) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cardRadiusPx);
                    }
                }
            });
            card.setClipToOutline(true);
        }

        String clsName = card.getClass().getName();
        boolean isSafetyCard = clsName.contains("SafetyHub");

        // 2. Eyebrow header ("Safety Check" / sibling module headers)
        View headerV = (sIdMsHeader != 0) ? card.findViewById(sIdMsHeader) : null;
        if (headerV instanceof TextView) {
            TextView htv = (TextView) headerV;
            CharSequence ht = htv.getText();
            if (ht != null && ht.toString().toLowerCase(java.util.Locale.US).contains("safety")) {
                isSafetyCard = true;
            }
            htv.setTextColor(isDark ? 0xFF8E8E93 : 0xFF7F7F7F);
            htv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            htv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        }

        // 3. Title & Summary hierarchy
        View titleV = (sIdMsTitle != 0) ? card.findViewById(sIdMsTitle) : null;
        if (titleV instanceof TextView) {
            TextView ttv = (TextView) titleV;
            CharSequence tt = ttv.getText();
            if (tt != null && (tt.toString().toLowerCase(java.util.Locale.US).contains("safe browsing")
                    || tt.toString().toLowerCase(java.util.Locale.US).contains("safety")
                    || tt.toString().toLowerCase(java.util.Locale.US).contains("password"))) {
                isSafetyCard = true;
            }
            ttv.setTextColor(isDark ? 0xF5FFFFFF : 0xFF191919);
            ttv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            ttv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f);
        }
        View summaryV = (sIdMsSummary != 0) ? card.findViewById(sIdMsSummary) : null;
        if (summaryV instanceof TextView) {
            TextView stv = (TextView) summaryV;
            stv.setTextColor(isDark ? 0xFF98989D : 0xFF7F7F7F);
            stv.setSingleLine(false);
            stv.setMaxLines(2);
            stv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        }

        // 4. Shield / module icon tile: replace stock Chrome Material blue box + blue outline shield with
        //    COUI neutral rounded tile (#F0F1F3 Light / #2C2C2E Dark) + Microsoft Fluent shield-checkmark-24-regular
        View iconV = (sIdMsIcon != 0) ? card.findViewById(sIdMsIcon) : null;
        if (iconV instanceof ImageView) {
            ImageView iv = (ImageView) iconV;
            if (isSafetyCard) {
                clearRoundedCornerImageFill(iv);
                iv.setBackgroundTintList(null);
                iv.setImageTintList(null);
                iv.clearColorFilter();
                iv.setBackground(new CouiMagicStackIconTileDrawable(activity, isDark));
                iv.setPadding(0, 0, 0, 0);
                iv.setScaleType(ImageView.ScaleType.CENTER);
                int iconColor = isDark ? 0xF2FFFFFF : 0xFF191919;
                iv.setImageDrawable(new FluentIcons.FluentDrawable(activity, FluentIcons.SHIELD_CHECKMARK, 28f, iconColor));
            } else {
                // On sibling Magic Stack cards, strip Material light-blue tint boxes cleanly while keeping favicons/thumbs
                ColorStateList bgTint = iv.getBackgroundTintList();
                if (bgTint != null) {
                    int c = bgTint.getDefaultColor();
                    if (Color.blue(c) > Color.red(c) + 8) {
                        clearRoundedCornerImageFill(iv);
                        iv.setBackgroundTintList(null);
                        iv.setBackground(new CouiMagicStackIconTileDrawable(activity, isDark));
                    }
                }
                ColorStateList imgTint = iv.getImageTintList();
                if (imgTint != null) {
                    int c = imgTint.getDefaultColor();
                    if (Color.blue(c) > Color.red(c) + 20) {
                        iv.setImageTintList(ColorStateList.valueOf(isDark ? 0xF2FFFFFF : 0xFF191919));
                    }
                }
            }
        }

        // 5. CTA button ("Go to settings" and any sibling card buttons): restyle from Chrome Material blue
        //    to authentic COUI neutral capsule button (0 Material blue, full height/2f capsule, crisp press state)
        if (card instanceof ViewGroup) {
            styleMagicStackButtonsRecursive(activity, (ViewGroup) card, isDark);
        }
        card.setTag(0x52455333, styleKey);
    }

    private static void styleMagicStackButtonsRecursive(Activity activity, ViewGroup vg, boolean isDark) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c instanceof Button) {
                Button btn = (Button) c;
                btn.setBackgroundTintList(null);
                btn.setStateListAnimator(null);
                btn.setElevation(0f);
                btn.setAllCaps(false);
                btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                btn.setTextColor(isDark ? 0xF5FFFFFF : 0xFF191919);
                btn.setBackground(new CouiMagicStackCapsuleButtonDrawable(activity, isDark));
                int ph = dp(activity, 22);
                int pv = dp(activity, 10);
                btn.setPadding(ph, pv, ph, pv);
                btn.setMinHeight(dp(activity, 42));
                btn.setMinimumHeight(dp(activity, 42));
            } else if (c instanceof ViewGroup) {
                styleMagicStackButtonsRecursive(activity, (ViewGroup) c, isDark);
            }
        }
    }

    /** Authentic ColorOS 17 COUI 24dp squircle card surface for Homescreen Magic Stack modules. */
    private static final class CouiMagicStackCardDrawable extends Drawable {
        private final float radiusPx;
        private final boolean isDark;
        private final boolean hasWallpaper;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        CouiMagicStackCardDrawable(Context ctx, boolean isDark, boolean hasWallpaper) {
            this.radiusPx = dpF(ctx, 24f);
            this.isDark = isDark;
            this.hasWallpaper = hasWallpaper;
            fillPaint.setStyle(Paint.Style.FILL);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.0f);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            rf.set(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
            int fill = hasWallpaper
                    ? (isDark ? 0xCC1C1C1E : 0xE6FFFFFF)
                    : (isDark ? 0xFF1C1C1E : 0xFFFFFFFF);
            fillPaint.setColor(fill);
            canvas.drawRoundRect(rf, radiusPx, radiusPx, fillPaint);
            borderPaint.setColor(isDark ? 0x22FFFFFF : 0x14000000);
            canvas.drawRoundRect(rf, Math.max(0f, radiusPx - 0.5f), Math.max(0f, radiusPx - 0.5f), borderPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Authentic ColorOS 17 neutral rounded icon tile (#F0F1F3 Light / #2C2C2E Dark + 1px hairline). */
    private static final class CouiMagicStackIconTileDrawable extends Drawable {
        private final float radiusPx;
        private final boolean isDark;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        CouiMagicStackIconTileDrawable(Context ctx, boolean isDark) {
            this.radiusPx = dpF(ctx, 16f);
            this.isDark = isDark;
            fillPaint.setStyle(Paint.Style.FILL);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.0f);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            rf.set(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
            fillPaint.setColor(isDark ? 0xFF2C2C2E : 0xFFF0F1F3);
            canvas.drawRoundRect(rf, radiusPx, radiusPx, fillPaint);
            borderPaint.setColor(isDark ? 0x1AFFFFFF : 0x10000000);
            canvas.drawRoundRect(rf, Math.max(0f, radiusPx - 0.5f), Math.max(0f, radiusPx - 0.5f), borderPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Authentic ColorOS 17 neutral capsule CTA button (zero Material blue, exact height/2f pill + press tint). */
    private static final class CouiMagicStackCapsuleButtonDrawable extends Drawable {
        private final boolean isDark;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private boolean pressed = false;

        CouiMagicStackCapsuleButtonDrawable(Context ctx, boolean isDark) {
            this.isDark = isDark;
            fillPaint.setStyle(Paint.Style.FILL);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.0f);
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean now = false;
            if (state != null) {
                for (int s : state) {
                    if (s == android.R.attr.state_pressed) {
                        now = true;
                        break;
                    }
                }
            }
            if (now != pressed) {
                pressed = now;
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;
            float r = h * 0.5f;
            rf.set(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
            int fill;
            if (isDark) {
                fill = pressed ? 0xFF3A3A3C : 0xFF2C2C2E;
            } else {
                fill = pressed ? 0xFFE2E4E8 : 0xFFF0F1F3;
            }
            fillPaint.setColor(fill);
            canvas.drawRoundRect(rf, r, r, fillPaint);
            borderPaint.setColor(isDark ? 0x22FFFFFF : 0x14000000);
            canvas.drawRoundRect(rf, Math.max(0f, r - 0.5f), Math.max(0f, r - 0.5f), borderPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Native COUI ColorOS 17 capsule drawable for the NTP Search Pill:
     * Clean matte neutral surface (#242426 Dark / #FFFFFF Light) + ultra-thin 1px hairline border,
     * matching the bottom floating navigation bar 1:1 with zero glossy bevel or specular glass rim.
     * When a user custom wallpaper is active, softly frosts over the refracted wallpaper cleanly.
     */
    private static final class CouiNtpGlassPillDrawable extends Drawable {
        private final Context ctx;
        private final WeakReference<View> hostRef;
        private final boolean isDark;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        CouiNtpGlassPillDrawable(Context ctx, View host, boolean isDark) {
            this.ctx = ctx;
            this.hostRef = new WeakReference<>(host);
            this.isDark = isDark;
            fillPaint.setStyle(Paint.Style.FILL);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.0f);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;
            float r = h * 0.5f;
            rf.set(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);

            View host = hostRef.get();
            boolean refracted = CouiLiquidGlassShader.drawRefractedWallpaperGlass(canvas, host, rf, r, isDark);
            fillPaint.setColor(refracted
                    ? (isDark ? 0xB8202024 : 0xD4FFFFFF)
                    : (isDark ? 0xFF242426 : 0xFFFFFFFF));
            canvas.drawRoundRect(rf, r, r, fillPaint);

            borderPaint.setShader(null);
            borderPaint.setStrokeWidth(1.0f);
            borderPaint.setColor(isDark ? 0x1FFFFFFF : 0x14000000);
            canvas.drawRoundRect(rf, Math.max(0f, r - 0.5f), Math.max(0f, r - 0.5f), borderPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void stripNtpSearchBoxChildrenBg(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            Drawable bg = c.getBackground();
            if (bg != null && !(bg instanceof RippleDrawable)) {
                c.setBackground(null);
            }
            if (c instanceof ViewGroup) {
                stripNtpSearchBoxChildrenBg((ViewGroup) c);
            }
        }
    }

    private static void tintNtpSearchIcons(ViewGroup vg, int tint) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c instanceof ImageView) {
                ((ImageView) c).setColorFilter(tint, PorterDuff.Mode.SRC_IN);
            } else if (c instanceof ViewGroup) {
                tintNtpSearchIcons((ViewGroup) c, tint);
            }
        }
    }

    /**
     * Native COUI ColorOS 17 58dp matte circle drawable for NTP shortcut tiles
     * (1:1 visual parity with bottom <- / ≡ buttons: matte #242426 dark / #FFFFFF light
     * + ultra-thin 1px hairline border, zero fake glossy bevel or specular glass rim).
     */
    private static final class CouiNtpGlassCircleDrawable extends Drawable {
        private final Context ctx;
        private final WeakReference<View> hostRef;
        private final boolean isDark;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        CouiNtpGlassCircleDrawable(Context ctx, View host, boolean isDark) {
            this.ctx = ctx;
            this.hostRef = new WeakReference<>(host);
            this.isDark = isDark;
            fillPaint.setStyle(Paint.Style.FILL);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.0f);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;
            float r = Math.min(w, h) * 0.5f;
            rf.set(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);

            View host = hostRef.get();
            boolean refracted = CouiLiquidGlassShader.drawRefractedWallpaperGlass(canvas, host, rf, r, isDark);
            fillPaint.setColor(refracted
                    ? (isDark ? 0xB8202024 : 0xD4FFFFFF)
                    : (isDark ? 0xFF242426 : 0xFFFFFFFF));
            canvas.drawRoundRect(rf, r, r, fillPaint);

            borderPaint.setShader(null);
            borderPaint.setStrokeWidth(1.0f);
            borderPaint.setColor(isDark ? 0x1FFFFFFF : 0x14000000);
            canvas.drawRoundRect(rf, Math.max(0f, r - 0.5f), Math.max(0f, r - 0.5f), borderPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void styleNtpShortcutsRow(Activity activity, ViewGroup tilesLayout, boolean isDark, int titleCol) {
        if (tilesLayout.getBackground() != null) {
            tilesLayout.setBackground(null);
        }
        tilesLayout.setClipChildren(false);
        tilesLayout.setClipToPadding(false);
        if (tilesLayout.getPaddingLeft() != 0 || tilesLayout.getPaddingRight() != 0
                || tilesLayout.getPaddingTop() != 0 || tilesLayout.getPaddingBottom() != 0) {
            tilesLayout.setPadding(0, 0, 0, 0);
        }
        int visibleTiles = 0;
        for (int i = 0; i < tilesLayout.getChildCount(); i++) {
            View child = tilesLayout.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE) visibleTiles++;
        }
        if (tilesLayout instanceof LinearLayout) {
            LinearLayout ll = (LinearLayout) tilesLayout;
            int wantGravity = (visibleTiles <= 4) ? Gravity.CENTER_HORIZONTAL : Gravity.START;
            if ((ll.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK) != wantGravity) {
                ll.setGravity(wantGravity);
            }
        }
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int screenW = dm.widthPixels;
        ViewParent mvP = tilesLayout.getParent();
        int measuredRowW = (mvP instanceof View)
                ? (((View) mvP).getWidth() - ((View) mvP).getPaddingLeft() - ((View) mvP).getPaddingRight())
                : 0;
        int availW = (measuredRowW > dp(activity, 200))
                ? measuredRowW
                : Math.max(dp(activity, 280), screenW - dp(activity, 32));
        int tileW = (visibleTiles >= 1 && visibleTiles <= 4)
                ? (availW / 4)
                : dp(activity, 84);
        int tileMinH = dp(activity, 98);
        int tileGap = (visibleTiles > 4) ? dp(activity, 4) : 0;

        for (int i = 0; i < tilesLayout.getChildCount(); i++) {
            View tile = tilesLayout.getChildAt(i);
            if (tile.getVisibility() != View.VISIBLE) continue;
            if (tile.getBackground() != null) {
                tile.setBackground(null);
            }
            if (tile.getPaddingLeft() != 0 || tile.getPaddingRight() != 0
                    || tile.getPaddingTop() != 0 || tile.getPaddingBottom() != 0) {
                tile.setPadding(0, 0, 0, 0);
            }
            if (tile.getMinimumHeight() != tileMinH) {
                tile.setMinimumHeight(tileMinH);
            }
            if (tile instanceof ViewGroup) {
                ViewGroup tvg = (ViewGroup) tile;
                tvg.setClipChildren(false);
                tvg.setClipToPadding(false);
                ViewGroup.LayoutParams tlp = tile.getLayoutParams();
                if (tlp != null) {
                    boolean dirty = (tlp.width != tileW || tlp.height != ViewGroup.LayoutParams.WRAP_CONTENT);
                    tlp.width = tileW;
                    tlp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    if (tlp instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) tlp;
                        int wantRight = (i < tilesLayout.getChildCount() - 1) ? tileGap : 0;
                        if (mlp.leftMargin != 0 || mlp.rightMargin != wantRight
                                || mlp.topMargin != 0 || mlp.bottomMargin != 0) {
                            mlp.leftMargin = 0;
                            mlp.rightMargin = wantRight;
                            mlp.topMargin = 0;
                            mlp.bottomMargin = 0;
                            dirty = true;
                        }
                    }
                    if (dirty) tile.setLayoutParams(tlp);
                }
                styleNtpSingleTile(tvg, activity, isDark, titleCol);
            }
        }
    }

    private static void styleNtpSingleTile(ViewGroup tile, Context ctx, boolean isDark, int titleCol) {
        final int circlePx = dp(ctx, 58);
        final int circleTop = dp(ctx, 6);
        final int iconPx = dp(ctx, 28);
        final int iconTop = circleTop + (circlePx - iconPx) / 2;
        final int titleTop = circleTop + circlePx + dp(ctx, 10);
        final String circleTag = "coui_ntp_matte_circle_v4_" + (isDark ? "d" : "l");

        View iconBg = tile.findViewById(ID_NTP_TILE_ICON_BG);
        if (iconBg != null) {
            ViewGroup.LayoutParams blp = iconBg.getLayoutParams();
            if (blp != null) {
                boolean dirty = (blp.width != circlePx || blp.height != circlePx);
                blp.width = circlePx;
                blp.height = circlePx;
                if (blp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) blp;
                    if (flp.gravity != (Gravity.TOP | Gravity.CENTER_HORIZONTAL)
                            || flp.topMargin != circleTop || flp.leftMargin != 0 || flp.rightMargin != 0) {
                        flp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                        flp.topMargin = circleTop;
                        flp.leftMargin = 0;
                        flp.rightMargin = 0;
                        dirty = true;
                    }
                } else if (blp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) blp;
                    if (mlp.topMargin != circleTop) {
                        mlp.topMargin = circleTop;
                        dirty = true;
                    }
                }
                if (dirty) iconBg.setLayoutParams(blp);
            }
            if (!circleTag.equals(iconBg.getTag())) {
                iconBg.setBackground(new CouiNtpGlassCircleDrawable(ctx, iconBg, isDark));
                if (iconBg instanceof ImageView) {
                    ((ImageView) iconBg).setImageDrawable(null);
                }
                iconBg.setElevation(dpF(ctx, 6f));
                if (Build.VERSION.SDK_INT >= 28) {
                    iconBg.setOutlineSpotShadowColor(isDark ? 0x48000000 : 0x1E000000);
                    iconBg.setOutlineAmbientShadowColor(isDark ? 0x24000000 : 0x0C000000);
                }
                iconBg.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        int d = Math.min(view.getWidth(), view.getHeight());
                        if (d > 0) {
                            outline.setOval(0, 0, d, d);
                            outline.setAlpha(1.0f);
                        }
                    }
                });
                iconBg.setClipToOutline(false);
                iconBg.setTag(circleTag);
            }
        }

        View iconV = tile.findViewById(ID_NTP_TILE_ICON);
        if (iconV != null) {
            ViewGroup.LayoutParams ilp = iconV.getLayoutParams();
            if (ilp != null) {
                boolean dirty = (ilp.width != iconPx || ilp.height != iconPx);
                ilp.width = iconPx;
                ilp.height = iconPx;
                if (ilp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) ilp;
                    if (flp.gravity != (Gravity.TOP | Gravity.CENTER_HORIZONTAL)
                            || flp.topMargin != iconTop || flp.leftMargin != 0 || flp.rightMargin != 0) {
                        flp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                        flp.topMargin = iconTop;
                        flp.leftMargin = 0;
                        flp.rightMargin = 0;
                        dirty = true;
                    }
                } else if (ilp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) ilp;
                    if (mlp.topMargin != iconTop) {
                        mlp.topMargin = iconTop;
                        dirty = true;
                    }
                }
                if (dirty) iconV.setLayoutParams(ilp);
            }
            // Sit cleanly above iconBg's 10dp elevation without casting a second shadow
            iconV.setElevation(dpF(ctx, 11f));
            iconV.setOutlineProvider(null);
            if (iconV instanceof ImageView) {
                ImageView iv = (ImageView) iconV;
                if (iv.getScaleType() != ImageView.ScaleType.FIT_CENTER) {
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                }
            }
        }

        View hlV = tile.findViewById(ID_NTP_TILE_HIGHLIGHT);
        if (hlV != null) {
            ViewGroup.LayoutParams hlp = hlV.getLayoutParams();
            if (hlp != null) {
                boolean dirty = (hlp.width != circlePx || hlp.height != circlePx);
                hlp.width = circlePx;
                hlp.height = circlePx;
                if (hlp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) hlp;
                    if (flp.gravity != (Gravity.TOP | Gravity.CENTER_HORIZONTAL)
                            || flp.topMargin != circleTop || flp.leftMargin != 0 || flp.rightMargin != 0) {
                        flp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                        flp.topMargin = circleTop;
                        flp.leftMargin = 0;
                        flp.rightMargin = 0;
                        dirty = true;
                    }
                }
                if (dirty) hlV.setLayoutParams(hlp);
            }
            hlV.setElevation(dpF(ctx, 11.5f));
            hlV.setOutlineProvider(null);
            String hlTag = "coui_ntp_tile_hl_" + (isDark ? "d" : "l");
            if (!hlTag.equals(hlV.getTag())) {
                GradientDrawable mask = new GradientDrawable();
                mask.setShape(GradientDrawable.OVAL);
                mask.setColor(Color.WHITE);
                RippleDrawable rip = new RippleDrawable(
                        ColorStateList.valueOf(isDark ? 0x24FFFFFF : 0x14000000), null, mask);
                hlV.setBackground(rip);
                hlV.setTag(hlTag);
            }
        }

        View textCont = tile.findViewById(ID_NTP_TILE_TEXT_CONTAINER);
        if (textCont != null) {
            ViewGroup.LayoutParams clp = textCont.getLayoutParams();
            if (clp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams cmlp = (ViewGroup.MarginLayoutParams) clp;
                int wantBot = dp(ctx, 4);
                if (cmlp.topMargin != titleTop || cmlp.bottomMargin != wantBot) {
                    cmlp.topMargin = titleTop;
                    cmlp.bottomMargin = wantBot;
                    textCont.setLayoutParams(cmlp);
                }
            }
            if (textCont.getPaddingTop() != 0 || textCont.getPaddingBottom() != 0) {
                textCont.setPadding(textCont.getPaddingLeft(), 0, textCont.getPaddingRight(), 0);
            }
        }

        View titleV = tile.findViewById(ID_NTP_TILE_TITLE);
        if (titleV instanceof TextView) {
            TextView tv = (TextView) titleV;
            if (tv.getCurrentTextColor() != titleCol) {
                tv.setTextColor(titleCol);
            }
            boolean hasWp = ObreezeCustomizeEngine.getSavedWallpaperMode(ctx) != ObreezeCustomizeEngine.MODE_DEFAULT;
            if (hasWp) {
                tv.setShadowLayer(dpF(ctx, 2.5f), 0f, dpF(ctx, 0.8f),
                        isDark ? 0x70000000 : 0x55FFFFFF);
            } else {
                tv.setShadowLayer(0f, 0f, 0f, 0);
            }
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tv.setIncludeFontPadding(false);
            tv.setGravity(Gravity.CENTER_HORIZONTAL);
            tv.setSingleLine(true);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            int padH = dp(ctx, 3);
            if (tv.getPaddingLeft() != padH || tv.getPaddingRight() != padH
                    || tv.getPaddingTop() != 0 || tv.getPaddingBottom() != 0) {
                tv.setPadding(padH, 0, padH, 0);
            }
            ViewGroup.LayoutParams tlp = tv.getLayoutParams();
            if (textCont != null && tv.getParent() == textCont) {
                if (tlp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) tlp;
                    if (mlp.topMargin != 0 || mlp.bottomMargin != 0) {
                        mlp.topMargin = 0;
                        mlp.bottomMargin = 0;
                        tv.setLayoutParams(mlp);
                    }
                }
            } else if (tlp instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) tlp;
                if (flp.topMargin != titleTop || flp.gravity != (Gravity.TOP | Gravity.CENTER_HORIZONTAL)
                        || flp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                    flp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    flp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                    flp.topMargin = titleTop;
                    flp.leftMargin = 0;
                    flp.rightMargin = 0;
                    tv.setLayoutParams(flp);
                }
            } else if (tlp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) tlp;
                if (mlp.topMargin != titleTop) {
                    mlp.topMargin = titleTop;
                    tv.setLayoutParams(mlp);
                }
            }
        }
    }

    private static void styleNtpTilesRecursive(ViewGroup vg, Context ctx, boolean isDark, int circleCol, int titleCol) {
        if (vg.findViewById(ID_NTP_TILE_ICON_BG) != null && vg.findViewById(ID_NTP_TILE_TITLE) != null
                && vg.getId() != ID_NTP_MV_TILES_CONTAINER && vg.getId() != ID_NTP_MV_TILES_LAYOUT) {
            styleNtpSingleTile(vg, ctx, isDark, titleCol);
            return;
        }
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c instanceof ViewGroup) {
                styleNtpTilesRecursive((ViewGroup) c, ctx, isDark, circleCol, titleCol);
            }
        }
    }

    /** Enforces crisp Light/Dark status bar icon contrast + transparent status bar on every frame/navigation. */
    private static void enforceBrowserStatusBarAppearance(Activity activity, boolean isDark, boolean isFullscreen) {
        if (activity == null || isFullscreen) return;
        Window w = activity.getWindow();
        if (w == null) return;
        if (w.getStatusBarColor() != Color.TRANSPARENT) {
            w.setStatusBarColor(Color.TRANSPARENT);
        }
        clearEdgeToEdgePaints(activity);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController wic = w.getInsetsController();
            if (wic != null) {
                int flag = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
                int want = isDark ? 0 : flag;
                if ((wic.getSystemBarsAppearance() & flag) != want) {
                    wic.setSystemBarsAppearance(want, flag);
                }
            }
        }
    }

    /** Ensures no white-on-white or dark-on-dark UrlEmphasisColorSpan ever renders inside url_bar,
     *  matching ColorOS Settings muted gray inactive vs crisp black/white active typography. */
    private static void enforceUrlBarSpanContrast(TextView tv, boolean isDark, boolean focused) {
        CharSequence cs = tv.getText();
        if (!(cs instanceof Spannable) || cs.length() == 0) return;
        Spannable sp = (Spannable) cs;
        ForegroundColorSpan[] spans = sp.getSpans(0, sp.length(), ForegroundColorSpan.class);
        if (spans == null || spans.length == 0) return;
        int primaryCol = focused
                ? (isDark ? 0xFFFFFFFF : 0xFF000000)
                : (isDark ? 0x99FFFFFF : 0x8A000000);
        int secondaryCol = focused
                ? (isDark ? 0xCCFFFFFF : 0xCC000000)
                : (isDark ? 0x66FFFFFF : 0x5C000000);
        for (ForegroundColorSpan s : spans) {
            int col = s.getForegroundColor();
            int alpha = Color.alpha(col);
            int replacement = (alpha >= 210) ? primaryCol : secondaryCol;
            if (col != replacement) {
                int start = sp.getSpanStart(s);
                int end = sp.getSpanEnd(s);
                int flags = sp.getSpanFlags(s);
                if (start >= 0 && end > start) {
                    sp.removeSpan(s);
                    sp.setSpan(new ForegroundColorSpan(replacement), start, end, flags);
                }
            }
        }
    }

    private static boolean sRustInitLogged = false;

    private static void warmRustBridgeOnIdle() {
        if (sRustInitLogged) return;
        sRustInitLogged = true;
        try {
            android.os.Looper.myQueue().addIdleHandler(new android.os.MessageQueue.IdleHandler() {
                @Override
                public boolean queueIdle() {
                    Thread t = new Thread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                Log.i(TAG, "RustCore=" + ObreezeRustBridge.getEngineVersion()
                                        + " native=" + ObreezeRustBridge.isNativeActive());
                            } catch (Throwable ignored) {}
                        }
                    }, "OBreezeRustWarm");
                    t.setDaemon(true);
                    t.start();
                    return false;
                }
            });
        } catch (Throwable ignored) {}
    }

    /** Hooked into ChromeTabbedActivity.onResume(). */
    public static void attachToBrowser(final Activity activity) {
        if (activity == null) return;
        try {
            if (!sRustInitLogged) {
                warmRustBridgeOnIdle();
            }
            Window w = activity.getWindow();
            if (w != null) {
                boolean dark = isDarkMode(activity);
                w.setNavigationBarColor(Color.TRANSPARENT);
                // Round 11: fully transparent status bar — the frosted glass header + SurfaceControl blur
                // now extend edge-to-edge from y = 0 (see onEdgeToEdgePadding / extraTopControlsHeight).
                w.setStatusBarColor(Color.TRANSPARENT);
                if (Build.VERSION.SDK_INT >= 29) {
                    w.setStatusBarContrastEnforced(false);
                }
                clearEdgeToEdgePaints(activity);
                if (Build.VERSION.SDK_INT >= 30) {
                    WindowInsetsController wic = w.getInsetsController();
                    if (wic != null) {
                        int flag = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
                        wic.setSystemBarsAppearance(dark ? 0 : flag, flag);
                    }
                }
                if (Build.VERSION.SDK_INT >= 29) {
                    w.setNavigationBarContrastEnforced(false);
                }
            }
            final ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) return;
            View ctrlCont = content.findViewById(ID_CONTROL_CONTAINER);
            if (ctrlCont != null) {
                hideTopToolbarButtons(ctrlCont);
            }

            View existing = content.findViewWithTag(NAV_TAG);
            final boolean customizeOpen = ObreezeCustomizeEngine.isOverlayOpen(activity);
            final CouiLiquidGlassNavBar navBar;
            if (existing instanceof CouiLiquidGlassNavBar) {
                navBar = (CouiLiquidGlassNavBar) existing;
                navBar.updateTheme();
                if (customizeOpen) {
                    navBar.setCustomizeOverlayHidden(true);
                    ObreezeCustomizeEngine.bringOverlayToFrontIfOpen(activity);
                } else {
                    navBar.setCustomizeOverlayHidden(false);
                    existing.bringToFront();
                }
            } else {
                navBar = new CouiLiquidGlassNavBar(activity);
                navBar.setTag(NAV_TAG);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
                );
                content.addView(navBar, lp);
                if (customizeOpen) {
                    navBar.setCustomizeOverlayHidden(true);
                    ObreezeCustomizeEngine.bringOverlayToFrontIfOpen(activity);
                } else {
                    navBar.bringToFront();
                }
            }
            sActiveNavBar = new java.lang.ref.WeakReference<>(navBar);
            installScrollTouchObserver(activity, navBar);
        } catch (Throwable t) {
            Log.w(TAG, "attachToBrowser failed", t);
        }
    }

    /** Wraps Activity Window.Callback once to observe vertical scroll touches for reliable auto-hide. */
    private static void installScrollTouchObserver(Activity activity, CouiLiquidGlassNavBar navBar) {
        if (activity == null || navBar == null) return;
        Window w = activity.getWindow();
        if (w == null) return;
        Window.Callback cur = w.getCallback();
        if (cur == null) return;
        if (cur instanceof CouiScrollTouchCallback) {
            ((CouiScrollTouchCallback) cur).navBar = navBar;
            return;
        }
        w.setCallback(new CouiScrollTouchCallback(cur, navBar));
    }

    private static final class CouiScrollTouchCallback implements Window.Callback {
        private final Window.Callback base;
        CouiLiquidGlassNavBar navBar;

        CouiScrollTouchCallback(Window.Callback base, CouiLiquidGlassNavBar navBar) {
            this.base = base;
            this.navBar = navBar;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            try {
                if (navBar != null && event != null) {
                    navBar.onWindowTouchEvent(event);
                }
            } catch (Throwable t) {
                Log.w(TAG, "onWindowTouchEvent err", t);
            }
            return base.dispatchTouchEvent(event);
        }

        @Override public boolean dispatchKeyEvent(KeyEvent e) { return base.dispatchKeyEvent(e); }
        @Override public boolean dispatchKeyShortcutEvent(KeyEvent e) { return base.dispatchKeyShortcutEvent(e); }
        @Override public boolean dispatchTrackballEvent(MotionEvent e) { return base.dispatchTrackballEvent(e); }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { return base.dispatchGenericMotionEvent(e); }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent e) { return base.dispatchPopulateAccessibilityEvent(e); }
        @Override public View onCreatePanelView(int f) { return base.onCreatePanelView(f); }
        @Override public boolean onCreatePanelMenu(int f, Menu m) { return base.onCreatePanelMenu(f, m); }
        @Override public boolean onPreparePanel(int f, View v, Menu m) { return base.onPreparePanel(f, v, m); }
        @Override public boolean onMenuOpened(int f, Menu m) { return base.onMenuOpened(f, m); }
        @Override public boolean onMenuItemSelected(int f, MenuItem item) { return base.onMenuItemSelected(f, item); }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams a) { base.onWindowAttributesChanged(a); }
        @Override public void onContentChanged() { base.onContentChanged(); }
        @Override
        public void onWindowFocusChanged(boolean hasFocus) {
            base.onWindowFocusChanged(hasFocus);
            if (hasFocus && navBar != null) {
                try {
                    navBar.syncCustomizeOverlayGuard();
                } catch (Throwable ignored) {}
            }
        }
        @Override public void onAttachedToWindow() { base.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { base.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int f, Menu m) { base.onPanelClosed(f, m); }
        @Override public boolean onSearchRequested() { return base.onSearchRequested(); }
        @Override public boolean onSearchRequested(SearchEvent e) { return base.onSearchRequested(e); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback cb) { return base.onWindowStartingActionMode(cb); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback cb, int type) { return base.onWindowStartingActionMode(cb, type); }
        @Override public void onActionModeStarted(ActionMode mode) { base.onActionModeStarted(mode); }
        @Override public void onActionModeFinished(ActionMode mode) { base.onActionModeFinished(mode); }
    }

    /**
     * Permanently hides redundant top toolbar buttons (Home, Extensions, Tab counter, Three-dots menu)
     * using scaleX=0, scaleY=0, alpha=0, and translationY=-400dp so ToolbarPhone scroll-up resets
     * (which overwrite translationY/alpha on U/W) can NEVER make [2] or 3-dots reappear,
     * while programmatic performClick() continues to work 100%.
     */
    static void hideTopToolbarButtons(View root) {
        if (root == null) return;
        float offY = -dpF(root.getContext(), 400f);
        int[] ids = {
            ID_HOME_BUTTON,
            ID_TOOLBAR_BUTTONS,
            ID_EXTENSIONS_BUTTON,
            ID_EXTENSIONS_CONTAINER,
            ID_TAB_SWITCHER_BUTTON,
            ID_FAKE_TAB_SWITCHER_BUTTON,
            ID_OPTIONAL_BUTTON,
            ID_OPTIONAL_CONTAINER,
            ID_MENU_BUTTON,
            ID_MENU_BUTTON_WRAPPER,
            ID_MENU_BUTTON_CONTAINER
        };
        for (int id : ids) {
            View v = root.findViewById(id);
            if (v != null) {
                // Round 11: scale 0.001 (not 0) keeps the view matrix INVERTIBLE, so touch hit-testing honours
                // the -400dp translation; with scale 0 Android fell back to the layout bounds and the invisible
                // Home / tab-stack / menu buttons could still swallow taps on the ends of the search pill.
                if (v.getAlpha() != 0f) v.setAlpha(0f);
                if (v.getScaleX() != 0.001f) v.setScaleX(0.001f);
                if (v.getScaleY() != 0.001f) v.setScaleY(0.001f);
                if (v.getTranslationY() != offY) v.setTranslationY(offY);
            }
        }
        // Hide top toolbar hairlines so the frosted glass address bar floats cleanly
        // Round 11: pin hairlines at alpha 0 (Chromium re-shows them; toggling GONE forced relayouts at 12Hz)
        // (Chromium re-animates their alpha, so scaleY = 0 is what actually keeps them from drawing.)
        View hairline = root.findViewById(ID_TOOLBAR_HAIRLINE);
        if (hairline != null) {
            if (hairline.getScaleY() != 0f) hairline.setScaleY(0f);
            if (hairline.getAlpha() != 0f) hairline.setAlpha(0f);
        }
        View botHairline = root.findViewById(ID_TOOLBAR_BOTTOM_HAIRLINE);
        if (botHairline != null) {
            if (botHairline.getScaleY() != 0f) botHairline.setScaleY(0f);
            if (botHairline.getAlpha() != 0f) botHairline.setAlpha(0f);
        }
        // Collapse any bottom chin scrim if present so the 3-piece bar floats over web content
        View bottomContainer = root.findViewById(0x7f010202); // id/bottom_container
        if (bottomContainer != null) {
            bottomContainer.setBackground(null);
        }
    }

    private static final String HEADER_GLASS_TAG = "coui_header_glass";

    /** Non-interactive full-bleed view hosting the header glass drawable inside control_container. */
    static final class CouiHeaderGlassView extends View {
        final CouiTopHeaderGlassDrawable glass;

        CouiHeaderGlassView(Context ctx, CouiTopHeaderGlassDrawable glass) {
            super(ctx);
            this.glass = glass;
            setTag(HEADER_GLASS_TAG);
            setBackground(glass);
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        /**
         * Never influences control_container's wrap_content height: report 0 on the AT_MOST/UNSPECIFIED pass,
         * take the exact size in FrameLayout's match_parent re-measure pass (parent height already final).
         */
        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int w = MeasureSpec.getSize(widthSpec);
            int h = MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(heightSpec) : 0;
            setMeasuredDimension(w, h);
        }
    }

    static CouiTopHeaderGlassDrawable ensureHeaderGlassView(Activity activity, View controlContainer,
            boolean isDark, boolean glassActive, boolean focused) {
        if (!(controlContainer instanceof ViewGroup)) return null;
        ViewGroup cc = (ViewGroup) controlContainer;
        cc.setClipChildren(false);
        cc.setClipToPadding(false);
        View first = cc.findViewWithTag(HEADER_GLASS_TAG);
        if (first instanceof CouiHeaderGlassView && first.getParent() == cc) {
            CouiTopHeaderGlassDrawable g = ((CouiHeaderGlassView) first).glass;
            g.updateState(isDark, glassActive, focused);
            if (first.getHeight() != cc.getHeight() && !first.isLayoutRequested()) {
                first.requestLayout(); // parent re-sized without a match_parent re-measure pass
            }
            return g;
        }
        if (first != null && first.getParent() instanceof ViewGroup) ((ViewGroup) first.getParent()).removeView(first);
        CouiTopHeaderGlassDrawable g = new CouiTopHeaderGlassDrawable(activity, isDark, glassActive, focused);
        // Appended LAST (Chromium addresses control_container children by index, e.g. getChildAt(0) ==
        // toolbar_container) and pushed BEHIND its siblings with translationZ = -1 (FrameLayout draws and
        // dispatches touches in Z order; this view is not clickable either way).
        CouiHeaderGlassView gv = new CouiHeaderGlassView(activity, g);
        gv.setTranslationZ(-1f);
        cc.addView(gv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return g;
    }

    private static long sLastPillAuditMs = 0L;

    /**
     * Clears every non-ripple background (ColorDrawable / GradientDrawable / any opaque fill) on all
     * descendants of the location bar pill so the glass capsule is uniformly translucent behind both
     * the icon and the URL text. RippleDrawables are kept (transparent at rest, needed for press feedback).
     */
    static void stripOpaqueChildBackgrounds(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View c = group.getChildAt(i);
            Drawable bg = c.getBackground();
            if (bg != null && !(bg instanceof android.graphics.drawable.RippleDrawable)
                    && !(bg instanceof CouiAddressBarGlassDrawable)) {
                c.setBackground(null);
            }
            if (c instanceof ViewGroup) {
                stripOpaqueChildBackgrounds((ViewGroup) c);
            }
        }
    }

    private static Field sToolbarBgField;
    private static Field sLocationBarDrawableField;
    private static boolean sToolbarFieldsResolved = false;

    /**
     * Styles Titanium Browser's top header bar (ID_CONTROL_CONTAINER) as a full-width frosted
     * Liquid Glass bar matching the bottom 3-piece nav bar (ZERO side-corner leaks or clipped gaps),
     * and styles the inner address pill (ID_LOCATION_BAR) to 1:1 ColorOS 17 File Manager / Settings
     * search pill parity (44dp capsule, luminous elevated glass with Kyant0/AndroidLiquidGlass 45°
     * specular rim, exact ColorOS 17 search magnifying-glass icon on the left, NO Cancel button).
     */
    static void styleTopAddressBarGlass(Activity activity, View root, boolean isDark, boolean realBlur) {
        if (activity == null || root == null) return;
        try {
            boolean inTabSwitcher = false;
            View tabHolder = root.findViewById(ID_TAB_SWITCHER_HOLDER);
            if (tabHolder != null && tabHolder.getVisibility() == View.VISIBLE
                    && tabHolder instanceof ViewGroup && ((ViewGroup) tabHolder).getChildCount() > 0) {
                inTabSwitcher = true;
            }
            boolean isFullscreen = false;
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsets wi = root.getRootWindowInsets();
                if (wi != null && !wi.isVisible(WindowInsets.Type.statusBars())) {
                    isFullscreen = true;
                }
            }

            View urlBar = root.findViewById(ID_URL_BAR);
            boolean focused = (urlBar != null && urlBar.hasFocus())
                    || areSuggestionsShown(root.findViewById(ID_OMNIBOX_SUGGESTIONS_CONTAINER),
                            root.findViewById(ID_OMNIBOX_SUGGESTIONS_DROPDOWN));
            boolean glassHeaderActive = realBlur && !inTabSwitcher && !isFullscreen;

            // Round 12: Enforce status bar icon contrast (fixes white icons on keybox.tryigit.dev),
            // apply 1.30x statusBarHeight top inset to Tab Switcher, and style NTP to 1:1 COUI tokens.
            enforceBrowserStatusBarAppearance(activity, isDark, isFullscreen);
            applyTabSwitcherTopInset(activity, root, isDark);
            boolean ntpHasWallpaper = styleNtpColors(activity, root, isDark);
            // Sprint 3: Keep control_container transparent for wallpapered NTP even while Tab Switcher
            // is transitioning (so fading hub_main_container reveals full-bleed wallpaper at y=0..317
            // instead of an opaque 320px white header bar!).
            boolean hideHeaderForWallpaperedNtp = ntpHasWallpaper && !isFullscreen && !focused;

            // 1. Progressive-blur translucent top header backdrop on ID_CONTROL_CONTAINER (0 -> ~50% blur,
            //    0 -> ~30% Light / ~45% Dark gradient, ZERO solid header background).
            View controlContainer = root.findViewById(ID_CONTROL_CONTAINER);
            CouiTopHeaderGlassDrawable headerGlass = null;
            if (controlContainer != null) {
                headerGlass = ensureHeaderGlassView(activity, controlContainer, isDark, glassHeaderActive, focused);
                if (headerGlass != null) {
                    CouiLiquidGlassNavBar nav = resolveActiveNavBar(controlContainer);
                    if (nav != null) {
                        headerGlass.setInitialBlurEngine(nav.initialBlurEngine,
                                (!inTabSwitcher && !isFullscreen && !ntpHasWallpaper) ? nav.getLiveContentOffsetPx() : 0);
                    }
                    int focusedStopY = -1;
                    if (focused) {
                        View scv = root.findViewById(ID_OMNIBOX_SUGGESTIONS_CONTAINER);
                        if (scv != null && scv.getVisibility() == View.VISIBLE) {
                            int[] locA = new int[2];
                            int[] locB = new int[2];
                            controlContainer.getLocationOnScreen(locA);
                            scv.getLocationOnScreen(locB);
                            focusedStopY = Math.max(0, locB[1] - locA[1]);
                        }
                    }
                    headerGlass.setFocusedScrimStopY(focusedStopY);
                }
                if (controlContainer.getBackground() != null) {
                    controlContainer.setBackground(null);
                }
                if (hideHeaderForWallpaperedNtp) {
                    if (controlContainer.getAlpha() != 0f) {
                        controlContainer.setAlpha(0f);
                    }
                } else {
                    if (controlContainer.getAlpha() != 1f) {
                        controlContainer.setAlpha(1f);
                    }
                    if (!inTabSwitcher && !isFullscreen) {
                        if (controlContainer.getVisibility() == View.INVISIBLE) {
                            controlContainer.setVisibility(View.VISIBLE);
                        }
                    }
                }
            }
            View toolbarContainer = root.findViewById(ID_TOOLBAR_CONTAINER);
            if (toolbarContainer != null) {
                if (toolbarContainer.getBackground() != null) {
                    toolbarContainer.setBackground(null);
                }
                int wantTop = extraTopControlsHeight(controlContainer != null ? controlContainer : toolbarContainer);
                if (toolbarContainer.getPaddingTop() != wantTop) {
                    toolbarContainer.setPadding(toolbarContainer.getPaddingLeft(), wantTop,
                            toolbarContainer.getPaddingRight(), toolbarContainer.getPaddingBottom());
                }
                if (!inTabSwitcher && !isFullscreen && Math.abs(toolbarContainer.getTranslationY()) > 0.5f) {
                    toolbarContainer.setTranslationY(0f);
                }
            }
            View toolbar = root.findViewById(ID_TOOLBAR);
            if (toolbar != null) {
                if (toolbar.getBackground() != null) {
                    toolbar.setBackground(null);
                }
                if (!inTabSwitcher && !isFullscreen) {
                    if (Math.abs(toolbar.getTranslationY()) > 0.5f) {
                        toolbar.setTranslationY(0f);
                    }
                    if (toolbar.getVisibility() == View.INVISIBLE) {
                        toolbar.setVisibility(View.VISIBLE);
                    }
                }
                if (!sToolbarFieldsResolved) {
                    sToolbarFieldsResolved = true;
                    try {
                        sToolbarBgField = toolbar.getClass().getDeclaredField("t0");
                        sToolbarBgField.setAccessible(true);
                    } catch (Throwable ignored) {}
                    try {
                        sLocationBarDrawableField = toolbar.getClass().getDeclaredField("u0");
                        sLocationBarDrawableField.setAccessible(true);
                    } catch (Throwable ignored) {}
                }
                if (sToolbarBgField != null) {
                    Object bgObj = sToolbarBgField.get(toolbar);
                    if (bgObj instanceof ColorDrawable) {
                        ColorDrawable cd = (ColorDrawable) bgObj;
                        if (cd.getColor() != Color.TRANSPARENT) {
                            cd.setColor(Color.TRANSPARENT);
                        }
                    }
                }
                if (sLocationBarDrawableField != null) {
                    Object lbObj = sLocationBarDrawableField.get(toolbar);
                    if (lbObj instanceof Drawable) {
                        Drawable d = (Drawable) lbObj;
                        if (d.getAlpha() != 0) {
                            d.setAlpha(0);
                        }
                    }
                }
            }
            View locBarBg = root.findViewById(ID_LOCATION_BAR_BG);
            if (locBarBg != null && locBarBg.getAlpha() != 0f) {
                locBarBg.setAlpha(0f);
            }

            // 2. Inner 40dp ColorOS 17 Settings Liquid Glass Search Pill (ID_LOCATION_BAR) — smooth width-match
            //    animation on focus so capsule aligns 1:1 with the 16dp-inset floating suggestions card [52..1148].
            View locBar = root.findViewById(ID_LOCATION_BAR);
            if (locBar != null) {
                updateLocationBarFocusWidthAnim(activity, locBar, focused);
                int targetH = dp(activity, 40);
                int targetHPad = dp(activity, 12);
                int targetTop = Math.round(dpF(activity, 5.0f));
                int targetMarginH = computeAnimatedLocBarMarginPx(activity, locBar);
                ViewGroup.LayoutParams rawLp = locBar.getLayoutParams();
                if (rawLp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) rawLp;
                    boolean lpChanged = false;
                    if (mlp.height != targetH) {
                        mlp.height = targetH;
                        lpChanged = true;
                    }
                    if (mlp.leftMargin != targetMarginH) {
                        mlp.leftMargin = targetMarginH;
                        lpChanged = true;
                    }
                    if (mlp.rightMargin != targetMarginH) {
                        mlp.rightMargin = targetMarginH;
                        lpChanged = true;
                    }
                    if (mlp.topMargin != targetTop || mlp.bottomMargin != 0) {
                        mlp.topMargin = targetTop;
                        mlp.bottomMargin = 0;
                        lpChanged = true;
                    }
                    if (mlp instanceof FrameLayout.LayoutParams) {
                        FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) mlp;
                        if ((flp.gravity & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.TOP) {
                            flp.gravity = (flp.gravity & ~Gravity.VERTICAL_GRAVITY_MASK) | Gravity.TOP;
                            lpChanged = true;
                        }
                    }
                    if (lpChanged) {
                        locBar.setLayoutParams(mlp);
                    }
                }
                applyAnimatedLocBarBounds(activity, locBar);
                int targetStartPad = dp(activity, 10);
                if (locBar.getPaddingLeft() != targetStartPad || locBar.getPaddingRight() != targetHPad
                        || locBar.getPaddingTop() != 0 || locBar.getPaddingBottom() != 0) {
                    locBar.setPadding(targetStartPad, 0, targetHPad, 0);
                }

                Drawable curBg = locBar.getBackground();
                if (curBg instanceof CouiAddressBarGlassDrawable) {
                    ((CouiAddressBarGlassDrawable) curBg).updateState(isDark, glassHeaderActive);
                } else {
                    CouiAddressBarGlassDrawable glassBg = new CouiAddressBarGlassDrawable(activity, isDark, glassHeaderActive);
                    locBar.setBackground(glassBg);
                    // Round 11: no RenderNode elevation shadow (it darkens the translucent glass from below).
                    // The soft ambient shadow is drawn OUTSIDE the capsule by CouiTopHeaderGlassDrawable.
                    locBar.setElevation(0f);
                    locBar.setOutlineProvider(null);
                    locBar.setClipToOutline(false);
                }
                long nowAudit = SystemClock.uptimeMillis();
                if (nowAudit - sLastPillAuditMs >= 1000L && locBar instanceof ViewGroup) {
                    sLastPillAuditMs = nowAudit;
                    stripOpaqueChildBackgrounds((ViewGroup) locBar);
                }
                // Feed the pill rect (in control_container coordinates) to the header for its drop shadow.
                if (controlContainer != null && headerGlass != null && locBar.getWidth() > 0) {
                    int px = 0, py = 0;
                    View cur = locBar;
                    while (cur != null && cur != controlContainer) {
                        px += cur.getLeft();
                        py += cur.getTop();
                        ViewParent pp = cur.getParent();
                        cur = (pp instanceof View) ? (View) pp : null;
                    }
                    if (cur == controlContainer) {
                        headerGlass.setPillRect(
                                px, py, px + locBar.getWidth(), py + locBar.getHeight(), locBar.getVisibility() == View.VISIBLE);
                    }
                }
                // NTP: Chromium fades the location bar CONTENTS out while the page's own search box is on screen.
                // Mirror that effective alpha on the capsule + shadow so no empty glass pill floats at the top.
                float contentAlpha = 1f;
                if (urlBar != null) {
                    if (urlBar.getVisibility() != View.VISIBLE) {
                        contentAlpha = 0f;
                    } else {
                        for (View c = urlBar; c != null && c != locBar; ) {
                            contentAlpha *= c.getAlpha();
                            if (c.getVisibility() != View.VISIBLE) contentAlpha = 0f;
                            ViewParent pp = c.getParent();
                            c = (pp instanceof View) ? (View) pp : null;
                        }
                    }
                }
                if (locBar.getBackground() instanceof CouiAddressBarGlassDrawable) {
                    ((CouiAddressBarGlassDrawable) locBar.getBackground()).setContentAlpha(contentAlpha);
                }
                if (headerGlass != null) {
                    // The shadow belongs to the capsule as rendered: include locBar's own alpha and its ancestors'
                    // (Chromium sets location_bar alpha 0 on the NTP while the page's fake search box is showing).
                    float pillA = contentAlpha;
                    for (View c = locBar; c != null && c != controlContainer; ) {
                        pillA *= c.getAlpha();
                        if (c.getVisibility() != View.VISIBLE) pillA = 0f;
                        ViewParent pp = c.getParent();
                        c = (pp instanceof View) ? (View) pp : null;
                    }
                    headerGlass.setPillAlpha(pillA);
                }

                // 3. Replace Chromium's 2-slider status icon with exact ColorOS 17 search magnifying-glass icon
                //    (1:1 file-manager-address.jpg & titanium-settings-address.jpg) while preserving click-to-site-info!
                //    Force dead-center vertical alignment on both status container & url_bar inside the 44dp pill!
                View statusIconV = locBar.findViewById(ID_LOCATION_BAR_STATUS_ICON);
                if (statusIconV instanceof ImageView) {
                    ImageView iv = (ImageView) statusIconV;
                    Drawable curIc = iv.getDrawable();
                    if (!(curIc instanceof CouiSearchGlassIconDrawable)) {
                        iv.setImageDrawable(new CouiSearchGlassIconDrawable(activity, isDark, focused));
                        iv.setImageTintList(null);
                        iv.setScaleType(ImageView.ScaleType.CENTER);
                        iv.setVisibility(View.VISIBLE);
                    } else {
                        ((CouiSearchGlassIconDrawable) curIc).setAppearance(isDark, focused);
                    }
                    if (iv.getPaddingTop() != 0 || iv.getPaddingBottom() != 0) {
                        iv.setPadding(iv.getPaddingLeft(), 0, iv.getPaddingRight(), 0);
                    }
                    if (iv.getTranslationY() != 0f) iv.setTranslationY(0f);
                    // Round 11: the icon used to sit at the BOTTOM of its 44dp row (y 206..284 vs pill center
                    // 225). Center it in its parent LinearLayout (location_bar_status_icon_view) exactly.
                    ViewGroup.LayoutParams ilp = iv.getLayoutParams();
                    if (ilp instanceof LinearLayout.LayoutParams) {
                        LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) ilp;
                        if (l.gravity != Gravity.CENTER_VERTICAL || l.topMargin != 0 || l.bottomMargin != 0) {
                            l.gravity = Gravity.CENTER_VERTICAL;
                            l.topMargin = 0;
                            l.bottomMargin = 0;
                            iv.setLayoutParams(l);
                        }
                    } else if (ilp instanceof FrameLayout.LayoutParams) {
                        FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) ilp;
                        if ((l.gravity & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL
                                || l.topMargin != 0 || l.bottomMargin != 0) {
                            l.gravity = (l.gravity & ~Gravity.VERTICAL_GRAVITY_MASK) | Gravity.CENTER_VERTICAL;
                            l.topMargin = 0;
                            l.bottomMargin = 0;
                            iv.setLayoutParams(l);
                        }
                    }
                    ViewParent ivp = iv.getParent();
                    if (ivp instanceof LinearLayout) {
                        LinearLayout ll = (LinearLayout) ivp;
                        // StatusIconView (location_bar_status_icon_view) keeps Chromium's fixed 56dp height
                        // (182px) inside our 40dp pill, which pushed the centered icon 26px low. Make it
                        // fill the pill height so the icon is optically dead-center with the URL text.
                        ViewGroup.LayoutParams plp = ll.getLayoutParams();
                        if (plp != null && (plp.height != ViewGroup.LayoutParams.MATCH_PARENT
                                || (plp instanceof ViewGroup.MarginLayoutParams
                                    && (((ViewGroup.MarginLayoutParams) plp).leftMargin != 0
                                        || ((ViewGroup.MarginLayoutParams) plp).getMarginStart() != 0)))) {
                            plp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                            if (plp instanceof ViewGroup.MarginLayoutParams) {
                                ViewGroup.MarginLayoutParams mplp = (ViewGroup.MarginLayoutParams) plp;
                                mplp.leftMargin = 0;
                                mplp.setMarginStart(0);
                                mplp.topMargin = 0;
                                mplp.bottomMargin = 0;
                            }
                            if (plp instanceof LinearLayout.LayoutParams) {
                                ((LinearLayout.LayoutParams) plp).gravity = Gravity.CENTER_VERTICAL;
                            }
                            ll.setLayoutParams(plp);
                        }
                        if ((ll.getGravity() & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL) {
                            ll.setGravity((ll.getGravity() & ~Gravity.VERTICAL_GRAVITY_MASK) | Gravity.CENTER_VERTICAL);
                        }
                        if (ll.getPaddingLeft() != 0 || ll.getPaddingTop() != 0 || ll.getPaddingBottom() != 0) {
                            ll.setPadding(0, 0, ll.getPaddingRight(), 0);
                        }
                        if (ll.getTranslationY() != 0f) ll.setTranslationY(0f);
                        int wantGap = dp(activity, 6);
                        for (int ci = 0; ci < ll.getChildCount(); ci++) {
                            View gap = ll.getChildAt(ci);
                            if (gap == iv || gap instanceof ImageView || gap instanceof ViewGroup) continue;
                            ViewGroup.LayoutParams glp = gap.getLayoutParams();
                            if (glp != null && glp.width != wantGap) {
                                glp.width = wantGap;
                                gap.setLayoutParams(glp);
                            }
                        }
                    }
                }
                View statusContainer = locBar.findViewById(ID_LOCATION_BAR_STATUS);
                if (statusContainer != null) {
                    if (statusContainer.getVisibility() != View.VISIBLE) {
                        statusContainer.setVisibility(View.VISIBLE);
                    }
                    if (statusContainer.getPaddingLeft() != 0 || statusContainer.getPaddingRight() != 0
                            || statusContainer.getPaddingTop() != 0 || statusContainer.getPaddingBottom() != 0) {
                        statusContainer.setPadding(0, 0, 0, 0);
                    }
                    ViewGroup.LayoutParams slp = statusContainer.getLayoutParams();
                    if (slp instanceof FrameLayout.LayoutParams) {
                        FrameLayout.LayoutParams fslp = (FrameLayout.LayoutParams) slp;
                        if (fslp.height != ViewGroup.LayoutParams.MATCH_PARENT
                                || (fslp.gravity & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL) {
                            fslp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                            fslp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
                            statusContainer.setLayoutParams(fslp);
                        }
                    } else if (slp instanceof LinearLayout.LayoutParams) {
                        LinearLayout.LayoutParams lslp = (LinearLayout.LayoutParams) slp;
                        if (lslp.gravity != Gravity.CENTER_VERTICAL || lslp.topMargin != 0 || lslp.bottomMargin != 0) {
                            lslp.gravity = Gravity.CENTER_VERTICAL;
                            lslp.topMargin = 0;
                            lslp.bottomMargin = 0;
                            statusContainer.setLayoutParams(lslp);
                        }
                    }
                    // Round 11: StatusView keeps Chromium's fixed 56dp (182px) LayoutParams height inside the
                    // 40dp pill (LocationBarLayout params, neither Frame nor LinearLayout), which dropped the
                    // icon 26px below the pill center. Force it to fill the pill whatever the params type.
                    slp = statusContainer.getLayoutParams();
                    if (slp != null && slp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                        slp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                        if (slp instanceof ViewGroup.MarginLayoutParams) {
                            ((ViewGroup.MarginLayoutParams) slp).topMargin = 0;
                            ((ViewGroup.MarginLayoutParams) slp).bottomMargin = 0;
                        }
                        statusContainer.setLayoutParams(slp);
                    }
                }
                // 4. Clean up long-query omnibox input (entering-search.jpg):
                //    - Completely suppress Chromium 156 Fusebox '+' (0x7f0105de), request-type (0x7f0105e2),
                //      activation chip (0x7f0105c9), attachments (0x7f01074f), blue '>' navigate pill (0x7f010881),
                //      mic (0x7f0107e6), and lens (0x7f010722) so they NEVER peek under left icon or overlap 'X'.
                int[] suppressOmniboxIds = {
                    ID_FUSEBOX_PLUS_BUTTON,
                    ID_FUSEBOX_REQUEST_TYPE,
                    ID_FUSEBOX_CHIP,
                    ID_LOCATION_BAR_ATTACHMENTS,
                    ID_NAVIGATE_BUTTON,
                    ID_MIC_BUTTON,
                    ID_LENS_BUTTON
                };
                for (int sid : suppressOmniboxIds) {
                    View sv = locBar.findViewById(sid);
                    if (sv != null) {
                        if (sv.getVisibility() != View.GONE) sv.setVisibility(View.GONE);
                        if (sv.getAlpha() != 0f) sv.setAlpha(0f);
                        if (sv.getScaleX() != 0.001f) sv.setScaleX(0.001f);
                        if (sv.getScaleY() != 0.001f) sv.setScaleY(0.001f);
                    }
                }
                // Style single clean Fluent 'X' clear button (delete_button 0x7f0103df) centered vertically on right
                View delBtn = locBar.findViewById(ID_DELETE_BUTTON);
                if (delBtn instanceof ImageView) {
                    ImageView div = (ImageView) delBtn;
                    int xCol = isDark ? 0xB3FFFFFF : 0xFF686D74;
                    div.clearColorFilter();
                    div.setImageTintList(null);
                    Drawable dd = div.getDrawable();
                    if (dd instanceof FluentIcons.FluentDrawable) {
                        ((FluentIcons.FluentDrawable) dd).setColor(xCol);
                    } else {
                        div.setImageDrawable(new FluentIcons.FluentDrawable(activity, FluentIcons.DISMISS, 18f, xCol));
                        div.setScaleType(ImageView.ScaleType.CENTER);
                    }
                    if (div.getPaddingTop() != 0 || div.getPaddingBottom() != 0) {
                        div.setPadding(dp(activity, 6), 0, dp(activity, 2), 0);
                    }
                    ViewGroup.LayoutParams dlp = div.getLayoutParams();
                    if (dlp != null) {
                        int wantW = dp(activity, 32);
                        boolean dChanged = false;
                        if (dlp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                            dlp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                            dChanged = true;
                        }
                        if (dlp.width != wantW) {
                            dlp.width = wantW;
                            dChanged = true;
                        }
                        if (dlp instanceof ViewGroup.MarginLayoutParams) {
                            ViewGroup.MarginLayoutParams dmlp = (ViewGroup.MarginLayoutParams) dlp;
                            if (dmlp.topMargin != 0 || dmlp.bottomMargin != 0 || dmlp.rightMargin != 0) {
                                dmlp.topMargin = 0;
                                dmlp.bottomMargin = 0;
                                dmlp.rightMargin = 0;
                                dChanged = true;
                            }
                        }
                        if (dChanged) div.setLayoutParams(dlp);
                    }
                }
                if (urlBar instanceof TextView) {
                    TextView tv = (TextView) urlBar;
                    int wantCol = focused
                            ? (isDark ? 0xFFFFFFFF : 0xFF000000)
                            : (isDark ? 0x99FFFFFF : 0x8A000000);
                    int wantHint = isDark ? 0x78FFFFFF : 0x73000000;
                    if (tv.getCurrentTextColor() != wantCol) tv.setTextColor(wantCol);
                    if (tv.getCurrentHintTextColor() != wantHint) tv.setHintTextColor(wantHint);
                    enforceUrlBarSpanContrast(tv, isDark, focused);
                    // Enforce single-line horizontally scrolling input so long queries NEVER wrap or clip!
                    if (tv.getMaxLines() != 1) {
                        tv.setSingleLine(true);
                        tv.setMaxLines(1);
                    }
                    tv.setHorizontallyScrolling(true);
                    if (focused) {
                        if (tv.getEllipsize() != null) tv.setEllipsize(null);
                    } else if (tv.getEllipsize() != TextUtils.TruncateAt.END) {
                        tv.setEllipsize(TextUtils.TruncateAt.END);
                    }
                    if (tv.getIncludeFontPadding()) {
                        tv.setIncludeFontPadding(false);
                    }
                    if ((tv.getGravity() & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL) {
                        tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    }
                    int wantRightPad = (delBtn != null && delBtn.getVisibility() == View.VISIBLE)
                            ? dp(activity, 6) : dp(activity, 6);
                    if (tv.getPaddingTop() != 0 || tv.getPaddingBottom() != 0 || tv.getPaddingRight() != wantRightPad) {
                        tv.setPadding(tv.getPaddingLeft(), 0, wantRightPad, 0);
                    }
                    ViewGroup.LayoutParams ulp = tv.getLayoutParams();
                    if (ulp != null && ulp.height != ViewGroup.LayoutParams.MATCH_PARENT) {
                        ulp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                        if (ulp instanceof ViewGroup.MarginLayoutParams) {
                            ((ViewGroup.MarginLayoutParams) ulp).topMargin = 0;
                            ((ViewGroup.MarginLayoutParams) ulp).bottomMargin = 0;
                        }
                        tv.setLayoutParams(ulp);
                    }
                    float wantSizePx = TypedValue.applyDimension(
                            TypedValue.COMPLEX_UNIT_SP, 15.0f, activity.getResources().getDisplayMetrics());
                    if (Math.abs(tv.getTextSize() - wantSizePx) > 0.5f) {
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, wantSizePx);
                    }
                    Typeface wantTf = getCouiSansTypeface(false);
                    if (tv.getTypeface() != wantTf) {
                        tv.setTypeface(wantTf);
                    }
                }
            }

            // 5. Style floating glass omnibox suggestions card & backdrop (ZERO solid opaque curtain)
            styleOmniboxSearchScreen(activity, root, isDark, focused, realBlur);
        } catch (Throwable t) {
            if (!sStyleErrLogged) { sStyleErrLogged = true; Log.w(TAG, "styleTopAddressBarGlass failed", t); }
        }
    }
    private static boolean sStyleErrLogged = false;
    private static boolean sLocBarLastFocused = false;
    private static float sLocBarFocusProg = 0f;
    private static ValueAnimator sLocBarWidthAnim = null;
    private static final String LOC_BAR_WIDTH_GUARD_TAG = "coui_loc_width_guard";
    private static final android.view.animation.Interpolator LOC_WIDTH_INTERP =
            new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.2f, 1.0f);

    private static int computeAnimatedLocBarMarginPx(Activity activity, View locBar) {
        float restDp = 10f;
        float focusDp = 16f; // Exact 1:1 horizontal margin match with floating suggestions card (padH = 16dp)
        float curDp = restDp + (focusDp - restDp) * sLocBarFocusProg;
        int wantScreenEdge = Math.round(dpF(activity, curDp));
        ViewParent p = locBar.getParent();
        if (p instanceof View) {
            View pv = (View) p;
            int padL = pv.getPaddingLeft();
            return Math.max(0, wantScreenEdge - padL);
        }
        return wantScreenEdge;
    }

    private static void applyAnimatedLocBarBounds(Activity activity, View locBar) {
        if (locBar == null) return;
        ViewParent p = locBar.getParent();
        if (!(p instanceof View)) return;
        View pv = (View) p;
        int pw = pv.getWidth();
        if (pw <= 0) return;
        int wantEdge = Math.round(dpF(activity, 10f + (16f - 10f) * sLocBarFocusProg));
        int[] pLoc = new int[2];
        pv.getLocationOnScreen(pLoc);
        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        int wantLeft = Math.max(0, wantEdge - pLoc[0]);
        int wantRight = Math.min(pw, (screenW - wantEdge) - pLoc[0]);
        int wantW = wantRight - wantLeft;
        if (wantW > dp(activity, 120)) {
            if (Math.abs(locBar.getTranslationX()) > 0.5f) {
                locBar.setTranslationX(0f);
            }
            if (locBar.getLeft() != wantLeft || locBar.getRight() != wantRight) {
                int h = locBar.getHeight();
                if (h > 0) {
                    // Re-measure & re-layout children (including clear 'X' button on the right) so shrinking
                    // to the 16dp focused card width NEVER clips the right-aligned 'X' button!
                    locBar.measure(
                            View.MeasureSpec.makeMeasureSpec(wantW, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                    locBar.layout(wantLeft, locBar.getTop(), wantRight, locBar.getTop() + h);
                } else {
                    locBar.setLeft(wantLeft);
                    locBar.setRight(wantRight);
                }
                locBar.invalidate();
            }
        }
    }

    private static void updateLocationBarFocusWidthAnim(final Activity activity, final View locBar, final boolean focused) {
        if (locBar == null) return;
        if (!LOC_BAR_WIDTH_GUARD_TAG.equals(locBar.getTag(ID_LOCATION_BAR))) {
            locBar.setTag(ID_LOCATION_BAR, LOC_BAR_WIDTH_GUARD_TAG);
            locBar.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                    applyAnimatedLocBarBounds(activity, v);
                    CouiLiquidGlassNavBar nav = resolveActiveNavBar(v);
                    if (nav != null && nav.blurController != null) {
                        nav.blurController.update();
                    }
                }
            });
        }
        if (focused == sLocBarLastFocused) return;
        sLocBarLastFocused = focused;
        final float startP = sLocBarFocusProg;
        final float endP = focused ? 1f : 0f;
        if (sLocBarWidthAnim != null && sLocBarWidthAnim.isRunning()) {
            sLocBarWidthAnim.cancel();
        }
        sLocBarWidthAnim = ValueAnimator.ofFloat(startP, endP);
        sLocBarWidthAnim.setDuration(220L);
        sLocBarWidthAnim.setInterpolator(LOC_WIDTH_INTERP);
        sLocBarWidthAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator anim) {
                sLocBarFocusProg = (Float) anim.getAnimatedValue();
                int m = computeAnimatedLocBarMarginPx(activity, locBar);
                ViewGroup.LayoutParams lp = locBar.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if (mlp.leftMargin != m || mlp.rightMargin != m) {
                        mlp.leftMargin = m;
                        mlp.rightMargin = m;
                        locBar.setLayoutParams(mlp);
                    }
                }
                applyAnimatedLocBarBounds(activity, locBar);
                CouiLiquidGlassNavBar nav = resolveActiveNavBar(locBar);
                if (nav != null && nav.blurController != null) {
                    nav.blurController.update();
                }
            }
        });
        sLocBarWidthAnim.start();
    }

    /**
     * Strips all peach/pink Material You / Monet wallpaper tinting from the Search screen:
     * omnibox_suggestions_container, omnibox_suggestions_dropdown, suggestion cards, history rows,
     * and icon pills render 100% in neutral COUI ColorOS 17 Light (#F0F1F3/#FFFFFF) & Dark (#000000/#1C1C1E).
     */
    private static final String OMNIBOX_CARD_TAG = "coui_omnibox_glass_card";
    private static final String OMNIBOX_SCRIM_TAG = "coui_omnibox_glass_scrim";

    /** True while the suggestions are on screen. They outlive the keyboard and, with it, the focus of url_bar. */
    private static boolean areSuggestionsShown(View container, View dropdown) {
        return (container != null && container.isShown() && container.getHeight() > 0)
                || (dropdown != null && dropdown.isShown() && dropdown.getHeight() > 0);
    }

    static void dismissOmniboxFocus(Activity activity, View root) {
        if (activity == null) return;
        try {
            View urlBar = (root != null) ? root.findViewById(ID_URL_BAR) : activity.findViewById(ID_URL_BAR);
            if (urlBar != null) {
                InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(urlBar.getWindowToken(), 0);
                }
                if (urlBar.hasFocus()) {
                    urlBar.clearFocus();
                }
            }
            View backBtn = (root != null) ? root.findViewById(0x7f0108f7) : activity.findViewById(0x7f0108f7);
            if (backBtn != null && backBtn.getVisibility() == View.VISIBLE) {
                backBtn.performClick();
            } else {
                View focusSink = (root != null) ? root.findViewById(ID_CONTROL_CONTAINER) : null;
                if (focusSink != null) {
                    focusSink.setFocusableInTouchMode(true);
                    focusSink.requestFocus();
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "dismissOmniboxFocus err", t);
        }
    }

    static int computeOmniboxDropdownContentBottom(ViewGroup dropdown) {
        if (dropdown == null || dropdown.getVisibility() != View.VISIBLE) return 0;
        int n = dropdown.getChildCount();
        if (n <= 0) return 0;
        int maxBot = 0;
        for (int i = 0; i < n; i++) {
            View c = dropdown.getChildAt(i);
            if (c != null && c.getVisibility() == View.VISIBLE && c.getHeight() > 0) {
                int b = Math.round(c.getBottom() + c.getTranslationY());
                if (b > maxBot) maxBot = b;
            }
        }
        if (maxBot <= 0) return 0;
        int pad = dp(dropdown.getContext(), 8);
        int h = dropdown.getHeight();
        return (h > 0) ? Math.min(h, maxBot + pad) : (maxBot + pad);
    }

    static final class CouiOmniboxGlassCardDrawable extends Drawable {
        private final Context ctx;
        private final View host;
        private boolean isDark;
        private boolean realBlur;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF cardRf = new RectF();
        private LinearGradient cachedSheen;
        private int cachedH = -1;
        private boolean cachedDark = false;
        private int contentBottomPx = 0;

        CouiOmniboxGlassCardDrawable(Context ctx, View host, boolean isDark, boolean realBlur) {
            this.ctx = ctx;
            this.host = host;
            this.isDark = isDark;
            this.realBlur = realBlur;
            rimPaint.setStyle(Paint.Style.STROKE);
        }

        void updateState(boolean dark, boolean blur, int botPx) {
            if (this.isDark != dark || this.realBlur != blur || Math.abs(this.contentBottomPx - botPx) > 2) {
                this.isDark = dark;
                this.realBlur = blur;
                this.contentBottomPx = botPx;
                invalidateSelf();
            }
        }

        int getCardBottomPx() {
            return contentBottomPx;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;
            int cardBot = (host instanceof ViewGroup)
                    ? computeOmniboxDropdownContentBottom((ViewGroup) host) : contentBottomPx;
            if (cardBot <= dp(ctx, 12)) return;
            contentBottomPx = Math.min(h, cardBot);
            float rad = dpF(ctx, 22f);
            cardRf.set(0f, 0f, w, contentBottomPx);

            fillPaint.setColor(isDark
                    ? (realBlur ? 0x9C1E1E22 : 0xEB1C1C20)
                    : (realBlur ? 0xA6FFFFFF : 0xF2FFFFFF));
            canvas.drawRoundRect(cardRf, rad, rad, fillPaint);

            if (contentBottomPx != cachedH || isDark != cachedDark) {
                cachedH = contentBottomPx;
                cachedDark = isDark;
                cachedSheen = new LinearGradient(
                        0f, 0f, 0f, contentBottomPx,
                        isDark
                                ? new int[]{0x16FFFFFF, 0x00000000, 0x06FFFFFF}
                                : new int[]{0x26FFFFFF, 0x00FFFFFF, 0x10FFFFFF},
                        new float[]{0f, 0.35f, 1f},
                        Shader.TileMode.CLAMP);
            }
            sheenPaint.setShader(cachedSheen);
            canvas.drawRoundRect(cardRf, rad, rad, sheenPaint);

            float hair = Math.max(1f, dpF(ctx, 0.7f));
            cardRf.inset(hair * 0.5f, hair * 0.5f);
            rimPaint.setStrokeWidth(hair);
            rimPaint.setColor(isDark ? 0x2CFFFFFF : 0x1E000000);
            canvas.drawRoundRect(cardRf, rad - hair * 0.5f, rad - hair * 0.5f, rimPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void styleOmniboxSearchScreen(Activity activity, View root, boolean isDark, boolean focused, boolean realBlur) {
        if (activity == null || root == null) return;
        final View suggCont = root.findViewById(ID_OMNIBOX_SUGGESTIONS_CONTAINER);
        final View suggDrop = root.findViewById(ID_OMNIBOX_SUGGESTIONS_DROPDOWN);
        if (suggCont == null && suggDrop == null) return;

        boolean visible = focused
                || (suggCont != null && suggCont.getVisibility() == View.VISIBLE)
                || (suggDrop != null && suggDrop.getVisibility() == View.VISIBLE);
        if (!visible) return;

        // Keep underlying page clearly visible behind subtle dim (ZERO solid canvas background!)
        int scrimCol = isDark ? 0x58000000 : 0x18000000;
        int titleCol = isDark ? 0xF2FFFFFF : 0xFF191919;
        int subCol = isDark ? 0x99FFFFFF : 0xFF686D74;

        if (suggCont != null) {
            if (suggCont.getBackgroundTintList() != null) suggCont.setBackgroundTintList(null);
            Drawable bg = suggCont.getBackground();
            if (!(bg instanceof ColorDrawable) || ((ColorDrawable) bg).getColor() != scrimCol) {
                suggCont.setBackgroundColor(scrimCol);
            }
            int padH = dp(activity, 16);
            int padT = dp(activity, 2);
            // When IME is dismissed while suggestions stay open, clamp bottom padding strictly ABOVE
            // the bottom 3-piece floating navigation bar (+14dp breathing gap) so zero overlap occurs!
            int padB = dp(activity, 12);
            boolean imeVisible = false;
            int navInset = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsets wi = root.getRootWindowInsets();
                if (wi != null) {
                    imeVisible = wi.isVisible(WindowInsets.Type.ime())
                            || wi.getInsets(WindowInsets.Type.ime()).bottom > dp(activity, 80);
                    navInset = wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
                }
            }
            if (!imeVisible) {
                CouiLiquidGlassNavBar nav = resolveActiveNavBar(suggCont);
                int navClearance;
                if (nav != null && nav.isShown() && nav.getHeight() > 0 && nav.getAlpha() > 0.05f) {
                    navClearance = Math.max(0, Math.round(nav.getHeight() - nav.getTranslationY())) + dp(activity, 14);
                } else {
                    navClearance = navInset + dp(activity, 94);
                }
                padB = Math.max(padB, navClearance);
            }
            if (suggCont.getPaddingLeft() != padH || suggCont.getPaddingTop() != padT
                    || suggCont.getPaddingRight() != padH || suggCont.getPaddingBottom() != padB) {
                suggCont.setPadding(padH, padT, padH, padB);
                suggCont.requestLayout();
            }
            if (suggCont instanceof ViewGroup) {
                ((ViewGroup) suggCont).setClipToPadding(false);
                ((ViewGroup) suggCont).setClipChildren(false);
            }
            if (!OMNIBOX_SCRIM_TAG.equals(suggCont.getTag())) {
                suggCont.setTag(OMNIBOX_SCRIM_TAG);
                final int slop = ViewConfiguration.get(activity).getScaledTouchSlop();
                final float[] downXY = new float[2];
                final boolean[] trackDismiss = {false};
                suggCont.setOnTouchListener(new View.OnTouchListener() {
                    @Override
                    public boolean onTouch(View v, MotionEvent ev) {
                        int act = ev.getActionMasked();
                        if (act == MotionEvent.ACTION_DOWN) {
                            downXY[0] = ev.getX();
                            downXY[1] = ev.getY();
                            boolean hitCard = false;
                            if (suggDrop instanceof ViewGroup && suggDrop.getVisibility() == View.VISIBLE) {
                                int cardBot = computeOmniboxDropdownContentBottom((ViewGroup) suggDrop);
                                float x = ev.getX();
                                float y = ev.getY();
                                if (cardBot > 0 && x >= suggDrop.getLeft() && x <= suggDrop.getRight()
                                        && y >= suggDrop.getTop() && y <= suggDrop.getTop() + cardBot) {
                                    hitCard = true;
                                }
                            }
                            trackDismiss[0] = !hitCard;
                            return !hitCard;
                        } else if (act == MotionEvent.ACTION_UP && trackDismiss[0]) {
                            trackDismiss[0] = false;
                            if (Math.hypot(ev.getX() - downXY[0], ev.getY() - downXY[1]) <= slop * 1.5f) {
                                dismissOmniboxFocus(activity, root);
                            }
                            return true;
                        } else if (act == MotionEvent.ACTION_CANCEL) {
                            trackDismiss[0] = false;
                        }
                        return trackDismiss[0];
                    }
                });
            }
        }
        if (suggDrop instanceof ViewGroup) {
            final ViewGroup dropVg = (ViewGroup) suggDrop;
            if (dropVg.getBackgroundTintList() != null) dropVg.setBackgroundTintList(null);
            dropVg.setElevation(0f);
            int dropPadT = dp(activity, 4);
            int dropPadB = dp(activity, 8);
            if (dropVg.getPaddingLeft() != 0 || dropVg.getPaddingRight() != 0
                    || dropVg.getPaddingTop() != dropPadT || dropVg.getPaddingBottom() != dropPadB) {
                dropVg.setPadding(0, dropPadT, 0, dropPadB);
            }
            dropVg.setClipToPadding(true);
            int botPx = computeOmniboxDropdownContentBottom(dropVg);
            Drawable curBg = dropVg.getBackground();
            if (curBg instanceof CouiOmniboxGlassCardDrawable) {
                ((CouiOmniboxGlassCardDrawable) curBg).updateState(isDark, realBlur, botPx);
            } else {
                dropVg.setBackground(new CouiOmniboxGlassCardDrawable(activity, dropVg, isDark, realBlur));
            }
            if (!OMNIBOX_CARD_TAG.equals(dropVg.getTag())) {
                dropVg.setTag(OMNIBOX_CARD_TAG);
                // Disable RecyclerView's ItemAnimator so rapid letter-by-letter typing updates rows cleanly
                // without overlapping cross-fade/move vertical jumps (flickeraddressfocus.mp4).
                try {
                    Class<?> rvAnimCls = Class.forName("androidx.recyclerview.widget.RecyclerView$ItemAnimator");
                    Method mSetAnim = dropVg.getClass().getMethod("setItemAnimator", rvAnimCls);
                    mSetAnim.invoke(dropVg, new Object[]{null});
                } catch (Throwable ignored) {}
                final float radPx = dpF(activity, 22f);
                dropVg.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        int vw = view.getWidth();
                        int cb = (view instanceof ViewGroup)
                                ? computeOmniboxDropdownContentBottom((ViewGroup) view) : view.getHeight();
                        if (vw > 0 && cb > 0) {
                            outline.setRoundRect(0, 0, vw, cb, radPx);
                            outline.setAlpha(0f);
                        }
                    }
                });
                dropVg.setClipToOutline(true);
                final int[] lastSyncedBot = {-1};
                // Synchronous OnPreDrawListener runs BEFORE every drawn frame while dropdown is shown:
                // swaps any newly-bound Chromium Material icons to Fluent icons BEFORE frame submission
                // (eliminating 1-frame thick-Material icon flash during typing) and keeps card/blur in lockstep!
                dropVg.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                    @Override
                    public boolean onPreDraw() {
                        if (!dropVg.isShown()) {
                            lastSyncedBot[0] = -1;
                            return true;
                        }
                        boolean dk = isDarkMode(activity);
                        int tCol = dk ? 0xF2FFFFFF : 0xFF191919;
                        int sCol = dk ? 0x99FFFFFF : 0xFF686D74;
                        neutralizeSearchTree(dropVg, activity, dk, Color.TRANSPARENT, Color.TRANSPARENT, tCol, sCol, 0);
                        int curBot = computeOmniboxDropdownContentBottom(dropVg);
                        if (curBot != lastSyncedBot[0]) {
                            lastSyncedBot[0] = curBot;
                            CouiLiquidGlassNavBar nav = resolveActiveNavBar(dropVg);
                            boolean blurNow = nav != null && nav.blurController != null && nav.blurController.isBlurActive();
                            Drawable bgNow = dropVg.getBackground();
                            if (bgNow instanceof CouiOmniboxGlassCardDrawable) {
                                ((CouiOmniboxGlassCardDrawable) bgNow).updateState(dk, blurNow, curBot);
                            }
                            dropVg.invalidateOutline();
                            if (nav != null && nav.blurController != null) {
                                nav.blurController.update();
                            }
                        }
                        return true;
                    }
                });
                dropVg.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int l, int t, int r, int b,
                            int ol, int ot, int orr, int ob) {
                        if (b != ob || t != ot) {
                            styleOmniboxSearchScreen(activity, root, isDarkMode(activity), true,
                                    resolveActiveNavBar(v) != null && resolveActiveNavBar(v).blurController != null
                                            && resolveActiveNavBar(v).blurController.isBlurActive());
                        }
                        v.invalidateOutline();
                        CouiLiquidGlassNavBar nav = resolveActiveNavBar(v);
                        if (nav != null && nav.blurController != null) {
                            nav.blurController.update();
                        }
                    }
                });
                final int slop = ViewConfiguration.get(activity).getScaledTouchSlop();
                final float[] downXY = new float[2];
                final boolean[] downBelow = {false};
                dropVg.setOnTouchListener(new View.OnTouchListener() {
                    @Override
                    public boolean onTouch(View v, MotionEvent ev) {
                        int act = ev.getActionMasked();
                        if (act == MotionEvent.ACTION_DOWN) {
                            int cb = computeOmniboxDropdownContentBottom(dropVg);
                            downBelow[0] = (cb <= 0 || ev.getY() > cb);
                            if (downBelow[0]) {
                                downXY[0] = ev.getX();
                                downXY[1] = ev.getY();
                                return true;
                            }
                            return false;
                        } else if (act == MotionEvent.ACTION_UP && downBelow[0]) {
                            downBelow[0] = false;
                            if (Math.hypot(ev.getX() - downXY[0], ev.getY() - downXY[1]) <= slop * 1.5f) {
                                dismissOmniboxFocus(activity, root);
                            }
                            return true;
                        } else if (act == MotionEvent.ACTION_CANCEL) {
                            downBelow[0] = false;
                        }
                        return downBelow[0];
                    }
                });
            }
            dropVg.invalidateOutline();
            neutralizeSearchTree(dropVg, activity, isDark, Color.TRANSPARENT, Color.TRANSPARENT, titleCol, subCol, 0);
        }
    }

    private static boolean isMonetChromaticColor(int col) {
        if (Color.alpha(col) < 24) return false;
        int r = Color.red(col);
        int g = Color.green(col);
        int b = Color.blue(col);
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        return (max - min) >= 12;
    }

    private static void neutralizeSearchTree(ViewGroup vg, Context ctx, boolean isDark,
            int canvasCol, int cardCol, int titleCol, int subCol, int depth) {
        if (vg == null || depth > 7) return;
        int n = vg.getChildCount();
        for (int i = 0; i < n; i++) {
            View c = vg.getChildAt(i);
            if (c == null || c.getVisibility() == View.GONE) continue;

            if (c.getBackgroundTintList() != null) {
                c.setBackgroundTintList(null);
            }
            // Strip opaque row/card/header backgrounds inside the floating COUI glass suggestions card
            // while preserving clean 12dp pill touch feedback on clickable rows and tightening 1-line
            // suggestion row height to exact ColorOS 17 COUI 48dp (156px) list-item rhythm.
            Drawable bg = c.getBackground();
            if (depth == 0) {
                if (c.isClickable() || c.hasOnClickListeners()) {
                    if (!(bg instanceof RippleDrawable)) {
                        GradientDrawable mask = new GradientDrawable();
                        mask.setShape(GradientDrawable.RECTANGLE);
                        mask.setCornerRadius(dpF(ctx, 14f));
                        mask.setColor(0xFFFFFFFF);
                        c.setBackground(new RippleDrawable(
                                ColorStateList.valueOf(isDark ? 0x20FFFFFF : 0x12000000), null, mask));
                    }
                } else if (bg != null) {
                    c.setBackground(null);
                }
                tightenSuggestionRowSpacing(c, ctx);
            } else if (bg instanceof ColorDrawable || bg instanceof GradientDrawable) {
                if (bg instanceof ColorDrawable && ((ColorDrawable) bg).getColor() != Color.TRANSPARENT) {
                    c.setBackground(null);
                } else if (bg instanceof GradientDrawable) {
                    ColorStateList gdCol = (Build.VERSION.SDK_INT >= 24) ? ((GradientDrawable) bg).getColor() : null;
                    if (gdCol != null) {
                        int def = gdCol.getDefaultColor();
                        if (isMonetChromaticColor(def) || Color.alpha(def) >= 200) {
                            c.setBackground(null);
                        }
                    }
                }
            } else if (bg instanceof RippleDrawable) {
                RippleDrawable rd = (RippleDrawable) bg;
                int layers = rd.getNumberOfLayers();
                for (int li = 0; li < layers; li++) {
                    Drawable ld = rd.getDrawable(li);
                    if (ld instanceof GradientDrawable && Build.VERSION.SDK_INT >= 24) {
                        ColorStateList lcol = ((GradientDrawable) ld).getColor();
                        if (lcol != null && (isMonetChromaticColor(lcol.getDefaultColor())
                                || Color.alpha(lcol.getDefaultColor()) >= 200)) {
                            ((GradientDrawable) ld.mutate()).setColor(Color.TRANSPARENT);
                        }
                    } else if (ld instanceof ColorDrawable) {
                        ((ColorDrawable) ld.mutate()).setColor(Color.TRANSPARENT);
                    }
                }
            }

            if (c instanceof TextView) {
                TextView tv = (TextView) c;
                int tc = tv.getCurrentTextColor();
                boolean isSub = (tv.getTextSize() <= dpF(ctx, 13.5f));
                Typeface wantTf = getCouiSansTypeface(!isSub);
                if (tv.getTypeface() != wantTf) {
                    tv.setTypeface(wantTf);
                }
                int targetCol = isSub ? subCol : titleCol;
                if (isMonetChromaticColor(tc) || (isDark && Color.red(tc) < 120)
                        || (!isDark && Color.red(tc) > 210)) {
                    tv.setTextColor(targetCol);
                }
            } else if (c instanceof ImageView) {
                ImageView iv = (ImageView) c;
                replaceSuggestionIconWithFluent(iv, ctx, isDark, subCol, titleCol);
            }

            if (c instanceof ViewGroup) {
                neutralizeSearchTree((ViewGroup) c, ctx, isDark, canvasCol, cardCol, titleCol, subCol, depth + 1);
            }
        }
    }

    private static final java.util.IdentityHashMap<Drawable.ConstantState, Integer> sSuggestionIconProbeCache =
            new java.util.IdentityHashMap<>();

    private static void inspectSuggestionRowMetrics(View v, Context ctx, int[] outMetrics, int depth) {
        if (v == null || v.getVisibility() != View.VISIBLE || depth > 5) return;
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) {
                outMetrics[0]++; // visible non-empty text count
                if (((TextView) v).getLineCount() > 1) {
                    outMetrics[1] = 1; // multi-line text
                }
            }
        } else if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            Drawable d = iv.getDrawable();
            if (d != null && (iv.getWidth() >= dp(ctx, 36) || iv.getHeight() >= dp(ctx, 36))
                    && isColorfulSuggestionDrawable(iv, d)) {
                outMetrics[2] = 1; // large entity thumbnail
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                inspectSuggestionRowMetrics(vg.getChildAt(i), ctx, outMetrics, depth + 1);
            }
        }
    }

    /**
     * Native resources.arsc dimens (0x7f080a1a=48dp, 0x7f080a32=40dp, 0x7f080a33=52dp) already measure
     * 1-line suggestion rows at exact 48.0dp (156px) and 2-line entity rows comfortably unclipped from frame 0.
     * Avoid mutating paddingTop/Bottom post-layout on clickable rows (which caused vertical jumping on recycled
     * ViewHolders during rapid typing); tighten non-clickable section headers only.
     */
    private static void tightenSuggestionRowSpacing(View row, Context ctx) {
        if (row == null || ctx == null) return;
        boolean isHeader = !row.isClickable() && !row.hasOnClickListeners();
        if (isHeader) {
            int headerMinH = dp(ctx, 32);
            if (row.getMinimumHeight() != headerMinH) row.setMinimumHeight(headerMinH);
            int padT = dp(ctx, 8);
            int padB = dp(ctx, 2);
            if (row.getPaddingTop() != padT || row.getPaddingBottom() != padB) {
                row.setPadding(row.getPaddingLeft(), padT, row.getPaddingRight(), padB);
            }
        }
    }
    private static Bitmap sIconProbeBmp;
    private static Canvas sIconProbeCanvas;

    private static boolean isColorfulSuggestionDrawable(ImageView iv, Drawable d) {
        if (d == null) return false;
        if (d instanceof FluentIcons.FluentDrawable) return false;
        // Tinted ImageViews are always monochrome UI icons (never full-color favicons/entity photos).
        if (iv != null && iv.getImageTintList() != null) return false;
        if (d instanceof android.graphics.drawable.BitmapDrawable) {
            Bitmap bmp = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
            if (bmp == null || bmp.isRecycled()) return false;
            if (bmp.getConfig() == Bitmap.Config.ALPHA_8) return false;
            int w = bmp.getWidth(), h = bmp.getHeight();
            if (w <= 0 || h <= 0) return false;
            int stepX = Math.max(1, w / 5);
            int stepY = Math.max(1, h / 5);
            int minLum = 255, maxLum = 0;
            for (int y = stepY / 2; y < h; y += stepY) {
                for (int x = stepX / 2; x < w; x += stepX) {
                    int px = bmp.getPixel(x, y);
                    if (Color.alpha(px) < 40) continue;
                    int r = Color.red(px), g = Color.green(px), b = Color.blue(px);
                    if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) >= 22) {
                        return true;
                    }
                    int lum = (r * 30 + g * 59 + b * 11) / 100;
                    if (lum < minLum) minLum = lum;
                    if (lum > maxLum) maxLum = lum;
                }
            }
            // Only preserve B&W photos with real tonal range (e.g. band photo); flat monochrome PNG icons
            // (like Material 96x96 ic_share) have maxLum - minLum < 30 and MUST be replaced with Fluent!
            return (w >= 64 && h >= 64 && (maxLum - minLum) >= 55);
        }
        String cn = d.getClass().getName();
        return cn.contains("RoundedBitmap") || cn.contains("TransitionDrawable");
    }

    private static int probeMonochromeSuggestionIcon(Drawable d, boolean isRightAction) {
        Drawable.ConstantState cs = (d != null) ? d.getConstantState() : null;
        if (cs != null) {
            Integer cached = sSuggestionIconProbeCache.get(cs);
            if (cached != null) return cached;
        }
        int result = isRightAction ? FluentIcons.ARROW_UP_LEFT : FluentIcons.SEARCH_REGULAR;
        try {
            if (sIconProbeBmp == null) {
                sIconProbeBmp = Bitmap.createBitmap(24, 24, Bitmap.Config.ALPHA_8);
                sIconProbeCanvas = new Canvas(sIconProbeBmp);
            }
            sIconProbeBmp.eraseColor(0);
            Rect prevBounds = new Rect(d.getBounds());
            d.setBounds(0, 0, 24, 24);
            d.draw(sIconProbeCanvas);
            d.setBounds(prevBounds);
            if (isRightAction) {
                int rightMid = Color.alpha(sIconProbeBmp.getPixel(18, 12)) + Color.alpha(sIconProbeBmp.getPixel(19, 12));
                int topLeft = Color.alpha(sIconProbeBmp.getPixel(6, 6)) + Color.alpha(sIconProbeBmp.getPixel(7, 7));
                int botRight = Color.alpha(sIconProbeBmp.getPixel(18, 18)) + Color.alpha(sIconProbeBmp.getPixel(17, 17));
                if (rightMid > 80 && topLeft < 40) {
                    result = FluentIcons.OPEN;
                } else if (topLeft > 40 && botRight > 40) {
                    result = FluentIcons.ARROW_UP_LEFT;
                }
            } else {
                // History clock hands cross dead-center (12,12); magnifying glass lens is hollow at (9..11, 9..11).
                int centerA = Color.alpha(sIconProbeBmp.getPixel(12, 12))
                        + Color.alpha(sIconProbeBmp.getPixel(12, 11))
                        + Color.alpha(sIconProbeBmp.getPixel(11, 12));
                int lensHollowA = Color.alpha(sIconProbeBmp.getPixel(9, 9))
                        + Color.alpha(sIconProbeBmp.getPixel(10, 10));
                int handleA = Color.alpha(sIconProbeBmp.getPixel(19, 19))
                        + Color.alpha(sIconProbeBmp.getPixel(18, 18));
                if (centerA > 90 && handleA < 60) {
                    result = FluentIcons.HISTORY;
                } else if (lensHollowA < 30 && handleA > 60) {
                    result = FluentIcons.SEARCH_REGULAR;
                }
            }
        } catch (Throwable ignored) {}
        if (cs != null && sSuggestionIconProbeCache.size() < 64) {
            sSuggestionIconProbeCache.put(cs, result);
        }
        return result;
    }

    private static void replaceSuggestionIconWithFluent(ImageView iv, Context ctx, boolean isDark, int subCol, int titleCol) {
        Drawable d = iv.getDrawable();
        if (d == null) return;
        int iconCol = isDark ? 0xB8FFFFFF : 0x8F000000;
        if (d instanceof FluentIcons.FluentDrawable) {
            ((FluentIcons.FluentDrawable) d).setColor(iconCol);
            if (iv.getImageTintList() != null) iv.setImageTintList(null);
            return;
        }
        if (isColorfulSuggestionDrawable(iv, d)) return;

        CharSequence cd = iv.getContentDescription();
        String desc = (cd != null) ? cd.toString().toLowerCase(java.util.Locale.ROOT) : "";
        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int[] loc = new int[2];
        iv.getLocationOnScreen(loc);
        boolean isRightAction = (loc[0] > screenW * 0.42f) || iv.isClickable() || iv.hasOnClickListeners();

        int fluentId = -1;
        if (desc.contains("share") || desc.contains("bagikan") || desc.contains("berbagi")) {
            fluentId = FluentIcons.SHARE;
        } else if (desc.contains("copy") || desc.contains("salin")) {
            fluentId = FluentIcons.COPY;
        } else if (desc.contains("edit") || desc.contains("ubah") || desc.contains("sunting")) {
            fluentId = FluentIcons.EDIT;
        } else if (desc.contains("switch") || desc.contains("beralih") || desc.contains("tab")) {
            fluentId = FluentIcons.OPEN;
        } else if (desc.contains("clear") || desc.contains("remove") || desc.contains("delete") || desc.contains("hapus")) {
            fluentId = FluentIcons.DISMISS;
        } else if (desc.contains("append") || desc.contains("refine") || desc.contains("tambahkan") || desc.contains("insert")) {
            fluentId = FluentIcons.ARROW_UP_LEFT;
        } else if (desc.contains("history") || desc.contains("riwayat") || desc.contains("recent")) {
            fluentId = FluentIcons.HISTORY;
        } else if (desc.contains("bookmark") || desc.contains("star")) {
            fluentId = FluentIcons.BOOKMARK_STAR;
        } else if (desc.contains("globe") || desc.contains("link") || desc.contains("url")) {
            fluentId = FluentIcons.LINK;
        } else if (isRightAction) {
            // Check if sibling action cluster has 3 buttons (EditUrlSuggestion: Share, Copy, Edit)
            ViewParent p = iv.getParent();
            if (p instanceof ViewGroup) {
                ViewGroup pg = (ViewGroup) p;
                int rightCount = 0;
                int myIdx = -1;
                for (int i = 0; i < pg.getChildCount(); i++) {
                    View sib = pg.getChildAt(i);
                    if (sib instanceof ImageView && sib.getVisibility() == View.VISIBLE) {
                        int[] sl = new int[2];
                        sib.getLocationOnScreen(sl);
                        if (sl[0] > screenW * 0.42f || sib.isClickable()) {
                            if (sib == iv) myIdx = rightCount;
                            rightCount++;
                        }
                    }
                }
                if (rightCount == 3 && myIdx >= 0) {
                    fluentId = (myIdx == 0) ? FluentIcons.SHARE
                            : (myIdx == 1 ? FluentIcons.COPY : FluentIcons.EDIT);
                }
            }
            if (fluentId < 0) {
                fluentId = probeMonochromeSuggestionIcon(d, true);
            }
        } else {
            fluentId = probeMonochromeSuggestionIcon(d, false);
        }

        if (fluentId >= 0) {
            float szDp = isRightAction ? 19.5f : 20f;
            if (iv.getImageTintList() != null) iv.setImageTintList(null);
            iv.clearColorFilter();
            if (iv.getScaleType() != ImageView.ScaleType.CENTER) {
                iv.setScaleType(ImageView.ScaleType.CENTER);
            }
            Object cached = iv.getTag(0x7f01072d);
            if (cached instanceof FluentIcons.FluentDrawable
                    && ((FluentIcons.FluentDrawable) cached).getIconId() == fluentId) {
                ((FluentIcons.FluentDrawable) cached).setColor(iconCol);
                iv.setImageDrawable((Drawable) cached);
            } else {
                FluentIcons.FluentDrawable fd = new FluentIcons.FluentDrawable(ctx, fluentId, szDp, iconCol);
                iv.setTag(0x7f01072d, fd);
                iv.setImageDrawable(fd);
            }
        }
    }

    // =========================================================================
    // Sonner-Style Max-Rounded Capsule Toast Positioned Cleanly Above Navmenu
    // =========================================================================

    private static final String SONNER_LAST_KEY_TAG = "coui_sonner_last_key";

    /**
     * Smali hook (Lbwe.a()V — SnackbarView.adjustViewPosition):
     * Computes bottom margin so "Closed <tab>" and all browser toasts float cleanly ABOVE
     * our 3-piece bottom navmenu + system navigation bar insets (zero overlap ever).
     */
    public static int adjustSonnerSnackbarBottomMargin(View container, int origBottomMarginPx) {
        if (container == null) return origBottomMarginPx;
        try {
            Context ctx = container.getContext();
            CouiLiquidGlassNavBar nav = resolveActiveNavBar(container);
            int minClearance;
            if (nav != null && nav.isAttachedToWindow() && nav.getHeight() > 0 && nav.getAlpha() > 0.05f) {
                // nav.getHeight() already spans system nav bar padding + 58dp bar + top padding
                minClearance = nav.getHeight() + dp(ctx, 10);
            } else {
                int navInset = 0;
                if (Build.VERSION.SDK_INT >= 30) {
                    WindowInsets wi = container.getRootWindowInsets();
                    if (wi != null) {
                        navInset = wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
                    }
                }
                minClearance = navInset + dp(ctx, 88);
            }
            return Math.max(origBottomMarginPx, minClearance);
        } catch (Throwable t) {
            return origBottomMarginPx;
        }
    }

    /**
     * Smali hook (Lbwe.f(Ldve;Z)Z — SnackbarView.updateInternal):
     * Restyles Chromium's Monet snackbar into a Sonner-inspired (github.com/emilkowalski/sonner)
     * maximum-pill-radius (999dp) COUI capsule toast positioned cleanly above the floating navmenu.
     */
    public static void styleSonnerSnackbar(View container, View root, TextView msgView,
            TextView actionBtn, ImageView iconView) {
        if (container == null || root == null) return;
        try {
            ObreezeConnectivityToast.avoid(container);
            Context ctx = container.getContext();
            boolean dark = isDarkMode(ctx);
            int maxRadiusPx = dp(ctx, 999);
            int strokePx = Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.65f));

            // 1. Center-aligned floating capsule container above navmenu
            ViewGroup.LayoutParams clp = container.getLayoutParams();
            if (clp instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) clp;
                int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
                int maxW = Math.max(dp(ctx, 240), screenW - dp(ctx, 32));
                if (flp.width > maxW || flp.width == ViewGroup.LayoutParams.MATCH_PARENT) {
                    flp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                }
                flp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                flp.leftMargin = dp(ctx, 16);
                flp.rightMargin = dp(ctx, 16);
                flp.bottomMargin = adjustSonnerSnackbarBottomMargin(container, flp.bottomMargin);
                container.setLayoutParams(flp);
            }
            if (container instanceof ViewGroup) {
                ((ViewGroup) container).setClipToPadding(false);
                ((ViewGroup) container).setClipChildren(false);
            }
            container.setElevation(dpF(ctx, 12f));

            // 2. Sonner max-rounded capsule surface (999dp radius, COUI surface + 1px hairline border)
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setShape(GradientDrawable.RECTANGLE);
            pillBg.setCornerRadius(maxRadiusPx);
            pillBg.setColor(dark ? 0xFF262629 : 0xFFFFFFFF);
            pillBg.setStroke(strokePx, dark ? 0x24FFFFFF : 0x18000000);
            root.setBackgroundTintList(null);
            root.setBackground(pillBg);
            root.setElevation(dpF(ctx, 10f));
            if (Build.VERSION.SDK_INT >= 28) {
                root.setOutlineSpotShadowColor(dark ? 0x66000000 : 0x26000000);
                root.setOutlineAmbientShadowColor(dark ? 0x33000000 : 0x12000000);
            }
            root.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int h = view.getHeight();
                    outline.setRoundRect(0, 0, view.getWidth(), h, h * 0.5f);
                    outline.setAlpha(1f);
                }
            });
            root.setClipToOutline(false);
            boolean hasAction = (actionBtn != null && actionBtn.getVisibility() == View.VISIBLE);
            root.setPadding(
                    dp(ctx, 14),
                    dp(ctx, 8),
                    hasAction ? dp(ctx, 8) : dp(ctx, 16),
                    dp(ctx, 8)
            );
            root.setMinimumHeight(dp(ctx, 48));

            // 3. Crisp neutral COUI Fluent icon (show tab icon if Chromium didn't supply one)
            if (iconView != null) {
                int iconCol = dark ? 0xF0FFFFFF : 0xFF191919;
                if (iconView.getVisibility() != View.VISIBLE || iconView.getDrawable() == null) {
                    iconView.setVisibility(View.VISIBLE);
                    iconView.setImageDrawable(new FluentIcons.FluentDrawable(ctx, FluentIcons.TABS_REGULAR, 18f, iconCol));
                }
                iconView.setImageTintList(ColorStateList.valueOf(iconCol));
                ViewGroup.LayoutParams ilp = iconView.getLayoutParams();
                if (ilp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams imlp = (ViewGroup.MarginLayoutParams) ilp;
                    imlp.width = dp(ctx, 20);
                    imlp.height = dp(ctx, 20);
                    imlp.setMarginStart(0);
                    imlp.setMarginEnd(dp(ctx, 10));
                    imlp.topMargin = 0;
                    imlp.bottomMargin = 0;
                    iconView.setLayoutParams(imlp);
                }
            }

            // 4. Crisp Sonner message label (100% neutral COUI, zero Monet tint, zero Chromium XML margin bloat)
            if (msgView != null) {
                msgView.setTextColor(dark ? 0xF5FFFFFF : 0xFF141414);
                msgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                msgView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                msgView.setMaxLines(1);
                msgView.setEllipsize(TextUtils.TruncateAt.END);
                msgView.setPadding(0, 0, 0, 0);
                ViewGroup.LayoutParams mlp = msgView.getLayoutParams();
                if (mlp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mmlp = (ViewGroup.MarginLayoutParams) mlp;
                    mmlp.setMarginStart(0);
                    mmlp.setMarginEnd(0);
                    mmlp.topMargin = 0;
                    mmlp.bottomMargin = 0;
                    msgView.setLayoutParams(mmlp);
                }
                int maxMsgW = Math.max(dp(ctx, 140),
                        ctx.getResources().getDisplayMetrics().widthPixels - dp(ctx, hasAction ? 168 : 96));
                msgView.setMaxWidth(maxMsgW);
            }

            // 5. High-contrast Sonner full-capsule Undo action button (999dp corners)
            if (actionBtn != null && hasAction) {
                GradientDrawable btnBg = new GradientDrawable();
                btnBg.setShape(GradientDrawable.RECTANGLE);
                btnBg.setCornerRadius(maxRadiusPx);
                btnBg.setColor(dark ? 0xFFF2F2F5 : 0xFF18181B);
                GradientDrawable rippleMask = new GradientDrawable();
                rippleMask.setShape(GradientDrawable.RECTANGLE);
                rippleMask.setCornerRadius(maxRadiusPx);
                rippleMask.setColor(0xFFFFFFFF);
                actionBtn.setBackgroundTintList(null);
                actionBtn.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(dark ? 0x26000000 : 0x33FFFFFF), btnBg, rippleMask));
                actionBtn.setTextColor(dark ? 0xFF141414 : 0xFFFFFFFF);
                actionBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                actionBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                actionBtn.setAllCaps(false);
                actionBtn.setMinHeight(dp(ctx, 32));
                actionBtn.setMinimumHeight(dp(ctx, 32));
                actionBtn.setMinWidth(0);
                actionBtn.setMinimumWidth(0);
                actionBtn.setGravity(Gravity.CENTER);
                actionBtn.setPadding(dp(ctx, 14), dp(ctx, 6), dp(ctx, 14), dp(ctx, 6));
                ViewGroup.LayoutParams blp = actionBtn.getLayoutParams();
                if (blp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams bmlp = (ViewGroup.MarginLayoutParams) blp;
                    bmlp.setMarginStart(dp(ctx, 10));
                    bmlp.setMarginEnd(0);
                    bmlp.topMargin = 0;
                    bmlp.bottomMargin = 0;
                    actionBtn.setLayoutParams(bmlp);
                }
            }

            // 6. Smooth Sonner spring slide-up entrance on fresh toast
            String key = (msgView != null && msgView.getText() != null ? msgView.getText().toString() : "")
                    + "|" + (hasAction && actionBtn.getText() != null ? actionBtn.getText().toString() : "");
            Object prevKey = root.getTag(ID_SNACKBAR);
            if (!key.equals(prevKey)) {
                root.setTag(ID_SNACKBAR, key);
                root.animate().cancel();
                root.setAlpha(0f);
                root.setScaleX(0.92f);
                root.setScaleY(0.92f);
                root.setTranslationY(dpF(ctx, 22f));
                root.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .translationY(0f)
                        .setDuration(260L)
                        .setInterpolator(new OvershootInterpolator(1.05f))
                        .start();
            }
        } catch (Throwable t) {
            Log.w(TAG, "styleSonnerSnackbar failed", t);
        }
    }

    // =========================================================================
    // FIX 1 — COUI Inverted Top-Slide Floating Flyout for Page Info
    //         (1:1 OplusScreenRecorder Frame Rate Selector Aesthetics & Motion)
    // =========================================================================

    private static final int ID_PAGE_INFO_URL_WRAPPER = 0x7f010966;
    private static final int ID_PAGE_INFO_TRUNCATED_URL = 0x7f010964;
    private static final int ID_PAGE_INFO_URL = 0x7f010965;
    private static final int ID_PAGE_INFO_CLOSE = 0x7f010950;
    private static final int ID_PAGE_INFO_WRAPPER = 0x7f010967;
    private static final int ID_PAGE_INFO_CONTENT = 0x7f010955;
    private static final int ID_PAGE_INFO_SUBPAGE_HEADER = 0x7f010961;
    private static final int ID_PAGE_INFO_SUBPAGE_TITLE = 0x7f010962;
    private static final int ID_PAGE_INFO_SUBPAGE_BACK = 0x7f010ca5;
    private static final int ID_PAGE_INFO_CONNECTION_ROW = 0x7f010952;
    private static final int ID_PAGE_INFO_COOKIES_ROW = 0x7f010956;
    private static final int ID_PAGE_INFO_PERMISSIONS_ROW = 0x7f01095c;
    private static final int ID_PAGE_INFO_ROW_ICON = 0x7f01095d;
    private static final int ID_PAGE_INFO_ROW_TITLE = 0x7f01095f;
    private static final int ID_PAGE_INFO_ROW_SUBTITLE = 0x7f01095e;
    private static final int ID_PAGE_INFO_ROW_WRAPPER = 0x7f010960;
    private static final int ID_PAGE_INFO_DIVIDER = 0x7f010957;

    private static final String PAGE_INFO_STYLED_TAG = "coui_page_info_styled";
    private static final String PAGE_INFO_DIVIDER_TAG = "coui_page_info_div_styled";
    // Exact ColorOS 17 OplusScreenRecorder coui_bottom_dialog_enter (0x7f01000c) & coui_ease (0x7f010032) curves
    private static final PathInterpolator COUI_SHEET_ENTER_INTERP = new PathInterpolator(0.30f, 0.0f, 0.10f, 1.0f);
    private static final PathInterpolator COUI_SHEET_EXIT_INTERP = new PathInterpolator(0.33f, 0.0f, 0.67f, 1.0f);

    /**
     * Smali hook (Lh1b;.a(ZLd1b;)Landroid/animation/Animator;):
     * Transforms Chromium's stock top-attached Material Page Info sheet into an inverted top-slide
     * ColorOS 17 COUI floating glass flyout positioned strictly BELOW the address bar (never covering it),
     * with 100% Fluent UI icons, synchronized hardware COUI glass blur, and 1:1 OplusScreenRecorder motion.
     */
    public static Animator enhancePageInfoAnimator(final Dialog dialog, final View scrollView,
            final boolean isEnter, Animator origAnim) {
        if (dialog == null || scrollView == null) return origAnim;
        try {
            final Context ctx = scrollView.getContext();
            final boolean dark = isDarkMode(ctx);
            final Window w = dialog.getWindow();

            if (isEnter) {
                // 1. Measure live address bar bottom so Page Info sits strictly BELOW it (+10dp gap)
                int anchorBottomPx = dp(ctx, 96);
                CouiLiquidGlassNavBar nav = resolveActiveNavBar(null);
                if (nav != null) {
                    View root = nav.getRootView();
                    View locBar = (root != null) ? root.findViewById(ID_LOCATION_BAR) : null;
                    if (locBar != null && locBar.isShown() && locBar.getHeight() > 0) {
                        int[] loc = new int[2];
                        locBar.getLocationOnScreen(loc);
                        anchorBottomPx = loc[1] + locBar.getHeight();
                    } else if (nav.cachedControlContainer != null && nav.cachedControlContainer.getHeight() > 0) {
                        int[] loc = new int[2];
                        nav.cachedControlContainer.getLocationOnScreen(loc);
                        anchorBottomPx = loc[1] + nav.cachedControlContainer.getHeight() - dp(ctx, 8);
                    }
                }
                final int cardTopY = anchorBottomPx + dp(ctx, 12);

                // 2. Configure Dialog Window WITHOUT mutating FLAG_LAYOUT_IN_SCREEN / lp.height after show()!
                //    Changing layout-in-screen flags post-show triggers an async 130px WindowManager relayout
                //    mid-animation. Keeping the window anchored and offsetting scrollView.topMargin by
                //    (cardTopY - parentLoc[1]) locks card + hardware blur pixel-for-pixel from Frame 0!
                if (w != null) {
                    w.setWindowAnimations(0);
                    w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                    w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                    WindowManager.LayoutParams lp = w.getAttributes();
                    lp.dimAmount = dark ? 0.40f : 0.22f;
                    w.setAttributes(lp);
                    View decor = w.getDecorView();
                    if (decor != null) {
                        decor.setBackground(null);
                        if (decor instanceof ViewGroup) {
                            ((ViewGroup) decor).setClipChildren(false);
                            ((ViewGroup) decor).setClipToPadding(false);
                        }
                    }
                }

                // 3. Style scrollView as ColorOS 17 floating frosted COUI card anchored strictly at screen y = cardTopY
                final int marginH = dp(ctx, 16);
                final float radiusPx = dpF(ctx, 22f);
                int parentTopY = 0;
                if (scrollView.getParent() instanceof View) {
                    int[] pl = new int[2];
                    ((View) scrollView.getParent()).getLocationOnScreen(pl);
                    parentTopY = pl[1];
                }
                final int relTopMargin = Math.max(0, cardTopY - parentTopY);
                scrollView.setPadding(0, 0, 0, 0);
                ViewGroup.LayoutParams slp = scrollView.getLayoutParams();
                if (slp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) slp;
                    flp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                    flp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    flp.leftMargin = marginH;
                    flp.rightMargin = marginH;
                    flp.topMargin = relTopMargin;
                    flp.bottomMargin = dp(ctx, 16);
                    scrollView.setLayoutParams(flp);
                } else if (slp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) slp;
                    mlp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    mlp.leftMargin = marginH;
                    mlp.rightMargin = marginH;
                    mlp.topMargin = relTopMargin;
                    mlp.bottomMargin = dp(ctx, 16);
                    scrollView.setLayoutParams(mlp);
                } else {
                    scrollView.setPadding(marginH, 0, marginH, 0);
                }
                if (scrollView.getParent() instanceof ViewGroup) {
                    ViewGroup p = (ViewGroup) scrollView.getParent();
                    p.setBackground(null);
                    p.setPadding(0, 0, 0, 0);
                    p.setClipChildren(false);
                    p.setClipToPadding(false);
                    if (!p.hasOnClickListeners()) {
                        p.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                try { dialog.dismiss(); } catch (Throwable ignored) {}
                            }
                        });
                    }
                }

                // 4. Unclipped COUI top-down floating entrance strictly below address bar:
                //    topMargin = anchorBottomPx + 12dp & slideDist = 12dp -> card top is ALWAYS >= anchorBottomPx
                //    with ZERO setClipBounds slicing, keeping all 4 22dp rounded corners intact on every frame!
                final float slideDist = dpF(ctx, 12f);
                scrollView.setClipBounds(null);
                scrollView.setPivotX(scrollView.getWidth() > 0 ? scrollView.getWidth() * 0.5f : dpF(ctx, 180f));
                scrollView.setPivotY(0f);
                scrollView.setTranslationY(-slideDist);
                scrollView.setAlpha(0f);
                scrollView.setScaleX(0.96f);
                scrollView.setScaleY(0.96f);

                boolean blurActive = setContextMenuBlurTarget(scrollView, 22f, 22);
                int strokePx = Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.65f));
                GradientDrawable cardBg = new GradientDrawable();
                cardBg.setShape(GradientDrawable.RECTANGLE);
                cardBg.setCornerRadius(radiusPx);
                cardBg.setColor(dark
                        ? (blurActive ? 0xD21E1E22 : 0xF5242428)
                        : (blurActive ? 0xD8F8F8FA : 0xFAFFFFFF));
                cardBg.setStroke(strokePx, dark ? 0x26FFFFFF : 0x1A000000);
                scrollView.setBackgroundTintList(null);
                scrollView.setBackground(cardBg);
                scrollView.setElevation(dpF(ctx, 14f));
                if (Build.VERSION.SDK_INT >= 28) {
                    scrollView.setOutlineSpotShadowColor(dark ? 0x70000000 : 0x28000000);
                    scrollView.setOutlineAmbientShadowColor(dark ? 0x38000000 : 0x14000000);
                }
                scrollView.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        if (view.getWidth() > 0 && view.getHeight() > 0) {
                            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                        }
                    }
                });
                scrollView.setClipToOutline(true);

                // 5. Style all Page Info rows, COUI inset dividers, typography & 100% Fluent UI icons
                stylePageInfoTree(scrollView, ctx, dark);
                if (!PAGE_INFO_STYLED_TAG.equals(scrollView.getTag())) {
                    scrollView.setTag(PAGE_INFO_STYLED_TAG);
                    scrollView.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                        @Override
                        public void onLayoutChange(View v, int l, int t, int r, int b,
                                int ol, int ot, int orr, int ob) {
                            if (v.isShown()) {
                                if (v.getWidth() > 0) {
                                    v.setPivotX(v.getWidth() * 0.5f);
                                    v.setPivotY(0f);
                                }
                                stylePageInfoTree(v, ctx, isDarkMode(ctx));
                                v.invalidateOutline();
                                updateContextMenuBlur();
                            }
                        }
                    });
                    scrollView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                        @Override public void onViewAttachedToWindow(View v) {}
                        @Override public void onViewDetachedFromWindow(View v) {
                            v.setClipBounds(null);
                            clearContextMenuBlurTarget(v);
                        }
                    });
                }

                ObjectAnimator ty = ObjectAnimator.ofFloat(scrollView, View.TRANSLATION_Y, -slideDist, 0f);
                ObjectAnimator al = ObjectAnimator.ofFloat(scrollView, View.ALPHA, 0f, 1f);
                ObjectAnimator sx = ObjectAnimator.ofFloat(scrollView, View.SCALE_X, 0.96f, 1f);
                ObjectAnimator sy = ObjectAnimator.ofFloat(scrollView, View.SCALE_Y, 0.96f, 1f);
                ty.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override public void onAnimationUpdate(ValueAnimator animation) {
                        if (scrollView.getWidth() > 0) {
                            scrollView.setPivotX(scrollView.getWidth() * 0.5f);
                        }
                        updateContextMenuBlur();
                    }
                });
                AnimatorSet set = new AnimatorSet();
                set.playTogether(ty, al, sx, sy);
                set.setDuration(250L);
                set.setStartDelay(0L);
                set.setInterpolator(COUI_SHEET_ENTER_INTERP);
                set.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        scrollView.setTranslationY(0f);
                        scrollView.setAlpha(1f);
                        scrollView.setScaleX(1f);
                        scrollView.setScaleY(1f);
                        scrollView.setClipBounds(null);
                        stylePageInfoTree(scrollView, ctx, isDarkMode(ctx));
                        updateContextMenuBlur();
                    }
                });
                return set;
            } else {
                // Smooth unclipped COUI top-slide-up exit (200ms, rounded corners intact on every frame)
                final float slideDist = dpF(ctx, 12f);
                scrollView.setClipBounds(null);
                if (scrollView.getWidth() > 0) {
                    scrollView.setPivotX(scrollView.getWidth() * 0.5f);
                    scrollView.setPivotY(0f);
                }
                ObjectAnimator ty = ObjectAnimator.ofFloat(scrollView, View.TRANSLATION_Y, scrollView.getTranslationY(), -slideDist);
                ObjectAnimator al = ObjectAnimator.ofFloat(scrollView, View.ALPHA, scrollView.getAlpha(), 0f);
                ObjectAnimator sx = ObjectAnimator.ofFloat(scrollView, View.SCALE_X, scrollView.getScaleX(), 0.96f);
                ObjectAnimator sy = ObjectAnimator.ofFloat(scrollView, View.SCALE_Y, scrollView.getScaleY(), 0.96f);
                ty.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override public void onAnimationUpdate(ValueAnimator animation) {
                        updateContextMenuBlur();
                    }
                });
                AnimatorSet set = new AnimatorSet();
                set.playTogether(ty, al, sx, sy);
                set.setDuration(200L);
                set.setStartDelay(0L);
                set.setInterpolator(COUI_SHEET_EXIT_INTERP);
                set.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) {
                        scrollView.setClipBounds(null);
                        clearContextMenuBlurTarget(scrollView);
                    }
                    @Override public void onAnimationCancel(Animator animation) {
                        scrollView.setClipBounds(null);
                        clearContextMenuBlurTarget(scrollView);
                    }
                });
                return set;
            }
        } catch (Throwable t) {
            Log.w(TAG, "enhancePageInfoAnimator failed", t);
            return origAnim;
        }
    }

    private static void stylePageInfoTree(View root, Context ctx, boolean dark) {
        if (root == null || ctx == null) return;
        int primaryText = dark ? 0xF5FFFFFF : 0xFF141414;
        int secondaryText = dark ? 0x9EFFFFFF : 0xFF686D74;
        int iconCol = dark ? 0xDEFFFFFF : 0xD9191919;
        int dividerCol = dark ? 0x1AFFFFFF : 0x14000000;
        int padH = dp(ctx, 20);

        // Strip opaque inner LinearLayout background from res/KP.xml so frosted card shows uniformly
        if (root instanceof ViewGroup && ((ViewGroup) root).getChildCount() > 0) {
            View inner = ((ViewGroup) root).getChildAt(0);
            if (inner != null) {
                inner.setBackground(null);
                inner.setPadding(0, dp(ctx, 6), 0, dp(ctx, 10));
            }
        }

        // URL Header & Subpage Header
        View urlWrap = root.findViewById(ID_PAGE_INFO_URL_WRAPPER);
        if (urlWrap != null) {
            urlWrap.setBackground(null);
            urlWrap.setPadding(padH, dp(ctx, 8), padH, dp(ctx, 6));
        }
        View truncUrl = root.findViewById(ID_PAGE_INFO_TRUNCATED_URL);
        if (truncUrl instanceof TextView) {
            TextView tv = (TextView) truncUrl;
            tv.setTextColor(primaryText);
            tv.setTypeface(getCouiSansTypeface(true));
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        }
        View fullUrl = root.findViewById(ID_PAGE_INFO_URL);
        if (fullUrl instanceof TextView) {
            TextView tv = (TextView) fullUrl;
            tv.setTextColor(primaryText);
            tv.setTypeface(getCouiSansTypeface(true));
        }
        View subHdr = root.findViewById(ID_PAGE_INFO_SUBPAGE_HEADER);
        if (subHdr != null) {
            subHdr.setBackground(null);
            subHdr.setPadding(dp(ctx, 12), dp(ctx, 6), padH, dp(ctx, 6));
        }
        View subTitle = root.findViewById(ID_PAGE_INFO_SUBPAGE_TITLE);
        if (subTitle instanceof TextView) {
            TextView tv = (TextView) subTitle;
            tv.setTextColor(primaryText);
            tv.setTypeface(getCouiSansTypeface(true));
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        }
        View backBtn = root.findViewById(ID_PAGE_INFO_SUBPAGE_BACK);
        if (backBtn instanceof ImageView) {
            setFluentIconCached((ImageView) backBtn, ctx, FluentIcons.BACK, 20f, iconCol);
        }
        View closeBtn = root.findViewById(ID_PAGE_INFO_CLOSE);
        if (closeBtn instanceof ImageView) {
            setFluentIconCached((ImageView) closeBtn, ctx, FluentIcons.DISMISS, 18f, iconCol);
        }

        // Recursively style rows, dividers, text & replace every stock Material icon with Fluent UI
        walkPageInfoNode(root, ctx, dark, primaryText, secondaryText, iconCol, dividerCol, 0);
    }

    private static void setFluentIconCached(ImageView iv, Context ctx, int iconId, float sizeDp, int color) {
        if (iv == null || ctx == null) return;
        if (iv.getImageTintList() != null) iv.setImageTintList(null);
        iv.clearColorFilter();
        if (iv.getScaleType() != ImageView.ScaleType.CENTER) {
            iv.setScaleType(ImageView.ScaleType.CENTER);
        }
        Drawable cur = iv.getDrawable();
        if (cur instanceof FluentIcons.FluentDrawable && ((FluentIcons.FluentDrawable) cur).getIconId() == iconId) {
            ((FluentIcons.FluentDrawable) cur).setColor(color);
            return;
        }
        iv.setImageDrawable(new FluentIcons.FluentDrawable(ctx, iconId, sizeDp, color));
    }

    private static void walkPageInfoNode(View v, Context ctx, boolean dark,
            int primaryText, int secondaryText, int iconCol, int dividerCol, int depth) {
        if (v == null || depth > 9 || v.getVisibility() == View.GONE) return;
        int id = v.getId();

        // 1. Style LinearLayout middle dividers (res/MJ.xml page_info_row_wrapper & subpages) with
        //    ColorOS 17 InsetDrawable hairlines — NEVER touching left/right card edges, ZERO divider above first/below last!
        if (v instanceof LinearLayout) {
            LinearLayout ll = (LinearLayout) v;
            if (id == ID_PAGE_INFO_ROW_WRAPPER || ll.getShowDividers() != LinearLayout.SHOW_DIVIDER_NONE) {
                String wantKey = PAGE_INFO_DIVIDER_TAG + ":" + dividerCol + ":" + (id == ID_PAGE_INFO_ROW_WRAPPER);
                if (!wantKey.equals(ll.getTag(ID_PAGE_INFO_DIVIDER))) {
                    int startIns = (id == ID_PAGE_INFO_ROW_WRAPPER) ? dp(ctx, 56) : dp(ctx, 20);
                    int endIns = dp(ctx, 20);
                    int hPx = Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.65f));
                    GradientDrawable line = new GradientDrawable();
                    line.setShape(GradientDrawable.RECTANGLE);
                    line.setColor(dividerCol);
                    line.setSize(-1, hPx);
                    ll.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
                    ll.setDividerPadding(0);
                    ll.setDividerDrawable(new InsetDrawable(line, startIns, 0, endIns, 0));
                    ll.setTag(ID_PAGE_INFO_DIVIDER, wantKey);
                }
            }
        }

        // 2. Style explicit View hairline dividers (laid-out OR pre-layout lp.height <= 2dp) with clean 20dp insets
        ViewGroup.LayoutParams rawLp = v.getLayoutParams();
        boolean isThinView = (v.getClass() == View.class) && (
                (v.getHeight() > 0 && v.getHeight() <= dp(ctx, 2))
                || (rawLp != null && rawLp.height > 0 && rawLp.height <= dp(ctx, 2)));
        if (id == ID_PAGE_INFO_DIVIDER || isThinView) {
            // Never show a stray divider at the very top or very bottom of a container
            if (v.getParent() instanceof ViewGroup) {
                ViewGroup pvg = (ViewGroup) v.getParent();
                int firstVis = -1, lastVis = -1, myIdx = -1;
                for (int i = 0; i < pvg.getChildCount(); i++) {
                    View ch = pvg.getChildAt(i);
                    if (ch.getVisibility() == View.VISIBLE) {
                        if (firstVis < 0) firstVis = i;
                        lastVis = i;
                        if (ch == v) myIdx = i;
                    }
                }
                if (myIdx >= 0 && (myIdx == firstVis || myIdx == lastVis)) {
                    v.setVisibility(View.GONE);
                    return;
                }
            }
            v.setBackgroundColor(dividerCol);
            if (rawLp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams dmlp = (ViewGroup.MarginLayoutParams) rawLp;
                int ins = dp(ctx, 20);
                int hPx = Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.65f));
                if (dmlp.leftMargin != ins || dmlp.rightMargin != ins || dmlp.height != hPx) {
                    dmlp.leftMargin = ins;
                    dmlp.rightMargin = ins;
                    dmlp.height = hPx;
                    v.setLayoutParams(dmlp);
                }
            }
            return;
        }

        // Style PageInfoRowView rows & clickable items with COUI padding & ripple
        String clsName = v.getClass().getName();
        boolean isPageInfoRow = clsName.contains("PageInfoRowView")
                || id == ID_PAGE_INFO_CONNECTION_ROW
                || id == ID_PAGE_INFO_COOKIES_ROW
                || id == ID_PAGE_INFO_PERMISSIONS_ROW;
        if (isPageInfoRow && v instanceof ViewGroup) {
            ViewGroup row = (ViewGroup) v;
            int minH = dp(ctx, 56);
            if (row.getMinimumHeight() != minH) row.setMinimumHeight(minH);
            if (!(row.getBackground() instanceof RippleDrawable)) {
                GradientDrawable mask = new GradientDrawable();
                mask.setShape(GradientDrawable.RECTANGLE);
                mask.setCornerRadius(dpF(ctx, 14f));
                mask.setColor(0xFFFFFFFF);
                row.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(dark ? 0x1EFFFFFF : 0x10000000), null, mask));
            }
            // Identify row icon semantically from ID or title text -> 100% Fluent UI icons!
            View iconV = row.findViewById(ID_PAGE_INFO_ROW_ICON);
            View titleV = row.findViewById(ID_PAGE_INFO_ROW_TITLE);
            String titleStr = (titleV instanceof TextView && ((TextView) titleV).getText() != null)
                    ? ((TextView) titleV).getText().toString().toLowerCase(java.util.Locale.ROOT) : "";
            if (iconV instanceof ImageView) {
                int fid = FluentIcons.GLOBE;
                int fcol = iconCol;
                if (id == ID_PAGE_INFO_CONNECTION_ROW || titleStr.contains("connection") || titleStr.contains("secure")
                        || titleStr.contains("koneksi") || titleStr.contains("aman")) {
                    fid = titleStr.contains("not ") || titleStr.contains("tidak") ? FluentIcons.SHIELD : FluentIcons.LOCK;
                } else if (id == ID_PAGE_INFO_COOKIES_ROW || titleStr.contains("cookie") || titleStr.contains("site data")
                        || titleStr.contains("data situs")) {
                    fid = FluentIcons.COOKIE;
                } else if (id == ID_PAGE_INFO_PERMISSIONS_ROW || titleStr.contains("permission") || titleStr.contains("izin")) {
                    fid = FluentIcons.OPTIONS;
                } else if (titleStr.contains("visited") || titleStr.contains("history") || titleStr.contains("dikunjungi")
                        || titleStr.contains("terakhir")) {
                    fid = FluentIcons.HISTORY;
                } else if (titleStr.contains("about") || titleStr.contains("tentang")) {
                    fid = FluentIcons.GLOBE;
                } else if (titleStr.contains("ad") || titleStr.contains("iklan") || titleStr.contains("privacy")) {
                    fid = FluentIcons.SHIELD_CHECKMARK;
                }
                setFluentIconCached((ImageView) iconV, ctx, fid, 21f, fcol);
            }
        } else if (depth >= 2 && !(v instanceof Button) && !(v instanceof CompoundButton)) {
            Drawable bg = v.getBackground();
            if (bg instanceof ColorDrawable && ((ColorDrawable) bg).getColor() != Color.TRANSPARENT) {
                v.setBackground(null);
            }
        }

        if (v instanceof TextView && !(v instanceof CompoundButton)) {
            TextView tv = (TextView) v;
            boolean isSub = (id == ID_PAGE_INFO_ROW_SUBTITLE) || (tv.getTextSize() <= dpF(ctx, 13.5f));
            boolean isTitle = (id == ID_PAGE_INFO_ROW_TITLE) || (id == ID_PAGE_INFO_SUBPAGE_TITLE);
            Typeface tf = getCouiSansTypeface(!isSub);
            if (tv.getTypeface() != tf) tv.setTypeface(tf);
            if (v instanceof Button) {
                // Keep buttons crisp COUI pill/accent
                if (isMonetChromaticColor(tv.getCurrentTextColor())) {
                    tv.setTextColor(dark ? 0xFF60A5FA : 0xFF1A73E8);
                }
            } else if (isTitle || isSub || isMonetChromaticColor(tv.getCurrentTextColor())
                    || (dark && Color.red(tv.getCurrentTextColor()) < 120)
                    || (!dark && Color.red(tv.getCurrentTextColor()) > 210)) {
                tv.setTextColor(isSub ? secondaryText : primaryText);
            }
        } else if (v instanceof ImageView && id != ID_PAGE_INFO_ROW_ICON
                && id != ID_PAGE_INFO_SUBPAGE_BACK && id != ID_PAGE_INFO_CLOSE) {
            ImageView iv = (ImageView) v;
            Drawable d = iv.getDrawable();
            if (d != null && !isColorfulSuggestionDrawable(iv, d)) {
                CharSequence cd = iv.getContentDescription();
                String ds = (cd != null) ? cd.toString().toLowerCase(java.util.Locale.ROOT) : "";
                int[] ivLoc = new int[2];
                iv.getLocationOnScreen(ivLoc);
                int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
                boolean isTrailing = (ivLoc[0] > screenW * 0.55f);
                int fid = matchPageInfoFluentIcon(ds, isTrailing);
                if (fid < 0 && iv.getParent() instanceof ViewGroup) {
                    ViewGroup parentVg = (ViewGroup) iv.getParent();
                    int myIdx = parentVg.indexOfChild(iv);
                    if (!isTrailing && myIdx > 0 && myIdx >= parentVg.getChildCount() - 1
                            && iv.getLeft() > parentVg.getWidth() * 0.50f) {
                        isTrailing = true;
                    }
                    StringBuilder sibText = new StringBuilder();
                    collectNearbyText(parentVg, sibText, 0);
                    fid = matchPageInfoFluentIcon(sibText.toString().toLowerCase(java.util.Locale.ROOT), isTrailing);
                }
                if (fid >= 0) {
                    setFluentIconCached(iv, ctx, fid, 20f, iconCol);
                }
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                walkPageInfoNode(vg.getChildAt(i), ctx, dark, primaryText, secondaryText, iconCol, dividerCol, depth + 1);
            }
        }
    }

    private static void collectNearbyText(View v, StringBuilder out, int depth) {
        if (v == null || depth > 3 || v.getVisibility() == View.GONE) return;
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) {
                out.append(' ').append(t);
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectNearbyText(vg.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static int matchPageInfoFluentIcon(String s, boolean isTrailing) {
        if (s == null || s.isEmpty()) return -1;
        if (isTrailing && (s.contains("certificate") || s.contains("sertifikat") || s.contains("open") || s.contains("detail"))) {
            return FluentIcons.OPEN;
        }
        if (s.contains("back") || s.contains("kembali")) return FluentIcons.BACK;
        if (s.contains("close") || s.contains("dismiss") || s.contains("tutup")) return FluentIcons.DISMISS;
        if (s.contains("delete") || s.contains("clear") || s.contains("hapus") || s.contains("reset")) return FluentIcons.DELETE;
        if (s.contains("certificate") || s.contains("sertifikat")) return FluentIcons.SHIELD_CHECKMARK;
        if (s.contains("open") || s.contains("external")) return FluentIcons.OPEN;
        if (s.contains("cookie") || s.contains("site data") || s.contains("data situs")) return FluentIcons.COOKIE;
        if (s.contains("permission") || s.contains("setting") || s.contains("izin")) return FluentIcons.OPTIONS;
        if (s.contains("not secure") || s.contains("tidak aman")) return FluentIcons.SHIELD;
        if (s.contains("lock") || s.contains("secure") || s.contains("connection") || s.contains("aman") || s.contains("koneksi")) return FluentIcons.LOCK;
        if (s.contains("history") || s.contains("visited") || s.contains("riwayat")) return FluentIcons.HISTORY;
        return -1;
    }

    // =========================================================================
    // FIX 3 — Bottom-Anchored Sonner-Style COUI Glass Download Toast
    //         (MessageContainer / MessageBannerView Relocation & Glass Styling)
    // =========================================================================

    private static final int ID_MSG_BANNER_CARD = 0x7f0107d8;
    private static final int ID_MSG_ICON = 0x7f0107dd;
    private static final int ID_MSG_TITLE = 0x7f0107e5;
    private static final int ID_MSG_DESC = 0x7f0107db;
    private static final int ID_MSG_DIVIDER = 0x7f0107dc;
    private static final int ID_MSG_PRIMARY_BTN = 0x7f0107e2;
    private static final int ID_MSG_SECONDARY_BTN = 0x7f0107e4;
    private static final String SONNER_MSG_TAG = "coui_sonner_msg_banner";

    private static Field resolveLayoutParamsGravityField(ViewGroup.LayoutParams lp) {
        if (lp == null) return null;
        try {
            return lp.getClass().getField("gravity");
        } catch (Throwable ignored) {}
        try {
            // R8-minified androidx.coordinatorlayout.widget.CoordinatorLayout$LayoutParams (Lqk3;):
            // public int c = gravity, d = anchorGravity, e = keyline (-1), f = mAnchorId (-1)
            if ("qk3".equals(lp.getClass().getName())) {
                return lp.getClass().getField("c");
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static void setLayoutParamsGravity(ViewGroup.LayoutParams lp, int gravity) {
        if (lp == null) return;
        if (lp instanceof FrameLayout.LayoutParams) {
            ((FrameLayout.LayoutParams) lp).gravity = gravity;
            return;
        }
        try {
            Field gf = resolveLayoutParamsGravityField(lp);
            if (gf != null) {
                gf.setInt(lp, gravity);
            }
            if ("qk3".equals(lp.getClass().getName())) {
                lp.getClass().getField("f").setInt(lp, View.NO_ID);
            }
        } catch (Throwable ignored) {}
    }

    private static int getLayoutParamsGravity(ViewGroup.LayoutParams lp) {
        if (lp == null) return Gravity.NO_GRAVITY;
        if (lp instanceof FrameLayout.LayoutParams) {
            return ((FrameLayout.LayoutParams) lp).gravity;
        }
        try {
            Field gf = resolveLayoutParamsGravityField(lp);
            if (gf != null) return gf.getInt(lp);
        } catch (Throwable ignored) {}
        return Gravity.NO_GRAVITY;
    }

    /**
     * Smali hook (Lfj9;.b()V & MessageContainer.a):
     * Relocates Chromium's top-anchored MessageContainer (inside CoordinatorLayout) to
     * BOTTOM | CENTER_HORIZONTAL strictly ABOVE our 3-piece bottom navigation bar (+12dp gap, ZERO overlap).
     */
    public static void positionSonnerMessageContainer(View container, ViewGroup.LayoutParams lp) {
        if (container == null || lp == null) return;
        try {
            Context ctx = container.getContext();
            int wantBottom = adjustSonnerSnackbarBottomMargin(container, 0) + dp(ctx, 2);
            setLayoutParamsGravity(lp, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                mlp.topMargin = 0;
                mlp.bottomMargin = wantBottom;
                mlp.leftMargin = 0;
                mlp.rightMargin = 0;
            }
            if (container instanceof ViewGroup) {
                ((ViewGroup) container).setClipChildren(false);
                ((ViewGroup) container).setClipToPadding(false);
            }
        } catch (Throwable t) {
            Log.w(TAG, "positionSonnerMessageContainer err", t);
        }
    }

    /** Smali hook (MessageContainer.a(View)): called when a MessageBannerView is added. */
    public static void onSonnerMessageAdded(View container, View banner) {
        if (container == null || banner == null) return;
        try {
            ViewGroup.LayoutParams lp = container.getLayoutParams();
            if (lp != null) {
                positionSonnerMessageContainer(container, lp);
                container.setLayoutParams(lp);
            }
            styleSonnerMessageBanner(banner);
            ObreezeConnectivityToast.avoid(banner);
        } catch (Throwable t) {
            Log.w(TAG, "onSonnerMessageAdded err", t);
        }
    }

    /** Smali hook (MessageContainer.c(View)): releases hardware blur slot cleanly on message dismiss. */
    public static void onSonnerMessageRemoved(View container, View banner) {
        if (banner == null) return;
        try {
            View card = banner.findViewById(ID_MSG_BANNER_CARD);
            clearContextMenuBlurTarget(card != null ? card : banner);
        } catch (Throwable t) {
            Log.w(TAG, "onSonnerMessageRemoved err", t);
        }
    }

    /**
     * Smali hook (Ldi9;.d(...) replacing MessageBannerView.setTranslationY(float)):
     * Chromium's MessageBannerMediator animates top-anchored banners from -height -> 0 (show) and 0 -> -height (hide).
     * Invert negative top-slide values to positive bottom-slide (+height -> 0 up from navmenu, 0 -> +height down)
     * with Sonner scale-in (0.95 -> 1.0) and lockstep hardware glass blur updates!
     */
    public static void applySonnerMessageTranslationY(View banner, float topTransY) {
        if (banner == null) return;
        try {
            float invertedY = (topTransY < 0f) ? -topTransY : topTransY;
            banner.setTranslationY(invertedY);
            int h = banner.getHeight();
            if (h > 0) {
                float p = Math.max(0f, Math.min(1f, 1f - (Math.abs(invertedY) / (float) h)));
                float sc = 0.95f + 0.05f * p;
                banner.setScaleX(sc);
                banner.setScaleY(sc);
                banner.setPivotX(banner.getWidth() * 0.5f);
                banner.setPivotY(h);
            }
            updateContextMenuBlur();
        } catch (Throwable t) {
            banner.setTranslationY(topTransY);
        }
    }

    /**
     * Smali hook (Ldi9;.d(...) return):
     * Restyles Chromium's MessageBannerView into a Sonner-inspired COUI frosted glass toast card
     * anchored cleanly above the bottom navigation bar with synchronized hardware blur & Fluent UI icons.
     */
    public static void styleSonnerMessageBanner(final View banner) {
        if (banner == null) return;
        try {
            final Context ctx = banner.getContext();
            final boolean dark = isDarkMode(ctx);

            // Ensure parent MessageContainer (inside CoordinatorLayout!) stays bottom-anchored strictly above nav bar
            ViewParent vp = banner.getParent();
            if (vp instanceof View) {
                View cont = (View) vp;
                ViewGroup.LayoutParams clp = cont.getLayoutParams();
                if (clp != null) {
                    int wantBottom = adjustSonnerSnackbarBottomMargin(cont, 0) + dp(ctx, 2);
                    boolean needsUpdate = (clp.height != ViewGroup.LayoutParams.WRAP_CONTENT)
                            || (getLayoutParamsGravity(clp) != (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
                    if (clp instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams cmlp = (ViewGroup.MarginLayoutParams) clp;
                        if (cmlp.topMargin != 0 || cmlp.bottomMargin != wantBottom) needsUpdate = true;
                    }
                    if (needsUpdate) {
                        positionSonnerMessageContainer(cont, clp);
                        cont.setLayoutParams(clp);
                    }
                }
            }

            ViewGroup.LayoutParams blpRoot = banner.getLayoutParams();
            if (blpRoot != null && blpRoot.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                blpRoot.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                banner.setLayoutParams(blpRoot);
            }
            if (banner instanceof ViewGroup) {
                ((ViewGroup) banner).setClipChildren(false);
                ((ViewGroup) banner).setClipToPadding(false);
            }
            banner.setBackground(null);

            final View card = banner.findViewById(ID_MSG_BANNER_CARD);
            if (card != null) {
                final float radiusPx = dpF(ctx, 20f);
                boolean blurActive = setContextMenuBlurTarget(card, 20f, 20);
                int strokePx = Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.7f));
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(radiusPx);
                bg.setColor(dark
                        ? (blurActive ? 0xB81E1E22 : 0xF5242428)
                        : (blurActive ? 0xC6FFFFFF : 0xFAFFFFFF));
                bg.setStroke(strokePx, dark ? 0x2AFFFFFF : 0x1F000000);
                card.setBackgroundTintList(null);
                card.setBackground(bg);
                card.setElevation(dpF(ctx, 12f));
                card.setMinimumHeight(dp(ctx, 56));
                if (Build.VERSION.SDK_INT >= 28) {
                    card.setOutlineSpotShadowColor(dark ? 0x66000000 : 0x24000000);
                    card.setOutlineAmbientShadowColor(dark ? 0x33000000 : 0x12000000);
                }
                card.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        if (view.getWidth() > 0 && view.getHeight() > 0) {
                            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                        }
                    }
                });
                card.setClipToOutline(true);
                int padH = dp(ctx, 14);
                int padV = dp(ctx, 10);
                if (card.getPaddingLeft() != padH || card.getPaddingTop() != padV
                        || card.getPaddingRight() != padH || card.getPaddingBottom() != padV) {
                    card.setPadding(padH, padV, padH, padV);
                }
                ViewGroup.LayoutParams lp = card.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    int mh = dp(ctx, 16);
                    if (mlp.height != ViewGroup.LayoutParams.WRAP_CONTENT
                            || mlp.leftMargin != mh || mlp.rightMargin != mh
                            || mlp.topMargin != 0 || mlp.bottomMargin != 0) {
                        mlp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        mlp.leftMargin = mh;
                        mlp.rightMargin = mh;
                        mlp.topMargin = 0;
                        mlp.bottomMargin = 0;
                        card.setLayoutParams(mlp);
                    }
                }
                if (!SONNER_MSG_TAG.equals(card.getTag())) {
                    card.setTag(SONNER_MSG_TAG);
                    card.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                        @Override
                        public void onLayoutChange(View v, int l, int t, int r, int b,
                                int ol, int ot, int orr, int ob) {
                            v.invalidateOutline();
                            updateContextMenuBlur();
                        }
                    });
                    card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                        @Override public void onViewAttachedToWindow(View v) {
                            setContextMenuBlurTarget(v, 20f, 20);
                        }
                        @Override public void onViewDetachedFromWindow(View v) {
                            clearContextMenuBlurTarget(v);
                        }
                    });
                }
            }

            // Title & Description (Sonner COUI crisp hierarchy)
            TextView titleTv = (banner.findViewById(ID_MSG_TITLE) instanceof TextView)
                    ? (TextView) banner.findViewById(ID_MSG_TITLE) : null;
            TextView descTv = (banner.findViewById(ID_MSG_DESC) instanceof TextView)
                    ? (TextView) banner.findViewById(ID_MSG_DESC) : null;
            String titleLow = (titleTv != null && titleTv.getText() != null)
                    ? titleTv.getText().toString().toLowerCase(java.util.Locale.ROOT) : "";
            if (!titleLow.isEmpty() && !titleLow.equals(banner.getTag(ID_MSG_TITLE))) {
                banner.setTag(ID_MSG_TITLE, titleLow);
                Log.i(TAG, "sonnerMsg styled title=\"" + titleLow + "\" dark=" + dark);
            }
            if (titleTv != null) {
                titleTv.setTextColor(dark ? 0xF5FFFFFF : 0xFF141414);
                titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                titleTv.setTypeface(getCouiSansTypeface(true));
                titleTv.setMaxLines(1);
                titleTv.setEllipsize(TextUtils.TruncateAt.END);
            }
            if (descTv != null) {
                descTv.setTextColor(dark ? 0xA6FFFFFF : 0xFF686D74);
                descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                descTv.setTypeface(getCouiSansTypeface(false));
                descTv.setMaxLines(1);
                descTv.setEllipsize(TextUtils.TruncateAt.END);
            }

            // Left Fluent UI Icon (Sonner checkmark-circle for completed downloads, arrow-download for downloading)
            View iconV = banner.findViewById(ID_MSG_ICON);
            if (iconV instanceof ImageView) {
                ImageView iv = (ImageView) iconV;
                boolean isDlDone = titleLow.contains("downloaded") || titleLow.contains("saved")
                        || titleLow.contains("diunduh") || titleLow.contains("disimpan");
                boolean isDlProg = titleLow.contains("downloading") || titleLow.contains("mengunduh");
                int fid = isDlDone ? FluentIcons.CHECKMARK_CIRCLE
                        : (isDlProg ? FluentIcons.ARROW_DOWNLOAD : FluentIcons.SHIELD_CHECKMARK);
                int fcol = isDlDone ? (dark ? 0xFF4ADE80 : 0xFF16A34A)
                        : (dark ? 0xF0FFFFFF : 0xFF18181B);
                setFluentIconCached(iv, ctx, fid, 22f, fcol);
                ViewGroup.LayoutParams ilp = iv.getLayoutParams();
                if (ilp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams imlp = (ViewGroup.MarginLayoutParams) ilp;
                    int sz = dp(ctx, 24);
                    int me = dp(ctx, 12);
                    if (imlp.width != sz || imlp.height != sz || imlp.getMarginStart() != 0 || imlp.getMarginEnd() != me) {
                        imlp.width = sz;
                        imlp.height = sz;
                        imlp.setMarginStart(0);
                        imlp.setMarginEnd(me);
                        iv.setLayoutParams(imlp);
                    }
                }
            }

            // Hide legacy Material vertical divider
            View div = banner.findViewById(ID_MSG_DIVIDER);
            if (div != null && div.getVisibility() != View.GONE) {
                div.setVisibility(View.GONE);
            }

            // Right Sonner/COUI Pill Action Button ("Open") — preserves original OnClickListener 100%
            View pbtnV = banner.findViewById(ID_MSG_PRIMARY_BTN);
            if (pbtnV instanceof TextView && pbtnV.getVisibility() == View.VISIBLE) {
                TextView btn = (TextView) pbtnV;
                GradientDrawable pillBg = new GradientDrawable();
                pillBg.setShape(GradientDrawable.RECTANGLE);
                pillBg.setCornerRadius(dpF(ctx, 999f));
                pillBg.setColor(dark ? 0xFFF2F2F5 : 0xFF18181B);
                GradientDrawable mask = new GradientDrawable();
                mask.setShape(GradientDrawable.RECTANGLE);
                mask.setCornerRadius(dpF(ctx, 999f));
                mask.setColor(0xFFFFFFFF);
                btn.setBackgroundTintList(null);
                btn.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(dark ? 0x26000000 : 0x33FFFFFF), pillBg, mask));
                btn.setTextColor(dark ? 0xFF141414 : 0xFFFFFFFF);
                btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                btn.setTypeface(getCouiSansTypeface(true));
                btn.setAllCaps(false);
                int pillH = dp(ctx, 34);
                btn.setMinHeight(pillH);
                btn.setMinimumHeight(pillH);
                btn.setMinWidth(0);
                btn.setMinimumWidth(0);
                btn.setGravity(Gravity.CENTER);
                btn.setIncludeFontPadding(false);
                btn.setPadding(dp(ctx, 16), 0, dp(ctx, 16), 0);
                ViewGroup.LayoutParams blp = btn.getLayoutParams();
                if (blp != null) {
                    boolean chg = (blp.width != ViewGroup.LayoutParams.WRAP_CONTENT
                            || blp.height != pillH);
                    blp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    blp.height = pillH;
                    if (blp instanceof FrameLayout.LayoutParams) {
                        FrameLayout.LayoutParams bflp = (FrameLayout.LayoutParams) blp;
                        if (bflp.gravity != (Gravity.CENTER_VERTICAL | Gravity.END)) {
                            bflp.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
                            chg = true;
                        }
                    }
                    if (blp instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams bmlp = (ViewGroup.MarginLayoutParams) blp;
                        if (bmlp.getMarginStart() != dp(ctx, 10) || bmlp.topMargin != 0 || bmlp.bottomMargin != 0) {
                            bmlp.setMarginStart(dp(ctx, 10));
                            bmlp.setMarginEnd(0);
                            bmlp.topMargin = 0;
                            bmlp.bottomMargin = 0;
                            chg = true;
                        }
                    }
                    if (chg) btn.setLayoutParams(blp);
                }
                // Compact parent button wrapper (Chromium's FrameLayout around message_primary_button)
                if (btn.getParent() instanceof View) {
                    View btnWrap = (View) btn.getParent();
                    if (btnWrap.getPaddingTop() != 0 || btnWrap.getPaddingBottom() != 0) {
                        btnWrap.setPadding(btnWrap.getPaddingLeft(), 0, btnWrap.getPaddingRight(), 0);
                    }
                    ViewGroup.LayoutParams wlp = btnWrap.getLayoutParams();
                    if (wlp != null && (wlp.height != ViewGroup.LayoutParams.WRAP_CONTENT
                            || wlp.width != ViewGroup.LayoutParams.WRAP_CONTENT)) {
                        wlp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                        wlp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        if (wlp instanceof LinearLayout.LayoutParams) {
                            ((LinearLayout.LayoutParams) wlp).gravity = Gravity.CENTER_VERTICAL;
                        }
                        btnWrap.setLayoutParams(wlp);
                    }
                }
            }
            // Keep message_main_content compact & vertically centered (no excessive XML top/bottom padding)
            View mainCont = banner.findViewById(0x7f0107de);
            if (mainCont != null) {
                if (mainCont.getPaddingTop() > dp(ctx, 4) || mainCont.getPaddingBottom() > dp(ctx, 4)) {
                    mainCont.setPadding(mainCont.getPaddingLeft(), dp(ctx, 2), mainCont.getPaddingRight(), dp(ctx, 2));
                }
                ViewGroup.LayoutParams mlp = mainCont.getLayoutParams();
                if (mlp != null && mlp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                    mlp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    if (mlp instanceof LinearLayout.LayoutParams) {
                        ((LinearLayout.LayoutParams) mlp).gravity = Gravity.CENTER_VERTICAL;
                    }
                    mainCont.setLayoutParams(mlp);
                }
            }
            View sbtnV = banner.findViewById(ID_MSG_SECONDARY_BTN);
            if (sbtnV instanceof ImageView && sbtnV.getVisibility() == View.VISIBLE) {
                ((ImageView) sbtnV).setImageTintList(ColorStateList.valueOf(dark ? 0xB8FFFFFF : 0x8F000000));
            }
        } catch (Throwable t) {
            Log.w(TAG, "styleSonnerMessageBanner failed", t);
        }
    }

    /**
     * Event-driven address-bar-initial-blur-engine:
     * When a webpage sits at scrollY == 0 (Blink contentOff == headerH, so the webpage starts cleanly
     * RIGHT BELOW the address bar without overlapping page headers), captures a 1/4-scale GPU PixelCopy
     * of the top strip of the webpage right below the address bar, vertically mirrors/reflects it upward
     * behind [0 .. contentOff], and applies a continuous GPU AGSL ColorOS 17 ease-out cubic progressive
     * blur (0% at contentOff -> ~50% at status bar top, or lush uniform blur when omnibox is focused).
     * Strictly event-driven (page-ready, URL change, tab switch, scroll-to-top, theme change):
     * ZERO polling loops, ZERO background threads, 0.0% idle CPU, smooth 120 Hz scroll handoff!
     */
    static final class AddressBarInitialBlurEngine {
        // Silky 3-level separable-Gaussian progressive reflection AGSL shader (zero sparse-tap grid/ringing!):
        // Smoothly blends sharp -> midBlur (r=5) -> highBlur (r=13) along ColorOS 17 ease-out cubic curve
        // (1 - (1 - screenT)^3) in just 3 texture taps per pixel at 120 Hz!
        private static final String REFLECT_PROGRESSIVE_AGSL =
                "uniform shader uSharp;\n"
                + "uniform shader uMid;\n"
                + "uniform shader uHigh;\n"
                + "uniform float2 uSrcSize;\n"
                + "uniform float2 uDstSize;\n"
                + "uniform float uOffsetY;\n"
                + "uniform float uFocused;\n"
                + "half4 main(float2 fragCoord) {\n"
                + "    float d = clamp(uOffsetY - fragCoord.y, 0.0, max(1.0, uDstSize.y));\n"
                + "    float normY = clamp(d / max(1.0, uDstSize.y), 0.0, 1.0);\n"
                + "    float sx = clamp((fragCoord.x / max(1.0, uDstSize.x)) * uSrcSize.x, 0.5, max(0.5, uSrcSize.x - 0.5));\n"
                + "    float sy = clamp(normY * uSrcSize.y, 0.5, max(0.5, uSrcSize.y - 0.5));\n"
                + "    float2 uv = float2(sx, sy);\n"
                + "    float screenT = clamp(1.0 - fragCoord.y / max(1.0, uDstSize.y), 0.0, 1.0);\n"
                + "    float prog = (uFocused > 0.5) ? 1.0 : (1.0 - pow(1.0 - screenT, 3.0));\n"
                + "    half4 acc;\n"
                + "    if (prog < 0.45) {\n"
                + "        float t = clamp(prog / 0.45, 0.0, 1.0);\n"
                + "        acc = mix(uSharp.eval(uv), uMid.eval(uv), half(t));\n"
                + "    } else {\n"
                + "        float t = clamp((prog - 0.45) / 0.55, 0.0, 1.0);\n"
                + "        acc = mix(uMid.eval(uv), uHigh.eval(uv), half(t));\n"
                + "    }\n"
                + "    // Gentle 1.20x chroma vibrance on reflected colored pixels (leaves white/gray untouched)\n"
                + "    half lum = dot(acc.rgb, half3(0.299, 0.587, 0.114));\n"
                + "    acc.rgb = clamp(mix(half3(lum), acc.rgb, half(1.20)), half3(0.0), half3(1.0));\n"
                + "    return acc;\n"
                + "}\n";

        private static final int MAX_BLANK_RETRIES = 5;
        private static final long[] BLANK_RETRY_DELAYS_MS = {300L, 550L, 850L, 1200L, 1600L};

        private final Handler mainHandler = new Handler(Looper.getMainLooper());
        private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Rect fallbackSrc = new Rect();
        private final Rect fallbackDst = new Rect();
        private RuntimeShader reflectShader;
        private boolean shaderInitFailed = false;
        private Bitmap capturedBmp;
        private Bitmap midBlurBmp;
        private Bitmap highBlurBmp;
        private BitmapShader sharpShader;
        private BitmapShader midShader;
        private BitmapShader highShader;
        private int capturedSrcW = 0;
        private int capturedSrcH = 0;
        private int captureGeneration = 0;
        private int blankRetryCount = 0;
        private boolean capturedHadContent = false;
        private boolean followUpDone = false;
        private boolean captureInFlight = false;
        private boolean hasScheduledCapture = false;
        private long lastCaptureDoneMs = 0L;
        private WeakReference<View> invalidateTargetRef;

        private WeakReference<Activity> pendingActRef;
        private WeakReference<Object> pendingTabRef;
        private int pendingContentOff = 0;
        private int pendingHeaderH = 0;
        private Method cachedTcmCaptureMethod;
        private Class<?> cachedCbIface;

        private final Runnable captureRun1 = new Runnable() {
            @Override public void run() { executePendingCapture(); }
        };
        private final Runnable captureRun2 = new Runnable() {
            @Override public void run() { executePendingCapture(); }
        };

        void setInvalidateTarget(View v) {
            if (v != null && (invalidateTargetRef == null || invalidateTargetRef.get() != v)) {
                invalidateTargetRef = new WeakReference<>(v);
            }
        }

        boolean hasBitmap() {
            return capturedBmp != null && !capturedBmp.isRecycled() && capturedHadContent;
        }

        boolean hasScheduledCapture() {
            return hasScheduledCapture || captureInFlight;
        }

        private static void recycleSafe(Bitmap b) {
            if (b != null) {
                try { if (!b.isRecycled()) b.recycle(); } catch (Throwable ignored) {}
            }
        }

        /**
         * Fast 3-pass separable H+V box blur (O(W*H), <0.4ms on 200x54 strip):
         * Mathematically converges to a true isotropic Gaussian with ZERO star/grid artifacts!
         */
        private static Bitmap separableGaussianBlur(Bitmap src, int radius) {
            int w = src.getWidth();
            int h = src.getHeight();
            int r = Math.max(1, Math.min(radius, Math.min(w, h) - 1));
            int[] cur = new int[w * h];
            int[] tmp = new int[w * h];
            src.getPixels(cur, 0, w, 0, 0, w, h);
            int div = r * 2 + 1;
            for (int pass = 0; pass < 3; pass++) {
                // Horizontal pass
                for (int y = 0; y < h; y++) {
                    int row = y * w;
                    int sr = 0, sg = 0, sb = 0;
                    for (int i = -r; i <= r; i++) {
                        int px = cur[row + Math.max(0, Math.min(w - 1, i))];
                        sr += (px >> 16) & 0xFF;
                        sg += (px >> 8) & 0xFF;
                        sb += px & 0xFF;
                    }
                    for (int x = 0; x < w; x++) {
                        tmp[row + x] = 0xFF000000 | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                        int rem = cur[row + Math.max(0, x - r)];
                        int add = cur[row + Math.min(w - 1, x + r + 1)];
                        sr += ((add >> 16) & 0xFF) - ((rem >> 16) & 0xFF);
                        sg += ((add >> 8) & 0xFF) - ((rem >> 8) & 0xFF);
                        sb += (add & 0xFF) - (rem & 0xFF);
                    }
                }
                // Vertical pass
                for (int x = 0; x < w; x++) {
                    int sr = 0, sg = 0, sb = 0;
                    for (int i = -r; i <= r; i++) {
                        int px = tmp[Math.max(0, Math.min(h - 1, i)) * w + x];
                        sr += (px >> 16) & 0xFF;
                        sg += (px >> 8) & 0xFF;
                        sb += px & 0xFF;
                    }
                    for (int y = 0; y < h; y++) {
                        cur[y * w + x] = 0xFF000000 | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                        int rem = tmp[Math.max(0, y - r) * w + x];
                        int add = tmp[Math.min(h - 1, y + r + 1) * w + x];
                        sr += ((add >> 16) & 0xFF) - ((rem >> 16) & 0xFF);
                        sg += ((add >> 8) & 0xFF) - ((rem >> 8) & 0xFF);
                        sb += (add & 0xFF) - (rem & 0xFF);
                    }
                }
            }
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            out.setPixels(cur, 0, w, 0, 0, w, h);
            return out;
        }

        void invalidateAndClear() {
            captureGeneration++;
            blankRetryCount = 0;
            capturedHadContent = false;
            followUpDone = false;
            mainHandler.removeCallbacks(captureRun1);
            mainHandler.removeCallbacks(captureRun2);
            hasScheduledCapture = false;
            sharpShader = null;
            midShader = null;
            highShader = null;
            recycleSafe(capturedBmp);
            recycleSafe(midBlurBmp);
            recycleSafe(highBlurBmp);
            capturedBmp = null;
            midBlurBmp = null;
            highBlurBmp = null;
            capturedSrcW = 0;
            capturedSrcH = 0;
            View t = (invalidateTargetRef != null) ? invalidateTargetRef.get() : null;
            if (t != null) t.invalidate();
        }

        void scheduleEventCapture(Activity act, Object activeTab, int contentOffPx, int headerHPx, boolean twoStage) {
            if (act == null || activeTab == null || contentOffPx <= 16 || headerHPx <= 32) return;
            pendingActRef = new WeakReference<>(act);
            pendingTabRef = new WeakReference<>(activeTab);
            pendingContentOff = contentOffPx;
            pendingHeaderH = headerHPx;
            blankRetryCount = 0;
            followUpDone = false;
            hasScheduledCapture = true;
            mainHandler.removeCallbacks(captureRun1);
            mainHandler.removeCallbacks(captureRun2);
            mainHandler.postDelayed(captureRun1, twoStage ? 260L : 110L);
        }

        /**
         * Measures whether the captured top webpage strip actually contains painted page elements
         * (e.g. Google logo / blue Login pill / Wikimedia header) vs a still-blank pre-FCP surface.
         * Returns int[2]: [0] = lumaRange (0..255), [1] = nonUniformSamples (out of 80 grid points).
         */
        private static int[] analyzeBitmapContent(Bitmap bmp) {
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            if (w < 8 || h < 8) return new int[]{0, 0};
            int cols = 10, rows = 8;
            int stepX = Math.max(1, w / cols);
            int stepY = Math.max(1, h / rows);
            int basePx = bmp.getPixel(w / 2, 2);
            int br = Color.red(basePx), bg = Color.green(basePx), bb = Color.blue(basePx);
            int minLum = 255, maxLum = 0, nonUniform = 0;
            for (int r = 0; r < rows; r++) {
                int y = Math.min(h - 1, (r * stepY) + stepY / 2);
                for (int c = 0; c < cols; c++) {
                    int x = Math.min(w - 1, (c * stepX) + stepX / 2);
                    int px = bmp.getPixel(x, y);
                    int pr = Color.red(px), pg = Color.green(px), pb = Color.blue(px);
                    int lum = (pr * 30 + pg * 59 + pb * 11) / 100;
                    if (lum < minLum) minLum = lum;
                    if (lum > maxLum) maxLum = lum;
                    int diff = Math.abs(pr - br) + Math.abs(pg - bg) + Math.abs(pb - bb);
                    if (diff >= 28) nonUniform++;
                }
            }
            return new int[]{maxLum - minLum, nonUniform};
        }

        private void executePendingCapture() {
            hasScheduledCapture = false;
            if (captureInFlight) return;
            Activity act = (pendingActRef != null) ? pendingActRef.get() : null;
            Object tab = (pendingTabRef != null) ? pendingTabRef.get() : null;
            Object tcm = (sTabContentManagerRef != null) ? sTabContentManagerRef.get() : null;
            if (act == null || act.isFinishing() || act.isDestroyed() || tab == null || tcm == null) return;
            final int screenW = act.getResources().getDisplayMetrics().widthPixels;
            final int hdrH = pendingHeaderH;
            if (screenW < 64 || hdrH < 32) return;

            final int gen = captureGeneration;
            try {
                if (cachedTcmCaptureMethod == null || cachedCbIface == null) {
                    ClassLoader cl = tcm.getClass().getClassLoader();
                    Class<?> tabIface = Class.forName("org.chromium.chrome.browser.tab.Tab", false, cl);
                    cachedCbIface = Class.forName("org.chromium.base.Callback", false, cl);
                    cachedTcmCaptureMethod = tcm.getClass().getMethod("b", tabIface, boolean.class, cachedCbIface);
                }
                Object cbProxy = java.lang.reflect.Proxy.newProxyInstance(
                        cachedCbIface.getClassLoader(),
                        new Class<?>[]{cachedCbIface},
                        new java.lang.reflect.InvocationHandler() {
                            @Override
                            public Object invoke(Object proxy, Method method, Object[] args) {
                                if ("onResult".equals(method.getName()) && args != null && args.length == 1) {
                                    final Bitmap fullBmp = (args[0] instanceof Bitmap) ? (Bitmap) args[0] : null;
                                    mainHandler.post(new Runnable() {
                                        @Override public void run() {
                                            onVizBitmapResult(gen, fullBmp, hdrH, screenW);
                                        }
                                    });
                                }
                                return null;
                            }
                        });
                captureInFlight = true;
                // Native Chromium Viz CopyOutputRequest (TabContentManager.cacheTabThumbnailWithCallback):
                // Captures the live GPU-rendered webpage starting cleanly at Blink y=0 (right below address bar),
                // immune to SurfaceView punch-hole and ASurfaceControl overlays, with zero UI chrome!
                cachedTcmCaptureMethod.invoke(tcm, tab, Boolean.TRUE, cbProxy);
            } catch (Throwable t) {
                captureInFlight = false;
                Log.w(TAG, "initialBlur viz capture err", t);
            }
        }

        private void onVizBitmapResult(int gen, Bitmap fullBmp, int hdrH, int screenW) {
            captureInFlight = false;
            if (gen != captureGeneration) return;
            if (fullBmp == null || fullBmp.isRecycled() || fullBmp.getWidth() < 16 || fullBmp.getHeight() < 16) {
                Log.i(TAG, "initialBlur viz null/empty gen=" + gen + " retry=" + blankRetryCount);
                if (blankRetryCount < MAX_BLANK_RETRIES) {
                    long delay = BLANK_RETRY_DELAYS_MS[blankRetryCount++];
                    hasScheduledCapture = true;
                    mainHandler.removeCallbacks(captureRun1);
                    mainHandler.postDelayed(captureRun1, delay);
                }
                return;
            }
            int fw = fullBmp.getWidth();
            int fh = fullBmp.getHeight();
            int stripH = Math.max(16, Math.min(fh, Math.round(fw * ((float) hdrH / (float) screenW))));
            Bitmap strip;
            Bitmap midB;
            Bitmap highB;
            try {
                Bitmap rawStrip = Bitmap.createBitmap(fullBmp, 0, 0, fw, stripH);
                int targetW = Math.min(fw, 220);
                int targetH = Math.max(24, Math.round(stripH * ((float) targetW / (float) fw)));
                if (fw > targetW) {
                    strip = Bitmap.createScaledBitmap(rawStrip, targetW, targetH, true);
                    recycleSafe(rawStrip);
                } else {
                    strip = rawStrip;
                }
                midB = separableGaussianBlur(strip, 5);
                highB = separableGaussianBlur(strip, 13);
            } catch (Throwable t) {
                Log.w(TAG, "initialBlur strip blur err", t);
                return;
            }
            int[] stats = analyzeBitmapContent(strip);
            boolean hasRealContent = (stats[0] >= 18 || stats[1] >= 3);
            Bitmap prevSharp = capturedBmp;
            Bitmap prevMid = midBlurBmp;
            Bitmap prevHigh = highBlurBmp;
            capturedBmp = strip;
            midBlurBmp = midB;
            highBlurBmp = highB;
            capturedSrcW = strip.getWidth();
            capturedSrcH = strip.getHeight();
            sharpShader = new BitmapShader(strip, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            midShader = new BitmapShader(midB, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            highShader = new BitmapShader(highB, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            lastCaptureDoneMs = SystemClock.uptimeMillis();
            if (prevSharp != strip) recycleSafe(prevSharp);
            if (prevMid != midB) recycleSafe(prevMid);
            if (prevHigh != highB) recycleSafe(prevHigh);
            View target = (invalidateTargetRef != null) ? invalidateTargetRef.get() : null;
            if (target != null) target.invalidate();

            Log.i(TAG, "initialBlur viz gen=" + gen + " full=" + fw + "x" + fh
                    + " strip=" + capturedSrcW + "x" + capturedSrcH
                    + " lumRange=" + stats[0] + " nonUni=" + stats[1]
                    + " retry=" + blankRetryCount + " content=" + hasRealContent);

            if (hasRealContent) {
                capturedHadContent = true;
                if (!followUpDone && stats[1] < 10) {
                    followUpDone = true;
                    hasScheduledCapture = true;
                    mainHandler.removeCallbacks(captureRun2);
                    mainHandler.postDelayed(captureRun2, 600L);
                }
            } else if (blankRetryCount < MAX_BLANK_RETRIES) {
                long delay = BLANK_RETRY_DELAYS_MS[blankRetryCount++];
                hasScheduledCapture = true;
                mainHandler.removeCallbacks(captureRun1);
                mainHandler.postDelayed(captureRun1, delay);
            } else {
                capturedHadContent = true;
            }
        }

        boolean drawReflectedProgressiveBlur(Canvas canvas, Rect bounds, int contentOffPx, boolean focused) {
            if (contentOffPx <= 1 || capturedBmp == null || capturedBmp.isRecycled()
                    || sharpShader == null || midShader == null || highShader == null) {
                return false;
            }
            int w = bounds.width();
            int h = bounds.height();
            if (w <= 0 || h <= 0) return false;
            int drawBot = Math.min(bounds.bottom, bounds.top + contentOffPx);
            if (drawBot <= bounds.top) return false;

            if (Build.VERSION.SDK_INT >= 33 && !shaderInitFailed && canvas.isHardwareAccelerated()) {
                try {
                    if (reflectShader == null) {
                        reflectShader = new RuntimeShader(REFLECT_PROGRESSIVE_AGSL);
                    }
                    reflectShader.setInputShader("uSharp", sharpShader);
                    reflectShader.setInputShader("uMid", midShader);
                    reflectShader.setInputShader("uHigh", highShader);
                    reflectShader.setFloatUniform("uSrcSize", (float) capturedSrcW, (float) capturedSrcH);
                    reflectShader.setFloatUniform("uDstSize", (float) w, (float) h);
                    reflectShader.setFloatUniform("uOffsetY", (float) drawBot);
                    reflectShader.setFloatUniform("uFocused", focused ? 1.0f : 0.0f);
                    shaderPaint.setShader(reflectShader);
                    canvas.drawRect(bounds.left, bounds.top, bounds.right, drawBot, shaderPaint);
                    return true;
                } catch (Throwable t) {
                    shaderInitFailed = true;
                    Log.w(TAG, "AddressBarInitialBlurEngine AGSL fallback", t);
                }
            }
            // Safe software/API<33 vertical mirror fallback
            int save = canvas.save();
            canvas.clipRect(bounds.left, bounds.top, bounds.right, drawBot);
            canvas.scale(1f, -1f, bounds.left, drawBot);
            fallbackSrc.set(0, 0, capturedBmp.getWidth(), capturedBmp.getHeight());
            fallbackDst.set(bounds.left, drawBot, bounds.right, drawBot + h);
            canvas.drawBitmap(capturedBmp, fallbackSrc, fallbackDst, fallbackPaint);
            canvas.restoreToCount(save);
            return true;
        }

        void release() {
            invalidateAndClear();
            reflectShader = null;
        }
    }

    /**
     * Round 11: Edge-to-edge frosted Liquid Glass backdrop for the whole top header (ID_CONTROL_CONTAINER),
     * spanning y = 0 (behind the transparent status bar) down to the bottom of the toolbar. Paired with
     * SurfaceViewBlurController's full-bleed hardware blur slot, so scrolling web content frosts seamlessly
     * behind BOTH the status bar icons and the search pill (settings-search-example.jpg).
     * Also draws the pill's soft ambient drop shadow strictly OUTSIDE the capsule (clipOutPath), so the
     * translucent glass itself is never darkened. All shaders/paths are cached; zero per-frame allocs.
     */
    static final class CouiTopHeaderGlassDrawable extends Drawable {
        private final Context ctx;
        private boolean isDark;
        private boolean realBlur;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        // HWUI ignores BlurMaskFilter on this path, so the ambient shadow is rasterized ONCE per pill size
        // into an ALPHA_8 bitmap with a software Canvas (where BlurMaskFilter always works) and blitted.
        private static android.graphics.Bitmap sShadowBmp;
        private static int sShadowW = -1, sShadowH = -1;
        private static int sShadowPad = 0;
        private final Rect pill = new Rect();
        private final RectF shadowRect = new RectF();
        private final Path pillClip = new Path();
        private boolean pillVisible = false;
        private boolean focusedMode = false;
        private int focusedScrimStopY = -1;
        private AddressBarInitialBlurEngine initialBlurEngine = null;
        private int initialBlurContentOffPx = 0;
        private int cachedW = -1, cachedH = -1;
        private boolean cachedDark = false;
        private boolean cachedRealBlur = false;

        CouiTopHeaderGlassDrawable(Context ctx, boolean isDark, boolean realBlur, boolean focused) {
            this.ctx = ctx;
            this.isDark = isDark;
            this.realBlur = realBlur;
            this.focusedMode = focused;
        }

        void setInitialBlurEngine(AddressBarInitialBlurEngine engine, int contentOffPx) {
            boolean changed = (this.initialBlurEngine != engine) || (this.initialBlurContentOffPx != contentOffPx);
            this.initialBlurEngine = engine;
            this.initialBlurContentOffPx = Math.max(0, contentOffPx);
            if (changed) {
                invalidateSelf();
            }
        }

        void setInitialBlurContentOffsetPx(int contentOffPx) {
            int clamped = Math.max(0, contentOffPx);
            if (this.initialBlurContentOffPx != clamped) {
                this.initialBlurContentOffPx = clamped;
                invalidateSelf();
            }
        }

        void setFocusedScrimStopY(int stopY) {
            if (this.focusedScrimStopY != stopY) {
                this.focusedScrimStopY = stopY;
                invalidateSelf();
            }
        }

        void updateState(boolean dark, boolean blur, boolean focused) {
            if (this.isDark != dark || this.realBlur != blur || this.focusedMode != focused) {
                this.isDark = dark;
                this.realBlur = blur;
                this.focusedMode = focused;
                invalidateSelf();
            }
        }

        private float pillAlpha = 1f;

        void setPillAlpha(float a) {
            a = Math.max(0f, Math.min(1f, a));
            if (Math.abs(a - pillAlpha) > 0.01f) {
                pillAlpha = a;
                invalidateSelf();
            }
        }

        void setPillRect(int l, int t, int r, int b, boolean visible) {
            if (pill.left == l && pill.top == t && pill.right == r && pill.bottom == b && pillVisible == visible) return;
            pill.set(l, t, r, b);
            pillVisible = visible;
            pillClip.rewind();
            float rad = (b - t) * 0.5f;
            pillClip.addRoundRect(l, t, r, b, rad, rad, Path.Direction.CW);
            invalidateSelf();
        }

        /** Rasterizes (once per pill size) a soft 10dp ambient capsule shadow mask: inset 5dp, ALPHA_8. */
        private static android.graphics.Bitmap shadowBitmap(Context ctx, int pw, int ph) {
            if (sShadowBmp != null && sShadowW == pw && sShadowH == ph) return sShadowBmp;
            try {
                float blur = dpF(ctx, 13f);
                int pad = (int) Math.ceil(blur * 1.6f);
                android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                        pw + pad * 2, ph + pad * 2, android.graphics.Bitmap.Config.ALPHA_8);
                Canvas sc = new Canvas(bmp);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(0xFF000000);
                p.setMaskFilter(new BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL));
                float inset = dpF(ctx, 5f);
                float r = ph * 0.5f - dpF(ctx, 2f);
                sc.drawRoundRect(pad + inset, pad + dpF(ctx, 2f), pad + pw - inset, pad + ph - dpF(ctx, 2f), r, r, p);
                sShadowBmp = bmp;
                sShadowW = pw;
                sShadowH = ph;
                sShadowPad = pad;
                return bmp;
            } catch (Throwable t) {
                return null;
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;

            // Round 12: On NTP (pillAlpha == 0), paint seamless COUI Settings canvas (#F0F1F3 / #000000)
            // with zero contrasting top band or hairline so the entire NTP canvas matches Settings 1:1.
            if (pillAlpha <= 0.01f) {
                fillPaint.setColor(isDark ? 0xFF000000 : 0xFFF0F1F3);
                canvas.drawRect(b, fillPaint);
                return;
            }

            // Address-bar-initial-blur-engine: ONLY in unfocused normal browsing at scrollY == 0
            // (contentOff > 0), paint vertically mirrored AGSL progressive blur behind [0 .. contentOff].
            // When focused (focusedMode == true), suppress static reflection completely so SLOT_OMNIBOX_BACKDROP
            // spans seamlessly from y=0..screenH with ZERO horizontal cutoff seam at y=~320px!
            boolean drewReflected = false;
            if (!focusedMode && initialBlurEngine != null && initialBlurContentOffPx > 1) {
                drewReflected = initialBlurEngine.drawReflectedProgressiveBlur(
                        canvas, b, initialBlurContentOffPx, false);
            }

            if (focusedMode) {
                // Focused omnibox mode: ZERO header slab and ZERO double-scrim overlap — stop strictly at
                // omnibox_suggestions_container top so backdrop dim merges seamlessly into the full screen.
                int stopY = (focusedScrimStopY >= 0) ? Math.min(b.bottom, focusedScrimStopY) : b.bottom;
                if (stopY > b.top) {
                    fillPaint.setColor(isDark ? 0x58000000 : 0x18000000);
                    canvas.drawRect(b.left, b.top, b.right, stopY, fillPaint);
                }
            } else {
                // Normal mode: ColorOS 17 progressive translucent gradient (0% at bottom apron -> ~28% Light /
                // ~56% Dark at status bar top), zero solid background fill, zero bottom border seam!
                boolean effectiveBlur = realBlur || drewReflected;
                if (w != cachedW || h != cachedH || isDark != cachedDark || effectiveBlur != cachedRealBlur) {
                    cachedW = w;
                    cachedH = h;
                    cachedDark = isDark;
                    cachedRealBlur = effectiveBlur;
                    sheenPaint.setShader(new LinearGradient(
                            0f, b.top, 0f, b.bottom,
                            isDark
                                    ? new int[]{0x8F09090B, 0x6209090B, 0x2409090B, 0x0A09090B, 0x0009090B}
                                    : (effectiveBlur
                                        ? new int[]{0x47FFFFFF, 0x2EFFFFFF, 0x12FFFFFF, 0x05FFFFFF, 0x00FFFFFF}
                                        : new int[]{0x99F6F7F8, 0x66F6F7F8, 0x28F6F7F8, 0x0AF6F7F8, 0x00F6F7F8}),
                            new float[]{0.00f, 0.42f, 0.76f, 0.90f, 1.00f},
                            Shader.TileMode.CLAMP
                    ));
                }
                canvas.drawRect(b, sheenPaint);
            }

            // Soft diffuse ambient drop shadow under the floating search capsule (outside the glass only).
            if (!focusedMode && pillVisible && pillAlpha > 0.01f && !pill.isEmpty()) {
                android.graphics.Bitmap bmp = shadowBitmap(ctx, pill.width(), pill.height());
                if (bmp != null) {
                    int save = canvas.save();
                    canvas.clipOutPath(pillClip);
                    shadowPaint.setColor(isDark ? 0xB3000000 : 0xFF1E2836);
                    shadowPaint.setAlpha(Math.round((isDark ? 0x66 : 0x14) * pillAlpha));
                    canvas.drawBitmap(bmp, pill.left - sShadowPad, pill.top - sShadowPad + dpF(ctx, 3.0f), shadowPaint);
                    canvas.restoreToCount(save);
                }
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Round 11: 1:1 ColorOS 17 Settings search capsule (settings-search-example.jpg): luminous translucent
     * white glass (dark glass in dark mode), crisp bright top + bottom specular rims (Kyant0/AndroidLiquidGlass
     * HighlightStyle.Default), whisper outer contour. Cached shaders (zero per-frame allocs).
     */
    static final class CouiAddressBarGlassDrawable extends Drawable {
        private final Context ctx;
        private boolean isDark;
        private boolean realBlur;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private LinearGradient cachedSheen;
        private LinearGradient cachedRim;
        private int cachedW = -1, cachedH = -1;
        private boolean cachedDark = false;
        private boolean cachedRealBlur = false;

        private float contentAlpha = 1f;

        CouiAddressBarGlassDrawable(Context ctx, boolean isDark, boolean realBlur) {
            this.ctx = ctx;
            this.isDark = isDark;
            this.realBlur = realBlur;
            rimPaint.setStyle(Paint.Style.STROKE);
        }

        void setContentAlpha(float a) {
            a = Math.max(0f, Math.min(1f, a));
            if (Math.abs(a - contentAlpha) > 0.01f) {
                contentAlpha = a;
                invalidateSelf();
            }
        }

        private static int scaleAlpha(int color, float a) {
            return (color & 0x00FFFFFF) | (Math.round((color >>> 24) * a) << 24);
        }

        void updateState(boolean dark, boolean blur) {
            if (this.isDark != dark || this.realBlur != blur) {
                this.isDark = dark;
                this.realBlur = blur;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;

            if (contentAlpha <= 0.01f) return;
            rf.set(b.left, b.top, b.right, b.bottom);
            float r = rf.height() * 0.5f;
            final float ca = contentAlpha;

            if (realBlur) {
                fillPaint.setColor(scaleAlpha(isDark ? 0x7A222226 : 0x72FFFFFF, ca));
                canvas.drawRoundRect(rf, r, r, fillPaint);

                if (w != cachedW || h != cachedH || isDark != cachedDark) {
                    cachedW = w;
                    cachedH = h;
                    cachedDark = isDark;
                    cachedSheen = new LinearGradient(
                            0f, rf.top, 0f, rf.bottom,
                            isDark
                                    ? new int[]{0x14FFFFFF, 0x04FFFFFF, 0x08FFFFFF}
                                    : new int[]{0x26FFFFFF, 0x00FFFFFF, 0x14FFFFFF},
                            new float[]{0f, 0.5f, 1f},
                            Shader.TileMode.CLAMP
                    );
                    cachedRim = new LinearGradient(
                            0f, rf.top, 0f, rf.bottom,
                            isDark
                                    ? new int[]{0x4DFFFFFF, 0x0DFFFFFF, 0x0DFFFFFF, 0x2EFFFFFF}
                                    : new int[]{0xFFFFFFFF, 0x66FFFFFF, 0x66FFFFFF, 0xF2FFFFFF},
                            new float[]{0f, 0.32f, 0.68f, 1f},
                            Shader.TileMode.CLAMP
                    );
                }
                sheenPaint.setShader(cachedSheen);
                sheenPaint.setAlpha(Math.round(255 * ca));
                canvas.drawRoundRect(rf, r, r, sheenPaint);

                float hair = Math.max(1f, dpF(ctx, 0.5f));
                rf.inset(hair * 0.5f, hair * 0.5f);
                rimPaint.setShader(null);
                rimPaint.setStrokeWidth(hair);
                rimPaint.setColor(scaleAlpha(isDark ? 0x1FFFFFFF : 0x14000000, ca));
                canvas.drawRoundRect(rf, r - hair * 0.5f, r - hair * 0.5f, rimPaint);
            } else {
                // Clean 100% neutral COUI ColorOS 17 search/address capsule (zero Monet, zero thick rim)
                fillPaint.setColor(scaleAlpha(isDark ? 0xFF242426 : 0xFFFFFFFF, ca));
                canvas.drawRoundRect(rf, r, r, fillPaint);
                float hair = 1f;
                rf.inset(0.5f, 0.5f);
                rimPaint.setShader(null);
                rimPaint.setStrokeWidth(hair);
                rimPaint.setColor(scaleAlpha(isDark ? 0x1FFFFFFF : 0x14000000, ca));
                canvas.drawRoundRect(rf, r - 0.5f, r - 0.5f, rimPaint);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Official Microsoft Fluent UI 24dp search magnifying glass (fluent:search-24-regular)
     * rendered cleanly centered at 19.5dp optical size inside the 40dp address pill.
     */
    static final class CouiSearchGlassIconDrawable extends Drawable {
        private boolean isDark;
        private boolean isFocused;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int sizePx;
        private final float glyphPx;

        CouiSearchGlassIconDrawable(Context ctx, boolean isDark) {
            this(ctx, isDark, false);
        }

        CouiSearchGlassIconDrawable(Context ctx, boolean isDark, boolean isFocused) {
            this.isDark = isDark;
            this.isFocused = isFocused;
            this.sizePx = dp(ctx, 20f);
            this.glyphPx = dpF(ctx, 19.5f);
            paint.setStyle(Paint.Style.FILL);
        }

        void setDarkMode(boolean dark) {
            setAppearance(dark, this.isFocused);
        }

        void setAppearance(boolean dark, boolean focused) {
            if (this.isDark != dark || this.isFocused != focused) {
                this.isDark = dark;
                this.isFocused = focused;
                invalidateSelf();
            }
        }

        @Override public int getIntrinsicWidth() { return sizePx; }
        @Override public int getIntrinsicHeight() { return sizePx; }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int col = isFocused
                    ? (isDark ? 0xFFFFFFFF : 0xFF000000)
                    : (isDark ? 0x8AFFFFFF : 0x78000000);
            paint.setColor(col);
            FluentIcons.drawCentered(canvas, FluentIcons.SEARCH_REGULAR, b.exactCenterX(), b.exactCenterY(), glyphPx, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // =========================================================================
    // TASK 3: ColorOS 17 Settings UI Engine (SettingsActivity + Ldc3 + Lec3)
    // =========================================================================

    /** Hooked into Ldc3.<init>(Context) — configures ColorOS 17 20dp squircle card geometry. */
    public static void onContainmentControllerInit(Object dc3, Context ctx) {
        if (dc3 == null || ctx == null) return;
        try {
            boolean dark = isDarkMode(ctx);
            Class<?> cls = dc3.getClass();
            setFloatField(cls, dc3, "a", dpF(ctx, 20f)); // 20dp outer continuous squircle radius
            setFloatField(cls, dc3, "b", 0f);            // 0dp inner radius so adjacent rows fuse seamlessly
            setIntField(cls, dc3, "c", 0);               // 0px vertical gap between adjacent rows in same card
            int marginH = dp(ctx, 16);
            setIntField(cls, dc3, "d", marginH);         // 16dp horizontal card margin
            setIntField(cls, dc3, "i", marginH);         // 16dp current horizontal margin
            setIntField(cls, dc3, "e", dp(ctx, 12));     // 12dp bottom spacing between cards
            setIntField(cls, dc3, "f", dp(ctx, 15));     // 15dp single-line vertical padding
            setIntField(cls, dc3, "g", dp(ctx, 13));     // 13dp two-line vertical padding
            setIntField(cls, dc3, "h", dark ? 0xFF1C1C1E : 0xFFFFFFFF); // Pure #FFFFFF / #1C1C1E card surface
        } catch (Throwable t) {
            Log.w(TAG, "onContainmentControllerInit failed", t);
        }
    }

    private static void setFloatField(Class<?> cls, Object obj, String name, float val) throws Exception {
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        f.setFloat(obj, val);
    }

    private static void setIntField(Class<?> cls, Object obj, String name, int val) throws Exception {
        Field f = cls.getDeclaredField(name);
        f.setAccessible(true);
        f.setInt(obj, val);
    }

    /** Hooked into SettingsActivity.onResume(). */
    public static void attachToSettings(final Activity activity) {
        if (activity == null) return;
        try {
            final boolean dark = isDarkMode(activity);
            final int canvasColor = dark ? 0xFF000000 : 0xFFF0F1F3;
            styleSettingsWindow(activity, dark, canvasColor);
            styleSettingsActivityChrome(activity, dark, canvasColor);
            final ViewGroup content = activity.findViewById(android.R.id.content);
            if (content != null) {
                content.setBackgroundColor(canvasColor);
                content.post(new Runnable() {
                    @Override
                    public void run() {
                        styleSettingsWindow(activity, dark, canvasColor);
                        styleSettingsActivityChrome(activity, dark, canvasColor);
                        styleSettingsTree(activity, content, dark, canvasColor);
                    }
                });
                content.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        styleSettingsWindow(activity, dark, canvasColor);
                        styleSettingsActivityChrome(activity, dark, canvasColor);
                        styleSettingsTree(activity, content, dark, canvasColor);
                    }
                }, 140);
                installSettingsFragmentObserver(activity);
            }
        } catch (Throwable t) {
            Log.w(TAG, "attachToSettings failed", t);
        }
    }

    /**
     * Round 12: Lightweight throttled observer on SettingsActivity's FragmentContainerView so
     * sub-screens that use ListView (such as SearchEngineSettings) or dynamically resize AppBarLayout
     * automatically receive COUI top inset clearance, overscroll, radio styling, dividers, and chevrons
     * without requiring onResume().
     */
    private static void installSettingsFragmentObserver(final Activity activity) {
        final View fragContent = activity.findViewById(ID_SETTINGS_CONTENT);
        if (fragContent == null || SETTINGS_OBSERVER_TAG.equals(fragContent.getTag())) return;
        fragContent.setTag(SETTINGS_OBSERVER_TAG);
        final long[] lastSync = {0L};
        fragContent.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (sSettingsSlideAnimating) return true;
                long now = SystemClock.uptimeMillis();
                if (now - lastSync[0] < 90L) return true;
                lastSync[0] = now;
                try {
                    boolean dark = isDarkMode(activity);
                    int canvasColor = dark ? 0xFF000000 : 0xFFF0F1F3;
                    syncSettingsHeaderAndSearch(activity, dark);
                    styleSettingsTree(activity, fragContent, dark, canvasColor);
                    View root = activity.findViewById(ID_SETTINGS_ACTIVITY);
                    if (root != null) {
                        View blur = root.findViewWithTag(SETTINGS_TOP_BLUR_TAG);
                        if (blur instanceof CouiTopProgressiveBlurView) {
                            ((CouiTopProgressiveBlurView) blur).syncHeight();
                        }
                    }
                } catch (Throwable ignored) {}
                return true;
            }
        });
    }

    static void styleSettingsWindow(Activity activity, boolean dark, int canvasColor) {
        Window w = activity.getWindow();
        if (w == null) return;
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setBackgroundDrawable(new ColorDrawable(canvasColor));
        View decor = w.getDecorView();
        decor.setBackgroundColor(canvasColor);
        w.setStatusBarColor(canvasColor);
        w.setNavigationBarColor(canvasColor);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setStatusBarContrastEnforced(false);
            w.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ctrl = w.getInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
        }
        // Neutralize EdgeToEdgeBaseLayout (0x7f010478) internal Paint colors that paint #E6E8F0 across y=0..statusBarH!
        styleEdgeToEdgeBaseLayout(activity, canvasColor);
        // Neutralize any Android 15+ DecorView statusBarBackground scrim view
        neutralizeStatusBarScrimViews(activity, decor, canvasColor);
    }

    private static void styleEdgeToEdgeBaseLayout(Activity activity, int canvasColor) {
        if (activity == null) return;
        View e2e = activity.findViewById(ID_EDGE_TO_EDGE_BASE);
        if (e2e == null) return;
        e2e.setBackgroundColor(canvasColor);
        try {
            Class<?> cls = e2e.getClass();
            while (cls != null && cls != ViewGroup.class && cls != Object.class) {
                for (Field f : cls.getDeclaredFields()) {
                    f.setAccessible(true);
                    Object val = f.get(e2e);
                    if (val instanceof Paint) {
                        Paint p = (Paint) val;
                        if (p.getColor() != canvasColor) {
                            p.setColor(canvasColor);
                        }
                    }
                }
                cls = cls.getSuperclass();
            }
            // Also try public setter setStatusBarColor / setNavBarColor if present
            for (Method m : e2e.getClass().getMethods()) {
                String mn = m.getName();
                if (("setStatusBarColor".equals(mn) || "setNavBarColor".equals(mn)
                        || "setStatusBarDividerColor".equals(mn) || "setNavBarDividerColor".equals(mn))
                        && m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == int.class) {
                    m.invoke(e2e, canvasColor);
                }
            }
            e2e.invalidate();
        } catch (Throwable t) {
            Log.w(TAG, "styleEdgeToEdgeBaseLayout failed", t);
        }
    }

    private static Activity unwrapActivity(Context ctx) {
        Context c = ctx;
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    private static void neutralizeStatusBarScrimViews(Activity activity, View root, int canvasColor) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) root;
        int maxSbH = dp(activity, 64);
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child == null) continue;
            int id = child.getId();
            if (id == android.R.id.statusBarBackground) {
                child.setBackgroundColor(canvasColor);
                continue;
            }
            if (id == android.R.id.navigationBarBackground) {
                child.setBackgroundColor(canvasColor);
                continue;
            }
            // Catch any thin edge-to-edge status bar overlay strip sitting at y=0..statusBarHeight
            if (id != android.R.id.content
                    && id != ID_SETTINGS_APP_BAR
                    && id != ID_SETTINGS_CONTENT
                    && id != ID_SETTINGS_TOOLBAR
                    && !SETTINGS_TOP_BLUR_TAG.equals(child.getTag())
                    && !SETTINGS_BACK_TAG.equals(child.getTag())
                    && child.getTop() == 0
                    && child.getHeight() > 0
                    && child.getHeight() <= maxSbH
                    && !(child instanceof TextView)
                    && !(child instanceof ImageView)) {
                Drawable bg = child.getBackground();
                boolean alreadySet = (bg instanceof ColorDrawable && ((ColorDrawable) bg).getColor() == canvasColor);
                if (!alreadySet) {
                    Log.i(TAG, "Neutralized statusBar scrim view: " + child.getClass().getName()
                            + " id=0x" + Integer.toHexString(id) + " h=" + child.getHeight()
                            + " bg=" + (bg != null ? bg.getClass().getSimpleName() : "null"));
                    child.setBackgroundColor(canvasColor);
                }
            }
            // Also inspect direct children of android.R.id.content and CoordinatorLayout
            if (id == android.R.id.content || id == ID_SETTINGS_ACTIVITY
                    || child.getClass().getName().contains("FitWindowsLinearLayout")
                    || child.getClass().getName().contains("ActionBarOverlayLayout")) {
                neutralizeStatusBarScrimViews(activity, child, canvasColor);
            }
        }
    }

    /**
     * Detects whether SettingsActivity is currently displaying the root MainSettings screen
     * (and NOT a sub-settings fragment or active search query).
     * Checks FragmentManager back-stack count + active fragment class (locale-independent),
     * with a clean toolbar title fallback.
     */
    private static boolean isRootSettingsScreen(Activity activity) {
        if (activity == null) return false;
        View searchQuery = activity.findViewById(ID_SEARCH_QUERY_CONTAINER);
        if (searchQuery != null && searchQuery.getVisibility() == View.VISIBLE) {
            return false;
        }
        // Round 17: Fast, exact MultiColumnSettings SlidingPaneLayout check (SettingsActivity.t0)
        Boolean paneOpen = isSettingsSlidingPaneOpen(activity);
        if (paneOpen != null) {
            return !paneOpen;
        }
        try {
            Method getFm = activity.getClass().getMethod("G0");
            Object fm = getFm.invoke(activity);
            if (fm != null) {
                Method getBackStack = fm.getClass().getMethod("L");
                int bsCount = (Integer) getBackStack.invoke(fm);
                if (bsCount > 0) return false;
                Field fStore = fm.getClass().getDeclaredField("c");
                fStore.setAccessible(true);
                Object store = fStore.get(fm);
                if (store != null) {
                    Method getFrags = store.getClass().getMethod("f");
                    Object listObj = getFrags.invoke(store);
                    if (listObj instanceof List<?>) {
                        List<?> frags = (List<?>) listObj;
                        boolean sawMain = false;
                        boolean sawSub = false;
                        for (Object fr : frags) {
                            if (fr == null) continue;
                            String fn = fr.getClass().getName();
                            if (fn.endsWith(".MainSettings")) {
                                sawMain = true;
                            } else if (!fn.contains("MultiColumnSettings")
                                    && !fn.contains("EmptyFragment")
                                    && !fn.contains("RecentSearches")) {
                                // Check if this fragment's view is actually shown
                                try {
                                    Field fView = fr.getClass().getSuperclass() != null ? findFieldUp(fr.getClass(), "Y") : null;
                                    Object fv = fView != null ? fView.get(fr) : null;
                                    if (fv instanceof View && ((View) fv).isShown()) {
                                        sawSub = true;
                                    }
                                } catch (Throwable ignored) {
                                    sawSub = true;
                                }
                            }
                        }
                        if (sawSub) return false;
                        if (sawMain) return true;
                    }
                }
            }
        } catch (Throwable ignored) {}

        // Fallback: inspect Toolbar title text
        View tb = activity.findViewById(ID_SETTINGS_TOOLBAR);
        if (tb instanceof ViewGroup) {
            ViewGroup tbg = (ViewGroup) tb;
            for (int i = 0; i < tbg.getChildCount(); i++) {
                View c = tbg.getChildAt(i);
                if (c instanceof TextView && !(c instanceof EditText)) {
                    CharSequence t = ((TextView) c).getText();
                    if (t != null && t.length() > 0) {
                        return "Settings".contentEquals(t);
                    }
                }
            }
        }
        return false;
    }

    private static Field findFieldUp(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static int getSettingsAppBarBottom(Activity activity) {
        if (activity == null) return 0;
        boolean isRoot = isRootSettingsScreen(activity);
        View rootCoord = activity.findViewById(ID_SETTINGS_ACTIVITY);
        View appBar = activity.findViewById(ID_SETTINGS_APP_BAR);
        View searchBox = activity.findViewById(ID_SEARCH_BOX);
        int bestBottom = 0;
        if (appBar != null && appBar.getBottom() > 0) {
            bestBottom = appBar.getBottom();
        }
        if (searchBox != null && searchBox.isShown() && searchBox.getHeight() > 0 && rootCoord != null) {
            int[] sbLoc = new int[2];
            int[] crLoc = new int[2];
            searchBox.getLocationInWindow(sbLoc);
            rootCoord.getLocationInWindow(crLoc);
            int sbBottom = (sbLoc[1] + searchBox.getHeight()) - crLoc[1];
            if (sbBottom > bestBottom) {
                bestBottom = sbBottom;
            }
        }
        // Validate measured height against expected root-vs-sub layout so a pre-layout stale AppBarLayout
        // bottom (e.g. 430px sub-settings height while large "Settings" title just became VISIBLE) NEVER
        // overwrites sCachedRootAppBarBottom or clamps MainSettings's scroll position upward!
        View largeTv = (appBar != null) ? appBar.findViewWithTag(SETTINGS_LARGE_TITLE_TAG) : null;
        int thresholdPx = dp(activity, 175);
        boolean measurementValid;
        if (isRoot) {
            measurementValid = (bestBottom >= thresholdPx)
                    && (largeTv == null || (largeTv.getVisibility() == View.VISIBLE && largeTv.getHeight() > 0));
        } else {
            measurementValid = (bestBottom > 0 && bestBottom <= thresholdPx)
                    && (largeTv == null || largeTv.getVisibility() != View.VISIBLE);
        }
        if (measurementValid) {
            if (isRoot) {
                sCachedRootAppBarBottom = bestBottom;
            } else {
                sCachedSubAppBarBottom = bestBottom;
            }
            return bestBottom;
        }
        if (isRoot && sCachedRootAppBarBottom > 0) return sCachedRootAppBarBottom;
        if (!isRoot && sCachedSubAppBarBottom > 0) return sCachedSubAppBarBottom;
        return dp(activity, isRoot ? 202 : 132);
    }

    /** Returns +1 if v sits inside MultiColumnSettings's root header pane, -1 if in detail pane, 0 otherwise. */
    private static int getSettingsPaneRole(View v) {
        View cur = v;
        for (int depth = 0; depth < 14 && cur != null; depth++) {
            int id = cur.getId();
            if (id == ID_PREFERENCES_HEADER) return 1;
            if (id == ID_PREFERENCES_DETAIL) return -1;
            if (id == ID_SETTINGS_CONTENT || id == ID_SETTINGS_ACTIVITY) break;
            ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return 0;
    }

    /** Resolves exact AppBarLayout bottom for a specific scrollable view, isolating root vs sub-settings heights. */
    private static int getSettingsAppBarBottomForView(View scrollView, Activity act) {
        Context ctx = scrollView.getContext();
        int paneRole = getSettingsPaneRole(scrollView);
        if (act == null) {
            return (paneRole > 0 && sCachedRootAppBarBottom > 0)
                    ? sCachedRootAppBarBottom
                    : (paneRole < 0 && sCachedSubAppBarBottom > 0 ? sCachedSubAppBarBottom : dp(ctx, paneRole > 0 ? 202 : 132));
        }
        boolean isRootActive = isRootSettingsScreen(act);
        if (paneRole > 0) {
            // Root MainSettings pane: measure ONLY when root is active; otherwise preserve cached root height!
            if (isRootActive) {
                return getSettingsAppBarBottom(act);
            }
            return sCachedRootAppBarBottom > 0 ? sCachedRootAppBarBottom : dp(ctx, 202);
        } else if (paneRole < 0) {
            // Sub-settings detail pane: measure ONLY when sub-settings is active; otherwise preserve cached sub height!
            if (!isRootActive) {
                return getSettingsAppBarBottom(act);
            }
            return sCachedSubAppBarBottom > 0 ? sCachedSubAppBarBottom : dp(ctx, 132);
        }
        return getSettingsAppBarBottom(act);
    }

    /**
     * Synchronizes Root Settings large display title ("Settings") vs Sub-Settings inline title,
     * circular 40dp Liquid Glass back button, and persistent 1:1 COUI Search capsule.
     * Safe to invoke from attachToSettings(), OnPreDrawListener, and onSettingsDrawOver().
     */
    private static void syncSettingsHeaderAndSearch(final Activity activity, final boolean dark) {
        if (activity == null) return;
        View searchQuery = activity.findViewById(ID_SEARCH_QUERY_CONTAINER);
        boolean inSearch = (searchQuery != null && searchQuery.getVisibility() == View.VISIBLE);
        boolean isRoot = !inSearch && isRootSettingsScreen(activity);

        CharSequence currentTitle = "Settings";
        View toolbarView = activity.findViewById(ID_SETTINGS_TOOLBAR);
        if (toolbarView instanceof ViewGroup) {
            ViewGroup toolbar = (ViewGroup) toolbarView;
            View stockNavBtn = null;
            for (int i = 0; i < toolbar.getChildCount(); i++) {
                View child = toolbar.getChildAt(i);
                String cName = child.getClass().getName();
                if (child instanceof TextView && !(child instanceof EditText)) {
                    TextView tv = (TextView) child;
                    if (tv.getText() != null && tv.getText().length() > 0) {
                        currentTitle = tv.getText();
                    }
                    tv.setTextColor(dark ? 0xE6FFFFFF : 0xFF191919);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
                    tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    if (isRoot || inSearch) {
                        if (tv.getVisibility() != View.INVISIBLE) tv.setVisibility(View.INVISIBLE);
                        if (tv.getAlpha() != 0f) tv.setAlpha(0f);
                    } else {
                        if (tv.getVisibility() != View.VISIBLE) tv.setVisibility(View.VISIBLE);
                        if (tv.getAlpha() != 1f) tv.setAlpha(1f);
                    }
                } else if (cName.contains("ActionMenuView")) {
                    if (child.getVisibility() != View.GONE) child.setVisibility(View.GONE);
                } else if (child instanceof ImageButton) {
                    stockNavBtn = child;
                    if (child.getVisibility() != View.INVISIBLE) child.setVisibility(View.INVISIBLE);
                    if (child.getAlpha() != 0f) child.setAlpha(0f);
                    child.setClickable(false);
                }
            }

            ViewParent tp = toolbar.getParent();
            if (tp instanceof FrameLayout) {
                FrameLayout holder = (FrameLayout) tp;
                View existingBtn = holder.findViewWithTag(SETTINGS_BACK_TAG);
                if (existingBtn instanceof CouiSettingsBackButtonView) {
                    CouiSettingsBackButtonView backBtn = (CouiSettingsBackButtonView) existingBtn;
                    backBtn.setDarkMode(dark);
                    if (stockNavBtn != null) backBtn.setStockNavButton(stockNavBtn);
                    int wantVis = inSearch ? View.GONE : View.VISIBLE;
                    if (backBtn.getVisibility() != wantVis) backBtn.setVisibility(wantVis);
                }
            }
        }

        // Large "Settings" ColorOS 17 display heading EXCLUSIVELY on root MainSettings (below back button row)
        View appBarView = activity.findViewById(ID_SETTINGS_APP_BAR);
        if (appBarView instanceof ViewGroup) {
            ViewGroup appBar = (ViewGroup) appBarView;
            View existingLarge = appBar.findViewWithTag(SETTINGS_LARGE_TITLE_TAG);
            TextView largeTv;
            if (existingLarge instanceof TextView) {
                largeTv = (TextView) existingLarge;
            } else {
                largeTv = new TextView(activity);
                largeTv.setTag(SETTINGS_LARGE_TITLE_TAG);
                largeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 33f);
                largeTv.setIncludeFontPadding(false);
                if (Build.VERSION.SDK_INT >= 28) {
                    largeTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, 650, false));
                } else {
                    largeTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                }
                largeTv.setPadding(dp(activity, 18), dp(activity, 22), dp(activity, 18), dp(activity, 14));
                LinearLayout.LayoutParams ltp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                int insertAt = Math.min(1, appBar.getChildCount());
                appBar.addView(largeTv, insertAt, ltp);
            }
            int wantLargeTop = dp(activity, 22);
            if (largeTv.getPaddingTop() != wantLargeTop) {
                largeTv.setPadding(dp(activity, 18), wantLargeTop, dp(activity, 18), dp(activity, 14));
            }
            CharSequence wantLabel = (currentTitle != null && currentTitle.length() > 0) ? currentTitle : "Settings";
            if (!wantLabel.equals(largeTv.getText())) {
                largeTv.setText(wantLabel);
            }
            int largeCol = dark ? 0xF2FFFFFF : 0xFF191919;
            if (largeTv.getCurrentTextColor() != largeCol) {
                largeTv.setTextColor(largeCol);
            }
            int wantLargeVis = isRoot ? View.VISIBLE : View.GONE;
            if (largeTv.getVisibility() != wantLargeVis) {
                largeTv.setVisibility(wantLargeVis);
            }
        }

        // Keep Settings search pill ALWAYS visible & styled 1:1 with settings-coloros.jpg across all sub-settings!
        View searchBox = activity.findViewById(ID_SEARCH_BOX);
        if (searchBox != null) {
            if (!inSearch && searchBox.getVisibility() != View.VISIBLE) {
                searchBox.setVisibility(View.VISIBLE);
            }
            if (searchBox.getAlpha() < 0.99f && !inSearch) {
                searchBox.setAlpha(1f);
            }
            styleCouiSearchBox(searchBox, dark, isRoot, false);
        }
        if (searchQuery != null) {
            styleCouiSearchBox(searchQuery, dark, false, true);
        }
    }

    private static void styleSettingsActivityChrome(final Activity activity, final boolean dark, final int canvasColor) {
        final View rootView = activity.findViewById(ID_SETTINGS_ACTIVITY);
        if (rootView != null) {
            rootView.setBackgroundColor(canvasColor);
            // Strip R8-obfuscated CoordinatorLayout.G (mStatusBarBackground) and public method if present
            try {
                Field fSb = rootView.getClass().getDeclaredField("G");
                fSb.setAccessible(true);
                fSb.set(rootView, null);
                rootView.invalidate();
            } catch (Throwable ignored) {}
            try {
                Method setSbBg = rootView.getClass().getMethod("setStatusBarBackground", Drawable.class);
                setSbBg.invoke(rootView, (Drawable) null);
            } catch (Throwable ignored) {}
        }

        final View fragContent = activity.findViewById(ID_SETTINGS_CONTENT);
        if (fragContent != null) {
            fragContent.setBackgroundColor(canvasColor);
            // Replace CoordinatorLayout.LayoutParams with a fresh (MATCH_PARENT, MATCH_PARENT) instance
            // to cleanly strip R8-obfuscated AppBarLayout$ScrollingViewBehavior so content extends to y=0!
            ViewGroup.LayoutParams flp = fragContent.getLayoutParams();
            if (flp != null) {
                boolean hasBehavior = false;
                for (Field f : flp.getClass().getDeclaredFields()) {
                    try {
                        f.setAccessible(true);
                        Object val = f.get(flp);
                        if (val != null && val.getClass().getName().contains("Behavior")) {
                            hasBehavior = true;
                            f.set(flp, null);
                        }
                    } catch (Throwable ignored) {}
                }
                if (hasBehavior) {
                    try {
                        ViewGroup.LayoutParams cleanLp = (ViewGroup.LayoutParams) flp.getClass()
                                .getConstructor(int.class, int.class)
                                .newInstance(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                        fragContent.setLayoutParams(cleanLp);
                        Log.i(TAG, "Cleared FragmentContainerView ScrollingViewBehavior for scroll-under blur");
                    } catch (Throwable t) {
                        fragContent.requestLayout();
                    }
                }
            }
        }

        final View appBar = activity.findViewById(ID_SETTINGS_APP_BAR);
        if (appBar != null) {
            appBar.setBackground(null);
            appBar.setElevation(0f);
            appBar.setOutlineProvider(null);
            appBar.setWillNotDraw(true);
            // Strip R8-obfuscated AppBarLayout.M (statusBarForeground), B (liftOnScrollColor), z (liftOnScroll)
            try {
                Field fM = appBar.getClass().getDeclaredField("M");
                fM.setAccessible(true);
                if (fM.get(appBar) != null) {
                    fM.set(appBar, null);
                    Log.i(TAG, "Cleared AppBarLayout.M statusBarForeground");
                }
            } catch (Throwable ignored) {}
            try {
                Field fN = appBar.getClass().getDeclaredField("N");
                fN.setAccessible(true);
                fN.set(appBar, null);
            } catch (Throwable ignored) {}
            try {
                Field fB = appBar.getClass().getDeclaredField("B");
                fB.setAccessible(true);
                fB.set(appBar, null);
            } catch (Throwable ignored) {}
            try {
                Field fZ = appBar.getClass().getDeclaredField("z");
                fZ.setAccessible(true);
                fZ.setBoolean(appBar, false);
            } catch (Throwable ignored) {}
            try {
                Method setLift = appBar.getClass().getMethod("setLiftOnScroll", boolean.class);
                setLift.invoke(appBar, false);
            } catch (Throwable ignored) {}
            try {
                Method setSbFg = appBar.getClass().getMethod("setStatusBarForeground", Drawable.class);
                setSbFg.invoke(appBar, (Drawable) null);
            } catch (Throwable ignored) {}
            appBar.invalidate();
        }

        // Install / update scroll-under progressive frosted top-bar blur ABOVE FragmentContainerView and BELOW AppBarLayout
        if (rootView instanceof ViewGroup && appBar != null && fragContent != null) {
            ViewGroup coord = (ViewGroup) rootView;
            View existingBlur = coord.findViewWithTag(SETTINGS_TOP_BLUR_TAG);
            final CouiTopProgressiveBlurView blurView;
            if (existingBlur instanceof CouiTopProgressiveBlurView) {
                blurView = (CouiTopProgressiveBlurView) existingBlur;
                blurView.setDarkMode(dark);
            } else {
                blurView = new CouiTopProgressiveBlurView(activity, fragContent, appBar, dark);
                blurView.setTag(SETTINGS_TOP_BLUR_TAG);
                int blurH = getSettingsAppBarBottom(activity) + dp(activity, 28);
                ViewGroup.LayoutParams blp = new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, blurH);
                // Add AFTER FragmentContainerView so blur renders ON TOP of scrolling cards, then bring AppBarLayout on top!
                coord.addView(blurView, blp);
            }
            blurView.bringToFront();
            appBar.bringToFront();
            blurView.syncHeight();
        }

        View toolbarView = activity.findViewById(ID_SETTINGS_TOOLBAR);
        if (toolbarView instanceof ViewGroup) {
            final ViewGroup toolbar = (ViewGroup) toolbarView;
            toolbar.setBackground(null);
            toolbar.setElevation(0f);

            // Reserve exact horizontal space for our 40dp floating glass back button (16dp margin + 40dp btn + 12dp gap = 68dp)
            try {
                Method setInset = toolbar.getClass().getMethod("setContentInsetStartWithNavigation", int.class);
                setInset.invoke(toolbar, dp(activity, 68));
            } catch (Throwable ignored) {}
            try {
                Method setRel = toolbar.getClass().getMethod("setContentInsetsRelative", int.class, int.class);
                setRel.invoke(toolbar, dp(activity, 68), dp(activity, 16));
            } catch (Throwable ignored) {}
            try {
                Method setTitleStart = toolbar.getClass().getMethod("setTitleMarginStart", int.class);
                setTitleStart.invoke(toolbar, 0);
            } catch (Throwable ignored) {}

            // Hide built-in MaterialToolbar nav ImageButton & overflow ActionMenuView; style title TextView
            View stockNavBtn = null;
            for (int i = 0; i < toolbar.getChildCount(); i++) {
                View child = toolbar.getChildAt(i);
                String cName = child.getClass().getName();
                if (child instanceof TextView && !(child instanceof EditText)) {
                    TextView tv = (TextView) child;
                    tv.setTextColor(dark ? 0xE6FFFFFF : 0xFF191919);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
                    tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                } else if (cName.contains("ActionMenuView")) {
                    child.setVisibility(View.GONE);
                } else if (child instanceof ImageButton) {
                    stockNavBtn = child;
                    child.setVisibility(View.INVISIBLE);
                    child.setAlpha(0f);
                    child.setClickable(false);
                }
            }

            // Install / update our authentic 40dp ColorOS 17 Liquid Glass circular back button in Toolbar's parent FrameLayout
            ViewParent tp = toolbar.getParent();
            if (tp instanceof FrameLayout) {
                FrameLayout holder = (FrameLayout) tp;
                holder.setClipChildren(false);
                holder.setClipToPadding(false);
                View existingBtn = holder.findViewWithTag(SETTINGS_BACK_TAG);
                CouiSettingsBackButtonView backBtn;
                if (existingBtn instanceof CouiSettingsBackButtonView) {
                    backBtn = (CouiSettingsBackButtonView) existingBtn;
                    backBtn.setDarkMode(dark);
                    backBtn.setStockNavButton(stockNavBtn);
                } else {
                    backBtn = new CouiSettingsBackButtonView(activity, dark, stockNavBtn);
                    backBtn.setTag(SETTINGS_BACK_TAG);
                    int size = dp(activity, 40);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                            size, size, Gravity.START | Gravity.CENTER_VERTICAL);
                    lp.leftMargin = dp(activity, 16);
                    holder.addView(backBtn, lp);
                }
                // Hide our circular back button only when the full-width active search query bar is open
                View searchQuery = activity.findViewById(ID_SEARCH_QUERY_CONTAINER);
                boolean inSearch = (searchQuery != null && searchQuery.getVisibility() == View.VISIBLE);
                backBtn.setVisibility(inSearch ? View.GONE : View.VISIBLE);
                backBtn.bringToFront();
            }
        }

        // Style root large title, back button, and 1:1 COUI search capsule ("Search", 42dp, #FFFFFF/#1C1C1E)
        syncSettingsHeaderAndSearch(activity, dark);
    }

    /** Helper returning the system status bar height in pixels (used by NTP heading & header layouts). */
    private static int getStatusBarHeight(Context ctx) {
        if (ctx == null) return 0;
        int resId = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? ctx.getResources().getDimensionPixelSize(resId) : dp(ctx, 36);
    }

    /** 2-arg overload used by Hub / Tab Switcher ("Search your tabs") without overriding its label text. */
    private static void styleCouiSearchBox(View box, boolean dark) {
        if (box == null) return;
        Context ctx = box.getContext();
        GradientDrawable pill = new GradientDrawable();
        pill.setShape(GradientDrawable.RECTANGLE);
        pill.setCornerRadius(dpF(ctx, 22f));
        pill.setColor(dark ? 0xFF1C1C1E : 0xFFFFFFFF);
        pill.setStroke(Math.max(1, dp(ctx, 0.5f)), dark ? 0x1EFFFFFF : 0x12000000);
        box.setBackground(pill);
        box.setMinimumHeight(dp(ctx, 42));
        if (box instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) box;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                if (c instanceof ImageView) {
                    ((ImageView) c).setColorFilter(dark ? 0x8AFFFFFF : 0xFF8C8C8C, PorterDuff.Mode.SRC_IN);
                } else if (c instanceof TextView) {
                    TextView tv = (TextView) c;
                    tv.setTextColor(dark ? 0x8AFFFFFF : 0xFF8C8C8C);
                    tv.setHintTextColor(dark ? 0x8AFFFFFF : 0xFF8C8C8C);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                    tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                }
            }
        }
    }

    /**
     * Styles Titanium Settings search capsule (ID_SEARCH_BOX & ID_SEARCH_QUERY_CONTAINER)
     * 1:1 with ColorOS 17 Settings (settings-coloros.jpg):
     * - 42dp height, full capsule radius (21dp), 16dp horizontal margins.
     * - Pure #FFFFFF (Light) / #1C1C1E (Dark) fill with subtle 0.5dp hairline contour.
     * - Microsoft Fluent UI search-24-regular icon (19dp, #8C8C8C) + "Search" placeholder (15sp, #8C8C8C).
     * - Zero microphone icon clutter.
     */
    private static void styleCouiSearchBox(View box, boolean dark, boolean isRoot, boolean isQueryContainer) {
        if (box == null) return;
        Context ctx = box.getContext();
        int pillH = dp(ctx, 42);
        int marginH = dp(ctx, 16);
        int topM = isQueryContainer ? dp(ctx, 4) : (isRoot ? dp(ctx, 2) : dp(ctx, 6));
        int botM = isQueryContainer ? dp(ctx, 4) : dp(ctx, 10);

        String bgTag = "coui_set_sb_r16_" + (dark ? "d" : "l") + "_" + (isQueryContainer ? "q" : "b");
        if (!bgTag.equals(box.getTag())) {
            GradientDrawable pill = new GradientDrawable();
            pill.setShape(GradientDrawable.RECTANGLE);
            pill.setCornerRadius(dpF(ctx, 21f));
            pill.setColor(dark ? 0xFF1C1C1E : 0xFFFFFFFF);
            pill.setStroke(Math.max(1, dp(ctx, 0.5f)), dark ? 0x1EFFFFFF : 0x12000000);
            box.setBackground(pill);
            box.setTag(bgTag);
        }
        if (box.getMinimumHeight() != pillH) {
            box.setMinimumHeight(pillH);
        }
        box.setElevation(0f);

        ViewGroup.LayoutParams lp = box.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            boolean dirty = false;
            if (mlp.height != pillH) { mlp.height = pillH; dirty = true; }
            if (!isQueryContainer) {
                if (mlp.width != ViewGroup.LayoutParams.MATCH_PARENT) { mlp.width = ViewGroup.LayoutParams.MATCH_PARENT; dirty = true; }
                if (mlp.leftMargin != marginH || mlp.rightMargin != marginH) {
                    mlp.leftMargin = marginH;
                    mlp.rightMargin = marginH;
                    mlp.setMarginStart(marginH);
                    mlp.setMarginEnd(marginH);
                    dirty = true;
                }
                if (mlp.topMargin != topM || mlp.bottomMargin != botM) {
                    mlp.topMargin = topM;
                    mlp.bottomMargin = botM;
                    dirty = true;
                }
            } else {
                if (mlp.leftMargin != marginH || mlp.rightMargin != marginH) {
                    mlp.leftMargin = marginH;
                    mlp.rightMargin = marginH;
                    mlp.setMarginStart(marginH);
                    mlp.setMarginEnd(marginH);
                    dirty = true;
                }
            }
            if (dirty) {
                box.setLayoutParams(mlp);
            }
        }

        if (box instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) box;
            int iconColor = dark ? 0x8AFFFFFF : 0xFF8C8C8C;
            int activeIconColor = dark ? 0xE6FFFFFF : 0xFF191919;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                int cid = c.getId();
                if (c instanceof ImageView) {
                    ImageView iv = (ImageView) c;
                    if (!isQueryContainer) {
                        if (cid == ID_SEARCH_BOX_ICON || i == 0) {
                            String icTag = "coui_set_fluent_search_" + (dark ? "d" : "l");
                            if (!icTag.equals(iv.getTag())) {
                                iv.clearColorFilter();
                                iv.setImageTintList(null);
                                iv.setBackground(null);
                                iv.setPadding(0, 0, 0, 0);
                                iv.setScaleType(ImageView.ScaleType.CENTER);
                                iv.setImageDrawable(new CouiSettingsFluentIconDrawable(ctx, FluentIcons.SEARCH_REGULAR, 19f, iconColor));
                                iv.setTag(icTag);
                            }
                            ViewGroup.LayoutParams ilp = iv.getLayoutParams();
                            if (ilp instanceof ViewGroup.MarginLayoutParams) {
                                ViewGroup.MarginLayoutParams imlp = (ViewGroup.MarginLayoutParams) ilp;
                                int sz = dp(ctx, 20);
                                if (imlp.width != sz || imlp.height != sz
                                        || imlp.getMarginStart() != dp(ctx, 14) || imlp.getMarginEnd() != dp(ctx, 10)) {
                                    imlp.width = sz;
                                    imlp.height = sz;
                                    imlp.setMarginStart(dp(ctx, 14));
                                    imlp.setMarginEnd(dp(ctx, 10));
                                    iv.setLayoutParams(imlp);
                                }
                            }
                        } else {
                            // Suppress any trailing mic or auxiliary icon inside the search capsule
                            if (iv.getVisibility() != View.GONE) iv.setVisibility(View.GONE);
                        }
                    } else {
                        // Active search query container: Fluent back arrow (start) + Fluent dismiss (end)
                        if (cid == ID_SEARCH_BACK_ICON) {
                            String bt = "coui_sq_back_" + (dark ? "d" : "l");
                            if (!bt.equals(iv.getTag())) {
                                iv.clearColorFilter();
                                iv.setImageTintList(null);
                                iv.setImageDrawable(new CouiSettingsFluentIconDrawable(ctx, FluentIcons.BACK, 20f, activeIconColor));
                                iv.setTag(bt);
                            }
                        } else if (cid == ID_SEARCH_CLEAR_BTN) {
                            String ct = "coui_sq_clr_" + (dark ? "d" : "l");
                            if (!ct.equals(iv.getTag())) {
                                iv.clearColorFilter();
                                iv.setImageTintList(null);
                                iv.setImageDrawable(new CouiSettingsFluentIconDrawable(ctx, FluentIcons.DISMISS, 18f, iconColor));
                                iv.setTag(ct);
                            }
                        } else {
                            iv.setColorFilter(iconColor, PorterDuff.Mode.SRC_IN);
                        }
                    }
                } else if (c instanceof EditText) {
                    EditText et = (EditText) c;
                    et.setTextColor(dark ? 0xE6FFFFFF : 0xFF191919);
                    et.setHintTextColor(iconColor);
                    et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                    et.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                    if (!"Search".contentEquals(et.getHint())) {
                        et.setHint("Search");
                    }
                } else if (c instanceof TextView) {
                    TextView tv = (TextView) c;
                    tv.setTextColor(iconColor);
                    tv.setHintTextColor(iconColor);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                    tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                    tv.setGravity(Gravity.CENTER_VERTICAL);
                    if (!isQueryContainer && !"Search".contentEquals(tv.getText())) {
                        tv.setText("Search");
                    }
                }
            }
        }
    }

    /** Crisp Fluent UI vector icon drawable for Settings search capsule & active query bar. */
    private static final class CouiSettingsFluentIconDrawable extends Drawable {
        private final int iconId;
        private final int sizePx;
        private final float glyphPx;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        CouiSettingsFluentIconDrawable(Context ctx, int iconId, float glyphDp, int color) {
            this.iconId = iconId;
            this.sizePx = dp(ctx, Math.max(20f, glyphDp + 2f));
            this.glyphPx = dpF(ctx, glyphDp);
            this.paint.setStyle(Paint.Style.FILL);
            this.paint.setColor(color);
        }

        @Override public int getIntrinsicWidth() { return sizePx; }
        @Override public int getIntrinsicHeight() { return sizePx; }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            FluentIcons.drawCentered(canvas, iconId, b.exactCenterX(), b.exactCenterY(), glyphPx, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Round 16: Universal sub-settings horizontal gutter normalization.
     * Walks upward from any Settings RecyclerView, ListView, or ScrollView through all wrapper
     * containers up to FragmentContainerView (ID_SETTINGS_CONTENT) and strips redundant left/right
     * padding & margins so EVERY card across EVERY sub-settings screen resolves to exact 16dp gutters.
     */
    private static void normalizeSettingsHorizontalGutter(View scrollOrList) {
        if (scrollOrList == null) return;
        View cur = scrollOrList;
        for (int depth = 0; depth < 8 && cur != null; depth++) {
            int id = cur.getId();
            if (id == ID_SETTINGS_ACTIVITY || id == android.R.id.content) break;
            if (cur != scrollOrList) {
                if (cur.getPaddingLeft() != 0 || cur.getPaddingRight() != 0) {
                    cur.setPadding(0, cur.getPaddingTop(), 0, cur.getPaddingBottom());
                }
                ViewGroup.LayoutParams lp = cur.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    if (mlp.leftMargin != 0 || mlp.rightMargin != 0) {
                        mlp.leftMargin = 0;
                        mlp.rightMargin = 0;
                        mlp.setMarginStart(0);
                        mlp.setMarginEnd(0);
                        cur.setLayoutParams(mlp);
                    }
                }
            }
            if (id == ID_SETTINGS_CONTENT) break;
            ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
    }

    private static void applySettingsRecyclerPadding(View rv, Activity activity) {
        Context ctx = rv.getContext();
        Activity act = (activity != null) ? activity : unwrapActivity(ctx);
        normalizeSettingsHorizontalGutter(rv);
        if (act != null) {
            int role = getSettingsPaneRole(rv);
            boolean isRootActive = isRootSettingsScreen(act);
            // Never shrink hidden MainSettings padding while viewing a sub-page (or vice versa)
            if ((role > 0 && !isRootActive) || (role < 0 && isRootActive)) {
                return;
            }
        }
        int topPad = getSettingsAppBarBottomForView(rv, act) + dp(ctx, 12);
        int botPad = dp(ctx, 28);
        int oldTop = rv.getPaddingTop();
        boolean atTopBefore = !rv.canScrollVertically(-1);
        if (rv.getPaddingLeft() != 0 || rv.getPaddingRight() != 0
                || Math.abs(oldTop - topPad) > dp(ctx, 2)
                || rv.getPaddingBottom() < botPad) {
            rv.setPadding(0, topPad, 0, botPad);
            if (topPad > oldTop && (atTopBefore || oldTop < dp(ctx, 220))) {
                try {
                    rv.scrollBy(0, -(topPad - oldTop));
                } catch (Throwable ignored) {}
            }
        }
        if (rv instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) rv;
            if (vg.getClipToPadding()) {
                vg.setClipToPadding(false);
            }
        }
    }

    private static void styleSettingsTree(Activity activity, View view, boolean dark, int canvasColor) {
        if (view == null) return;
        String cls = view.getClass().getName();
        if (cls.contains("RecyclerView")) {
            view.setBackgroundColor(canvasColor);
            applySettingsRecyclerPadding(view, activity);
            if (view instanceof ViewGroup) {
                ViewGroup rv = (ViewGroup) view;
                attachCouiOverscroll(rv);
                for (int i = 0; i < rv.getChildCount(); i++) {
                    stylePreferenceItemView(rv.getChildAt(i), dark, null);
                }
            }
        } else if (view instanceof ListView) {
            styleSettingsListView(activity, (ListView) view, dark, canvasColor);
            return;
        } else if (view instanceof ScrollView || cls.contains("NestedScrollView")) {
            view.setBackgroundColor(canvasColor);
            applySettingsRecyclerPadding(view, activity);
            if (view instanceof ViewGroup) {
                attachCouiOverscroll((ViewGroup) view);
            }
        }
        styleCouiControlsRecursive(view, dark);
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                styleSettingsTree(activity, vg.getChildAt(i), dark, canvasColor);
            }
        }
    }

    /** Styles RadioButtonWithDescriptionLayout, CheckBoxes, SeekBars, and Buttons anywhere inside Settings. */
    private static void styleCouiControlsRecursive(View v, boolean dark) {
        if (v == null) return;
        Context ctx = v.getContext();
        String cls = v.getClass().getName();

        if (cls.contains("RadioButtonWithDescriptionLayout") && v instanceof ViewGroup) {
            styleCouiRadioGroupCard((ViewGroup) v, dark);
            return;
        }
        if (v instanceof RadioButton) {
            styleCouiRadioButton((RadioButton) v, dark);
        } else if (v instanceof CheckBox) {
            styleCouiCheckBox((CheckBox) v, dark);
        } else if (v instanceof SeekBar) {
            styleCouiSeekBar((SeekBar) v, dark);
        } else if (v instanceof Button && !(v instanceof CompoundButton)) {
            styleCouiButton((Button) v, dark);
        }
    }

    /**
     * Full ColorOS 17 refactor for RadioButtonWithDescriptionLayout cards across ALL sub-settings
     * (Address bar Top/Bottom, Appearance/Theme, Homepage, Cookies, WebRTC, Site settings, Do Not Track):
     * - Eliminates excessive horizontal margins that shrink cards toward center (address-bar-settings.jpg).
     * - Replaces M3 double-ring radio buttons with authentic borderless ColorOS 17 #0080FF/#1A8CFF radios.
     * - Applies uniform 16dp horizontal / 14dp vertical padding, 16sp Medium titles, 13sp muted descriptions,
     *   and thin 0.5dp-0.75dp 16dp-inset hairline dividers between options inside the same card.
     */
    private static void styleCouiRadioGroupCard(ViewGroup group, boolean dark) {
        Context ctx = group.getContext();
        // Zero any extra margins/padding on RadioButtonWithDescriptionLayout itself so its parent card
        // spans the full screen width with exact 16dp left/right gutters!
        ViewGroup.LayoutParams glp = group.getLayoutParams();
        if (glp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams gmlp = (ViewGroup.MarginLayoutParams) glp;
            if (gmlp.leftMargin != 0 || gmlp.rightMargin != 0 || gmlp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                gmlp.leftMargin = 0;
                gmlp.rightMargin = 0;
                gmlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                group.setLayoutParams(gmlp);
            }
        }
        if (group.getPaddingLeft() != 0 || group.getPaddingRight() != 0) {
            group.setPadding(0, group.getPaddingTop(), 0, group.getPaddingBottom());
        }

        // Walk upward to the direct RecyclerView child (cardRoot) and enforce static fixed 16dp margins
        // + 20dp ColorOS 17 squircle card surface (fixes Homepage "Open this page" & Address bar cards!).
        View cardRoot = group;
        ViewParent curP = group.getParent();
        for (int depth = 0; depth < 6 && curP instanceof View; depth++) {
            View pv = (View) curP;
            if (pv.getClass().getName().contains("RecyclerView") || pv instanceof ListView || pv instanceof ScrollView) {
                break;
            }
            cardRoot = pv;
            curP = pv.getParent();
        }
        if (cardRoot != null) {
            int wantMargin = dp(ctx, 16);
            ViewGroup.LayoutParams clp = cardRoot.getLayoutParams();
            if (clp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams cmlp = (ViewGroup.MarginLayoutParams) clp;
                if (cmlp.leftMargin != wantMargin || cmlp.rightMargin != wantMargin
                        || cmlp.getMarginStart() != wantMargin || cmlp.getMarginEnd() != wantMargin
                        || cmlp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                    cmlp.leftMargin = wantMargin;
                    cmlp.rightMargin = wantMargin;
                    cmlp.setMarginStart(wantMargin);
                    cmlp.setMarginEnd(wantMargin);
                    cmlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    cardRoot.setLayoutParams(cmlp);
                }
            }
            if (cardRoot.getPaddingLeft() != 0 || cardRoot.getPaddingRight() != 0) {
                cardRoot.setPadding(0, cardRoot.getPaddingTop(), 0, cardRoot.getPaddingBottom());
            }
            String cardBgTag = "coui_radio_card_bg_" + (dark ? "d" : "l");
            if (!cardBgTag.equals(cardRoot.getTag())) {
                GradientDrawable cardBg = new GradientDrawable();
                cardBg.setShape(GradientDrawable.RECTANGLE);
                cardBg.setCornerRadius(dpF(ctx, 20f));
                cardBg.setColor(dark ? 0xFF1C1C1E : 0xFFFFFFFF);
                cardRoot.setBackground(cardBg);
                cardRoot.setTag(cardBgTag);
            }
            // Style header label inside RadioButtonGroupHomepagePreference ("Open this page" id=0x7f010da6)
            View headerTv = cardRoot.findViewById(ID_HOMEPAGE_RADIO_TITLE);
            if (headerTv instanceof TextView && headerTv.getParent() == cardRoot) {
                TextView htv = (TextView) headerTv;
                htv.setTextColor(dark ? 0x8AFFFFFF : 0xFF7F7F7F);
                htv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                htv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                int hpH = dp(ctx, 16);
                if (htv.getPaddingLeft() != hpH || htv.getPaddingRight() != hpH) {
                    htv.setPadding(hpH, dp(ctx, 14), hpH, dp(ctx, 6));
                }
            }
        }

        // Count visible option rows so we draw hairline dividers strictly between adjacent rows
        List<View> visibleRows = new ArrayList<>();
        for (int i = 0; i < group.getChildCount(); i++) {
            View row = group.getChildAt(i);
            if (row != null && row.getVisibility() == View.VISIBLE) {
                visibleRows.add(row);
            }
        }

        int padH = dp(ctx, 16);
        int padV = dp(ctx, 14);
        int minH = dp(ctx, 54);
        int radioEndMargin = dp(ctx, 14);
        for (int idx = 0; idx < visibleRows.size(); idx++) {
            View row = visibleRows.get(idx);
            ViewGroup.LayoutParams rlp = row.getLayoutParams();
            if (rlp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams rmlp = (ViewGroup.MarginLayoutParams) rlp;
                if (rmlp.leftMargin != 0 || rmlp.rightMargin != 0 || rmlp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                    rmlp.leftMargin = 0;
                    rmlp.rightMargin = 0;
                    rmlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    row.setLayoutParams(rmlp);
                }
            }
            if (row.getPaddingLeft() != padH || row.getPaddingRight() != padH
                    || row.getPaddingTop() != padV || row.getPaddingBottom() != padV) {
                row.setPadding(padH, padV, padH, padV);
            }
            if (row.getMinimumHeight() < minH) {
                row.setMinimumHeight(minH);
            }

            RadioButton rb = row.findViewById(ID_RADIO_BUTTON);
            if (rb == null) rb = findRadioButtonRecursive(row);
            if (rb != null) {
                styleCouiRadioButton(rb, dark);
                ViewGroup.LayoutParams blp = rb.getLayoutParams();
                if (blp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams bmlp = (ViewGroup.MarginLayoutParams) blp;
                    if (bmlp.getMarginEnd() != radioEndMargin || bmlp.getMarginStart() != 0) {
                        bmlp.setMarginStart(0);
                        bmlp.setMarginEnd(radioEndMargin);
                        rb.setLayoutParams(bmlp);
                    }
                }
            }

            // Style primary title & description typography inside RadioButtonWithDescription
            View prim = row.findViewById(ID_RADIO_PRIMARY);
            if (prim == null) prim = row.findViewById(0x7f010da6);
            if (prim instanceof TextView) {
                TextView tv = (TextView) prim;
                tv.setTextColor(dark ? 0xE6FFFFFF : 0xFF191919);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
                tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            }
            View desc = row.findViewById(ID_RADIO_DESC);
            if (desc instanceof TextView) {
                TextView tv = (TextView) desc;
                tv.setTextColor(dark ? 0x73FFFFFF : 0xFF8C8C8C);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            }

            boolean drawDiv = (idx + 1 < visibleRows.size());
            Drawable fg = row.getForeground();
            if (fg instanceof CouiListRowOverlayDrawable) {
                ((CouiListRowOverlayDrawable) fg).update(dark, drawDiv, false);
            } else {
                row.setForeground(new CouiListRowOverlayDrawable(ctx, dark, drawDiv, false));
            }
        }
    }

    private static RadioButton findRadioButtonRecursive(View v) {
        if (v instanceof RadioButton) return (RadioButton) v;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                RadioButton r = findRadioButtonRecursive(vg.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    private static void styleCouiCheckBox(CheckBox cb, boolean dark) {
        if (cb == null) return;
        String tag = "coui_cb_" + (dark ? "d" : "l");
        if (tag.equals(cb.getTag())) return;
        cb.setTag(tag);
        cb.setButtonTintList(null);
        cb.setButtonDrawable(new CouiCheckBoxDrawable(cb.getContext(), dark));
    }

    private static final class CouiCheckBoxDrawable extends Drawable {
        private final Context ctx;
        private final boolean isDark;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final int sizePx;
        private boolean checked = false;

        CouiCheckBoxDrawable(Context ctx, boolean isDark) {
            this.ctx = ctx;
            this.isDark = isDark;
            this.sizePx = dp(ctx, 22);
        }

        @Override public int getIntrinsicWidth() { return sizePx; }
        @Override public int getIntrinsicHeight() { return sizePx; }
        @Override public boolean isStateful() { return true; }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean now = false;
            if (state != null) {
                for (int s : state) {
                    if (s == android.R.attr.state_checked) { now = true; break; }
                }
            }
            if (now != checked) { checked = now; invalidateSelf(); return true; }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float half = dpF(ctx, 9.5f);
            float rad = dpF(ctx, 5.5f);
            rf.set(cx - half, cy - half, cx + half, cy + half);
            if (checked) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(CouiThemeBridge.getControlAccentColor(ctx, isDark));
                canvas.drawRoundRect(rf, rad, rad, p);
                p.setColor(0xFFFFFFFF);
                FluentIcons.drawCentered(canvas, FluentIcons.CHECKMARK, cx, cy, dpF(ctx, 14f), p);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dpF(ctx, 1.6f));
                p.setColor(isDark ? 0xFF48484A : 0xFFC4C7CC);
                rf.inset(dpF(ctx, 0.8f), dpF(ctx, 0.8f));
                canvas.drawRoundRect(rf, rad, rad, p);
            }
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Round 18 smali hook (com.google.android.material.slider.Slider.onDraw(Canvas)):
     * Renders authentic ColorOS 17 thick 18dp capsule sliders (matching scroll-design-coloros.jpg 1:1):
     * - Full 18dp-tall semicircular-cap inactive track (#E5E6EA Light / #2C2C2E Dark).
     * - Continuous active fill (#007AFF Light / #1A8CFF Dark) from left cap enclosing the circular thumb
     *   with zero gap (forms an 18dp blue halo ring wrapping the thumb even at 0%).
     * - Crisp 13.6dp #FFFFFF circular thumb centered pixel-exact on Slider.a0 + frac * Slider.S0 with
     *   subtle soft drop shadow and ROM haptic 308 (COUI_HAPTIC_SLIDER) on step changes while dragging.
     */
    public static boolean drawCouiMaterialSlider(View sliderView, Canvas canvas) {
        if (sliderView == null || canvas == null) return false;
        int w = sliderView.getWidth();
        int h = sliderView.getHeight();
        if (w <= 0 || h <= 0) return false;
        try {
            if (!sSliderReflectInit) {
                sSliderReflectInit = true;
                Class<?> cls = sliderView.getClass();
                sSliderValueFromField = findFieldUp(cls, "H0");
                sSliderValueToField = findFieldUp(cls, "I0");
                sSliderValuesField = findFieldUp(cls, "J0");
                sSliderTrackWidthField = findFieldUp(cls, "S0");
                sSliderSidePaddingField = findFieldUp(cls, "a0");
                try {
                    Method m = cls.getDeclaredMethod("e");
                    m.setAccessible(true);
                    sSliderCenterYMethod = m;
                } catch (Throwable ignored) {}
            }
            if (sSliderValueFromField == null || sSliderValueToField == null || sSliderValuesField == null) {
                return false;
            }
            float valFrom = sSliderValueFromField.getFloat(sliderView);
            float valTo = sSliderValueToField.getFloat(sliderView);
            Object valsObj = sSliderValuesField.get(sliderView);
            if (!(valsObj instanceof List<?>) || ((List<?>) valsObj).isEmpty()) return false;
            Object first = ((List<?>) valsObj).get(0);
            if (!(first instanceof Float)) return false;
            float val = (Float) first;

            Float prevVal = sLastSliderValues.put(sliderView, val);
            if (prevVal != null && Math.abs(prevVal - val) > 0.0001f && sliderView.isPressed()) {
                performCouiHapticCode(sliderView, COUI_HAPTIC_SLIDER);
            }

            float range = valTo - valFrom;
            float frac = (range > 0f) ? Math.max(0f, Math.min(1f, (val - valFrom) / range)) : 0f;

            Context ctx = sliderView.getContext();
            boolean dark = isDarkMode(ctx);
            boolean enabled = sliderView.isEnabled();
            float r = dpF(ctx, 9f); // 18dp capsule track height

            float cy = h * 0.5f;
            if (sSliderCenterYMethod != null) {
                try {
                    int calcCy = (Integer) sSliderCenterYMethod.invoke(sliderView);
                    if (calcCy > 0 && calcCy < h) {
                        cy = calcCy;
                    }
                } catch (Throwable ignored) {}
            }

            int trackW = (sSliderTrackWidthField != null) ? sSliderTrackWidthField.getInt(sliderView) : 0;
            int sidePad = (sSliderSidePaddingField != null) ? sSliderSidePaddingField.getInt(sliderView) : 0;
            float startCx;
            float span;
            if (trackW > 0) {
                startCx = sidePad;
                span = trackW;
            } else {
                startCx = sliderView.getPaddingLeft() + r;
                span = Math.max(1f, w - sliderView.getPaddingLeft() - sliderView.getPaddingRight() - 2f * r);
            }
            float trackL = Math.max(dpF(ctx, 1f), startCx - r);
            float trackR = Math.min(w - dpF(ctx, 1f), startCx + span + r);
            if (trackR <= trackL + 2f * r) {
                trackL = dpF(ctx, 2f);
                trackR = Math.max(trackL + 2f * r, w - dpF(ctx, 2f));
            }
            float thumbCx = startCx + frac * span;
            thumbCx = Math.max(trackL + r, Math.min(trackR - r, thumbCx));

            // 1. Inactive capsule background (#E5E6EA Light / #2C2C2E Dark)
            SLIDER_TRACK_PAINT.setColor(dark ? 0xFF2C2C2E : 0xFFE5E6EA);
            SLIDER_RECT.set(trackL, cy - r, trackR, cy + r);
            canvas.drawRoundRect(SLIDER_RECT, r, r, SLIDER_TRACK_PAINT);

            // 2. Active continuous bridged ColorOS accent capsule enclosing thumb
            int accent = CouiThemeBridge.getControlAccentColor(ctx, dark);
            if (!enabled) {
                accent = (accent & 0x00FFFFFF) | 0x66000000;
            }
            SLIDER_ACTIVE_PAINT.setColor(accent);
            float activeR = Math.min(trackR, thumbCx + r);
            SLIDER_RECT.set(trackL, cy - r, Math.max(trackL + 2f * r, activeR), cy + r);
            canvas.drawRoundRect(SLIDER_RECT, r, r, SLIDER_ACTIVE_PAINT);

            // 3. Soft circular thumb ambient shadow + crisp #FFFFFF circular thumb (~13.6dp)
            float thumbR = r - dpF(ctx, 2.2f);
            SLIDER_SHADOW_PAINT.setColor(dark ? 0x38000000 : 0x26000000);
            canvas.drawCircle(thumbCx, cy + dpF(ctx, 0.7f), thumbR + dpF(ctx, 0.35f), SLIDER_SHADOW_PAINT);

            SLIDER_THUMB_PAINT.setColor(enabled ? 0xFFFFFFFF : 0xCCFFFFFF);
            canvas.drawCircle(thumbCx, cy, thumbR, SLIDER_THUMB_PAINT);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void styleCouiSeekBar(final SeekBar sb, boolean dark) {
        if (sb == null) return;
        String tag = "coui_sb_r18_" + (dark ? "d" : "l");
        if (tag.equals(sb.getTag())) return;
        sb.setTag(tag);
        Context ctx = sb.getContext();
        sb.setSplitTrack(false);
        sb.setProgressTintList(null);
        sb.setProgressBackgroundTintList(null);
        sb.setThumbTintList(null);
        sb.setThumb(new ColorDrawable(Color.TRANSPARENT));
        sb.setThumbOffset(0);
        sb.setProgressDrawable(new CouiCapsuleSeekBarDrawable(ctx, sb, dark));
        int minH = dp(ctx, 32);
        if (sb.getMinimumHeight() < minH) {
            sb.setMinimumHeight(minH);
        }
    }

    /** 1:1 ColorOS 17 18dp capsule SeekBar drawable for legacy SeekBar widgets. */
    private static final class CouiCapsuleSeekBarDrawable extends Drawable {
        private final Context ctx;
        private final SeekBar sb;
        private final boolean isDark;
        private final Paint trackP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint activeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private int lastProg = -1;

        CouiCapsuleSeekBarDrawable(Context ctx, SeekBar sb, boolean isDark) {
            this.ctx = ctx;
            this.sb = sb;
            this.isDark = isDark;
            this.lastProg = sb.getProgress();
        }

        @Override
        protected boolean onLevelChange(int level) {
            int p = sb.getProgress();
            if (p != lastProg) {
                lastProg = p;
                if (sb.isPressed()) {
                    performCouiHapticCode(sb, COUI_HAPTIC_SLIDER);
                }
            }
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

            activeP.setColor(CouiThemeBridge.getControlAccentColor(ctx, isDark));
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

    private static void styleCouiButton(Button btn, boolean dark) {
        if (btn == null) return;
        String tag = "coui_btn_" + (dark ? "d" : "l");
        if (tag.equals(btn.getTag())) return;
        btn.setTag(tag);
        btn.setAllCaps(false);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        int accent = CouiThemeBridge.getControlAccentColor(btn.getContext(), dark);
        ColorStateList bgTint = btn.getBackgroundTintList();
        if (bgTint != null) {
            int defCol = bgTint.getDefaultColor();
            // Convert M3 slate-blue filled buttons to vibrant ColorOS 17 capsule pill buttons
            if (Color.alpha(defCol) > 120 && colorLuminance(defCol) < 0.72f) {
                btn.setBackgroundTintList(ColorStateList.valueOf(accent));
                btn.setTextColor(0xFFFFFFFF);
            }
        } else {
            int tc = btn.getCurrentTextColor();
            if (Color.blue(tc) > Color.red(tc) + 15) {
                btn.setTextColor(accent);
            }
        }
    }

    /**
     * Round 12: Styles Settings sub-screens backed by ListView (notably SearchEngineSettings):
     * - Applies exact top clearance below AppBarLayout (+8dp) with clipToPadding=false so item 0
     *   ("Google") is 100% visible below "<- Search engine" and never clipped behind the header.
     * - Styles RadioButtons to authentic ColorOS 17 #0080FF/#1A8CFF circles + ROM haptic 302.
     * - Styles names/URLs to COUI 16sp Medium / 13sp muted typography, draws 16dp-inset 1dp
     *   card dividers between fused items, and draws a native COUI '>' chevron on action rows
     *   ("Manage search engines and site search").
     */
    private static void styleSettingsListView(Activity activity, ListView lv, boolean dark, int canvasColor) {
        Context ctx = lv.getContext();
        Activity act = (activity != null) ? activity : unwrapActivity(ctx);
        Drawable bg = lv.getBackground();
        if (!(bg instanceof ColorDrawable) || ((ColorDrawable) bg).getColor() != canvasColor) {
            lv.setBackgroundColor(canvasColor);
        }
        if (lv.getDivider() != null || lv.getDividerHeight() != 0) {
            lv.setDivider(null);
            lv.setDividerHeight(0);
        }
        lv.setSelector(new ColorDrawable(Color.TRANSPARENT));
        if (lv.getClipToPadding()) {
            lv.setClipToPadding(false);
        }
        attachCouiOverscroll(lv);

        normalizeSettingsHorizontalGutter(lv);
        int appBarBot = getSettingsAppBarBottomForView(lv, act);
        int topPad = appBarBot + dp(ctx, 12);
        int botPad = dp(ctx, 28);
        int oldTop = lv.getPaddingTop();
        if (lv.getPaddingLeft() != 0 || lv.getPaddingRight() != 0
                || Math.abs(oldTop - topPad) > dp(ctx, 2)
                || lv.getPaddingBottom() < botPad) {
            lv.setPadding(0, topPad, 0, botPad);
            if (oldTop < dp(ctx, 40) && topPad > oldTop) {
                try {
                    lv.setSelectionFromTop(0, 0);
                } catch (Throwable ignored) {}
            }
        }

        // Round 18: Static fixed 16dp horizontal card margins (Lhki.f WideDisplayPadding is neutralized
        // in smali and wrapper gutters are 0px; NEVER call getLocationInWindow() during page slides!).
        int wantMargin = dp(ctx, 16);
        int headerPadL = dp(ctx, 32);
        int childCount = lv.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View row = lv.getChildAt(i);
            if (row == null || row.getVisibility() != View.VISIBLE) continue;

            View cardTarget = row.findViewById(ID_SE_CARD_CONTAINER);
            if (cardTarget == null) cardTarget = row;
            if (row != cardTarget) {
                if (row.getPaddingLeft() != 0 || row.getPaddingRight() != 0) {
                    row.setPadding(0, row.getPaddingTop(), 0, row.getPaddingBottom());
                }
                ViewGroup.LayoutParams clp = cardTarget.getLayoutParams();
                if (clp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams cmlp = (ViewGroup.MarginLayoutParams) clp;
                    if (cmlp.leftMargin != wantMargin || cmlp.rightMargin != wantMargin
                            || cmlp.getMarginStart() != wantMargin || cmlp.getMarginEnd() != wantMargin
                            || cmlp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                        cmlp.leftMargin = wantMargin;
                        cmlp.rightMargin = wantMargin;
                        cmlp.setMarginStart(wantMargin);
                        cmlp.setMarginEnd(wantMargin);
                        cmlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                        cardTarget.setLayoutParams(cmlp);
                    }
                }
            } else if (row instanceof TextView && !row.isClickable()) {
                // Section header row inside SearchEngineSettings ("Recently visited", etc.): static 32dp left inset
                TextView htv = (TextView) row;
                htv.setTextColor(dark ? 0x8AFFFFFF : 0xFF7F7F7F);
                htv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                htv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                if (htv.getPaddingLeft() != headerPadL || htv.getPaddingRight() != wantMargin) {
                    htv.setPadding(headerPadL, dp(ctx, 14), wantMargin, dp(ctx, 8));
                }
            }

            RadioButton rb = row.findViewById(ID_SE_RADIO_BUTTON);
            TextView nameTv = row.findViewById(ID_SE_NAME);
            TextView urlTv = row.findViewById(ID_SE_URL);

            if (rb != null) {
                styleCouiRadioButton(rb, dark);
            }
            if (nameTv != null) {
                nameTv.setTextColor(dark ? 0xE6FFFFFF : 0xFF191919);
                nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
                nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            }
            if (urlTv != null) {
                urlTv.setTextColor(dark ? 0x73FFFFFF : 0xFF8C8C8C);
                urlTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                urlTv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            }

            // Style action rows without RadioButton (e.g., "Manage search engines and site search"):
            // hide Chromium's stock Material ImageView chevron so only our single crisp COUI '>' renders!
            boolean isActionRow = (rb == null && row.isClickable());
            if (isActionRow) {
                styleActionRowTextRecursive(row, dark);
            }

            // Draw 16dp-inset 1dp COUI divider between ANY two adjacent fused rows inside the same card
            boolean hasDividerBelow = false;
            if (i + 1 < childCount) {
                View next = lv.getChildAt(i + 1);
                if (next != null && next.getVisibility() == View.VISIBLE) {
                    int gap = next.getTop() - row.getBottom();
                    if (gap <= dp(ctx, 3)) {
                        hasDividerBelow = true;
                    }
                }
            }

            Drawable curFg = cardTarget.getForeground();
            if (curFg instanceof CouiListRowOverlayDrawable) {
                ((CouiListRowOverlayDrawable) curFg).update(dark, hasDividerBelow, isActionRow);
            } else {
                cardTarget.setForeground(new CouiListRowOverlayDrawable(ctx, dark, hasDividerBelow, isActionRow));
            }
        }
    }

    private static void styleActionRowTextRecursive(View v, boolean dark) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            tv.setTextColor(dark ? 0xE6FFFFFF : 0xFF191919);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        } else if (v instanceof ImageView) {
            // Hide Chromium's built-in chevron arrow to eliminate double '>>' chevron
            if (v.getVisibility() != View.INVISIBLE) {
                v.setVisibility(View.INVISIBLE);
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                styleActionRowTextRecursive(vg.getChildAt(i), dark);
            }
        }
    }

    private static void styleCouiRadioButton(final RadioButton rb, boolean dark) {
        if (rb == null) return;
        String wantTag = RADIO_TAG + "_" + (dark ? "d" : "l");
        if (wantTag.equals(rb.getTag())) return;
        rb.setTag(wantTag);
        rb.setButtonTintList(null);
        rb.setButtonDrawable(new CouiRadioDrawable(rb.getContext(), dark));
    }

    /** Crisp 1:1 ColorOS 17 Radio Button drawable (#0080FF/#1A8CFF checked + white center dot). */
    private static final class CouiRadioDrawable extends Drawable {
        private final Context ctx;
        private final boolean isDark;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int sizePx;
        private boolean checked = false;

        CouiRadioDrawable(Context ctx, boolean isDark) {
            this.ctx = ctx;
            this.isDark = isDark;
            this.sizePx = dp(ctx, 22);
        }

        @Override public int getIntrinsicWidth() { return sizePx; }
        @Override public int getIntrinsicHeight() { return sizePx; }
        @Override public boolean isStateful() { return true; }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean nowChecked = false;
            if (state != null) {
                for (int s : state) {
                    if (s == android.R.attr.state_checked) {
                        nowChecked = true;
                        break;
                    }
                }
            }
            if (nowChecked != checked) {
                checked = nowChecked;
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float r = dpF(ctx, 9.5f);
            if (checked) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(CouiThemeBridge.getControlAccentColor(ctx, isDark));
                canvas.drawCircle(cx, cy, r, p);
                p.setColor(0xFFFFFFFF);
                canvas.drawCircle(cx, cy, dpF(ctx, 3.8f), p);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dpF(ctx, 1.6f));
                p.setColor(isDark ? 0xFF48484A : 0xFFC4C7CC);
                canvas.drawCircle(cx, cy, r - dpF(ctx, 0.8f), p);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Draws 16dp-inset 1dp COUI card divider and/or right '>' chevron as a lightweight row foreground. */
    private static final class CouiListRowOverlayDrawable extends Drawable {
        private final Context ctx;
        private boolean isDark;
        private boolean drawDivider;
        private boolean drawChevron;
        private final Paint divPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint chevPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path chevPath = new Path();

        CouiListRowOverlayDrawable(Context ctx, boolean isDark, boolean drawDivider, boolean drawChevron) {
            this.ctx = ctx;
            this.isDark = isDark;
            this.drawDivider = drawDivider;
            this.drawChevron = drawChevron;
            divPaint.setStyle(Paint.Style.FILL);
            chevPaint.setStyle(Paint.Style.STROKE);
            chevPaint.setStrokeCap(Paint.Cap.ROUND);
            chevPaint.setStrokeJoin(Paint.Join.ROUND);
            chevPaint.setStrokeWidth(dpF(ctx, 1.85f));
        }

        void update(boolean dark, boolean divider, boolean chevron) {
            if (this.isDark != dark || this.drawDivider != divider || this.drawChevron != chevron) {
                this.isDark = dark;
                this.drawDivider = divider;
                this.drawChevron = chevron;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            if (drawDivider) {
                float inset = dpF(ctx, 16f);
                float h = Math.max(1f, dpF(ctx, 0.75f));
                divPaint.setColor(isDark ? 0x24FFFFFF : 0x14000000);
                if (b.right - inset > b.left + inset) {
                    canvas.drawRect(b.left + inset, b.bottom - h, b.right - inset, b.bottom, divPaint);
                }
            }
            if (drawChevron) {
                chevPaint.setStyle(Paint.Style.FILL);
                chevPaint.setColor(isDark ? 0x66FFFFFF : 0xFFB2B2B2);
                float cy = b.exactCenterY();
                float cx = b.right - dpF(ctx, 20f);
                FluentIcons.drawCentered(canvas, FluentIcons.CHEVRON_RIGHT, cx, cy, dpF(ctx, 16f), chevPaint);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Hooked into Lec3.i(Canvas, RecyclerView) (ItemDecoration.onDrawOver).
     * Styles visible preference rows and draws 16dp-inset 1dp ColorOS 17 horizontal dividers
     * plus crisp ColorOS 17 right chevrons '>' on clickable non-switch rows.
     */
    public static void onSettingsDrawOver(Object ec3, Canvas canvas, ViewGroup recyclerView) {
        if (ec3 == null || canvas == null || recyclerView == null) return;
        try {
            Context ctx = recyclerView.getContext();
            boolean dark = isDarkMode(ctx);
            int canvasColor = dark ? 0xFF000000 : 0xFFF0F1F3;
            recyclerView.setBackgroundColor(canvasColor);
            Activity act = unwrapActivity(ctx);
            if (!sSettingsSlideAnimating) {
                applySettingsRecyclerPadding(recyclerView, act);
                attachCouiOverscroll(recyclerView);

                // Re-keep top bar chrome (status bar, root large title vs inline title, persistent search pill & blur) synced
                if (act != null) {
                    styleEdgeToEdgeBaseLayout(act, canvasColor);
                    syncSettingsHeaderAndSearch(act, dark);
                    View root = act.findViewById(ID_SETTINGS_ACTIVITY);
                    if (root != null) {
                        View blur = root.findViewWithTag(SETTINGS_TOP_BLUR_TAG);
                        if (blur instanceof CouiTopProgressiveBlurView) {
                            ((CouiTopProgressiveBlurView) blur).syncHeight();
                            blur.invalidate();
                        }
                    }
                }
            }
            // Keep any newly attached/recycled children synced with active ColorOS 17 overscroll offset
            CouiOverscrollController osCtrl = sOverscrollControllers.get(recyclerView);
            if (osCtrl != null && Math.abs(osCtrl.overscrollY) > 0.1f) {
                osCtrl.syncChildrenTranslation();
            }

            Field fList = ec3.getClass().getDeclaredField("b");
            fList.setAccessible(true);
            ArrayList<?> styleList = (ArrayList<?>) fList.get(ec3);

            Method getAdapterPos = recyclerView.getClass().getMethod("P", View.class);

            float dividerInset = dpF(ctx, 16f);
            float dividerHeight = Math.max(1f, dpF(ctx, 0.75f));
            DIVIDER_PAINT.setColor(dark ? 0x24FFFFFF : 0x14000000);

            CHEVRON_PAINT.setStyle(Paint.Style.FILL);
            CHEVRON_PAINT.setColor(dark ? 0x66FFFFFF : 0xFFB2B2B2);
            float chevSize = dpF(ctx, 16f);
            float chevRightMargin = dpF(ctx, 20f);

            int childCount = recyclerView.getChildCount();
            for (int i = 0; i < childCount; i++) {
                View child = recyclerView.getChildAt(i);
                if (child == null || child.getVisibility() != View.VISIBLE) continue;

                Object bc3 = null;
                int pos = (Integer) getAdapterPos.invoke(null, child);
                if (styleList != null && pos >= 0 && pos < styleList.size()) {
                    bc3 = styleList.get(pos);
                }

                RowKind kind = stylePreferenceItemView(child, dark, bc3);

                if (kind == RowKind.CARD_ROW || kind == RowKind.CARD_ROW_WITH_SWITCH) {
                    // Check if this card row is followed by another row inside the same card (bottomRadius == 0f)
                    boolean hasBottomDivider = false;
                    if (bc3 != null) {
                        Field fBotR = bc3.getClass().getDeclaredField("b");
                        fBotR.setAccessible(true);
                        float botR = fBotR.getFloat(bc3);
                        hasBottomDivider = (botR == 0f);
                    }
                    if (hasBottomDivider) {
                        float left = child.getLeft() + dividerInset;
                        float right = child.getRight() - dividerInset;
                        float bottom = child.getBottom() + child.getTranslationY();
                        if (right > left) {
                            canvas.drawRect(left, bottom - dividerHeight, right, bottom, DIVIDER_PAINT);
                        }
                    }

                    // Draw official Microsoft Fluent UI '>' right chevron on clickable non-switch preference rows
                    if (kind == RowKind.CARD_ROW && child.isClickable()) {
                        float cy = (child.getTop() + child.getBottom()) * 0.5f + child.getTranslationY();
                        float cx = child.getRight() - chevRightMargin;
                        FluentIcons.drawCentered(canvas, FluentIcons.CHEVRON_RIGHT, cx, cy, chevSize, CHEVRON_PAINT);
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "onSettingsDrawOver failed", t);
        }
    }

    private enum RowKind {
        CATEGORY_HEADER,
        CARD_ROW,
        CARD_ROW_WITH_SWITCH,
        OTHER
    }

    private static RowKind stylePreferenceItemView(View itemView, boolean dark, Object bc3) {
        if (itemView == null) return RowKind.OTHER;
        Context ctx = itemView.getContext();

        // Round 18: Accessibility PageZoomPreference ("Default zoom", "Text size contrast", "Preview")
        // wraps inner ContainedLinearLayout cards inside a full-width LinearLayout (res/6_.xml).
        if (itemView instanceof ViewGroup
                && (itemView.findViewById(ID_PAGE_ZOOM_SECTION) != null
                    || itemView.findViewById(ID_PAGE_ZOOM_PREVIEW_CARD) != null)) {
            styleAccessibilityZoomCards((ViewGroup) itemView, dark);
            return RowKind.OTHER;
        }

        int bgCol = -1;
        if (bc3 != null) {
            try {
                Field fBg = bc3.getClass().getDeclaredField("h");
                fBg.setAccessible(true);
                bgCol = fBg.getInt(bc3);
            } catch (Throwable ignored) {}
        }

        // Round 18: Static fixed 16dp horizontal margins across ALL Settings cards
        // (ZERO getLocationInWindow() math — cards start & stay at exact 16dp from frame 1 of slide-in!).
        if (bgCol != 0) {
            int wantMargin = dp(ctx, 16);
            ViewGroup.LayoutParams ilp = itemView.getLayoutParams();
            if (ilp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams imlp = (ViewGroup.MarginLayoutParams) ilp;
                if (imlp.leftMargin != wantMargin || imlp.rightMargin != wantMargin
                        || imlp.getMarginStart() != wantMargin || imlp.getMarginEnd() != wantMargin) {
                    imlp.leftMargin = wantMargin;
                    imlp.rightMargin = wantMargin;
                    imlp.setMarginStart(wantMargin);
                    imlp.setMarginEnd(wantMargin);
                    itemView.setLayoutParams(imlp);
                }
            }
        }

        // Handle RadioButtonWithDescriptionLayout preference cards (Address bar, Theme, Homepage, Cookies, WebRTC, etc.)
        if (itemView instanceof ViewGroup) {
            View radioGroup = itemView.findViewById(ID_ADDRESS_BAR_RADIO_GROUP);
            if (radioGroup == null) {
                radioGroup = findViewByClassNameContains((ViewGroup) itemView, "RadioButtonWithDescriptionLayout");
            }
            if (radioGroup instanceof ViewGroup) {
                styleCouiRadioGroupCard((ViewGroup) radioGroup, dark);
                return RowKind.OTHER;
            }
        }

        // Strip left icon views (android.R.id.icon & icon_frame) for 1:1 text-only ColorOS 17 rows
        View iconView = itemView.findViewById(android.R.id.icon);
        if (iconView != null && iconView.getVisibility() != View.GONE) {
            iconView.setVisibility(View.GONE);
            ViewParent parent = iconView.getParent();
            if (parent instanceof View && ((View) parent).getId() != itemView.getId() && !(parent instanceof RelativeLayout)) {
                View pv = (View) parent;
                if (pv.getWidth() < dp(ctx, 72)) {
                    pv.setVisibility(View.GONE);
                }
            }
        }
        hideIconFramesRecursive(itemView);
        styleCouiControlsRecursive(itemView, dark);

        TextView titleTv = itemView.findViewById(android.R.id.title);
        TextView summaryTv = itemView.findViewById(android.R.id.summary);
        CompoundButton toggle = findCompoundButton(itemView);

        // Category header row (PreferenceCategory has bgCol == 0 and no toggle)
        if ((bgCol == 0 && toggle == null)
                || (titleTv != null && !itemView.isClickable() && toggle == null && summaryTv == null)) {
            if (titleTv != null) {
                titleTv.setTextColor(dark ? 0x8AFFFFFF : 0xFF7F7F7F);
                titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                titleTv.setAllCaps(false);
            }
            int padH = dp(ctx, 16);
            if (itemView.getPaddingLeft() != padH || itemView.getPaddingRight() != padH) {
                itemView.setPadding(padH, dp(ctx, 10), padH, dp(ctx, 6));
            }
            return RowKind.CATEGORY_HEADER;
        }

        // Standard preference row inside a 20dp squircle card
        if (titleTv != null) {
            titleTv.setTextColor(dark ? 0xE6FFFFFF : 0xFF191919);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            titleTv.setAllCaps(false);
        }
        if (summaryTv != null) {
            summaryTv.setTextColor(dark ? 0x73FFFFFF : 0xFF8C8C8C);
            summaryTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            summaryTv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }

        if (toggle != null && toggle.getVisibility() == View.VISIBLE) {
            // Ensure standalone toggle preferences (e.g. Homepage "On" ChromeSwitchPreference) ALWAYS have
            // static 16dp horizontal margins and a 20dp squircle card background even if bc3 had bgCol == 0!
            int wantMargin = dp(ctx, 16);
            ViewGroup.LayoutParams ilp = itemView.getLayoutParams();
            if (ilp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams imlp = (ViewGroup.MarginLayoutParams) ilp;
                if (imlp.leftMargin != wantMargin || imlp.rightMargin != wantMargin
                        || imlp.getMarginStart() != wantMargin || imlp.getMarginEnd() != wantMargin) {
                    imlp.leftMargin = wantMargin;
                    imlp.rightMargin = wantMargin;
                    imlp.setMarginStart(wantMargin);
                    imlp.setMarginEnd(wantMargin);
                    itemView.setLayoutParams(imlp);
                }
            }
            if (bgCol == 0 && itemView.getBackground() == null) {
                GradientDrawable cardBg = new GradientDrawable();
                cardBg.setShape(GradientDrawable.RECTANGLE);
                cardBg.setCornerRadius(dpF(ctx, 20f));
                cardBg.setColor(dark ? 0xFF1C1C1E : 0xFFFFFFFF);
                itemView.setBackground(cardBg);
            }
            if (toggle instanceof RadioButton) {
                styleCouiRadioButton((RadioButton) toggle, dark);
            } else if (toggle instanceof CheckBox) {
                styleCouiCheckBox((CheckBox) toggle, dark);
            } else {
                styleCouiSwitch(toggle, dark);
            }
            int padL = dp(ctx, 16);
            int padR = dp(ctx, 16);
            if (itemView.getPaddingLeft() != padL || itemView.getPaddingRight() != padR) {
                itemView.setPadding(padL, itemView.getPaddingTop(), padR, itemView.getPaddingBottom());
            }
            return RowKind.CARD_ROW_WITH_SWITCH;
        }

        if (titleTv != null) {
            int padL = dp(ctx, 16);
            int padR = dp(ctx, 36); // Reserve right space for the Fluent '>' chevron
            if (itemView.getPaddingLeft() != padL || itemView.getPaddingRight() != padR) {
                itemView.setPadding(padL, itemView.getPaddingTop(), padR, itemView.getPaddingBottom());
            }
            return RowKind.CARD_ROW;
        }

        return RowKind.OTHER;
    }

    /**
     * Round 18: Aligns Accessibility PageZoomPreference ("Default zoom", "Text size contrast", and "Preview"
     * ContainedLinearLayout cards in res/6_.xml) to exact static 16dp horizontal gutters matching
     * "Saved zoom for sites" below, with 20dp squircle #FFFFFF/#1C1C1E cards and clean COUI typography.
     */
    private static void styleAccessibilityZoomCards(ViewGroup rootItem, boolean dark) {
        Context ctx = rootItem.getContext();
        // Zero outer wrapper margins/padding so inner cards land at exact 16dp from screen edges
        if (rootItem.getPaddingLeft() != 0 || rootItem.getPaddingRight() != 0) {
            rootItem.setPadding(0, rootItem.getPaddingTop(), 0, rootItem.getPaddingBottom());
        }
        ViewGroup.LayoutParams rlp = rootItem.getLayoutParams();
        if (rlp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams rmlp = (ViewGroup.MarginLayoutParams) rlp;
            if (rmlp.leftMargin != 0 || rmlp.rightMargin != 0
                    || rmlp.getMarginStart() != 0 || rmlp.getMarginEnd() != 0
                    || rmlp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                rmlp.leftMargin = 0;
                rmlp.rightMargin = 0;
                rmlp.setMarginStart(0);
                rmlp.setMarginEnd(0);
                rmlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                rootItem.setLayoutParams(rmlp);
            }
        }

        int marginH = dp(ctx, 16);
        int gapBot = dp(ctx, 12);
        int pad = dp(ctx, 16);
        int titleCol = dark ? 0xE6FFFFFF : 0xFF191919;
        int summaryCol = dark ? 0x73FFFFFF : 0xFF8C8C8C;
        int accentCol = CouiThemeBridge.getControlAccentColor(ctx, dark);
        int cardCol = dark ? 0xFF1C1C1E : 0xFFFFFFFF;

        int[] cardIds = {ID_PAGE_ZOOM_SECTION, ID_TEXT_CONTRAST_SECTION, ID_PAGE_ZOOM_PREVIEW_CARD};
        for (int cid : cardIds) {
            View card = rootItem.findViewById(cid);
            if (!(card instanceof ViewGroup) || card.getVisibility() != View.VISIBLE) continue;

            ViewGroup.LayoutParams clp = card.getLayoutParams();
            if (clp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams cmlp = (ViewGroup.MarginLayoutParams) clp;
                if (cmlp.leftMargin != marginH || cmlp.rightMargin != marginH
                        || cmlp.getMarginStart() != marginH || cmlp.getMarginEnd() != marginH
                        || cmlp.bottomMargin != gapBot
                        || cmlp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                    cmlp.leftMargin = marginH;
                    cmlp.rightMargin = marginH;
                    cmlp.setMarginStart(marginH);
                    cmlp.setMarginEnd(marginH);
                    cmlp.bottomMargin = gapBot;
                    cmlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    card.setLayoutParams(cmlp);
                }
            }
            if (card.getPaddingLeft() != pad || card.getPaddingRight() != pad
                    || card.getPaddingTop() != pad || card.getPaddingBottom() != pad) {
                card.setPadding(pad, pad, pad, pad);
            }

            String bgTag = "coui_zoom_card_" + (dark ? "d" : "l");
            if (!bgTag.equals(card.getTag())) {
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(dpF(ctx, 20f));
                bg.setColor(cardCol);
                card.setBackground(bg);
                card.setTag(bgTag);
            }

            ViewGroup cg = (ViewGroup) card;
            int tvIdx = 0;
            for (int i = 0; i < cg.getChildCount(); i++) {
                View ch = cg.getChildAt(i);
                if (ch instanceof TextView) {
                    TextView tv = (TextView) ch;
                    int tid = tv.getId();
                    if (tid == ID_PAGE_ZOOM_VALUE_TEXT || tid == ID_TEXT_CONTRAST_VALUE_TEXT) {
                        tv.setTextColor(accentCol);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    } else if (tvIdx == 0) {
                        tv.setTextColor(titleCol);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
                        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    } else {
                        tv.setTextColor(summaryCol);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                        tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                    }
                    tvIdx++;
                }
            }
        }

        // Clean COUI styling for - / + buttons and preview content
        int[] btnIds = {ID_PAGE_ZOOM_DEC, ID_PAGE_ZOOM_INC, ID_TEXT_CONTRAST_DEC, ID_TEXT_CONTRAST_INC};
        for (int bid : btnIds) {
            View b = rootItem.findViewById(bid);
            if (b instanceof ImageView) {
                ImageView iv = (ImageView) b;
                iv.setImageTintList(ColorStateList.valueOf(iv.isEnabled() ? titleCol : summaryCol));
            }
        }
        View previewImg = rootItem.findViewById(ID_PAGE_ZOOM_PREVIEW_IMG);
        if (previewImg instanceof ImageView) {
            ColorStateList iconTint = ColorStateList.valueOf(dark ? 0xCCFFFFFF : 0xFF3C4043);
            ((ImageView) previewImg).setImageTintList(iconTint);
            previewImg.setBackgroundTintList(iconTint);
        }
        int[] prevTextIds = {ID_PAGE_ZOOM_PREVIEW_LARGE, ID_PAGE_ZOOM_PREVIEW_MED, ID_PAGE_ZOOM_PREVIEW_SMALL};
        for (int ptid : prevTextIds) {
            View pt = rootItem.findViewById(ptid);
            if (pt instanceof TextView) {
                ((TextView) pt).setTextColor(ptid == ID_PAGE_ZOOM_PREVIEW_SMALL ? summaryCol : titleCol);
            }
        }
        // Trigger invalidate on sliders so they redraw cleanly in Light/Dark mode
        View s1 = rootItem.findViewById(ID_PAGE_ZOOM_SLIDER);
        if (s1 != null) s1.invalidate();
        View s2 = rootItem.findViewById(ID_TEXT_CONTRAST_SLIDER);
        if (s2 != null) s2.invalidate();
    }

    private static View findViewByClassNameContains(ViewGroup vg, String token) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c.getClass().getName().contains(token)) return c;
            if (c instanceof ViewGroup) {
                View f = findViewByClassNameContains((ViewGroup) c, token);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static void hideIconFramesRecursive(View v) {
        if (!(v instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) v;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            String clsName = c.getClass().getName();
            if (clsName.contains("PreferenceImageView")) {
                c.setVisibility(View.GONE);
                ViewParent p = c.getParent();
                if (p instanceof LinearLayout && ((ViewGroup) p).getChildCount() == 1) {
                    ((View) p).setVisibility(View.GONE);
                }
            } else if (c instanceof ViewGroup) {
                hideIconFramesRecursive(c);
            }
        }
    }

    private static CompoundButton findCompoundButton(View v) {
        if (v instanceof CompoundButton) return (CompoundButton) v;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                CompoundButton found = findCompoundButton(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * Styles any SwitchCompat / MaterialSwitch into a 1:1 ColorOS 17 44x24dp pill switch
     * (#0080FF checked / #D8DADC light or #38383A dark unchecked track, 18dp white circular thumb with 3dp inset)
     * and attaches ROM haptic 302 on toggle.
     */
    private static void styleCouiSwitch(final CompoundButton sw, boolean dark) {
        if (sw == null) return;
        Object tag = sw.getTag();
        String expectedTag = SWITCH_TAG + "_" + (dark ? "d" : "l");
        if (expectedTag.equals(tag)) return;
        sw.setTag(expectedTag);

        Context ctx = sw.getContext();
        int trackW = dp(ctx, 44);
        int trackH = dp(ctx, 24);
        int inset = dp(ctx, 3);
        int thumbD = dp(ctx, 18);

        GradientDrawable trackOn = new GradientDrawable();
        trackOn.setShape(GradientDrawable.RECTANGLE);
        trackOn.setCornerRadius(trackH * 0.5f);
        trackOn.setSize(trackW, trackH);
        trackOn.setColor(CouiThemeBridge.getControlAccentColor(ctx, dark));

        GradientDrawable trackOff = new GradientDrawable();
        trackOff.setShape(GradientDrawable.RECTANGLE);
        trackOff.setCornerRadius(trackH * 0.5f);
        trackOff.setSize(trackW, trackH);
        trackOff.setColor(dark ? 0xFF38383A : 0xFFD8DADC);

        StateListDrawable trackStates = new StateListDrawable();
        trackStates.addState(new int[]{android.R.attr.state_checked}, trackOn);
        trackStates.addState(new int[]{}, trackOff);

        GradientDrawable thumbCircle = new GradientDrawable();
        thumbCircle.setShape(GradientDrawable.OVAL);
        thumbCircle.setSize(thumbD, thumbD);
        thumbCircle.setColor(0xFFFFFFFF);
        LayerDrawable thumbLayered = new LayerDrawable(new Drawable[]{thumbCircle});
        thumbLayered.setLayerInset(0, inset, inset, inset, inset);

        try {
            Method setTrack = sw.getClass().getMethod("setTrackDrawable", Drawable.class);
            Method setThumb = sw.getClass().getMethod("setThumbDrawable", Drawable.class);
            setTrack.invoke(sw, trackStates);
            setThumb.invoke(sw, thumbLayered);
            try {
                Method setTrackTint = sw.getClass().getMethod("setTrackTintList", ColorStateList.class);
                Method setThumbTint = sw.getClass().getMethod("setThumbTintList", ColorStateList.class);
                setTrackTint.invoke(sw, (ColorStateList) null);
                setThumbTint.invoke(sw, (ColorStateList) null);
            } catch (Throwable ignored) {}
            try {
                Method setSwitchMinW = sw.getClass().getMethod("setSwitchMinWidth", int.class);
                setSwitchMinW.invoke(sw, trackW);
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}

        sw.setMinWidth(trackW);
        sw.setMinimumWidth(trackW);
        sw.setMinHeight(trackH);
        sw.setMinimumHeight(trackH);
    }

    /**
     * Round 18: Expressive ColorOS 17 SpringOverScroller RK4 vertical overscroll (coloros-expressive-scroll.mp4 1:1).
     * - Enables View.OVER_SCROLL_ALWAYS and injects custom CouiOverscrollEdgeEffect directly into
     *   RecyclerView.k0 (top) & m0 (bottom), plus ListView/ScrollView/NestedScrollView edge effects!
     * - Handles BOTH manual over-pull (onPullDistance + reversible getDistance) AND high-velocity fling
     *   impacts (onAbsorb -> 56..116dp RK4 cushioned bounce over ~500-580ms + ROM haptic 307).
     * - Translates child views cleanly (zero pointer-coordinate oscillation, zero stock stretch glow).
     * - Falls back to a VelocityTracker-powered touch/fling overscroll listener if framework reflection is blocked.
     */
    private static void attachCouiOverscroll(final ViewGroup rv) {
        if (rv == null) return;
        if (rv.getOverScrollMode() != View.OVER_SCROLL_ALWAYS) {
            rv.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        }
        CouiOverscrollController ctrl = sOverscrollControllers.get(rv);
        if (ctrl == null) {
            ctrl = new CouiOverscrollController(rv);
            sOverscrollControllers.put(rv, ctrl);
        }
        ctrl.ensureWired();
    }

    private static final class CouiOverscrollController {
        final ViewGroup rv;
        final CouiOverscrollEdgeEffect topEdge;
        final CouiOverscrollEdgeEffect bottomEdge;
        float overscrollY = 0f;
        boolean springRunning = false;
        boolean absorbRunning = false;
        boolean hapticFired = false;
        long lastFrameNanos = 0L;
        final float[] rk4State = new float[3]; // [pos, vel, tmpPos]
        boolean fallbackAttached = false;

        private final Choreographer.FrameCallback springCallback = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (!springRunning) return;
                if (!rv.isAttachedToWindow()) {
                    springRunning = false;
                    absorbRunning = false;
                    return;
                }
                float dt = (lastFrameNanos == 0L)
                        ? 0.008f
                        : Math.max(0.004f, Math.min(0.024f, (frameTimeNanos - lastFrameNanos) / 1_000_000_000f));
                lastFrameNanos = frameTimeNanos;
                boolean active = TitaniumRiveEngine.stepOverscrollRk4(rk4State, dt);
                overscrollY = rk4State[0];
                applyChildTranslationY(rv, overscrollY);
                if (active) {
                    Choreographer.getInstance().postFrameCallback(this);
                } else {
                    springRunning = false;
                    absorbRunning = false;
                    hapticFired = false;
                    overscrollY = 0f;
                    applyChildTranslationY(rv, 0f);
                }
            }
        };

        CouiOverscrollController(ViewGroup rv) {
            this.rv = rv;
            Context ctx = rv.getContext();
            this.topEdge = new CouiOverscrollEdgeEffect(ctx, this, true);
            this.bottomEdge = new CouiOverscrollEdgeEffect(ctx, this, false);
        }

        void ensureWired() {
            if (wireEdgeEffects()) {
                return;
            }
            if (!fallbackAttached) {
                fallbackAttached = true;
                attachFallbackTouchListener();
            }
        }

        private boolean wireEdgeEffects() {
            String clsName = rv.getClass().getName();
            try {
                if (clsName.contains("RecyclerView")) {
                    Field fTop = findFieldUp(rv.getClass(), "k0");
                    Field fBot = findFieldUp(rv.getClass(), "m0");
                    if (fTop != null && fBot != null
                            && EdgeEffect.class.isAssignableFrom(fTop.getType())
                            && EdgeEffect.class.isAssignableFrom(fBot.getType())) {
                        if (fTop.get(rv) != topEdge) fTop.set(rv, topEdge);
                        if (fBot.get(rv) != bottomEdge) fBot.set(rv, bottomEdge);
                        return true;
                    }
                } else {
                    Field fTop = findFieldUp(rv.getClass(), "mEdgeGlowTop");
                    Field fBot = findFieldUp(rv.getClass(), "mEdgeGlowBottom");
                    if (fTop != null && fBot != null) {
                        if (fTop.get(rv) != topEdge) fTop.set(rv, topEdge);
                        if (fBot.get(rv) != bottomEdge) fBot.set(rv, bottomEdge);
                        return true;
                    }
                }
            } catch (Throwable ignored) {}
            return false;
        }

        void syncChildrenTranslation() {
            for (int i = 0; i < rv.getChildCount(); i++) {
                View c = rv.getChildAt(i);
                if (c != null && c.getTranslationY() != overscrollY) {
                    c.setTranslationY(overscrollY);
                }
            }
        }

        void cancelSpring() {
            if (springRunning) {
                springRunning = false;
                absorbRunning = false;
                Choreographer.getInstance().removeFrameCallback(springCallback);
            }
        }

        private float getViewportH() {
            int h = rv.getHeight();
            if (h > 0) return (float) h;
            return Math.max(dpF(rv.getContext(), 600f), rv.getResources().getDisplayMetrics().heightPixels);
        }

        private float getMaxStretchPx() {
            float vh = getViewportH();
            return Math.min(dpF(rv.getContext(), 160f), Math.max(dpF(rv.getContext(), 110f), vh * 0.3731f));
        }

        float getNormalizedDistance(boolean isTop) {
            float vh = Math.max(1f, getViewportH());
            if (isTop) {
                return overscrollY > 0.5f ? (overscrollY / vh) : 0f;
            }
            return overscrollY < -0.5f ? (-overscrollY / vh) : 0f;
        }

        float onPullDistance(boolean isTop, float deltaDistance) {
            if (Math.abs(deltaDistance) < 1e-6f) return 0f;
            cancelSpring();
            float vh = getViewportH();
            float maxStretch = getMaxStretchPx();
            float sign = isTop ? 1f : -1f;
            float deltaPx = deltaDistance * vh;

            if (deltaPx > 0f) {
                if (!hapticFired && Math.abs(overscrollY) < 1f) {
                    hapticFired = true;
                    performCouiHapticCode(rv, COUI_HAPTIC_OVERSCROLL);
                }
                float curAbs = Math.max(0f, overscrollY * sign);
                float ratio = Math.min(curAbs / Math.max(1f, maxStretch), 0.96f);
                float factor = 0.56f * (1.0f - ratio * 0.85f);
                float nextAbs = Math.min(maxStretch, curAbs + deltaPx * factor);
                overscrollY = nextAbs * sign;
                applyChildTranslationY(rv, overscrollY);
                return deltaDistance;
            } else {
                // Unwinding back toward 0 while finger reverses without lifting
                float curAbs = Math.max(0f, overscrollY * sign);
                if (curAbs <= 0.01f) {
                    return 0f;
                }
                float unwindPx = -deltaPx * 0.62f;
                if (unwindPx >= curAbs) {
                    float consumedFrac = (curAbs / 0.62f) / vh;
                    overscrollY = 0f;
                    hapticFired = false;
                    applyChildTranslationY(rv, 0f);
                    return -Math.min(Math.abs(deltaDistance), consumedFrac);
                } else {
                    overscrollY = (curAbs - unwindPx) * sign;
                    applyChildTranslationY(rv, overscrollY);
                    return deltaDistance;
                }
            }
        }

        void onAbsorb(boolean isTop, int velocity) {
            Context ctx = rv.getContext();
            float sign = isTop ? 1f : -1f;
            float vAbs = Math.max(1200f, Math.min(20000f, Math.abs((float) velocity)));
            float t = (vAbs - 1200f) / 16800f;
            float curved = (float) Math.sqrt(Math.max(0f, Math.min(1f, t)));
            float targetPeakPx = dpF(ctx, 56f) + dpF(ctx, 60f) * curved; // 56dp..116dp expressive peak
            float maxCap = Math.min(dpF(ctx, 136f), getViewportH() * 0.35f);
            targetPeakPx = Math.min(targetPeakPx, maxCap);

            float curSameDir = Math.max(0f, overscrollY * sign);
            float headroom = Math.max(dpF(ctx, 20f), maxCap - curSameDir);
            float effectivePeak = Math.min(targetPeakPx, headroom);

            if (!hapticFired) {
                hapticFired = true;
                performCouiHapticCode(rv, COUI_HAPTIC_OVERSCROLL);
            }
            cancelSpring();
            rk4State[0] = overscrollY;
            rk4State[1] = sign * effectivePeak * 45.0f; // Calibrated for kFriction=37.57, kTension=198.34
            rk4State[2] = overscrollY;
            lastFrameNanos = 0L;
            absorbRunning = true;
            springRunning = true;
            Choreographer.getInstance().postFrameCallback(springCallback);
        }

        void onRelease(boolean isTop) {
            if (absorbRunning) return;
            if (Math.abs(overscrollY) <= 0.5f) {
                overscrollY = 0f;
                hapticFired = false;
                applyChildTranslationY(rv, 0f);
                return;
            }
            cancelSpring();
            rk4State[0] = overscrollY;
            rk4State[1] = 0f;
            rk4State[2] = overscrollY;
            lastFrameNanos = 0L;
            absorbRunning = false;
            springRunning = true;
            Choreographer.getInstance().postFrameCallback(springCallback);
        }

        boolean isFinished(boolean isTop) {
            if (springRunning) return false;
            return isTop ? (overscrollY <= 0.5f) : (overscrollY >= -0.5f);
        }

        void finish() {
            cancelSpring();
            overscrollY = 0f;
            hapticFired = false;
            applyChildTranslationY(rv, 0f);
        }

        /** VelocityTracker-powered fallback for ListView/ScrollView when framework EdgeEffect fields are hidden. */
        private void attachFallbackTouchListener() {
            rv.setOnTouchListener(new View.OnTouchListener() {
                private float lastY = 0f;
                private boolean isDraggingEdge = false;
                private VelocityTracker vt = null;

                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    if (vt == null) vt = VelocityTracker.obtain();
                    MotionEvent raw = MotionEvent.obtain(event);
                    raw.setLocation(event.getRawX(), event.getRawY());
                    vt.addMovement(raw);
                    raw.recycle();

                    switch (event.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            lastY = event.getRawY();
                            isDraggingEdge = false;
                            cancelSpring();
                            break;
                        case MotionEvent.ACTION_MOVE: {
                            float curY = event.getRawY();
                            float dy = curY - lastY;
                            lastY = curY;
                            boolean atTop = !rv.canScrollVertically(-1);
                            boolean atBot = !rv.canScrollVertically(1);
                            if ((atTop && dy > 0 && overscrollY >= 0)
                                    || (atBot && dy < 0 && overscrollY <= 0)
                                    || isDraggingEdge) {
                                isDraggingEdge = true;
                                boolean topDir = (overscrollY > 0f) || (overscrollY == 0f && dy > 0f);
                                float dist = (topDir ? dy : -dy) / Math.max(1f, getViewportH());
                                onPullDistance(topDir, dist);
                                if (Math.abs(overscrollY) <= 0.5f) {
                                    isDraggingEdge = false;
                                }
                            }
                            break;
                        }
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL: {
                            vt.computeCurrentVelocity(1000, 20000f);
                            float vy = vt.getYVelocity();
                            vt.recycle();
                            vt = null;
                            boolean atTop = !rv.canScrollVertically(-1);
                            boolean atBot = !rv.canScrollVertically(1);
                            isDraggingEdge = false;
                            if (atTop && vy > 1200f) {
                                onAbsorb(true, Math.round(vy));
                            } else if (atBot && vy < -1200f) {
                                onAbsorb(false, Math.round(-vy));
                            } else if (Math.abs(overscrollY) > 0.5f) {
                                onRelease(overscrollY > 0f);
                            } else {
                                overscrollY = 0f;
                                applyChildTranslationY(rv, 0f);
                            }
                            break;
                        }
                    }
                    return false;
                }
            });
        }
    }

    /** Custom EdgeEffect wired into RecyclerView.k0/m0 (top/bottom) driving RK4 child-translation overscroll. */
    private static final class CouiOverscrollEdgeEffect extends EdgeEffect {
        private final CouiOverscrollController ctrl;
        private final boolean isTop;

        CouiOverscrollEdgeEffect(Context ctx, CouiOverscrollController ctrl, boolean isTop) {
            super(ctx);
            this.ctrl = ctrl;
            this.isTop = isTop;
        }

        @Override
        public float getDistance() {
            return ctrl.getNormalizedDistance(isTop);
        }

        @Override
        public float onPullDistance(float deltaDistance, float displacement) {
            return ctrl.onPullDistance(isTop, deltaDistance);
        }

        @Override
        public void onPull(float deltaDistance, float displacement) {
            ctrl.onPullDistance(isTop, deltaDistance);
        }

        @Override
        public void onPull(float deltaDistance) {
            ctrl.onPullDistance(isTop, deltaDistance);
        }

        @Override
        public void onAbsorb(int velocity) {
            ctrl.onAbsorb(isTop, velocity);
        }

        @Override
        public void onRelease() {
            ctrl.onRelease(isTop);
        }

        @Override
        public boolean isFinished() {
            return ctrl.isFinished(isTop);
        }

        @Override
        public void finish() {
            ctrl.finish();
        }

        @Override
        public boolean draw(Canvas canvas) {
            // Never paint stock Android glow or RenderNode stretch — child translation RK4 owns visuals
            return false;
        }
    }

    private static void applyChildTranslationY(ViewGroup rv, float ty) {
        for (int i = 0; i < rv.getChildCount(); i++) {
            View c = rv.getChildAt(i);
            if (c != null) c.setTranslationY(ty);
        }
        rv.invalidate();
    }

    /**
     * Authentic 40dp ColorOS 17 Liquid Glass Circular Back Button View for Settings Toolbar.
     * Matches coloros-settings.jpg & manage-esim-backbutton-blur.mp4 1:1.
     */
    public static final class CouiSettingsBackButtonView extends View {
        private final Activity activity;
        private boolean isDark;
        private View stockNavBtn;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF circleRect = new RectF();

        public CouiSettingsBackButtonView(final Activity activity, boolean isDark, View stockNavBtn) {
            super(activity);
            this.activity = activity;
            this.isDark = isDark;
            this.stockNavBtn = stockNavBtn;
            setClickable(true);
            setFocusable(true);
            setContentDescription("Navigate up");
            setElevation(dpF(activity, 7f));
            if (Build.VERSION.SDK_INT >= 28) {
                setOutlineSpotShadowColor(isDark ? 0x55000000 : 0x26000000);
                setOutlineAmbientShadowColor(isDark ? 0x33000000 : 0x16000000);
            }
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int d = Math.min(view.getWidth(), view.getHeight());
                    outline.setOval(0, 0, d, d);
                    outline.setAlpha(1.0f);
                }
            });
            setClipToOutline(false);

            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(dpF(activity, 0.9f));

            arrowPaint.setStyle(Paint.Style.STROKE);
            arrowPaint.setStrokeWidth(dpF(activity, 1.85f));
            arrowPaint.setStrokeCap(Paint.Cap.ROUND);
            arrowPaint.setStrokeJoin(Paint.Join.ROUND);
        }

        public void setDarkMode(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                invalidate();
            }
        }

        public void setStockNavButton(View btn) {
            this.stockNavBtn = btn;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float r = Math.min(w, h) * 0.5f - dpF(getContext(), 0.6f);
            circleRect.set(cx - r, cy - r, cx + r, cy + r);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(isDark ? 0xD8242426 : 0xEBFFFFFF);
            canvas.drawCircle(cx, cy, r, fillPaint);

            LinearGradient sheen = new LinearGradient(
                    0, 0, w * 0.7f, h,
                    isDark
                            ? new int[]{0x2EFFFFFF, 0x0AFFFFFF, 0x16000000}
                            : new int[]{0x66FFFFFF, 0x18FFFFFF, 0x14DCE3EE},
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP
            );
            sheenPaint.setShader(sheen);
            canvas.drawCircle(cx, cy, r, sheenPaint);

            LinearGradient rimGrad = new LinearGradient(
                    0, 0, w, h,
                    isDark
                            ? new int[]{0x68FFFFFF, 0x1CFFFFFF, 0x42FFFFFF}
                            : new int[]{0xFFFFFFFF, 0x26C2CBD8, 0xCCFFFFFF},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP
            );
            rimPaint.setShader(rimGrad);
            canvas.drawCircle(cx, cy, r, rimPaint);

            arrowPaint.setStyle(Paint.Style.FILL);
            arrowPaint.setColor(isDark ? 0xE6FFFFFF : 0xFF191919);
            FluentIcons.drawCentered(canvas, FluentIcons.BACK, cx, cy, dpF(getContext(), 21f), arrowPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    animate().scaleX(0.90f).scaleY(0.90f).setDuration(110).start();
                    return true;
                case MotionEvent.ACTION_UP:
                    animate().scaleX(1f).scaleY(1f).setDuration(230)
                            .setInterpolator(new OvershootInterpolator(1.25f)).start();
                    performCouiHaptic(this);
                    if (stockNavBtn != null) {
                        try {
                            stockNavBtn.callOnClick();
                            return true;
                        } catch (Throwable ignored) {}
                    }
                    activity.onBackPressed();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                    return true;
            }
            return super.onTouchEvent(event);
        }
    }

    /**
     * Scroll-under progressive frosted top-bar blur for SettingsActivity.
     * Captures the top strip of FragmentContainerView into a 0.5x RenderNode, applies real GPU Gaussian blur
     * + AGSL vertical smoothstep alpha feather (API 33+) + smooth #F0F1F3/#000000 canvas fade upward from
     * below the back-button baseline with zero hard bottom seam (matches manage-esim-backbutton-blur.mp4).
     */
    public static final class CouiTopProgressiveBlurView extends View {
        private static final float SCALE = 0.5f;
        static final String FEATHER_AGSL =
                "uniform shader content;\n"
                + "uniform float uHeight;\n"
                + "uniform float uFadeStart;\n"
                + "half4 main(float2 coord) {\n"
                + "    half4 c = content.eval(coord);\n"
                + "    float t = clamp((uHeight - coord.y) / max(1.0, (uHeight - uFadeStart)), 0.0, 1.0);\n"
                + "    float alpha = t * t * (3.0 - 2.0 * t);\n"
                + "    return c * alpha;\n"
                + "}\n";

        private final View sourceView;
        private final View appBarView;
        private boolean isDark;
        private final RenderNode backdropNode = new RenderNode("coui-settings-top-blur");
        private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] srcLoc = new int[2];
        private final int[] myLoc = new int[2];
        private boolean isRecording = false;
        private boolean effectFailed = false;
        private int lastEffectW = -1;
        private int lastEffectH = -1;

        private final ViewTreeObserver.OnPreDrawListener preDrawListener = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!sSettingsSlideActive && !isRecording && isShown() && getWidth() > 0 && getHeight() > 0) {
                    recordBackdrop();
                }
                return true;
            }
        };

        private final View.OnLayoutChangeListener appBarLayoutListener = new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                syncHeight();
            }
        };

        public CouiTopProgressiveBlurView(Context ctx, View sourceView, View appBarView, boolean isDark) {
            super(ctx);
            this.sourceView = sourceView;
            this.appBarView = appBarView;
            this.isDark = isDark;
            setClickable(false);
            setFocusable(false);
        }

        public void setDarkMode(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                invalidate();
            }
        }

        public void syncHeight() {
            int barBottom = appBarView != null ? appBarView.getBottom() : 0;
            if (barBottom <= 0) {
                Context ctx = getContext();
                int resId = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
                int sb = resId > 0 ? ctx.getResources().getDimensionPixelSize(resId) : dp(ctx, 36);
                barBottom = sb + dp(ctx, 56);
            }
            int targetH = barBottom + dp(getContext(), 28);
            ViewGroup.LayoutParams lp = getLayoutParams();
            if (lp != null && lp.height != targetH) {
                lp.height = targetH;
                setLayoutParams(lp);
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnPreDrawListener(preDrawListener);
            if (appBarView != null) {
                appBarView.addOnLayoutChangeListener(appBarLayoutListener);
            }
            syncHeight();
        }

        @Override
        protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnPreDrawListener(preDrawListener);
            if (appBarView != null) {
                appBarView.removeOnLayoutChangeListener(appBarLayoutListener);
            }
            super.onDetachedFromWindow();
        }

        private void recordBackdrop() {
            if (effectFailed || Build.VERSION.SDK_INT < 31 || sourceView == null || !sourceView.isShown()) return;
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            int rw = Math.max(1, Math.round(w * SCALE));
            int rh = Math.max(1, Math.round(h * SCALE));
            isRecording = true;
            try {
                sourceView.getLocationInWindow(srcLoc);
                getLocationInWindow(myLoc);
                backdropNode.setPosition(0, 0, rw, rh);
                Canvas rec = backdropNode.beginRecording(rw, rh);
                try {
                    rec.drawColor(isDark ? 0xFF000000 : 0xFFF0F1F3);
                    rec.scale(SCALE, SCALE);
                    rec.translate(srcLoc[0] - myLoc[0], srcLoc[1] - myLoc[1]);
                    sourceView.draw(rec);
                } finally {
                    backdropNode.endRecording();
                }

                if (rw != lastEffectW || rh != lastEffectH) {
                    float blurPx = dpF(getContext(), 15f) * SCALE;
                    RenderEffect eff = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP);
                    if (Build.VERSION.SDK_INT >= 33) {
                        try {
                            RuntimeShader feather = new RuntimeShader(FEATHER_AGSL);
                            feather.setFloatUniform("uHeight", (float) rh);
                            feather.setFloatUniform("uFadeStart", rh * 0.42f);
                            eff = RenderEffect.createChainEffect(
                                    RenderEffect.createRuntimeShaderEffect(feather, "content"), eff);
                        } catch (Throwable ignored) {}
                    }
                    backdropNode.setRenderEffect(eff);
                    lastEffectW = rw;
                    lastEffectH = rh;
                }
            } catch (Throwable t) {
                effectFailed = true;
                Log.w(TAG, "CouiTopProgressiveBlurView recordBackdrop failed", t);
            } finally {
                isRecording = false;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (!effectFailed && Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated()
                    && backdropNode.hasDisplayList()) {
                canvas.save();
                canvas.scale(1f / SCALE, 1f / SCALE);
                canvas.drawRenderNode(backdropNode);
                canvas.restore();
            }

            // Smooth progressive #F0F1F3 / #000000 canvas fade upward from bottom feather edge
            // Balanced translucency so blurred cards remain clearly visible gliding behind back button & title
            int[] cols = isDark
                    ? new int[]{0xD8000000, 0x94000000, 0x38000000, 0x00000000}
                    : new int[]{0xD8F0F1F3, 0x94F0F1F3, 0x38F0F1F3, 0x00F0F1F3};
            float[] stops = new float[]{0.0f, 0.45f, 0.78f, 1.0f};
            scrimPaint.setShader(new LinearGradient(0f, 0f, 0f, h, cols, stops, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, scrimPaint);
        }
    }

    /** Hooked into AboutChromeSettings.I1(String, Bundle) with legal_information Preference. */
    public static void onAboutSettingsCreated(Object legalPref) {
        if (legalPref == null) return;
        try {
            Class<?> prefClass = legalPref.getClass().getSuperclass(); // androidx.preference.Preference
            Method setSummary = prefClass.getDeclaredMethod("Z", CharSequence.class);
            Field fSummary = prefClass.getDeclaredField("A");
            fSummary.setAccessible(true);
            CharSequence cur = (CharSequence) fSummary.get(legalPref);
            String base = cur != null ? cur.toString() : "Copyright 2026 Google LLC. All rights reserved.";
            if (!base.contains(REPO_URL)) {
                setSummary.invoke(legalPref, base + "\n" + REPO_URL);
            }

            Field fCtx = prefClass.getDeclaredField("r");
            fCtx.setAccessible(true);
            Context ctx = (Context) fCtx.get(legalPref);

            Field fParent = prefClass.getDeclaredField("b0");
            fParent.setAccessible(true);
            Object parentGroup = fParent.get(legalPref);
            if (ctx == null || parentGroup == null) return;

            Method findPref = parentGroup.getClass().getMethod("k0", CharSequence.class);
            if (findPref.invoke(parentGroup, "github_repository") != null) return;

            Object repoPref = legalPref.getClass()
                    .getConstructor(Context.class, AttributeSet.class)
                    .newInstance(ctx, null);

            Field fKey = prefClass.getDeclaredField("D");
            fKey.setAccessible(true);
            fKey.set(repoPref, "github_repository");

            Field fTitle = prefClass.getDeclaredField("z");
            fTitle.setAccessible(true);
            fTitle.set(repoPref, "GitHub repository");

            setSummary.invoke(repoPref, REPO_URL);

            Field fIntent = prefClass.getDeclaredField("E");
            fIntent.setAccessible(true);
            Intent viewIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL));
            viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            fIntent.set(repoPref, viewIntent);

            Field fOrder = prefClass.getDeclaredField("x");
            fOrder.setAccessible(true);
            fOrder.setInt(repoPref, 2);

            Method addPref = parentGroup.getClass().getMethod("h0", prefClass);
            addPref.invoke(parentGroup, repoPref);
        } catch (Throwable t) {
            Log.w(TAG, "onAboutSettingsCreated failed", t);
        }
    }

    // =========================================================================
    // ROUND 17 METHOD 1: Full-Screen ColorOS 17 Settings Page Slide Transitions
    // =========================================================================

    private static void initFragmentManagerReflect(Object fm) {
        if (sFmReflectInit || fm == null) return;
        sFmReflectInit = true;
        try {
            sFmHostField = fm.getClass().getDeclaredField("x");
            sFmHostField.setAccessible(true);
        } catch (Throwable ignored) {}
        try {
            sFmBackStackCountMethod = fm.getClass().getMethod("L");
        } catch (Throwable ignored) {}
    }

    private static Activity resolveSettingsActivityFromFm(Object fm) {
        if (fm == null) return null;
        try {
            initFragmentManagerReflect(fm);
            if (sFmHostField == null) return null;
            Object host = sFmHostField.get(fm);
            if (host == null) return null;
            if (sHostActivityField == null) {
                try {
                    sHostActivityField = host.getClass().getDeclaredField("r");
                    sHostActivityField.setAccessible(true);
                } catch (Throwable ignored) {
                    return null;
                }
            }
            Object actObj = sHostActivityField.get(host);
            if (actObj instanceof Activity
                    && actObj.getClass().getName().endsWith(".SettingsActivity")) {
                return (Activity) actObj;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static int getSettingsBackStackCount(Activity activity) {
        if (activity == null) return 0;
        try {
            Method getFm = activity.getClass().getMethod("G0");
            Object fm = getFm.invoke(activity);
            if (fm != null) {
                initFragmentManagerReflect(fm);
                if (sFmBackStackCountMethod != null) {
                    return (Integer) sFmBackStackCountMethod.invoke(fm);
                }
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private static Object getSettingsTopFragment(Activity activity) {
        if (activity == null) return null;
        try {
            Method m = activity.getClass().getMethod("N");
            return m.invoke(activity);
        } catch (Throwable ignored) {}
        return null;
    }

    private static Object getSettingsMultiColumn(Activity activity) {
        if (activity == null) return null;
        try {
            Method m = activity.getClass().getMethod("d");
            return m.invoke(activity);
        } catch (Throwable ignored) {}
        return null;
    }

    private static int getSettingsEffectiveBackStackCount(Activity activity) {
        if (activity == null) return 0;
        try {
            Object mcs = getSettingsMultiColumn(activity);
            if (mcs != null) {
                Method getChildFm = mcs.getClass().getMethod("I0");
                Object cfm = getChildFm.invoke(mcs);
                if (cfm != null) {
                    initFragmentManagerReflect(cfm);
                    if (sFmBackStackCountMethod != null) {
                        return (Integer) sFmBackStackCountMethod.invoke(cfm);
                    }
                }
            }
        } catch (Throwable ignored) {}
        return getSettingsBackStackCount(activity);
    }

    /**
     * Returns Boolean.TRUE if MultiColumnSettings SlidingPaneLayout (Lbue) is currently showing the
     * detail sub-page (Lbue.l() == true), Boolean.FALSE if closed on root MainSettings, or null if
     * SettingsActivity is in non-MultiColumn mode or pane isn't laid out yet.
     */
    private static Boolean isSettingsSlidingPaneOpen(Activity activity) {
        if (activity == null) return null;
        try {
            Object mcs = getSettingsMultiColumn(activity);
            if (mcs == null) return null;
            Method getView = mcs.getClass().getMethod("R1");
            Object pane = getView.invoke(mcs);
            if (pane instanceof View) {
                Method isOpenM = pane.getClass().getMethod("l");
                Object res = isOpenM.invoke(pane);
                if (res instanceof Boolean) {
                    return (Boolean) res;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static CharSequence getSettingsToolbarTitle(Activity activity) {
        if (activity == null) return "";
        View tb = activity.findViewById(ID_SETTINGS_TOOLBAR);
        if (tb instanceof ViewGroup) {
            ViewGroup tbg = (ViewGroup) tb;
            for (int i = 0; i < tbg.getChildCount(); i++) {
                View c = tbg.getChildAt(i);
                if (c instanceof TextView && !(c instanceof EditText)) {
                    CharSequence t = ((TextView) c).getText();
                    if (t != null) return t;
                }
            }
        }
        return "";
    }

    /** Smali hook (Ljqe.n openPane & Ljqe.c closePane): capture full-screen snapshot BEFORE SlidingPaneLayout moves. */
    public static void onSlidingPaneBeforeSlide(View slidingPane, boolean isOpenForward) {
        if (slidingPane == null) return;
        try {
            Activity act = unwrapActivity(slidingPane.getContext());
            if (act == null || !act.getClass().getName().endsWith(".SettingsActivity")) return;
            // Only animate when the pane is actually laid out and changing state!
            if (!slidingPane.isLaidOut() || slidingPane.getWidth() <= 0) return;
            Method isOpenM = slidingPane.getClass().getMethod("l");
            boolean currentlyOpen = Boolean.TRUE.equals(isOpenM.invoke(slidingPane));
            if (isOpenForward && currentlyOpen) return;
            if (!isOpenForward && !currentlyOpen) return;
            CouiSettingsPageSlideController ctrl = getOrCreateSlideController(act);
            ctrl.beginTransition(isOpenForward);
        } catch (Throwable t) {
            Log.w(TAG, "onSlidingPaneBeforeSlide failed", t);
        }
    }

    /**
     * Smali hook (Ljqe.s smoothSlideTo): snaps SlidingPaneLayout's detail pane to targetLeft INSTANTLY
     * inside SettingsActivity (zero ViewDragHelper partial-pane slide underneath AppBarLayout!) so our
     * Method 1 full-screen ColorOS 17 slide owns 100% of the visual motion.
     */
    public static boolean trySnapSlidingPaneImmediate(View slidingPane, Object dragHelper, int targetLeft) {
        if (slidingPane == null || dragHelper == null) return false;
        try {
            Activity act = unwrapActivity(slidingPane.getContext());
            if (act == null || !act.getClass().getName().endsWith(".SettingsActivity")) return false;
            Field fCaptured = dragHelper.getClass().getDeclaredField("t");
            fCaptured.setAccessible(true);
            Object capObj = fCaptured.get(dragHelper);
            if (!(capObj instanceof View)) return false;
            View slideable = (View) capObj;

            if (slidingPane instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) slidingPane;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View child = vg.getChildAt(i);
                    if (child.getVisibility() == View.INVISIBLE) {
                        child.setVisibility(View.VISIBLE);
                    }
                }
            }
            int dx = targetLeft - slideable.getLeft();
            if (dx != 0) {
                slideable.offsetLeftAndRight(dx);
            }
            Method abortM = dragHelper.getClass().getMethod("a");
            abortM.invoke(dragHelper);
            slidingPane.invalidate();
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "trySnapSlidingPaneImmediate failed", t);
            return false;
        }
    }

    /** Smali hook (MultiColumnSettings.Q1 & Lr4c.u nested detail push): snapshot before nested sub-page commit. */
    public static void onMultiColumnSettingsBeforePush(Object frag) {
        if (frag == null) return;
        try {
            Method getCtx = frag.getClass().getMethod("J0");
            Object ctxObj = getCtx.invoke(frag);
            if (!(ctxObj instanceof Context)) return;
            Activity act = unwrapActivity((Context) ctxObj);
            if (act == null || !act.getClass().getName().endsWith(".SettingsActivity")) return;
            onSettingsBeforeForwardPush(act);
        } catch (Throwable t) {
            Log.w(TAG, "onMultiColumnSettingsBeforePush failed", t);
        }
    }

    /** Smali hook (Lo96.h): bypass half-screen FragmentManager predictive back inside SettingsActivity. */
    public static boolean shouldBypassFragmentPredictiveBack(Object fm) {
        return resolveSettingsActivityFromFm(fm) != null;
    }

    /** Smali hook (Lo96.f): capture outgoing sub-settings full-screen snapshot before system-back pop. */
    public static void onFragmentManagerBeforeBackPop(Object fm) {
        try {
            Activity act = resolveSettingsActivityFromFm(fm);
            if (act == null) return;
            if (sFmBackStackCountMethod != null) {
                int bs = (Integer) sFmBackStackCountMethod.invoke(fm);
                if (bs <= 0) return;
            }
            onSettingsBeforeBackwardPop(act);
        } catch (Throwable t) {
            Log.w(TAG, "onFragmentManagerBeforeBackPop failed", t);
        }
    }

    /** Smali hook (SettingsActivity.onResume before Lk01.f forward push). */
    public static void onSettingsBeforeForwardPush(Activity activity) {
        if (activity == null) return;
        try {
            CouiSettingsPageSlideController ctrl = getOrCreateSlideController(activity);
            ctrl.beginTransition(true);
        } catch (Throwable t) {
            Log.w(TAG, "onSettingsBeforeForwardPush failed", t);
        }
    }

    /** Smali hook (SettingsActivity.e before Lda6.X backward pop & Lo96.f system back pop). */
    public static void onSettingsBeforeBackwardPop(Activity activity) {
        if (activity == null) return;
        try {
            CouiSettingsPageSlideController ctrl = getOrCreateSlideController(activity);
            ctrl.beginTransition(false);
        } catch (Throwable t) {
            Log.w(TAG, "onSettingsBeforeBackwardPop failed", t);
        }
    }

    /** Smali hook (SettingsActivity.onDestroy): release any active slide bitmaps/overlays cleanly. */
    public static void onSettingsDestroyed(Activity activity) {
        if (activity == null) return;
        try {
            CouiSettingsPageSlideController ctrl = sSettingsSlideControllers.remove(activity);
            if (ctrl != null) {
                ctrl.cancelImmediate();
            }
        } catch (Throwable ignored) {}
    }

    private static CouiSettingsPageSlideController getOrCreateSlideController(Activity activity) {
        CouiSettingsPageSlideController ctrl = sSettingsSlideControllers.get(activity);
        if (ctrl == null) {
            ctrl = new CouiSettingsPageSlideController(activity);
            sSettingsSlideControllers.put(activity, ctrl);
        }
        return ctrl;
    }

    /**
     * Method 1 Full-Screen ColorOS 17 Settings Page Slide Controller (screen-slide.mp4 1:1):
     * - Captures a full 1:1 bitmap snapshot of the entire outgoing screen (id/settings_activity,
     *   including AppBarLayout, lowered "Settings" / inline "<- Title", persistent "Search" capsule,
     *   and cards) BEFORE Chromium swaps the underlying fragment.
     * - Covers the activity with the frozen snapshot while Chromium commits the fragment and
     *   syncSettingsHeaderAndSearch() + styleSettingsTree() complete layout (1-2 vsyncs, zero snap/flicker).
     * - Runs a 120Hz hardware-accelerated 340ms PathInterpolator(0.20, 0.0, 0.0, 1.0) full-screen slide:
     *   * Forward push: incoming live screen slides +100% -> 0% with 20dp left-edge shadow over outgoing
     *     snapshot parallaxing 0% -> -22% with 0% -> 10% black dimming scrim.
     *   * Backward pop: outgoing sub-page snapshot slides 0% -> +100% with left-edge shadow over incoming
     *     live parent screen parallaxing -22% -> 0% as scrim clears 10% -> 0%.
     */
    private static final class CouiSettingsPageSlideController {
        private static final long SLIDE_DURATION_MS = 340L;
        private static final float PARALLAX_FRACTION = 0.22f;
        private static final float MAX_SCRIM_ALPHA = 0.10f;
        private static final Interpolator COS17_SLIDE_INTERP = new PathInterpolator(0.20f, 0.0f, 0.0f, 1.0f);

        private final Activity activity;
        private ViewGroup host;
        private View rootCoord;
        private Bitmap outgoingBmp;
        private CouiSlideSnapshotView stageView;
        private View scrimView;
        private CouiSlideEdgeShadowView edgeShadowView;
        private ValueAnimator animator;
        private ViewTreeObserver.OnPreDrawListener readyPreDraw;
        private Runnable safetyTimeoutRunnable;
        private boolean isForward = true;
        private int prevBackStack = 0;
        private Object prevTopFrag = null;
        private Boolean prevPaneOpen = null;
        private String prevTitle = "";
        private long beginUptimeMs = 0L;
        private int settleStep = 0; // 0=waiting fragment/pane swap, 1=waiting header layout, 2=waiting list padding layout
        private boolean waitingForCommit = false;
        private int origRootLayerType = View.LAYER_TYPE_NONE;

        CouiSettingsPageSlideController(Activity activity) {
            this.activity = activity;
        }

        void beginTransition(boolean forward) {
            // If we already captured the outgoing snapshot for this exact navigation gesture (e.g.
            // MultiColumnSettings.Q1 + Ljqe.n both firing in the same call), keep the first clean snapshot!
            if (waitingForCommit && this.isForward == forward
                    && (SystemClock.uptimeMillis() - beginUptimeMs) < 120L) {
                return;
            }
            // Skip horizontal page slide if active Settings search query bar is open
            View searchQuery = activity.findViewById(ID_SEARCH_QUERY_CONTAINER);
            if (searchQuery != null && searchQuery.getVisibility() == View.VISIBLE) {
                return;
            }
            View coord = activity.findViewById(ID_SETTINGS_ACTIVITY);
            if (coord == null || !coord.isAttachedToWindow()) return;
            int w = coord.getWidth();
            int h = coord.getHeight();
            if (w <= 0 || h <= 0) return;

            ViewParent p = coord.getParent();
            if (!(p instanceof FrameLayout)) return;
            FrameLayout parentHost = (FrameLayout) p;

            // If an earlier slide is mid-flight (rapid double-tap), finish it cleanly before snapshotting
            cancelImmediate();

            // Capture full 1:1 outgoing screen bitmap (AppBarLayout + lowered/inline title + Search pill + cards)
            Bitmap bmp;
            try {
                bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                boolean dark = isDarkMode(activity);
                c.drawColor(dark ? 0xFF000000 : 0xFFF0F1F3);
                coord.draw(c);
            } catch (Throwable t) {
                Log.w(TAG, "Slide snapshot capture failed", t);
                return;
            }

            this.host = parentHost;
            this.rootCoord = coord;
            this.outgoingBmp = bmp;
            this.isForward = forward;
            this.prevBackStack = getSettingsEffectiveBackStackCount(activity);
            this.prevTopFrag = getSettingsTopFragment(activity);
            this.prevPaneOpen = isSettingsSlidingPaneOpen(activity);
            CharSequence pt = getSettingsToolbarTitle(activity);
            this.prevTitle = (pt != null) ? pt.toString() : "";
            this.beginUptimeMs = SystemClock.uptimeMillis();
            this.settleStep = 0;
            this.waitingForCommit = true;
            sSettingsSlideActive = true;

            // Place frozen outgoing snapshot directly ON TOP of rootCoord so the user sees ZERO flicker
            // while FragmentManager/SlidingPaneLayout swaps the screen and AppBarLayout/RecyclerView settle.
            stageView = new CouiSlideSnapshotView(activity, bmp, isDarkMode(activity));
            stageView.setTag(SETTINGS_SLIDE_STAGE_TAG);
            FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(w, h);
            slp.leftMargin = coord.getLeft();
            slp.topMargin = coord.getTop();
            parentHost.addView(stageView, slp);
            stageView.bringToFront();

            readyPreDraw = new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    if (!waitingForCommit || rootCoord == null || host == null) {
                        removeReadyPreDraw();
                        return true;
                    }
                    int curBs = getSettingsEffectiveBackStackCount(activity);
                    Object curTop = getSettingsTopFragment(activity);
                    Boolean curPane = isSettingsSlidingPaneOpen(activity);
                    CharSequence ct = getSettingsToolbarTitle(activity);
                    String curTitle = (ct != null) ? ct.toString() : "";
                    long elapsed = SystemClock.uptimeMillis() - beginUptimeMs;

                    boolean readyToStyle;
                    if (isForward) {
                        // On forward push into MultiColumnSettings detail pane, wait until the NEW detail
                        // fragment instance has actually replaced prevTopFrag (preventing stale previous title!).
                        boolean fragReplaced = (curTop != null && curTop != prevTopFrag);
                        boolean paneOpened = (Boolean.FALSE.equals(prevPaneOpen) && Boolean.TRUE.equals(curPane));
                        boolean bsGrew = (curBs > prevBackStack);
                        boolean titleUpdated = (!curTitle.isEmpty() && !"Settings".equals(curTitle) && !curTitle.equals(prevTitle));
                        readyToStyle = fragReplaced || bsGrew || (paneOpened && (titleUpdated || elapsed >= 65L));
                    } else {
                        boolean paneClosed = (Boolean.TRUE.equals(prevPaneOpen) && Boolean.FALSE.equals(curPane));
                        boolean bsShrank = (curBs < prevBackStack);
                        boolean fragReplaced = (curTop != prevTopFrag);
                        readyToStyle = paneClosed || bsShrank || fragReplaced;
                    }
                    if (!readyToStyle) {
                        return true;
                    }
                    boolean dark = isDarkMode(activity);
                    int canvasColor = dark ? 0xFF000000 : 0xFFF0F1F3;
                    View fragContent = activity.findViewById(ID_SETTINGS_CONTENT);
                    if (settleStep == 0) {
                        // Pass 1: Screen swapped -> immediately switch header (large "Settings" vs inline "<- Title")
                        // Wait for AppBarLayout to finish measuring before styling list paddingTop!
                        syncSettingsHeaderAndSearch(activity, dark);
                        View blur = rootCoord.findViewWithTag(SETTINGS_TOP_BLUR_TAG);
                        if (blur instanceof CouiTopProgressiveBlurView) {
                            ((CouiTopProgressiveBlurView) blur).syncHeight();
                        }
                        settleStep = 1;
                        rootCoord.requestLayout();
                        return false; // Hold draw for 1 layout pass while AppBarLayout resolves its exact bottom
                    } else if (settleStep == 1) {
                        // Pass 2: AppBarLayout now measured -> lock exact RecyclerView/ListView topPad + card styles
                        syncSettingsHeaderAndSearch(activity, dark);
                        if (fragContent != null) {
                            styleSettingsTree(activity, fragContent, dark, canvasColor);
                        }
                        View blur = rootCoord.findViewWithTag(SETTINGS_TOP_BLUR_TAG);
                        if (blur instanceof CouiTopProgressiveBlurView) {
                            ((CouiTopProgressiveBlurView) blur).syncHeight();
                        }
                        settleStep = 2;
                        if (fragContent != null && fragContent.isLayoutRequested()) {
                            return false;
                        }
                    }
                    // Refresh incoming top progressive blur once before starting hardware-layered slide
                    View readyBlur = rootCoord.findViewWithTag(SETTINGS_TOP_BLUR_TAG);
                    if (readyBlur instanceof CouiTopProgressiveBlurView) {
                        CouiTopProgressiveBlurView bv = (CouiTopProgressiveBlurView) readyBlur;
                        bv.syncHeight();
                        bv.recordBackdrop();
                    }
                    // Ready! Incoming screen has final header, final Search pill, and final card insets.
                    waitingForCommit = false;
                    removeReadyPreDraw();
                    startSlideAnimation();
                    return true;
                }
            };
            parentHost.getViewTreeObserver().addOnPreDrawListener(readyPreDraw);

            safetyTimeoutRunnable = new Runnable() {
                @Override
                public void run() {
                    if (waitingForCommit) {
                        // Fragment never changed (e.g. cancelled pop); clean up without sticking
                        cancelImmediate();
                    }
                }
            };
            parentHost.postDelayed(safetyTimeoutRunnable, 220L);
        }

        private void removeReadyPreDraw() {
            if (readyPreDraw != null && host != null) {
                try {
                    host.getViewTreeObserver().removeOnPreDrawListener(readyPreDraw);
                } catch (Throwable ignored) {}
            }
            readyPreDraw = null;
            if (safetyTimeoutRunnable != null && host != null) {
                host.removeCallbacks(safetyTimeoutRunnable);
            }
            safetyTimeoutRunnable = null;
        }

        private void startSlideAnimation() {
            if (host == null || rootCoord == null || stageView == null || outgoingBmp == null) {
                cancelImmediate();
                return;
            }
            final int w = rootCoord.getWidth();
            final int h = rootCoord.getHeight();
            if (w <= 0 || h <= 0) {
                cancelImmediate();
                return;
            }
            final int leftMargin = rootCoord.getLeft();
            final int topMargin = rootCoord.getTop();
            final float shadowW = dpF(activity, 20f);

            sSettingsSlideAnimating = true;
            origRootLayerType = rootCoord.getLayerType();
            rootCoord.setLayerType(View.LAYER_TYPE_HARDWARE, null);

            if (isForward) {
                // FORWARD PUSH:
                //   Bottom layer: stageView (outgoing snapshot parallaxing 0 -> -22%W + darkening scrim 0 -> 10%)
                //   Top layer:    live rootCoord (sliding +100%W -> 0) + 20dp left-edge shadow strip
                int rootIdx = host.indexOfChild(rootCoord);
                host.removeView(stageView);
                FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(w, h);
                slp.leftMargin = leftMargin;
                slp.topMargin = topMargin;
                host.addView(stageView, Math.max(0, rootIdx), slp);

                edgeShadowView = new CouiSlideEdgeShadowView(activity);
                FrameLayout.LayoutParams shLp = new FrameLayout.LayoutParams(Math.round(shadowW), h);
                shLp.leftMargin = leftMargin;
                shLp.topMargin = topMargin;
                host.addView(edgeShadowView, shLp);
                edgeShadowView.bringToFront();

                rootCoord.setTranslationX(w);
                edgeShadowView.setTranslationX(w - shadowW);
                stageView.setRenderState(0f, 0f, false);
            } else {
                // BACKWARD POP:
                //   Bottom layer: live rootCoord (incoming parent parallaxing -22%W -> 0)
                //   Middle layer: scrimView (darkening scrim 10% -> 0% over parent)
                //   Top layer:    stageView (outgoing sub-page snapshot sliding 0 -> +100%W with left-edge shadow)
                scrimView = new View(activity);
                scrimView.setBackgroundColor(0xFF000000);
                scrimView.setAlpha(MAX_SCRIM_ALPHA);
                scrimView.setClickable(false);
                scrimView.setFocusable(false);
                FrameLayout.LayoutParams scLp = new FrameLayout.LayoutParams(w, h);
                scLp.leftMargin = leftMargin;
                scLp.topMargin = topMargin;
                int stageIdx = host.indexOfChild(stageView);
                host.addView(scrimView, Math.max(0, stageIdx), scLp);
                stageView.bringToFront();

                rootCoord.setTranslationX(-w * PARALLAX_FRACTION);
                stageView.setRenderState(0f, 0f, true);
            }

            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(SLIDE_DURATION_MS);
            animator.setInterpolator(COS17_SLIDE_INTERP);
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator anim) {
                    if (rootCoord == null || stageView == null) return;
                    float p = (Float) anim.getAnimatedValue();
                    if (isForward) {
                        float inX = (1f - p) * w;
                        rootCoord.setTranslationX(inX);
                        if (edgeShadowView != null) {
                            edgeShadowView.setTranslationX(inX - shadowW);
                            edgeShadowView.setAlpha(1f - p);
                        }
                        stageView.setRenderState(-w * PARALLAX_FRACTION * p, MAX_SCRIM_ALPHA * p, false);
                    } else {
                        float outX = p * w;
                        rootCoord.setTranslationX(-w * PARALLAX_FRACTION * (1f - p));
                        if (scrimView != null) {
                            scrimView.setAlpha(MAX_SCRIM_ALPHA * (1f - p));
                        }
                        stageView.setRenderState(outX, 0f, true);
                    }
                }
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    finishCleanup();
                }

                @Override
                public void onAnimationCancel(Animator animation) {
                    finishCleanup();
                }
            });
            animator.start();
        }

        void cancelImmediate() {
            waitingForCommit = false;
            removeReadyPreDraw();
            if (animator != null) {
                ValueAnimator a = animator;
                animator = null;
                a.cancel();
            }
            finishCleanup();
        }

        private void finishCleanup() {
            waitingForCommit = false;
            removeReadyPreDraw();
            animator = null;
            sSettingsSlideActive = false;
            sSettingsSlideAnimating = false;
            if (rootCoord != null) {
                rootCoord.setTranslationX(0f);
                rootCoord.setLayerType(origRootLayerType, null);
                View blur = rootCoord.findViewWithTag(SETTINGS_TOP_BLUR_TAG);
                if (blur instanceof CouiTopProgressiveBlurView) {
                    ((CouiTopProgressiveBlurView) blur).syncHeight();
                    blur.invalidate();
                }
            }
            if (host != null) {
                if (stageView != null) host.removeView(stageView);
                if (scrimView != null) host.removeView(scrimView);
                if (edgeShadowView != null) host.removeView(edgeShadowView);
            }
            stageView = null;
            scrimView = null;
            edgeShadowView = null;
            if (outgoingBmp != null) {
                if (!outgoingBmp.isRecycled()) {
                    outgoingBmp.recycle();
                }
                outgoingBmp = null;
            }
            rootCoord = null;
            host = null;
        }
    }

    /** Hardware-drawn snapshot sheet for Method 1 full-screen Settings slide (supports parallax, scrim & edge shadow). */
    private static final class CouiSlideSnapshotView extends View {
        private final Bitmap bmp;
        private final int canvasBg;
        private final float shadowW;
        private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint scrimPaint = new Paint();
        private final Paint shadowPaint = new Paint();
        private float offsetX = 0f;
        private float scrimAlpha = 0f;
        private boolean drawLeftShadow = false;
        private LinearGradient cachedShadowGrad;

        CouiSlideSnapshotView(Context ctx, Bitmap bmp, boolean isDark) {
            super(ctx);
            this.bmp = bmp;
            this.canvasBg = isDark ? 0xFF000000 : 0xFFF0F1F3;
            this.shadowW = dpF(ctx, 20f);
            setClickable(false);
            setFocusable(false);
        }

        void setRenderState(float offsetX, float scrimAlpha, boolean drawLeftShadow) {
            this.offsetX = offsetX;
            this.scrimAlpha = scrimAlpha;
            this.drawLeftShadow = drawLeftShadow;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (bmp == null || bmp.isRecycled()) return;
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (!drawLeftShadow) {
                // Backdrop (outgoing screen during forward push): fill canvas edge so parallax gap never flashes
                canvas.drawColor(canvasBg);
            }
            if (drawLeftShadow && offsetX > 0.5f && offsetX < w) {
                if (cachedShadowGrad == null) {
                    cachedShadowGrad = new LinearGradient(
                            0f, 0f, shadowW, 0f,
                            new int[]{0x00000000, 0x0B000000, 0x22000000},
                            new float[]{0f, 0.55f, 1f},
                            Shader.TileMode.CLAMP);
                    shadowPaint.setShader(cachedShadowGrad);
                }
                float fade = Math.max(0f, Math.min(1f, 1f - (offsetX / w)));
                shadowPaint.setAlpha(Math.round(255f * fade));
                int save = canvas.save();
                canvas.translate(offsetX - shadowW, 0f);
                canvas.drawRect(0f, 0f, shadowW, h, shadowPaint);
                canvas.restoreToCount(save);
            }
            canvas.drawBitmap(bmp, offsetX, 0f, bmpPaint);
            if (scrimAlpha > 0.002f) {
                scrimPaint.setColor(Color.argb(Math.round(255f * scrimAlpha), 0, 0, 0));
                canvas.drawRect(0f, 0f, w, h, scrimPaint);
            }
        }
    }

    /** Soft 20dp left-edge drop shadow attached to the sliding live screen during forward push. */
    private static final class CouiSlideEdgeShadowView extends View {
        private final Paint paint = new Paint();
        private int lastW = -1;

        CouiSlideEdgeShadowView(Context ctx) {
            super(ctx);
            setClickable(false);
            setFocusable(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (w != lastW) {
                lastW = w;
                paint.setShader(new LinearGradient(
                        0f, 0f, w, 0f,
                        new int[]{0x00000000, 0x0B000000, 0x22000000},
                        new float[]{0f, 0.55f, 1f},
                        Shader.TileMode.CLAMP));
            }
            canvas.drawRect(0f, 0f, w, h, paint);
        }
    }

    // =========================================================================
    // TASK 3 & 4: Real SurfaceView Hardware Blur + ColorOS 17 3-Piece Liquid
    //             Glass Navigation Bar + Bottom-Right Anchored Glass Flyout Menu
    // =========================================================================

    /**
     * Real-time 120fps SurfaceFlinger hardware blur over Chromium's SurfaceView(s),
     * adapted from InstaGlass VideoBlur (SurfaceControl.Builder.setEffectLayer +
     * SurfaceControl.Transaction.setBackgroundBlurRadius + setCornerRadius + setCrop).
     * Drives 4 independent floating glass regions:
     *   0 = Left Detached Circle (Back)
     *   1 = Center Floating Pill (Search, Home, Tabs)
     *   2 = Right Detached Circle (Menu)
     *   3 = Bottom-Right Anchored Glass Flyout Menu Card
     */
    static final class SurfaceViewBlurController {
        static final int SLOT_LEFT = 0;
        static final int SLOT_CENTER = 1;
        static final int SLOT_RIGHT = 2;
        static final int SLOT_FLYOUT = 3;
        static final int SLOT_ADDRESS_BAR = 4;
        static final int SLOT_EXTENSION = 5;
        static final int SLOT_CONTEXT_MENU = 6;
        static final int SLOT_LOCATION_CAPSULE = 7;
        static final int SLOT_OMNIBOX_BACKDROP = 8;
        static final int SLOT_OMNIBOX_CARD = 9;
        private static final int SLOT_COUNT = 10;

        private static volatile boolean sHiddenApiInit = false;
        private static Method M_SET_EFFECT_LAYER;
        private static Method M_SET_BLUR_RADIUS;
        private static Method M_SET_BLUR_RADIUS_PARAMS;
        private static Method M_SET_BLUR_REGIONS;
        private static Method M_SET_COLOR_TRANSFORM;
        private static Method M_SET_CORNER_RADIUS;
        private static Method M_SET_CORNER_RADIUS_EXT;
        static volatile boolean HIDDEN_API_AVAILABLE = false;

        // Clean neutral COUI frosted saturation (1.14x light / 1.16x dark) with subtle brightness balance
        private static final float[] VIBRANT_LIGHT_MATRIX = buildSatMatrix3x3(1.14f);
        private static final float[] VIBRANT_LIGHT_OFFSET = new float[]{0.04f, 0.04f, 0.04f};
        private static final float[] VIBRANT_DARK_MATRIX = buildSatMatrix3x3(1.16f);
        private static final float[] VIBRANT_DARK_OFFSET = new float[]{0.01f, 0.01f, 0.01f};
        private static final float[] IDENTITY_MATRIX = new float[]{1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f};
        private static final float[] ZERO_OFFSET = new float[]{0f, 0f, 0f};

        private static float[] buildSatMatrix3x3(float s) {
            float inv = 1.0f - s;
            float r = 0.213f * inv;
            float g = 0.715f * inv;
            float b = 0.072f * inv;
            // Column-major / row-major symmetric luminance matrix for SurfaceControl.setColorTransform
            return new float[]{
                r + s, r,     r,
                g,     g + s, g,
                b,     b,     b + s
            };
        }

        /**
         * Builds ColorOS 17's 18-float OplusBlurParam array matching com.oplus.graphics.OplusBlurParam:
         * [0]=blurType(3=QUALITY_KAWASE), [1]=tileMode(2=MIRROR), [2]=zoomFactor(1.0),
         * [3]=blendMode(5=GLOW_COLORDODGE light / 2=OVERLAY dark),
         * [4..7]=blendColor(rgba), [8..11]=mixColor(rgba), [12..15]=blurColor(rgba),
         * [16]=smoothCornerWeight(2.0), [17]=smoothCornerType(0).
         */
        private static float[] buildOplusBlurParam(boolean dark, boolean isFlyout) {
            float[] p = new float[18];
            p[0] = 3.0f; // BLUR_TYPE_QUALITY_KAWASE
            p[1] = 2.0f; // BLUR_TILE_MODE_MIRROR
            p[2] = 1.0f; // mZoomFactor
            if (!dark) {
                p[3] = 4.0f; // Soft neutral COUI frost blend (zero harsh color-dodge glare)
                // mBlendColor (RGBA)
                p[4] = 0.95f;
                p[5] = 0.96f;
                p[6] = 0.97f;
                p[7] = isFlyout ? 0.38f : 0.32f;
                // mMixColor (RGBA) — clean neutral COUI frosted glaze preserving underlying color
                p[8] = 0.96f;
                p[9] = 0.97f;
                p[10] = 0.98f;
                p[11] = isFlyout ? 0.30f : 0.22f;
            } else {
                p[3] = 2.0f; // BLUR_BLEND_MODE_OVERLAY
                p[4] = 0.18f; p[5] = 0.18f; p[6] = 0.20f; p[7] = 0.36f;
                p[8] = 0.11f; p[9] = 0.11f; p[10] = 0.13f; p[11] = isFlyout ? 0.44f : 0.36f;
            }
            p[16] = isFlyout ? 2.0f : 0.0f; // Circular corner on capsule pills (1:1 match with drawRoundRect), smooth G2 on cards
            p[17] = 0.0f; // CORNER_TYPE
            return p;
        }

        static boolean ensureHiddenApiInit() {
            if (sHiddenApiInit) return HIDDEN_API_AVAILABLE;
            synchronized (SurfaceViewBlurController.class) {
                if (sHiddenApiInit) return HIDDEN_API_AVAILABLE;
                Method mEffect = null;
                Method mBlur = null;
                Method mBlurParams = null;
                Method mBlurRegions = null;
                Method mColorTx = null;
                Method mCorner = null;
                Method mCornerExt = null;
                try {
                    mEffect = SurfaceControl.Builder.class.getDeclaredMethod("setEffectLayer");
                    mEffect.setAccessible(true);
                } catch (Throwable t) {
                    Log.w(TAG, "SurfaceControl.Builder.setEffectLayer unavailable: " + t);
                }
                try {
                    mBlur = SurfaceControl.Transaction.class.getDeclaredMethod(
                            "setBackgroundBlurRadius", SurfaceControl.class, int.class);
                    mBlur.setAccessible(true);
                } catch (Throwable t) {
                    Log.w(TAG, "SurfaceControl.Transaction.setBackgroundBlurRadius unavailable: " + t);
                }
                try {
                    mBlurParams = SurfaceControl.Transaction.class.getDeclaredMethod(
                            "setBackgroundBlurRadius", SurfaceControl.class, int.class, float[].class);
                    mBlurParams.setAccessible(true);
                } catch (Throwable ignored) {}
                try {
                    mBlurRegions = SurfaceControl.Transaction.class.getDeclaredMethod(
                            "setBlurRegions", SurfaceControl.class, float[][].class);
                    mBlurRegions.setAccessible(true);
                } catch (Throwable ignored) {}
                try {
                    mColorTx = SurfaceControl.Transaction.class.getDeclaredMethod(
                            "setColorTransform", SurfaceControl.class, float[].class, float[].class);
                    mColorTx.setAccessible(true);
                } catch (Throwable ignored) {}
                try {
                    mCorner = SurfaceControl.Transaction.class.getDeclaredMethod(
                            "setCornerRadius", SurfaceControl.class, float.class);
                    mCorner.setAccessible(true);
                } catch (Throwable t) {
                    Log.w(TAG, "SurfaceControl.Transaction.setCornerRadius unavailable: " + t);
                }
                try {
                    // ColorOS 17 public whitelist API: bypasses OplusTransactionExt default weight=1.7f squircle
                    // so capsule/circle SurfaceControl blur layers clip to a true 0.0f-weight mathematical circle!
                    mCornerExt = SurfaceControl.Transaction.class.getDeclaredMethod(
                            "setCornerRadiusExt", SurfaceControl.class, float.class, float.class);
                    mCornerExt.setAccessible(true);
                } catch (Throwable ignored) {}
                M_SET_EFFECT_LAYER = mEffect;
                M_SET_BLUR_RADIUS = mBlur;
                M_SET_BLUR_RADIUS_PARAMS = mBlurParams;
                M_SET_BLUR_REGIONS = mBlurRegions;
                M_SET_COLOR_TRANSFORM = mColorTx;
                M_SET_CORNER_RADIUS = mCorner;
                M_SET_CORNER_RADIUS_EXT = mCornerExt;
                HIDDEN_API_AVAILABLE = (mEffect != null && mBlur != null && mCorner != null);
                sHiddenApiInit = true;
                Log.i(TAG, "SurfaceViewBlurController hiddenApi=" + HIDDEN_API_AVAILABLE
                        + " oplusBlurParam=" + (mBlurParams != null)
                        + " blurRegions=" + (mBlurRegions != null)
                        + " cornerRadiusExt=" + (mCornerExt != null)
                        + " colorTransform=" + (mColorTx != null));
            }
            return HIDDEN_API_AVAILABLE;
        }

        // 4 contiguous progressive bands keep total simultaneous blur layers <= 7-8 (under ColorOS
        // SurfaceFlinger's per-frame blur cap so nav bar + flyout + progressive top bar ALL blur simultaneously!).
        private static final int PROG_BANDS = 3;

        private static final class SlotLayer {
            final SurfaceControl parent;
            final SurfaceControl child;
            final Rect crop = new Rect();
            float cornerRadius = -1f;
            int blurRadius = -1;
            float alpha = -1f;
            int rawTop = Integer.MIN_VALUE;
            int rawBottom = Integer.MIN_VALUE;
            boolean darkApplied = false;
            boolean visible = false;
            SurfaceControl[] progBands;
            int[] progTop;
            int[] progBot;
            int[] progRad;
            boolean[] progVis;
            float progAlpha = -1f;
            int progLeft = Integer.MIN_VALUE;
            int progRight = Integer.MIN_VALUE;

            SlotLayer(SurfaceControl parent, SurfaceControl child) {
                this.parent = parent;
                this.child = child;
            }
        }

        private static float computeEffectiveAlpha(View v) {
            float a = 1f;
            View cur = v;
            while (cur != null) {
                a *= cur.getAlpha();
                if (a <= 0.005f) return 0f;
                ViewParent p = cur.getParent();
                cur = (p instanceof View) ? (View) p : null;
            }
            return Math.max(0f, Math.min(1f, a));
        }

        private final Activity activity;
        private final View hostView;
        private final View[] slotViews = new View[SLOT_COUNT];
        // cornerDp: > 0f = fixed dp radius; == 0f = auto capsule/circle (height*0.5f); < 0f = 0px square full-bleed
        private final float[] slotCornerDp = new float[SLOT_COUNT];
        private final int[] slotBlurDp = new int[SLOT_COUNT];
        private final WeakHashMap<SurfaceView, SlotLayer[]> surfaceLayers = new WeakHashMap<>();
        private final List<SurfaceView> scratchSurfaces = new ArrayList<>();
        private final int[] svLoc = new int[2];
        private final int[] vLoc = new int[2];
        private final Rect tmpCrop = new Rect();
        private final float[] svScale = new float[2];
        private final float[] vScale = new float[2];
        private long lastTreeScanMs = 0L;
        private SurfaceView cachedPrimarySv = null;
        private int initialBlurContentOffPx = 0;
        private boolean failed = false;
        private boolean hasActiveBlur = false;
        private boolean blurSuppressed = false;
        private boolean suppressDirty = false;
        private boolean darkMode = false;
        private boolean oplusParamsFailed = false;
        private boolean colorTxFailed = false;
        private boolean loggedFirstActive = false;

        SurfaceViewBlurController(Activity activity, View hostView) {
            this.activity = activity;
            this.hostView = hostView;
            this.darkMode = isDarkMode(activity);
        }

        void setDarkMode(boolean dark) {
            this.darkMode = dark;
        }

        void setInitialBlurContentOffsetPx(int offPx) {
            this.initialBlurContentOffPx = Math.max(0, offPx);
        }

        SurfaceView getPrimarySurfaceView() {
            return cachedPrimarySv;
        }

        void setSlot(int slot, View view, float cornerDp, int blurDp) {
            if (slot < 0 || slot >= SLOT_COUNT) return;
            slotViews[slot] = view;
            slotCornerDp[slot] = cornerDp;
            slotBlurDp[slot] = blurDp;
        }

        View getSlotView(int slot) {
            if (slot < 0 || slot >= SLOT_COUNT) return null;
            return slotViews[slot];
        }

        void setBlurSuppressed(boolean suppressed) {
            if (this.blurSuppressed != suppressed) {
                this.blurSuppressed = suppressed;
                this.suppressDirty = true;
            }
        }

        boolean isBlurActive() {
            return sHiddenApiInit && HIDDEN_API_AVAILABLE && !failed && !blurSuppressed && hasActiveBlur;
        }

        void update() {
            if (failed || Build.VERSION.SDK_INT < 31) return;
            if (blurSuppressed && !sHiddenApiInit) return;
            if (!ensureHiddenApiInit()) return;
            try {
                updateInternal();
            } catch (Throwable t) {
                failed = true;
                hasActiveBlur = false;
                Log.w(TAG, "SurfaceViewBlurController failed, disabling", t);
                releaseAll();
            }
        }

        private void collectSurfaceViews(View v, List<SurfaceView> out) {
            if (v == null || v.getVisibility() != View.VISIBLE) return;
            if (v instanceof SurfaceView) {
                out.add((SurfaceView) v);
                return;
            }
            if (v instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) v;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    collectSurfaceViews(vg.getChildAt(i), out);
                }
            }
        }

        private void computeScale(View v, float[] outScale) {
            float sx = 1f;
            float sy = 1f;
            View cur = v;
            while (cur != null) {
                sx *= cur.getScaleX();
                sy *= cur.getScaleY();
                ViewParent p = cur.getParent();
                cur = (p instanceof View) ? (View) p : null;
            }
            outScale[0] = (sx > 0.01f) ? sx : 1f;
            outScale[1] = (sy > 0.01f) ? sy : 1f;
        }

        private SurfaceControl createNamedEffectLayer(SurfaceControl parent, String name) throws Exception {
            SurfaceControl.Builder b = new SurfaceControl.Builder()
                    .setName(name)
                    .setParent(parent);
            M_SET_EFFECT_LAYER.invoke(b);
            return b.build();
        }

        private SurfaceControl createEffectLayer(SurfaceControl parent, int slot) throws Exception {
            return createNamedEffectLayer(parent, "coui-glass-blur-" + slot);
        }

        private void releaseSurfaceControlSafe(SurfaceControl sc) {
            if (sc == null) return;
            try {
                new SurfaceControl.Transaction().reparent(sc, null).apply();
            } catch (Throwable ignored) {}
            try {
                sc.release();
            } catch (Throwable ignored) {}
        }

        private void releaseSlotLayer(SlotLayer sl) {
            if (sl == null) return;
            releaseSurfaceControlSafe(sl.child);
            if (sl.progBands != null) {
                for (int i = 0; i < sl.progBands.length; i++) {
                    releaseSurfaceControlSafe(sl.progBands[i]);
                    sl.progBands[i] = null;
                }
            }
        }

        private SurfaceControl.Transaction hideSlotLayer(SlotLayer sl, SurfaceControl.Transaction tx) throws Exception {
            if (sl == null) return tx;
            if (sl.visible || sl.blurRadius != 0) {
                if (tx == null) tx = new SurfaceControl.Transaction();
                M_SET_BLUR_RADIUS.invoke(tx, sl.child, 0);
                tx.setVisibility(sl.child, false);
                sl.visible = false;
                sl.blurRadius = 0;
            }
            if (sl.progBands != null) {
                for (int i = 0; i < sl.progBands.length; i++) {
                    SurfaceControl bsc = sl.progBands[i];
                    if (bsc != null && (sl.progVis[i] || sl.progRad[i] != 0)) {
                        if (tx == null) tx = new SurfaceControl.Transaction();
                        M_SET_BLUR_RADIUS.invoke(tx, bsc, 0);
                        tx.setVisibility(bsc, false);
                        sl.progVis[i] = false;
                        sl.progRad[i] = 0;
                    }
                }
            }
            return tx;
        }

        void releaseAll() {
            for (SlotLayer[] arr : surfaceLayers.values()) {
                if (arr != null) {
                    for (SlotLayer sl : arr) releaseSlotLayer(sl);
                }
            }
            surfaceLayers.clear();
            hasActiveBlur = false;
        }

        private void updateInternal() throws Exception {
            Window w = activity.getWindow();
            if (w == null) return;
            android.view.AttachedSurfaceControl rootSc = hostView.getRootSurfaceControl();
            if (rootSc == null) return;

            // Round 14: Fast O(1) suppression path during video playback, fullscreen, or Tab Switcher.
            // Immediately clears backgroundBlurRadius=0 and hides all SurfaceControl blur layers so
            // SurfaceFlinger drops out of 60fps RenderEngine GPU Gaussian blur into zero-GPU HWC overlay!
            if (blurSuppressed) {
                if (!suppressDirty && !hasActiveBlur) {
                    return;
                }
                SurfaceControl.Transaction hideTx = null;
                for (SlotLayer[] arr : surfaceLayers.values()) {
                    if (arr == null) continue;
                    for (int slot = 0; slot < SLOT_COUNT; slot++) {
                        hideTx = hideSlotLayer(arr[slot], hideTx);
                    }
                }
                if (hideTx != null) {
                    rootSc.applyTransactionOnDraw(hideTx);
                }
                suppressDirty = false;
                if (hasActiveBlur) {
                    hasActiveBlur = false;
                    for (View v : slotViews) {
                        if (v != null) v.invalidate();
                    }
                }
                return;
            }
            suppressDirty = false;

            long nowMs = SystemClock.uptimeMillis();
            boolean primaryHealthy = (cachedPrimarySv != null
                    && cachedPrimarySv.isAttachedToWindow()
                    && cachedPrimarySv.isShown()
                    && cachedPrimarySv.getWidth() > 0
                    && cachedPrimarySv.getHeight() > 0);
            long scanIntervalMs = primaryHealthy ? 2000L : 500L;
            boolean needScan = scratchSurfaces.isEmpty() || (nowMs - lastTreeScanMs >= scanIntervalMs);
            if (!needScan) {
                for (int i = 0; i < scratchSurfaces.size(); i++) {
                    SurfaceView sv = scratchSurfaces.get(i);
                    if (!sv.isAttachedToWindow() || sv.getVisibility() != View.VISIBLE) {
                        needScan = true;
                        break;
                    }
                }
            }
            if (needScan) {
                lastTreeScanMs = nowMs;
                scratchSurfaces.clear();
                collectSurfaceViews(w.getDecorView(), scratchSurfaces);

                // Clean up stale SurfaceViews no longer in the tree
                Iterator<Map.Entry<SurfaceView, SlotLayer[]>> it = surfaceLayers.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<SurfaceView, SlotLayer[]> e = it.next();
                    if (!scratchSurfaces.contains(e.getKey())) {
                        for (SlotLayer sl : e.getValue()) releaseSlotLayer(sl);
                        it.remove();
                    }
                }
            }

            // Round 14: Select strictly ONE primary active SurfaceView (largest valid area; topmost wins ties).
            // Prevents double-stacking coui-glass-blur-0..4 across 2 Chromium SurfaceViews (6+ GPU blur passes!).
            SurfaceView primarySv = null;
            SurfaceControl primaryParentSc = null;
            long bestArea = -1L;
            for (int si = 0; si < scratchSurfaces.size(); si++) {
                SurfaceView sv = scratchSurfaces.get(si);
                SurfaceControl parentSc = sv.getSurfaceControl();
                if (parentSc != null && parentSc.isValid()
                        && sv.isShown() && sv.getWidth() > 0 && sv.getHeight() > 0
                        && sv.getRootSurfaceControl() == rootSc) {
                    long area = (long) sv.getWidth() * (long) sv.getHeight();
                    if (area >= bestArea) {
                        bestArea = area;
                        primarySv = sv;
                        primaryParentSc = parentSc;
                    }
                }
            }
            cachedPrimarySv = primarySv;

            // Allocate SurfaceControl.Transaction LAZILY only when a layer actually changes (ZERO steady-scroll JNI allocs!)
            SurfaceControl.Transaction tx = null;
            SurfaceControl.Transaction extCtxTx = null;
            android.view.AttachedSurfaceControl extCtxRootSc = null;
            final Rect tmpClip = new Rect();
            boolean anyActive = false;

            // Hide any blur layers belonging to non-primary or invalid SurfaceViews
            for (Map.Entry<SurfaceView, SlotLayer[]> e : surfaceLayers.entrySet()) {
                if (e.getKey() == primarySv) continue;
                SlotLayer[] arr = e.getValue();
                if (arr != null) {
                    for (int slot = 0; slot < SLOT_COUNT; slot++) {
                        tx = hideSlotLayer(arr[slot], tx);
                    }
                }
            }

            if (primarySv != null && primaryParentSc != null) {
                SlotLayer[] arr = surfaceLayers.get(primarySv);
                if (arr == null) {
                    arr = new SlotLayer[SLOT_COUNT];
                    surfaceLayers.put(primarySv, arr);
                }

                primarySv.getLocationOnScreen(svLoc);
                computeScale(primarySv, svScale);

                for (int slot = 0; slot < SLOT_COUNT; slot++) {
                    View target = slotViews[slot];
                    SlotLayer sl = arr[slot];

                    float effAlpha = computeEffectiveAlpha(target);
                    // Over the full-page search blur these glass shapes need no blur of their own. SurfaceFlinger on
                    // MagicOS blurs at most five layers and drops the lowest one, the page's, when there are more.
                    boolean coveredByBackdrop = slotViews[SLOT_OMNIBOX_BACKDROP] != null
                            && (slot == SLOT_LEFT || slot == SLOT_CENTER || slot == SLOT_RIGHT
                                    || slot == SLOT_EXTENSION || slot == SLOT_LOCATION_CAPSULE);
                    boolean targetVisible = (!coveredByBackdrop && target != null && target.isShown()
                            && effAlpha > 0.03f
                            && target.getWidth() > 0 && target.getHeight() > 0);
                    if (!targetVisible) {
                        tx = hideSlotLayer(sl, tx);
                        continue;
                    }

                    target.getLocationOnScreen(vLoc);
                    computeScale(target, vScale);
                    float tw = target.getWidth() * vScale[0];
                    float th = target.getHeight() * vScale[1];
                    if (slot == SLOT_OMNIBOX_CARD && target instanceof ViewGroup) {
                        int cardBot = computeOmniboxDropdownContentBottom((ViewGroup) target);
                        if (cardBot <= dp(activity, 12)) {
                            if (sl != null && (sl.visible || sl.blurRadius != 0)) {
                                if (tx == null) tx = new SurfaceControl.Transaction();
                                M_SET_BLUR_RADIUS.invoke(tx, sl.child, 0);
                                tx.setVisibility(sl.child, false);
                                sl.visible = false;
                                sl.blurRadius = 0;
                            }
                            continue;
                        }
                        th = Math.min(th, cardBot * vScale[1]);
                    }
                    int left = Math.round((vLoc[0] - svLoc[0]) / svScale[0]);
                    int top = Math.round((vLoc[1] - svLoc[1]) / svScale[1]);
                    int right = Math.round((vLoc[0] + tw - svLoc[0]) / svScale[0]);
                    int bottom = Math.round((vLoc[1] + th - svLoc[1]) / svScale[1]);
                    // Honor target clipBounds (e.g. Page Info top-slide emergence below address bar) so blur never peeks above clip!
                    if (target.getClipBounds(tmpClip)) {
                        int cl = Math.round((vLoc[0] + tmpClip.left * vScale[0] - svLoc[0]) / svScale[0]);
                        int ct = Math.round((vLoc[1] + tmpClip.top * vScale[1] - svLoc[1]) / svScale[1]);
                        int cr = Math.round((vLoc[0] + tmpClip.right * vScale[0] - svLoc[0]) / svScale[0]);
                        int cb = Math.round((vLoc[1] + tmpClip.bottom * vScale[1] - svLoc[1]) / svScale[1]);
                        left = Math.max(left, cl);
                        top = Math.max(top, ct);
                        right = Math.min(right, cr);
                        bottom = Math.min(bottom, cb);
                    }
                    int rawTopPx = top;
                    int rawBottomPx = bottom;
                    boolean isCapsuleSlot = (slot == SLOT_LEFT || slot == SLOT_CENTER
                            || slot == SLOT_RIGHT || slot == SLOT_EXTENSION
                            || slot == SLOT_LOCATION_CAPSULE);
                    // Inset circular/capsule slots by 2px inward so zero blur halo ever leaks past the 1px hairline border!
                    if (isCapsuleSlot && (right - left) > 8 && (bottom - top) > 8) {
                        left += 2;
                        top += 2;
                        right -= 2;
                        bottom -= 2;
                    }
                    if (slot == SLOT_ADDRESS_BAR || slot == SLOT_OMNIBOX_BACKDROP) {
                        left = Math.max(0, left);
                        top = Math.max(0, top);
                        right = Math.min(primarySv.getWidth(), right);
                        bottom = Math.min(primarySv.getHeight(), bottom);
                    }
                    tmpCrop.set(left, top, right, bottom);

                    boolean overlaps = tmpCrop.width() > 0 && tmpCrop.height() > 0
                            && tmpCrop.intersects(0, 0, primarySv.getWidth(), primarySv.getHeight());
                    if (!overlaps) {
                        tx = hideSlotLayer(sl, tx);
                        continue;
                    }

                    if (sl == null || sl.parent != primaryParentSc) {
                        if (sl != null) releaseSlotLayer(sl);
                        sl = new SlotLayer(primaryParentSc, createEffectLayer(primaryParentSc, slot));
                        arr[slot] = sl;
                    }

                    float scaledCorner;
                    if (slotCornerDp[slot] < 0f) {
                        scaledCorner = 0f; // Full-bleed edge-to-edge strip (ZERO corner leaks!)
                    } else if (slotCornerDp[slot] > 0f) {
                        scaledCorner = (dpF(activity, slotCornerDp[slot]) * Math.min(vScale[0], vScale[1])) / svScale[1];
                    } else {
                        // Exact mathematical circle / full-capsule corner radius matched to inset tmpCrop
                        scaledCorner = Math.min(tmpCrop.width(), tmpCrop.height()) * 0.5f;
                    }
                    int blurPx = dp(activity, slotBlurDp[slot] > 0 ? slotBlurDp[slot] : 14);

                    if (slot == SLOT_ADDRESS_BAR) {
                        // 3 top-anchored nested EffectLayer bands (<= 7 total SF blur layers even with flyout open!):
                        // Every band starts at the exact top edge (y=0 / rawTopPx, or initialBlurContentOffPx during
                        // initial-blur handoff) and terminates at 100% / 87% / 72% (hidden behind capsule), eliminating
                        // ALL horizontal status-bar cutoff seams while compounding Kawase blur smoothly from 7px -> 33px!
                        if (sl.visible || sl.blurRadius != 0) {
                            if (tx == null) tx = new SurfaceControl.Transaction();
                            M_SET_BLUR_RADIUS.invoke(tx, sl.child, 0);
                            tx.setVisibility(sl.child, false);
                            sl.visible = false;
                            sl.blurRadius = 0;
                        }
                        if (sl.progBands == null) {
                            sl.progBands = new SurfaceControl[PROG_BANDS];
                            sl.progTop = new int[PROG_BANDS];
                            sl.progBot = new int[PROG_BANDS];
                            sl.progRad = new int[PROG_BANDS];
                            sl.progVis = new boolean[PROG_BANDS];
                        }
                        int svH = primarySv.getHeight();
                        float totalH = Math.max(1f, (float) (rawBottomPx - rawTopPx));
                        boolean lrChanged = (sl.progLeft != left || sl.progRight != right);
                        boolean alphaChanged = Math.abs(sl.progAlpha - effAlpha) > 0.015f;
                        int liveStartY = Math.max(Math.max(0, rawTopPx), initialBlurContentOffPx);
                        // Nested bottom stops: b0 covers full header (bottom apron 7px), b1 ends at capsule bottom
                        // (+18px stacked = ~19px), b2 ends inside capsule body (+27px stacked = ~33px across entire status bar!)
                        final float[] progEndStops = {1.00f, 0.87f, 0.72f};
                        final float[] progWeights = {0.17f, 0.44f, 0.64f};
                        for (int bi = 0; bi < PROG_BANDS; bi++) {
                            int bt = liveStartY;
                            int bb = Math.min(svH, rawTopPx + Math.round(totalH * progEndStops[bi]));
                            float bw = (bi < progWeights.length) ? progWeights[bi] : 0.17f;
                            int wantRad = (bb > bt && right > left)
                                    ? Math.max(2, Math.round(blurPx * bw * effAlpha)) : 0;
                            boolean wantVis = (wantRad > 0 && bb > bt && right > left);
                            SurfaceControl bsc = sl.progBands[bi];
                            if (!wantVis) {
                                if (bsc != null && (sl.progVis[bi] || sl.progRad[bi] != 0)) {
                                    if (tx == null) tx = new SurfaceControl.Transaction();
                                    M_SET_BLUR_RADIUS.invoke(tx, bsc, 0);
                                    tx.setVisibility(bsc, false);
                                    sl.progVis[bi] = false;
                                    sl.progRad[bi] = 0;
                                }
                                continue;
                            }
                            if (bsc == null) {
                                bsc = createNamedEffectLayer(primaryParentSc, "coui-glass-blur-" + slot + "-b" + bi);
                                sl.progBands[bi] = bsc;
                            }
                            if (!sl.progVis[bi] || lrChanged || alphaChanged || sl.progTop[bi] != bt
                                    || sl.progBot[bi] != bb || sl.progRad[bi] != wantRad) {
                                if (tx == null) tx = new SurfaceControl.Transaction();
                                tmpCrop.set(left, bt, right, bb);
                                tx.setCrop(bsc, tmpCrop);
                                tx.setLayer(bsc, 2 + bi);
                                tx.setAlpha(bsc, effAlpha);
                                M_SET_CORNER_RADIUS.invoke(tx, bsc, 0f);
                                M_SET_BLUR_RADIUS.invoke(tx, bsc, wantRad);
                                tx.setVisibility(bsc, true);
                                sl.progTop[bi] = bt;
                                sl.progBot[bi] = bb;
                                sl.progRad[bi] = wantRad;
                                sl.progVis[bi] = true;
                            }
                        }
                        sl.progLeft = left;
                        sl.progRight = right;
                        sl.progAlpha = effAlpha;
                        anyActive = true;
                        continue;
                    }

                    int effBlurPx = Math.max(1, Math.round(blurPx * effAlpha));
                    boolean isExtCtxSlot = (slot == SLOT_CONTEXT_MENU
                            && target.getWindowToken() != null
                            && target.getWindowToken() != hostView.getWindowToken());
                    if (!sl.visible || !tmpCrop.equals(sl.crop)
                            || Math.abs(scaledCorner - sl.cornerRadius) > 0.5f
                            || effBlurPx != sl.blurRadius
                            || Math.abs(effAlpha - sl.alpha) > 0.015f
                            || sl.darkApplied != darkMode) {
                        SurfaceControl.Transaction useTx;
                        if (isExtCtxSlot) {
                            if (extCtxTx == null) extCtxTx = new SurfaceControl.Transaction();
                            useTx = extCtxTx;
                            extCtxRootSc = target.getRootSurfaceControl();
                        } else {
                            if (tx == null) tx = new SurfaceControl.Transaction();
                            useTx = tx;
                        }
                        useTx.setCrop(sl.child, tmpCrop);
                        int layerZ;
                        if (slot == SLOT_OMNIBOX_BACKDROP) layerZ = 1;
                        else if (slot == SLOT_LEFT || slot == SLOT_CENTER || slot == SLOT_RIGHT || slot == SLOT_EXTENSION) layerZ = 6 + (slot == SLOT_EXTENSION ? 3 : slot);
                        else if (slot == SLOT_LOCATION_CAPSULE) layerZ = 10;
                        else layerZ = 11 + (slot % 3); // Flyout, ContextMenu, OmniboxCard highest priority!
                        useTx.setLayer(sl.child, layerZ);
                        useTx.setAlpha(sl.child, effAlpha);
                        // On ColorOS 17, standard setCornerRadius(sc, r) injects default smoothCornerWeight=1.7f
                        // (G2 squircle), protruding ~11px outside circular height/2f capsule corners!
                        // Use setCornerRadiusExt(sc, r, 0.0f) on circular/capsule slots so SurfaceFlinger clips
                        // to a true mathematical circle (weight=0.0f) matching drawRoundRect with 0 px bleed!
                        if ((isCapsuleSlot || slot == SLOT_CONTEXT_MENU) && M_SET_CORNER_RADIUS_EXT != null) {
                            M_SET_CORNER_RADIUS_EXT.invoke(useTx, sl.child, scaledCorner, 0.0f);
                        } else {
                            M_SET_CORNER_RADIUS.invoke(useTx, sl.child, scaledCorner);
                        }
                        {
                            boolean appliedCustomized = false;
                            // IMPORTANT (Sprint 17 §5.1): OplusBlurParams's smooth-corner Kawase shader caps large
                            // circular corner radii into rounded-square bounds + paints mBlendColor across the corners,
                            // causing visible square blur bleed around circular navmenu buttons or frame-0 dark box on
                            // cross-window dialogs! Use standard AOSP 2-arg setBackgroundBlurRadius on capsule/circle,
                            // backdrop, and cross-window context/PageInfo slots so SurfaceFlinger blurs cleanly!
                            if (!isCapsuleSlot && M_SET_BLUR_RADIUS_PARAMS != null && !oplusParamsFailed
                                    && slot != SLOT_OMNIBOX_BACKDROP && slot != SLOT_CONTEXT_MENU) {
                                try {
                                    float[] bp = buildOplusBlurParam(darkMode,
                                            slot == SLOT_FLYOUT || slot == SLOT_OMNIBOX_CARD);
                                    M_SET_BLUR_RADIUS_PARAMS.invoke(useTx, sl.child, effBlurPx, bp);
                                    appliedCustomized = true;
                                } catch (Throwable t) {
                                    oplusParamsFailed = true;
                                    Log.w(TAG, "OplusBlurParam surface blur fallback", t);
                                }
                            }
                            if (!appliedCustomized) {
                                M_SET_BLUR_RADIUS.invoke(useTx, sl.child, effBlurPx);
                            }
                            if (!isCapsuleSlot && M_SET_COLOR_TRANSFORM != null && !colorTxFailed
                                    && slot != SLOT_OMNIBOX_BACKDROP && slot != SLOT_CONTEXT_MENU) {
                                try {
                                    M_SET_COLOR_TRANSFORM.invoke(useTx, sl.child,
                                            darkMode ? VIBRANT_DARK_MATRIX : VIBRANT_LIGHT_MATRIX,
                                            darkMode ? VIBRANT_DARK_OFFSET : VIBRANT_LIGHT_OFFSET);
                                } catch (Throwable t) {
                                    colorTxFailed = true;
                                    Log.w(TAG, "SurfaceControl.setColorTransform fallback", t);
                                }
                            }
                        }
                        useTx.setVisibility(sl.child, true);
                        sl.crop.set(tmpCrop);
                        sl.rawTop = rawTopPx;
                        sl.rawBottom = rawBottomPx;
                        sl.cornerRadius = scaledCorner;
                        sl.blurRadius = effBlurPx;
                        sl.alpha = effAlpha;
                        sl.darkApplied = darkMode;
                        sl.visible = true;
                    }
                    anyActive = true;
                }
            }

            if (extCtxTx != null) {
                if (extCtxRootSc != null) {
                    extCtxRootSc.applyTransactionOnDraw(extCtxTx);
                } else {
                    extCtxTx.apply();
                }
            }
            if (tx != null) {
                rootSc.applyTransactionOnDraw(tx);
                // Ensure ViewRootImpl commits the frame-locked SurfaceControl transaction on THIS VSync
                // even when only an overlay/toolbar sibling moved (zero layer delay, zero idle redraws!).
                hostView.invalidate();
            }

            boolean prevActive = hasActiveBlur;
            hasActiveBlur = anyActive;
            if (anyActive && !loggedFirstActive) {
                loggedFirstActive = true;
                Log.i(TAG, "SurfaceViewBlurController ACTIVE (primary 1/" + scratchSurfaces.size() + " SurfaceView)");
            }
            if (prevActive != hasActiveBlur) {
                for (View v : slotViews) {
                    if (v != null) v.invalidate();
                }
            }
        }
    }

    /**
     * Bridges external dialog surfaces (such as CouiContextMenuEnhancer's Image Long-Press
     * ContextMenuDialog) into the active ChromeTabbedActivity's SurfaceViewBlurController.
     */
    static boolean setContextMenuBlurTarget(View card, float cornerDp, int blurDp) {
        if (card == null || !SurfaceViewBlurController.ensureHiddenApiInit()) return false;
        CouiLiquidGlassNavBar nav = resolveActiveNavBar(null);
        if (nav == null || nav.blurController == null || nav.isInViewBackdropMode()) return false;
        nav.blurController.setSlot(SurfaceViewBlurController.SLOT_CONTEXT_MENU, card, cornerDp, blurDp);
        nav.blurController.setBlurSuppressed(false);
        nav.blurController.update();
        return true;
    }

    static void updateContextMenuBlur() {
        CouiLiquidGlassNavBar nav = resolveActiveNavBar(null);
        if (nav != null && nav.blurController != null) {
            nav.blurController.update();
        }
    }

    static void clearContextMenuBlurTarget(View card) {
        CouiLiquidGlassNavBar nav = resolveActiveNavBar(null);
        if (nav != null && nav.blurController != null) {
            if (card == null || nav.blurController.getSlotView(SurfaceViewBlurController.SLOT_CONTEXT_MENU) == card) {
                nav.blurController.setSlot(SurfaceViewBlurController.SLOT_CONTEXT_MENU, null, 0f, 0);
                nav.blurController.update();
            }
        }
    }

    /** Resolves Chromium 159's TabModelSelector (Lqbg) from ChromeTabbedActivity (Ltg2.K0 -> Lfka.s). */
    private static Object resolveTabModelSelector(Activity activity) {
        if (activity == null) return null;
        try {
            Field fK0 = findFieldHierarchy(activity.getClass(), "K0");
            if (fK0 != null) {
                Object fka = fK0.get(activity);
                if (fka != null) {
                    Field fs = findFieldHierarchy(fka.getClass(), "s");
                    if (fs != null) {
                        Object sel = fs.get(fka);
                        if (sel != null) return sel;
                    }
                }
            }
        } catch (Throwable ignored) {}
        try {
            Object tcm = (sTabContentManagerRef != null) ? sTabContentManagerRef.get() : null;
            if (tcm != null) {
                Field fi = findFieldHierarchy(tcm.getClass(), "i");
                Object plg = (fi != null) ? fi.get(tcm) : null;
                if (plg != null) {
                    int winIdx = 0;
                    try {
                        Method mg = plg.getClass().getDeclaredMethod("g", Activity.class);
                        mg.setAccessible(true);
                        Object idxObj = mg.invoke(plg, activity);
                        if (idxObj instanceof Integer && ((Integer) idxObj).intValue() >= 0) {
                            winIdx = ((Integer) idxObj).intValue();
                        }
                    } catch (Throwable ignored) {}
                    Method mj = plg.getClass().getDeclaredMethod("j", int.class);
                    mj.setAccessible(true);
                    return mj.invoke(plg, winIdx);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** Returns the active TabModel's open tab count (or -1 if unavailable). */
    static int getOpenTabCount(Activity activity) {
        try {
            Object selector = resolveTabModelSelector(activity);
            if (selector == null) return -1;
            Method ml = selector.getClass().getMethod("l", boolean.class);
            Object incogModel = ml.invoke(selector, Boolean.TRUE);
            Object normalModel = ml.invoke(selector, Boolean.FALSE);
            boolean incogActive = isTabModelActive(incogModel);
            Object target = incogActive ? incogModel : normalModel;
            if (target == null) return -1;
            Method mCount = target.getClass().getMethod("getCount");
            Object res = mCount.invoke(target);
            return (res instanceof Integer) ? ((Integer) res).intValue() : -1;
        } catch (Throwable t) {
            Log.w(TAG, "getOpenTabCount fallback", t);
            return -1;
        }
    }

    private static boolean isTabModelActive(Object tabModel) {
        if (tabModel == null) return false;
        try {
            Method m = tabModel.getClass().getMethod("isActiveModel");
            return Boolean.TRUE.equals(m.invoke(tabModel));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean closeTabModelAllTabs(ClassLoader cl, Object tabModel, boolean allowUndo) {
        if (tabModel == null) return false;
        try {
            Method mCount = tabModel.getClass().getMethod("getCount");
            int cnt = ((Integer) mCount.invoke(tabModel)).intValue();
            if (cnt <= 0) return true;
            Object remover = tabModel.getClass().getMethod("F1").invoke(tabModel);
            if (remover == null) return false;
            Class<?> zpfCls = Class.forName("bqf", false, cl);
            Object builder = zpfCls.getMethod("a").invoke(null); // TabClosureParams.forCloseAllTabs()
            if (builder == null) return false;
            Field ff = findFieldHierarchy(builder.getClass(), "f");
            if (ff != null) ff.setBoolean(builder, allowUndo);
            Field fg = findFieldHierarchy(builder.getClass(), "g");
            if (fg != null) fg.setBoolean(builder, false);
            Field fi = findFieldHierarchy(builder.getClass(), "i");
            if (fi != null) fi.setInt(builder, 5);
            Object params = builder.getClass().getMethod("a").invoke(builder);
            Method mh = remover.getClass().getMethod("h", zpfCls);
            mh.invoke(remover, params);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "closeTabModelAllTabs err", t);
            return false;
        }
    }

    /**
     * Closes all open tabs in the active TabModel natively via Chromium 159's TabRemover
     * (without triggering Chromium's duplicate Material confirmation dialog).
     * Preserves native Undo snackbar (styled by our Sonner COUI pill toast) for regular tabs.
     */
    static boolean closeAllTabsNatively(Activity activity) {
        if (activity == null) return false;
        try {
            Object selector = resolveTabModelSelector(activity);
            if (selector == null) return false;
            ClassLoader cl = activity.getClassLoader();
            Method ml = selector.getClass().getMethod("l", boolean.class);
            Object incogModel = ml.invoke(selector, Boolean.TRUE);
            Object normalModel = ml.invoke(selector, Boolean.FALSE);
            boolean incogActive = isTabModelActive(incogModel);
            if (incogActive) {
                boolean ok = closeTabModelAllTabs(cl, incogModel, false);
                Log.i(TAG, "closeAllTabsNatively (incognito) ok=" + ok);
                return ok;
            } else {
                boolean ok = closeTabModelAllTabs(cl, normalModel, true);
                Log.i(TAG, "closeAllTabsNatively (regular) ok=" + ok);
                return ok;
            }
        } catch (Throwable t) {
            Log.w(TAG, "closeAllTabsNatively failed", t);
            return false;
        }
    }

    /**
     * Dispatches any Chromium menu item ID natively via ChromeTabbedActivity.R2(int, boolean, Bundle, Lpo9).
     */
    static boolean dispatchChromiumMenuAction(Activity activity, int menuId) {
        if (activity == null) return false;
        try {
            Class<?> cls = activity.getClass();
            while (cls != null && cls != Activity.class) {
                for (Method m : cls.getDeclaredMethods()) {
                    if ("M2".equals(m.getName())) {
                        Class<?>[] p = m.getParameterTypes();
                        if (p.length == 4 && p[0] == int.class && p[1] == boolean.class
                                && p[2] == Bundle.class) {
                            m.setAccessible(true);
                            Object res = m.invoke(activity, menuId, Boolean.TRUE, null, null);
                            return (res instanceof Boolean) ? (Boolean) res : true;
                        }
                    }
                }
                cls = cls.getSuperclass();
            }
        } catch (Throwable t) {
            Log.w(TAG, "dispatchChromiumMenuAction failed for id=0x" + Integer.toHexString(menuId), t);
        }
        return false;
    }

    /**
     * 1:1 ColorOS 17 Gallery 3-Piece Floating Liquid Glass Bottom Navigation Bar:
     * - Left Detached Glass Circle (56x56dp): Back
     * - Center Floating Frosted Glass Pill (height=56dp, 12dp side gaps):
     *   3 items only (Search, Home, Tabs) — selected item renders as filled solid black icon + bold label
     *   with ZERO permanent blob at rest; transient frosted glass lens appears strictly while pressing/sliding.
     * - Right Detached Glass Circle (58x58dp): Menu (tap opens bottom-right anchored ColorOS 17 Glass Flyout Menu;
     *   hold + small swipe-up reveals matching 58x58dp Liquid Glass floating Extensions circle).
     */
    public static final class CouiLiquidGlassNavBar extends FrameLayout {
        private static final String[] CENTER_LABELS = {"Search", "Home", "Tabs"};
        private static final int CENTER_ITEM_COUNT = 3;

        private static final int ACTION_BACK = 0;
        private static final int ACTION_SEARCH = 1;
        private static final int ACTION_HOME = 2;
        private static final int ACTION_TABS = 3;
        private static final int ACTION_MENU = 4;
        private static final int ACTION_EXTENSIONS = 5;
        private static final int ACTION_CLOSE_ALL_TABS = 6;

        private final Activity activity;
        private final SurfaceViewBlurController blurController;
        private final AddressBarInitialBlurEngine initialBlurEngine = new AddressBarInitialBlurEngine();
        private boolean lockedEdgeToEdgeForPage = false;
        private boolean restoringTopControlsForPage = false;
        private long lastPushShownMs = 0L;
        private int lastInitialBlurContentOff = -1;
        private AudioManager audioManager;
        private boolean audioManagerInit = false;
        private final long createdAtMs = SystemClock.uptimeMillis();
        private final AccessoryCircleView leftCircleView;
        private final CenterCapsuleView centerPillView;
        private final AccessoryCircleView rightCircleView;
        private int circleSizePx;
        private int expandedLeftWidthPx;
        private final int sideGapPx;
        private final Paint navShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path navShadowClip = new Path();
        private final RectF navShadowRect = new RectF();
        private final BlurMaskFilter navShadowBlur;
        private CouiGlassFlyoutOverlay flyoutOverlay;
        private CouiExtensionQuickOverlay extensionQuickOverlay;
        private CouiTabContextFlyoutOverlay tabContextFlyoutOverlay;
        private CouiCloseAllDialogOverlay closeAllDialogOverlay;
        private int selectedCenterIndex = 1; // Default active item: Home
        private boolean isDark;
        private boolean hiddenByIme = false;
        private boolean hiddenByFullscreen = false;
        private boolean hiddenByCustomize = false;
        private int currentBottomPadPx;

        private View cachedControlContainer;
        private View cachedTabHolder;
        private TextView cachedUrlBar;
        private View cachedSuggestions;
        private long lastToolbarSyncMs = 0L;
        private long lastUserInteractionMs = SystemClock.uptimeMillis();
        private long lastVideoCheckMs = 0L;
        private boolean cachedMediaActive = false;
        private boolean cachedIsMediaUrl = false;
        private String lastObservedUrl = "";
        private boolean lastUrlFocused = false;
        private boolean lastFullscreenState = false;
        private boolean lastFlyoutOpen = false;
        private boolean lastExtQuickOpen = false;
        private boolean lastTabCtxOpen = false;
        private float lastTouchRawX = -1f;
        private float lastTouchRawY = -1f;
        private long lastTouchRawMs = 0L;
        private final Runnable mediaBlurRecheckRunnable = new Runnable() {
            @Override
            public void run() {
                if (isAttachedToWindow() && cachedMediaActive && !hiddenByFullscreen) {
                    invalidate();
                }
            }
        };

        // Generalized 60-120fps Hardware RenderNode Vibrant Backdrop Blur over BOTH Tab Switcher
        // (ID_TAB_SWITCHER_HOLDER) AND New Tab Page (NTP native view hierarchy) — fixes missing blur on NTP!
        // Chained GPU saturation (1.40x) + luminance lift (+13%) ColorMatrix + 13dp Gaussian blur.
        private static final float VIEW_BLUR_SCALE = 0.5f;
        private final RenderNode viewBackdropNode = (Build.VERSION.SDK_INT >= 31)
                ? new RenderNode("coui-view-backdrop-blur") : null;
        private final int[] backdropSourceLoc = new int[2];
        private final int[] pieceLoc = new int[2];
        private final Path pieceClipPath = new Path();
        private boolean inTabSwitcher = false;
        private boolean inNtp = false;
        // Glasmio-style 120Hz retargetable 2nd-order spring driving the unified Tab Switcher morph:
        //   0f = Default/Homescreen/Web: [ < ]  [ Search, Home, Tabs ]  [ ≡ ]
        //   1f = Tab Switcher:           [ +, Close All ]  [ Home, Tabs ]  [ ≡ ]
        // Physics: response T=0.42s, zeta=0.87 (k=224, c=26.0) — silky fluid Glasmio motion, 0% idle CPU.
        private float leftMorphPos = 0f;
        private float leftMorphVel = 0f;
        private float leftMorphTarget = 0f;
        private boolean leftMorphAnimRunning = false;
        private long leftMorphLastNanos = 0L;
        private final Choreographer.FrameCallback leftMorphTick = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (!leftMorphAnimRunning) return;
                float dt = (leftMorphLastNanos == 0L)
                        ? 0.008f
                        : Math.max(0.004f, Math.min(0.028f, (frameTimeNanos - leftMorphLastNanos) / 1_000_000_000f));
                leftMorphLastNanos = frameTimeNanos;
                float accel = 224f * (leftMorphTarget - leftMorphPos) - 26.0f * leftMorphVel;
                leftMorphVel += accel * dt;
                leftMorphPos += leftMorphVel * dt;
                applyNavMorphGeometry(leftMorphPos);
                if (Math.abs(leftMorphTarget - leftMorphPos) < 0.002f && Math.abs(leftMorphVel) < 0.01f) {
                    leftMorphPos = leftMorphTarget;
                    leftMorphVel = 0f;
                    leftMorphAnimRunning = false;
                    applyNavMorphGeometry(leftMorphTarget);
                } else {
                    Choreographer.getInstance().postFrameCallback(this);
                }
            }
        };

        private void applyNavMorphGeometry(float rawProgress) {
            float geom = Math.max(0f, Math.min(1.03f, rawProgress));
            float visual = Math.max(0f, Math.min(1f, rawProgress));
            int wantLeftW = Math.round(circleSizePx + (expandedLeftWidthPx - circleSizePx) * geom);
            int wantCenterLeftMargin = wantLeftW + sideGapPx;

            ViewGroup.LayoutParams llp = leftCircleView.getLayoutParams();
            if (llp != null && llp.width != wantLeftW) {
                llp.width = wantLeftW;
                leftCircleView.setLayoutParams(llp);
            }
            ViewGroup.LayoutParams clp = centerPillView.getLayoutParams();
            if (clp instanceof MarginLayoutParams) {
                MarginLayoutParams mlp = (MarginLayoutParams) clp;
                if (mlp.leftMargin != wantCenterLeftMargin) {
                    mlp.leftMargin = wantCenterLeftMargin;
                    centerPillView.setLayoutParams(mlp);
                }
            }
            leftCircleView.setBackToAddMorphProgress(visual);
            centerPillView.setTabSwitcherMorphProgress(visual);
            blurController.update();
            invalidate();
        }

        private void setLeftBackToAddTarget(boolean toAdd) {
            float tgt = toAdd ? 1f : 0f;
            leftCircleView.setContentDescription(toAdd ? "New tab and close all" : "Back");
            if (Math.abs(leftMorphTarget - tgt) < 0.001f && !leftMorphAnimRunning) {
                applyNavMorphGeometry(tgt);
                return;
            }
            leftMorphTarget = tgt;
            if (!leftMorphAnimRunning) {
                leftMorphAnimRunning = true;
                leftMorphLastNanos = 0L;
                Choreographer.getInstance().postFrameCallback(leftMorphTick);
            }
        }
        private View activeBackdropSource = null;

        // The New Tab Page is drawn in the window of the search itself, and SurfaceFlinger can only blur what lies
        // behind a window. So search mode blurs that page with a RenderEffect; nothing runs once the blur stands still.
        private static final float NTP_SEARCH_BLUR_DP = 16f;
        private static final long NTP_SEARCH_BLUR_MS = 180L;
        private View ntpBlurView = null;
        private float ntpBlurShare = 0f;
        private boolean ntpBlurWanted = false;
        private ValueAnimator ntpBlurAnimator = null;

        /** The New Tab Page alone: the largest view around it that holds neither the address bar nor the suggestions. */
        private static View findNtpPageOnly(View decor) {
            View page = decor.findViewById(ID_NTP_CONTENT);
            View bar = decor.findViewById(ID_CONTROL_CONTAINER);
            if (page == null || bar == null) return null;
            while (page.getParent() instanceof View && !isAncestorOf((View) page.getParent(), bar)) {
                page = (View) page.getParent();
            }
            return page;
        }

        /** Blurs the page while the search is open over it, and clears it again when the search or the page is gone. */
        private void syncNtpSearchBlur(View page) {
            if (Build.VERSION.SDK_INT < 31) return;
            if (page != null && page != ntpBlurView) {
                clearNtpSearchBlur();
                ntpBlurView = page;
            }
            boolean wanted = page != null;
            if (wanted == ntpBlurWanted) return;
            ntpBlurWanted = wanted;
            if (ntpBlurAnimator != null) ntpBlurAnimator.cancel();
            ntpBlurAnimator = ValueAnimator.ofFloat(ntpBlurShare, wanted ? 1f : 0f);
            ntpBlurAnimator.setDuration(NTP_SEARCH_BLUR_MS);
            ntpBlurAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    applyNtpSearchBlur((Float) animation.getAnimatedValue());
                }
            });
            ntpBlurAnimator.start();
        }

        private void applyNtpSearchBlur(float share) {
            ntpBlurShare = share;
            View page = ntpBlurView;
            if (page == null) return;
            float radius = dpF(getContext(), NTP_SEARCH_BLUR_DP) * share;
            page.setRenderEffect(radius < 0.5f ? null
                    : RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        }

        private void clearNtpSearchBlur() {
            if (ntpBlurAnimator != null) ntpBlurAnimator.cancel();
            ntpBlurAnimator = null;
            applyNtpSearchBlur(0f);
            ntpBlurView = null;
            ntpBlurWanted = false;
        }
        private boolean isRecordingViewBackdrop = false;
        private boolean viewBackdropValid = false;
        private boolean viewBackdropDirty = true;
        private long lastViewBackdropMs = 0L;
        private int lastViewScrollHash = 0;
        private int lastViewBlurW = -1;
        private int lastViewBlurH = -1;
        private boolean lastViewBlurDark = false;

        boolean isInViewBackdropMode() {
            return inTabSwitcher || inNtp;
        }

        boolean isInTabSwitcher() {
            return inTabSwitcher;
        }

        boolean isInNtp() {
            return inNtp;
        }

        /** Finds the full-screen NTP native page container (sibling of navBar, never ancestor). */
        private View findActiveNtpContainer(View decor) {
            if (decor == null) return null;
            View ntp = decor.findViewById(ID_NTP_CONTENT);
            if (ntp == null || !ntp.isShown() || ntp.getWidth() <= 0 || ntp.getHeight() <= 0) {
                return null;
            }
            // Walk up to the highest ViewGroup wrapping ntp_scrollview / feed_stream_recycler_view
            // inside the browser content frame WITHOUT crossing into android.R.id.content (which holds navBar).
            View best = ntp;
            View scroll = decor.findViewById(ID_NTP_SCROLLVIEW);
            if (scroll != null && scroll.isShown() && scroll.getHeight() >= ntp.getHeight()) {
                best = scroll;
            }
            View feed = decor.findViewById(ID_FEED_STREAM_RV);
            if (feed != null && feed.isShown() && feed.getHeight() >= best.getHeight()) {
                best = feed;
            }
            View cur = best;
            for (int depth = 0; depth < 6; depth++) {
                ViewParent p = cur.getParent();
                if (!(p instanceof View)) break;
                View pv = (View) p;
                int pid = pv.getId();
                if (pid == android.R.id.content || pid == ID_EDGE_TO_EDGE_BASE || pv == decor) {
                    break;
                }
                if (isAncestorOf(pv, this)) {
                    break;
                }
                if (pv.getWidth() >= best.getWidth() && pv.getHeight() >= best.getHeight()) {
                    best = pv;
                }
                cur = pv;
            }
            return best;
        }

        private static boolean isAncestorOf(View candidate, View target) {
            ViewParent p = target != null ? target.getParent() : null;
            while (p != null) {
                if (p == candidate) return true;
                p = p.getParent();
            }
            return false;
        }

        static ColorMatrixColorFilter createVibrancyColorFilter(boolean dark) {
            // Pure neutral ColorOS 17 frosted blur color balance (zero brightness washout, gentle 1.14x saturation)
            float sat = dark ? 1.16f : 1.14f;
            float invSat = 1.0f - sat;
            float r = 0.213f * invSat;
            float g = 0.715f * invSat;
            float b = 0.072f * invSat;
            ColorMatrix cm = new ColorMatrix(new float[]{
                r + sat, g,       b,       0f, 0f,
                r,       g + sat, b,       0f, 0f,
                r,       g,       b + sat, 0f, 0f,
                0f,      0f,      0f,      1f, 0f
            });
            return new ColorMatrixColorFilter(cm);
        }

        private static boolean isVideoMediaUrl(String raw) {
            if (raw == null || raw.isEmpty()) return false;
            int end = raw.length();
            int q = raw.indexOf('?');
            if (q >= 0 && q < end) end = q;
            int h = raw.indexOf('#');
            if (h >= 0 && h < end) end = h;
            if (end < 4) return false;
            String s = raw.substring(Math.max(0, end - 6), end).toLowerCase(java.util.Locale.US);
            return s.endsWith(".mp4") || s.endsWith(".mkv") || s.endsWith(".webm")
                    || s.endsWith(".mov") || s.endsWith(".m4v") || s.endsWith(".m3u8")
                    || s.endsWith(".mpd") || s.endsWith(".avi") || s.endsWith(".ogv")
                    || s.endsWith(".3gp") || s.endsWith(".ts");
        }

        private static boolean hasKeepScreenOnView(View v, int depth) {
            if (v == null || depth > 12 || v.getVisibility() != View.VISIBLE) return false;
            if (v.getKeepScreenOn()) return true;
            if (v instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) v;
                int n = vg.getChildCount();
                for (int i = 0; i < n; i++) {
                    if (hasKeepScreenOnView(vg.getChildAt(i), depth + 1)) return true;
                }
            }
            return false;
        }

        private int computeViewBackdropScrollHash(View source) {
            if (source == null) return 0;
            int h = source.getWidth() * 31 + source.getHeight();
            h = h * 31 + source.getScrollY();
            if (inTabSwitcher) {
                View tabRv = source.findViewById(ID_TAB_LIST_RECYCLER_VIEW);
                if (tabRv instanceof ViewGroup) {
                    ViewGroup rvg = (ViewGroup) tabRv;
                    int n = rvg.getChildCount();
                    h = h * 31 + n;
                    if (n > 0) {
                        View c0 = rvg.getChildAt(0);
                        if (c0 != null) {
                            h = h * 31 + c0.getTop();
                            h = h * 31 + Math.round(c0.getTranslationY());
                        }
                        View cLast = rvg.getChildAt(n - 1);
                        if (cLast != null) {
                            h = h * 31 + cLast.getBottom();
                        }
                    }
                }
            } else if (inNtp) {
                h = h * 31 + ObreezeCustomizeEngine.getWallpaperVersion();
                View ntpContent = source.findViewById(ID_NTP_CONTENT);
                if (ntpContent != null) {
                    h = h * 31 + ntpContent.getTop();
                    h = h * 31 + ntpContent.getScrollY();
                    h = h * 31 + Math.round(ntpContent.getTranslationY());
                }
                View mv = source.findViewById(ID_NTP_MV_TILES_CONTAINER);
                if (mv != null) {
                    h = h * 31 + mv.getTop();
                    h = h * 31 + mv.getHeight();
                }
            }
            return h;
        }

        private void updateNavRootVisibility() {
            boolean hide = hiddenByFullscreen || hiddenByCustomize;
            int wantVis = hide ? View.GONE : View.VISIBLE;
            if (getVisibility() != wantVis) {
                setVisibility(wantVis);
            }
        }

        void setCustomizeOverlayHidden(boolean hide) {
            if (this.hiddenByCustomize == hide) {
                if (hide) updateNavRootVisibility();
                return;
            }
            this.hiddenByCustomize = hide;
            if (hide) {
                if (flyoutOverlay != null && flyoutOverlay.isOpen()) {
                    flyoutOverlay.dismiss();
                }
                if (extensionQuickOverlay != null && extensionQuickOverlay.isOpen()) {
                    extensionQuickOverlay.dismiss();
                }
                if (tabContextFlyoutOverlay != null && tabContextFlyoutOverlay.isOpen()) {
                    tabContextFlyoutOverlay.dismiss();
                }
                if (closeAllDialogOverlay != null && closeAllDialogOverlay.isOpen()) {
                    closeAllDialogOverlay.dismiss();
                }
                blurController.setBlurSuppressed(true);
            }
            updateNavRootVisibility();
        }

        void syncCustomizeOverlayGuard() {
            boolean open = ObreezeCustomizeEngine.isOverlayOpen(activity);
            setCustomizeOverlayHidden(open);
            if (open) {
                ObreezeCustomizeEngine.bringOverlayToFrontIfOpen(activity);
            }
        }

        private void setFullscreenHidden(boolean hide) {
            if (this.hiddenByFullscreen == hide) return;
            this.hiddenByFullscreen = hide;
            if (hide) {
                if (flyoutOverlay != null && flyoutOverlay.isOpen()) {
                    flyoutOverlay.dismiss();
                }
                if (extensionQuickOverlay != null && extensionQuickOverlay.isOpen()) {
                    extensionQuickOverlay.dismiss();
                }
                if (tabContextFlyoutOverlay != null && tabContextFlyoutOverlay.isOpen()) {
                    tabContextFlyoutOverlay.dismiss();
                }
            }
            updateNavRootVisibility();
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            lastUserInteractionMs = SystemClock.uptimeMillis();
            if (isInViewBackdropMode()) {
                viewBackdropDirty = true;
            }
            return super.dispatchTouchEvent(ev);
        }

        void markViewBackdropDirty() {
            viewBackdropDirty = true;
        }

        void setMenuMorphProgress(float morph) {
            rightCircleView.setMenuMorphProgress(morph);
        }

        private void recordViewBackdrop(View source) {
            if (Build.VERSION.SDK_INT < 31 || viewBackdropNode == null || isRecordingViewBackdrop || source == null) {
                return;
            }
            int w = source.getWidth();
            int h = source.getHeight();
            if (w <= 0 || h <= 0) {
                viewBackdropValid = false;
                return;
            }
            int rw = Math.max(1, Math.round(w * VIEW_BLUR_SCALE));
            int rh = Math.max(1, Math.round(h * VIEW_BLUR_SCALE));
            isRecordingViewBackdrop = true;
            try {
                source.getLocationInWindow(backdropSourceLoc);
                viewBackdropNode.setPosition(0, 0, rw, rh);
                Canvas rec = viewBackdropNode.beginRecording(rw, rh);
                try {
                    rec.drawColor(isDark ? 0xFF000000 : 0xFFF0F1F3);
                    rec.scale(VIEW_BLUR_SCALE, VIEW_BLUR_SCALE);
                    source.draw(rec);
                } finally {
                    viewBackdropNode.endRecording();
                }
                if (rw != lastViewBlurW || rh != lastViewBlurH || isDark != lastViewBlurDark) {
                    float blurPx = dpF(activity, 17f) * VIEW_BLUR_SCALE;
                    RenderEffect blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP);
                    RenderEffect vibrant = RenderEffect.createColorFilterEffect(createVibrancyColorFilter(isDark), blur);
                    viewBackdropNode.setRenderEffect(vibrant);
                    lastViewBlurW = rw;
                    lastViewBlurH = rh;
                    lastViewBlurDark = isDark;
                }
                viewBackdropValid = true;
                viewBackdropDirty = false;
                lastViewBackdropMs = SystemClock.uptimeMillis();
                leftCircleView.invalidate();
                centerPillView.invalidate();
                rightCircleView.invalidate();
                if (flyoutOverlay != null && (flyoutOverlay.isOpen() || flyoutOverlay.isAnimating())) {
                    flyoutOverlay.invalidateCard();
                }
                if (extensionQuickOverlay != null && (extensionQuickOverlay.isOpen() || extensionQuickOverlay.isAnimating())) {
                    extensionQuickOverlay.invalidateCircle();
                }
                if (tabContextFlyoutOverlay != null && (tabContextFlyoutOverlay.isOpen() || tabContextFlyoutOverlay.isAnimating())) {
                    tabContextFlyoutOverlay.invalidateCard();
                }
                if (closeAllDialogOverlay != null && (closeAllDialogOverlay.isOpen() || closeAllDialogOverlay.isAnimating())) {
                    closeAllDialogOverlay.invalidateCard();
                }
                if (inTabSwitcher && cachedTabHolder != null) {
                    View hubMain = cachedTabHolder.findViewById(ID_HUB_MAIN_CONTAINER);
                    if (hubMain != null) {
                        View bv = hubMain.findViewWithTag(HUB_TOP_BLUR_TAG);
                        if (bv instanceof CouiHubTopBlurView) {
                            ((CouiHubTopBlurView) bv).refreshBackdrop();
                        }
                    }
                }
            } catch (Throwable t) {
                viewBackdropValid = false;
            } finally {
                isRecordingViewBackdrop = false;
            }
        }

        boolean drawViewBackdropBlur(Canvas canvas, View pieceView, RectF clipRect, float radiusPx) {
            if (!isInViewBackdropMode() || !viewBackdropValid || Build.VERSION.SDK_INT < 31
                    || viewBackdropNode == null || !viewBackdropNode.hasDisplayList()
                    || !canvas.isHardwareAccelerated() || pieceView == null) {
                return false;
            }
            pieceView.getLocationInWindow(pieceLoc);
            float sx = pieceView.getScaleX();
            float sy = pieceView.getScaleY();
            if (sx <= 0.05f || sy <= 0.05f) return false;
            // Pure hardware-accelerated frosted COUI Gaussian backdrop blur (zero lens refraction / chromatic rim)
            int save = canvas.save();
            pieceClipPath.rewind();
            pieceClipPath.addRoundRect(clipRect, radiusPx, radiusPx, Path.Direction.CW);
            canvas.clipPath(pieceClipPath);
            canvas.scale(1f / sx, 1f / sy);
            canvas.translate(backdropSourceLoc[0] - pieceLoc[0], backdropSourceLoc[1] - pieceLoc[1]);
            canvas.scale(1f / VIEW_BLUR_SCALE, 1f / VIEW_BLUR_SCALE);
            canvas.drawRenderNode(viewBackdropNode);
            canvas.restoreToCount(save);
            return true;
        }

        // Synchronized Scroll Auto-Hide (Top Address Bar + Bottom Floating Navigation Pill):
        // - Dual-signal: Window.Callback touch vertical drag + Chromium BrowserControlsManager offset
        // - Lower cumulative downward scroll trigger threshold (~46dp) so subtle scrolling shows progressive blur and reading scrolls hide BOTH bars
        // - Upward micro-jitter hysteresis deadzone (~12dp) so lifting a thumb NEVER cancels hiding
        // - Immune to Chromium's post-finger-up snap-back animation bouncing rawTopOffsetPx back to 0!
        private static final float HIDE_SCROLL_THRESHOLD_DP = 46f;
        private static final float UP_JITTER_DEADZONE_DP = 12f;
        private static final float REVEAL_SCROLL_THRESHOLD_DP = 36f;

        private boolean barsHiddenByScroll = false;
        private int lastRawControlsOffset = 0;
        private float controlsAccumDownPx = 0f;
        private float controlsAccumUpPx = 0f;
        private float currentTopTransY = 0f;
        private float currentBotTransY = 0f;
        private ValueAnimator barsAutoHideAnim;

        // Raw touch gesture tracking (via CouiScrollTouchCallback)
        private boolean touchIgnoreGesture = false;
        private boolean isFingerDown = false;
        private boolean touchLockedVertical = false;
        private float touchStartX = 0f;
        private float touchStartY = 0f;
        private float touchLastY = 0f;
        private float touchAccumDownPx = 0f;
        private float touchAccumUpPx = 0f;
        private int lastScrollDir = 0; // -1 = down (reading), +1 = up (toward top)
        private long lastHideTriggerMs = 0L;
        private long lastTouchUpMs = 0L;
        private float webAccumDownPx = 0f;
        private float webAccumUpPx = 0f;
        private boolean webFingerDown = false;
        private int lastEffYAtWebUpdate = Integer.MIN_VALUE;
        private int lastWebScrollYPx = 0;
        private final int[] hitLoc = new int[2];

        // v9.3: Blink/Viz BrowserControlsManager (Law1) & TabBrowserControlsConstraintsHelper (Ltkf) sync
        // Eliminates the ~317px top blank white band when the address bar hides on scroll.
        private java.lang.ref.WeakReference<Object> cachedBcmRef;
        private Field bcmTabField;
        private Field bcmTopHeightField;
        private Field bcmContentOffsetField;
        private Method tkfUpdateMethod;
        private Method tabIsDestroyedMethod;
        private Method tabIsFrozenMethod;
        private Method tabIsNativePageMethod;
        private Method tabGetWebContentsMethod;
        private boolean bcmReflectInit = false;
        private long lastPushHideMs = 0L;
        private int hideReassertCount = 0;
        private int lastContentOffSample = -1;
        private long lastContentOffDecreaseMs = 0L;
        private final Runnable verifyHiddenSettledRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isAttachedToWindow() || !barsHiddenByScroll || isInViewBackdropMode()) return;
                Window w = activity.getWindow();
                View decor = (w != null) ? w.getDecorView() : null;
                if (shouldForceShowBars(decor)) return;
                int liveOff = getLiveContentOffsetPx();
                if (liveOff > 2) {
                    pushChromiumBrowserControls(true, false, false);
                    applyClampedTopTranslation();
                }
            }
        };

        private void ensureBcmReflection(Object bcm) {
            if (bcmReflectInit || bcm == null) return;
            bcmReflectInit = true;
            try {
                Class<?> bcmCls = bcm.getClass();
                ClassLoader cl = bcmCls.getClassLoader();
                bcmTabField = bcmCls.getDeclaredField("O");
                bcmTabField.setAccessible(true);
                bcmTopHeightField = bcmCls.getDeclaredField("y");
                bcmTopHeightField.setAccessible(true);
                bcmContentOffsetField = bcmCls.getDeclaredField("G");
                bcmContentOffsetField.setAccessible(true);

                Class<?> tabCls = Class.forName("org.chromium.chrome.browser.tab.Tab", false, cl);
                tabIsDestroyedMethod = tabCls.getMethod("isDestroyed");
                tabIsFrozenMethod = tabCls.getMethod("isFrozen");
                tabIsNativePageMethod = tabCls.getMethod("isNativePage");
                tabGetWebContentsMethod = tabCls.getMethod("getWebContents");

                Class<?> tkfCls = Class.forName("ipf", false, cl);
                tkfUpdateMethod = tkfCls.getMethod("c", int.class, tabCls, boolean.class);
                tkfUpdateMethod.setAccessible(true);
                Log.i(TAG, "BrowserControls sync reflection ready (Law1 + Ltkf)");
            } catch (Throwable t) {
                Log.w(TAG, "BrowserControls sync reflection failed", t);
            }
        }

        private boolean isEligibleWebTab(Object tab) {
            if (tab == null || tabIsDestroyedMethod == null || tabIsNativePageMethod == null
                    || tabGetWebContentsMethod == null) {
                return false;
            }
            try {
                if (Boolean.TRUE.equals(tabIsDestroyedMethod.invoke(tab))) return false;
                if (tabIsFrozenMethod != null && Boolean.TRUE.equals(tabIsFrozenMethod.invoke(tab))) return false;
                if (Boolean.TRUE.equals(tabIsNativePageMethod.invoke(tab))) return false;
                return tabGetWebContentsMethod.invoke(tab) != null;
            } catch (Throwable ignored) {
                return false;
            }
        }

        private Object getActiveTabFromBcm() {
            java.lang.ref.WeakReference<Object> ref = cachedBcmRef;
            Object bcm = (ref != null) ? ref.get() : null;
            if (bcm == null) return null;
            if (!bcmReflectInit) ensureBcmReflection(bcm);
            if (bcmTabField == null) return null;
            try {
                return bcmTabField.get(bcm);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private int getLiveTopControlsHeightPx() {
            java.lang.ref.WeakReference<Object> ref = cachedBcmRef;
            Object bcm = (ref != null) ? ref.get() : null;
            if (bcm != null && bcmReflectInit && bcmTopHeightField != null) {
                try {
                    int h = bcmTopHeightField.getInt(bcm);
                    if (h > 0) return h;
                } catch (Throwable ignored) {}
            }
            if (cachedControlContainer != null && cachedControlContainer.getHeight() > 0) {
                return cachedControlContainer.getHeight();
            }
            return dp(activity, 108);
        }

        private int getLiveContentOffsetPx() {
            if (inNtp || inTabSwitcher) return 0;
            java.lang.ref.WeakReference<Object> ref = cachedBcmRef;
            Object bcm = (ref != null) ? ref.get() : null;
            if (bcm != null && bcmReflectInit && bcmContentOffsetField != null) {
                try {
                    return Math.max(0, bcmContentOffsetField.getInt(bcm));
                } catch (Throwable ignored) {}
            }
            int h = getLiveTopControlsHeightPx();
            return Math.max(0, h + lastRawControlsOffset);
        }

        /**
         * Pixel-locked zero-gap invariant:
         * Bottom of control_container (headerH + transY) must NEVER rise above Blink's live
         * viewport top (contentOffset). A top blank white band is thus structurally impossible.
         */
        private float computeClampedTopTransY() {
            float y = currentTopTransY;
            if (cachedControlContainer == null || inNtp || inTabSwitcher) return y;
            int headerH = cachedControlContainer.getHeight();
            if (headerH <= 0) return y;
            int contentOff = getLiveContentOffsetPx();
            if (contentOff > 2) {
                float minY = (float) (contentOff - headerH);
                if (minY > 0f) minY = 0f;
                if (y < minY) y = minY;
            }
            return y;
        }

        private void applyClampedTopTranslation() {
            if (cachedControlContainer == null) return;
            float targetY = computeClampedTopTransY();
            if (Math.abs(cachedControlContainer.getTranslationY() - targetY) > 0.5f) {
                cachedControlContainer.setTranslationY(targetY);
                blurController.update();
            }
        }

        int adjustBrowserControlsConstraintsForTab(Object tab, int origConstraints) {
            if (origConstraints == 2) return 2;
            if (inNtp || inTabSwitcher) return origConstraints;
            Object activeTab = getActiveTabFromBcm();
            if (activeTab != null && tab != null && tab != activeTab) return origConstraints;
            if (isEligibleWebTab(tab)) {
                // Hybrid address-bar-initial-blur-engine:
                // - Restoring top-of-page (scrollY==0 / fresh navigation): SHOWN (1) until contentOff reaches headerH,
                //   then immediately switches to BOTH (3) so downward scroll collapses contentOff -> 0 smoothly!
                // - Once scrolled past header (lockedEdgeToEdgeForPage): HIDDEN (2) permanently so mid-page
                //   scroll-up reveal and omnibox focus NEVER produce a solid white 320px compositor slab!
                if (lockedEdgeToEdgeForPage) return 2;
                if (restoringTopControlsForPage) return 1;
                return 3;
            }
            return origConstraints;
        }

        private void pushChromiumBrowserControls(boolean hide, boolean animate, boolean forceShownOnShow) {
            if (!bcmReflectInit) {
                java.lang.ref.WeakReference<Object> ref = cachedBcmRef;
                Object bcm = (ref != null) ? ref.get() : null;
                if (bcm != null) ensureBcmReflection(bcm);
            }
            if (tkfUpdateMethod == null) return;
            Object tab = getActiveTabFromBcm();
            if (!isEligibleWebTab(tab)) return;
            try {
                int targetState;
                if (lockedEdgeToEdgeForPage || hide) {
                    restoringTopControlsForPage = false;
                    targetState = 2; // BrowserControlsState.HIDDEN
                    lastPushHideMs = SystemClock.uptimeMillis();
                } else if (forceShownOnShow) {
                    restoringTopControlsForPage = true;
                    targetState = 1; // BrowserControlsState.SHOWN -> actively expands contentOff 0 -> headerH
                    lastPushShownMs = SystemClock.uptimeMillis();
                } else {
                    restoringTopControlsForPage = false;
                    targetState = 3; // BrowserControlsState.BOTH -> natural finger-tracked scroll collapse
                }
                tkfUpdateMethod.invoke(null, targetState, tab, animate);
                lastEffYAtWebUpdate = Integer.MIN_VALUE;
            } catch (Throwable t) {
                Log.w(TAG, "pushChromiumBrowserControls err", t);
            }
        }

        private void syncInitialBlurHeaderLive(int contentOffPx, boolean allowCaptureTrigger) {
            int off = (inNtp || inTabSwitcher || lastFullscreenState) ? 0 : Math.max(0, contentOffPx);
            blurController.setInitialBlurContentOffsetPx(off);
            if (cachedControlContainer instanceof ViewGroup) {
                View gv = cachedControlContainer.findViewWithTag(HEADER_GLASS_TAG);
                if (gv instanceof CouiHeaderGlassView) {
                    initialBlurEngine.setInvalidateTarget(gv);
                    ((CouiHeaderGlassView) gv).glass.setInitialBlurEngine(initialBlurEngine, off);
                }
            }
            if (allowCaptureTrigger && off >= 24 && !inNtp && !inTabSwitcher && !lastFullscreenState
                    && !lastUrlFocused) {
                Object tab = getActiveTabFromBcm();
                int hdrH = getLiveTopControlsHeightPx();
                boolean returnedToTop = (lastInitialBlurContentOff >= 0 && lastInitialBlurContentOff <= 8 && off >= hdrH - 12);
                boolean needsFirst = (!initialBlurEngine.hasBitmap() && !initialBlurEngine.hasScheduledCapture());
                if (isEligibleWebTab(tab) && (returnedToTop || needsFirst)) {
                    initialBlurEngine.scheduleEventCapture(activity, tab, off, hdrH, needsFirst);
                }
            }
            lastInitialBlurContentOff = off;
        }

        private static String stripUrlFragment(String url) {
            if (url == null) return "";
            int h = url.indexOf('#');
            return (h >= 0) ? url.substring(0, h) : url;
        }

        void onWebPageTouchState(boolean down) {
            long now = SystemClock.uptimeMillis();
            webFingerDown = down;
            if (down) {
                lastUserInteractionMs = now;
                webAccumDownPx = 0f;
                webAccumUpPx = 0f;
                if (restoringTopControlsForPage && !lockedEdgeToEdgeForPage) {
                    restoringTopControlsForPage = false;
                    pushChromiumBrowserControls(false, false, false);
                }
            } else {
                lastTouchUpMs = now;
                webAccumDownPx = 0f;
                webAccumUpPx = 0f;
            }
        }

        void onWebPageScrollBegin(boolean isDirectionUp) {
            long now = SystemClock.uptimeMillis();
            lastUserInteractionMs = now;
            webAccumDownPx = 0f;
            webAccumUpPx = 0f;
        }

        /**
         * Primary Viz/Blink webpage scroll signal (physical px), compensated for Chromium's top-controls
         * viewport expansion via effectiveScrollY = newScrollYPx - lastRawControlsOffset:
         * - effDelta > 0 => scrolling DOWN into content -> hide BOTH bars at >= 26dp.
         * - effDelta < 0 => scrolling UP toward top -> absorb <= 12dp thumb-lift micro-jitter, reveal at >= 28dp.
         */
        void onWebPageScrollChanged(int newScrollYPx, int oldScrollYPx) {
            lastWebScrollYPx = Math.max(0, newScrollYPx);
            int effY = newScrollYPx - lastRawControlsOffset;
            int effDelta;
            if (lastEffYAtWebUpdate == Integer.MIN_VALUE) {
                effDelta = newScrollYPx - oldScrollYPx;
            } else {
                effDelta = effY - lastEffYAtWebUpdate;
            }
            lastEffYAtWebUpdate = effY;
            if (effDelta == 0) return;

            // Ignore huge instantaneous jumps (e.g. tab switch, anchor jump, page reload reset)
            if (Math.abs(effDelta) > dp(activity, 500)) {
                webAccumDownPx = 0f;
                webAccumUpPx = 0f;
                if (newScrollYPx <= 4 && lastRawControlsOffset >= -4) {
                    lastScrollDir = 1;
                    setBarsHiddenByScroll(false, "web-reset-top");
                }
                return;
            }

            long now = SystemClock.uptimeMillis();
            lastUserInteractionMs = now;
            Window w = activity.getWindow();
            View decor = (w != null) ? w.getDecorView() : null;
            if (shouldForceShowBars(decor)) {
                webAccumDownPx = 0f;
                webAccumUpPx = 0f;
                setBarsHiddenByScroll(false, "web-forceShow");
                return;
            }

            float hideThresh = dpF(activity, HIDE_SCROLL_THRESHOLD_DP);
            float deadzone = dpF(activity, UP_JITTER_DEADZONE_DP);
            float revealThresh = dpF(activity, REVEAL_SCROLL_THRESHOLD_DP);

            if (effDelta > 0) {
                // Scrolling DOWN into webpage content: ignore programmatic page-load JS scrolls without user touch!
                boolean userDriven = isFingerDown || webFingerDown || (now - lastTouchUpMs < 1400L);
                if (!userDriven) {
                    webAccumDownPx = 0f;
                    return;
                }
                int liveOff = getLiveContentOffsetPx();
                if (!lockedEdgeToEdgeForPage && liveOff <= 8 && newScrollYPx > Math.max(36, getLiveTopControlsHeightPx() / 4)) {
                    lockedEdgeToEdgeForPage = true;
                    pushChromiumBrowserControls(true, false, false);
                }
                // While Blink is still collapsing contentOff (320 -> 0) from scrollY == 0, keep the address bar
                // visible at y=0 so the reflected initial blur smoothly hands off to live hardware blur first!
                if (liveOff > 12 && !lockedEdgeToEdgeForPage) {
                    webAccumDownPx = 0f;
                    webAccumUpPx = 0f;
                    syncInitialBlurHeaderLive(liveOff, false);
                    blurController.update();
                    return;
                }
                webAccumDownPx += effDelta;
                if (webAccumDownPx > dpF(activity, 6f)) {
                    webAccumUpPx = 0f;
                }
                if (webAccumDownPx >= hideThresh) {
                    lastScrollDir = -1;
                    lastHideTriggerMs = now;
                    webAccumDownPx = 0f;
                    webAccumUpPx = 0f;
                    setBarsHiddenByScroll(true, "web-down(effY=" + effY + ")");
                }
            } else {
                // Scrolling UP toward top of page: enforce 12dp micro-jitter hysteresis deadzone
                int upDelta = -effDelta;
                webAccumUpPx += upDelta;
                if (webAccumUpPx > deadzone) {
                    webAccumDownPx = 0f;
                }
                if (lockedEdgeToEdgeForPage && newScrollYPx <= 4) {
                    lockedEdgeToEdgeForPage = false;
                    pushChromiumBrowserControls(false, true, true);
                }
                if (barsHiddenByScroll && (webAccumUpPx >= revealThresh || (newScrollYPx <= 4 && webAccumUpPx >= deadzone))) {
                    lastScrollDir = 1;
                    webAccumUpPx = 0f;
                    webAccumDownPx = 0f;
                    setBarsHiddenByScroll(false, "web-up(effY=" + effY + ")");
                }
            }
        }

        private boolean isPointInsideView(View v, float rawX, float rawY) {
            if (v == null || !v.isShown() || v.getWidth() <= 0 || v.getHeight() <= 0) return false;
            v.getLocationOnScreen(hitLoc);
            return rawX >= hitLoc[0] && rawX <= hitLoc[0] + v.getWidth()
                    && rawY >= hitLoc[1] && rawY <= hitLoc[1] + v.getHeight();
        }

        void onWindowTouchEvent(MotionEvent ev) {
            if (ev == null) return;
            long now = SystemClock.uptimeMillis();
            int action = ev.getActionMasked();
            float rx = ev.getRawX();
            float ry = ev.getRawY();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                lastTouchRawX = rx;
                lastTouchRawY = ry;
                lastTouchRawMs = now;
            }
            if (isInViewBackdropMode()) {
                viewBackdropDirty = true;
            }
            if (action == MotionEvent.ACTION_DOWN) {
                lastUserInteractionMs = now;
                isFingerDown = true;
                if (restoringTopControlsForPage && !lockedEdgeToEdgeForPage) {
                    restoringTopControlsForPage = false;
                    pushChromiumBrowserControls(false, false, false);
                }
                touchLockedVertical = false;
                touchStartX = rx;
                touchStartY = ry;
                touchLastY = ry;
                touchAccumDownPx = 0f;
                touchAccumUpPx = 0f;
                Window w = activity.getWindow();
                View decor = (w != null) ? w.getDecorView() : null;
                boolean onChromeUi = isPointInsideView(this, rx, ry)
                        || (flyoutOverlay != null && flyoutOverlay.isOpen())
                        || (extensionQuickOverlay != null && extensionQuickOverlay.isOpen())
                        || (tabContextFlyoutOverlay != null && tabContextFlyoutOverlay.isOpen())
                        || isPointInsideView(cachedControlContainer, rx, ry)
                        || shouldForceShowBars(decor);
                touchIgnoreGesture = onChromeUi;
                return;
            }
            if (action == MotionEvent.ACTION_POINTER_DOWN) {
                // Multi-touch (pinch-to-zoom) should not toggle bars
                touchIgnoreGesture = true;
                return;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                float netDy = ry - touchStartY;
                if (Math.abs(netDy) > dpF(activity, 12f)) {
                    Log.i(TAG, "touchSwipe netDy=" + Math.round(netDy) + " ign=" + touchIgnoreGesture
                            + " locked=" + touchLockedVertical + " hidden=" + barsHiddenByScroll
                            + " rawTop=" + lastRawControlsOffset);
                }
                isFingerDown = false;
                lastTouchUpMs = now;
                touchLockedVertical = false;
                touchAccumDownPx = 0f;
                touchAccumUpPx = 0f;
                return;
            }
            if (action != MotionEvent.ACTION_MOVE || touchIgnoreGesture) return;

            float dy = ry - touchLastY;
            touchLastY = ry;
            float totalDx = Math.abs(rx - touchStartX);
            float totalDy = Math.abs(ry - touchStartY);
            if (!touchLockedVertical) {
                float slop = dpF(activity, 7f);
                if (totalDx > slop && totalDx > totalDy * 1.15f) {
                    touchIgnoreGesture = true;
                    return;
                }
                if (totalDy > slop && totalDy >= totalDx) {
                    touchLockedVertical = true;
                    // Include the initial slop movement so moderate scrolls trigger promptly
                    dy = ry - touchStartY;
                } else {
                    return;
                }
            }

            Window w = activity.getWindow();
            View decor = (w != null) ? w.getDecorView() : null;
            if (shouldForceShowBars(decor)) {
                touchAccumDownPx = 0f;
                touchAccumUpPx = 0f;
                setBarsHiddenByScroll(false, "touch-forceShow");
                return;
            }

            float hideThresh = dpF(activity, HIDE_SCROLL_THRESHOLD_DP);
            float deadzone = dpF(activity, UP_JITTER_DEADZONE_DP);
            float revealThresh = dpF(activity, REVEAL_SCROLL_THRESHOLD_DP);

            if (dy < 0f) {
                // Finger swiping UP = webpage scrolling DOWN
                int liveOff = getLiveContentOffsetPx();
                if (liveOff > 12 && !lockedEdgeToEdgeForPage) {
                    touchAccumDownPx = 0f;
                    touchAccumUpPx = 0f;
                    return;
                }
                touchAccumDownPx += (-dy);
                if (touchAccumDownPx > dpF(activity, 6f)) {
                    touchAccumUpPx = 0f;
                }
                if (touchAccumDownPx >= hideThresh) {
                    lastScrollDir = -1;
                    lastHideTriggerMs = now;
                    touchAccumDownPx = 0f;
                    touchAccumUpPx = 0f;
                    setBarsHiddenByScroll(true, "touch-down");
                }
            } else if (dy > 0f) {
                // Finger swiping DOWN = webpage scrolling UP (absorb <=12dp upward thumb-lift jitter!)
                touchAccumUpPx += dy;
                if (touchAccumUpPx > deadzone) {
                    touchAccumDownPx = 0f;
                }
                if (barsHiddenByScroll && touchAccumUpPx >= revealThresh) {
                    lastScrollDir = 1;
                    touchAccumUpPx = 0f;
                    touchAccumDownPx = 0f;
                    setBarsHiddenByScroll(false, "touch-up");
                }
            }
        }

        /** Exact underdamped spring curve matching Compose spring(dampingRatio = 0.88f, stiffness = 460f). */
        private static final Interpolator ECHO_SPRING_INTERPOLATOR = new Interpolator() {
            @Override
            public float getInterpolation(float input) {
                if (input <= 0f) return 0f;
                if (input >= 1f) return 1f;
                double t = input * 0.35;
                double wn = Math.sqrt(460.0);
                double zeta = 0.88;
                double wd = wn * Math.sqrt(1.0 - zeta * zeta);
                double env = Math.exp(-zeta * wn * t);
                double val = 1.0 - env * (Math.cos(wd * t) + (zeta / Math.sqrt(1.0 - zeta * zeta)) * Math.sin(wd * t));
                return (float) val;
            }
        };

        /** url_bar has the focus, or it lost it with the keyboard while the suggestions stay open. */
        private boolean isSearchOpen(View decor) {
            boolean focused = cachedUrlBar != null && cachedUrlBar.hasFocus();
            if (cachedSuggestions != null && !cachedSuggestions.isAttachedToWindow()) cachedSuggestions = null;
            // The container is inflated by the first search, so there is nothing to look for before it.
            if (focused && cachedSuggestions == null) {
                cachedSuggestions = decor.findViewById(ID_OMNIBOX_SUGGESTIONS_CONTAINER);
            }
            return focused || areSuggestionsShown(cachedSuggestions, null);
        }

        private boolean shouldForceShowBars(View decor) {
            if (decor == null) return true;
            if (flyoutOverlay != null && flyoutOverlay.isOpen()) return true;
            if (extensionQuickOverlay != null && extensionQuickOverlay.isOpen()) return true;
            if (tabContextFlyoutOverlay != null && tabContextFlyoutOverlay.isOpen()) return true;
            View tabHolder = (cachedTabHolder != null && cachedTabHolder.isAttachedToWindow())
                    ? cachedTabHolder : decor.findViewById(ID_TAB_SWITCHER_HOLDER);
            if (tabHolder != null && tabHolder.getVisibility() == View.VISIBLE
                    && tabHolder instanceof ViewGroup && ((ViewGroup) tabHolder).getChildCount() > 0) {
                return true;
            }
            View urlBar = (cachedUrlBar != null && cachedUrlBar.isAttachedToWindow())
                    ? cachedUrlBar : decor.findViewById(ID_URL_BAR);
            if (urlBar != null && urlBar.hasFocus()) return true;
            if (areSuggestionsShown(cachedSuggestions, null)) return true;
            View ntp = decor.findViewById(ID_NTP_CONTENT);
            if (ntp != null && ntp.isShown()) return true;
            return false;
        }

        /** Called on every Chromium BrowserControlsManager.notifyControlOffsetChanged() scroll frame. */
        void onChromiumControlsOffset(Object browserControlsManager, View controlContainer, int rawTopOffsetPx) {
            cachedControlContainer = controlContainer;
            if (browserControlsManager != null) {
                if (cachedBcmRef == null || cachedBcmRef.get() != browserControlsManager) {
                    cachedBcmRef = new java.lang.ref.WeakReference<Object>(browserControlsManager);
                }
                if (!bcmReflectInit) {
                    ensureBcmReflection(browserControlsManager);
                }
            }
            long now = SystemClock.uptimeMillis();
            if (rawTopOffsetPx != lastRawControlsOffset) {
                lastUserInteractionMs = now;
            }
            Window w = activity.getWindow();
            View decor = (w != null) ? w.getDecorView() : null;

            if (shouldForceShowBars(decor)) {
                controlsAccumDownPx = 0f;
                controlsAccumUpPx = 0f;
                lastRawControlsOffset = rawTopOffsetPx;
                setBarsHiddenByScroll(false, "controls-forceShow");
                applyClampedTopTranslation();
                return;
            }

            int delta = rawTopOffsetPx - lastRawControlsOffset;
            lastRawControlsOffset = rawTopOffsetPx;
            if (Math.abs(delta) > dp(activity, 24)) {
                // Discontinuous compositor offset jump (e.g. navigation commit or state push):
                // reset effective-Y baseline so onWebPageScrollChanged never misreads it as an opposite scroll!
                lastEffYAtWebUpdate = Integer.MIN_VALUE;
            }
            int liveContentOff = getLiveContentOffsetPx();
            if (lastContentOffSample < 0 || liveContentOff < lastContentOffSample) {
                lastContentOffDecreaseMs = now;
            }
            lastContentOffSample = liveContentOff;
            syncInitialBlurHeaderLive(liveContentOff, true);
            blurController.update();

            if (!lockedEdgeToEdgeForPage && liveContentOff <= 8
                    && lastWebScrollYPx > Math.max(36, getLiveTopControlsHeightPx() / 4)) {
                lockedEdgeToEdgeForPage = true;
                pushChromiumBrowserControls(true, false, false);
            }
            // While initial scroll is smoothly collapsing Blink's contentOff (320 -> 0), keep the address bar
            // pinned at y = 0 so the mirrored initial blur glides seamlessly into live hardware blur!
            if (!lockedEdgeToEdgeForPage && liveContentOff > 12 && !barsHiddenByScroll) {
                controlsAccumDownPx = 0f;
                controlsAccumUpPx = 0f;
                applyClampedTopTranslation();
                return;
            }

            // Kill Chromium's post-collapse bounce (contentOff jumping 0 -> +13 -> 317 right after
            // hitting 0 while barsHiddenByScroll == true and user is NOT scrolling upward).
            if (barsHiddenByScroll && delta > 0 && lastScrollDir < 0 && !shouldForceShowBars(decor)
                    && hideReassertCount < 3 && (now - lastPushHideMs >= 160L)) {
                hideReassertCount++;
                pushChromiumBrowserControls(true, false, false);
                applyClampedTopTranslation();
                return;
            }

            // If the user's most recent scroll gesture was DOWNWARD (lastScrollDir < 0) and their finger is
            // NOT actively scrolling up, ANY positive delta (or bounce back to rawTopOffsetPx == 0)
            // from Chromium's BrowserControlsManager is a synthetic compositor snap-back and MUST NOT cancel hiding!
            boolean activeFinger = isFingerDown || webFingerDown;
            boolean syntheticSnapBack = barsHiddenByScroll
                    && lastScrollDir < 0
                    && !activeFinger;

            // Only auto-reveal at scroll-top (rawTopOffsetPx >= -2) when NOT a synthetic post-downward snap-back
            if (rawTopOffsetPx >= -2) {
                controlsAccumDownPx = 0f;
                controlsAccumUpPx = 0f;
                if (!syntheticSnapBack && lastScrollDir >= 0) {
                    setBarsHiddenByScroll(false, "controls-top");
                }
                applyClampedTopTranslation();
                return;
            }

            float hideThresh = dpF(activity, HIDE_SCROLL_THRESHOLD_DP);
            float deadzone = dpF(activity, UP_JITTER_DEADZONE_DP);
            float revealThresh = dpF(activity, REVEAL_SCROLL_THRESHOLD_DP);
            int headerH = controlContainer.getHeight();

            if (delta < 0) {
                // Scrolling down: ignore synthetic/programmatic cold-start offset jumps without user touch!
                if (!activeFinger && (now - lastTouchUpMs > 1400L)) {
                    controlsAccumDownPx = 0f;
                    applyClampedTopTranslation();
                    return;
                }
                controlsAccumDownPx += (-delta);
                if (controlsAccumDownPx > dpF(activity, 6f)) {
                    controlsAccumUpPx = 0f;
                }
                if (!barsHiddenByScroll && (controlsAccumDownPx >= hideThresh
                        || (headerH > 0 && rawTopOffsetPx <= -(headerH - dp(activity, 12))))) {
                    controlsAccumDownPx = 0f;
                    controlsAccumUpPx = 0f;
                    lastScrollDir = -1;
                    lastHideTriggerMs = now;
                    setBarsHiddenByScroll(true, "controls-down");
                }
            } else if (delta > 0 && !syntheticSnapBack && (activeFinger || lastScrollDir > 0)) {
                // Never let a compositor offset jump immediately after a downward hide trigger cancel hiding!
                if (barsHiddenByScroll && (now - lastHideTriggerMs < 450L || lastScrollDir < 0)) {
                    controlsAccumUpPx = 0f;
                } else {
                    // Scrolling up: enforce 12dp micro-jitter deadzone so finger lift never cancels hide
                    controlsAccumUpPx += delta;
                    if (controlsAccumUpPx > deadzone) {
                        controlsAccumDownPx = 0f;
                    }
                    if (barsHiddenByScroll && controlsAccumUpPx >= revealThresh) {
                        controlsAccumUpPx = 0f;
                        controlsAccumDownPx = 0f;
                        lastScrollDir = 1;
                        setBarsHiddenByScroll(false, "controls-up");
                    }
                }
            }

            applyClampedTopTranslation();
        }

        void setBarsHiddenByScroll(boolean hide) {
            setBarsHiddenByScroll(hide, "direct");
        }

        void setBarsHiddenByScroll(boolean hide, String reason) {
            if (this.barsHiddenByScroll == hide) return;
            this.barsHiddenByScroll = hide;
            hideReassertCount = 0;
            Log.i(TAG, "autoHide -> " + hide + " (" + reason + ") rawTop=" + lastRawControlsOffset
                    + " contentOff=" + getLiveContentOffsetPx() + " scrollY=" + lastWebScrollYPx);
            boolean forceShown = !hide && ("web-reset-top".equals(reason)
                    || "url-nav".equals(reason)
                    || "controls-top".equals(reason)
                    || reason.endsWith("-forceShow")
                    || "direct".equals(reason));
            pushChromiumBrowserControls(hide, true, forceShown);
            removeCallbacks(verifyHiddenSettledRunnable);
            if (hide) {
                postDelayed(verifyHiddenSettledRunnable, 320L);
            }
            if (hide && flyoutOverlay != null && flyoutOverlay.isOpen()) {
                flyoutOverlay.dismiss();
            }
            if (hide && extensionQuickOverlay != null && extensionQuickOverlay.isOpen()) {
                extensionQuickOverlay.dismiss();
            }
            final View cc = cachedControlContainer;
            if (!hide && cc != null && cc.getVisibility() == View.INVISIBLE) {
                cc.setVisibility(View.VISIBLE);
            }
            int headerH = (cc != null && cc.getHeight() > 0) ? cc.getHeight() : dp(activity, 108);
            int navH = (getHeight() > 0) ? getHeight() : (circleSizePx + dp(activity, 10) + currentBottomPadPx);

            final float startTop = (cc != null) ? cc.getTranslationY() : currentTopTransY;
            final float endTop = hide ? -(headerH + dpF(activity, 12f)) : 0f;
            final float startBot = currentBotTransY;
            final float endBot = hide ? (navH + dpF(activity, 16f)) : 0f;

            if (barsAutoHideAnim != null && barsAutoHideAnim.isRunning()) {
                barsAutoHideAnim.cancel();
            }
            barsAutoHideAnim = ValueAnimator.ofFloat(0f, 1f);
            barsAutoHideAnim.setDuration(hide ? 260L : 340L);
            barsAutoHideAnim.setInterpolator(hide ? new DecelerateInterpolator(1.6f) : ECHO_SPRING_INTERPOLATOR);
            barsAutoHideAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator anim) {
                    float f = (Float) anim.getAnimatedValue();
                    currentTopTransY = startTop + (endTop - startTop) * f;
                    currentBotTransY = startBot + (endBot - startBot) * f;
                    if (cachedControlContainer != null) {
                        cachedControlContainer.setTranslationY(computeClampedTopTransY());
                    }
                    setTranslationY(currentBotTransY);
                    blurController.update();
                }
            });
            barsAutoHideAnim.start();
        }

        /** Returns Chromium's active ShrinkExpandImageView (Ljfe) inside HubContainerView, or null at rest. */
        private static View findHubShrinkExpandView(View tabHolder) {
            if (!(tabHolder instanceof ViewGroup)) return null;
            ViewGroup th = (ViewGroup) tabHolder;
            for (int i = 0; i < th.getChildCount(); i++) {
                View hc = th.getChildAt(i);
                if (hc instanceof ViewGroup) {
                    ViewGroup hcg = (ViewGroup) hc;
                    for (int j = 0; j < hcg.getChildCount(); j++) {
                        View sub = hcg.getChildAt(j);
                        if (sub instanceof ImageView && sub.getVisibility() == View.VISIBLE) {
                            return sub;
                        }
                    }
                }
            }
            return null;
        }

        private float lastHubToolbarAlpha = -1f;
        private boolean hubTransitionExpanding = false;
        private boolean hubTransitionWallpaperedNtp = false;
        private boolean optimisticLeavingHub = false;
        private long optimisticLeavingHubMs = 0L;

        // v9.6 Section 3 (Bug 2): Full-bleed live NTP bridge covering Chromium's 35ms StaticTabSceneLayer
        // white-top-bar / +260px shift gap between NewTabPage.hide() and ShrinkExpandImageView visibility.
        private static final String NTP_SHRINK_BRIDGE_TAG = "obreeze_ntp_shrink_bridge";
        private ImageView ntpShrinkBridgeView = null;
        private Bitmap ntpShrinkBridgeBmp = null;
        private long ntpShrinkBridgeInstalledMs = 0L;
        private final Runnable removeBridgeFailsafe = new Runnable() {
            @Override
            public void run() {
                removeNtpShrinkBridge();
            }
        };

        private void installNtpShrinkBridge(View decor) {
            removeNtpShrinkBridge();
            if (!(decor instanceof ViewGroup)) return;
            try {
                View wpView = decor.findViewWithTag(ObreezeCustomizeEngine.NTP_WALLPAPER_TAG);
                View ntpHost = (wpView != null && wpView.getParent() instanceof View)
                        ? (View) wpView.getParent()
                        : findActiveNtpContainer(decor);
                if (ntpHost == null || ntpHost.getWidth() <= 0 || ntpHost.getHeight() <= 0) return;

                ViewGroup decorGroup = (ViewGroup) decor;
                int w = ntpHost.getWidth();
                int h = ntpHost.getHeight();
                Bitmap snap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(snap);
                ntpHost.draw(c);

                // Attach directly to CouiLiquidGlassNavBar's parent (android.R.id.content) right BELOW
                // CouiLiquidGlassNavBar so it sits above CompositorView / StaticTabSceneLayer / Hub gap
                // at exact y=0 while keeping the floating bottom nav bar 100% visible on every frame!
                ViewGroup bridgeParent = (getParent() instanceof ViewGroup)
                        ? (ViewGroup) getParent()
                        : (ViewGroup) decor;
                int[] hostLoc = new int[2];
                int[] parentLoc = new int[2];
                ntpHost.getLocationInWindow(hostLoc);
                bridgeParent.getLocationInWindow(parentLoc);

                ImageView bridge = new ImageView(activity);
                bridge.setTag(NTP_SHRINK_BRIDGE_TAG);
                bridge.setScaleType(ImageView.ScaleType.FIT_XY);
                bridge.setImageBitmap(snap);
                bridge.setClickable(false);
                bridge.setFocusable(false);
                bridge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
                lp.leftMargin = hostLoc[0] - parentLoc[0];
                lp.topMargin = hostLoc[1] - parentLoc[1];
                int navIdx = bridgeParent.indexOfChild(this);
                int insertIdx = (navIdx >= 0) ? navIdx : bridgeParent.getChildCount();
                bridgeParent.addView(bridge, insertIdx, lp);

                ntpShrinkBridgeView = bridge;
                ntpShrinkBridgeBmp = snap;
                ntpShrinkBridgeInstalledMs = SystemClock.uptimeMillis();
                removeCallbacks(removeBridgeFailsafe);
                postDelayed(removeBridgeFailsafe, 450L);
                Log.i(TAG, "Installed NTP shrink bridge " + w + "x" + h + " at (" + lp.leftMargin + "," + lp.topMargin + ") idx=" + insertIdx + "/" + navIdx);
            } catch (Throwable t) {
                Log.w(TAG, "installNtpShrinkBridge err", t);
                removeNtpShrinkBridge();
            }
        }

        private void removeNtpShrinkBridge() {
            removeCallbacks(removeBridgeFailsafe);
            if (ntpShrinkBridgeView != null) {
                try {
                    ntpShrinkBridgeView.setVisibility(View.GONE);
                    ntpShrinkBridgeView.setImageDrawable(null);
                    ViewParent p = ntpShrinkBridgeView.getParent();
                    if (p instanceof ViewGroup) {
                        ((ViewGroup) p).removeView(ntpShrinkBridgeView);
                    }
                } catch (Throwable ignored) {}
                ntpShrinkBridgeView = null;
            }
            if (ntpShrinkBridgeBmp != null) {
                try {
                    if (!ntpShrinkBridgeBmp.isRecycled()) {
                        ntpShrinkBridgeBmp.recycle();
                    }
                } catch (Throwable ignored) {}
                ntpShrinkBridgeBmp = null;
            }
            ntpShrinkBridgeInstalledMs = 0L;
        }

        /**
         * Sprint 4 (Fixes B & C): Fires synchronously on literal frame 0 when Hub shrink/expand begins
         * (from rhg.smali OR Home/Tabs/NewTab tap), eliminating the ~312ms delayed Tabs->Home pill
         * slide and '+' -> '<-' morph lag!
         */
        void onHubTransitionStarting(boolean isShrink, boolean isWallpaperedNtp) {
            hubTransitionWallpaperedNtp = isWallpaperedNtp;
            if (!isShrink) {
                // Tabs -> Home / Webpage: immediately morph '+' -> '<-' & slide Tabs -> Home on frame 0!
                optimisticLeavingHub = true;
                optimisticLeavingHubMs = SystemClock.uptimeMillis();
                setLeftBackToAddTarget(false);
                if (selectedCenterIndex == 2) {
                    centerPillView.setSelectedIndexAnimated(1);
                }
            } else {
                // Home / Webpage -> Tabs: immediately morph '<-' -> '+' & slide -> Tabs on frame 0!
                optimisticLeavingHub = false;
                setLeftBackToAddTarget(true);
                if (selectedCenterIndex != 2) {
                    centerPillView.setSelectedIndexAnimated(2);
                }
            }
            leftCircleView.invalidate();
            centerPillView.invalidate();
        }

        private final ViewTreeObserver.OnPreDrawListener preDrawListener = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                Window w = activity.getWindow();
                if (w != null) {
                    View decor = w.getDecorView();
                    long now = SystemClock.uptimeMillis();
                    boolean stateChanged = false;

                    // Sprint 4 (Fix D): Detect live system Light <-> Dark theme toggle immediately
                    boolean liveDark = isDarkMode(activity);
                    sNtpDarkForThumb = liveDark;
                    if (liveDark != isDark) {
                        updateTheme();
                        stateChanged = true;
                        viewBackdropValid = false;
                        viewBackdropDirty = true;
                        lastViewScrollHash = 0;
                        initialBlurEngine.invalidateAndClear();
                        styleNtpColors(activity, decor, isDark);
                        decor.post(new Runnable() {
                            @Override
                            public void run() {
                                invalidateAndRecaptureNtpThumbnails(activity);
                            }
                        });
                    }

                    // Sprint 4 (Fix A): Hard guard so floating nav bar NEVER appears over Customize overlay
                    boolean customizeOpenNow = ObreezeCustomizeEngine.isOverlayOpen(activity);
                    if (customizeOpenNow != hiddenByCustomize) {
                        setCustomizeOverlayHidden(customizeOpenNow);
                        stateChanged = true;
                    }
                    if (customizeOpenNow) {
                        ObreezeCustomizeEngine.bringOverlayToFrontIfOpen(activity);
                        blurController.setBlurSuppressed(true);
                        blurController.update();
                        return true;
                    }

                    if (cachedControlContainer == null || !cachedControlContainer.isAttachedToWindow()) {
                        cachedControlContainer = decor.findViewById(ID_CONTROL_CONTAINER);
                        if (cachedControlContainer != null) {
                            stateChanged = true;
                        }
                    }
                    if (cachedTabHolder == null || !cachedTabHolder.isAttachedToWindow()) {
                        cachedTabHolder = decor.findViewById(ID_TAB_SWITCHER_HOLDER);
                        if (cachedTabHolder instanceof ViewGroup
                                && !TAB_HOLDER_GUARD_TAG.equals(cachedTabHolder.getTag())) {
                            final ViewGroup thGroup = (ViewGroup) cachedTabHolder;
                            thGroup.setTag(TAB_HOLDER_GUARD_TAG);
                            thGroup.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                                @Override
                                public void onChildViewAdded(View parent, View child) {
                                    // Round 17: Strip Material You slate-blue tint SYNCHRONOUSLY before frame 0 draws!
                                    try {
                                        enforceTabSwitcherNoBlueFast(activity, thGroup, isDark);
                                        styleTabSwitcherColors(activity, thGroup, isDark);
                                    } catch (Throwable ignored) {}
                                }

                                @Override
                                public void onChildViewRemoved(View parent, View child) {}
                            });
                        }
                    }
                    if (cachedUrlBar == null || !cachedUrlBar.isAttachedToWindow()) {
                        View uv = decor.findViewById(ID_URL_BAR);
                        cachedUrlBar = (uv instanceof TextView) ? (TextView) uv : null;
                    }

                    View tabHolder = cachedTabHolder;
                    boolean nowInTabSwitcher = (tabHolder != null && tabHolder.getVisibility() == View.VISIBLE
                            && tabHolder instanceof ViewGroup && ((ViewGroup) tabHolder).getChildCount() > 0);
                    // Sprint 3 Pass 2: Direction-aware zero-ghosting pre-draw sync on EVERY Hub frame:
                    //  - Shrink (Home/Webpage -> Tabs): keep hubMain transparent on frame 0 before Ljfe attaches
                    //    (zero blank flash), then ramp hubMain swiftly to 1.0 behind shrinking card (zero double text).
                    //  - Expand (Tabs -> Home/Webpage): keep hubMain opaque while Ljfe is small down in the grid
                    //    (zero double "Search" peeking above card), fade top blur swiftly, and dissolve hubMain
                    //    cleanly to 0.0 as Ljfe sweeps past y=620->335 so live wallpaper / frosted address bar
                    //    at y=0..317 meets Ljfe seamlessly with ZERO white bar and ZERO vertical jump!
                    if (nowInTabSwitcher) {
                        enforceTabSwitcherNoBlueFast(activity, tabHolder, isDark);
                        View ljfe = findHubShrinkExpandView(tabHolder);
                        View hubToolbar = tabHolder.findViewById(ID_HUB_TOOLBAR);
                        View hubMain = tabHolder.findViewById(ID_HUB_MAIN_CONTAINER);
                        if (hubMain != null) {
                            View bv = hubMain.findViewWithTag(HUB_TOP_BLUR_TAG);
                            boolean toolbarFading = (hubToolbar != null)
                                    && (hubToolbar.getVisibility() != View.VISIBLE || hubToolbar.getAlpha() < 0.995f);
                            if (ljfe != null || toolbarFading) {
                                float htAlpha = (hubToolbar != null && hubToolbar.getVisibility() == View.VISIBLE)
                                        ? hubToolbar.getAlpha() : 0f;
                                boolean prevExpanding = hubTransitionExpanding;
                                if (lastHubToolbarAlpha < 0f) {
                                    hubTransitionExpanding = (htAlpha > 0.5f);
                                } else if (htAlpha < lastHubToolbarAlpha - 0.005f) {
                                    hubTransitionExpanding = true;
                                } else if (htAlpha > lastHubToolbarAlpha + 0.005f) {
                                    hubTransitionExpanding = false;
                                }
                                lastHubToolbarAlpha = htAlpha;
                                if (hubTransitionExpanding && !prevExpanding && !optimisticLeavingHub) {
                                    onHubTransitionStarting(false, hubTransitionWallpaperedNtp);
                                }

                                float mainFade;
                                float blurFade;
                                if (hubTransitionExpanding) {
                                    float norm = Math.max(0f, Math.min(1f, (htAlpha - 0.12f) / 0.88f));
                                    blurFade = norm * norm;
                                    if (hubTransitionWallpaperedNtp && ljfe != null) {
                                        // Fix B: Ljfe expands to exact [0, 0, w, h] matching full-bleed NTP 1:1;
                                        // keep hubMain opaque behind Ljfe so zero double "Search" ever peeks through!
                                        mainFade = 1f;
                                    } else if (ljfe != null && ljfe.getHeight() > 0) {
                                        float curTop = ljfe.getTop() + ljfe.getTranslationY()
                                                + ljfe.getPivotY() * (1f - ljfe.getScaleY());
                                        float topSpan = dpF(activity, 95f);
                                        float topFloor = (cachedControlContainer != null && cachedControlContainer.getHeight() > 0)
                                                ? cachedControlContainer.getHeight() + dpF(activity, 8f)
                                                : dpF(activity, 108f);
                                        float posFade = Math.max(0f, Math.min(1f, (curTop - topFloor) / topSpan));
                                        mainFade = Math.min(1f, posFade * posFade);
                                        if (htAlpha < 0.10f) mainFade = 0f;
                                    } else {
                                        mainFade = blurFade;
                                    }
                                } else {
                                    // Entering Tab Switcher (Shrink)
                                    if (ljfe == null) {
                                        mainFade = 0f;
                                        blurFade = 0f;
                                    } else if (hubTransitionWallpaperedNtp) {
                                        // Fix B: Ljfe starts at exact [0, 0, w, h] covering live NTP 100%;
                                        // make hubMain opaque immediately behind shrinking card -> ZERO double "Search"!
                                        mainFade = 1f;
                                        blurFade = Math.max(0f, Math.min(1f, htAlpha * 1.25f));
                                    } else {
                                        mainFade = Math.max(0f, Math.min(1f, 0.35f + htAlpha * 1.45f));
                                        blurFade = Math.max(0f, Math.min(1f, htAlpha * 1.25f));
                                    }
                                }
                                if (Math.abs(hubMain.getAlpha() - mainFade) > 0.005f) {
                                    hubMain.setAlpha(mainFade);
                                }
                                if (bv != null && Math.abs(bv.getAlpha() - blurFade) > 0.005f) {
                                    bv.setAlpha(blurFade);
                                }
                                if (ntpShrinkBridgeView != null) {
                                    boolean ljfeReady = (ljfe instanceof ImageView)
                                            && ljfe.getWidth() > 0 && ljfe.getHeight() > 0
                                            && ((ImageView) ljfe).getDrawable() != null;
                                    if (ljfeReady || (now - ntpShrinkBridgeInstalledMs > 450L)) {
                                        Log.i(TAG, "Removing NTP shrink bridge dt=" + (now - ntpShrinkBridgeInstalledMs)
                                                + "ms ljfeReady=" + ljfeReady
                                                + (ljfe != null ? (" ljfeTop=" + ljfe.getTop() + " ty=" + ljfe.getTranslationY() + " sx=" + ljfe.getScaleX()) : ""));
                                        removeNtpShrinkBridge();
                                    }
                                }
                                boolean ntpWpNow = styleNtpColors(activity, decor, isDark);
                                if (cachedControlContainer != null) {
                                    boolean urlFocNow = isSearchOpen(decor);
                                    float wantCcA = (ntpWpNow && !lastFullscreenState && !urlFocNow) ? 0f : 1f;
                                    if (cachedControlContainer.getAlpha() != wantCcA) {
                                        cachedControlContainer.setAlpha(wantCcA);
                                    }
                                }
                            } else {
                                lastHubToolbarAlpha = -1f;
                                if (hubMain.getAlpha() != 1f) hubMain.setAlpha(1f);
                                if (bv != null && bv.getAlpha() != 1f) bv.setAlpha(1f);
                                // Keep bridge up during the initial 0..180ms pre-animation gap before Ljfe attaches/fades
                                if (ntpShrinkBridgeView != null && (now - ntpShrinkBridgeInstalledMs > 180L)) {
                                    Log.i(TAG, "Removing NTP shrink bridge (settled) dt=" + (now - ntpShrinkBridgeInstalledMs) + "ms");
                                    removeNtpShrinkBridge();
                                }
                            }
                        }
                    } else {
                        lastHubToolbarAlpha = -1f;
                        if (ntpShrinkBridgeView != null && (now - ntpShrinkBridgeInstalledMs > 450L)) {
                            removeNtpShrinkBridge();
                        }
                    }
                    if (optimisticLeavingHub && nowInTabSwitcher && (now - optimisticLeavingHubMs > 900L)) {
                        // Safety rollback only if Hub exit was somehow cancelled and Hub remained open
                        optimisticLeavingHub = false;
                        setLeftBackToAddTarget(true);
                        if (selectedCenterIndex != 2) {
                            centerPillView.setSelectedIndexAnimated(2);
                        }
                    }
                    if (nowInTabSwitcher != inTabSwitcher) {
                        inTabSwitcher = nowInTabSwitcher;
                        stateChanged = true;
                        if (inTabSwitcher) {
                            optimisticLeavingHub = false;
                            setLeftBackToAddTarget(true);
                            centerPillView.setSelectedIndexAnimated(2); // Tabs active (120Hz spring bounce)
                            viewBackdropDirty = true;
                            lastViewScrollHash = 0;
                            styleTabSwitcherColors(activity, tabHolder, isDark);
                        } else {
                            optimisticLeavingHub = false;
                            hubTransitionWallpaperedNtp = false;
                            removeNtpShrinkBridge();
                            setLeftBackToAddTarget(false);
                            viewBackdropValid = false;
                            viewBackdropDirty = true;
                            lockedEdgeToEdgeForPage = false;
                            initialBlurEngine.invalidateAndClear();
                            if (tabContextFlyoutOverlay != null && tabContextFlyoutOverlay.isOpen()) {
                                tabContextFlyoutOverlay.dismiss();
                            }
                            if (selectedCenterIndex == 2) {
                                centerPillView.setSelectedIndexAnimated(1); // Return to Home (120Hz spring bounce)
                            }
                            boolean ntpWpNow = styleNtpColors(activity, decor, isDark);
                            if (cachedControlContainer != null) {
                                boolean urlFocNow = isSearchOpen(decor);
                                float wantCcA = (ntpWpNow && !lastFullscreenState && !urlFocNow) ? 0f : 1f;
                                if (cachedControlContainer.getAlpha() != wantCcA) {
                                    cachedControlContainer.setAlpha(wantCcA);
                                }
                            }
                        }
                        leftCircleView.invalidate();
                        centerPillView.invalidate();
                        rightCircleView.invalidate();
                        if (flyoutOverlay != null) flyoutOverlay.invalidateCard();
                        if (extensionQuickOverlay != null) extensionQuickOverlay.invalidateCircle();
                        if (tabContextFlyoutOverlay != null) tabContextFlyoutOverlay.invalidateCard();
                    }

                    // Detect New Tab Page (NTP) so BOTH bottom nav bar & flyout menu get real vibrant frosted glass blur on NTP!
                    View ntpContainer = !inTabSwitcher ? findActiveNtpContainer(decor) : null;
                    boolean nowInNtp = (ntpContainer != null);
                    if (nowInNtp != inNtp) {
                        inNtp = nowInNtp;
                        stateChanged = true;
                        viewBackdropValid = false;
                        viewBackdropDirty = true;
                        lastViewScrollHash = 0;
                        if (!inNtp) {
                            lockedEdgeToEdgeForPage = false;
                            initialBlurEngine.invalidateAndClear();
                        }
                        // Sprint 3: Apply NTP wallpaper & hide opaque control_container synchronously on frame 0
                        // (eliminates 1-frame white flash on direct Webpage -> Home transitions!)
                        boolean ntpWpNow = styleNtpColors(activity, decor, isDark);
                        if (cachedControlContainer != null) {
                            boolean urlFocNow = isSearchOpen(decor);
                            float wantCcA = (ntpWpNow && !lastFullscreenState && !urlFocNow) ? 0f : 1f;
                            if (cachedControlContainer.getAlpha() != wantCcA) {
                                cachedControlContainer.setAlpha(wantCcA);
                            }
                        }
                        leftCircleView.invalidate();
                        centerPillView.invalidate();
                        rightCircleView.invalidate();
                        if (flyoutOverlay != null) flyoutOverlay.invalidateCard();
                        if (extensionQuickOverlay != null) extensionQuickOverlay.invalidateCircle();
                    }
                    View hubPaneHostCont = (inTabSwitcher && tabHolder != null)
                            ? tabHolder.findViewById(ID_HUB_PANE_HOST_CONTAINER) : null;
                    activeBackdropSource = inTabSwitcher
                            ? (hubPaneHostCont != null ? hubPaneHostCont : tabHolder)
                            : (inNtp ? ntpContainer : null);

                    boolean isFullscreen = false;
                    if (Build.VERSION.SDK_INT >= 30) {
                        WindowInsets wi = decor.getRootWindowInsets();
                        if (wi != null && !wi.isVisible(WindowInsets.Type.statusBars())) {
                            isFullscreen = true;
                        }
                    }
                    if (isFullscreen != lastFullscreenState) {
                        lastFullscreenState = isFullscreen;
                        setFullscreenHidden(isFullscreen);
                        stateChanged = true;
                    }

                    // Search mode lasts until its suggestions are gone, not until the keyboard is.
                    boolean urlFocused = isSearchOpen(decor);
                    if (urlFocused != lastUrlFocused) {
                        lastUrlFocused = urlFocused;
                        if (urlFocused) lastUserInteractionMs = now;
                        stateChanged = true;
                    }
                    if (!urlFocused && cachedUrlBar != null) {
                        CharSequence cs = cachedUrlBar.getText();
                        String urlStr = (cs != null) ? cs.toString() : "";
                        if (!urlStr.equals(lastObservedUrl)) {
                            String prevBase = stripUrlFragment(lastObservedUrl);
                            String nextBase = stripUrlFragment(urlStr);
                            boolean navigatedToNewPage = !nextBase.isEmpty() && !prevBase.equals(nextBase);
                            lastObservedUrl = urlStr;
                            cachedIsMediaUrl = isVideoMediaUrl(urlStr);
                            lastUserInteractionMs = now;
                            stateChanged = true;
                            if (navigatedToNewPage) {
                                lastEffYAtWebUpdate = Integer.MIN_VALUE;
                                lastWebScrollYPx = 0;
                                lockedEdgeToEdgeForPage = false;
                                initialBlurEngine.invalidateAndClear();
                                pushChromiumBrowserControls(false, false, true);
                                if (barsHiddenByScroll) {
                                    setBarsHiddenByScroll(false, "url-nav");
                                }
                                int curOff = getLiveContentOffsetPx();
                                Object tabNow = getActiveTabFromBcm();
                                if (curOff >= 24 && isEligibleWebTab(tabNow)) {
                                    initialBlurEngine.scheduleEventCapture(activity, tabNow, curOff, getLiveTopControlsHeightPx(), true);
                                }
                            }
                        }
                    }

                    boolean flyoutOpen = (flyoutOverlay != null && (flyoutOverlay.isOpen() || flyoutOverlay.isAnimating()));
                    if (flyoutOpen != lastFlyoutOpen) {
                        lastFlyoutOpen = flyoutOpen;
                        if (flyoutOpen) {
                            lastUserInteractionMs = now;
                            if (isInViewBackdropMode()) viewBackdropDirty = true;
                        }
                        stateChanged = true;
                    }
                    boolean extQuickOpen = (extensionQuickOverlay != null
                            && (extensionQuickOverlay.isOpen() || extensionQuickOverlay.isAnimating()));
                    if (extQuickOpen != lastExtQuickOpen) {
                        lastExtQuickOpen = extQuickOpen;
                        if (extQuickOpen) {
                            lastUserInteractionMs = now;
                            if (isInViewBackdropMode()) viewBackdropDirty = true;
                        }
                        stateChanged = true;
                    }
                    boolean tabCtxOpen = (tabContextFlyoutOverlay != null
                            && (tabContextFlyoutOverlay.isOpen() || tabContextFlyoutOverlay.isAnimating()));
                    if (tabCtxOpen != lastTabCtxOpen) {
                        lastTabCtxOpen = tabCtxOpen;
                        if (tabCtxOpen) {
                            lastUserInteractionMs = now;
                            if (isInViewBackdropMode()) viewBackdropDirty = true;
                        }
                        stateChanged = true;
                    }
                    boolean closeAllOpen = (closeAllDialogOverlay != null
                            && (closeAllDialogOverlay.isOpen() || closeAllDialogOverlay.isAnimating()));
                    boolean ctxMenuOpen = CouiContextMenuEnhancer.isContextMenuActive();
                    boolean anyOverlayOpen = flyoutOpen || extQuickOpen || tabCtxOpen || closeAllOpen || ctxMenuOpen;

                    if ((now - createdAtMs >= 600L) && (stateChanged || (now - lastVideoCheckMs >= 350L))) {
                        lastVideoCheckMs = now;
                        boolean winKeepOn = (w.getAttributes() != null
                                && (w.getAttributes().flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0);
                        boolean viewKeepOn = !winKeepOn && !isInViewBackdropMode() && !cachedIsMediaUrl
                                && hasKeepScreenOnView(decor, 0);
                        boolean audioPlaying = false;
                        if (!cachedIsMediaUrl && !winKeepOn && !viewKeepOn && !isInViewBackdropMode()) {
                            AudioManager am = getLazyAudioManager();
                            if (am != null) {
                                try {
                                    audioPlaying = am.isMusicActive();
                                } catch (Throwable ignored) {}
                            }
                        }
                        cachedMediaActive = cachedIsMediaUrl || winKeepOn || viewKeepOn || audioPlaying;
                    }

                    // Suppress SurfaceControl GPU blur during video playback, fullscreen, Tab Switcher, or NTP
                    // (Tab Switcher & NTP use real-time hardware RenderNode vibrant frosted blur instead!)
                    boolean suppressBlur = isFullscreen
                            || isInViewBackdropMode()
                            || (!anyOverlayOpen && !urlFocused && (
                                    cachedIsMediaUrl
                                    || (cachedMediaActive && (now - lastUserInteractionMs >= 1200L))
                               ));
                    if (cachedMediaActive && !suppressBlur && !anyOverlayOpen && !urlFocused && !isInViewBackdropMode() && !isFullscreen) {
                        removeCallbacks(mediaBlurRecheckRunnable);
                        long waitMs = Math.max(100L, 1250L - (now - lastUserInteractionMs));
                        postDelayed(mediaBlurRecheckRunnable, waitMs);
                    }
                    blurController.setDarkMode(isDark);
                    blurController.setBlurSuppressed(suppressBlur);

                    // Synchronize progressive top header vs floating omnibox glass blur slots
                    if (!suppressBlur && !nowInTabSwitcher && !isFullscreen) {
                        if (urlFocused) {
                            blurController.setSlot(SurfaceViewBlurController.SLOT_ADDRESS_BAR, null, -1f, 0);
                            View locV = decor.findViewById(ID_LOCATION_BAR);
                            blurController.setSlot(SurfaceViewBlurController.SLOT_LOCATION_CAPSULE, locV, 0f, 18);
                            blurController.setSlot(SurfaceViewBlurController.SLOT_OMNIBOX_BACKDROP, decor, -1f, 16);
                            View dropV = decor.findViewById(ID_OMNIBOX_SUGGESTIONS_DROPDOWN);
                            blurController.setSlot(SurfaceViewBlurController.SLOT_OMNIBOX_CARD, dropV, 22f, 20);
                        } else {
                            blurController.setSlot(SurfaceViewBlurController.SLOT_ADDRESS_BAR, cachedControlContainer, -1f, 13);
                            blurController.setSlot(SurfaceViewBlurController.SLOT_LOCATION_CAPSULE, null, 0f, 0);
                            blurController.setSlot(SurfaceViewBlurController.SLOT_OMNIBOX_BACKDROP, null, -1f, 0);
                            blurController.setSlot(SurfaceViewBlurController.SLOT_OMNIBOX_CARD, null, 0f, 0);
                        }
                    } else {
                        blurController.setSlot(SurfaceViewBlurController.SLOT_ADDRESS_BAR, null, -1f, 0);
                        blurController.setSlot(SurfaceViewBlurController.SLOT_LOCATION_CAPSULE, null, 0f, 0);
                        blurController.setSlot(SurfaceViewBlurController.SLOT_OMNIBOX_BACKDROP, null, -1f, 0);
                        blurController.setSlot(SurfaceViewBlurController.SLOT_OMNIBOX_CARD, null, 0f, 0);
                    }

                    syncNtpSearchBlur(urlFocused && inNtp && !isFullscreen ? findNtpPageOnly(decor) : null);

                    if (barsHiddenByScroll && shouldForceShowBars(decor)) {
                        setBarsHiddenByScroll(false);
                    }
                    // Hybrid BrowserControls + address-bar-initial-blur-engine sync:
                    // - Once scrolled mid-page (lockedEdgeToEdgeForPage), keep contentOff = 0 permanently (zero white slab).
                    // - At scrollY <= 4 (!lockedEdgeToEdgeForPage), ensure Blink expands contentOff -> headerH via SHOWN (1)
                    //   and then releases back to BOTH (3) once settled so downward scroll collapses smoothly with zero jump!
                    if (!isInViewBackdropMode() && !isFullscreen) {
                        int liveOff = getLiveContentOffsetPx();
                        int hdrH = getLiveTopControlsHeightPx();
                        if (lockedEdgeToEdgeForPage) {
                            if (liveOff > 2 && (now - lastPushHideMs >= 300L)) {
                                pushChromiumBrowserControls(true, false, false);
                            }
                        } else {
                            if (restoringTopControlsForPage && liveOff >= hdrH - 6) {
                                restoringTopControlsForPage = false;
                                pushChromiumBrowserControls(false, false, false);
                            } else if (!restoringTopControlsForPage && lastWebScrollYPx <= 4 && !barsHiddenByScroll
                                    && !isFingerDown && !webFingerDown && liveOff < hdrH - 12
                                    && (now - lastPushShownMs >= 450L) && (now - lastTouchUpMs >= 300L)) {
                                pushChromiumBrowserControls(false, true, true);
                            }
                        }
                        syncInitialBlurHeaderLive(liveOff, true);
                    } else {
                        syncInitialBlurHeaderLive(0, false);
                    }
                    if (cachedControlContainer != null) {
                        float clampedTopY = computeClampedTopTransY();
                        if (Math.abs(cachedControlContainer.getTranslationY() - clampedTopY) > 0.5f) {
                            cachedControlContainer.setTranslationY(clampedTopY);
                        }
                    }
                    if (Math.abs(getTranslationY() - currentBotTransY) > 0.5f) {
                        setTranslationY(currentBotTransY);
                    }

                    boolean prevBlurActive = blurController.isBlurActive();
                    blurController.update();
                    if (prevBlurActive != blurController.isBlurActive()) {
                        stateChanged = true;
                    }

                    long syncInterval = (urlFocused || isInViewBackdropMode()) ? 120L : 500L;
                    if (stateChanged || (now - lastToolbarSyncMs >= syncInterval)) {
                        lastToolbarSyncMs = now;
                        hideTopToolbarButtons(decor);
                        styleTopAddressBarGlass(activity, decor, isDark, blurController.isBlurActive());
                    }

                    // Drive RenderNode vibrant backdrop blur for BOTH Tab Switcher AND NTP strictly on
                    // entry / scroll / menu open / touch (ZERO 120fps idle loop -> 0% idle CPU!)
                    if (isInViewBackdropMode() && activeBackdropSource != null && !isRecordingViewBackdrop && isShown()) {
                        int scrollHash = computeViewBackdropScrollHash(activeBackdropSource);
                        boolean scrollChanged = (scrollHash != lastViewScrollHash);
                        boolean recentTouch = (now - lastUserInteractionMs < 450L);
                        if (!viewBackdropValid || viewBackdropDirty || scrollChanged
                                || (recentTouch && (now - lastViewBackdropMs >= 16L))) {
                            lastViewScrollHash = scrollHash;
                            recordViewBackdrop(activeBackdropSource);
                        }
                    }
                    return true;
                }
                blurController.update();
                return true;
            }
        };

        private AudioManager getLazyAudioManager() {
            if (!audioManagerInit) {
                audioManagerInit = true;
                try {
                    audioManager = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
                } catch (Throwable ignored) {}
            }
            return audioManager;
        }

        public CouiLiquidGlassNavBar(final Activity activity) {
            super(activity);
            this.activity = activity;
            this.isDark = isDarkMode(activity);
            this.blurController = new SurfaceViewBlurController(activity, this);
            setBackground(null);
            setClipChildren(false);
            setClipToPadding(false);

            int padH = sidePadding();
            int padT = dp(activity, 10);
            currentBottomPadPx = dp(activity, 24);
            setPadding(padH, padT, padH, currentBottomPadPx);

            this.circleSizePx = dp(activity, MiuixStyle.isEnabled() ? MiuixStyle.BAR_HEIGHT_DP : 58);
            this.expandedLeftWidthPx = circleSizePx + dp(activity, 54);
            int barHeight = circleSizePx;
            this.sideGapPx = dp(activity, 12);
            this.navShadowBlur = new BlurMaskFilter(dpF(activity, 10f), BlurMaskFilter.Blur.NORMAL);

            // 1. Detached Left COUI Frosted Circle (Back) -> Morphing Capsule ([+, Close All] in Tab Switcher)
            leftCircleView = new AccessoryCircleView(activity, true);
            LayoutParams leftLp = new LayoutParams(circleSizePx, barHeight, Gravity.START | Gravity.BOTTOM);
            addView(leftCircleView, leftLp);

            // 2. Floating Center COUI Frosted Pill ([Search, Home, Tabs] <-> [Home, Tabs])
            // MUST use Gravity.START | Gravity.BOTTOM (never CENTER_HORIZONTAL!) so asymmetric
            // leftMargin (124dp) vs rightMargin (70dp) during morph keeps exact 12dp gaps with ZERO overlap!
            centerPillView = new CenterCapsuleView(activity);
            LayoutParams centerLp = new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    barHeight,
                    Gravity.START | Gravity.BOTTOM
            );
            centerLp.leftMargin = circleSizePx + sideGapPx;
            centerLp.rightMargin = circleSizePx + sideGapPx;

            // 3. Detached Right COUI Frosted Circle (Menu)
            rightCircleView = new AccessoryCircleView(activity, false);
            LayoutParams rightLp = new LayoutParams(circleSizePx, barHeight, Gravity.END | Gravity.BOTTOM);
            addView(rightCircleView, rightLp);
            addView(centerPillView, centerLp);

            // Hardware-accelerated native COUI frosted blur slots (standard AOSP SurfaceControl blur
            // clipped strictly to inset height/2f circular capsule with 0 px corner bleed!)
            blurController.setSlot(SurfaceViewBlurController.SLOT_LEFT, leftCircleView, 0f, 20);
            blurController.setSlot(SurfaceViewBlurController.SLOT_CENTER, centerPillView, 0f, 20);
            blurController.setSlot(SurfaceViewBlurController.SLOT_RIGHT, rightCircleView, 0f, 20);
            final OnLayoutChangeListener morphBlurSync = new OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                    if (l != ol || t != ot || r != orr || b != ob) {
                        blurController.update();
                    }
                }
            };
            leftCircleView.addOnLayoutChangeListener(morphBlurSync);
            centerPillView.addOnLayoutChangeListener(morphBlurSync);
            rightCircleView.addOnLayoutChangeListener(morphBlurSync);

            setOnApplyWindowInsetsListener(new OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    int navBottom;
                    boolean imeVisible;
                    boolean fullscreenNow = false;
                    if (Build.VERSION.SDK_INT >= 30) {
                        navBottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                        imeVisible = insets.isVisible(WindowInsets.Type.ime());
                        fullscreenNow = !insets.isVisible(WindowInsets.Type.statusBars());
                    } else {
                        navBottom = insets.getSystemWindowInsetBottom();
                        imeVisible = navBottom > dp(v.getContext(), 120);
                    }
                    int hPad = sidePadding();
                    int tPad = dp(v.getContext(), 10);
                    currentBottomPadPx = Math.max(dp(v.getContext(), 18), navBottom + dp(v.getContext(), 6));
                    v.setPadding(hPad, tPad, hPad, currentBottomPadPx);
                    setImeHidden(imeVisible);
                    lastFullscreenState = fullscreenNow;
                    setFullscreenHidden(fullscreenNow);
                    if (flyoutOverlay != null) {
                        flyoutOverlay.updateAnchorMargin(currentBottomPadPx + circleSizePx + dp(v.getContext(), 10));
                    }
                    if (extensionQuickOverlay != null) {
                        extensionQuickOverlay.updateAnchorMargin(currentBottomPadPx + circleSizePx + dp(v.getContext(), 14));
                    }
                    return insets;
                }
            });
        }

        private int sidePadding() {
            return dp(activity, MiuixStyle.isEnabled() ? MiuixStyle.BAR_SIDE_DP : 16);
        }

        /** Give the bar its size after "Enable miuix navmenu" was switched. */
        private void resizeForStyle() {
            int size = dp(activity, MiuixStyle.isEnabled() ? MiuixStyle.BAR_HEIGHT_DP : 58);
            if (size == circleSizePx) return;
            circleSizePx = size;
            expandedLeftWidthPx = size + dp(activity, 54);
            setPadding(sidePadding(), getPaddingTop(), sidePadding(), currentBottomPadPx);
            for (View piece : new View[] {leftCircleView, centerPillView, rightCircleView}) {
                MarginLayoutParams layout = (MarginLayoutParams) piece.getLayoutParams();
                layout.height = size;
                if (piece == rightCircleView) layout.width = size;
                if (piece == centerPillView) layout.rightMargin = size + sideGapPx;
                piece.setLayoutParams(layout);
            }
            applyNavMorphGeometry(leftMorphPos);
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            // Draw soft outside-only COUI diffuse drop shadow strictly OUTSIDE each translucent frosted piece
            // via canvas.clipOutPath() so zero HWUI elevation white-box seam can ever bleed through the blur!
            drawPieceOutsideShadow(canvas, leftCircleView);
            drawPieceOutsideShadow(canvas, centerPillView);
            drawPieceOutsideShadow(canvas, rightCircleView);
            super.dispatchDraw(canvas);
        }

        private void drawPieceOutsideShadow(Canvas canvas, View piece) {
            if (piece == null || piece.getVisibility() != View.VISIBLE || piece.getAlpha() <= 0.05f) return;
            int pw = piece.getWidth();
            int ph = piece.getHeight();
            if (pw <= 0 || ph <= 0) return;
            float pl = piece.getLeft() + piece.getTranslationX();
            float pt = piece.getTop() + piece.getTranslationY();
            float pr = Math.min(pw, ph) * 0.5f;
            int baseA = isDark ? 0x42 : 0x18;
            int a = Math.max(0, Math.min(255, Math.round(baseA * piece.getAlpha())));
            if (a <= 0) return;
            int save = canvas.save();
            float sx = piece.getScaleX();
            float sy = piece.getScaleY();
            if (sx != 1f || sy != 1f) {
                canvas.scale(sx, sy, pl + piece.getPivotX(), pt + piece.getPivotY());
            }
            navShadowClip.rewind();
            navShadowRect.set(pl, pt, pl + pw, pt + ph);
            navShadowClip.addRoundRect(navShadowRect, pr, pr, Path.Direction.CW);
            canvas.clipOutPath(navShadowClip);
            navShadowPaint.setColor(Color.argb(a, 0, 0, 0));
            navShadowPaint.setMaskFilter(navShadowBlur);
            navShadowRect.offset(0f, dpF(activity, 3.5f));
            canvas.drawRoundRect(navShadowRect, pr, pr, navShadowPaint);
            canvas.restoreToCount(save);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnPreDrawListener(preDrawListener);
        }

        @Override
        protected void onDetachedFromWindow() {
            clearNtpSearchBlur();
            if (leftMorphAnimRunning) {
                leftMorphAnimRunning = false;
                Choreographer.getInstance().removeFrameCallback(leftMorphTick);
            }
            removeCallbacks(mediaBlurRecheckRunnable);
            removeCallbacks(verifyHiddenSettledRunnable);
            getViewTreeObserver().removeOnPreDrawListener(preDrawListener);
            initialBlurEngine.release();
            blurController.releaseAll();
            super.onDetachedFromWindow();
        }

        private void setImeHidden(boolean hide) {
            if (this.hiddenByIme == hide) return;
            this.hiddenByIme = hide;
            if (hide && flyoutOverlay != null && flyoutOverlay.isOpen()) {
                flyoutOverlay.dismiss();
            }
            if (hide && extensionQuickOverlay != null && extensionQuickOverlay.isOpen()) {
                extensionQuickOverlay.dismiss();
            }
            View[] pieces = {leftCircleView, centerPillView, rightCircleView};
            for (final View piece : pieces) {
                if (hide) {
                    piece.animate()
                            .scaleX(0.8f)
                            .scaleY(0.8f)
                            .alpha(0f)
                            .setDuration(200)
                            .withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    if (hiddenByIme) piece.setVisibility(View.GONE);
                                }
                            })
                            .start();
                } else {
                    piece.setVisibility(View.VISIBLE);
                    piece.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .setDuration(280)
                            .setInterpolator(new OvershootInterpolator(1.1f))
                            .start();
                }
            }
        }

        public void updateTheme() {
            boolean newDark = isDarkMode(activity);
            if (newDark != isDark) {
                isDark = newDark;
                leftCircleView.invalidate();
                centerPillView.invalidate();
                rightCircleView.invalidate();
                if (flyoutOverlay != null) {
                    flyoutOverlay.updateTheme(isDark);
                }
                if (extensionQuickOverlay != null) {
                    extensionQuickOverlay.updateTheme(isDark);
                }
                if (tabContextFlyoutOverlay != null) {
                    tabContextFlyoutOverlay.updateTheme(isDark);
                }
                if (closeAllDialogOverlay != null) {
                    closeAllDialogOverlay.updateTheme(isDark);
                }
            }
        }

        float getLastTouchRawX() {
            return (SystemClock.uptimeMillis() - lastTouchRawMs < 3500L) ? lastTouchRawX : -1f;
        }

        float getLastTouchRawY() {
            return (SystemClock.uptimeMillis() - lastTouchRawMs < 3500L) ? lastTouchRawY : -1f;
        }

        int getNavBarReservedBottomPx() {
            return currentBottomPadPx + circleSizePx + dp(activity, 14);
        }

        CouiTabContextFlyoutOverlay ensureTabContextFlyoutOverlay() {
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) return null;
            if (tabContextFlyoutOverlay == null) {
                View existing = content.findViewWithTag(TAB_CTX_FLYOUT_TAG);
                if (existing instanceof CouiTabContextFlyoutOverlay) {
                    tabContextFlyoutOverlay = (CouiTabContextFlyoutOverlay) existing;
                    tabContextFlyoutOverlay.setNavBar(this);
                } else {
                    tabContextFlyoutOverlay = new CouiTabContextFlyoutOverlay(activity, isDark, this);
                    tabContextFlyoutOverlay.setTag(TAB_CTX_FLYOUT_TAG);
                    content.addView(tabContextFlyoutOverlay, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                }
            } else {
                tabContextFlyoutOverlay.setNavBar(this);
            }
            tabContextFlyoutOverlay.updateTheme(isDark);
            tabContextFlyoutOverlay.bringToFront();
            return tabContextFlyoutOverlay;
        }

        private CouiExtensionQuickOverlay ensureExtensionQuickOverlay() {
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) return null;
            if (extensionQuickOverlay == null) {
                View existing = content.findViewWithTag(EXTENSION_QUICK_TAG);
                if (existing instanceof CouiExtensionQuickOverlay) {
                    extensionQuickOverlay = (CouiExtensionQuickOverlay) existing;
                    extensionQuickOverlay.setNavBar(this);
                } else {
                    extensionQuickOverlay = new CouiExtensionQuickOverlay(activity, isDark, blurController, this);
                    extensionQuickOverlay.setTag(EXTENSION_QUICK_TAG);
                    content.addView(extensionQuickOverlay, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                }
            } else {
                extensionQuickOverlay.setNavBar(this);
            }
            extensionQuickOverlay.updateTheme(isDark);
            extensionQuickOverlay.updateAnchorMargin(currentBottomPadPx + circleSizePx + dp(activity, 14));
            extensionQuickOverlay.bringToFront();
            return extensionQuickOverlay;
        }

        private void showCloseAllConfirmDialog() {
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) return;
            if (closeAllDialogOverlay == null) {
                View existing = content.findViewWithTag(CLOSE_ALL_DIALOG_TAG);
                if (existing instanceof CouiCloseAllDialogOverlay) {
                    closeAllDialogOverlay = (CouiCloseAllDialogOverlay) existing;
                    closeAllDialogOverlay.setNavBar(this);
                } else {
                    closeAllDialogOverlay = new CouiCloseAllDialogOverlay(activity, isDark, this);
                    closeAllDialogOverlay.setTag(CLOSE_ALL_DIALOG_TAG);
                    content.addView(closeAllDialogOverlay, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                }
            } else {
                closeAllDialogOverlay.setNavBar(this);
            }
            closeAllDialogOverlay.updateTheme(isDark);
            closeAllDialogOverlay.bringToFront();
            markViewBackdropDirty();
            closeAllDialogOverlay.showDialog(getOpenTabCount(activity));
        }

        private void toggleGlassFlyoutMenu() {
            if (extensionQuickOverlay != null && extensionQuickOverlay.isOpen()) {
                extensionQuickOverlay.dismiss();
            }
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) return;
            if (flyoutOverlay == null) {
                View existing = content.findViewWithTag(FLYOUT_TAG);
                if (existing instanceof CouiGlassFlyoutOverlay) {
                    flyoutOverlay = (CouiGlassFlyoutOverlay) existing;
                    flyoutOverlay.setNavBar(this);
                } else {
                    flyoutOverlay = new CouiGlassFlyoutOverlay(activity, isDark, blurController, this);
                    flyoutOverlay.setTag(FLYOUT_TAG);
                    content.addView(flyoutOverlay, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                }
            } else {
                flyoutOverlay.setNavBar(this);
            }
            flyoutOverlay.updateTheme(isDark);
            flyoutOverlay.updateAnchorMargin(currentBottomPadPx + circleSizePx + dp(activity, 10));
            flyoutOverlay.bringToFront();
            if (flyoutOverlay.isOpen()) {
                flyoutOverlay.dismiss();
            } else {
                flyoutOverlay.show();
            }
        }

        void openCustomizePage() {
            int sb = sTopInsetPx > 0 ? sTopInsetPx : systemStatusBarHeight(activity);
            setCustomizeOverlayHidden(true);
            ObreezeCustomizeEngine.showCustomizeOverlay(activity, isDark, sb, currentBottomPadPx, new Runnable() {
                @Override
                public void run() {
                    final View decor = (activity.getWindow() != null) ? activity.getWindow().getDecorView() : null;
                    if (decor != null) {
                        // Synchronously refresh ObreezeWallpaperView + NTP glass pills with the new blur level
                        styleNtpColors(activity, decor, isDark);
                        styleTopAddressBarGlass(activity, decor, isDark,
                                blurController != null && blurController.isBlurActive());
                    }
                    sNtpThumbNeedsRefresh = true;
                    synchronized (sCapturedNtpSigMap) {
                        sCapturedNtpSigMap.clear();
                    }
                    viewBackdropValid = false;
                    viewBackdropDirty = true;
                    lastViewScrollHash = 0;
                    resizeForStyle();
                    leftCircleView.invalidate();
                    centerPillView.invalidate();
                    rightCircleView.invalidate();
                    if (flyoutOverlay != null && flyoutOverlay.isOutdated()) {
                        ((ViewGroup) flyoutOverlay.getParent()).removeView(flyoutOverlay);
                        flyoutOverlay = null;
                        if (decor != null) MiuixStyle.redraw(decor);
                    }
                    if (flyoutOverlay != null) flyoutOverlay.invalidateCard();
                    // Re-capture active NTP TabContentManager thumbnail on next frame after wallpaper redraw
                    if (decor != null) {
                        decor.post(new Runnable() {
                            @Override
                            public void run() {
                                styleNtpColors(activity, decor, isDark);
                                invalidateAndRecaptureNtpThumbnails(activity);
                            }
                        });
                    } else {
                        invalidateAndRecaptureNtpThumbnails(activity);
                    }
                }
            }, new Runnable() {
                @Override
                public void run() {
                    syncCustomizeOverlayGuard();
                }
            });
        }

        private void dispatchNavAction(int action) {
            performCouiHaptic(this);
            try {
                View decor = activity.getWindow().getDecorView();
                hideTopToolbarButtons(decor);
                if (action != ACTION_MENU && flyoutOverlay != null && flyoutOverlay.isOpen()) {
                    flyoutOverlay.dismiss();
                }
                if (extensionQuickOverlay != null && extensionQuickOverlay.isOpen()) {
                    extensionQuickOverlay.dismiss();
                }
                if (tabContextFlyoutOverlay != null && tabContextFlyoutOverlay.isOpen()) {
                    tabContextFlyoutOverlay.dismiss();
                }
                if (closeAllDialogOverlay != null && closeAllDialogOverlay.isOpen()) {
                    closeAllDialogOverlay.dismiss();
                }
                switch (action) {
                    case ACTION_BACK:
                        if (inTabSwitcher) {
                            onHubTransitionStarting(false, ObreezeCustomizeEngine.isWallpaperActive(activity));
                            boolean opened = dispatchChromiumMenuAction(activity, MENU_NEW_TAB);
                            if (!opened) {
                                View tabHolder = decor.findViewById(ID_TAB_SWITCHER_HOLDER);
                                View newTabBtn = (tabHolder != null) ? tabHolder.findViewById(ID_HUB_NEW_TAB_BUTTON) : null;
                                if (newTabBtn != null) newTabBtn.performClick();
                            }
                        } else {
                            activity.onBackPressed();
                        }
                        break;
                    case ACTION_SEARCH:
                        View urlBar = decor.findViewById(ID_URL_BAR);
                        if (urlBar != null) {
                            urlBar.performClick();
                            urlBar.requestFocus();
                        } else {
                            View locBar = decor.findViewById(ID_LOCATION_BAR);
                            if (locBar != null) locBar.performClick();
                        }
                        break;
                    case ACTION_HOME:
                        if (inTabSwitcher) {
                            onHubTransitionStarting(false, ObreezeCustomizeEngine.isWallpaperActive(activity));
                        }
                        View homeBtn = decor.findViewById(ID_HOME_BUTTON);
                        if (homeBtn != null) {
                            homeBtn.performClick();
                        }
                        break;
                    case ACTION_TABS:
                        if (!inTabSwitcher) {
                            boolean wpNtp = inNtp && ObreezeCustomizeEngine.isWallpaperActive(activity);
                            if (wpNtp) {
                                if (sNtpThumbNeedsRefresh) {
                                    styleNtpColors(activity, decor, isDark);
                                    invalidateAndRecaptureNtpThumbnails(activity);
                                }
                                installNtpShrinkBridge(decor);
                            }
                            onHubTransitionStarting(true, wpNtp);
                        }
                        View tabBtn = decor.findViewById(ID_TAB_SWITCHER_BUTTON);
                        if (tabBtn != null) {
                            tabBtn.performClick();
                        }
                        break;
                    case ACTION_MENU:
                        toggleGlassFlyoutMenu();
                        break;
                    case ACTION_EXTENSIONS:
                        if (!dispatchChromiumMenuAction(activity, MENU_EXTENSIONS)) {
                            toggleGlassFlyoutMenu();
                        }
                        break;
                    case ACTION_CLOSE_ALL_TABS:
                        showCloseAllConfirmDialog();
                        break;
                }
            } catch (Throwable t) {
                Log.w(TAG, "dispatchNavAction failed for action=" + action, t);
            }
        }

        /**
         * Detached 56dp x 56dp Liquid Glass Circle (Left = Back, Right = Menu).
         * Uses bright frosted glass finish over SurfaceViewBlurController's real 120fps SurfaceControl blur.
         */
        private final class AccessoryCircleView extends View {
            private final boolean isBack;
            private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint spotlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF circleRect = new RectF();
            private float touchX = -1f;
            private float touchY = -1f;
            private float spotlightAlpha = 0f;
            private float menuMorph = 0f; // 0 = ≡ (Fluent navigation), 1 = × (Fluent dismiss) driven by Rive C++ state machine
            private float backToAddMorph = 0f; // 0 = ← (Back), 1 = [+, Close All] capsule in Tab Switcher
            private int pressedSubSlot = -1; // -1 = none, 0 = left (+/Back), 1 = right (Close All)
            private boolean extGestureActive = false;
            private boolean extMovedBeyondTap = false;
            private float downRawX = 0f;
            private float downRawY = 0f;
            private LinearGradient cachedSheen;
            private LinearGradient cachedRim;
            private int cachedW = -1, cachedH = -1;
            private boolean cachedDark = false;
            private final Paint iconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Runnable holdRevealRunnable = new Runnable() {
                @Override
                public void run() {
                    if (!isBack && !extGestureActive && (flyoutOverlay == null || !flyoutOverlay.isOpen())) {
                        beginExtensionQuickGesture(downRawX, downRawY);
                    }
                }
            };

            private void beginExtensionQuickGesture(float rawX, float rawY) {
                extGestureActive = true;
                removeCallbacks(holdRevealRunnable);
                ViewParent parent = getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                }
                performCouiHaptic(this);
                animate().scaleX(0.95f).scaleY(0.95f).setDuration(140).start();
                CouiExtensionQuickOverlay ov = ensureExtensionQuickOverlay();
                if (ov != null) {
                    ov.showFromGesture(rawX, rawY, downRawX, downRawY);
                }
            }

            void setMenuMorphProgress(float m) {
                if (!isBack && Math.abs(menuMorph - m) > 0.002f) {
                    menuMorph = m;
                    invalidate();
                }
            }

            void setBackToAddMorphProgress(float m) {
                if (isBack && Math.abs(backToAddMorph - m) > 0.002f) {
                    backToAddMorph = m;
                    invalidate();
                }
            }

            AccessoryCircleView(Context ctx, boolean isBack) {
                super(ctx);
                this.isBack = isBack;
                setBackground(null);
                // Zero HWUI elevation shadow: CouiLiquidGlassNavBar.dispatchDraw renders outside-only shadow
                // via clipOutPath so translucent hardware COUI blur never shows an inner white-box seam!
                setElevation(0f);
                setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        int vw = view.getWidth();
                        int vh = view.getHeight();
                        if (vw > 0 && vh > 0) {
                            outline.setRoundRect(0, 0, vw, vh, Math.min(vw, vh) * 0.5f);
                            outline.setAlpha(0f);
                        }
                    }
                });
                setClipToOutline(true);

                borderPaint.setStyle(Paint.Style.STROKE);
                borderPaint.setStrokeWidth(1.0f);

                iconPaint.setStyle(Paint.Style.STROKE);
                iconPaint.setStrokeWidth(dpF(ctx, 2.0f));
                iconPaint.setStrokeCap(Paint.Cap.ROUND);
                iconPaint.setStrokeJoin(Paint.Join.ROUND);
                iconFillPaint.setStyle(Paint.Style.FILL);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                int w = getWidth();
                int h = getHeight();
                if (w <= 0 || h <= 0) return;

                float radius = Math.min(w, h) * 0.5f;
                circleRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);

                // Hardware-accelerated native COUI frosted blur (RenderNode Gaussian over NTP/TabSwitcher,
                // SurfaceControl Kawase over webpages) + clean translucent neutral COUI glaze + 1px hairline
                boolean viewBlur = drawViewBackdropBlur(canvas, this, circleRect, radius);
                boolean realBlur = viewBlur || (!isInViewBackdropMode() && blurController.isBlurActive());
                if (realBlur) {
                    surfacePaint.setColor(isDark ? 0xB8202024 : 0xB8FFFFFF);
                } else {
                    surfacePaint.setColor(isDark ? 0xF2242426 : 0xF2FFFFFF);
                }
                canvas.drawRoundRect(circleRect, radius, radius, surfacePaint);

                borderPaint.setShader(null);
                borderPaint.setStrokeWidth(1.0f);
                borderPaint.setColor(isDark ? 0x22FFFFFF : 0x18000000);
                canvas.drawRoundRect(circleRect, radius - 0.5f, radius - 0.5f, borderPaint);

                // Official Microsoft Fluent UI 24dp Icons + fluid Glasmio morph: < <-> [+, Close All]
                int fgCol = MiuixStyle.isEnabled() ? MiuixStyle.barIcon(isDark) : isDark ? 0xF5FFFFFF : 0xFF141414;
                int baseAlpha = Color.alpha(fgCol);
                iconFillPaint.setColor(fgCol);
                iconPaint.setColor(fgCol);
                float cx = w * 0.5f;
                float cy = h * 0.5f;
                if (isBack) {
                    float t = Math.max(0f, Math.min(1f, backToAddMorph));
                    if (t <= 0.01f) {
                        FluentIcons.drawCentered(canvas, FluentIcons.BACK, cx, cy, dpF(getContext(), 23.0f), iconFillPaint);
                    } else {
                        // Subtle circular press highlight on the tapped half of the expanded [+, Close All] capsule
                        if (t > 0.55f && pressedSubSlot >= 0) {
                            float slotCx = (pressedSubSlot == 0) ? (w * 0.27f) : (w * 0.73f);
                            spotlightPaint.setShader(null);
                            spotlightPaint.setColor(isDark ? 0x20FFFFFF : 0x12000000);
                            canvas.drawCircle(slotCx, cy, dpF(getContext(), 21f), spotlightPaint);
                        }
                        // 1. Outgoing Back arrow (<): smoothly rotates & fades out over t in [0..0.46]
                        float backAlpha = Math.max(0f, 1f - t / 0.46f);
                        if (backAlpha > 0.02f) {
                            float backCx = Math.min(cx, circleSizePx * 0.5f);
                            int s1 = canvas.save();
                            canvas.translate(backCx, cy);
                            canvas.rotate(-42f * t);
                            float sc = 1f - 0.32f * (1f - backAlpha);
                            canvas.scale(sc, sc);
                            iconFillPaint.setAlpha(Math.round(baseAlpha * backAlpha * backAlpha));
                            FluentIcons.drawCentered(canvas, FluentIcons.BACK, 0f, 0f, dpF(getContext(), 23.0f), iconFillPaint);
                            canvas.restoreToCount(s1);
                        }
                        // 2. Incoming New Tab (+): emerges cleanly on the left half (w * 0.27f) without spinning into 'x'
                        float addProg = Math.max(0f, Math.min(1f, (t - 0.14f) / 0.76f));
                        if (addProg > 0.02f) {
                            float addCx = circleSizePx * 0.5f + (w * 0.27f - circleSizePx * 0.5f) * t;
                            float pressSc = (pressedSubSlot == 0) ? 0.88f : 1.0f;
                            int s2 = canvas.save();
                            canvas.translate(addCx, cy);
                            float sc = (0.70f + 0.30f * addProg) * pressSc;
                            canvas.scale(sc, sc);
                            iconFillPaint.setAlpha(Math.round(baseAlpha * addProg));
                            FluentIcons.drawCentered(canvas, FluentIcons.ADD, 0f, 0f, dpF(getContext(), 23.0f), iconFillPaint);
                            canvas.restoreToCount(s2);
                        }
                        // 3. Incoming Close All (fluent:delete-24-regular): slides into right half (w * 0.73f) over t in [0.28..1.0]
                        float closeProg = Math.max(0f, Math.min(1f, (t - 0.28f) / 0.68f));
                        if (closeProg > 0.02f) {
                            float startX = w * 0.52f;
                            float targetX = w * 0.73f;
                            float closeCx = startX + (targetX - startX) * closeProg;
                            float pressSc = (pressedSubSlot == 1) ? 0.88f : 1.0f;
                            int s3 = canvas.save();
                            canvas.translate(closeCx, cy);
                            float sc = (0.60f + 0.40f * closeProg) * pressSc;
                            canvas.scale(sc, sc);
                            iconFillPaint.setAlpha(Math.round(baseAlpha * closeProg));
                            FluentIcons.drawCentered(canvas, FluentIcons.DELETE, 0f, 0f, dpF(getContext(), 21.5f), iconFillPaint);
                            canvas.restoreToCount(s3);
                        }
                        iconFillPaint.setColor(fgCol);
                    }
                } else if (menuMorph <= 0.01f) {
                    FluentIcons.drawCentered(canvas, FluentIcons.MENU_REGULAR, cx, cy, dpF(getContext(), 23.0f), iconFillPaint);
                } else if (menuMorph >= 0.99f) {
                    FluentIcons.drawCentered(canvas, FluentIcons.DISMISS, cx, cy, dpF(getContext(), 21.5f), iconFillPaint);
                } else {
                    // Smooth vector morph driven by libtitanium_rive.so state machine: ≡ bars rotate & converge into ×
                    float t = Math.max(0f, Math.min(1f, menuMorph));
                    float halfLen = dpF(getContext(), 9.0f - 1.2f * t);
                    float dy = dpF(getContext(), 5.8f * (1.0f - t));
                    float angle = 45.0f * t;
                    iconPaint.setStrokeWidth(dpF(getContext(), 1.85f));
                    iconPaint.setAlpha(255);
                    // Top bar -> '\'
                    int s1 = canvas.save();
                    canvas.translate(cx, cy - dy);
                    canvas.rotate(angle);
                    canvas.drawLine(-halfLen, 0f, halfLen, 0f, iconPaint);
                    canvas.restoreToCount(s1);
                    // Bottom bar -> '/'
                    int s2 = canvas.save();
                    canvas.translate(cx, cy + dy);
                    canvas.rotate(-angle);
                    canvas.drawLine(-halfLen, 0f, halfLen, 0f, iconPaint);
                    canvas.restoreToCount(s2);
                    // Middle bar contracts & fades out cleanly
                    float midScale = Math.max(0f, 1.0f - t * 1.45f);
                    if (midScale > 0.02f) {
                        iconPaint.setAlpha(Math.round(255 * midScale));
                        canvas.drawLine(cx - halfLen * midScale, cy, cx + halfLen * midScale, cy, iconPaint);
                    }
                }
            }

            @Override
            public boolean onTouchEvent(MotionEvent event) {
                touchX = event.getX();
                touchY = event.getY();
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        extGestureActive = false;
                        extMovedBeyondTap = false;
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        spotlightAlpha = 1f;
                        if (isBack && backToAddMorph >= 0.5f && getWidth() > 0) {
                            pressedSubSlot = (touchX < getWidth() * 0.5f) ? 0 : 1;
                            animate().scaleX(0.96f).scaleY(0.95f).setDuration(110).start();
                        } else {
                            pressedSubSlot = -1;
                            animate().scaleX(0.91f).scaleY(0.91f).setDuration(120).start();
                        }
                        if (!isBack && (flyoutOverlay == null || !flyoutOverlay.isOpen())) {
                            postDelayed(holdRevealRunnable, 220L);
                        }
                        invalidate();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (isBack && backToAddMorph >= 0.5f && getWidth() > 0) {
                            int curSlot = (touchX < getWidth() * 0.5f) ? 0 : 1;
                            if (curSlot != pressedSubSlot) {
                                pressedSubSlot = curSlot;
                                invalidate();
                            }
                        }
                        if (!isBack) {
                            float rx = event.getRawX();
                            float ry = event.getRawY();
                            float dyUp = downRawY - ry;
                            float dx = Math.abs(rx - downRawX);
                            if (!extGestureActive) {
                                if ((flyoutOverlay == null || !flyoutOverlay.isOpen())
                                        && dyUp >= dpF(getContext(), 14f)
                                        && dyUp > dx * 1.05f) {
                                    beginExtensionQuickGesture(rx, ry);
                                } else if (dx > dpF(getContext(), 22f) || dyUp < -dpF(getContext(), 18f)) {
                                    removeCallbacks(holdRevealRunnable);
                                    extMovedBeyondTap = true;
                                }
                            }
                            if (extGestureActive && extensionQuickOverlay != null) {
                                extensionQuickOverlay.onGestureMove(rx, ry, downRawX, downRawY);
                            }
                        }
                        invalidate();
                        return true;
                    case MotionEvent.ACTION_UP: {
                        removeCallbacks(holdRevealRunnable);
                        int upSlot = (isBack && backToAddMorph >= 0.5f && getWidth() > 0)
                                ? ((touchX < getWidth() * 0.5f) ? 0 : 1) : -1;
                        pressedSubSlot = -1;
                        spotlightAlpha = 0f;
                        animate().scaleX(1f).scaleY(1f).setDuration(240)
                                .setInterpolator(new OvershootInterpolator(1.25f)).start();
                        invalidate();
                        if (!isBack && extGestureActive) {
                            extGestureActive = false;
                            if (extensionQuickOverlay != null) {
                                extensionQuickOverlay.onGestureRelease(
                                        event.getRawX(), event.getRawY(), downRawX, downRawY);
                            }
                        } else if (!extMovedBeyondTap) {
                            if (isBack && upSlot == 1) {
                                dispatchNavAction(ACTION_CLOSE_ALL_TABS);
                            } else {
                                dispatchNavAction(isBack ? ACTION_BACK : ACTION_MENU);
                            }
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_CANCEL:
                        removeCallbacks(holdRevealRunnable);
                        pressedSubSlot = -1;
                        spotlightAlpha = 0f;
                        animate().scaleX(1f).scaleY(1f).setDuration(200).start();
                        invalidate();
                        if (!isBack && extGestureActive) {
                            extGestureActive = false;
                            if (extensionQuickOverlay != null) {
                                extensionQuickOverlay.dismiss();
                            }
                        }
                        return true;
                }
                return super.onTouchEvent(event);
            }
        }

        /**
         * Floating Center COUI ColorOS 17 Pill Capsule (height = 58dp, 3 items: Search, Home, Tabs).
         * - Clean COUI solid/subtle-elevated surface (#FFFFFF light / #242426 dark) + 1px hairline border.
         * - ZERO moving gray circle, ZERO spotlight, ZERO droplet behind icons on tap or swipe.
         * - Active vs inactive state changes ONLY via Fluent icon outline <-> filled + active label weight/color,
         *   while preserving the subtle bounce spring animation on tap & horizontal swipe.
         */
        private final class CenterCapsuleView extends View {
            private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint iconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF capsuleRect = new RectF();

            private final float[] itemScale = {1f, 1f, 1f};
            private final float[] itemScaleVel = {0f, 0f, 0f};
            private float tabSwitcherMorph = 0f; // 0 = [Search, Home, Tabs], 1 = [Home, Tabs]
            private final Path contentClipPath = new Path();
            private boolean springRunning = false;
            private long springLastNanos = 0L;
            private boolean dragging = false;
            private float downX = 0f;
            private final int touchSlop;

            /**
             * 120Hz Choreographer micro-bounce spring on icon + label selection (0.80 -> 1.13 -> 0.97 -> 1.00).
             * Automatically unregisters once settled (0% idle CPU/battery). Zero moving gray circle.
             */
            private final Choreographer.FrameCallback pillSpringTick = new Choreographer.FrameCallback() {
                @Override
                public void doFrame(long nanos) {
                    if (!springRunning) return;
                    float dt = (springLastNanos == 0L)
                            ? 0.008f
                            : Math.max(0.004f, Math.min(0.024f, (nanos - springLastNanos) / 1_000_000_000f));
                    springLastNanos = nanos;
                    boolean active = false;

                    // Per-item icon+label micro-bounce spring (0.80 -> 1.13 -> 0.97 -> 1.00)
                    for (int i = 0; i < CENTER_ITEM_COUNT; i++) {
                        float diff = 1f - itemScale[i];
                        if (Math.abs(diff) > 0.002f || Math.abs(itemScaleVel[i]) > 0.01f) {
                            float f = diff * 390f;
                            itemScaleVel[i] = (itemScaleVel[i] + f * dt) * (float) Math.exp(-16.5f * dt);
                            itemScale[i] += itemScaleVel[i] * dt;
                            active = true;
                        } else {
                            itemScale[i] = 1f;
                            itemScaleVel[i] = 0f;
                        }
                    }

                    invalidate();
                    if (active) {
                        Choreographer.getInstance().postFrameCallback(this);
                    } else {
                        springRunning = false;
                    }
                }
            };

            private void ensurePillSpringRunning() {
                if (!springRunning && isAttachedToWindow()) {
                    springRunning = true;
                    springLastNanos = 0L;
                    Choreographer.getInstance().postFrameCallback(pillSpringTick);
                }
            }

            private final LiquidNavPill liquid = new LiquidNavPill(this, selectedCenterIndex, new LiquidNavPill.Host() {
                private final int[] icons = {FluentIcons.SEARCH_FILLED, FluentIcons.HOME_FILLED, FluentIcons.TABS_FILLED};

                @Override
                public void drawIcon(Canvas canvas, int index, float x, float y, float size, Paint paint) {
                    FluentIcons.drawCentered(canvas, icons[index], x, y, size, paint);
                }

                @Override
                public String label(int index) {
                    return CENTER_LABELS[index];
                }

                @Override
                public void onHover() {
                    performCouiHaptic(CenterCapsuleView.this);
                }

                @Override
                public void onChosen(int index) {
                    selectedCenterIndex = index;
                    dispatchNavAction(index + 1);
                }

                @Override
                public void onBarShift() {
                    if (blurController != null) {
                        blurController.update();
                    }
                }
            });

            void setTabSwitcherMorphProgress(float m) {
                float clamped = Math.max(0f, Math.min(1f, m));
                if (Math.abs(tabSwitcherMorph - clamped) > 0.001f) {
                    tabSwitcherMorph = clamped;
                    liquid.setSearchWidth(1f - clamped);
                    invalidate();
                }
            }

            void setSelectedIndexAnimated(int newIndex) {
                int clamped = Math.max(0, Math.min(CENTER_ITEM_COUNT - 1, newIndex));
                int prev = selectedCenterIndex;
                selectedCenterIndex = clamped;
                liquid.select(clamped);
                if (MiuixStyle.isEnabled()) return;
                if (getWidth() <= 0) {
                    invalidate();
                    return;
                }
                if (clamped != prev) {
                    itemScale[clamped] = 0.80f;
                    itemScaleVel[clamped] = 5.2f;
                    ensurePillSpringRunning();
                } else {
                    invalidate();
                }
            }

            @Override
            protected void onDetachedFromWindow() {
                liquid.stop();
                if (springRunning) {
                    springRunning = false;
                    Choreographer.getInstance().removeFrameCallback(pillSpringTick);
                }
                super.onDetachedFromWindow();
            }

            CenterCapsuleView(Context ctx) {
                super(ctx);
                this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
                setBackground(null);
                // Zero HWUI elevation shadow: CouiLiquidGlassNavBar.dispatchDraw draws outside-only shadow
                // via clipOutPath so translucent hardware COUI blur has zero inner white-box seam!
                setElevation(0f);
                setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        int vw = view.getWidth();
                        int vh = view.getHeight();
                        if (vw > 0 && vh > 0) {
                            outline.setRoundRect(0, 0, vw, vh, vh * 0.5f);
                            outline.setAlpha(0f);
                        }
                    }
                });

                borderPaint.setStyle(Paint.Style.STROKE);
                borderPaint.setStrokeWidth(1.0f);

                iconFillPaint.setStyle(Paint.Style.FILL);

                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTextSize(dpF(ctx, 10.5f));
                textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            }

            private float itemCenterX(int index) {
                float pad = dpF(getContext(), 10f);
                float avail = Math.max(1f, getWidth() - pad * 2f);
                float w0 = Math.max(0f, 1f - tabSwitcherMorph);
                float totalW = w0 + 2f; // Search(w0) + Home(1) + Tabs(1)
                if (index == 0) {
                    return pad + (avail / totalW) * (w0 * 0.5f);
                } else if (index == 1) {
                    return pad + (avail / totalW) * (w0 + 0.5f);
                } else {
                    return pad + (avail / totalW) * (w0 + 1.5f);
                }
            }

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                int w = getWidth();
                int h = getHeight();
                if (w <= 0 || h <= 0) return;

                float radius = h * 0.5f;
                capsuleRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);
                if (MiuixStyle.isEnabled()) {
                    boolean blurred = drawViewBackdropBlur(canvas, this, capsuleRect, radius)
                            || !isInViewBackdropMode() && blurController.isBlurActive();
                    liquid.setColors(isDark, CouiThemeBridge.getControlAccentColor(getContext(), isDark),
                            isDark ? (blurred ? 0xB8202024 : 0xF2242426) : blurred ? 0xB8FFFFFF : 0xF2FFFFFF);
                    liquid.draw(canvas);
                    return;
                }

                // Hardware-accelerated native COUI frosted blur + clean neutral translucent glaze + 1px hairline
                boolean viewBlur = drawViewBackdropBlur(canvas, this, capsuleRect, radius);
                boolean realBlur = viewBlur || (!isInViewBackdropMode() && blurController.isBlurActive());
                if (realBlur) {
                    surfacePaint.setColor(isDark ? 0xB8202024 : 0xB8FFFFFF);
                } else {
                    surfacePaint.setColor(isDark ? 0xF2242426 : 0xF2FFFFFF);
                }
                canvas.drawRoundRect(capsuleRect, radius, radius, surfacePaint);

                borderPaint.setShader(null);
                borderPaint.setStrokeWidth(1.0f);
                borderPaint.setColor(isDark ? 0x22FFFFFF : 0x18000000);
                canvas.drawRoundRect(capsuleRect, radius - 0.5f, radius - 0.5f, borderPaint);

                // Draw morphing center items ([Search, Home, Tabs] <-> [Home, Tabs]) with official Fluent icons:
                // active = filled + bold label; inactive = outline + regular label; ZERO gray circle behind icons!
                int selectedColor = isDark ? 0xFAFFFFFF : 0xFF141414;
                int unselectedColor = isDark ? 0x99FFFFFF : 0xFF6B6E75;
                float iconSizePx = dpF(getContext(), 22.0f);
                float iconCy = dpF(getContext(), 20.0f);
                float textY = h - dpF(getContext(), 11.4f);

                int clipSave = canvas.save();
                contentClipPath.rewind();
                contentClipPath.addRoundRect(capsuleRect, radius, radius, Path.Direction.CW);
                canvas.clipPath(contentClipPath);

                for (int i = 0; i < CENTER_ITEM_COUNT; i++) {
                    float morphAlpha = 1f;
                    float morphScale = 1f;
                    if (i == 0) {
                        // Search item collapses smoothly out of center pill when entering Tab Switcher
                        morphAlpha = Math.max(0f, Math.min(1f, 1f - tabSwitcherMorph * 2.1f));
                        if (morphAlpha <= 0.02f) continue;
                        morphScale = 1f - 0.28f * tabSwitcherMorph;
                    }
                    float icx = itemCenterX(i);
                    boolean isSel = (i == selectedCenterIndex);
                    int col = isSel ? selectedColor : unselectedColor;
                    int finalA = Math.round(Color.alpha(col) * morphAlpha);
                    int drawnCol = (finalA << 24) | (col & 0x00FFFFFF);
                    iconFillPaint.setColor(drawnCol);

                    textPaint.setColor(drawnCol);
                    textPaint.setFakeBoldText(isSel);

                    int fluentId;
                    if (i == 0) {
                        fluentId = isSel ? FluentIcons.SEARCH_FILLED : FluentIcons.SEARCH_REGULAR;
                    } else if (i == 1) {
                        fluentId = isSel ? FluentIcons.HOME_FILLED : FluentIcons.HOME_REGULAR;
                    } else {
                        fluentId = isSel ? FluentIcons.TABS_FILLED : FluentIcons.TABS_REGULAR;
                    }
                    float sc = itemScale[i] * morphScale;
                    if (Math.abs(sc - 1f) > 0.002f) {
                        int sSave = canvas.save();
                        float pivotY = h * 0.50f;
                        float liftY = -dpF(getContext(), 1.6f) * Math.max(0f, itemScale[i] - 1f) * 8f;
                        canvas.translate(icx, pivotY + liftY);
                        canvas.scale(sc, sc);
                        FluentIcons.drawCentered(canvas, fluentId, 0f, iconCy - pivotY, iconSizePx, iconFillPaint);
                        canvas.drawText(CENTER_LABELS[i], 0f, textY - pivotY, textPaint);
                        canvas.restoreToCount(sSave);
                    } else {
                        FluentIcons.drawCentered(canvas, fluentId, icx, iconCy, iconSizePx, iconFillPaint);
                        canvas.drawText(CENTER_LABELS[i], icx, textY, textPaint);
                    }
                }
                canvas.restoreToCount(clipSave);
            }

            private int indexAtX(float x) {
                float pad = dpF(getContext(), 10f);
                float avail = Math.max(1f, getWidth() - pad * 2f);
                if (tabSwitcherMorph >= 0.5f) {
                    // 2-slot mode in Tab Switcher: left half = Home (1), right half = Tabs (2)
                    return (x < pad + avail * 0.5f) ? 1 : 2;
                }
                int idx = (int) ((x - pad) / (avail / CENTER_ITEM_COUNT));
                return Math.max(0, Math.min(CENTER_ITEM_COUNT - 1, idx));
            }

            @Override
            public boolean onTouchEvent(MotionEvent event) {
                if (MiuixStyle.isEnabled()) return liquid.onTouch(event);
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getX();
                        dragging = false;
                        animate().scaleX(0.985f).scaleY(0.972f).setDuration(110).start();
                        int hit = indexAtX(event.getX());
                        if (hit != selectedCenterIndex) {
                            selectedCenterIndex = hit;
                            itemScale[hit] = 0.80f;
                            itemScaleVel[hit] = 5.2f;
                            performCouiHaptic(this);
                        } else {
                            itemScale[hit] = 0.88f;
                            itemScaleVel[hit] = 0f;
                        }
                        ensurePillSpringRunning();
                        invalidate();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!dragging && Math.abs(event.getX() - downX) > touchSlop) {
                            dragging = true;
                        }
                        if (dragging) {
                            int hover = indexAtX(event.getX());
                            if (hover != selectedCenterIndex) {
                                selectedCenterIndex = hover;
                                itemScale[hover] = 0.84f;
                                itemScaleVel[hover] = 4.6f;
                                performCouiHaptic(this);
                                ensurePillSpringRunning();
                                invalidate();
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP: {
                        int finalIdx = indexAtX(event.getX());
                        boolean changed = (finalIdx != selectedCenterIndex);
                        selectedCenterIndex = finalIdx;
                        dragging = false;
                        animate().scaleX(1f).scaleY(1f).setDuration(240)
                                .setInterpolator(new OvershootInterpolator(1.25f)).start();
                        if (changed || itemScale[finalIdx] < 0.96f) {
                            itemScale[finalIdx] = Math.min(itemScale[finalIdx], 0.86f);
                            itemScaleVel[finalIdx] = 4.8f;
                        }
                        ensurePillSpringRunning();
                        dispatchNavAction(finalIdx + 1);
                        return true;
                    }
                    case MotionEvent.ACTION_CANCEL:
                        dragging = false;
                        animate().scaleX(1f).scaleY(1f).setDuration(200).start();
                        ensurePillSpringRunning();
                        return true;
                }
                return super.onTouchEvent(event);
            }
        }
    }

    /**
     * ColorOS 17 Frosted Liquid Glass Flyout Menu anchored directly from the bottom-right Menu circle.
     * Matches correct-flyout.mp4: 20dp squircle frosted glass card, SurfaceControl hardware blur behind card,
     * bright specular rim, soft diffuse drop shadow, spring/bounce open & close from bottom-right Menu pivot.
     */
    public static final class CouiGlassFlyoutOverlay extends FrameLayout {
        private static final class MenuItemSpec {
            final int id;
            final String label;
            final int iconType;

            MenuItemSpec(int id, String label, int iconType) {
                this.id = id;
                this.label = label;
                this.iconType = iconType;
            }
        }

        private static final int ICON_NEW_TAB = 1;
        private static final int ICON_INCOGNITO = 2;
        private static final int ICON_BOOKMARKS = 3;
        private static final int ICON_HISTORY = 4;
        private static final int ICON_DOWNLOADS = 5;
        private static final int ICON_EXTENSIONS = 6;
        private static final int ICON_SHARE = 7;
        private static final int ICON_FIND = 8;
        private static final int ICON_DESKTOP = 9;
        private static final int ICON_SETTINGS = 10;
        private static final int ICON_FORWARD = 11;
        private static final int ICON_STAR = 12;
        private static final int ICON_SAVE = 13;
        private static final int ICON_RELOAD = 14;
        private static final int ICON_CUSTOMIZE = 15;

        private static final MenuItemSpec[] MENU_ITEMS = {
            new MenuItemSpec(MENU_NEW_TAB, "New tab", ICON_NEW_TAB),
            new MenuItemSpec(MENU_NEW_INCOGNITO, "New Incognito tab", ICON_INCOGNITO),
            new MenuItemSpec(MENU_BOOKMARKS, "Bookmarks", ICON_BOOKMARKS),
            new MenuItemSpec(MENU_HISTORY, "History", ICON_HISTORY),
            new MenuItemSpec(MENU_DOWNLOADS, "Downloads", ICON_DOWNLOADS),
            new MenuItemSpec(MENU_EXTENSIONS, "Extensions", ICON_EXTENSIONS),
            new MenuItemSpec(MENU_CUSTOMIZE, "Customize", ICON_CUSTOMIZE),
            new MenuItemSpec(MENU_SHARE, "Share", ICON_SHARE),
            new MenuItemSpec(MENU_FIND_IN_PAGE, "Find in page", ICON_FIND),
            new MenuItemSpec(MENU_DESKTOP_SITE, "Desktop site", ICON_DESKTOP),
            new MenuItemSpec(MENU_SETTINGS, "Settings", ICON_SETTINGS)
        };

        /** The menu in MIUIX order: one divider between two groups. */
        private static final int[][] MIUIX_GROUPS = {
            {MENU_NEW_TAB, MENU_NEW_INCOGNITO},
            {MENU_BOOKMARKS, MENU_HISTORY, MENU_DOWNLOADS, MENU_EXTENSIONS},
            {MENU_SHARE, MENU_FIND_IN_PAGE, MENU_DESKTOP_SITE},
            {MENU_CUSTOMIZE, MENU_SETTINGS}
        };

        private final boolean miuix = MiuixStyle.isEnabled();
        private final float cornerDp = miuix ? MiuixStyle.MENU_CORNER_DP : 20f;
        private final Activity activity;
        private final SurfaceViewBlurController blurController;
        private CouiLiquidGlassNavBar navBar;
        private final GlassFlyoutCardView cardView;
        private final LinearLayout listContainer;
        private final LinearLayout quickBar;
        private final View topDivider;
        private boolean isDark;
        private boolean open = false;
        private boolean animRunning = false;
        private long lastFrameNanos = 0L;
        private final TitaniumRiveEngine.MenuStateMachine stateMachine = new TitaniumRiveEngine.MenuStateMachine();
        private final float[] smOut = new float[5]; // [scale, transYFrac, alpha, iconMorph, rowCascade]

        private final Choreographer.FrameCallback menuSpringTick = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (!animRunning) return;
                float dt = (lastFrameNanos == 0L)
                        ? 0.008f
                        : Math.max(0.004f, Math.min(0.032f, (frameTimeNanos - lastFrameNanos) / 1_000_000_000f));
                lastFrameNanos = frameTimeNanos;

                boolean stillActive = stateMachine.advance(dt, smOut);
                float sc = Math.max(0.05f, smOut[0]);
                float ty = smOut[1] * dpF(activity, 18f);
                float al = smOut[2];
                float morph = smOut[3];

                int cw = cardView.getWidth();
                int ch = cardView.getHeight();
                if (cw > 0 && ch > 0) {
                    // Bottom-right anchor directly above the Menu circle (pivotX ~88%, pivotY = 100%)
                    cardView.setPivotX(cw * 0.88f);
                    cardView.setPivotY(ch);
                }
                cardView.setScaleX(sc);
                cardView.setScaleY(sc);
                cardView.setTranslationY(ty);
                cardView.setAlpha(al);
                cardView.invalidate();
                if (navBar != null) {
                    navBar.setMenuMorphProgress(morph);
                }
                if (blurController != null) {
                    blurController.update();
                }

                if (stillActive) {
                    Choreographer.getInstance().postFrameCallback(this);
                } else {
                    animRunning = false;
                    if (!open) {
                        setVisibility(View.GONE);
                        if (navBar != null) navBar.setMenuMorphProgress(0f);
                        if (blurController != null) blurController.update();
                    } else {
                        cardView.setScaleX(1f);
                        cardView.setScaleY(1f);
                        cardView.setTranslationY(0f);
                        cardView.setAlpha(1f);
                        if (navBar != null) navBar.setMenuMorphProgress(1f);
                        if (blurController != null) blurController.update();
                    }
                }
                invalidate();
            }
        };

        // Cached software ALPHA_8 diffuse outer drop shadow (drawn strictly OUTSIDE cardView via clipOutPath
        // so zero HWUI elevation shadow cutout / inner white box can EVER bleed through the frosted glass card!)
        private Bitmap shadowBmp = null;
        private int shadowBmpW = -1;
        private int shadowBmpH = -1;
        private final Paint shadowDrawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path shadowClipPath = new Path();
        private final RectF shadowClipRect = new RectF();

        private void ensureFlyoutShadow(int cardW, int cardH) {
            if (cardW <= 0 || cardH <= 0) return;
            if (shadowBmp != null && shadowBmpW == cardW && shadowBmpH == cardH) return;
            int pad = dp(activity, 26);
            int bw = cardW + pad * 2;
            int bh = cardH + pad * 2;
            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ALPHA_8);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF000000);
            p.setMaskFilter(new android.graphics.BlurMaskFilter(dpF(activity, 18f), android.graphics.BlurMaskFilter.Blur.NORMAL));
            float r = dpF(activity, cornerDp);
            c.drawRoundRect(new RectF(pad, pad, pad + cardW, pad + cardH), r, r, p);
            if (shadowBmp != null) shadowBmp.recycle();
            shadowBmp = bmp;
            shadowBmpW = cardW;
            shadowBmpH = cardH;
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            if (miuix && cardView != null) {
                canvas.drawColor(Color.argb(Math.round(255 * MiuixStyle.windowDimming(isDark) * cardView.getAlpha()), 0, 0, 0));
            }
            if (cardView != null && cardView.getVisibility() == View.VISIBLE && cardView.getAlpha() > 0.02f) {
                int cw = cardView.getWidth();
                int ch = cardView.getHeight();
                if (cw > 0 && ch > 0) {
                    ensureFlyoutShadow(cw, ch);
                    if (shadowBmp != null) {
                        int pad = dp(activity, 26);
                        float r = dpF(activity, cornerDp);
                        float cl = cardView.getLeft() + cardView.getTranslationX();
                        float ct = cardView.getTop() + cardView.getTranslationY();
                        float px = cl + cardView.getPivotX();
                        float py = ct + cardView.getPivotY();
                        float sx = cardView.getScaleX();
                        float sy = cardView.getScaleY();
                        int baseAlpha = isDark ? 0x54 : 0x22;
                        int a = Math.max(0, Math.min(255, Math.round(baseAlpha * cardView.getAlpha())));
                        if (a > 0) {
                            int save = canvas.save();
                            canvas.scale(sx, sy, px, py);
                            shadowClipPath.rewind();
                            shadowClipRect.set(cl, ct, cl + cw, ct + ch);
                            shadowClipPath.addRoundRect(shadowClipRect, r, r, Path.Direction.CW);
                            canvas.clipOutPath(shadowClipPath);
                            shadowDrawPaint.setColorFilter(new PorterDuffColorFilter(Color.argb(a, 0, 0, 0), PorterDuff.Mode.SRC_IN));
                            canvas.drawBitmap(shadowBmp, cl - pad, ct - pad + dpF(activity, 5f), shadowDrawPaint);
                            canvas.restoreToCount(save);
                        }
                    }
                }
            }
            super.dispatchDraw(canvas);
        }

        private void startMenuSpringLoop() {
            if (animRunning) {
                Choreographer.getInstance().removeFrameCallback(menuSpringTick);
            }
            lastFrameNanos = 0L;
            animRunning = true;
            Choreographer.getInstance().postFrameCallback(menuSpringTick);
        }

        @Override
        protected void onDetachedFromWindow() {
            if (animRunning) {
                animRunning = false;
                Choreographer.getInstance().removeFrameCallback(menuSpringTick);
            }
            if (shadowBmp != null) {
                shadowBmp.recycle();
                shadowBmp = null;
                shadowBmpW = -1;
                shadowBmpH = -1;
            }
            stateMachine.release();
            super.onDetachedFromWindow();
        }

        public boolean isAnimating() {
            return animRunning;
        }

        public CouiGlassFlyoutOverlay(Activity activity, boolean isDark, SurfaceViewBlurController blurController) {
            this(activity, isDark, blurController, null);
        }

        public CouiGlassFlyoutOverlay(Activity activity, boolean isDark, SurfaceViewBlurController blurController,
                CouiLiquidGlassNavBar navBar) {
            super(activity);
            this.activity = activity;
            this.isDark = isDark;
            this.blurController = blurController;
            this.navBar = navBar;
            setVisibility(View.GONE);
            setClickable(true);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClipChildren(false);
            setClipToPadding(false);
            setBackgroundColor(Color.TRANSPARENT);

            setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismiss();
                }
            });

            cardView = new GlassFlyoutCardView(activity);
            cardView.setOrientation(LinearLayout.VERTICAL);
            cardView.setClickable(true);

            // Top quick-action strip: Forward, Bookmark, Download page, Reload
            quickBar = new LinearLayout(activity);
            quickBar.setBackgroundColor(Color.TRANSPARENT);
            quickBar.setOrientation(LinearLayout.HORIZONTAL);
            quickBar.setGravity(Gravity.CENTER_VERTICAL);
            quickBar.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 6));
            int[] quickIds = {MENU_FORWARD, MENU_BOOKMARK_PAGE, MENU_DOWNLOAD_PAGE, MENU_RELOAD};
            int[] quickIcons = {ICON_FORWARD, ICON_STAR, ICON_SAVE, ICON_RELOAD};
            String[] quickDesc = {"Forward", "Bookmark", "Download", "Reload"};
            for (int i = 0; i < quickIds.length; i++) {
                final int qId = quickIds[i];
                LinearLayout btn = new LinearLayout(activity);
                btn.setGravity(Gravity.CENTER);
                btn.setContentDescription(quickDesc[i]);
                btn.setClickable(true);
                btn.setFocusable(true);
                btn.setMinimumHeight(dp(activity, 40));
                btn.setBackground(createButtonBackground(isDark));
                FlyoutIconView iv = new FlyoutIconView(activity, quickIcons[i], isDark);
                int iconPx = dp(activity, miuix ? MiuixStyle.ICON_DP : 20f);
                btn.addView(iv, new LinearLayout.LayoutParams(iconPx, iconPx));
                btn.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        performCouiHaptic(v);
                        dismiss();
                        dispatchChromiumMenuAction(activity, qId);
                    }
                });
                LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                        0, dp(activity, 40), 1f);
                quickBar.addView(btn, qlp);
            }
            cardView.addView(quickBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            topDivider = new View(activity);
            topDivider.setBackgroundColor(dividerColor(isDark));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 0.75f)));
            dlp.leftMargin = dp(activity, 14);
            dlp.rightMargin = dp(activity, 14);
            cardView.addView(topDivider, miuix ? miuixDividerLayout() : dlp);

            // Scrollable vertical menu rows
            ScrollView sv = new ScrollView(activity);
            sv.setBackgroundColor(Color.TRANSPARENT);
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            sv.setVerticalScrollBarEnabled(false);

            listContainer = new LinearLayout(activity);
            listContainer.setBackgroundColor(Color.TRANSPARENT);
            listContainer.setOrientation(LinearLayout.VERTICAL);
            if (miuix) {
                listContainer.setPadding(0, 0, 0, dp(activity, MiuixStyle.MENU_BOTTOM_DP));
            } else {
                listContainer.setPadding(dp(activity, 6), dp(activity, 6), dp(activity, 6), dp(activity, 8));
            }
            buildMenuRows();
            sv.addView(listContainer, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            int maxListH = Math.min(dp(activity, 504),
                    Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.62f));
            cardView.addView(sv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            cardView.setMaxHeight(maxListH + dp(activity, 58));

            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                    dp(activity, miuix ? MiuixStyle.MENU_WIDTH_DP : 232), ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.END | Gravity.BOTTOM);
            clp.rightMargin = dp(activity, miuix ? MiuixStyle.BAR_SIDE_DP : 16);
            clp.bottomMargin = dp(activity, 90);
            if (miuix) clp.topMargin = systemStatusBarHeight(activity) + dp(activity, 8);
            addView(cardView, clp);
            // Hardware-accelerated native COUI frosted blur for Hamburger Flyout Menu (zero thick glass rim)
            if (blurController != null) {
                blurController.setSlot(SurfaceViewBlurController.SLOT_FLYOUT, cardView, cornerDp, 22);
            }
        }

        private void buildMenuRows() {
            listContainer.removeAllViews();
            if (miuix) {
                buildMiuixRows();
                return;
            }
            int textColor = isDark ? 0xF0FFFFFF : 0xFF191919;
            for (final MenuItemSpec item : MENU_ITEMS) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setClickable(true);
                row.setFocusable(true);
                row.setPadding(dp(activity, 12), 0, dp(activity, 12), 0);
                row.setBackground(createRowHighlightDrawable(activity, isDark, dpF(activity, 12f)));

                FlyoutIconView icon = new FlyoutIconView(activity, item.iconType, isDark);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                        dp(activity, 20), dp(activity, 20));
                ilp.rightMargin = dp(activity, 14);
                row.addView(icon, ilp);

                TextView label = new TextView(activity);
                label.setText(item.label);
                label.setTextColor(textColor);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
                label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                label.setSingleLine(true);
                row.addView(label, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                openOnClick(row, item.id);
                listContainer.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 44)));
            }
        }

        private void openOnClick(View row, final int itemId) {
            row.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    performCouiHaptic(v);
                    dismiss();
                    if (itemId == MENU_CUSTOMIZE) {
                        if (navBar != null) navBar.openCustomizePage();
                    } else {
                        dispatchChromiumMenuAction(activity, itemId);
                    }
                }
            });
        }

        private void buildMiuixRows() {
            for (int group = 0; group < MIUIX_GROUPS.length; group++) {
                if (group > 0) {
                    View divider = new View(activity);
                    divider.setBackgroundColor(dividerColor(isDark));
                    listContainer.addView(divider, miuixDividerLayout());
                }
                int[] ids = MIUIX_GROUPS[group];
                for (int id : ids) {
                    listContainer.addView(buildMiuixRow(findMenuItem(id)), new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, MiuixStyle.ROW_HEIGHT_DP)));
                }
            }
        }

        private View buildMiuixRow(MenuItemSpec item) {
            int side = dp(activity, MiuixStyle.ROW_SIDE_PADDING_DP);
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            row.setFocusable(true);
            row.setPadding(side, 0, side, 0);
            row.setBackground(MiuixStyle.rowBackground(isDark));

            int iconPx = dp(activity, MiuixStyle.ICON_DP);
            LinearLayout.LayoutParams iconLayout = new LinearLayout.LayoutParams(iconPx, iconPx);
            iconLayout.setMarginEnd(dp(activity, MiuixStyle.ICON_GAP_DP));
            row.addView(new FlyoutIconView(activity, item.iconType, isDark), iconLayout);

            TextView label = new TextView(activity);
            label.setTextColor(MiuixStyle.onSurfaceContainer(isDark));
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, MiuixStyle.TEXT_SP);
            label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            label.setSingleLine(true);
            label.setText(item.label);
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            openOnClick(row, item.id);
            return row;
        }

        private LinearLayout.LayoutParams miuixDividerLayout() {
            LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, MiuixStyle.DIVIDER_DP));
            int side = dp(activity, MiuixStyle.ROW_SIDE_PADDING_DP);
            int gap = dp(activity, MiuixStyle.DIVIDER_GAP_DP);
            layout.setMargins(side, gap, side, gap);
            return layout;
        }

        private int dividerColor(boolean dark) {
            if (miuix) return MiuixStyle.dividerLine(dark);
            return dark ? 0x22FFFFFF : 0x14000000;
        }

        private Drawable createButtonBackground(boolean dark) {
            return createRowHighlightDrawable(activity, dark, dpF(activity, 12f));
        }

        private static MenuItemSpec findMenuItem(int id) {
            for (MenuItemSpec item : MENU_ITEMS) {
                if (item.id == id) return item;
            }
            throw new IllegalArgumentException("No menu item " + id);
        }

        boolean isOutdated() {
            return miuix != MiuixStyle.isEnabled();
        }

        private static Drawable createRowHighlightDrawable(Context ctx, boolean dark, float cornerPx) {
            GradientDrawable mask = new GradientDrawable();
            mask.setShape(GradientDrawable.RECTANGLE);
            mask.setCornerRadius(cornerPx);
            mask.setColor(0xFFFFFFFF);
            int rippleCol = dark ? 0x26FFFFFF : 0x16000000;
            return new RippleDrawable(ColorStateList.valueOf(rippleCol), null, mask);
        }

        public void updateAnchorMargin(int bottomMarginPx) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) cardView.getLayoutParams();
            if (lp != null && lp.bottomMargin != bottomMarginPx) {
                lp.bottomMargin = bottomMarginPx;
                cardView.setLayoutParams(lp);
            }
        }

        public void updateTheme(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                topDivider.setBackgroundColor(dividerColor(dark));
                for (int i = 0; i < quickBar.getChildCount(); i++) {
                    View c = quickBar.getChildAt(i);
                    c.setBackground(createButtonBackground(dark));
                    if (c instanceof ViewGroup && ((ViewGroup) c).getChildCount() > 0) {
                        View iv = ((ViewGroup) c).getChildAt(0);
                        if (iv instanceof FlyoutIconView) ((FlyoutIconView) iv).setDarkMode(dark);
                    }
                }
                buildMenuRows();
                cardView.invalidate();
            }
        }

        void setNavBar(CouiLiquidGlassNavBar nb) {
            this.navBar = nb;
        }

        void invalidateCard() {
            if (cardView != null) cardView.invalidate();
        }

        public boolean isOpen() {
            return open;
        }

        public void show() {
            if (open) return;
            open = true;
            setVisibility(View.VISIBLE);
            requestFocus();
            cardView.animate().cancel();
            if (navBar != null) {
                navBar.markViewBackdropDirty();
            }
            cardView.setAlpha(0f);
            cardView.setScaleX(0.28f);
            cardView.setScaleY(0.28f);
            cardView.setTranslationY(dpF(activity, 18f));
            stateMachine.setMenuOpen(true);
            cardView.post(new Runnable() {
                @Override
                public void run() {
                    if (!open) return;
                    cardView.setPivotX(cardView.getWidth() * 0.88f);
                    cardView.setPivotY(cardView.getHeight());
                    startMenuSpringLoop();
                }
            });
        }

        public void dismiss() {
            if (!open) return;
            open = false;
            cardView.animate().cancel();
            cardView.setPivotX(cardView.getWidth() * 0.88f);
            cardView.setPivotY(cardView.getHeight());
            stateMachine.setMenuOpen(false);
            startMenuSpringLoop();
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            if (open && event.getKeyCode() == KeyEvent.KEYCODE_BACK
                    && event.getAction() == KeyEvent.ACTION_UP) {
                dismiss();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }

        private final class GlassFlyoutCardView extends LinearLayout {
            private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF cardRect = new RectF();
            private int maxHeightPx = Integer.MAX_VALUE;
            private int lastGradW = -1, lastGradH = -1;
            private boolean lastGradDark = false;
            private LinearGradient cachedSheen = null;
            private LinearGradient cachedRim = null;

            GlassFlyoutCardView(Context ctx) {
                super(ctx);
                setWillNotDraw(false);
                // Round 16: Zero View elevation! Android HWUI's opaque-occluder shadow mesh punches a sharp
                // 90-degree inner rectangle cutout while bleeding penumbra across the translucent rim (menu-white-box.jpg).
                // Outer drop shadow is rendered cleanly in CouiGlassFlyoutOverlay.dispatchDraw() via clipOutPath().
                setElevation(0f);
                final float radiusPx = dpF(ctx, cornerDp);
                setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                        outline.setAlpha(0f);
                    }
                });
                setClipToOutline(true);

                rimPaint.setStyle(Paint.Style.STROKE);
                rimPaint.setStrokeWidth(dpF(ctx, 1.0f));
            }

            void setMaxHeight(int px) {
                this.maxHeightPx = px;
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                if (maxHeightPx > 0 && maxHeightPx < Integer.MAX_VALUE) {
                    heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST);
                }
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                int w = getWidth();
                int h = getHeight();
                if (w > 0 && h > 0) {
                    float r = dpF(getContext(), cornerDp);
                    cardRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);
                    boolean viewBlur = (navBar != null && navBar.drawViewBackdropBlur(canvas, this, cardRect, r));
                    boolean realBlur = viewBlur || ((navBar == null || !navBar.isInViewBackdropMode())
                            && blurController != null && blurController.isBlurActive());
                    if (miuix) {
                        if (realBlur) {
                            bgPaint.setColor(isDark ? 0xC8202024 : 0xC8FFFFFF);
                        } else {
                            bgPaint.setColor(MiuixStyle.surfaceContainer(isDark));
                        }
                        canvas.drawRoundRect(cardRect, r, r, bgPaint);
                        if (realBlur) {
                            rimPaint.setShader(null);
                            rimPaint.setStrokeWidth(1.0f);
                            rimPaint.setColor(isDark ? 0x22FFFFFF : 0x18000000);
                            canvas.drawRoundRect(cardRect, r - 0.5f, r - 0.5f, rimPaint);
                        }
                        super.onDraw(canvas);
                        return;
                    }
                    // Hardware-accelerated native COUI frosted blur + clean translucent glaze + 1px hairline
                    if (realBlur) {
                        bgPaint.setColor(isDark ? 0xC4202024 : 0xC4FFFFFF);
                    } else {
                        bgPaint.setColor(isDark ? 0xF2242426 : 0xF2FFFFFF);
                    }
                    canvas.drawRoundRect(cardRect, r, r, bgPaint);

                    rimPaint.setShader(null);
                    rimPaint.setStrokeWidth(1.0f);
                    rimPaint.setColor(isDark ? 0x22FFFFFF : 0x18000000);
                    canvas.drawRoundRect(cardRect, r - 0.5f, r - 0.5f, rimPaint);
                }
                super.onDraw(canvas);
            }
        }

        private static final class FlyoutIconView extends View {
            private final int fluentIconId;
            private boolean isDark;
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            FlyoutIconView(Context ctx, int iconType, boolean isDark) {
                super(ctx);
                this.fluentIconId = mapToFluentIcon(iconType);
                this.isDark = isDark;
                p.setStyle(Paint.Style.FILL);
            }

            private static int mapToFluentIcon(int iconType) {
                switch (iconType) {
                    case ICON_NEW_TAB: return FluentIcons.NEW_TAB;
                    case ICON_INCOGNITO: return FluentIcons.INCOGNITO;
                    case ICON_BOOKMARKS: return FluentIcons.BOOKMARKS;
                    case ICON_STAR: return FluentIcons.BOOKMARK_STAR;
                    case ICON_HISTORY: return FluentIcons.HISTORY;
                    case ICON_DOWNLOADS: return FluentIcons.DOWNLOADS;
                    case ICON_SAVE: return FluentIcons.DOWNLOAD_PAGE;
                    case ICON_EXTENSIONS: return FluentIcons.EXTENSIONS;
                    case ICON_CUSTOMIZE: return FluentIcons.CUSTOMIZE;
                    case ICON_SHARE: return FluentIcons.SHARE;
                    case ICON_FIND: return FluentIcons.FIND_IN_PAGE;
                    case ICON_DESKTOP: return FluentIcons.DESKTOP_SITE;
                    case ICON_SETTINGS: return FluentIcons.SETTINGS;
                    case ICON_FORWARD: return FluentIcons.FORWARD;
                    case ICON_RELOAD: return FluentIcons.RELOAD;
                    default: return FluentIcons.SETTINGS;
                }
            }

            void setDarkMode(boolean dark) {
                this.isDark = dark;
                invalidate();
            }

            @Override
            protected void onDraw(Canvas c) {
                super.onDraw(c);
                float w = getWidth();
                float h = getHeight();
                if (w <= 0 || h <= 0) return;
                boolean miuix = MiuixStyle.isEnabled();
                p.setColor(miuix ? MiuixStyle.onSurfaceContainer(isDark) : isDark ? 0xEBFFFFFF : 0xFF191919);
                float sz = Math.min(w, h) * (miuix ? 1f : 1.04f);
                FluentIcons.drawCentered(c, fluentIconId, w * 0.5f, h * 0.5f, sz, p);
            }
        }
    }

    // =========================================================================
    // ROUND 21: Native Chromium Extensions Bridge (Unified Expandable Pill + Direct Action Popup)
    // =========================================================================

    private static final WeakHashMap<Activity, WeakReference<Object>> sExtMediators = new WeakHashMap<>();
    private static final ArrayList<WeakReference<Object>> sPendingExtMediators = new ArrayList<>(4);
    private static WeakReference<View> sPendingExtAnchorRef;
    private static long sPendingExtAnchorTimeMs = 0L;

    private static volatile boolean sExtReflectInit = false;
    private static Field sExtMedActivityField;   // Lqg5.r (ChromeTabbedActivity)
    private static Field sExtMedWindowField;     // Lqg5.s (WindowAndroid)
    private static Field sExtMedTabSuppField;    // Lqg5.w (Lwha -> .s Tab)
    private static Field sExtMedBridgeField;     // Lqg5.F (ExtensionsToolbarBridge)
    private static Field sExtMedListContField;   // Lqg5.z (Lyf5 -> .a Lzf5 -> .s ExtensionActionListRecyclerView)
    private static Method sExtMedClosePopupMethod; // Lqg5.c()
    private static Field sExtTabSuppValField;    // Lwha.s (Tab)
    private static Field sExtBridgeNativeField;  // ExtensionsToolbarBridge.r (long)
    private static Field sExtActionTitleField;   // ExtensionAction.b (String)
    private static Field sExtActionNameField;    // ExtensionAction.d (String)
    private static Method sExtJniGetIdsMethod;   // LJ/N.OJ(int, long)
    private static Method sExtJniGetActionMethod;// LJ/N.OJOO(int, long, Object, Object)
    private static Method sExtJniClickMethod;    // LJ/N.VIJO(int, int, long, Object)
    private static Method sExtIconHelperMethod;  // Lrf5.a(Context, WindowAndroid, ExtensionsToolbarBridge, String, WebContents)
    private static Method sExtTabGetWebContents; // Tab.getWebContents()
    private static Method sExtRecyclerFlushMethod; // ExtensionActionListRecyclerView.K0()

    private static final class ExtItem {
        final String id;
        final String title;
        final Bitmap icon;

        ExtItem(String id, String title, Bitmap icon) {
            this.id = id;
            this.title = title;
            this.icon = icon;
        }
    }

    private static void ensureExtReflection(Object mediator) {
        if (sExtReflectInit || mediator == null) return;
        try {
            Class<?> medCls = mediator.getClass();
            ClassLoader cl = medCls.getClassLoader();
            sExtMedActivityField = medCls.getDeclaredField("r");
            sExtMedActivityField.setAccessible(true);
            sExtMedWindowField = medCls.getDeclaredField("s");
            sExtMedWindowField.setAccessible(true);
            sExtMedTabSuppField = medCls.getDeclaredField("w");
            sExtMedTabSuppField.setAccessible(true);
            sExtMedBridgeField = medCls.getDeclaredField("G");
            sExtMedBridgeField.setAccessible(true);
            sExtMedListContField = medCls.getDeclaredField("z");
            sExtMedListContField.setAccessible(true);
            sExtMedClosePopupMethod = medCls.getDeclaredMethod("c");
            sExtMedClosePopupMethod.setAccessible(true);

            Class<?> bridgeCls = Class.forName(
                    "org.chromium.chrome.browser.ui.extensions.ExtensionsToolbarBridge", false, cl);
            sExtBridgeNativeField = bridgeCls.getDeclaredField("r");
            sExtBridgeNativeField.setAccessible(true);

            Class<?> actCls = Class.forName(
                    "org.chromium.chrome.browser.ui.extensions.ExtensionAction", false, cl);
            sExtActionTitleField = actCls.getDeclaredField("b");
            sExtActionTitleField.setAccessible(true);
            sExtActionNameField = actCls.getDeclaredField("d");
            sExtActionNameField.setAccessible(true);

            Class<?> jnCls = Class.forName("J.N", false, cl);
            sExtJniGetIdsMethod = jnCls.getDeclaredMethod("OJ", int.class, long.class);
            sExtJniGetIdsMethod.setAccessible(true);
            sExtJniGetActionMethod = jnCls.getDeclaredMethod(
                    "OJOO", int.class, long.class, Object.class, Object.class);
            sExtJniGetActionMethod.setAccessible(true);
            sExtJniClickMethod = jnCls.getDeclaredMethod(
                    "VIJO", int.class, int.class, long.class, Object.class);
            sExtJniClickMethod.setAccessible(true);

            Class<?> rf5Cls = Class.forName("nh5", false, cl);
            for (Method m : rf5Cls.getDeclaredMethods()) {
                if ("a".equals(m.getName()) && m.getParameterTypes().length == 5
                        && Bitmap.class.isAssignableFrom(m.getReturnType())) {
                    m.setAccessible(true);
                    sExtIconHelperMethod = m;
                    break;
                }
            }

            Class<?> rvCls = Class.forName(
                    "org.chromium.chrome.browser.toolbar.extensions.ExtensionActionListRecyclerView",
                    false, cl);
            sExtRecyclerFlushMethod = rvCls.getDeclaredMethod("K0");
            sExtRecyclerFlushMethod.setAccessible(true);

            sExtReflectInit = true;
            Log.i(TAG, "CouiExtBridge reflection ready (iconHelper=" + (sExtIconHelperMethod != null) + ")");
        } catch (Throwable t) {
            Log.w(TAG, "CouiExtBridge reflection init failed", t);
        }
    }

    /** Called by smali hook at entry of Lqg5.h() (ExtensionActionListMediator.reconcileActionItems).
     *  O(1) zero-reflection enqueue on cold start; reflection resolves strictly lazily on extension menu open. */
    public static void registerExtensionMediator(Object mediator) {
        if (mediator == null) return;
        synchronized (sPendingExtMediators) {
            for (int i = sPendingExtMediators.size() - 1; i >= 0; i--) {
                Object existing = sPendingExtMediators.get(i).get();
                if (existing == null) {
                    sPendingExtMediators.remove(i);
                } else if (existing == mediator) {
                    return;
                }
            }
            sPendingExtMediators.add(new WeakReference<>(mediator));
        }
    }

    private static void flushPendingExtensionMediators() {
        List<Object> pending = null;
        synchronized (sPendingExtMediators) {
            if (sPendingExtMediators.isEmpty()) return;
            pending = new ArrayList<>(sPendingExtMediators.size());
            for (int i = 0; i < sPendingExtMediators.size(); i++) {
                Object m = sPendingExtMediators.get(i).get();
                if (m != null) pending.add(m);
            }
            sPendingExtMediators.clear();
        }
        for (int i = 0; i < pending.size(); i++) {
            Object med = pending.get(i);
            try {
                ensureExtReflection(med);
                if (sExtMedActivityField == null) continue;
                Object actObj = sExtMedActivityField.get(med);
                if (actObj instanceof Activity) {
                    synchronized (sExtMediators) {
                        sExtMediators.put((Activity) actObj, new WeakReference<>(med));
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "flushPendingExtensionMediators failed", t);
            }
        }
    }

    /** Called by smali hook at end of Lqg5.j() when Chromium queues an extension popup runnable. */
    public static void onExtensionActionListQueued(View recyclerView) {
        if (recyclerView == null) return;
        long age = SystemClock.uptimeMillis() - sPendingExtAnchorTimeMs;
        if (age >= 0L && age < 4500L) {
            final View rv = recyclerView;
            rv.post(new Runnable() {
                @Override
                public void run() {
                    flushExtensionRecycler(rv);
                }
            });
        }
    }

    /** Called by smali hook in Leg5.run() right before constructing Lz8i(anchorView). */
    public static View resolveExtensionPopupAnchor(View origAnchor, String actionId) {
        long age = SystemClock.uptimeMillis() - sPendingExtAnchorTimeMs;
        if (age >= 0L && age < 4500L && sPendingExtAnchorRef != null) {
            View custom = sPendingExtAnchorRef.get();
            if (custom != null && custom.isAttachedToWindow() && custom.getWidth() > 0 && custom.getHeight() > 0) {
                Log.i(TAG, "CouiExtBridge anchoring popup for " + actionId + " to visible COUI bottom anchor");
                return custom;
            }
        }
        return origAnchor;
    }

    private static void flushExtensionRecycler(View recyclerView) {
        if (recyclerView == null || sExtRecyclerFlushMethod == null) return;
        try {
            sExtRecyclerFlushMethod.invoke(recyclerView);
        } catch (Throwable t) {
            Log.w(TAG, "flushExtensionRecycler failed", t);
        }
    }

    private static Object getExtensionMediator(Activity activity) {
        if (activity == null) return null;
        flushPendingExtensionMediators();
        synchronized (sExtMediators) {
            WeakReference<Object> ref = sExtMediators.get(activity);
            return ref != null ? ref.get() : null;
        }
    }

    private static long extractExtBridgeNativePtr(Object bridge) {
        if (bridge == null || sExtBridgeNativeField == null) return 0L;
        try {
            Object raw = sExtBridgeNativeField.get(bridge);
            if (raw == null) return 0L;
            if (raw instanceof Long) return ((Long) raw).longValue();
            // Chromium 159 wraps native pointers in org.jni_zero.JniUniquePtr (JniPtrImplBase.a() -> long)
            Method ma = raw.getClass().getMethod("a");
            ma.setAccessible(true);
            Object val = ma.invoke(raw);
            if (val instanceof Long) return ((Long) val).longValue();
        } catch (Throwable t) {
            Log.w(TAG, "extractExtBridgeNativePtr failed", t);
        }
        return 0L;
    }

    private static List<ExtItem> queryInstalledExtensions(Activity activity) {
        List<ExtItem> out = new ArrayList<>();
        try {
            Object med = getExtensionMediator(activity);
            if (med == null) return out;
            ensureExtReflection(med);
            if (!sExtReflectInit) return out;

            Object bridge = sExtMedBridgeField.get(med);
            if (bridge == null) return out;
            long nativePtr = extractExtBridgeNativePtr(bridge);
            if (nativePtr == 0L) return out;

            Object windowAndroid = sExtMedWindowField.get(med);
            Object webContents = null;
            Object tabSupp = sExtMedTabSuppField.get(med);
            if (tabSupp != null) {
                if (sExtTabSuppValField == null) {
                    sExtTabSuppValField = tabSupp.getClass().getDeclaredField("s");
                    sExtTabSuppValField.setAccessible(true);
                }
                Object tab = sExtTabSuppValField.get(tabSupp);
                if (tab != null) {
                    if (sExtTabGetWebContents == null) {
                        sExtTabGetWebContents = tab.getClass().getMethod("getWebContents");
                        sExtTabGetWebContents.setAccessible(true);
                    }
                    webContents = sExtTabGetWebContents.invoke(tab);
                }
            }

            Object idsObj = sExtJniGetIdsMethod.invoke(null, 0x39, nativePtr);
            if (!(idsObj instanceof String[])) return out;
            String[] ids = (String[]) idsObj;
            for (String id : ids) {
                if (id == null || id.isEmpty()) continue;
                String title = id;
                try {
                    Object action = sExtJniGetActionMethod.invoke(null, 5, nativePtr, id, webContents);
                    if (action != null) {
                        String n = (String) sExtActionNameField.get(action);
                        String t = (String) sExtActionTitleField.get(action);
                        if (n != null && !n.isEmpty()) title = n;
                        else if (t != null && !t.isEmpty()) title = t;
                    }
                } catch (Throwable ignored) {}

                Bitmap icon = null;
                if (sExtIconHelperMethod != null) {
                    try {
                        Object bmpObj = sExtIconHelperMethod.invoke(
                                null, activity, windowAndroid, bridge, id, webContents);
                        if (bmpObj instanceof Bitmap && !((Bitmap) bmpObj).isRecycled()) {
                            icon = (Bitmap) bmpObj;
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "queryInstalledExtensions icon fetch failed for " + id, t);
                    }
                }
                Log.i(TAG, "CouiExtBridge item[" + out.size() + "] id=" + id + " title=" + title
                        + " bmp=" + (icon != null ? (icon.getWidth() + "x" + icon.getHeight()) : "null"));
                out.add(new ExtItem(id, title, icon));
            }
        } catch (Throwable t) {
            Log.w(TAG, "queryInstalledExtensions failed", t);
        }
        return out;
    }

    private static boolean triggerExtensionPopup(Activity activity, String actionId, View visibleAnchor) {
        if (activity == null || actionId == null || actionId.isEmpty()) return false;
        try {
            Object med = getExtensionMediator(activity);
            if (med == null) return false;
            ensureExtReflection(med);
            if (!sExtReflectInit) return false;

            Object bridge = sExtMedBridgeField.get(med);
            if (bridge == null) return false;
            long nativePtr = extractExtBridgeNativePtr(bridge);
            if (nativePtr == 0L) return false;

            // Close any existing popup first (matches Lgg5.onClick)
            try {
                sExtMedClosePopupMethod.invoke(med);
            } catch (Throwable ignored) {}

            // Register our visible bottom anchor before firing native ExecuteAction
            sPendingExtAnchorRef = (visibleAnchor != null) ? new WeakReference<>(visibleAnchor) : null;
            sPendingExtAnchorTimeMs = SystemClock.uptimeMillis();

            sExtJniClickMethod.invoke(null, 0x17, 1, nativePtr, actionId);

            // Belt-and-suspenders flush of ExtensionActionListRecyclerView.K0() in case top toolbar is hidden
            View rv = null;
            try {
                Object zObj = sExtMedListContField.get(med);
                if (zObj != null) {
                    Field fa = zObj.getClass().getDeclaredField("a");
                    fa.setAccessible(true);
                    Object aObj = fa.get(zObj);
                    if (aObj != null) {
                        Field fs = aObj.getClass().getDeclaredField("s");
                        fs.setAccessible(true);
                        Object sObj = fs.get(aObj);
                        if (sObj instanceof View) rv = (View) sObj;
                    }
                }
            } catch (Throwable ignored) {}
            if (rv != null) {
                final View rvFinal = rv;
                rvFinal.post(new Runnable() {
                    @Override
                    public void run() {
                        flushExtensionRecycler(rvFinal);
                    }
                });
                rvFinal.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        flushExtensionRecycler(rvFinal);
                    }
                }, 60L);
            }
            Log.i(TAG, "CouiExtBridge triggered native action popup for " + actionId);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "triggerExtensionPopup failed for " + actionId, t);
            return false;
        }
    }

    /**
     * Liquid Glass Hold + Swipe-Up Floating Extension Circle -> Unified Expandable Extension Pill.
     * - State 1 (Collapsed): exact 58dp Liquid Glass circle matching rightCircleView (native HWUI elevation shadow,
     *   zero heavy ALPHA_8 blotch) with Fluent UI puzzle icon.
     * - State 2 (Expanded): tapping the circle smoothly morphs horizontally rightward-anchored into a unified 58dp
     *   Liquid Glass capsule listing all installed extensions with their live native icons while puzzle morphs to
     *   Fluent UI Star (tapping Star opens chrome://extensions/).
     * - State 3 (Popup): tapping an extension icon invokes its direct native Chromium action popup anchored cleanly
     *   above the bottom Liquid Glass bar.
     */
    public static final class CouiExtensionQuickOverlay extends FrameLayout {
        private static final int STATE_CLOSED = 0;
        private static final int STATE_OPENING = 1;
        private static final int STATE_OPEN = 2;
        private static final int STATE_CLOSING = 3;

        private static final int BAND_SWIPE_NONE = 0;
        private static final int BAND_SWIPE_EXPANDING = 1;
        private static final int BAND_SWIPE_COLLAPSING = 2;

        private final Activity activity;
        private final SurfaceViewBlurController blurController;
        private CouiLiquidGlassNavBar navBar;
        private final ExtensionQuickCircleView circleView;
        private final int circleSizePx;
        private final int bandTouchSlop;
        private final float travelPx;
        private boolean isDark;

        private int menuState = STATE_CLOSED;
        private boolean animRunning = false;
        private boolean gestureHovered = false;
        private boolean expanded = false;
        private boolean launching = false;
        private long lastFrameNanos = 0L;

        // Horizontal-band swipe-LEFT (expand circle -> pill) & swipe-RIGHT (collapse pill -> circle) state
        private int bandSwipeMode = BAND_SWIPE_NONE;
        private float bandDownX = 0f, bandDownY = 0f;
        private float bandLastX = 0f;
        private long bandLastTimeMs = 0L;
        private float bandVelX = 0f; // px/sec
        private float bandTopCached = 0f, bandBotCached = 0f;
        private boolean bandDownInYBand = false;
        private boolean bandDownOnCircle = false;
        private boolean bandMovedBeyondSlop = false;

        // Installed extensions dynamically loaded when expanding
        private final List<ExtItem> extItems = new ArrayList<>();
        private int expandedWidthPx;
        private final Runnable asyncIconRefreshRunnable = new Runnable() {
            @Override
            public void run() {
                if (!expanded || !isOpen()) return;
                List<ExtItem> updated = queryInstalledExtensions(activity);
                if (!updated.isEmpty()) {
                    extItems.clear();
                    extItems.addAll(updated);
                    circleView.invalidate();
                }
            }
        };

        // 2nd-order interruptible springs (reveal, magnetic hover lift, elastic drag follow, horizontal pill morph)
        private float revealPos = 0f;
        private float revealVel = 0f;
        private float revealTarget = 0f;

        private float hoverPos = 0f;
        private float hoverVel = 0f;
        private float hoverTarget = 0f;

        private float dragOffsetY = 0f;
        private float dragVelY = 0f;
        private float dragTargetY = 0f;

        private float expandPos = 0f;
        private float expandVel = 0f;
        private float expandTarget = 0f;

        // Outside-only diffused COUI drop shadow (1:1 with CouiLiquidGlassNavBar.dispatchDraw via clipOutPath)
        private final Paint extShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path extShadowClip = new Path();
        private final RectF extShadowRect = new RectF();
        private final BlurMaskFilter extShadowBlur;
        private final int[] tmpLoc = new int[2];

        private final Choreographer.FrameCallback springTick = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (!animRunning) return;
                float dt = (lastFrameNanos == 0L)
                        ? 0.008f
                        : Math.max(0.004f, Math.min(0.025f, (frameTimeNanos - lastFrameNanos) / 1_000_000_000f));
                lastFrameNanos = frameTimeNanos;

                // Reveal spring: lively fluid overshoot on open (zeta ~0.70), snappy clean close (zeta ~0.92)
                float kRev = (revealTarget > 0.5f) ? 520f : 680f;
                float cRev = (revealTarget > 0.5f) ? 32f : 48f;
                float aRev = kRev * (revealTarget - revealPos) - cRev * revealVel;
                revealVel += aRev * dt;
                revealPos += revealVel * dt;

                // Magnetic hover scale/glow spring
                float aHov = 720f * (hoverTarget - hoverPos) - 42f * hoverVel;
                hoverVel += aHov * dt;
                hoverPos += hoverVel * dt;

                // Elastic vertical drag follow spring
                float aDrag = 560f * (dragTargetY - dragOffsetY) - 38f * dragVelY;
                dragVelY += aDrag * dt;
                dragOffsetY += dragVelY * dt;

                // Unified horizontal pill expansion spring (crisp, airy, gentle overshoot zeta ~0.78)
                float kExp = (expandTarget > 0.5f) ? 460f : 620f;
                float cExp = (expandTarget > 0.5f) ? 33.5f : 44f;
                float aExp = kExp * (expandTarget - expandPos) - cExp * expandVel;
                expandVel += aExp * dt;
                expandPos += expandVel * dt;

                applyTransforms();

                boolean revSettled = Math.abs(revealTarget - revealPos) < 0.003f && Math.abs(revealVel) < 0.01f;
                boolean hovSettled = Math.abs(hoverTarget - hoverPos) < 0.003f && Math.abs(hoverVel) < 0.01f;
                boolean dragSettled = Math.abs(dragTargetY - dragOffsetY) < 0.25f && Math.abs(dragVelY) < 1.0f;
                boolean expSettled = Math.abs(expandTarget - expandPos) < 0.003f && Math.abs(expandVel) < 0.01f;

                if (revSettled && hovSettled && dragSettled && expSettled) {
                    revealPos = revealTarget;
                    revealVel = 0f;
                    hoverPos = hoverTarget;
                    hoverVel = 0f;
                    dragOffsetY = dragTargetY;
                    dragVelY = 0f;
                    expandPos = expandTarget;
                    expandVel = 0f;
                    applyTransforms();
                    animRunning = false;
                    if (revealTarget < 0.5f) {
                        menuState = STATE_CLOSED;
                        expanded = false;
                        launching = false;
                        setClickable(false);
                        setVisibility(View.GONE);
                        if (blurController != null) blurController.update();
                    } else {
                        menuState = STATE_OPEN;
                    }
                } else {
                    Choreographer.getInstance().postFrameCallback(this);
                }
            }
        };

        public CouiExtensionQuickOverlay(Activity activity, boolean isDark,
                SurfaceViewBlurController blurController, CouiLiquidGlassNavBar navBar) {
            super(activity);
            this.activity = activity;
            this.isDark = isDark;
            this.blurController = blurController;
            this.navBar = navBar;
            this.circleSizePx = dp(activity, 58);
            this.bandTouchSlop = Math.max(dp(activity, 8), ViewConfiguration.get(activity).getScaledTouchSlop());
            this.expandedWidthPx = this.circleSizePx;
            this.travelPx = dpF(activity, 58f + 14f);
            this.extShadowBlur = new BlurMaskFilter(dpF(activity, 10f), BlurMaskFilter.Blur.NORMAL);

            setVisibility(View.GONE);
            setClickable(true);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClipChildren(false);
            setClipToPadding(false);
            setBackgroundColor(Color.TRANSPARENT);

            circleView = new ExtensionQuickCircleView(activity);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                    circleSizePx, circleSizePx, Gravity.END | Gravity.BOTTOM);
            clp.rightMargin = dp(activity, 16);
            clp.bottomMargin = dp(activity, 24 + 58 + 14);
            addView(circleView, clp);

            if (blurController != null) {
                // Match CouiLiquidGlassNavBar's exact COUI frosted blur radius (20dp) + 0px corner-bleed capsule clip
                blurController.setSlot(SurfaceViewBlurController.SLOT_EXTENSION, circleView, 0f, 20);
                circleView.addOnLayoutChangeListener(new OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                        if (l != ol || t != ot || r != orr || b != ob) {
                            blurController.update();
                        }
                    }
                });
            }
        }

        private void startSpringLoop() {
            if (!animRunning) {
                lastFrameNanos = 0L;
                animRunning = true;
                Choreographer.getInstance().postFrameCallback(springTick);
            }
        }

        private void applyTransforms() {
            float clampedExp = Math.max(0f, expandPos);
            int targetW = Math.max(circleSizePx,
                    Math.round(circleSizePx + (expandedWidthPx - circleSizePx) * clampedExp));
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) circleView.getLayoutParams();
            if (lp != null && lp.width != targetW) {
                lp.width = targetW;
                circleView.setLayoutParams(lp);
                circleView.invalidateOutline();
            }

            int cw = circleView.getWidth() > 0 ? circleView.getWidth() : targetW;
            int ch = circleView.getHeight() > 0 ? circleView.getHeight() : circleSizePx;
            if (cw > 0 && ch > 0) {
                // Keep pivot anchored cleanly at the right circle center so morphing & reveal grow naturally from ≡
                circleView.setPivotX(cw - circleSizePx * 0.5f);
                circleView.setPivotY(ch * 0.5f);
            }
            float clampedRev = Math.max(0f, revealPos);
            float clampedHov = Math.max(0f, Math.min(1.25f, hoverPos)) * (1f - Math.min(1f, clampedExp));
            float scale = (0.42f + 0.58f * clampedRev) * (1f + 0.08f * clampedHov);
            float ty = (1f - revealPos) * travelPx - dpF(activity, 3.0f) * clampedHov + dragOffsetY;
            float alpha = Math.max(0f, Math.min(1f, revealPos * 1.45f));

            circleView.setScaleX(Math.max(0.05f, scale));
            circleView.setScaleY(Math.max(0.05f, scale));
            circleView.setTranslationY(ty);
            circleView.setAlpha(alpha);
            circleView.setHoverProgress(clampedHov);
            circleView.setExpandProgress(clampedExp);
            circleView.invalidate();
            if (blurController != null) {
                blurController.update();
            }
            invalidate();
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            // Draw soft outside-only COUI diffuse drop shadow strictly OUTSIDE the frosted extension circle/capsule
            // via canvas.clipOutPath() — 1:1 with CouiLiquidGlassNavBar.dispatchDraw (zero HWUI white-box bleed!).
            if (circleView != null && circleView.getVisibility() == View.VISIBLE && circleView.getAlpha() > 0.05f) {
                int cw = circleView.getWidth();
                int ch = circleView.getHeight();
                if (cw > 0 && ch > 0) {
                    float cl = circleView.getLeft() + circleView.getTranslationX();
                    float ct = circleView.getTop() + circleView.getTranslationY();
                    float cr = Math.min(cw, ch) * 0.5f;
                    int baseA = isDark ? 0x42 : 0x18;
                    int a = Math.max(0, Math.min(255, Math.round(baseA * circleView.getAlpha())));
                    if (a > 0) {
                        int save = canvas.save();
                        float sx = circleView.getScaleX();
                        float sy = circleView.getScaleY();
                        if (sx != 1f || sy != 1f) {
                            canvas.scale(sx, sy, cl + circleView.getPivotX(), ct + circleView.getPivotY());
                        }
                        extShadowClip.rewind();
                        extShadowRect.set(cl, ct, cl + cw, ct + ch);
                        extShadowClip.addRoundRect(extShadowRect, cr, cr, Path.Direction.CW);
                        canvas.clipOutPath(extShadowClip);
                        extShadowPaint.setColor(Color.argb(a, 0, 0, 0));
                        extShadowPaint.setMaskFilter(extShadowBlur);
                        extShadowRect.offset(0f, dpF(activity, 3.5f));
                        canvas.drawRoundRect(extShadowRect, cr, cr, extShadowPaint);
                        canvas.restoreToCount(save);
                    }
                }
            }
            super.dispatchDraw(canvas);
        }

        private boolean computeHoverHit(float rawX, float rawY, float downRawX, float downRawY) {
            float targetCx;
            float targetCy;
            if (navBar != null && navBar.rightCircleView != null && navBar.rightCircleView.getWidth() > 0) {
                navBar.rightCircleView.getLocationOnScreen(tmpLoc);
                targetCx = tmpLoc[0] + navBar.rightCircleView.getWidth() * 0.5f;
                targetCy = tmpLoc[1] + navBar.rightCircleView.getHeight() * 0.5f - travelPx;
            } else {
                targetCx = downRawX;
                targetCy = downRawY - travelPx;
            }
            float dyUp = downRawY - rawY;
            float dx = rawX - targetCx;
            float dy = rawY - targetCy;
            float dist = (float) Math.hypot(dx, dy);
            return dist <= dpF(activity, 34f)
                    || (rawY <= targetCy + dpF(activity, 32f)
                        && dyUp >= dpF(activity, 44f)
                        && Math.abs(dx) <= dpF(activity, 48f));
        }

        public void showFromGesture(float rawX, float rawY, float downRawX, float downRawY) {
            launching = false;
            expanded = false;
            bandSwipeMode = BAND_SWIPE_NONE;
            expandPos = 0f;
            expandVel = 0f;
            expandTarget = 0f;
            expandedWidthPx = circleSizePx;
            circleView.resetScrollAndPress();
            menuState = STATE_OPENING;
            setClickable(true);
            setVisibility(View.VISIBLE);
            requestFocus();
            if (navBar != null) {
                navBar.markViewBackdropDirty();
            }
            // Pre-warm Chromium async CRX extension icon decoding while State 1 circle reveals
            queryInstalledExtensions(activity);
            revealTarget = 1f;
            if (revealPos < 0.05f) {
                revealPos = 0.05f;
                revealVel = 4.2f; // Crisp initial upward impulse out of rightCircleView
            }
            gestureHovered = computeHoverHit(rawX, rawY, downRawX, downRawY);
            hoverTarget = gestureHovered ? 1f : 0f;
            dragTargetY = 0f;
            applyTransforms();
            startSpringLoop();
        }

        public void onGestureMove(float rawX, float rawY, float downRawX, float downRawY) {
            if (menuState == STATE_CLOSED || menuState == STATE_CLOSING || expanded) return;
            boolean nowHover = computeHoverHit(rawX, rawY, downRawX, downRawY);
            if (nowHover != gestureHovered) {
                gestureHovered = nowHover;
                hoverTarget = nowHover ? 1f : 0f;
                if (nowHover) {
                    performCouiHaptic(circleView);
                }
            }
            // Soft elastic magnetic drag follow along Y while sliding up
            float dyUp = downRawY - rawY;
            float maxFollow = dpF(activity, 8f);
            float norm = (dyUp - travelPx * 0.65f) / dpF(activity, 90f);
            dragTargetY = -maxFollow * (float) Math.tanh(norm);
            startSpringLoop();
        }

        public void onGestureRelease(float rawX, float rawY, float downRawX, float downRawY) {
            dragTargetY = 0f;
            gestureHovered = false;
            // Land cleanly in sticky State 1 (floating 58dp Liquid Glass Extension circle above ≡).
            // Swiping LEFT on the circle smoothly expands into State 2 (Unified Expandable Extension Pill),
            // and swiping RIGHT along the pill's horizontal band smoothly collapses it back to State 1.
            hoverTarget = 0f;
            revealTarget = 1f;
            startSpringLoop();
        }

        private boolean prepareExpandedMetrics() {
            List<ExtItem> fresh = queryInstalledExtensions(activity);
            extItems.clear();
            extItems.addAll(fresh);
            if (extItems.isEmpty()) {
                return false;
            }
            int screenW = getWidth() > 0 ? getWidth() : activity.getResources().getDisplayMetrics().widthPixels;
            int maxPillW = Math.max(circleSizePx * 2, screenW - dp(activity, 32));
            int leftPad = dp(activity, 12);
            int slotW = dp(activity, 50);
            int divGap = dp(activity, 6);
            int desiredW = leftPad + extItems.size() * slotW + divGap + circleSizePx;
            expandedWidthPx = Math.min(maxPillW, Math.max(circleSizePx + dp(activity, 68), desiredW));
            return true;
        }

        private void expandToUnifiedPill() {
            if (launching) return;
            if (!prepareExpandedMetrics()) {
                // Zero installed extensions -> open chrome://extensions/ directly
                openExtensionsPage();
                return;
            }
            commitExpandToUnifiedPill(0f);
        }

        private void commitExpandToUnifiedPill(float dragVelXPxPerSec) {
            expanded = true;
            expandTarget = 1f;
            hoverTarget = 0f;
            float span = Math.max(dpF(activity, 72f), expandedWidthPx - circleSizePx);
            if (dragVelXPxPerSec < 0f) {
                expandVel = Math.max(expandVel, Math.min(8.5f, (-dragVelXPxPerSec) / span));
            }
            circleView.resetScrollAndPress();
            if (navBar != null) {
                navBar.markViewBackdropDirty();
            }
            performCouiHaptic(circleView);
            startSpringLoop();
            // Two one-shot async icon refreshes (zero polling) so lazy CRX icons (e.g. uBlock shield) render crisp
            removeCallbacks(asyncIconRefreshRunnable);
            postDelayed(asyncIconRefreshRunnable, 180L);
            postDelayed(asyncIconRefreshRunnable, 450L);
        }

        private void collapseToExtensionCircle(float dragVelXPxPerSec) {
            if (!expanded && expandTarget < 0.5f) return;
            removeCallbacks(asyncIconRefreshRunnable);
            expanded = false;
            expandTarget = 0f;
            revealTarget = 1f;
            hoverTarget = 0f;
            float span = Math.max(dpF(activity, 72f), expandedWidthPx - circleSizePx);
            if (dragVelXPxPerSec > 0f) {
                expandVel = Math.min(expandVel, -Math.min(8.5f, dragVelXPxPerSec / span));
            }
            circleView.resetScrollAndPress();
            if (navBar != null) {
                navBar.markViewBackdropDirty();
            }
            performCouiHaptic(circleView);
            startSpringLoop();
        }

        private void stopSpringForInteractiveDrag() {
            if (animRunning) {
                animRunning = false;
                Choreographer.getInstance().removeFrameCallback(springTick);
            }
            expandVel = 0f;
            hoverPos = 0f;
            hoverVel = 0f;
            hoverTarget = 0f;
        }

        private void updateBandMetricsFromCircle() {
            float yPad = dpF(activity, 12f);
            bandTopCached = circleView.getTop() + circleView.getTranslationY() - yPad;
            bandBotCached = circleView.getBottom() + circleView.getTranslationY() + yPad;
        }

        private boolean canStartBandCollapse(float downX, float curY, float dx, float dy) {
            if (!expanded || !bandDownInYBand) return false;
            float ySlop = dpF(activity, 18f);
            if (curY < bandTopCached - ySlop || curY > bandBotCached + ySlop) return false;
            if (dx <= bandTouchSlop || Math.abs(dx) <= Math.abs(dy) * 1.35f) return false;
            // If many extensions are scrolled right, let the strip scroll back to 0 before collapsing
            if (circleView.hasScrollOffset()
                    && downX >= circleView.getLeft()
                    && downX < circleView.getLeft() + circleView.getDividerX(circleView.getWidth())) {
                return false;
            }
            return true;
        }

        private boolean canStartBandExpand(float curY, float dx, float dy) {
            if (expanded || !bandDownOnCircle) return false;
            float ySlop = dpF(activity, 18f);
            if (curY < bandTopCached - ySlop || curY > bandBotCached + ySlop) return false;
            return dx < -bandTouchSlop && Math.abs(dx) > Math.abs(dy) * 1.25f;
        }

        private void updateBandVelocity(MotionEvent ev) {
            long now = ev.getEventTime();
            long dtMs = now - bandLastTimeMs;
            if (dtMs > 0 && dtMs < 120) {
                float inst = (ev.getX() - bandLastX) * 1000f / dtMs;
                bandVelX = bandVelX * 0.45f + inst * 0.55f;
            }
            bandLastX = ev.getX();
            bandLastTimeMs = now;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (!isOpen() || launching) return false;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    bandSwipeMode = BAND_SWIPE_NONE;
                    bandDownX = ev.getX();
                    bandDownY = ev.getY();
                    bandLastX = bandDownX;
                    bandLastTimeMs = ev.getEventTime();
                    bandVelX = 0f;
                    bandMovedBeyondSlop = false;
                    updateBandMetricsFromCircle();
                    bandDownInYBand = (bandDownY >= bandTopCached && bandDownY <= bandBotCached);
                    float xSlop = dpF(activity, 16f);
                    bandDownOnCircle = bandDownInYBand
                            && bandDownX >= circleView.getLeft() - xSlop
                            && bandDownX <= circleView.getRight() + xSlop;
                    return false;
                }
                case MotionEvent.ACTION_MOVE: {
                    updateBandVelocity(ev);
                    float dx = ev.getX() - bandDownX;
                    float dy = ev.getY() - bandDownY;
                    if (Math.hypot(dx, dy) > bandTouchSlop) {
                        bandMovedBeyondSlop = true;
                    }
                    if (bandSwipeMode != BAND_SWIPE_NONE) {
                        return true;
                    }
                    if (canStartBandExpand(ev.getY(), dx, dy)) {
                        if (prepareExpandedMetrics()) {
                            bandSwipeMode = BAND_SWIPE_EXPANDING;
                            stopSpringForInteractiveDrag();
                            circleView.resetScrollAndPress();
                            return true;
                        }
                    } else if (canStartBandCollapse(bandDownX, ev.getY(), dx, dy)) {
                        bandSwipeMode = BAND_SWIPE_COLLAPSING;
                        stopSpringForInteractiveDrag();
                        circleView.resetScrollAndPress();
                        return true;
                    }
                    return false;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    bandSwipeMode = BAND_SWIPE_NONE;
                    return false;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (!isOpen() || launching) return false;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    // Touch started outside circleView (e.g., to the left of the unified pill inside its horizontal Y-band)
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    updateBandVelocity(ev);
                    float dx = ev.getX() - bandDownX;
                    float dy = ev.getY() - bandDownY;
                    if (Math.hypot(dx, dy) > bandTouchSlop) {
                        bandMovedBeyondSlop = true;
                    }
                    if (bandSwipeMode == BAND_SWIPE_NONE) {
                        if (canStartBandExpand(ev.getY(), dx, dy) && prepareExpandedMetrics()) {
                            bandSwipeMode = BAND_SWIPE_EXPANDING;
                            stopSpringForInteractiveDrag();
                            circleView.resetScrollAndPress();
                        } else if (canStartBandCollapse(bandDownX, ev.getY(), dx, dy)) {
                            bandSwipeMode = BAND_SWIPE_COLLAPSING;
                            stopSpringForInteractiveDrag();
                            circleView.resetScrollAndPress();
                        }
                    }
                    if (bandSwipeMode == BAND_SWIPE_EXPANDING) {
                        float span = Math.max(dpF(activity, 72f), expandedWidthPx - circleSizePx);
                        float p = Math.max(0f, Math.min(1.06f, -dx / span));
                        expandPos = p;
                        applyTransforms();
                        return true;
                    }
                    if (bandSwipeMode == BAND_SWIPE_COLLAPSING) {
                        float span = Math.max(dpF(activity, 72f), expandedWidthPx - circleSizePx);
                        float p = Math.max(0f, Math.min(1f, 1f - dx / span));
                        expandPos = p;
                        applyTransforms();
                        return true;
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    boolean isUp = (ev.getActionMasked() == MotionEvent.ACTION_UP);
                    float dx = ev.getX() - bandDownX;
                    int mode = bandSwipeMode;
                    bandSwipeMode = BAND_SWIPE_NONE;
                    if (mode == BAND_SWIPE_EXPANDING) {
                        if (isUp && (-dx >= dpF(activity, 24f) || expandPos >= 0.25f || bandVelX < -dpF(activity, 320f))) {
                            commitExpandToUnifiedPill(bandVelX);
                        } else {
                            expanded = false;
                            expandTarget = 0f;
                            startSpringLoop();
                        }
                        return true;
                    }
                    if (mode == BAND_SWIPE_COLLAPSING) {
                        if (isUp && (dx >= dpF(activity, 24f) || expandPos <= 0.75f || bandVelX > dpF(activity, 320f))) {
                            collapseToExtensionCircle(bandVelX);
                        } else {
                            expanded = true;
                            expandTarget = 1f;
                            startSpringLoop();
                        }
                        return true;
                    }
                    // Plain tap outside the circle/pill dismisses the overlay; vertical or off-band swipes do NOT dismiss/collapse
                    if (isUp && !bandMovedBeyondSlop && !bandDownOnCircle) {
                        dismiss();
                    }
                    return true;
                }
            }
            return true;
        }

        private void openExtensionsPage() {
            if (launching) return;
            launching = true;
            performCouiHaptic(circleView);
            dismiss();
            if (navBar != null) {
                navBar.dispatchNavAction(CouiLiquidGlassNavBar.ACTION_EXTENSIONS);
            }
        }

        private void openDirectExtensionPopup(ExtItem item) {
            if (launching || item == null) return;
            launching = true;
            performCouiHaptic(circleView);
            View anchor = (navBar != null && navBar.rightCircleView != null) ? navBar.rightCircleView : navBar;
            dismiss();
            boolean triggered = triggerExtensionPopup(activity, item.id, anchor);
            if (!triggered && navBar != null) {
                navBar.dispatchNavAction(CouiLiquidGlassNavBar.ACTION_EXTENSIONS);
            }
        }

        public void dismiss() {
            if (menuState == STATE_CLOSED || menuState == STATE_CLOSING) return;
            menuState = STATE_CLOSING;
            removeCallbacks(asyncIconRefreshRunnable);
            setClickable(false); // Never block touch events to newly opened native extension popup!
            gestureHovered = false;
            expanded = false;
            bandSwipeMode = BAND_SWIPE_NONE;
            revealTarget = 0f;
            hoverTarget = 0f;
            dragTargetY = 0f;
            expandTarget = 0f;
            startSpringLoop();
        }

        public boolean isOpen() {
            return menuState == STATE_OPENING || menuState == STATE_OPEN;
        }

        public boolean isAnimating() {
            return animRunning;
        }

        void setNavBar(CouiLiquidGlassNavBar nb) {
            this.navBar = nb;
        }

        void invalidateCircle() {
            if (circleView != null) circleView.invalidate();
        }

        public void updateAnchorMargin(int bottomMarginPx) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) circleView.getLayoutParams();
            if (lp != null && lp.bottomMargin != bottomMarginPx) {
                lp.bottomMargin = bottomMarginPx;
                circleView.setLayoutParams(lp);
            }
        }

        public void updateTheme(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                circleView.invalidate();
                invalidate();
            }
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            if (isOpen() && event.getKeyCode() == KeyEvent.KEYCODE_BACK
                    && event.getAction() == KeyEvent.ACTION_UP) {
                dismiss();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }

        @Override
        protected void onDetachedFromWindow() {
            if (animRunning) {
                animRunning = false;
                Choreographer.getInstance().removeFrameCallback(springTick);
            }
            super.onDetachedFromWindow();
        }

        /**
         * Detached 58dp COUI ColorOS 17 Frosted Extension Circle -> Morphing Unified Extension Capsule.
         * Matches AccessoryCircleView & CenterCapsuleView 1:1: hardware SurfaceControl/RenderNode frosted blur
         * (0 px corner bleed), clean translucent neutral COUI glaze, crisp 1px hairline border, and outside-only
         * diffused drop shadow (zero HWUI elevation seam, zero thick Liquid Glass rims/bevels/sheen).
         */
        private final class ExtensionQuickCircleView extends View {
            private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint spotlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint pressPillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint iconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            private final Paint fallbackBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint fallbackTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF pillRect = new RectF();
            private final RectF iconDst = new RectF();
            private final RectF slotHighlight = new RectF();
            private float hoverProgress = 0f;
            private float expandProgress = 0f;
            private float touchX = -1f, touchY = -1f;
            private float downX = 0f, downY = 0f;
            private float extScrollPx = 0f;
            private float downScrollPx = 0f;
            private boolean draggingStrip = false;
            private int pressedSlot = -2; // -2 = none, -1 = right puzzle/star slot, >=0 = extension index
            private final int touchSlop;

            ExtensionQuickCircleView(Context ctx) {
                super(ctx);
                this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
                setBackground(null);
                // Zero HWUI elevation shadow: CouiExtensionQuickOverlay.dispatchDraw renders outside-only shadow
                // via clipOutPath — 1:1 with AccessoryCircleView & CenterCapsuleView (zero inner white-box bleed!).
                setElevation(0f);
                setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        int w = view.getWidth();
                        int h = view.getHeight();
                        if (w > 0 && h > 0) {
                            outline.setRoundRect(0, 0, w, h, Math.min(w, h) * 0.5f);
                            outline.setAlpha(0f);
                        }
                    }
                });
                setClipToOutline(true);
                borderPaint.setStyle(Paint.Style.STROKE);
                borderPaint.setStrokeWidth(1.0f);
                dividerPaint.setStyle(Paint.Style.STROKE);
                dividerPaint.setStrokeCap(Paint.Cap.ROUND);
                iconFillPaint.setStyle(Paint.Style.FILL);
                fallbackTextPaint.setTextAlign(Paint.Align.CENTER);
                fallbackTextPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                fallbackTextPaint.setTextSize(dpF(ctx, 13f));
            }

            void setHoverProgress(float h) {
                this.hoverProgress = Math.max(0f, Math.min(1.25f, h));
            }

            void setExpandProgress(float e) {
                this.expandProgress = Math.max(0f, e);
            }

            void resetScrollAndPress() {
                extScrollPx = 0f;
                draggingStrip = false;
                pressedSlot = -2;
                touchX = -1f;
                touchY = -1f;
            }

            boolean hasScrollOffset() {
                return extScrollPx > 0.5f;
            }

            private float getSlotWidthPx() {
                return dpF(getContext(), 50f);
            }

            private float getLeftPadPx() {
                return dpF(getContext(), 12f);
            }

            private float getDividerX(int w) {
                return w - circleSizePx;
            }

            private float getMaxScrollPx(int w) {
                float availW = Math.max(0f, getDividerX(w) - getLeftPadPx() - dpF(getContext(), 6f));
                float contentW = extItems.size() * getSlotWidthPx();
                return Math.max(0f, contentW - availW);
            }

            private int hitTestSlot(float x, float y, int w, int h) {
                float slop = dpF(getContext(), 10f);
                if (x < -slop || x > w + slop || y < -slop || y > h + slop) return -2;
                if (!expanded || expandProgress < 0.35f) {
                    return -1; // Collapsed circle -> single button
                }
                float divX = getDividerX(w);
                if (x >= divX) {
                    return -1; // Rightmost Star slot
                }
                float relX = x - getLeftPadPx() + extScrollPx;
                int idx = (int) Math.floor(relX / getSlotWidthPx());
                if (idx >= 0 && idx < extItems.size()) {
                    return idx;
                }
                return -2;
            }

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                int w = getWidth();
                int h = getHeight();
                if (w <= 0 || h <= 0) return;

                float radius = Math.min(w, h) * 0.5f;
                pillRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);

                // 1. Hardware-accelerated native COUI frosted blur (RenderNode Gaussian over NTP/TabSwitcher,
                //    SurfaceControl Kawase over webpages) + clean translucent neutral COUI glaze (1:1 with bottom bar!)
                boolean viewBlur = (navBar != null && navBar.drawViewBackdropBlur(canvas, this, pillRect, radius));
                boolean realBlur = viewBlur || ((navBar == null || !navBar.isInViewBackdropMode())
                        && blurController != null && blurController.isBlurActive());
                if (realBlur) {
                    surfacePaint.setColor(isDark ? 0xB8202024 : 0xB8FFFFFF);
                } else {
                    surfacePaint.setColor(isDark ? 0xF2242426 : 0xF2FFFFFF);
                }
                canvas.drawRoundRect(pillRect, radius, radius, surfacePaint);

                // 2. Subtle flat COUI hover state tint during upward swipe-hover (zero specular Liquid Glass spotlight)
                float hov = Math.min(1f, hoverProgress);
                if (hov > 0.01f) {
                    spotlightPaint.setShader(null);
                    int ha = Math.round((isDark ? 0x14 : 0x0A) * hov);
                    spotlightPaint.setColor(isDark ? Color.argb(ha, 255, 255, 255) : Color.argb(ha, 0, 0, 0));
                    canvas.drawRoundRect(pillRect, radius, radius, spotlightPaint);
                }

                // 3. Clean 1px COUI hairline contour (1:1 with AccessoryCircleView & CenterCapsuleView —
                //    zero thick glossy Liquid Glass bevel, zero diagonal sheen, zero corner blur bleed)
                borderPaint.setShader(null);
                borderPaint.setStrokeWidth(1.0f);
                borderPaint.setColor(isDark ? 0x22FFFFFF : 0x18000000);
                canvas.drawRoundRect(pillRect, radius - 0.5f, radius - 0.5f, borderPaint);

                // 4. Expanded extension strip (real dynamic extension icons + hairline divider)
                float exp = Math.max(0f, Math.min(1f, expandProgress));
                float rightCx = w - circleSizePx * 0.5f;
                float cy = h * 0.5f;
                float divX = getDividerX(w);

                if (exp > 0.12f && !extItems.isEmpty() && divX > dpF(getContext(), 16f)) {
                    float stripAlpha = Math.max(0f, Math.min(1f, (exp - 0.12f) / 0.68f));

                    // Hairline vertical divider separating extension icons from the Star button
                    float divAlpha = Math.max(0f, Math.min(1f, (exp - 0.30f) / 0.60f));
                    if (divAlpha > 0.01f) {
                        int da = Math.round((isDark ? 0x2A : 0x1A) * divAlpha);
                        dividerPaint.setColor(isDark ? Color.argb(da, 255, 255, 255) : Color.argb(da, 0, 0, 0));
                        dividerPaint.setStrokeWidth(dpF(getContext(), 1.0f));
                        float divHalfH = dpF(getContext(), 11f);
                        canvas.drawLine(divX, cy - divHalfH, divX, cy + divHalfH, dividerPaint);
                    }

                    // Clipped strip for extension icons (supports smooth horizontal scroll if many extensions)
                    float stripLeft = dpF(getContext(), 6f);
                    float stripRight = Math.max(stripLeft, divX - dpF(getContext(), 4f));
                    int saveClip = canvas.save();
                    canvas.clipRect(stripLeft, 0f, stripRight, h);

                    float leftPad = getLeftPadPx();
                    float slotW = getSlotWidthPx();
                    float iconSize = dpF(getContext(), 28f);
                    int n = extItems.size();

                    for (int i = 0; i < n; i++) {
                        ExtItem item = extItems.get(i);
                        float itemCx = leftPad + (i + 0.5f) * slotW - extScrollPx;
                        if (itemCx + slotW < stripLeft || itemCx - slotW > stripRight) continue;

                        // Gentle right-to-left cascade emergence from the expanding circle
                        float orderFromRight = (float) (n - 1 - i) / Math.max(1, n);
                        float itemT = Math.max(0f, Math.min(1f, (stripAlpha - orderFromRight * 0.22f) / 0.78f));
                        if (itemT <= 0.01f) continue;

                        boolean isSlotPressed = (pressedSlot == i);
                        if (isSlotPressed) {
                            float hlR = dpF(getContext(), 20f);
                            slotHighlight.set(itemCx - hlR, cy - hlR, itemCx + hlR, cy + hlR);
                            pressPillPaint.setColor(isDark ? 0x24FFFFFF : 0x14000000);
                            canvas.drawRoundRect(slotHighlight, hlR, hlR, pressPillPaint);
                        }

                        float itemScale = (0.72f + 0.28f * itemT) * (isSlotPressed ? 0.90f : 1.0f);
                        float half = (iconSize * 0.5f) * itemScale;
                        int a = Math.round(255f * itemT);

                        if (item.icon != null && !item.icon.isRecycled()) {
                            bitmapPaint.setAlpha(a);
                            iconDst.set(itemCx - half, cy - half, itemCx + half, cy + half);
                            canvas.drawBitmap(item.icon, null, iconDst, bitmapPaint);
                        } else {
                            // Crisp monogram fallback if an extension supplies no Bitmap
                            fallbackBgPaint.setColor(Color.argb(a, 0x2B, 0x6C, 0xF6));
                            canvas.drawCircle(itemCx, cy, half, fallbackBgPaint);
                            fallbackTextPaint.setColor(Color.argb(a, 255, 255, 255));
                            String ch = (item.title != null && !item.title.isEmpty())
                                    ? item.title.substring(0, 1).toUpperCase() : "E";
                            Paint.FontMetrics fm = fallbackTextPaint.getFontMetrics();
                            float ty = cy - (fm.ascent + fm.descent) * 0.5f;
                            canvas.drawText(ch, itemCx, ty, fallbackTextPaint);
                        }
                    }
                    canvas.restoreToCount(saveClip);
                }

                // 5. Rightmost action slot:
                //    State 1 (exp=0): Fluent UI Puzzle (EXTENSIONS)
                //    State 2 (exp=1): smooth spring morph -> Fluent UI Star (BOOKMARK_STAR -> chrome://extensions/)
                if (pressedSlot == -1 && exp > 0.35f) {
                    float hlR = dpF(getContext(), 20f);
                    slotHighlight.set(rightCx - hlR, cy - hlR, rightCx + hlR, cy + hlR);
                    pressPillPaint.setColor(isDark ? 0x24FFFFFF : 0x14000000);
                    canvas.drawRoundRect(slotHighlight, hlR, hlR, pressPillPaint);
                }

                int baseIconColor = isDark ? 0xF5FFFFFF : 0xFF141414;
                int baseRgb = baseIconColor & 0x00FFFFFF;
                int baseA = (baseIconColor >>> 24) & 0xFF;
                float iconDp = dpF(getContext(), 23.0f);
                float pressScale = (pressedSlot == -1) ? 0.90f : 1.0f;

                float puzzleAlpha = Math.max(0f, 1f - exp * 1.45f);
                if (puzzleAlpha > 0.01f) {
                    int s1 = canvas.save();
                    float sc = (1f - 0.28f * exp) * pressScale;
                    canvas.translate(rightCx, cy);
                    canvas.rotate(-18f * exp);
                    canvas.scale(sc, sc);
                    iconFillPaint.setColor((Math.round(baseA * puzzleAlpha) << 24) | baseRgb);
                    FluentIcons.drawCentered(canvas, FluentIcons.EXTENSIONS, 0f, 0f, iconDp, iconFillPaint);
                    canvas.restoreToCount(s1);
                }

                float starAlpha = Math.max(0f, Math.min(1f, (exp - 0.25f) / 0.75f));
                if (starAlpha > 0.01f) {
                    int s2 = canvas.save();
                    float sc = (0.72f + 0.28f * starAlpha) * pressScale;
                    canvas.translate(rightCx, cy);
                    canvas.rotate(18f * (1f - starAlpha));
                    canvas.scale(sc, sc);
                    iconFillPaint.setColor((Math.round(baseA * starAlpha) << 24) | baseRgb);
                    FluentIcons.drawCentered(canvas, FluentIcons.BOOKMARK_STAR, 0f, 0f, iconDp, iconFillPaint);
                    canvas.restoreToCount(s2);
                }
            }

            @Override
            public boolean onTouchEvent(MotionEvent event) {
                touchX = event.getX();
                touchY = event.getY();
                int w = getWidth();
                int h = getHeight();
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = touchX;
                        downY = touchY;
                        downScrollPx = extScrollPx;
                        draggingStrip = false;
                        pressedSlot = hitTestSlot(touchX, touchY, w, h);
                        if (!expanded) {
                            hoverTarget = (pressedSlot == -1) ? 1f : 0f;
                            startSpringLoop();
                        }
                        invalidate();
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = touchX - downX;
                        if (expanded && getMaxScrollPx(w) > 0.5f && touchX < getDividerX(w)) {
                            if (!draggingStrip && Math.abs(dx) > touchSlop) {
                                draggingStrip = true;
                                pressedSlot = -2;
                            }
                            if (draggingStrip) {
                                extScrollPx = Math.max(0f, Math.min(getMaxScrollPx(w), downScrollPx - dx));
                                invalidate();
                                return true;
                            }
                        }
                        int hit = hitTestSlot(touchX, touchY, w, h);
                        if (hit != pressedSlot) {
                            pressedSlot = hit;
                            if (!expanded) {
                                hoverTarget = (pressedSlot == -1) ? 1f : 0f;
                                startSpringLoop();
                            }
                            invalidate();
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP: {
                        int finalSlot = draggingStrip ? -2 : hitTestSlot(touchX, touchY, w, h);
                        int released = (finalSlot == pressedSlot) ? finalSlot : -2;
                        draggingStrip = false;
                        pressedSlot = -2;
                        touchX = -1f;
                        touchY = -1f;
                        hoverTarget = 0f;
                        invalidate();
                        if (released == -1) {
                            if (!expanded) {
                                expandToUnifiedPill();
                            } else {
                                openExtensionsPage();
                            }
                        } else if (released >= 0 && released < extItems.size()) {
                            openDirectExtensionPopup(extItems.get(released));
                        } else {
                            startSpringLoop();
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_CANCEL:
                        draggingStrip = false;
                        pressedSlot = -2;
                        touchX = -1f;
                        touchY = -1f;
                        hoverTarget = 0f;
                        startSpringLoop();
                        invalidate();
                        return true;
                }
                return super.onTouchEvent(event);
            }
        }
    }

    // =========================================================================
    // ROUND 20: Native ColorOS 17 COUI Tab-Hold Flyout + Official Fluent Icons
    // =========================================================================

    private static volatile boolean sTabCtxReflectInit = false;
    private static Object sKeyTitleId;
    private static Object sKeyTitle;
    private static Object sKeyMenuId;
    private static Object sKeyClick;
    private static Object sKeyEnabled;
    private static Method sPmGetAllSet;
    private static Method sPmGetInt;
    private static Method sPmGetObj;
    private static Method sPmGetBool;

    private static void initTabCtxReflect(ClassLoader cl) {
        if (sTabCtxReflectInit || cl == null) return;
        synchronized (CouiBrowserUiEnhancer.class) {
            if (sTabCtxReflectInit) return;
            try {
                Class<?> sn8 = Class.forName("un8", false, cl);
                sKeyTitleId = sn8.getField("a").get(null);
                sKeyTitle = sn8.getField("b").get(null);
                sKeyMenuId = sn8.getField("p").get(null);
                sKeyClick = sn8.getField("q").get(null);
                sKeyEnabled = sn8.getField("v").get(null);

                Class<?> pmCls = Class.forName("org.chromium.ui.modelutil.PropertyModel", false, cl);
                Class<?> wgcCls = Class.forName("ygc", false, cl);
                sPmGetAllSet = pmCls.getMethod("j");
                sPmGetInt = pmCls.getMethod("e", wgcCls);
                sPmGetObj = pmCls.getMethod("h", wgcCls);
                sPmGetBool = pmCls.getMethod("i", wgcCls);
                sTabCtxReflectInit = true;
            } catch (Throwable t) {
                Log.w(TAG, "initTabCtxReflect failed", t);
            }
        }
    }

    private static Field findFieldHierarchy(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {}
            c = c.getSuperclass();
        }
        return null;
    }

    private static int mapTabContextFluentIcon(int menuId, String label) {
        switch (menuId) {
            case TAB_MENU_ADD_NEW_GROUP:
            case TAB_MENU_ADD_GROUP:
            case TAB_MENU_ADD_TO_GROUP:
                return FluentIcons.GROUP_ADD;
            case TAB_MENU_ADD_BOOKMARK:
                return FluentIcons.BOOKMARK_STAR;
            case TAB_MENU_EDIT_BOOKMARK:
                return FluentIcons.EDIT;
            case TAB_MENU_SHARE:
                return FluentIcons.SHARE;
            case TAB_MENU_SEND_TO_DEVICE:
                return FluentIcons.DESKTOP_SITE;
            case TAB_MENU_PIN_TAB:
                return FluentIcons.PIN;
            case TAB_MENU_UNPIN_TAB:
                return FluentIcons.PIN_OFF;
            case TAB_MENU_MUTE_SITE:
                return FluentIcons.MUTE;
            case TAB_MENU_UNMUTE_SITE:
                return FluentIcons.UNMUTE;
            case TAB_MENU_SELECT_TAB:
                return FluentIcons.SELECT_TAB;
            case TAB_MENU_CLOSE_TAB:
                return FluentIcons.DISMISS;
            default:
                break;
        }
        String low = (label != null) ? label.toLowerCase(java.util.Locale.US) : "";
        if (low.contains("group") || low.contains("move")) return FluentIcons.GROUP_ADD;
        if (low.contains("edit bookmark")) return FluentIcons.EDIT;
        if (low.contains("bookmark")) return FluentIcons.BOOKMARK_STAR;
        if (low.contains("share")) return FluentIcons.SHARE;
        if (low.contains("device")) return FluentIcons.DESKTOP_SITE;
        if (low.contains("unpin")) return FluentIcons.PIN_OFF;
        if (low.contains("pin")) return FluentIcons.PIN;
        if (low.contains("unmute")) return FluentIcons.UNMUTE;
        if (low.contains("mute")) return FluentIcons.MUTE;
        if (low.contains("select")) return FluentIcons.SELECT_TAB;
        if (low.contains("close") || low.contains("delete") || low.contains("remove")) return FluentIcons.DISMISS;
        return FluentIcons.NEW_TAB;
    }

    private static final class TabCtxMenuItem {
        final String label;
        final int menuId;
        final int fluentIconId;
        final boolean enabled;
        final View.OnClickListener clickListener;

        TabCtxMenuItem(String label, int menuId, int fluentIconId, boolean enabled, View.OnClickListener clickListener) {
            this.label = label;
            this.menuId = menuId;
            this.fluentIconId = fluentIconId;
            this.enabled = enabled;
            this.clickListener = clickListener;
        }
    }

    /**
     * Hooked from Lp8g.i(...) (TabOverflowMenuCoordinator.createAndShowMenu) right after Lvw6.g()
     * populates Lfv8 (ModelList). Replaces Chromium's Material popup on tab-card long-press with
     * a native ColorOS 17 COUIPopupListWindow-spec frosted glass flyout + official Fluent UI icons.
     */
    public static boolean tryShowCouiTabContextMenu(
            Activity activity, Object anchorProvider, Object modelList, Object coordinator, Object itemId) {
        if (activity == null || modelList == null || coordinator == null) return false;
        try {
            initTabCtxReflect(activity.getClassLoader());
            if (!sTabCtxReflectInit) return false;

            Field fList = findFieldHierarchy(modelList.getClass(), "s");
            if (fList == null) return false;
            Object rawList = fList.get(modelList);
            if (!(rawList instanceof List)) return false;
            List<?> entries = (List<?>) rawList;
            if (entries.isEmpty()) return false;

            ArrayList<TabCtxMenuItem> parsed = new ArrayList<TabCtxMenuItem>();
            Field fPm = null;
            for (int i = 0; i < entries.size(); i++) {
                Object entry = entries.get(i);
                if (entry == null) continue;
                if (fPm == null) {
                    fPm = findFieldHierarchy(entry.getClass(), "b");
                    if (fPm == null) return false;
                }
                Object pm = fPm.get(entry);
                if (pm == null) continue;
                Object rawKeys = sPmGetAllSet.invoke(pm);
                if (!(rawKeys instanceof List)) continue;
                List<?> setKeys = (List<?>) rawKeys;

                String title = null;
                if (sKeyTitle != null && setKeys.contains(sKeyTitle)) {
                    Object tv = sPmGetObj.invoke(pm, sKeyTitle);
                    if (tv instanceof CharSequence) title = tv.toString();
                }
                if ((title == null || title.isEmpty()) && sKeyTitleId != null && setKeys.contains(sKeyTitleId)) {
                    int tid = ((Integer) sPmGetInt.invoke(pm, sKeyTitleId)).intValue();
                    if (tid != 0) {
                        try {
                            title = activity.getString(tid);
                        } catch (Throwable ignored) {}
                    }
                }
                if (title == null || title.isEmpty()) continue;

                int menuId = 0;
                if (sKeyMenuId != null && setKeys.contains(sKeyMenuId)) {
                    menuId = ((Integer) sPmGetInt.invoke(pm, sKeyMenuId)).intValue();
                }
                boolean enabled = true;
                if (sKeyEnabled != null && setKeys.contains(sKeyEnabled)) {
                    enabled = ((Boolean) sPmGetBool.invoke(pm, sKeyEnabled)).booleanValue();
                }
                View.OnClickListener clickListener = null;
                if (sKeyClick != null && setKeys.contains(sKeyClick)) {
                    Object clObj = sPmGetObj.invoke(pm, sKeyClick);
                    if (clObj instanceof View.OnClickListener) {
                        clickListener = (View.OnClickListener) clObj;
                    }
                }
                int iconId = mapTabContextFluentIcon(menuId, title);
                parsed.add(new TabCtxMenuItem(title, menuId, iconId, enabled, clickListener));
            }
            if (parsed.isEmpty()) return false;

            Rect anchorRect = null;
            if (anchorProvider != null) {
                try {
                    Method getRect = anchorProvider.getClass().getMethod("c");
                    Object rObj = getRect.invoke(anchorProvider);
                    if (rObj instanceof Rect) {
                        anchorRect = new Rect((Rect) rObj);
                    }
                } catch (Throwable ignored) {}
            }

            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) return false;
            CouiLiquidGlassNavBar navBar = null;
            View navView = content.findViewWithTag(NAV_TAG);
            if (navView instanceof CouiLiquidGlassNavBar) {
                navBar = (CouiLiquidGlassNavBar) navView;
            }
            CouiTabContextFlyoutOverlay overlay;
            if (navBar != null) {
                overlay = navBar.ensureTabContextFlyoutOverlay();
            } else {
                View existing = content.findViewWithTag(TAB_CTX_FLYOUT_TAG);
                if (existing instanceof CouiTabContextFlyoutOverlay) {
                    overlay = (CouiTabContextFlyoutOverlay) existing;
                } else {
                    overlay = new CouiTabContextFlyoutOverlay(activity, isDarkMode(activity), null);
                    overlay.setTag(TAB_CTX_FLYOUT_TAG);
                    content.addView(overlay, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                }
                overlay.updateTheme(isDarkMode(activity));
                overlay.bringToFront();
            }
            if (overlay == null) return false;

            float tx = (navBar != null) ? navBar.getLastTouchRawX() : -1f;
            float ty = (navBar != null) ? navBar.getLastTouchRawY() : -1f;
            if ((tx <= 0f || ty <= 0f) && anchorRect != null && !anchorRect.isEmpty()) {
                tx = anchorRect.exactCenterX();
                ty = anchorRect.exactCenterY();
            }
            if (tx <= 0f || ty <= 0f) {
                DisplayMetrics dm = activity.getResources().getDisplayMetrics();
                tx = dm.widthPixels * 0.5f;
                ty = dm.heightPixels * 0.45f;
            }
            if (navBar != null) {
                navBar.markViewBackdropDirty();
            }
            overlay.showMenu(parsed, anchorRect, tx, ty, coordinator, itemId);
            Log.i(TAG, "CouiTabContextFlyout shown items=" + parsed.size()
                    + " touch=(" + Math.round(tx) + "," + Math.round(ty) + ")");
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "tryShowCouiTabContextMenu failed, falling back", t);
            return false;
        }
    }

    /**
     * Native ColorOS 17 COUIPopupListWindow-parity Tab-Hold Context Flyout Overlay.
     * Matches Settings > Sound & vibration > Volume button function:
     * - 20dp squircle frosted blurred glass surface (live RenderNode backdrop blur of Hub cards
     *   + ColorOS 17 coui_popup_list_blend_blur glaze + diagonal sheen + specular rim)
     * - Clipped-out ALPHA_8 diffuse outer drop shadow (zero HWUI white-box cutout)
     * - Touch-coordinate anchoring (PreciseClickHelper / COUIClickSelectMenu) with smart screen-edge
     *   clamping, above/below flip, and animation pivot radiating directly from the user's fingertip
     * - 120Hz Choreographer 2nd-order COUI spring physics (enter bounce=0.20, response=0.35s;
     *   exit critically damped response=0.24s)
     * - Official Microsoft Fluent UI 24dp vector icons (20dp) + 15.5sp sans-serif typography + 0.5dp inset dividers.
     */
    public static final class CouiTabContextFlyoutOverlay extends FrameLayout {
        private final Activity activity;
        private CouiLiquidGlassNavBar navBar;
        private final TabContextCardView cardView;
        private final LinearLayout listContainer;
        private boolean isDark;
        private boolean open = false;
        private boolean animRunning = false;
        private Object activeCoordinator;
        private Object activeItemId;

        // 2nd-order COUI spring state (BasePopupMenuAnimationController: enter bounce=0.20 response=0.35s)
        private float scalePos = 0.36f;
        private float scaleVel = 0f;
        private float scaleTarget = 1f;
        private float alphaPos = 0f;
        private float pivotXLocal = 0f;
        private float pivotYLocal = 0f;
        private long lastFrameNanos = 0L;

        private Bitmap shadowBmp = null;
        private int shadowBmpW = -1;
        private int shadowBmpH = -1;
        private final Paint shadowDrawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path shadowClipPath = new Path();
        private final RectF shadowClipRect = new RectF();
        private final int[] myWinLoc = new int[2];

        private final Choreographer.FrameCallback springTick = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (!animRunning) return;
                float dt = (lastFrameNanos == 0L)
                        ? 0.008f
                        : Math.max(0.004f, Math.min(0.030f, (frameTimeNanos - lastFrameNanos) / 1_000_000_000f));
                lastFrameNanos = frameTimeNanos;

                // Enter: bounce=0.20, response=0.35s (k=322.2, c=28.72)
                // Exit:  bounce=0.00, response=0.24s (k=685.4, c=52.36)
                float k = open ? 322.2f : 685.4f;
                float c = open ? 28.72f : 52.36f;
                float accel = k * (scaleTarget - scalePos) - c * scaleVel;
                scaleVel += accel * dt;
                scalePos += scaleVel * dt;

                if (open) {
                    alphaPos = Math.min(1f, alphaPos + dt / 0.12f);
                } else {
                    alphaPos = Math.max(0f, alphaPos - dt / 0.14f);
                }

                float clampedScale = Math.max(0.10f, Math.min(1.15f, scalePos));
                cardView.setPivotX(pivotXLocal);
                cardView.setPivotY(pivotYLocal);
                cardView.setScaleX(clampedScale);
                cardView.setScaleY(clampedScale);
                cardView.setAlpha(alphaPos);
                cardView.invalidate();
                invalidate();

                boolean settled = Math.abs(scaleTarget - scalePos) < 0.002f
                        && Math.abs(scaleVel) < 0.015f
                        && (open ? alphaPos >= 0.999f : alphaPos <= 0.001f);
                if (!settled && (open || alphaPos > 0.002f)) {
                    Choreographer.getInstance().postFrameCallback(this);
                } else {
                    animRunning = false;
                    if (!open) {
                        setVisibility(View.GONE);
                        listContainer.removeAllViews();
                    } else {
                        scalePos = 1f;
                        scaleVel = 0f;
                        alphaPos = 1f;
                        cardView.setScaleX(1f);
                        cardView.setScaleY(1f);
                        cardView.setAlpha(1f);
                        cardView.invalidate();
                        invalidate();
                    }
                }
            }
        };

        public CouiTabContextFlyoutOverlay(Activity activity, boolean isDark, CouiLiquidGlassNavBar navBar) {
            super(activity);
            this.activity = activity;
            this.isDark = isDark;
            this.navBar = navBar;
            setVisibility(View.GONE);
            setClickable(true);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClipChildren(false);
            setClipToPadding(false);
            setBackgroundColor(Color.TRANSPARENT);

            setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismiss();
                }
            });

            cardView = new TabContextCardView(activity);
            cardView.setOrientation(LinearLayout.VERTICAL);
            cardView.setClickable(true);

            ScrollView sv = new ScrollView(activity);
            sv.setBackgroundColor(Color.TRANSPARENT);
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            sv.setVerticalScrollBarEnabled(false);

            listContainer = new LinearLayout(activity);
            listContainer.setBackgroundColor(Color.TRANSPARENT);
            listContainer.setOrientation(LinearLayout.VERTICAL);
            listContainer.setPadding(dp(activity, 6), dp(activity, 8), dp(activity, 6), dp(activity, 8));
            sv.addView(listContainer, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            cardView.addView(sv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            addView(cardView, new FrameLayout.LayoutParams(
                    dp(activity, 232), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
        }

        void setNavBar(CouiLiquidGlassNavBar nb) {
            this.navBar = nb;
        }

        void updateTheme(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                cardView.invalidate();
                invalidate();
            }
        }

        void invalidateCard() {
            if (cardView != null) cardView.invalidate();
        }

        public boolean isOpen() {
            return open;
        }

        public boolean isAnimating() {
            return animRunning;
        }

        void showMenu(List<TabCtxMenuItem> items, Rect anchorRect, float rawTouchX, float rawTouchY,
                final Object coordinator, final Object itemId) {
            this.activeCoordinator = coordinator;
            this.activeItemId = itemId;
            this.isDark = isDarkMode(activity);

            // Measure exact optimal COUI width (coui_popup_list_window_min_width 168dp .. 264dp)
            Paint measurePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            measurePaint.setTextSize(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP, 15.5f, activity.getResources().getDisplayMetrics()));
            measurePaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            float maxTextW = 0f;
            for (int i = 0; i < items.size(); i++) {
                float tw = measurePaint.measureText(items.get(i).label);
                if (tw > maxTextW) maxTextW = tw;
            }
            int chromePad = dp(activity, 6 + 14 + 20 + 12 + 14 + 6 + 8); // margins + icon + gap + breathing room
            int cardW = Math.max(dp(activity, 188), Math.min(dp(activity, 266), Math.round(maxTextW) + chromePad));

            // Populate rows with crisp Fluent icons & 0.5dp ColorOS 17 inset dividers
            listContainer.removeAllViews();
            int rowH = dp(activity, 44);
            int divH = Math.max(1, Math.round(dpF(activity, 0.5f)));
            int textCol = isDark ? 0xF2FFFFFF : 0xFF141414;
            int disabledCol = isDark ? 0x59FFFFFF : 0x59141414;
            int divCol = isDark ? 0x16FFFFFF : 0x10000000;

            for (int i = 0; i < items.size(); i++) {
                final TabCtxMenuItem item = items.get(i);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setClickable(item.enabled);
                row.setFocusable(item.enabled);
                row.setPadding(dp(activity, 14), 0, dp(activity, 14), 0);
                row.setBackground(CouiGlassFlyoutOverlay.createRowHighlightDrawable(
                        activity, isDark, dpF(activity, 12f)));

                FluentVectorIconView iconView = new FluentVectorIconView(
                        activity, item.fluentIconId, item.enabled ? textCol : disabledCol);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                        dp(activity, 20), dp(activity, 20));
                ilp.rightMargin = dp(activity, 12);
                row.addView(iconView, ilp);

                TextView labelTv = new TextView(activity);
                labelTv.setText(item.label);
                labelTv.setTextColor(item.enabled ? textCol : disabledCol);
                labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
                labelTv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                labelTv.setSingleLine(true);
                labelTv.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(labelTv, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                if (item.enabled) {
                    row.setOnClickListener(new OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            performCouiHaptic(v);
                            dismissInternal(false);
                            dispatchTabMenuItemClick(item, coordinator, itemId, v);
                        }
                    });
                }
                listContainer.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, rowH));

                if (i < items.size() - 1) {
                    View div = new View(activity);
                    div.setBackgroundColor(divCol);
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, divH);
                    dlp.leftMargin = dp(activity, 46); // aligns cleanly under text start (14+20+12)
                    dlp.rightMargin = dp(activity, 14);
                    listContainer.addView(div, dlp);
                }
            }

            // Compute exact card height & dynamic touch-anchored position (PreciseClickHelper / COUIClickSelectMenu)
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int screenW = (getWidth() > 0) ? getWidth() : dm.widthPixels;
            int screenH = (getHeight() > 0) ? getHeight() : dm.heightPixels;
            getLocationInWindow(myWinLoc);
            float localTouchX = rawTouchX - myWinLoc[0];
            float localTouchY = rawTouchY - myWinLoc[1];

            int sb = sTopInsetPx > 0 ? sTopInsetPx : systemStatusBarHeight(activity);
            if (sb <= 0) sb = dp(activity, 36);
            int safeTop = sb + dp(activity, 12);
            int navReserve = (navBar != null) ? navBar.getNavBarReservedBottomPx() : dp(activity, 96);
            int safeBottom = Math.max(safeTop + dp(activity, 120), screenH - navReserve - dp(activity, 10));
            int maxAvailH = Math.max(dp(activity, 120), safeBottom - safeTop);
            int rawCardH = dp(activity, 16) + items.size() * rowH + Math.max(0, items.size() - 1) * divH;
            int cardH = Math.min(rawCardH, maxAvailH);
            cardView.setMaxHeight(maxAvailH);

            int sideMargin = dp(activity, 16);
            int left;
            if (localTouchX < screenW * 0.5f) {
                left = Math.round(localTouchX - dpF(activity, 24f));
            } else {
                left = Math.round(localTouchX - cardW + dpF(activity, 24f));
            }
            left = Math.max(sideMargin, Math.min(screenW - cardW - sideMargin, left));

            int gap = dp(activity, 8);
            int top;
            if (localTouchY + gap + cardH <= safeBottom) {
                // Opens cleanly below fingertip
                top = Math.round(localTouchY + gap);
            } else if (localTouchY - gap - cardH >= safeTop) {
                // Opens cleanly above fingertip
                top = Math.round(localTouchY - gap - cardH);
            } else {
                // Centered around fingertip clamped inside safe viewport
                top = Math.round(localTouchY - cardH * 0.5f);
                top = Math.max(safeTop, Math.min(safeBottom - cardH, top));
            }

            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) cardView.getLayoutParams();
            lp.width = cardW;
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.leftMargin = left;
            lp.topMargin = top;
            cardView.setLayoutParams(lp);

            // Pivot points straight back to the fingertip coordinate for authentic COUI spring expansion
            pivotXLocal = Math.max(dpF(activity, 20f), Math.min(cardW - dpF(activity, 20f), localTouchX - left));
            pivotYLocal = Math.max(0f, Math.min((float) cardH, localTouchY - top));

            open = true;
            setVisibility(View.VISIBLE);
            requestFocus();
            bringToFront();

            scalePos = 0.36f;
            scaleVel = 0f;
            scaleTarget = 1f;
            alphaPos = 0f;
            cardView.setPivotX(pivotXLocal);
            cardView.setPivotY(pivotYLocal);
            cardView.setScaleX(scalePos);
            cardView.setScaleY(scalePos);
            cardView.setAlpha(0f);
            startSpringLoop();
        }

        private void dispatchTabMenuItemClick(TabCtxMenuItem item, Object coordinator, Object itemId, View clickedView) {
            try {
                if (item.clickListener != null) {
                    item.clickListener.onClick(clickedView);
                } else if (coordinator != null) {
                    Field fCb = findFieldHierarchy(coordinator.getClass(), "y");
                    Field fCollab = findFieldHierarchy(coordinator.getClass(), "B");
                    Object cb = (fCb != null) ? fCb.get(coordinator) : null;
                    String collabId = (fCollab != null) ? (String) fCollab.get(coordinator) : null;
                    if (cb != null) {
                        Method[] ms = cb.getClass().getMethods();
                        for (Method m : ms) {
                            if ("a".equals(m.getName())) {
                                Class<?>[] pts = m.getParameterTypes();
                                if (pts.length == 4 && pts[0] == int.class && pts[2] == String.class) {
                                    m.invoke(cb, item.menuId, itemId, collabId, null);
                                    break;
                                }
                            }
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "dispatchTabMenuItemClick failed menuId=" + item.menuId, t);
            } finally {
                notifyCoordinatorDismiss(coordinator);
            }
        }

        private static void notifyCoordinatorDismiss(Object coordinator) {
            if (coordinator == null) return;
            try {
                Method ml = coordinator.getClass().getMethod("l");
                ml.invoke(coordinator);
            } catch (Throwable ignored) {}
        }

        public void dismiss() {
            dismissInternal(true);
        }

        private void dismissInternal(boolean notifyCoordinator) {
            if (!open) return;
            open = false;
            if (notifyCoordinator) {
                notifyCoordinatorDismiss(activeCoordinator);
            }
            activeCoordinator = null;
            activeItemId = null;
            scaleTarget = 0.42f;
            startSpringLoop();
        }

        private void startSpringLoop() {
            if (animRunning) {
                Choreographer.getInstance().removeFrameCallback(springTick);
            }
            lastFrameNanos = 0L;
            animRunning = true;
            Choreographer.getInstance().postFrameCallback(springTick);
        }

        private void ensureShadow(int cardW, int cardH) {
            if (cardW <= 0 || cardH <= 0) return;
            if (shadowBmp != null && shadowBmpW == cardW && shadowBmpH == cardH) return;
            int pad = dp(activity, 26);
            int bw = cardW + pad * 2;
            int bh = cardH + pad * 2;
            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ALPHA_8);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF000000);
            p.setMaskFilter(new BlurMaskFilter(dpF(activity, 18f), BlurMaskFilter.Blur.NORMAL));
            float r = dpF(activity, 20f);
            c.drawRoundRect(new RectF(pad, pad, pad + cardW, pad + cardH), r, r, p);
            if (shadowBmp != null) shadowBmp.recycle();
            shadowBmp = bmp;
            shadowBmpW = cardW;
            shadowBmpH = cardH;
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            if (cardView != null && cardView.getVisibility() == View.VISIBLE && cardView.getAlpha() > 0.02f) {
                int cw = cardView.getWidth();
                int ch = cardView.getHeight();
                if (cw > 0 && ch > 0) {
                    ensureShadow(cw, ch);
                    if (shadowBmp != null) {
                        int pad = dp(activity, 26);
                        float r = dpF(activity, 20f);
                        float cl = cardView.getLeft() + cardView.getTranslationX();
                        float ct = cardView.getTop() + cardView.getTranslationY();
                        float px = cl + cardView.getPivotX();
                        float py = ct + cardView.getPivotY();
                        float sx = cardView.getScaleX();
                        float sy = cardView.getScaleY();
                        int baseAlpha = isDark ? 0x54 : 0x24;
                        int a = Math.max(0, Math.min(255, Math.round(baseAlpha * cardView.getAlpha())));
                        if (a > 0) {
                            int save = canvas.save();
                            canvas.scale(sx, sy, px, py);
                            shadowClipPath.rewind();
                            shadowClipRect.set(cl, ct, cl + cw, ct + ch);
                            shadowClipPath.addRoundRect(shadowClipRect, r, r, Path.Direction.CW);
                            canvas.clipOutPath(shadowClipPath);
                            shadowDrawPaint.setColorFilter(new PorterDuffColorFilter(Color.argb(a, 0, 0, 0), PorterDuff.Mode.SRC_IN));
                            canvas.drawBitmap(shadowBmp, cl - pad, ct - pad + dpF(activity, 5f), shadowDrawPaint);
                            canvas.restoreToCount(save);
                        }
                    }
                }
            }
            super.dispatchDraw(canvas);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            if (open && event.getKeyCode() == KeyEvent.KEYCODE_BACK
                    && event.getAction() == KeyEvent.ACTION_UP) {
                dismiss();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }

        @Override
        protected void onDetachedFromWindow() {
            if (animRunning) {
                animRunning = false;
                Choreographer.getInstance().removeFrameCallback(springTick);
            }
            if (shadowBmp != null) {
                shadowBmp.recycle();
                shadowBmp = null;
                shadowBmpW = -1;
                shadowBmpH = -1;
            }
            super.onDetachedFromWindow();
        }

        private final class TabContextCardView extends LinearLayout {
            private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF cardRect = new RectF();
            private int maxHeightPx = Integer.MAX_VALUE;
            private int lastGradW = -1, lastGradH = -1;
            private boolean lastGradDark = false;
            private LinearGradient cachedSheen = null;
            private LinearGradient cachedRim = null;

            TabContextCardView(Context ctx) {
                super(ctx);
                setWillNotDraw(false);
                setElevation(0f);
                final float radiusPx = dpF(ctx, 20f);
                setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                        outline.setAlpha(0f);
                    }
                });
                setClipToOutline(true);
                rimPaint.setStyle(Paint.Style.STROKE);
            }

            void setMaxHeight(int px) {
                this.maxHeightPx = px;
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                if (maxHeightPx > 0 && maxHeightPx < Integer.MAX_VALUE) {
                    heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST);
                }
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                int w = getWidth();
                int h = getHeight();
                if (w > 0 && h > 0) {
                    float r = dpF(getContext(), 20f);
                    cardRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);
                    boolean viewBlur = (navBar != null && navBar.drawViewBackdropBlur(canvas, this, cardRect, r));
                    if (viewBlur) {
                        bgPaint.setColor(isDark ? 0xC4202024 : 0xC4FFFFFF);
                    } else {
                        bgPaint.setColor(isDark ? 0xF2242426 : 0xF2FFFFFF);
                    }
                    canvas.drawRoundRect(cardRect, r, r, bgPaint);

                    rimPaint.setShader(null);
                    rimPaint.setStrokeWidth(1.0f);
                    rimPaint.setColor(isDark ? 0x22FFFFFF : 0x18000000);
                    canvas.drawRoundRect(cardRect, r - 0.5f, r - 0.5f, rimPaint);
                }
                super.onDraw(canvas);
            }
        }

        private static final class FluentVectorIconView extends View {
            private final int fluentIconId;
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            FluentVectorIconView(Context ctx, int fluentIconId, int tintColor) {
                super(ctx);
                this.fluentIconId = fluentIconId;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(tintColor);
            }

            @Override
            protected void onDraw(Canvas c) {
                super.onDraw(c);
                float w = getWidth();
                float h = getHeight();
                if (w <= 0f || h <= 0f) return;
                FluentIcons.drawCentered(c, fluentIconId, w * 0.5f, h * 0.5f, Math.min(w, h) * 1.02f, paint);
            }
        }
    }

    /**
     * Authentic ColorOS 17 COUI 'Close all tabs?' Confirmation Dialog Overlay.
     * - 28dp continuous squircle card with native frosted backdrop blur + 1px hairline border
     * - Outside-only ALPHA_8 diffuse drop shadow via clipOutPath (zero HWUI inner white-box seam)
     * - Full-capsule Cancel (neutral COUI) & Close all (COUI destructive red) pill buttons
     * - 120Hz Choreographer Glasmio/COUI alert spring enter (scale 0.88->1.0 overshoot) & snappy exit
     * - Invokes Chromium 159's native TabRemover.h(forCloseAllTabs) directly (zero duplicate Material dialog).
     */
    public static final class CouiCloseAllDialogOverlay extends FrameLayout {
        private final Activity activity;
        private CouiLiquidGlassNavBar navBar;
        private final CloseAllCardView cardView;
        private final TextView titleTv;
        private final TextView subtitleTv;
        private final TextView cancelBtn;
        private final TextView confirmBtn;
        private boolean isDark;
        private boolean open = false;
        private boolean animRunning = false;

        private float scalePos = 0.88f;
        private float scaleVel = 0f;
        private float scaleTarget = 1f;
        private float alphaPos = 0f;
        private long lastFrameNanos = 0L;

        private Bitmap shadowBmp = null;
        private int shadowBmpW = -1;
        private int shadowBmpH = -1;
        private final Paint shadowDrawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path shadowClipPath = new Path();
        private final RectF shadowClipRect = new RectF();

        private final Choreographer.FrameCallback springTick = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (!animRunning) return;
                float dt = (lastFrameNanos == 0L)
                        ? 0.008f
                        : Math.max(0.004f, Math.min(0.030f, (frameTimeNanos - lastFrameNanos) / 1_000_000_000f));
                lastFrameNanos = frameTimeNanos;

                // COUI / Glasmio alert spring: enter k=345, c=29.5 (organic overshoot); exit k=640, c=50.6 (critical)
                float k = open ? 345f : 640f;
                float c = open ? 29.5f : 50.6f;
                float accel = k * (scaleTarget - scalePos) - c * scaleVel;
                scaleVel += accel * dt;
                scalePos += scaleVel * dt;

                if (open) {
                    alphaPos = Math.min(1f, alphaPos + dt / 0.14f);
                } else {
                    alphaPos = Math.max(0f, alphaPos - dt / 0.15f);
                }

                float clampedScale = Math.max(0.75f, Math.min(1.08f, scalePos));
                int cw = cardView.getWidth();
                int ch = cardView.getHeight();
                if (cw > 0 && ch > 0) {
                    cardView.setPivotX(cw * 0.5f);
                    cardView.setPivotY(ch * 0.5f);
                }
                cardView.setScaleX(clampedScale);
                cardView.setScaleY(clampedScale);
                cardView.setAlpha(alphaPos);

                int scrimMax = isDark ? 0x73 : 0x47;
                int scrimA = Math.max(0, Math.min(255, Math.round(scrimMax * alphaPos)));
                setBackgroundColor(Color.argb(scrimA, 0, 0, 0));
                cardView.invalidate();
                invalidate();

                boolean settled = Math.abs(scaleTarget - scalePos) < 0.002f
                        && Math.abs(scaleVel) < 0.015f
                        && (open ? alphaPos >= 0.999f : alphaPos <= 0.001f);
                if (!settled && (open || alphaPos > 0.002f)) {
                    Choreographer.getInstance().postFrameCallback(this);
                } else {
                    animRunning = false;
                    if (!open) {
                        setVisibility(View.GONE);
                        setBackgroundColor(Color.TRANSPARENT);
                    } else {
                        scalePos = 1f;
                        scaleVel = 0f;
                        alphaPos = 1f;
                        cardView.setScaleX(1f);
                        cardView.setScaleY(1f);
                        cardView.setAlpha(1f);
                        setBackgroundColor(Color.argb(isDark ? 0x73 : 0x47, 0, 0, 0));
                        cardView.invalidate();
                        invalidate();
                    }
                }
            }
        };

        public CouiCloseAllDialogOverlay(final Activity activity, boolean isDark, CouiLiquidGlassNavBar navBar) {
            super(activity);
            this.activity = activity;
            this.isDark = isDark;
            this.navBar = navBar;
            setVisibility(View.GONE);
            setClickable(true);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClipChildren(false);
            setClipToPadding(false);
            setBackgroundColor(Color.TRANSPARENT);

            setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismiss();
                }
            });

            cardView = new CloseAllCardView(activity);
            cardView.setOrientation(LinearLayout.VERTICAL);
            cardView.setClickable(true);
            cardView.setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 22));

            titleTv = new TextView(activity);
            titleTv.setText("Close all tabs?");
            titleTv.setGravity(Gravity.CENTER);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
            titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            cardView.addView(titleTv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            subtitleTv = new TextView(activity);
            subtitleTv.setText("All open tabs will be closed.");
            subtitleTv.setGravity(Gravity.CENTER);
            subtitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            subtitleTv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            subtitleTv.setLineSpacing(dpF(activity, 2f), 1.0f);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(activity, 8);
            cardView.addView(subtitleTv, subLp);

            LinearLayout btnRow = new LinearLayout(activity);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(activity, 22);

            cancelBtn = new TextView(activity);
            cancelBtn.setText("Cancel");
            cancelBtn.setGravity(Gravity.CENTER);
            cancelBtn.setClickable(true);
            cancelBtn.setFocusable(true);
            cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            cancelBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            cancelBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    performCouiHaptic(v);
                    dismiss();
                }
            });
            LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, dp(activity, 46), 1f);
            cancelLp.rightMargin = dp(activity, 6);
            btnRow.addView(cancelBtn, cancelLp);

            confirmBtn = new TextView(activity);
            confirmBtn.setText("Close all");
            confirmBtn.setGravity(Gravity.CENTER);
            confirmBtn.setClickable(true);
            confirmBtn.setFocusable(true);
            confirmBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            confirmBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            confirmBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    performCouiHaptic(v);
                    dismiss();
                    if (!closeAllTabsNatively(activity)) {
                        dispatchChromiumMenuAction(activity, 0x7f0102d4);
                    }
                }
            });
            LinearLayout.LayoutParams confirmLp = new LinearLayout.LayoutParams(0, dp(activity, 46), 1f);
            confirmLp.leftMargin = dp(activity, 6);
            btnRow.addView(confirmBtn, confirmLp);

            cardView.addView(btnRow, rowLp);

            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int cardW = Math.min(dp(activity, 326), Math.max(dp(activity, 260), dm.widthPixels - dp(activity, 48)));
            addView(cardView, new FrameLayout.LayoutParams(
                    cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            applyColors();
        }

        private void applyColors() {
            titleTv.setTextColor(isDark ? 0xF5FFFFFF : 0xFF141414);
            subtitleTv.setTextColor(isDark ? 0x9EFFFFFF : 0xFF6B6E75);
            cancelBtn.setTextColor(isDark ? 0xF2FFFFFF : 0xFF141414);
            cancelBtn.setBackground(createCapsuleButtonDrawable(
                    isDark ? 0xFF333336 : 0xFFECEEF2,
                    isDark ? 0x26FFFFFF : 0x16000000));
            confirmBtn.setTextColor(0xFFFFFFFF);
            confirmBtn.setBackground(createCapsuleButtonDrawable(
                    isDark ? 0xFFFF453A : 0xFFFF3B30,
                    0x30FFFFFF));
            cardView.invalidate();
        }

        private Drawable createCapsuleButtonDrawable(int fillCol, int rippleCol) {
            float r = dpF(activity, 999f);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(r);
            bg.setColor(fillCol);
            GradientDrawable mask = new GradientDrawable();
            mask.setShape(GradientDrawable.RECTANGLE);
            mask.setCornerRadius(r);
            mask.setColor(0xFFFFFFFF);
            return new RippleDrawable(ColorStateList.valueOf(rippleCol), bg, mask);
        }

        void setNavBar(CouiLiquidGlassNavBar nb) {
            this.navBar = nb;
        }

        void updateTheme(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                applyColors();
                invalidate();
            }
        }

        void invalidateCard() {
            if (cardView != null) cardView.invalidate();
        }

        public boolean isOpen() {
            return open;
        }

        public boolean isAnimating() {
            return animRunning;
        }

        public void showDialog(int tabCount) {
            this.isDark = isDarkMode(activity);
            applyColors();
            if (tabCount == 1) {
                subtitleTv.setText("1 open tab will be closed.");
            } else if (tabCount > 1) {
                subtitleTv.setText("All " + tabCount + " open tabs will be closed.");
            } else if (tabCount == 0) {
                subtitleTv.setText("There are no open tabs to close.");
            } else {
                subtitleTv.setText("All open tabs will be closed.");
            }
            open = true;
            setVisibility(View.VISIBLE);
            requestFocus();
            bringToFront();

            scalePos = 0.88f;
            scaleVel = 0.9f;
            scaleTarget = 1.0f;
            alphaPos = 0f;
            cardView.setScaleX(scalePos);
            cardView.setScaleY(scalePos);
            cardView.setAlpha(0f);
            startSpringLoop();
        }

        public void dismiss() {
            if (!open) return;
            open = false;
            scaleTarget = 0.90f;
            scaleVel = 0f;
            startSpringLoop();
        }

        private void startSpringLoop() {
            if (animRunning) {
                Choreographer.getInstance().removeFrameCallback(springTick);
            }
            lastFrameNanos = 0L;
            animRunning = true;
            Choreographer.getInstance().postFrameCallback(springTick);
        }

        private void ensureShadow(int cw, int ch) {
            if (cw <= 0 || ch <= 0) return;
            if (shadowBmp != null && shadowBmpW == cw && shadowBmpH == ch) return;
            int pad = dp(activity, 28);
            Bitmap bmp = Bitmap.createBitmap(cw + pad * 2, ch + pad * 2, Bitmap.Config.ALPHA_8);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF000000);
            p.setMaskFilter(new BlurMaskFilter(dpF(activity, 20f), BlurMaskFilter.Blur.NORMAL));
            float r = dpF(activity, 28f);
            c.drawRoundRect(new RectF(pad, pad, pad + cw, pad + ch), r, r, p);
            if (shadowBmp != null) shadowBmp.recycle();
            shadowBmp = bmp;
            shadowBmpW = cw;
            shadowBmpH = ch;
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            if (cardView != null && cardView.getVisibility() == View.VISIBLE && cardView.getAlpha() > 0.02f) {
                int cw = cardView.getWidth();
                int ch = cardView.getHeight();
                if (cw > 0 && ch > 0) {
                    ensureShadow(cw, ch);
                    if (shadowBmp != null) {
                        int pad = dp(activity, 28);
                        float r = dpF(activity, 28f);
                        float cl = cardView.getLeft() + cardView.getTranslationX();
                        float ct = cardView.getTop() + cardView.getTranslationY();
                        float px = cl + cardView.getPivotX();
                        float py = ct + cardView.getPivotY();
                        int baseA = isDark ? 0x5C : 0x26;
                        int a = Math.max(0, Math.min(255, Math.round(baseA * cardView.getAlpha())));
                        if (a > 0) {
                            int save = canvas.save();
                            canvas.scale(cardView.getScaleX(), cardView.getScaleY(), px, py);
                            shadowClipPath.rewind();
                            shadowClipRect.set(cl, ct, cl + cw, ct + ch);
                            shadowClipPath.addRoundRect(shadowClipRect, r, r, Path.Direction.CW);
                            canvas.clipOutPath(shadowClipPath);
                            shadowDrawPaint.setColorFilter(new PorterDuffColorFilter(Color.argb(a, 0, 0, 0), PorterDuff.Mode.SRC_IN));
                            canvas.drawBitmap(shadowBmp, cl - pad, ct - pad + dpF(activity, 8f), shadowDrawPaint);
                            canvas.restoreToCount(save);
                        }
                    }
                }
            }
            super.dispatchDraw(canvas);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            if (open && event.getKeyCode() == KeyEvent.KEYCODE_BACK
                    && event.getAction() == KeyEvent.ACTION_UP) {
                dismiss();
                return true;
            }
            return super.dispatchKeyEvent(event);
        }

        @Override
        protected void onDetachedFromWindow() {
            if (animRunning) {
                animRunning = false;
                Choreographer.getInstance().removeFrameCallback(springTick);
            }
            if (shadowBmp != null) {
                shadowBmp.recycle();
                shadowBmp = null;
                shadowBmpW = -1;
                shadowBmpH = -1;
            }
            super.onDetachedFromWindow();
        }

        private final class CloseAllCardView extends LinearLayout {
            private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF cardRect = new RectF();

            CloseAllCardView(Context ctx) {
                super(ctx);
                setWillNotDraw(false);
                setElevation(0f);
                final float radiusPx = dpF(ctx, 28f);
                setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                        outline.setAlpha(0f);
                    }
                });
                setClipToOutline(true);
                rimPaint.setStyle(Paint.Style.STROKE);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                int w = getWidth();
                int h = getHeight();
                if (w > 0 && h > 0) {
                    float r = dpF(getContext(), 28f);
                    cardRect.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);
                    boolean viewBlur = (navBar != null && navBar.drawViewBackdropBlur(canvas, this, cardRect, r));
                    if (viewBlur) {
                        bgPaint.setColor(isDark ? 0xD4222226 : 0xDBFFFFFF);
                    } else {
                        bgPaint.setColor(isDark ? 0xF5242426 : 0xF7FFFFFF);
                    }
                    canvas.drawRoundRect(cardRect, r, r, bgPaint);

                    rimPaint.setStrokeWidth(1.0f);
                    rimPaint.setColor(isDark ? 0x22FFFFFF : 0x16000000);
                    canvas.drawRoundRect(cardRect, r - 0.5f, r - 0.5f, rimPaint);
                }
                super.onDraw(canvas);
            }
        }
    }
}
