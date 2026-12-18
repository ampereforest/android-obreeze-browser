package org.chromium.chrome.browser.coui;

import android.app.Activity;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * OBreeze Browser Sprint 17 COUI Enhancer for:
 *  - Section 3: Inactive items (ArchivedTabsDialog) COUI ColorOS 17 overhaul
 *  - Section 5.2: Parallel Downloading enabled by default + "Refresh link" with resume-support probe
 *                 (inspired by amir1376/ab-download-manager HTTP 206 / Content-Range / Accept-Ranges)
 *  - Section 5.3: Downloads Page COUI canvas, header rhythm, Fluent toolbar icons & 17dp rounded thumbnails
 *  - Section 5.4: "Choose where to download" compact frosted COUI dialog + Fluent Download/Cancel buttons
 *
 * Strictly event-driven — ZERO background polling loops, ZERO idle CPU wakeups.
 */
public final class CouiDownloadAndArchiveEnhancer {
    private static final String TAG = "OBreezeDLArch";

    // Verified Chromium 159 Resource IDs
    private static final int ID_ARCHIVED_TABS_DIALOG = 0x7f010128;
    private static final int ID_CLOSE_ALL_TABS_BUTTON = 0x7f0102d1;
    private static final int ID_CLOSE_ALL_TABS_CONTAINER = 0x7f0102d2;
    private static final int ID_CLOSE_ALL_TABS_SHADOW = 0x7f0102d3;
    private static final int ID_DOWNLOAD_HOME_DIVIDER = 0x7f01044f;
    private static final int ID_DOWNLOAD_HOME_RV = 0x7f010450;
    private static final int ID_DOWNLOAD_STORAGE_SUMMARY = 0x7f010453;
    private static final int ID_DOWNLOAD_TOOLBAR = 0x7f010454;
    private static final int ID_DOWNLOAD_TOOLBAR_BG = 0x7f010078;
    private static final int ID_DOWNLOAD_FADING_SHADOW = 0x7f010bd4;
    private static final int ID_SEARCH_VIEW = 0x7f010b69;
    private static final int ID_SEARCH_TEXT = 0x7f010b68;
    private static final int ID_SEARCH_CLEAR_BTN = 0x7f0102c6;
    private static final int ID_SELECTION_MODE_NUMBER = 0x7f010bb4;
    private static final int ID_SETTINGS_MENU = 0x7f010bc9;
    private static final int ID_SEARCH_MENU = 0x7f010b5f;
    private static final int ID_CLOSE_MENU = 0x7f0102d9;
    private static final int ID_THUMBNAIL = 0x7f010d94;
    private static final int ID_MODAL_DIALOG_VIEW = 0x7f0107f9;
    private static final int ID_POSITIVE_BUTTON = 0x7f0109fa;
    private static final int ID_NEGATIVE_BUTTON = 0x7f010893;
    private static final int ID_BUTTON_BAR = 0x7f010233;
    private static final int ID_FILE_NAME = 0x7f010550;
    private static final int ID_FILE_LOCATION = 0x7f01054f;
    private static final int ID_SHOW_AGAIN_CHECKBOX = 0x7f010bfe;

    private static final String TAG_TOP_CLOSE_ALL = "obreeze_inactive_top_close_all";
    private static final String TAG_ROUNDED_THUMB = "obreeze_rounded_thumb";
    private static final String TAG_LOCATION_STYLED = "obreeze_dl_loc_styled";
    private static final String TAG_COUI_DL_HEADER = "obreeze_coui_dl_header";
    private static final String TAG_COUI_DL_TB_WATCHED = "obreeze_coui_dl_tb_watched";
    private static final String LABEL_REFRESH_LINK = "Refresh link";
    private static final int REFRESH_LINK_MENU_ID = 0x7f019901;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService PROBE_EXEC = Executors.newSingleThreadExecutor();
    private static final WeakHashMap<Object, Object> HOLDER_TO_OFFLINE_ITEM = new WeakHashMap<Object, Object>();
    private static final WeakHashMap<View, Integer> RV_BASE_SCROLL = new WeakHashMap<View, Integer>();
    private static final String TAG_STORAGE_WATCHED = "obreeze_dl_stor_watched";

    private CouiDownloadAndArchiveEnhancer() {}

    // =========================================================================
    // SECTION 5.2a — Enable Chromium ParallelDownloading by Default
    // =========================================================================

    /**
     * Hooked from Lorg/chromium/base/CommandLine;->d([Ljava/lang/String;)V right before monitor-exit.
     * Enables Chromium's native C++ ParallelDownloading feature flag by default without clobbering
     * any existing --enable-features entries.
     */
    public static void ensureParallelDownloadsFlag(Object commandLine) {
        if (commandLine == null) return;
        try {
            Class<?> cls = commandLine.getClass();
            Method mGet = cls.getDeclaredMethod("b", String.class);
            Method mAppend = cls.getDeclaredMethod("a", String.class, String.class);
            mGet.setAccessible(true);
            mAppend.setAccessible(true);
            Object curObj = mGet.invoke(commandLine, "enable-features");
            String cur = (curObj instanceof String) ? (String) curObj : null;
            if (cur == null || cur.isEmpty()) {
                mAppend.invoke(commandLine, "enable-features", "ParallelDownloading");
                Log.i(TAG, "ParallelDownloading enabled by default via CommandLine");
            } else if (!cur.contains("ParallelDownloading")) {
                mAppend.invoke(commandLine, "enable-features", cur + ",ParallelDownloading");
                Log.i(TAG, "ParallelDownloading appended to enable-features");
            }
        } catch (Throwable t) {
            Log.w(TAG, "ensureParallelDownloadsFlag failed", t);
        }
    }

    // =========================================================================
    // SECTION 3 — Inactive Items (ArchivedTabsDialog) COUI ColorOS 17 Overhaul
    // =========================================================================

    /**
     * Hooked from Lpd0;->g()V (ArchivedTabsDialogCoordinator.show).
     * Fixes:
     *  1. Exact statusBarHeight top padding strictly on Inactive Items header (zero clock/battery overlap).
     *  2. Pure COUI ColorOS 17 neutral canvas (#F0F1F3 Light / #000000 Dark) & cards (#FFFFFF / #1C1C1E).
     *  3. Replaces dashed-blue duplicate-tabs banner icon with crisp Fluent TABS_REGULAR icon.
     *  4. Moves "Close all" from navmenu-overlapped bottom bar into a clean COUI pill button at the top.
     */
    public static void enhanceArchivedTabsDialog(final Object coordinator, final View dialogView) {
        if (dialogView == null) return;
        final Runnable apply = new Runnable() {
            @Override
            public void run() {
                try {
                    styleArchivedTabsDialogNow(dialogView);
                } catch (Throwable t) {
                    Log.w(TAG, "styleArchivedTabsDialogNow err", t);
                }
            }
        };
        apply.run();
        dialogView.post(apply);
        dialogView.postDelayed(apply, 140L);
    }

    private static void styleArchivedTabsDialogNow(final View root) {
        final Context ctx = root.getContext();
        final boolean dark = isDark(ctx);
        final int canvasCol = CouiThemeBridge.getCanvasColor(dark);
        final int cardCol = CouiThemeBridge.getCardColor(dark);
        final int textPrimary = dark ? 0xF2FFFFFF : 0xFF141414;
        final int textSecondary = dark ? 0xFFA1A1A6 : 0xFF5C5C62;
        final int hairline = CouiThemeBridge.getHairlineBorderColor(dark);
        final int accent = CouiThemeBridge.getControlAccentColor(ctx, dark);

        // 1. Apply exact statusBarHeight top padding strictly on the Inactive Items root container
        int sb = getStatusBarHeight(ctx, root);
        if (root.getPaddingTop() < sb) {
            root.setPadding(root.getPaddingLeft(), sb, root.getPaddingRight(), root.getPaddingBottom());
        }
        root.setBackgroundColor(canvasCol);

        // 2. Collapse bottom "Close all" button container & shadow (was hidden behind floating navmenu)
        final View origCloseAllBtn = root.findViewById(ID_CLOSE_ALL_TABS_BUTTON);
        final View bottomContainer = root.findViewById(ID_CLOSE_ALL_TABS_CONTAINER);
        final View bottomShadow = root.findViewById(ID_CLOSE_ALL_TABS_SHADOW);
        if (bottomContainer != null) {
            bottomContainer.setVisibility(View.GONE);
            ViewGroup.LayoutParams lp = bottomContainer.getLayoutParams();
            if (lp != null && lp.height != 0) {
                lp.height = 0;
                bottomContainer.setLayoutParams(lp);
            }
            bottomContainer.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                    if (v.getVisibility() != View.GONE) {
                        v.setVisibility(View.GONE);
                    }
                }
            });
        }
        if (bottomShadow != null) {
            bottomShadow.setVisibility(View.GONE);
        }

        // 3. Find toolbar/header & RecyclerView inside archived_tabs_dialog
        ViewGroup toolbar = findToolbarLike(root);
        if (toolbar != null) {
            toolbar.setBackgroundColor(canvasCol);
            toolbar.setElevation(0f);
            styleToolbarTextAndIcons(toolbar, textPrimary);
            ensureTopCloseAllPill(ctx, root, toolbar, origCloseAllBtn, dark, cardCol, hairline);
        }

        // 4. Neutralize inner container backgrounds, style IPH banner card & tab cards, clear bottom navmenu
        walkInactiveTree(ctx, root, dark, canvasCol, cardCol, textPrimary, textSecondary, hairline, accent);
    }

    private static void ensureTopCloseAllPill(final Context ctx, View root, ViewGroup toolbar,
                                              final View origCloseAllBtn, boolean dark,
                                              int cardCol, int hairline) {
        View existing = root.findViewWithTag(TAG_TOP_CLOSE_ALL);
        if (existing instanceof TextView) {
            styleTopCloseAllPill((TextView) existing, ctx, dark, cardCol, hairline);
            return;
        }
        if (origCloseAllBtn == null) return;

        TextView pill = new TextView(ctx);
        pill.setTag(TAG_TOP_CLOSE_ALL);
        pill.setText("Close all");
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setSingleLine(true);
        pill.setPadding(dp(ctx, 13), dp(ctx, 7), dp(ctx, 14), dp(ctx, 7));
        pill.setCompoundDrawablePadding(dp(ctx, 6));
        styleTopCloseAllPill(pill, ctx, dark, cardCol, hairline);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                origCloseAllBtn.performClick();
            }
        });

        // Strategy 1 (R8-proof): attach as ALWAYS-shown ActionView MenuItem inside Toolbar's Menu (sits cleanly left of 3-dot!)
        boolean inserted = false;
        try {
            Menu menu = findToolbarMenu(toolbar);
            if (menu != null) {
                final int CLOSE_ALL_MENU_ID = 0x7f019902;
                MenuItem mi = menu.findItem(CLOSE_ALL_MENU_ID);
                if (mi == null) {
                    mi = menu.add(0, CLOSE_ALL_MENU_ID, 0, "Close all");
                }
                FrameLayout holder = new FrameLayout(ctx);
                holder.setPadding(dp(ctx, 4), 0, dp(ctx, 6), 0);
                holder.addView(pill, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER_VERTICAL));
                mi.setActionView(holder);
                mi.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                inserted = true;
            }
        } catch (Throwable t) {
            Log.w(TAG, "ensureTopCloseAllPill menu attach err", t);
        }

        // Strategy 2 fallback: right-aligned COUI action bar row directly inside root (clear of status bar & bottom navmenu)
        if (!inserted && root instanceof ViewGroup) {
            ViewGroup rvg = (ViewGroup) root;
            if (rvg instanceof LinearLayout) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                row.setPadding(dp(ctx, 16), dp(ctx, 4), dp(ctx, 16), dp(ctx, 8));
                row.addView(pill);
                int tbIdx = rvg.indexOfChild(toolbar);
                rvg.addView(row, tbIdx >= 0 ? tbIdx + 1 : 0, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.END);
                flp.topMargin = dp(ctx, 10);
                flp.setMarginEnd(dp(ctx, 56));
                rvg.addView(pill, flp);
            }
        }
    }

    private static void styleTopCloseAllPill(TextView pill, Context ctx, boolean dark, int cardCol, int hairline) {
        int fg = dark ? 0xFFFF6961 : 0xFFD93025;
        pill.setTextColor(fg);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dpF(ctx, 999f));
        bg.setColor(dark ? 0xFF242426 : cardCol);
        bg.setStroke(Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.75f)), hairline);
        pill.setBackground(bg);
        FluentIcons.FluentDrawable icon = new FluentIcons.FluentDrawable(ctx, FluentIcons.DELETE, 16f, fg);
        icon.setBounds(0, 0, dp(ctx, 16), dp(ctx, 16));
        pill.setCompoundDrawablesRelative(icon, null, null, null);
    }

    private static void walkInactiveTree(final Context ctx, View v, final boolean dark,
                                         final int canvasCol, final int cardCol,
                                         final int textPrimary, final int textSecondary,
                                         final int hairline, final int accent) {
        if (v == null || v.getId() == ID_CLOSE_ALL_TABS_CONTAINER || TAG_TOP_CLOSE_ALL.equals(v.getTag())) {
            return;
        }
        String cn = v.getClass().getName();
        // RecyclerView inside Inactive items: neutral canvas + generous bottom clearance above floating navmenu
        if (cn.contains("RecyclerView") || cn.contains("TabListRecyclerView")) {
            v.setBackgroundColor(canvasCol);
            int wantBottom = dp(ctx, 112);
            if (v.getPaddingBottom() < wantBottom) {
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), wantBottom);
            }
            if (v instanceof ViewGroup) {
                ((ViewGroup) v).setClipToPadding(false);
                ((ViewGroup) v).setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                    @Override
                    public void onChildViewAdded(View parent, final View child) {
                        child.post(new Runnable() {
                            @Override
                            public void run() {
                                styleInactiveListItem(ctx, child, dark, cardCol, textPrimary, textSecondary, hairline, accent);
                            }
                        });
                    }
                    @Override public void onChildViewRemoved(View parent, View child) {}
                });
                ViewGroup vg = (ViewGroup) v;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    styleInactiveListItem(ctx, vg.getChildAt(i), dark, cardCol, textPrimary, textSecondary, hairline, accent);
                }
            }
            return;
        }

        // Detect & restyle the "Duplicate tabs and groups..." info banner anywhere in the hierarchy
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString();
                if (s.contains("Duplicate tabs") || s.contains("unused for") || s.contains("closed after")) {
                    styleInactiveInfoBanner(ctx, (TextView) v, dark, cardCol, textPrimary, hairline, accent);
                    return;
                }
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            // Neutralize any stray non-transparent container wrapper color (e.g. Chrome white/blue surface)
            Drawable bg = v.getBackground();
            if (bg instanceof ColorDrawable && !cn.contains("Card")) {
                int c = ((ColorDrawable) bg).getColor();
                if (c != Color.TRANSPARENT && c != canvasCol) {
                    v.setBackgroundColor(canvasCol);
                }
            }
            for (int i = 0; i < vg.getChildCount(); i++) {
                walkInactiveTree(ctx, vg.getChildAt(i), dark, canvasCol, cardCol, textPrimary, textSecondary, hairline, accent);
            }
        }
    }

    private static void styleInactiveListItem(Context ctx, View child, boolean dark,
                                              int cardCol, int textPrimary, int textSecondary,
                                              int hairline, int accent) {
        if (child == null) return;
        // Check if this RecyclerView item is the IPH/info banner card
        TextView bannerTv = findTextContaining(child, "Duplicate tabs");
        if (bannerTv == null) bannerTv = findTextContaining(child, "unused for");
        if (bannerTv != null) {
            styleInactiveInfoBanner(ctx, bannerTv, dark, cardCol, textPrimary, hairline, accent);
            return;
        }
        // Inactive tab card: neutralize ALL nested card_view / TabGridView bluish Material tint!
        neutralizeInactiveTabCard(ctx, child, cardCol, hairline);
        styleInactiveCardTexts(child, dark, textPrimary, textSecondary);
    }

    private static void neutralizeInactiveTabCard(Context ctx, View v, int cardCol, int hairline) {
        if (v == null || v instanceof ImageView || v instanceof TextView) return;
        ColorStateList tint = v.getBackgroundTintList();
        Drawable bg = v.getBackground();
        if (tint != null) {
            v.setBackgroundTintList(ColorStateList.valueOf(cardCol));
        } else if (bg != null && !(bg instanceof ColorDrawable && ((ColorDrawable) bg).getColor() == Color.TRANSPARENT)) {
            String cn = v.getClass().getName();
            if (cn.contains("TabGrid") || cn.contains("Card") || cn.contains("FrameLayout") || cn.contains("LinearLayout")) {
                v.setBackground(makeCouiCard(ctx, cardCol, 18f, hairline));
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                neutralizeInactiveTabCard(ctx, vg.getChildAt(i), cardCol, hairline);
            }
        }
    }

    private static void styleInactiveInfoBanner(Context ctx, TextView tv, boolean dark,
                                                int cardCol, int textPrimary, int hairline, int accent) {
        tv.setTextColor(textPrimary);
        // Clean ColorOS accent or neutral link color (never garish default Chrome blue!)
        tv.setLinkTextColor(accent);
        CharSequence cs = tv.getText();
        if (cs instanceof android.text.Spannable) {
            android.text.Spannable sp = (android.text.Spannable) cs;
            int idx = cs.toString().toLowerCase(Locale.US).indexOf("settings");
            if (idx >= 0) {
                sp.setSpan(new android.text.style.ForegroundColorSpan(accent),
                        idx, Math.min(cs.length(), idx + 8),
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        ViewParent p = tv.getParent();
        ViewGroup bannerCard = (p instanceof ViewGroup) ? (ViewGroup) p : null;
        if (bannerCard != null) {
            // Walk up 1 level if direct parent is a text column wrapper without the icon sibling
            if (bannerCard.getParent() instanceof ViewGroup && findImageViews(bannerCard).isEmpty()) {
                bannerCard = (ViewGroup) bannerCard.getParent();
            }
            bannerCard.setBackgroundTintList(null);
            bannerCard.setBackground(makeCouiCard(ctx, cardCol, 20f, hairline));
            bannerCard.setElevation(0f);
            // Replace the blue dashed-box duplicate-tabs icon with crisp Fluent TABS_REGULAR icon!
            int iconColor = dark ? 0xFFE5E5EA : 0xFF262629;
            int dismissColor = dark ? 0xFFA1A1A6 : 0xFF6E6E73;
            java.util.List<ImageView> imgs = findImageViews(bannerCard);
            for (int i = 0; i < imgs.size(); i++) {
                ImageView iv = imgs.get(i);
                iv.setImageTintList(null);
                iv.clearColorFilter();
                CharSequence cd = iv.getContentDescription();
                String cds = (cd != null) ? cd.toString().toLowerCase(Locale.US) : "";
                boolean isClose = cds.contains("close") || cds.contains("dismiss")
                        || (imgs.size() >= 2 && i == imgs.size() - 1 && iv.isClickable());
                if (isClose) {
                    iv.setImageDrawable(new FluentIcons.FluentDrawable(ctx, FluentIcons.DISMISS, 20f, dismissColor));
                } else {
                    iv.setImageDrawable(new FluentIcons.FluentDrawable(ctx, FluentIcons.TABS_REGULAR, 24f, iconColor));
                }
            }
        }
    }

    private static void styleInactiveCardTexts(View v, boolean dark, int primary, int secondary) {
        if (v instanceof TextView) {
            ((TextView) v).setTextColor(primary);
        } else if (v instanceof ImageView) {
            CharSequence cd = v.getContentDescription();
            if (cd != null && cd.toString().toLowerCase(Locale.US).contains("close")) {
                ((ImageView) v).setImageTintList(ColorStateList.valueOf(secondary));
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                styleInactiveCardTexts(vg.getChildAt(i), dark, primary, secondary);
            }
        }
    }

    // =========================================================================
    // SECTION 5.3 — Downloads Page COUI Header 1:1 with OBreeze Settings
    //   [ X ] [ Search ] [ Settings ]  (top-left circular 40dp COUI glass buttons)
    //   <breathing space>
    //   Downloads                      (33sp COUI expanded title)
    //   Using xx MB of xxx GB          (muted COUI storage summary directly below)
    //   ZERO dividers anywhere in the header!
    // =========================================================================

    /**
     * Authentic 40dp ColorOS 17 Liquid Glass Circular Action Button (1:1 with CouiSettingsBackButtonView).
     */
    private static final class CouiCircularGlassActionButton extends View {
        private final int iconId;
        private boolean isDark;
        private final Runnable onAction;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        CouiCircularGlassActionButton(Context ctx, int iconId, String contentDesc, boolean isDark, Runnable onAction) {
            super(ctx);
            this.iconId = iconId;
            this.isDark = isDark;
            this.onAction = onAction;
            setClickable(true);
            setFocusable(true);
            setContentDescription(contentDesc);
            setElevation(dpF(ctx, 7f));
            if (Build.VERSION.SDK_INT >= 28) {
                setOutlineSpotShadowColor(isDark ? 0x55000000 : 0x26000000);
                setOutlineAmbientShadowColor(isDark ? 0x33000000 : 0x16000000);
            }
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int d = Math.min(view.getWidth(), view.getHeight());
                    if (d > 0) {
                        outline.setOval(0, 0, d, d);
                        outline.setAlpha(1.0f);
                    }
                }
            });
            setClipToOutline(false);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(dpF(ctx, 0.9f));
        }

        void setDarkMode(boolean dark) {
            if (this.isDark != dark) {
                this.isDark = dark;
                if (Build.VERSION.SDK_INT >= 28) {
                    setOutlineSpotShadowColor(dark ? 0x55000000 : 0x26000000);
                    setOutlineAmbientShadowColor(dark ? 0x33000000 : 0x16000000);
                }
                invalidate();
            }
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

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(isDark ? 0xD8242426 : 0xEBFFFFFF);
            canvas.drawCircle(cx, cy, r, fillPaint);

            sheenPaint.setShader(new LinearGradient(
                    0f, 0f, w * 0.7f, h,
                    isDark
                            ? new int[]{0x2EFFFFFF, 0x0AFFFFFF, 0x16000000}
                            : new int[]{0x66FFFFFF, 0x18FFFFFF, 0x14DCE3EE},
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, sheenPaint);

            rimPaint.setShader(new LinearGradient(
                    0f, 0f, w, h,
                    isDark
                            ? new int[]{0x68FFFFFF, 0x1CFFFFFF, 0x42FFFFFF}
                            : new int[]{0xFFFFFFFF, 0x26C2CBD8, 0xCCFFFFFF},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, rimPaint);

            iconPaint.setStyle(Paint.Style.FILL);
            iconPaint.setColor(isDark ? 0xE6FFFFFF : 0xFF191919);
            FluentIcons.drawCentered(canvas, iconId, cx, cy, dpF(getContext(), 20f), iconPaint);
        }

        @Override
        public boolean performClick() {
            boolean handled = super.performClick();
            if (onAction != null) {
                onAction.run();
                return true;
            }
            return handled;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    animate().scaleX(0.90f).scaleY(0.90f).setDuration(110L).start();
                    return true;
                case MotionEvent.ACTION_UP:
                    animate().scaleX(1f).scaleY(1f).setDuration(230L)
                            .setInterpolator(new OvershootInterpolator(1.25f)).start();
                    performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    animate().scaleX(1f).scaleY(1f).setDuration(180L).start();
                    return true;
            }
            return super.onTouchEvent(event);
        }
    }

    private static final class CouiDownloadsHeaderView extends FrameLayout {
        final LinearLayout titleBlock;
        final TextView titleTv;
        final TextView storageTv;
        final LinearLayout btnRow;
        final CouiCircularGlassActionButton closeBtn;
        final CouiCircularGlassActionButton searchBtn;
        final CouiCircularGlassActionButton settingsBtn;
        private boolean isDark;
        private int canvasCol;
        private GradientDrawable btnRowFade;

        CouiDownloadsHeaderView(final Activity activity, final ViewGroup toolbar, boolean dark, int canvasCol) {
            super(activity);
            this.isDark = dark;
            this.canvasCol = canvasCol;
            setTag(TAG_COUI_DL_HEADER);
            setClipChildren(false);
            setClipToPadding(false);
            setClickable(false);
            setFocusable(false);

            // Scrollable expanded title + storage details block (1:1 with obreeze-settings.png)
            titleBlock = new LinearLayout(activity);
            titleBlock.setOrientation(LinearLayout.VERTICAL);
            titleBlock.setClipChildren(false);
            titleBlock.setClipToPadding(false);
            titleBlock.setClickable(false);
            titleBlock.setFocusable(false);
            // Leave room for the 40dp button row + 10dp top pad + 26dp generous COUI breathing space
            titleBlock.setPadding(dp(activity, 18), dp(activity, 76), dp(activity, 18), dp(activity, 10));

            titleTv = new TextView(activity);
            titleTv.setText("Downloads");
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 33f);
            titleTv.setIncludeFontPadding(false);
            titleTv.setSingleLine(true);
            if (Build.VERSION.SDK_INT >= 28) {
                titleTv.setTypeface(Typeface.create(Typeface.SANS_SERIF, 650, false));
            } else {
                titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            }
            titleBlock.addView(titleTv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            storageTv = new TextView(activity);
            storageTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            storageTv.setIncludeFontPadding(false);
            storageTv.setSingleLine(true);
            storageTv.setEllipsize(TextUtils.TruncateAt.END);
            storageTv.setVisibility(View.GONE);
            LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            stLp.topMargin = dp(activity, 6);
            titleBlock.addView(storageTv, stLp);

            addView(titleBlock, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

            // Pinned top-left circular COUI glass buttons in exact order: [ X ] [ Search ] [ Settings ]
            btnRow = new LinearLayout(activity);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            btnRow.setClipChildren(false);
            btnRow.setClipToPadding(false);
            btnRow.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 8));

            int btnSz = dp(activity, 40);
            int btnGap = dp(activity, 12);
            closeBtn = new CouiCircularGlassActionButton(activity, FluentIcons.DISMISS, "Close", dark, new Runnable() {
                @Override public void run() { triggerDownloadToolbarMenu(activity, toolbar, ID_CLOSE_MENU, true); }
            });
            searchBtn = new CouiCircularGlassActionButton(activity, FluentIcons.SEARCH_REGULAR, "Search", dark, new Runnable() {
                @Override public void run() { triggerDownloadToolbarMenu(activity, toolbar, ID_SEARCH_MENU, false); }
            });
            settingsBtn = new CouiCircularGlassActionButton(activity, FluentIcons.SETTINGS, "Settings", dark, new Runnable() {
                @Override public void run() { triggerDownloadToolbarMenu(activity, toolbar, ID_SETTINGS_MENU, false); }
            });

            btnRow.addView(closeBtn, new LinearLayout.LayoutParams(btnSz, btnSz));
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(btnSz, btnSz);
            sLp.setMarginStart(btnGap);
            btnRow.addView(searchBtn, sLp);
            LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(btnSz, btnSz);
            gLp.setMarginStart(btnGap);
            btnRow.addView(settingsBtn, gLp);

            addView(btnRow, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

            applyColors(dark, canvasCol);
        }

        void applyColors(boolean dark, int canvasCol) {
            this.isDark = dark;
            this.canvasCol = canvasCol;
            titleTv.setTextColor(dark ? 0xF2FFFFFF : 0xFF191919);
            storageTv.setTextColor(dark ? 0xFFA1A1A6 : 0xFF6E6E73);
            closeBtn.setDarkMode(dark);
            searchBtn.setDarkMode(dark);
            settingsBtn.setDarkMode(dark);
            // Smooth top canvas fade behind pinned circular buttons — transparent at scroll top, fades in on scroll
            btnRowFade = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{canvasCol, canvasCol, canvasCol & 0x00FFFFFF});
            btnRowFade.setAlpha(0);
            btnRow.setBackground(btnRowFade);
        }

        void setStorageSummaryText(CharSequence text) {
            if (text == null) return;
            String s = text.toString().trim();
            if (s.isEmpty()) return;
            if (!s.equals(storageTv.getText().toString()) || storageTv.getVisibility() != View.VISIBLE) {
                storageTv.setText(s);
                storageTv.setVisibility(View.VISIBLE);
            }
        }

        void updateScrollOffset(int scrollPx) {
            int s = Math.max(0, scrollPx);
            float maxShift = Math.max(1f, dpF(getContext(), 92f));
            float shift = Math.min(s, maxShift);
            titleBlock.setTranslationY(-shift);
            float fadeDist = Math.max(1f, dpF(getContext(), 56f));
            float alpha = Math.max(0f, Math.min(1f, 1f - (s / fadeDist)));
            titleBlock.setAlpha(alpha);
            if (btnRowFade != null) {
                btnRowFade.setAlpha(Math.round(255f * (1f - alpha)));
            }
        }
    }

    /**
     * Hooked from DownloadActivity.s1(Profile) right after setContentView(v0).
     */
    public static void attachToDownloadActivity(final Activity activity, final View root) {
        if (activity == null || root == null) return;
        final Runnable apply = new Runnable() {
            @Override
            public void run() {
                try {
                    styleDownloadActivityNow(activity, root);
                } catch (Throwable t) {
                    Log.w(TAG, "styleDownloadActivityNow err", t);
                }
            }
        };
        apply.run();
        root.post(apply);
        root.postDelayed(apply, 180L);
        root.postDelayed(apply, 450L);
    }

    private static boolean isDownloadToolbarInteractiveMode(ViewGroup tb) {
        if (tb == null) return false;
        View sv = tb.findViewById(ID_SEARCH_VIEW);
        if (sv != null && sv.getVisibility() == View.VISIBLE) return true;
        View sel = tb.findViewById(ID_SELECTION_MODE_NUMBER);
        if (sel != null && sel.getVisibility() == View.VISIBLE) return true;
        return false;
    }

    private static void triggerDownloadToolbarMenu(Activity activity, ViewGroup tb, int menuId, boolean isClose) {
        try {
            if (tb != null) {
                // 1. Direct ActionMenuItemView click (runs full SelectableListToolbar handler!)
                View itemV = tb.findViewById(menuId);
                if (itemV != null && itemV.isClickable()) {
                    itemV.performClick();
                    return;
                }
                // 2. Menu.performIdentifierAction
                Menu menu = findToolbarMenu(tb);
                if (menu != null) {
                    if (menu.performIdentifierAction(menuId, 0)) {
                        return;
                    }
                    // 3. Direct Toolbar OnMenuItemClickListener invocation (R8-safe)
                    MenuItem mi = menu.findItem(menuId);
                    if (mi != null) {
                        Class<?> cls = tb.getClass();
                        while (cls != null && cls != ViewGroup.class && cls != Object.class) {
                            for (Field f : cls.getDeclaredFields()) {
                                f.setAccessible(true);
                                Object val = f.get(tb);
                                if (val == null || val == tb) continue;
                                for (Method m : val.getClass().getMethods()) {
                                    if (m.getParameterTypes().length == 1
                                            && m.getParameterTypes()[0] == MenuItem.class
                                            && m.getReturnType() == boolean.class
                                            && !"performShortcut".equals(m.getName())) {
                                        try {
                                            Object res = m.invoke(val, mi);
                                            if (Boolean.TRUE.equals(res)) return;
                                        } catch (Throwable ignored) {}
                                    }
                                }
                            }
                            cls = cls.getSuperclass();
                        }
                        // 4. DownloadHomeToolbar itself implements OnMenuItemClickListener
                        for (Method m : tb.getClass().getMethods()) {
                            if (m.getParameterTypes().length == 1
                                    && m.getParameterTypes()[0] == MenuItem.class
                                    && m.getReturnType() == boolean.class) {
                                try {
                                    Object res = m.invoke(tb, mi);
                                    if (Boolean.TRUE.equals(res)) return;
                                } catch (Throwable ignored) {}
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "triggerDownloadToolbarMenu err", t);
        }
        if (isClose && activity != null) {
            try { activity.finish(); } catch (Throwable ignored) {}
        }
    }

    private static int readRecyclerScrollY(View rv) {
        if (rv == null) return 0;
        // If list cannot scroll up (already at top) OR cannot scroll at all (short list), scroll offset is strictly 0!
        if (!rv.canScrollVertically(-1)) {
            return 0;
        }
        // Check first visible child relative to rv.getPaddingTop() — immune to clipToPadding=false offset bias!
        if (rv instanceof ViewGroup) {
            ViewGroup rvg = (ViewGroup) rv;
            int padTop = rv.getPaddingTop();
            int firstVisibleTop = Integer.MAX_VALUE;
            for (int i = 0; i < rvg.getChildCount(); i++) {
                View ch = rvg.getChildAt(i);
                if (ch != null && ch.getVisibility() == View.VISIBLE && ch.getHeight() > 0) {
                    firstVisibleTop = Math.min(firstVisibleTop, ch.getTop());
                }
            }
            if (firstVisibleTop != Integer.MAX_VALUE) {
                if (firstVisibleTop >= padTop - 4) {
                    return 0;
                }
                return Math.max(0, padTop - firstVisibleTop);
            }
        }
        return 0;
    }

    private static void watchStorageSummaryText(final TextView storTv, final CouiDownloadsHeaderView header,
                                                final Runnable onUpdated) {
        if (storTv == null || header == null) return;
        header.setStorageSummaryText(storTv.getText());
        if (!TAG_STORAGE_WATCHED.equals(storTv.getTag(ID_DOWNLOAD_STORAGE_SUMMARY))) {
            storTv.setTag(ID_DOWNLOAD_STORAGE_SUMMARY, TAG_STORAGE_WATCHED);
            storTv.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(android.text.Editable s) {
                    header.setStorageSummaryText(s);
                    if (onUpdated != null) onUpdated.run();
                }
            });
        }
    }

    private static void syncDownloadHeaderLayout(Activity activity, View root, ViewGroup tb,
                                                 CouiDownloadsHeaderView header, View rv,
                                                 boolean dark, int canvasCol, int textPrimary, int textSecondary) {
        if (root == null || header == null) return;
        boolean interactiveMode = isDownloadToolbarInteractiveMode(tb);

        // Hide ALL dividers & toolbar drop shadows unconditionally (ZERO dividers anywhere in header!)
        View divider = root.findViewById(ID_DOWNLOAD_HOME_DIVIDER);
        if (divider != null) {
            divider.setVisibility(View.GONE);
            ViewGroup.LayoutParams dlp = divider.getLayoutParams();
            if (dlp != null && dlp.height != 0) {
                dlp.height = 0;
                divider.setLayoutParams(dlp);
            }
        }
        View shadow = root.findViewById(ID_DOWNLOAD_FADING_SHADOW);
        if (shadow != null && shadow.getVisibility() != View.GONE) {
            shadow.setVisibility(View.GONE);
        }
        View tbBg = root.findViewById(ID_DOWNLOAD_TOOLBAR_BG);

        // Compute exact top inset so header aligns cleanly below the status bar (never double-padded!)
        int[] rootLoc = new int[2];
        root.getLocationOnScreen(rootLoc);
        int sb = getStatusBarHeight(activity, root);
        int topInset = Math.max(0, sb - rootLoc[1]);
        if (header.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams hlp = (ViewGroup.MarginLayoutParams) header.getLayoutParams();
            if (hlp.topMargin != topInset) {
                hlp.topMargin = topInset;
                header.setLayoutParams(hlp);
            }
        }

        if (interactiveMode) {
            // Search or Multi-Select active: hide COUI expanded header, show styled Chromium search/selection toolbar
            if (header.getVisibility() != View.GONE) {
                header.setVisibility(View.GONE);
            }
            if (tb != null) {
                tb.setVisibility(View.VISIBLE);
                tb.setAlpha(1f);
                tb.setBackgroundColor(canvasCol);
                tb.setElevation(0f);
                if (tbBg != null) {
                    tbBg.setVisibility(View.VISIBLE);
                    tbBg.setBackgroundColor(canvasCol);
                }
                styleDownloadToolbarTitleAndMenu(activity, tb, textPrimary);
                View searchEt = tb.findViewById(ID_SEARCH_TEXT);
                if (searchEt instanceof TextView) {
                    ((TextView) searchEt).setTextColor(textPrimary);
                    ((TextView) searchEt).setHintTextColor(textSecondary);
                }
                View clearBtn = tb.findViewById(ID_SEARCH_CLEAR_BTN);
                if (clearBtn instanceof ImageView) {
                    ((ImageView) clearBtn).setImageTintList(null);
                    ((ImageView) clearBtn).setImageDrawable(
                            new FluentIcons.FluentDrawable(activity, FluentIcons.DISMISS, 20f, textSecondary));
                }
            }
            if (rv != null) {
                int wantTop = dp(activity, 8);
                if (rv.getPaddingTop() != wantTop) {
                    rv.setPadding(dp(activity, 10), wantTop, dp(activity, 10), dp(activity, 24));
                }
            }
        } else {
            // Normal Downloads mode: show 1:1 COUI Settings header ([X][Search][Settings] + breathing space + Downloads + storage)
            if (header.getVisibility() != View.VISIBLE) {
                header.setVisibility(View.VISIBLE);
            }
            header.setTranslationZ(dpF(activity, 8f));
            header.bringToFront();
            if (tb != null) {
                tb.setVisibility(View.INVISIBLE);
                tb.setAlpha(0f);
                tb.setBackgroundColor(Color.TRANSPARENT);
                tb.setElevation(0f);
                if (tb.getParent() instanceof View) {
                    View p = (View) tb.getParent();
                    p.setBackgroundColor(Color.TRANSPARENT);
                    p.setElevation(0f);
                }
            }
            if (tbBg != null) {
                tbBg.setVisibility(View.INVISIBLE);
            }
            // Measure header height and pad RecyclerView cleanly right below it (ZERO overlap, ZERO dead gap!)
            int hdrH = header.getHeight();
            if (hdrH <= dp(activity, 40)) {
                int wSpec = View.MeasureSpec.makeMeasureSpec(
                        root.getWidth() > 0 ? root.getWidth() : activity.getResources().getDisplayMetrics().widthPixels,
                        View.MeasureSpec.EXACTLY);
                header.measure(wSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                hdrH = header.getMeasuredHeight();
            }
            if (rv != null && hdrH > dp(activity, 40)) {
                int[] rvLoc = new int[2];
                rv.getLocationOnScreen(rvLoc);
                int rvTopInRoot = (root.getWidth() > 0 && rv.getWidth() > 0) ? (rvLoc[1] - rootLoc[1]) : 0;
                int headerBottomInRoot = topInset + hdrH;
                int wantTop = Math.max(dp(activity, 8), headerBottomInRoot - rvTopInRoot);
                if (Math.abs(rv.getPaddingTop() - wantTop) > 2) {
                    rv.setPadding(dp(activity, 10), wantTop, dp(activity, 10), dp(activity, 24));
                    if (rv instanceof ViewGroup) {
                        ((ViewGroup) rv).setClipToPadding(false);
                    }
                    // Ensure RecyclerView starts cleanly at top when paddingTop expands on first layout
                    try {
                        Method mScroll = rv.getClass().getMethod("scrollToPosition", int.class);
                        mScroll.invoke(rv, 0);
                    } catch (Throwable ignored) {}
                    header.updateScrollOffset(0);
                } else {
                    header.updateScrollOffset(readRecyclerScrollY(rv));
                }
            }
        }
    }

    private static void styleDownloadActivityNow(final Activity activity, final View root) {
        final boolean dark = isDark(activity);
        final int canvasCol = CouiThemeBridge.getCanvasColor(dark);
        final int cardCol = CouiThemeBridge.getCardColor(dark);
        final int textPrimary = dark ? 0xF2FFFFFF : 0xFF141414;
        final int textSecondary = dark ? 0xFFA1A1A6 : 0xFF6E6E73;
        final int hairline = CouiThemeBridge.getHairlineBorderColor(dark);

        // 1. Neutral COUI canvas on Window, EdgeToEdgeBaseLayout status bar paint, scrims, and root container
        CouiBrowserUiEnhancer.styleSettingsWindow(activity, dark, canvasCol);
        View content = activity.findViewById(android.R.id.content);
        if (content != null) {
            content.setBackgroundColor(canvasCol);
        }
        root.setBackgroundColor(canvasCol);

        // 2. Locate DownloadHomeToolbar & RecyclerView
        View tbView = root.findViewById(ID_DOWNLOAD_TOOLBAR);
        if (tbView == null) tbView = findToolbarLike(root);
        final ViewGroup tb = (tbView instanceof ViewGroup) ? (ViewGroup) tbView : null;
        final View rv = root.findViewById(ID_DOWNLOAD_HOME_RV);

        // 3. Create or update our 1:1 COUI Settings-style Downloads header overlay inside root
        CouiDownloadsHeaderView existingHdr = null;
        View tagged = root.findViewWithTag(TAG_COUI_DL_HEADER);
        if (tagged instanceof CouiDownloadsHeaderView) {
            existingHdr = (CouiDownloadsHeaderView) tagged;
            existingHdr.applyColors(dark, canvasCol);
        } else if (root instanceof ViewGroup) {
            existingHdr = new CouiDownloadsHeaderView(activity, tb, dark, canvasCol);
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
            ((ViewGroup) root).addView(existingHdr, flp);
        }
        final CouiDownloadsHeaderView header = existingHdr;

        // Watch toolbar layout/visibility transitions (Search / Selection mode toggles) cleanly
        if (tb != null && !TAG_COUI_DL_TB_WATCHED.equals(tb.getTag(ID_DOWNLOAD_TOOLBAR))) {
            tb.setTag(ID_DOWNLOAD_TOOLBAR, TAG_COUI_DL_TB_WATCHED);
            final Runnable syncRun = new Runnable() {
                @Override public void run() {
                    boolean d = isDark(activity);
                    int cCol = CouiThemeBridge.getCanvasColor(d);
                    int tp = d ? 0xF2FFFFFF : 0xFF141414;
                    int ts = d ? 0xFFA1A1A6 : 0xFF6E6E73;
                    if (header != null) header.applyColors(d, cCol);
                    syncDownloadHeaderLayout(activity, root, tb, header, rv, d, cCol, tp, ts);
                }
            };
            tb.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                    syncRun.run();
                }
            });
            View sv = tb.findViewById(ID_SEARCH_VIEW);
            if (sv != null) {
                sv.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                        syncRun.run();
                    }
                });
            }
            if (header != null) {
                header.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                        if ((b - t) != (ob - ot)) syncRun.run();
                    }
                });
            }
        }

        // Capture any top-level or nested storage summary view anywhere in root
        View summary = root.findViewById(ID_DOWNLOAD_STORAGE_SUMMARY);
        if (summary instanceof TextView) {
            watchStorageSummaryText((TextView) summary, header, new Runnable() {
                @Override public void run() {
                    syncDownloadHeaderLayout(activity, root, tb, header, rv, dark, canvasCol, textPrimary, textSecondary);
                }
            });
            collapseStockDownloadHeaderItem(summary);
            if (summary.getParent() instanceof View && ((View) summary.getParent()).getId() == 0x7f010319) {
                View p = (View) summary.getParent();
                p.setPadding(0, 0, 0, 0);
                collapseStockDownloadHeaderItem(p);
                if (p.getParent() instanceof View && ((View) p.getParent()).getParent() == rv) {
                    collapseStockDownloadHeaderItem((View) p.getParent());
                }
            }
        }

        // 4. RecyclerView transparent canvas (root already paints canvasCol so RV never covers header!),
        //    smooth scroll title fade, collapse duplicate storage/divider rows, 17dp rounded thumbs
        if (rv instanceof ViewGroup) {
            rv.setBackgroundColor(Color.TRANSPARENT);
            if (rv.getParent() instanceof View && rv.getParent() != root) {
                ((View) rv.getParent()).setBackgroundColor(Color.TRANSPARENT);
            }
            final ViewGroup rvg = (ViewGroup) rv;
            rvg.setClipToPadding(false);
            if (Build.VERSION.SDK_INT >= 23 && header != null) {
                rv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                    @Override
                    public void onScrollChange(View v, int sx, int sy, int osx, int osy) {
                        header.updateScrollOffset(readRecyclerScrollY(v));
                    }
                });
            }
            rvg.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, final View child) {
                    styleDownloadHomeChild(activity, child, header, root, tb, rv, dark, canvasCol, cardCol, textPrimary, textSecondary, hairline);
                    child.post(new Runnable() {
                        @Override
                        public void run() {
                            styleDownloadHomeChild(activity, child, header, root, tb, rv, dark, canvasCol, cardCol, textPrimary, textSecondary, hairline);
                        }
                    });
                }
                @Override public void onChildViewRemoved(View parent, View child) {}
            });
            for (int i = 0; i < rvg.getChildCount(); i++) {
                styleDownloadHomeChild(activity, rvg.getChildAt(i), header, root, tb, rv, dark, canvasCol, cardCol, textPrimary, textSecondary, hairline);
            }
        }

        // 5. Bring COUI header above RecyclerView and sync exact layout immediately
        if (header != null) {
            header.bringToFront();
            syncDownloadHeaderLayout(activity, root, tb, header, rv, dark, canvasCol, textPrimary, textSecondary);
        }
    }

    private static void collapseStockDownloadHeaderItem(View v) {
        if (v == null) return;
        v.setVisibility(View.GONE);
        v.setPadding(0, 0, 0, 0);
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null && lp.height != 0) {
            lp.height = 0;
            v.setLayoutParams(lp);
        }
    }

    private static void styleDownloadToolbarTitleAndMenu(Context ctx, ViewGroup tb, int fgColor) {
        for (int i = 0; i < tb.getChildCount(); i++) {
            View c = tb.getChildAt(i);
            if (c instanceof TextView) {
                TextView tv = (TextView) c;
                tv.setTextColor(fgColor);
                CharSequence txt = tv.getText();
                if (txt != null && "Downloads".equalsIgnoreCase(txt.toString().trim())) {
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
                    tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                }
            }
        }
        // Replace Material toolbar MenuItems (Settings, Search, Close) with crisp Microsoft Fluent Icons
        // R8-safe: look up Toolbar.getMenu() by zero-arg return type assignable to android.view.Menu (matches r()Lee9;)
        try {
            Menu menu = findToolbarMenu(tb);
            if (menu != null) {
                for (int i = 0; i < menu.size(); i++) {
                    MenuItem item = menu.getItem(i);
                    int id = item.getItemId();
                    if (id == ID_SETTINGS_MENU) {
                        item.setIcon(new FluentIcons.FluentDrawable(ctx, FluentIcons.SETTINGS, 22f, fgColor));
                    } else if (id == ID_SEARCH_MENU) {
                        item.setIcon(new FluentIcons.FluentDrawable(ctx, FluentIcons.SEARCH_REGULAR, 22f, fgColor));
                    } else if (id == ID_CLOSE_MENU) {
                        item.setIcon(new FluentIcons.FluentDrawable(ctx, FluentIcons.DISMISS, 22f, fgColor));
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "styleDownloadToolbarTitleAndMenu err", t);
        }
        // R8-safe navigation icon styling (matches androidx.appcompat.widget.Toolbar.s()/E(Drawable))
        try {
            Method mGetNav = findZeroArgMethodReturning(tb.getClass(), Drawable.class, "s", "getNavigationIcon");
            Method mSetNav = findSingleArgMethod(tb.getClass(), Drawable.class, "E", "setNavigationIcon");
            if (mGetNav != null && mSetNav != null && mGetNav.invoke(tb) != null) {
                mSetNav.invoke(tb, new FluentIcons.FluentDrawable(ctx, FluentIcons.BACK, 22f, fgColor));
            }
        } catch (Throwable ignored) {}
    }

    private static Menu findToolbarMenu(ViewGroup tb) {
        Class<?> cls = tb.getClass();
        while (cls != null && cls != ViewGroup.class && cls != Object.class) {
            for (Method m : cls.getDeclaredMethods()) {
                if (m.getParameterTypes().length == 0
                        && Menu.class.isAssignableFrom(m.getReturnType())) {
                    try {
                        m.setAccessible(true);
                        Object res = m.invoke(tb);
                        if (res instanceof Menu) return (Menu) res;
                    } catch (Throwable ignored) {}
                }
            }
            cls = cls.getSuperclass();
        }
        return null;
    }

    private static Method findZeroArgMethodReturning(Class<?> start, Class<?> retType, String... preferredNames) {
        for (String name : preferredNames) {
            Class<?> c = start;
            while (c != null && c != ViewGroup.class && c != Object.class) {
                try {
                    Method m = c.getDeclaredMethod(name);
                    if (m.getReturnType() == retType) {
                        m.setAccessible(true);
                        return m;
                    }
                } catch (NoSuchMethodException ignored) {}
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static Method findSingleArgMethod(Class<?> start, Class<?> paramType, String... preferredNames) {
        for (String name : preferredNames) {
            Class<?> c = start;
            while (c != null && c != ViewGroup.class && c != Object.class) {
                try {
                    Method m = c.getDeclaredMethod(name, paramType);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException ignored) {}
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static void styleDownloadHomeChild(Activity activity, View child,
                                               CouiDownloadsHeaderView header, View root, ViewGroup tb, View rv,
                                               boolean dark, int canvasCol, int cardCol,
                                               int textPrimary, int textSecondary, int hairline) {
        if (child == null) return;
        // Hide any stock header divider inside RV items (ZERO dividers anywhere in Downloads header!)
        View itemDiv = child.findViewById(ID_DOWNLOAD_HOME_DIVIDER);
        if (itemDiv != null) {
            collapseStockDownloadHeaderItem(itemDiv);
        }
        // Mirror stock storage summary ("Using xx MB of xxx GB") into our COUI expanded header & collapse duplicate row!
        View storView = (child.getId() == ID_DOWNLOAD_STORAGE_SUMMARY) ? child : child.findViewById(ID_DOWNLOAD_STORAGE_SUMMARY);
        if (storView instanceof TextView) {
            if (header != null) {
                watchStorageSummaryText((TextView) storView, header, new Runnable() {
                    @Override public void run() {
                        syncDownloadHeaderLayout(activity, root, tb, header, rv, dark, canvasCol, textPrimary, textSecondary);
                    }
                });
                syncDownloadHeaderLayout(activity, root, tb, header, rv, dark, canvasCol, textPrimary, textSecondary);
            }
            collapseStockDownloadHeaderItem(child);
            return;
        }
        // Collapse empty res/N7.xml content_container wrapper (id=0x7f010319) so no stray 16dp gap sits above date header
        View contWrap = child.findViewById(0x7f010319);
        if (contWrap != null && child.findViewById(ID_THUMBNAIL) == null) {
            TextView tvInWrap = findTextContaining(contWrap, "Using ");
            if (tvInWrap != null && header != null) {
                watchStorageSummaryText(tvInWrap, header, new Runnable() {
                    @Override public void run() {
                        syncDownloadHeaderLayout(activity, root, tb, header, rv, dark, canvasCol, textPrimary, textSecondary);
                    }
                });
            }
            contWrap.setPadding(0, 0, 0, 0);
            collapseStockDownloadHeaderItem(contWrap);
            collapseStockDownloadHeaderItem(child);
            return;
        }
        // Collapse standalone 1dp divider items if present
        ViewGroup.LayoutParams clp = child.getLayoutParams();
        if (child.getId() == ID_DOWNLOAD_HOME_DIVIDER
                || ((child.getClass() == View.class || child instanceof ImageView)
                    && child.findViewById(ID_THUMBNAIL) == null
                    && ((child.getHeight() > 0 && child.getHeight() <= dp(activity, 2))
                        || (clp != null && clp.height > 0 && clp.height <= dp(activity, 2))))) {
            collapseStockDownloadHeaderItem(child);
            return;
        }

        // Look for thumbnail ImageView (0x7f010d94) or large image tile inside DownloadHome RecyclerView
        View thumb = child.findViewById(ID_THUMBNAIL);
        if (thumb != null) {
            applyRoundedThumbnail(activity, thumb, 17f, hairline);
            // If this is a pure image grid tile (thumbnail fills most of the item), round the item container too!
            if (child.getWidth() > 0 && thumb.getWidth() >= child.getWidth() * 0.7f) {
                applyRoundedThumbnail(activity, child, 17f, hairline);
            } else if (child instanceof ViewGroup && !(child instanceof TextView)) {
                // Standard file/list download row: clean COUI rounded card surface
                child.setBackground(makeCouiCard(activity, cardCol, 18f, hairline));
            }
        } else {
            // Storage summary / date section header ("Using 7.49 MB...", "Yesterday - Dec 13, 2026")
            if (child instanceof TextView) {
                TextView tv = (TextView) child;
                String s = tv.getText() != null ? tv.getText().toString() : "";
                if (s.startsWith("Using ") && header != null) {
                    header.setStorageSummaryText(s);
                    collapseStockDownloadHeaderItem(child);
                    syncDownloadHeaderLayout(activity, root, tb, header, rv, dark, canvasCol, textPrimary, textSecondary);
                    return;
                }
                tv.setTextColor(textPrimary);
                child.setBackgroundColor(canvasCol);
            } else if (child instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) child;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View sub = vg.getChildAt(i);
                    if (sub.getId() == ID_DOWNLOAD_HOME_DIVIDER) {
                        collapseStockDownloadHeaderItem(sub);
                    } else if (sub.getId() == ID_THUMBNAIL || sub.getClass().getName().contains("AsyncImageView")) {
                        applyRoundedThumbnail(activity, sub, 17f, hairline);
                    } else if (sub instanceof TextView) {
                        String s = ((TextView) sub).getText() != null ? ((TextView) sub).getText().toString() : "";
                        if (s.startsWith("Using ") && header != null) {
                            header.setStorageSummaryText(s);
                            collapseStockDownloadHeaderItem(sub);
                            syncDownloadHeaderLayout(activity, root, tb, header, rv, dark, canvasCol, textPrimary, textSecondary);
                        } else {
                            ((TextView) sub).setTextColor(textPrimary);
                        }
                    }
                }
            }
        }
    }

    private static void applyRoundedThumbnail(final Context ctx, View v, final float radiusDp, int hairlineColor) {
        if (v == null) return;
        final float rPx = dpF(ctx, radiusDp);
        if (!TAG_ROUNDED_THUMB.equals(v.getTag(ID_THUMBNAIL))) {
            v.setTag(ID_THUMBNAIL, TAG_ROUNDED_THUMB);
            v.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int w = view.getWidth();
                    int h = view.getHeight();
                    if (w > 0 && h > 0) {
                        outline.setRoundRect(0, 0, w, h, rPx);
                    }
                }
            });
            v.setClipToOutline(true);
        }
        GradientDrawable border = new GradientDrawable();
        border.setShape(GradientDrawable.RECTANGLE);
        border.setCornerRadius(rPx);
        border.setColor(Color.TRANSPARENT);
        border.setStroke(Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.75f)), hairlineColor);
        v.setForeground(border);
    }

    // =========================================================================
    // SECTION 5.2b — "Refresh link" Action + Resume-Support Probe (ab-download-manager style)
    // =========================================================================

    /**
     * Hooked at end of Lula;->u(PropertyModel, Lan8)V.
     * Caches the bound OfflineItem for this ViewHolder and rounds its AsyncImageView thumbnail.
     */
    public static void onDownloadItemBound(Object holder, Object listItem) {
        if (holder == null) return;
        try {
            if (listItem != null) {
                Field fe = findFieldHierarchy(listItem.getClass(), "e");
                if (fe != null) {
                    Object offlineItem = fe.get(listItem);
                    if (offlineItem != null) {
                        synchronized (HOLDER_TO_OFFLINE_ITEM) {
                            HOLDER_TO_OFFLINE_ITEM.put(holder, offlineItem);
                        }
                    }
                }
            }
            Field fn = findFieldHierarchy(holder.getClass(), "N");
            Object thumbObj = (fn != null) ? fn.get(holder) : null;
            if (thumbObj instanceof View) {
                View tv = (View) thumbObj;
                Context ctx = tv.getContext();
                boolean dark = isDark(ctx);
                applyRoundedThumbnail(ctx, tv, 17f, CouiThemeBridge.getHairlineBorderColor(dark));
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Hooked in Lula;->b()Lgn8 right before Ldx1;->a(Context, Laz8, Lfn8).
     * Appends a "Refresh link" ListItem cleanly to the Download item 3-dot overflow menu.
     */
    public static void appendRefreshLinkMenuItem(Object holder, Object modelList) {
        if (holder == null || modelList == null) return;
        try {
            ClassLoader cl = holder.getClass().getClassLoader();
            Class<?> bn8Cls = Class.forName("bn8", false, cl);
            Object builder = bn8Cls.getDeclaredConstructor().newInstance();
            Field fs = bn8Cls.getDeclaredField("s"); // CharSequence title
            fs.setAccessible(true);
            fs.set(builder, LABEL_REFRESH_LINK);
            Field fb = bn8Cls.getDeclaredField("b"); // int menuId
            fb.setAccessible(true);
            fb.set(builder, REFRESH_LINK_MENU_ID);
            Field ff = bn8Cls.getDeclaredField("f"); // boolean enabled
            ff.setAccessible(true);
            ff.setBoolean(builder, true);
            Method ma = bn8Cls.getDeclaredMethod("a");
            ma.setAccessible(true);
            Object listItem = ma.invoke(builder);
            Method mg = modelList.getClass().getMethod("G", Object.class);
            mg.invoke(modelList, listItem);
        } catch (Throwable t) {
            Log.w(TAG, "appendRefreshLinkMenuItem failed", t);
        }
    }

    /**
     * Hooked at entry of Lnla;->a(View, PropertyModel)V.
     * Returns true if the user tapped "Refresh link" (consuming the click and opening our COUI dialog).
     */
    public static boolean onDownloadMenuItemClick(Object holder, View anchor, Object propertyModel) {
        if (holder == null || propertyModel == null) return false;
        try {
            ClassLoader cl = propertyModel.getClass().getClassLoader();
            Class<?> sn8Cls = Class.forName("sn8", false, cl);
            // Check string title key (Lsn8;->b)
            Field fb = sn8Cls.getDeclaredField("b");
            fb.setAccessible(true);
            Object titleKey = fb.get(null);
            Object titleVal = null;
            for (Method m : propertyModel.getClass().getMethods()) {
                if (m.getParameterTypes().length == 1
                        && m.getReturnType() == Object.class
                        && m.getParameterTypes()[0].isAssignableFrom(titleKey.getClass())) {
                    try {
                        titleVal = m.invoke(propertyModel, titleKey);
                        if (titleVal != null) break;
                    } catch (Throwable ignored) {}
                }
            }
            if (!LABEL_REFRESH_LINK.equals(titleVal != null ? titleVal.toString() : null)) {
                return false;
            }
            Context ctx = (anchor != null) ? anchor.getContext() : null;
            if (ctx == null) {
                Field fo = findFieldHierarchy(holder.getClass(), "O");
                Object btn = (fo != null) ? fo.get(holder) : null;
                if (btn instanceof View) ctx = ((View) btn).getContext();
            }
            if (ctx == null) return true;
            Object offlineItem;
            synchronized (HOLDER_TO_OFFLINE_ITEM) {
                offlineItem = HOLDER_TO_OFFLINE_ITEM.get(holder);
            }
            showRefreshLinkDialog(ctx, offlineItem);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "onDownloadMenuItemClick err", t);
            return false;
        }
    }

    private static final class ProbeResult {
        int statusCode;
        boolean resumeSupported;
        long totalBytes = -1L;
        String acceptRanges;
        String etag;
        String finalUrl;
        String fileName;
        String error;
    }

    private static ProbeResult probeUrlResumeSupport(String rawUrl) {
        ProbeResult res = new ProbeResult();
        res.finalUrl = rawUrl;
        HttpURLConnection conn = null;
        try {
            String current = rawUrl;
            for (int hop = 0; hop < 5; hop++) {
                URL u = new URL(current);
                conn = (HttpURLConnection) u.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(9000);
                conn.setReadTimeout(9000);
                conn.setRequestMethod("GET");
                conn.setRequestProperty("Range", "bytes=0-0");
                conn.setRequestProperty("Accept-Encoding", "identity");
                conn.setRequestProperty("User-Agent",
                        "Mozilla/5.0 (Linux; Android 17) AppleWebKit/537.36 Chrome/159.0.0.0 Mobile Safari/537.36");
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    conn = null;
                    if (loc == null || loc.isEmpty()) {
                        res.statusCode = code;
                        res.error = "Empty redirect";
                        return res;
                    }
                    current = new URL(u, loc).toString();
                    res.finalUrl = current;
                    continue;
                }
                res.statusCode = code;
                res.acceptRanges = conn.getHeaderField("Accept-Ranges");
                res.etag = conn.getHeaderField("ETag");
                String contentRange = conn.getHeaderField("Content-Range");
                String clHeader = conn.getHeaderField("Content-Length");
                String cd = conn.getHeaderField("Content-Disposition");
                if (cd != null) {
                    int idx = cd.toLowerCase(Locale.US).indexOf("filename=");
                    if (idx >= 0) {
                        String fn = cd.substring(idx + 9).trim().replace("\"", "");
                        int semi = fn.indexOf(';');
                        if (semi > 0) fn = fn.substring(0, semi).trim();
                        if (!fn.isEmpty()) res.fileName = fn;
                    }
                }
                // ab-download-manager RangeHeaderExtractor logic: parse "bytes 0-0/<fullSize>"
                long parsedTotal = -1L;
                if (contentRange != null) {
                    String clean = contentRange.trim();
                    if (clean.toLowerCase(Locale.US).startsWith("bytes ")) {
                        clean = clean.substring(6).trim();
                    }
                    int slash = clean.indexOf('/');
                    if (slash > 0 && slash + 1 < clean.length()) {
                        String szStr = clean.substring(slash + 1).trim();
                        if (!"*".equals(szStr)) {
                            try { parsedTotal = Long.parseLong(szStr); } catch (NumberFormatException ignored) {}
                        }
                    }
                }
                if (parsedTotal < 0L && clHeader != null) {
                    try { parsedTotal = Long.parseLong(clHeader.trim()); } catch (NumberFormatException ignored) {}
                }
                res.totalBytes = parsedTotal;
                boolean is206 = (code == 206);
                boolean hasAcceptBytes = res.acceptRanges != null
                        && res.acceptRanges.toLowerCase(Locale.US).contains("bytes");
                res.resumeSupported = (is206 && parsedTotal > 0L)
                        || (code == 200 && hasAcceptBytes && parsedTotal > 0L);
                if (code < 200 || code >= 400) {
                    res.error = "HTTP " + code;
                }
                return res;
            }
            res.error = "Too many redirects";
        } catch (Throwable t) {
            res.error = (t.getMessage() != null && !t.getMessage().isEmpty())
                    ? t.getMessage() : t.getClass().getSimpleName();
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
        return res;
    }

    /** Opens an authentic COUI ColorOS 17 "Refresh link" modal dialog with live resume-support probing. */
    public static void showRefreshLinkDialog(final Context ctx, Object offlineItem) {
        final boolean dark = isDark(ctx);
        final int cardBg = dark ? 0xE81E1E22 : 0xEBFFFFFF;
        final int textPrimary = dark ? 0xF5FFFFFF : 0xFF141414;
        final int textSecondary = dark ? 0xFFA1A1A6 : 0xFF6E6E73;
        final int hairline = CouiThemeBridge.getHairlineBorderColor(dark);

        String itemTitle = "Download";
        String initialUrl = "";
        long existingTotal = -1L;
        if (offlineItem != null) {
            itemTitle = readStringField(offlineItem, "s", itemTitle);
            initialUrl = extractGurlSpec(offlineItem, "J");
            if (initialUrl.isEmpty()) initialUrl = extractGurlSpec(offlineItem, "K");
            existingTotal = readLongField(offlineItem, "B", -1L);
        }
        final String finalTitle = itemTitle;
        final long origBytes = existingTotal;

        final Dialog dlg = new Dialog(ctx);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(dark ? 0.56f : 0.34f);
            if (Build.VERSION.SDK_INT >= 31) {
                try { w.setBackgroundBlurRadius(dp(ctx, 28)); } catch (Throwable ignored) {}
            }
        }

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(ctx, 20), dp(ctx, 20), dp(ctx, 20), dp(ctx, 18));
        applyFrostedDialogBackground(ctx, card, 27f, cardBg, hairline);

        // Header row with Fluent ARROW_SYNC icon + title
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        ImageView hdrIcon = new ImageView(ctx);
        hdrIcon.setImageDrawable(new FluentIcons.FluentDrawable(ctx, FluentIcons.ARROW_SYNC, 22f, textPrimary));
        LinearLayout.LayoutParams hiLp = new LinearLayout.LayoutParams(dp(ctx, 22), dp(ctx, 22));
        hiLp.setMarginEnd(dp(ctx, 10));
        hdr.addView(hdrIcon, hiLp);
        TextView titleTv = new TextView(ctx);
        titleTv.setText("Refresh link");
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(textPrimary);
        hdr.addView(titleTv);
        card.addView(hdr);

        TextView subTv = new TextView(ctx);
        subTv.setText(finalTitle + (origBytes > 0 ? "  •  " + formatBytes(origBytes) : ""));
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        subTv.setTextColor(textSecondary);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(ctx, 6);
        card.addView(subTv, subLp);

        // COUI rounded URL input field + Paste pill
        LinearLayout urlRow = new LinearLayout(ctx);
        urlRow.setOrientation(LinearLayout.HORIZONTAL);
        urlRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams urLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        urLp.topMargin = dp(ctx, 14);

        final EditText urlInput = new EditText(ctx);
        urlInput.setText(initialUrl);
        urlInput.setHint("Paste fresh download URL (https://...)");
        urlInput.setTextColor(textPrimary);
        urlInput.setHintTextColor(textSecondary);
        urlInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        urlInput.setSingleLine(true);
        urlInput.setPadding(dp(ctx, 14), dp(ctx, 11), dp(ctx, 14), dp(ctx, 11));
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setCornerRadius(dpF(ctx, 14f));
        inputBg.setColor(dark ? 0xFF2C2C30 : 0xFFF0F1F3);
        inputBg.setStroke(1, hairline);
        urlInput.setBackground(inputBg);
        LinearLayout.LayoutParams inpLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        urlRow.addView(urlInput, inpLp);

        TextView pasteBtn = new TextView(ctx);
        pasteBtn.setText("Paste");
        pasteBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        pasteBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pasteBtn.setTextColor(textPrimary);
        pasteBtn.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        GradientDrawable pBg = new GradientDrawable();
        pBg.setCornerRadius(dpF(ctx, 999f));
        pBg.setColor(dark ? 0xFF2C2C30 : 0xFFE8E9EC);
        pasteBtn.setBackground(pBg);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.setMarginStart(dp(ctx, 8));
        pasteBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip()) {
                    ClipData clip = cm.getPrimaryClip();
                    if (clip != null && clip.getItemCount() > 0) {
                        CharSequence txt = clip.getItemAt(0).coerceToText(ctx);
                        if (txt != null) {
                            urlInput.setText(txt.toString().trim());
                            urlInput.setSelection(urlInput.getText().length());
                        }
                    }
                }
            }
        });
        urlRow.addView(pasteBtn, pLp);
        card.addView(urlRow, urLp);

        // COUI Resume-Support Status Row: [Status Badge] + compact [↻] Re-check icon button
        LinearLayout statusRow = new LinearLayout(ctx);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = dp(ctx, 12);

        final TextView badgeTv = new TextView(ctx);
        badgeTv.setText("Probing HTTP Range / resume support...");
        badgeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        badgeTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        badgeTv.setTextColor(textSecondary);
        badgeTv.setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dpF(ctx, 12f));
        badgeBg.setColor(dark ? 0xFF262629 : 0xFFF4F5F7);
        badgeTv.setBackground(badgeBg);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        statusRow.addView(badgeTv, bLp);

        final ImageView probeBtn = new ImageView(ctx);
        probeBtn.setContentDescription("Check link");
        probeBtn.setScaleType(ImageView.ScaleType.CENTER);
        probeBtn.setImageDrawable(new FluentIcons.FluentDrawable(ctx, FluentIcons.ARROW_SYNC, 18f, textPrimary));
        GradientDrawable rBg = new GradientDrawable();
        rBg.setShape(GradientDrawable.OVAL);
        rBg.setColor(dark ? 0xFF2C2C30 : 0xFFE8E9EC);
        probeBtn.setBackground(rBg);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(dp(ctx, 36), dp(ctx, 36));
        prLp.setMarginStart(dp(ctx, 8));
        statusRow.addView(probeBtn, prLp);
        card.addView(statusRow, srLp);

        // Action Buttons Row: 2 equal-width COUI capsule buttons [✕ Cancel] [↓ Resume / Restart]
        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(ctx, 18);

        final TextView cancelBtn = makeCouiCapsuleButton(ctx, "Cancel", FluentIcons.DISMISS, false, dark);
        final TextView startBtn = makeCouiCapsuleButton(ctx, "Download", FluentIcons.ARROW_DOWNLOAD, true, dark);

        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMarginEnd(dp(ctx, 10));
        btnRow.addView(cancelBtn, cLp);

        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnRow.addView(startBtn, sLp);
        card.addView(btnRow, brLp);

        final ProbeResult[] lastProbe = new ProbeResult[1];
        final Runnable runProbe = new Runnable() {
            @Override
            public void run() {
                final String targetUrl = urlInput.getText().toString().trim();
                if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) {
                    styleStatusBadge(ctx, badgeTv, "Enter a valid http:// or https:// URL", 0xFFD93025, dark);
                    return;
                }
                styleStatusBadge(ctx, badgeTv, "Probing Range: bytes=0-0 ...", textSecondary, dark);
                PROBE_EXEC.execute(new Runnable() {
                    @Override
                    public void run() {
                        final ProbeResult pr = probeUrlResumeSupport(targetUrl);
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                if (!dlg.isShowing()) return;
                                lastProbe[0] = pr;
                                if (pr.error != null) {
                                    styleStatusBadge(ctx, badgeTv, "Link check failed: " + pr.error, 0xFFD93025, dark);
                                    startBtn.setText("Retry");
                                } else if (pr.resumeSupported) {
                                    String sz = pr.totalBytes > 0 ? (" • " + formatBytes(pr.totalBytes)) : "";
                                    String sizeNote = (origBytes > 0 && pr.totalBytes > 0 && origBytes != pr.totalBytes)
                                            ? " (size changed — restart)" : "";
                                    if (!sizeNote.isEmpty()) {
                                        styleStatusBadge(ctx, badgeTv, "Restart required" + sz + sizeNote, 0xFFD97706, dark);
                                        startBtn.setText("Restart");
                                    } else {
                                        styleStatusBadge(ctx, badgeTv, "Resume supported (HTTP " + pr.statusCode + ")" + sz, 0xFF15803D, dark);
                                        startBtn.setText("Resume");
                                    }
                                } else {
                                    String sz = pr.totalBytes > 0 ? (" • " + formatBytes(pr.totalBytes)) : "";
                                    styleStatusBadge(ctx, badgeTv, "Restart required (HTTP " + pr.statusCode + ", no byte-range)" + sz, 0xFFD97706, dark);
                                    startBtn.setText("Restart");
                                }
                            }
                        });
                    }
                });
            }
        };

        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dlg.dismiss(); }
        });
        probeBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runProbe.run(); }
        });
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String u = urlInput.getText().toString().trim();
                if (lastProbe[0] != null && lastProbe[0].finalUrl != null && !lastProbe[0].finalUrl.isEmpty()) {
                    u = lastProbe[0].finalUrl;
                }
                if (!u.startsWith("http://") && !u.startsWith("https://")) {
                    Toast.makeText(ctx, "Enter a valid URL", Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
                    String fname = (lastProbe[0] != null && lastProbe[0].fileName != null)
                            ? lastProbe[0].fileName : finalTitle;
                    if (fname == null || fname.trim().isEmpty()) fname = "download.bin";
                    DownloadManager.Request req = new DownloadManager.Request(Uri.parse(u));
                    req.setTitle(fname);
                    req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fname);
                    if (dm != null) {
                        dm.enqueue(req);
                        Toast.makeText(ctx, "Downloading " + fname, Toast.LENGTH_SHORT).show();
                    }
                    dlg.dismiss();
                } catch (Throwable t) {
                    // Fallback: open fresh URL in OBreeze Browser directly
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                        intent.setPackage(ctx.getPackageName());
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        ctx.startActivity(intent);
                        dlg.dismiss();
                    } catch (Throwable t2) {
                        Toast.makeText(ctx, "Failed: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });

        dlg.setContentView(card);
        dlg.show();
        if (w != null) {
            DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
            w.setLayout(Math.round(dm.widthPixels * 0.86f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        // Auto-probe immediately if pre-filled with a valid http(s) URL (single non-blocking request)
        if (initialUrl.startsWith("http://") || initialUrl.startsWith("https://")) {
            runProbe.run();
        }
    }

    private static void styleStatusBadge(Context ctx, TextView tv, String msg, int fgCol, boolean dark) {
        tv.setText(msg);
        tv.setTextColor(fgCol);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dpF(ctx, 12f));
        int tint = Color.argb(dark ? 44 : 26, Color.red(fgCol), Color.green(fgCol), Color.blue(fgCol));
        bg.setColor(tint);
        bg.setStroke(1, Color.argb(dark ? 70 : 45, Color.red(fgCol), Color.green(fgCol), Color.blue(fgCol)));
        tv.setBackground(bg);
    }

    // =========================================================================
    // SECTION 5.4 — "Choose where to download" Compact Frosted COUI Dialog
    // =========================================================================

    /**
     * Hooked from DownloadLocationCustomView.onFinishInflate().
     * Enhances the enclosing ModalDialogView when attached:
     *  - Compact COUI proportions (+~20% horizontal screen margin)
     *  - 27dp frosted COUI surface + BackgroundBlurDrawable + 1px hairline border
     *  - Strips Chrome blue accent from Download & Cancel; renders both as clean COUI capsules
     *    with crisp Microsoft Fluent ARROW_DOWNLOAD & DISMISS icons!
     */
    public static void attachToDownloadLocationView(final View customView) {
        if (customView == null) return;
        customView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                v.post(new Runnable() {
                    @Override
                    public void run() {
                        styleDownloadLocationDialog(customView);
                    }
                });
            }
            @Override public void onViewDetachedFromWindow(View v) {}
        });
    }

    private static void styleDownloadLocationDialog(View customView) {
        try {
            final Context ctx = customView.getContext();
            final boolean dark = isDark(ctx);
            final int textPrimary = dark ? 0xF5FFFFFF : 0xFF141414;
            final int textSecondary = dark ? 0xFFA1A1A6 : 0xFF6E6E73;
            final int hairline = CouiThemeBridge.getHairlineBorderColor(dark);
            final int accent = CouiThemeBridge.getControlAccentColor(ctx, dark);
            final int frostedSurface = dark ? 0xE61E1E22 : 0xEBFFFFFF;

            // Walk up to ModalDialogView (0x7f0107f9) and dialog root
            View modalRoot = customView;
            View cur = customView;
            for (int depth = 0; depth < 10 && cur != null; depth++) {
                if (cur.getId() == ID_MODAL_DIALOG_VIEW
                        || cur.getClass().getName().contains("ModalDialogView")) {
                    modalRoot = cur;
                    break;
                }
                ViewParent p = cur.getParent();
                cur = (p instanceof View) ? (View) p : null;
            }

            // 1. Narrower COUI proportions (~82% of screen width!) + clear ALL outer Dialog/DecorView white wrappers!
            DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
            int targetWidth = Math.round(dm.widthPixels * 0.82f);
            ViewGroup.LayoutParams mlp = modalRoot.getLayoutParams();
            if (mlp != null) {
                mlp.width = targetWidth;
                if (mlp instanceof ViewGroup.MarginLayoutParams) {
                    int sideMargin = Math.max(dp(ctx, 28), (dm.widthPixels - targetWidth) / 2);
                    ((ViewGroup.MarginLayoutParams) mlp).leftMargin = sideMargin;
                    ((ViewGroup.MarginLayoutParams) mlp).rightMargin = sideMargin;
                }
                if (mlp instanceof FrameLayout.LayoutParams) {
                    ((FrameLayout.LayoutParams) mlp).gravity = Gravity.CENTER;
                }
                modalRoot.setLayoutParams(mlp);
            }
            // Strip opaque stock Dialog frame backgrounds from EVERY ancestor up to DecorView!
            ViewParent anc = modalRoot.getParent();
            for (int depth = 0; depth < 12 && anc instanceof View; depth++) {
                View av = (View) anc;
                av.setBackground(null);
                av.setBackgroundColor(Color.TRANSPARENT);
                av.setElevation(0f);
                anc = av.getParent();
            }
            // Also constrain Dialog Window width & transparent background if hosted in a Dialog window
            View rootView = modalRoot.getRootView();
            if (rootView != null) {
                rootView.setBackground(null);
                rootView.setBackgroundColor(Color.TRANSPARENT);
                if (rootView.getLayoutParams() instanceof WindowManager.LayoutParams) {
                    WindowManager.LayoutParams wlp = (WindowManager.LayoutParams) rootView.getLayoutParams();
                    wlp.width = targetWidth;
                    wlp.gravity = Gravity.CENTER;
                    if (Build.VERSION.SDK_INT >= 31) {
                        wlp.setBlurBehindRadius(dp(ctx, 20));
                    }
                    try {
                        WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
                        if (wm != null) wm.updateViewLayout(rootView, wlp);
                    } catch (Throwable ignored) {}
                }
            }

            // 2. 27dp Frosted COUI Card Surface + BackgroundBlurDrawable + 1px hairline border
            applyFrostedDialogBackground(ctx, modalRoot, 27f, frostedSurface, hairline);
            modalRoot.setPadding(dp(ctx, 2), dp(ctx, 4), dp(ctx, 2), dp(ctx, 8));
            modalRoot.setElevation(0f);

            // 3. Restyle inputs, icons, checkbox in clean COUI neutral tones
            styleLocationFields(ctx, modalRoot, dark, textPrimary, textSecondary, hairline, accent);

            // 4. Strip Chrome blue from Download & Cancel buttons + style as COUI capsules with Fluent Icons!
            View posView = modalRoot.findViewById(ID_POSITIVE_BUTTON);
            View negView = modalRoot.findViewById(ID_NEGATIVE_BUTTON);
            if (posView instanceof TextView) {
                styleDialogActionButton(ctx, (TextView) posView, FluentIcons.ARROW_DOWNLOAD, true, dark);
            }
            if (negView instanceof TextView) {
                styleDialogActionButton(ctx, (TextView) negView, FluentIcons.DISMISS, false, dark);
            }
            View btnBar = modalRoot.findViewById(ID_BUTTON_BAR);
            if (btnBar instanceof ViewGroup) {
                btnBar.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 16), dp(ctx, 12));
                if (negView != null && negView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) negView.getLayoutParams()).setMarginEnd(dp(ctx, 10));
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "styleDownloadLocationDialog err", t);
        }
    }

    private static void styleDialogActionButton(Context ctx, TextView btn, int iconId, boolean primary, boolean dark) {
        int bgCol = primary
                ? (dark ? 0xFFFFFFFF : 0xFF141414)
                : (dark ? 0xFF2C2C30 : 0xFFE8E9EC);
        int fgCol = primary
                ? (dark ? 0xFF141414 : 0xFFFFFFFF)
                : (dark ? 0xF2FFFFFF : 0xFF141414);
        btn.setBackgroundTintList(null);
        GradientDrawable pill = new GradientDrawable();
        pill.setShape(GradientDrawable.RECTANGLE);
        pill.setCornerRadius(dpF(ctx, 999f));
        pill.setColor(bgCol);
        btn.setBackground(pill);
        btn.setTextColor(fgCol);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setMaxLines(1);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 18), dp(ctx, 10));
        btn.setMinHeight(dp(ctx, 40));
        btn.setMinWidth(0);
        btn.setGravity(Gravity.CENTER);
        FluentIcons.FluentDrawable ic = new FluentIcons.FluentDrawable(ctx, iconId, 17f, fgCol);
        ic.setBounds(0, 0, dp(ctx, 17), dp(ctx, 17));
        btn.setCompoundDrawablesRelative(ic, null, null, null);
        btn.setCompoundDrawablePadding(dp(ctx, 7));
    }

    private static void styleLocationFields(Context ctx, View v, boolean dark,
                                            int primary, int secondary, int hairline, int accent) {
        if (v == null || v.getId() == ID_POSITIVE_BUTTON || v.getId() == ID_NEGATIVE_BUTTON) return;
        if (v instanceof CheckBox) {
            CheckBox cb = (CheckBox) v;
            cb.setTextColor(secondary);
            int[][] states = new int[][]{{android.R.attr.state_checked}, {}};
            int[] cols = new int[]{accent, secondary};
            cb.setButtonTintList(new ColorStateList(states, cols));
        } else if (v instanceof EditText) {
            EditText et = (EditText) v;
            et.setTextColor(primary);
            et.setHintTextColor(secondary);
            et.setBackgroundTintList(ColorStateList.valueOf(dark ? 0x55FFFFFF : 0x33000000));
        } else if (v instanceof TextView) {
            TextView tv = (TextView) v;
            float sp = tv.getTextSize() / ctx.getResources().getDisplayMetrics().scaledDensity;
            tv.setTextColor(sp >= 17f ? primary : secondary);
            if (sp >= 18f) {
                tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            }
        } else if (v instanceof ImageView) {
            ((ImageView) v).setImageTintList(ColorStateList.valueOf(primary));
        } else if (v instanceof Spinner) {
            ((Spinner) v).setBackgroundTintList(ColorStateList.valueOf(dark ? 0x55FFFFFF : 0x33000000));
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                styleLocationFields(ctx, vg.getChildAt(i), dark, primary, secondary, hairline, accent);
            }
        }
    }

    // =========================================================================
    // Shared COUI Helpers
    // =========================================================================

    private static void applyFrostedDialogBackground(final Context ctx, View target,
                                                     final float cornerDp, int tintColor, int hairlineColor) {
        final float rPx = dpF(ctx, cornerDp);
        target.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = view.getWidth();
                int h = view.getHeight();
                if (w > 0 && h > 0) outline.setRoundRect(0, 0, w, h, rPx);
            }
        });
        target.setClipToOutline(true);

        boolean blurAttached = false;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                View root = target.getRootView();
                Method mVri = View.class.getDeclaredMethod("getViewRootImpl");
                mVri.setAccessible(true);
                Object vri = mVri.invoke(root);
                if (vri != null) {
                    Method mCreate = vri.getClass().getMethod("createBackgroundBlurDrawable");
                    Object blurDr = mCreate.invoke(vri);
                    if (blurDr instanceof Drawable) {
                        Class<?> bcls = blurDr.getClass();
                        bcls.getMethod("setBlurRadius", int.class).invoke(blurDr, dp(ctx, 26));
                        bcls.getMethod("setCornerRadius", float.class).invoke(blurDr, rPx);
                        bcls.getMethod("setColor", int.class).invoke(blurDr, tintColor);
                        target.setBackground((Drawable) blurDr);
                        blurAttached = true;
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (!blurAttached) {
            target.setBackground(makeCouiCard(ctx, tintColor | 0xF5000000, cornerDp, hairlineColor));
        } else {
            GradientDrawable rim = new GradientDrawable();
            rim.setShape(GradientDrawable.RECTANGLE);
            rim.setCornerRadius(rPx);
            rim.setColor(Color.TRANSPARENT);
            rim.setStroke(Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.75f)), hairlineColor);
            target.setForeground(rim);
        }
    }

    private static TextView makeCouiCapsuleButton(Context ctx, String label, int iconId, boolean primary, boolean dark) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        styleDialogActionButton(ctx, tv, iconId, primary, dark);
        return tv;
    }

    private static GradientDrawable makeCouiCard(Context ctx, int fillCol, float cornerDp, int hairlineCol) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dpF(ctx, cornerDp));
        gd.setColor(fillCol);
        gd.setStroke(Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density * 0.75f)), hairlineCol);
        return gd;
    }

    private static ViewGroup findToolbarLike(View root) {
        if (root == null) return null;
        String cn = root.getClass().getName();
        if (root instanceof ViewGroup && (cn.endsWith("Toolbar") || cn.contains("Toolbar"))) {
            return (ViewGroup) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                ViewGroup hit = findToolbarLike(vg.getChildAt(i));
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static void styleToolbarTextAndIcons(ViewGroup toolbar, int fg) {
        for (int i = 0; i < toolbar.getChildCount(); i++) {
            View c = toolbar.getChildAt(i);
            if (TAG_TOP_CLOSE_ALL.equals(c.getTag())) continue;
            if (c instanceof TextView) {
                ((TextView) c).setTextColor(fg);
            } else if (c instanceof ImageView) {
                ((ImageView) c).setImageTintList(ColorStateList.valueOf(fg));
            } else if (c instanceof ViewGroup) {
                styleToolbarTextAndIcons((ViewGroup) c, fg);
            }
        }
    }

    private static TextView findTextContaining(View v, String needle) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.toString().contains(needle)) return (TextView) v;
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                TextView hit = findTextContaining(vg.getChildAt(i), needle);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static java.util.List<ImageView> findImageViews(View v) {
        java.util.ArrayList<ImageView> out = new java.util.ArrayList<ImageView>();
        collectImages(v, out);
        return out;
    }

    private static void collectImages(View v, java.util.List<ImageView> out) {
        if (v instanceof ImageView) {
            out.add((ImageView) v);
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectImages(vg.getChildAt(i), out);
            }
        }
    }

    private static int getStatusBarHeight(Context ctx, View v) {
        if (Build.VERSION.SDK_INT >= 30 && v != null) {
            WindowInsets wi = v.getRootWindowInsets();
            if (wi != null) {
                int top = wi.getInsets(WindowInsets.Type.statusBars()).top;
                if (top > 0) return top;
            }
        }
        int resId = ctx.getResources().getIdentifier("status_bar_height", "dimen", "android");
        int h = resId > 0 ? ctx.getResources().getDimensionPixelSize(resId) : 0;
        return h > 0 ? h : dp(ctx, 36);
    }

    private static boolean isDark(Context ctx) {
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int dp(Context ctx, float d) {
        return Math.round(d * ctx.getResources().getDisplayMetrics().density);
    }

    private static float dpF(Context ctx, float d) {
        return d * ctx.getResources().getDisplayMetrics().density;
    }

    private static Field findFieldHierarchy(Class<?> cls, String name) {
        while (cls != null && cls != Object.class) {
            try {
                Field f = cls.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                cls = cls.getSuperclass();
            }
        }
        return null;
    }

    private static String readStringField(Object obj, String fieldName, String def) {
        try {
            Field f = findFieldHierarchy(obj.getClass(), fieldName);
            Object v = (f != null) ? f.get(obj) : null;
            return (v instanceof String && !((String) v).isEmpty()) ? (String) v : def;
        } catch (Throwable ignored) { return def; }
    }

    private static long readLongField(Object obj, String fieldName, long def) {
        try {
            Field f = findFieldHierarchy(obj.getClass(), fieldName);
            return (f != null) ? f.getLong(obj) : def;
        } catch (Throwable ignored) { return def; }
    }

    private static String extractGurlSpec(Object offlineItem, String fieldName) {
        try {
            Field f = findFieldHierarchy(offlineItem.getClass(), fieldName);
            Object gurl = (f != null) ? f.get(offlineItem) : null;
            if (gurl == null) return "";
            // org.chromium.url.GURL stores spec in field 'a' or getSpec()
            try {
                Method m = gurl.getClass().getMethod("i");
                Object s = m.invoke(gurl);
                if (s instanceof String && ((String) s).startsWith("http")) return (String) s;
            } catch (Throwable ignored) {}
            for (Field gf : gurl.getClass().getDeclaredFields()) {
                if (gf.getType() == String.class) {
                    gf.setAccessible(true);
                    Object s = gf.get(gurl);
                    if (s instanceof String && ((String) s).startsWith("http")) return (String) s;
                }
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1048576L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        if (bytes < 1073741824L) return String.format(Locale.US, "%.2f MB", bytes / 1048576.0);
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0);
    }
}
