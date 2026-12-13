package org.chromium.chrome.browser.coui;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.DataSetObserver;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.view.animation.ScaleAnimation;
import android.view.animation.TranslateAnimation;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Native COUI ColorOS 17 Web / Image Long-Press Context Menu Enhancer.
 *
 * Replaces stock Chromium/Material long-press context menus with authentic ColorOS 17
 * COUIPopupListWindow styling (COUI-Kit spec):
 * - 26dp continuous rounded container on 100% neutral COUI surfaces (#FFFFFF Light / #242426 Dark)
 * - Ultra-thin 1px hairline border + LV4 soft diffuse shadow (zero Material You / Monet tint)
 * - Crisp 20dp Microsoft Fluent UI 24-regular vector icons on every menu action
 * - Rounded 12dp image header thumbnail + clean secondary typography
 * - Inset 1px COUI hairline group dividers + 14dp rounded row press highlights
 * - Smooth COUI-Kit spring open (0.84 -> 1.0 overshoot) & snappy dismiss (1.0 -> 0.88) motion
 */
public final class CouiContextMenuEnhancer {
    private static final String TAG = "OBreezeCtxMenu";

    // Chromium 159 context menu resource IDs
    private static final int ID_CTX_CARD_ROOT = 0x7f010321;
    private static final int ID_CTX_LIST_VIEW = 0x7f010324;

    // Header (res/xO.xml + res/Bj.xml)
    private static final int ID_HEADER_IMAGE = 0x7f0107b7;
    private static final int ID_HEADER_IMAGE_CONTAINER = 0x7f0107b8;
    private static final int ID_HEADER_CIRCLE_BG = 0x7f0102bb;
    private static final int ID_HEADER_TITLE = 0x7f0107b5;
    private static final int ID_HEADER_TITLE_AND_URL = 0x7f0107b9;
    private static final int ID_HEADER_URL = 0x7f0107bc;
    private static final int ID_HEADER_SECONDARY = 0x7f0107ba;
    private static final int ID_HEADER_TERTIARY = 0x7f0107bb;

    // Standard ListMenuItem (res/o-.xml)
    private static final int ID_LIST_ITEM_ICON = 0x7f0107c8;
    private static final int ID_LIST_ITEM_TEXT = 0x7f0107ce;
    private static final int ID_LIST_ITEM_SUBTITLE = 0x7f0107cc;
    private static final int ID_LIST_ITEM_END_ICON = 0x7f0107c6;

    // ContextMenuRow with share button (res/HA.xml)
    private static final int ID_ROW_ICON = 0x7f0107d1;
    private static final int ID_ROW_ITEM = 0x7f0107d2;
    private static final int ID_ROW_SHARE_ICON = 0x7f0107d3;
    private static final int ID_ROW_TEXT = 0x7f0107d4;

    private static final float CARD_RADIUS_DP = 26f;
    private static final float ROW_RADIUS_DP = 14f;
    private static final String CTX_BLUR_TAG = "obreeze_ctx_blur_attached";
    private static final String CTX_SHADOW_TAG = "obreeze_ctx_shadow_view";

    private static volatile WeakReference<View> sActiveContextMenuCard;

    private CouiContextMenuEnhancer() {}

    /** Returns true while a COUI web/image context menu card is actively visible on screen. */
    public static boolean isContextMenuActive() {
        WeakReference<View> ref = sActiveContextMenuCard;
        View v = (ref != null) ? ref.get() : null;
        return v != null && v.isAttachedToWindow() && v.isShown();
    }

    private static boolean isDark(Context ctx) {
        if (ctx == null) return false;
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int dp(Context ctx, float v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    private static float dpF(Context ctx, float v) {
        return v * ctx.getResources().getDisplayMetrics().density;
    }

    private static float animDurationScale(Context ctx) {
        try {
            return Settings.Global.getFloat(
                    ctx.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f);
        } catch (Throwable ignored) {
            return 1.0f;
        }
    }

    /**
     * Hooked from ContextMenuListView.setAdapter(ListAdapter).
     * Configures clean COUI list padding/overscroll and wraps the ListAdapter so every
     * row, header, and divider renders in authentic COUI ColorOS 17 style with Fluent icons.
     */
    public static ListAdapter wrapAdapterAndStyleList(ListView listView, ListAdapter adapter) {
        if (listView == null) return adapter;
        try {
            Context ctx = listView.getContext();
            int padV = dp(ctx, 8f);
            listView.setPadding(0, padV, 0, padV);
            listView.setClipToPadding(false);
            listView.setDivider(null);
            listView.setDividerHeight(0);
            listView.setSelector(new ColorDrawable(Color.TRANSPARENT));
            listView.setVerticalScrollBarEnabled(false);
            listView.setOverScrollMode(View.OVER_SCROLL_NEVER);
            listView.setBackground(null);

            // Also pre-style container hierarchy if already inflated inside res/UD.xml
            View p1 = (listView.getParent() instanceof View) ? (View) listView.getParent() : null;
            View p2 = (p1 != null && p1.getParent() instanceof View) ? (View) p1.getParent() : null;
            if (p2 != null && p2.getId() == ID_CTX_CARD_ROOT) {
                stylePopupContainer(p2);
            } else if (p1 != null) {
                stylePopupContainer(p1);
            }

            if (adapter == null || adapter instanceof CouiContextMenuAdapter) {
                return adapter;
            }
            return new CouiContextMenuAdapter(ctx, adapter);
        } catch (Throwable t) {
            Log.w(TAG, "wrapAdapterAndStyleList failed", t);
            return adapter;
        }
    }

    /**
     * Hooked from ContextMenuListView.onMeasure(II) right before MeasureSpec creation.
     * Ensures refined COUI popup width (compact & airy, never awkwardly stretched edge-to-edge).
     */
    public static int clampContextMenuWidth(View listView, int measuredWidthPx) {
        if (listView == null) return measuredWidthPx;
        try {
            Context ctx = listView.getContext();
            DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
            int minW = dp(ctx, 224f);
            int maxW = Math.min(dp(ctx, 292f), Math.max(minW, dm.widthPixels - dp(ctx, 56f)));
            int w = measuredWidthPx;
            if (w < minW) w = minW;
            if (w > maxW) w = maxW;
            return w;
        } catch (Throwable ignored) {
            return measuredWidthPx;
        }
    }

    /**
     * Hooked from Lyf3.onStart() (ContextMenuDialog).
     * Softens dialog scrim to subtle ColorOS 17 dim and applies COUI card surface + LV4 shadow.
     */
    public static void onContextMenuDialogStart(Dialog dialog, View contentView, View rootLayout, boolean isPopup) {
        if (dialog == null) return;
        try {
            Context ctx = (contentView != null) ? contentView.getContext() : dialog.getContext();
            boolean dark = isDark(ctx);

            Window w = dialog.getWindow();
            if (w != null && !isPopup) {
                WindowManager.LayoutParams lp = w.getAttributes();
                if (lp != null) {
                    lp.dimAmount = dark ? 0.24f : 0.11f;
                    w.setAttributes(lp);
                    w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                }
            }
            View outerCard = null;
            if (contentView != null) {
                outerCard = stylePopupContainer(contentView);
            }
            if (rootLayout instanceof ViewGroup) {
                ((ViewGroup) rootLayout).setClipChildren(false);
                ((ViewGroup) rootLayout).setClipToPadding(false);
                View card = rootLayout.findViewById(ID_CTX_CARD_ROOT);
                if (card != null && card != contentView) {
                    outerCard = stylePopupContainer(card);
                }
            }
            if (outerCard != null) {
                attachNativeCouiBlur(outerCard, rootLayout, dark);
            }
        } catch (Throwable t) {
            Log.w(TAG, "onContextMenuDialogStart failed", t);
        }
    }

    /**
     * Applies authentic COUI ColorOS 17 26dp squircle card styling, frosted surface,
     * and ultra-thin 1px hairline border to the context menu container.
     */
    public static View stylePopupContainer(View container) {
        if (container == null) return null;
        try {
            final Context ctx = container.getContext();
            final boolean dark = isDark(ctx);
            final float radiusPx = dpF(ctx, CARD_RADIUS_DP);

            View outerCard = container;
            if (container.getId() != ID_CTX_CARD_ROOT) {
                View found = container.findViewById(ID_CTX_CARD_ROOT);
                if (found != null) outerCard = found;
            }

            // Clear Material 9-patch shadow padding & apply clean COUI frosted surface + 1px hairline
            outerCard.setPadding(0, 0, 0, 0);
            if (!CTX_BLUR_TAG.equals(outerCard.getTag())) {
                outerCard.setBackground(new CouiPopupCardDrawable(ctx, dark, CARD_RADIUS_DP, false));
                outerCard.setElevation(dpF(ctx, dark ? 18f : 16f));
                if (Build.VERSION.SDK_INT >= 28) {
                    outerCard.setOutlineSpotShadowColor(dark ? 0x58000000 : 0x22000000);
                    outerCard.setOutlineAmbientShadowColor(dark ? 0x30000000 : 0x0E000000);
                }
                outerCard.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        int w = view.getWidth();
                        int h = view.getHeight();
                        if (w > 0 && h > 0) {
                            outline.setRoundRect(0, 0, w, h, radiusPx);
                            outline.setAlpha(1.0f);
                        }
                    }
                });
                outerCard.setClipToOutline(false);
            }

            // Inner FrameLayout directly wrapping ContextMenuListView: clip cleanly to 26dp rounded rect
            if (outerCard instanceof ViewGroup) {
                ViewGroup og = (ViewGroup) outerCard;
                og.setClipChildren(false);
                og.setClipToPadding(false);
                for (int i = 0; i < og.getChildCount(); i++) {
                    View child = og.getChildAt(i);
                    if (child instanceof ViewGroup && child.findViewById(ID_CTX_LIST_VIEW) != null) {
                        child.setBackground(null);
                        child.setPadding(0, 0, 0, 0);
                        child.setOutlineProvider(new ViewOutlineProvider() {
                            @Override
                            public void getOutline(View view, Outline outline) {
                                int w = view.getWidth();
                                int h = view.getHeight();
                                if (w > 0 && h > 0) {
                                    outline.setRoundRect(0, 0, w, h, radiusPx);
                                }
                            }
                        });
                        child.setClipToOutline(true);
                    }
                }
            }
            return outerCard;
        } catch (Throwable t) {
            Log.w(TAG, "stylePopupContainer failed", t);
            return container;
        }
    }

    /**
     * Attaches hardware-accelerated Android 17 native COUI frosted blur to the Context Menu card:
     *  - Tier 1: ViewRootImpl.createBackgroundBlurDrawable() (cross-window SurfaceFlinger Kawase blur
     *    clipped strictly to the 26dp rounded card bounds — blurs webpages, images, AND Chrome UI).
     *  - Tier 2: SurfaceViewBlurController SLOT_CONTEXT_MENU (proven 120fps SurfaceControl EffectLayer
     *    with OplusBlurParam over Chromium's SurfaceView, pixel-locked via screen coordinates).
     *  - Tier 3: ColorOS OplusViewBackgroundRenderEffect (pure Gaussian RenderEffect, zero glass rim).
     * Always clears HWUI elevation + outline alpha to 0 and draws an outside-only ALPHA_8 diffuse shadow
     * via clipOutPath so zero inner white-box seam can ever appear through the translucent frost.
     */
    private static void attachNativeCouiBlur(final View outerCard, final View rootLayout, final boolean dark) {
        if (outerCard == null || Build.VERSION.SDK_INT < 31) return;
        if (CTX_BLUR_TAG.equals(outerCard.getTag())) return;
        outerCard.setTag(CTX_BLUR_TAG);
        sActiveContextMenuCard = new WeakReference<View>(outerCard);

        final Context ctx = outerCard.getContext();
        final float radiusPx = dpF(ctx, CARD_RADIUS_DP);
        final boolean[] surfaceBlurBound = {false};
        final ViewTreeObserver.OnPreDrawListener[] preDrawHolder = new ViewTreeObserver.OnPreDrawListener[1];

        final Runnable activateBlur = new Runnable() {
            @Override
            public void run() {
                if (!outerCard.isAttachedToWindow()) return;

                // Disable HWUI elevation shadow before activating translucent blur (anti-white-box rule)
                boolean anyHwBlur = false;

                // Tier 1: Native Android BackgroundBlurDrawable via ViewRootImpl
                try {
                    Method mVri = findMethodHierarchy(outerCard.getClass(), "getViewRootImpl");
                    if (mVri != null) {
                        mVri.setAccessible(true);
                        Object vri = mVri.invoke(outerCard);
                        if (vri != null) {
                            Method mCreate = vri.getClass().getDeclaredMethod("createBackgroundBlurDrawable");
                            mCreate.setAccessible(true);
                            Object bbdObj = mCreate.invoke(vri);
                            if (bbdObj instanceof Drawable) {
                                Drawable bbd = (Drawable) bbdObj;
                                int blurPx = dp(ctx, 26f);
                                int frostCol = dark ? 0xC2202024 : 0xC2FFFFFF;
                                bbd.getClass().getMethod("setBlurRadius", int.class).invoke(bbd, blurPx);
                                bbd.getClass().getMethod("setCornerRadius", float.class).invoke(bbd, radiusPx);
                                bbd.getClass().getMethod("setColor", int.class).invoke(bbd, frostCol);
                                Drawable hairline = new CouiFrostHairlineDrawable(ctx, dark, CARD_RADIUS_DP);
                                LayerDrawable layer = new LayerDrawable(new Drawable[]{bbd, hairline});
                                outerCard.setBackground(layer);
                                anyHwBlur = true;
                                Log.i(TAG, "ContextMenu native BackgroundBlurDrawable ACTIVE blurPx=" + blurPx);
                            }
                        }
                    }
                } catch (Throwable t) {
                    Log.i(TAG, "ContextMenu BackgroundBlurDrawable fallback: " + t.getClass().getSimpleName());
                }

                // Tier 2: Proven SurfaceControl hardware blur over Chromium's SurfaceView
                if (!anyHwBlur && CouiBrowserUiEnhancer.setContextMenuBlurTarget(outerCard, CARD_RADIUS_DP, 24)) {
                    surfaceBlurBound[0] = true;
                    outerCard.setBackground(new CouiPopupCardDrawable(ctx, dark, CARD_RADIUS_DP, true));
                    anyHwBlur = true;
                    preDrawHolder[0] = new ViewTreeObserver.OnPreDrawListener() {
                        @Override
                        public boolean onPreDraw() {
                            CouiBrowserUiEnhancer.updateContextMenuBlur();
                            return true;
                        }
                    };
                    outerCard.getViewTreeObserver().addOnPreDrawListener(preDrawHolder[0]);
                    CouiBrowserUiEnhancer.updateContextMenuBlur();
                    Log.i(TAG, "ContextMenu SurfaceControl hardware blur ACTIVE");
                }

                // Tier 3: ColorOS OplusViewBackgroundRenderEffect (pure Gaussian blur, zero glass rim)
                if (!anyHwBlur) {
                    try {
                        float blurPx = dpF(ctx, 24f);
                        RenderEffect blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.MIRROR);
                        Class<?> bgEffectCls = Class.forName("com.oplus.view.OplusViewBackgroundRenderEffect");
                        Method setBg = bgEffectCls.getMethod("setBackgroundRenderEffect", RenderEffect.class, View.class);
                        setBg.invoke(null, blur, outerCard);
                        outerCard.setBackground(new CouiPopupCardDrawable(ctx, dark, CARD_RADIUS_DP, true));
                        anyHwBlur = true;
                        Log.i(TAG, "ContextMenu OplusViewBackgroundRenderEffect ACTIVE");
                    } catch (Throwable t) {
                        Log.i(TAG, "ContextMenu OplusViewBackgroundRenderEffect fallback: " + t.getClass().getSimpleName());
                    }
                }

                if (anyHwBlur) {
                    outerCard.setElevation(0f);
                    outerCard.setTranslationZ(0f);
                    outerCard.setOutlineProvider(new ViewOutlineProvider() {
                        @Override
                        public void getOutline(View view, Outline outline) {
                            int w = view.getWidth();
                            int h = view.getHeight();
                            if (w > 0 && h > 0) {
                                outline.setRoundRect(0, 0, w, h, radiusPx);
                                outline.setAlpha(0f);
                            }
                        }
                    });
                    outerCard.setClipToOutline(true);
                    installOutsideShadowBehind(outerCard, rootLayout, dark);
                }
            }
        };

        outerCard.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                v.post(activateBlur);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                if (preDrawHolder[0] != null) {
                    try {
                        v.getViewTreeObserver().removeOnPreDrawListener(preDrawHolder[0]);
                    } catch (Throwable ignored) {}
                    preDrawHolder[0] = null;
                }
                if (surfaceBlurBound[0]) {
                    surfaceBlurBound[0] = false;
                    CouiBrowserUiEnhancer.clearContextMenuBlurTarget(v);
                }
                WeakReference<View> cur = sActiveContextMenuCard;
                if (cur != null && cur.get() == v) {
                    sActiveContextMenuCard = null;
                }
            }
        });

        if (outerCard.isAttachedToWindow()) {
            outerCard.post(activateBlur);
        }
    }

    private static Method findMethodHierarchy(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                return c.getDeclaredMethod(name);
            } catch (NoSuchMethodException ignored) {}
            c = c.getSuperclass();
        }
        return null;
    }

    private static void installOutsideShadowBehind(final View outerCard, View rootLayout, boolean dark) {
        ViewParent p = outerCard.getParent();
        ViewGroup host = (p instanceof ViewGroup) ? (ViewGroup) p
                : ((rootLayout instanceof ViewGroup) ? (ViewGroup) rootLayout : null);
        if (host == null) return;
        if (host.findViewWithTag(CTX_SHADOW_TAG) != null) return;
        final CouiOutsideShadowView shadow = new CouiOutsideShadowView(outerCard.getContext(), outerCard, dark, CARD_RADIUS_DP);
        shadow.setTag(CTX_SHADOW_TAG);
        int idx = host.indexOfChild(outerCard);
        if (idx < 0) idx = 0;
        host.addView(shadow, idx, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        outerCard.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int orr, int ob) {
                shadow.invalidate();
                CouiBrowserUiEnhancer.updateContextMenuBlur();
            }
        });
    }

    /**
     * Outside-only ALPHA_8 diffuse drop shadow drawn strictly outside the translucent frosted
     * context menu card via canvas.clipOutPath() so zero HWUI white-box artifact can bleed through.
     */
    private static final class CouiOutsideShadowView extends View {
        private final WeakReference<View> targetRef;
        private final boolean isDark;
        private final float radiusPx;
        private final int padPx;
        private final float yOffPx;
        private Bitmap shadowBmp;
        private int bmpW = -1, bmpH = -1;
        private final Paint drawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path clipPath = new Path();
        private final RectF clipRect = new RectF();
        private final int[] hostLoc = new int[2];
        private final int[] targetLoc = new int[2];

        CouiOutsideShadowView(Context ctx, View target, boolean isDark, float radiusDp) {
            super(ctx);
            this.targetRef = new WeakReference<View>(target);
            this.isDark = isDark;
            this.radiusPx = dpF(ctx, radiusDp);
            this.padPx = dp(ctx, 26f);
            this.yOffPx = dpF(ctx, 6f);
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        private void ensureBmp(int w, int h) {
            if (w <= 0 || h <= 0) return;
            if (shadowBmp != null && bmpW == w && bmpH == h) return;
            Bitmap b = Bitmap.createBitmap(w + padPx * 2, h + padPx * 2, Bitmap.Config.ALPHA_8);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF000000);
            p.setMaskFilter(new BlurMaskFilter(dpF(getContext(), 18f), BlurMaskFilter.Blur.NORMAL));
            c.drawRoundRect(new RectF(padPx, padPx, padPx + w, padPx + h), radiusPx, radiusPx, p);
            if (shadowBmp != null) shadowBmp.recycle();
            shadowBmp = b;
            bmpW = w;
            bmpH = h;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            View t = targetRef.get();
            if (t == null || !t.isShown() || t.getAlpha() <= 0.05f) return;
            int w = t.getWidth();
            int h = t.getHeight();
            if (w <= 0 || h <= 0) return;
            ensureBmp(w, h);
            if (shadowBmp == null) return;
            getLocationInWindow(hostLoc);
            t.getLocationInWindow(targetLoc);
            float cl = targetLoc[0] - hostLoc[0];
            float ct = targetLoc[1] - hostLoc[1];
            int baseA = isDark ? 0x52 : 0x22;
            int a = Math.max(0, Math.min(255, Math.round(baseA * t.getAlpha())));
            if (a <= 0) return;
            int save = canvas.save();
            clipPath.rewind();
            clipRect.set(cl, ct, cl + w, ct + h);
            clipPath.addRoundRect(clipRect, radiusPx, radiusPx, Path.Direction.CW);
            canvas.clipOutPath(clipPath);
            drawPaint.setColorFilter(new PorterDuffColorFilter(Color.argb(a, 0, 0, 0), PorterDuff.Mode.SRC_IN));
            canvas.drawBitmap(shadowBmp, cl - padPx, ct - padPx + yOffPx, drawPaint);
            canvas.restoreToCount(save);
        }

        @Override
        protected void onDetachedFromWindow() {
            if (shadowBmp != null) {
                shadowBmp.recycle();
                shadowBmp = null;
                bmpW = -1;
                bmpH = -1;
            }
            super.onDetachedFromWindow();
        }
    }

    /**
     * Hooked from Lvf3.onLayoutChange (enter=true) and Lyf3.dismiss (enter=false).
     * Creates authentic COUI-Kit popup menu spring enter / snappy exit animations.
     */
    public static Animation createPopupAnimation(View card, float pivotX, float pivotY, boolean enter) {
        Context ctx = (card != null) ? card.getContext() : null;
        float scale = (ctx != null) ? animDurationScale(ctx) : 1.0f;
        float px = pivotX;
        float py = pivotY;
        if (card != null) {
            int cw = card.getWidth();
            int ch = card.getHeight();
            if (cw > 0) px = Math.max(0f, Math.min((float) cw, px));
            if (ch > 0) py = Math.max(0f, Math.min((float) ch, py));
        }

        AnimationSet set = new AnimationSet(false);
        if (enter) {
            ScaleAnimation scaleAnim = new ScaleAnimation(
                    0.84f, 1.0f, 0.84f, 1.0f,
                    Animation.ABSOLUTE, px, Animation.ABSOLUTE, py);
            scaleAnim.setDuration(Math.max(1L, Math.round(250f * scale)));
            scaleAnim.setInterpolator(new OvershootInterpolator(0.95f));
            set.addAnimation(scaleAnim);

            AlphaAnimation alphaAnim = new AlphaAnimation(0.0f, 1.0f);
            alphaAnim.setDuration(Math.max(1L, Math.round(150f * scale)));
            alphaAnim.setInterpolator(new DecelerateInterpolator(1.6f));
            set.addAnimation(alphaAnim);

            float dy = (ctx != null) ? dpF(ctx, 8f) : 24f;
            TranslateAnimation transAnim = new TranslateAnimation(0f, 0f, dy, 0f);
            transAnim.setDuration(Math.max(1L, Math.round(220f * scale)));
            transAnim.setInterpolator(new DecelerateInterpolator(2.0f));
            set.addAnimation(transAnim);
        } else {
            // Immediately fade out outside shadow and release SurfaceControl blur on dismiss start
            if (card != null && card.getParent() instanceof ViewGroup) {
                View shadow = ((ViewGroup) card.getParent()).findViewWithTag(CTX_SHADOW_TAG);
                if (shadow != null) {
                    shadow.animate().alpha(0f).setDuration(Math.max(1L, Math.round(120f * scale))).start();
                }
            }
            CouiBrowserUiEnhancer.clearContextMenuBlurTarget(card);
            PathInterpolator exitCurve = new PathInterpolator(0.3f, 0.0f, 0.8f, 1.0f);
            ScaleAnimation scaleAnim = new ScaleAnimation(
                    1.0f, 0.88f, 1.0f, 0.88f,
                    Animation.ABSOLUTE, px, Animation.ABSOLUTE, py);
            scaleAnim.setDuration(Math.max(1L, Math.round(155f * scale)));
            scaleAnim.setInterpolator(exitCurve);
            set.addAnimation(scaleAnim);

            AlphaAnimation alphaAnim = new AlphaAnimation(1.0f, 0.0f);
            alphaAnim.setDuration(Math.max(1L, Math.round(140f * scale)));
            alphaAnim.setInterpolator(exitCurve);
            set.addAnimation(alphaAnim);
        }
        set.setFillAfter(!enter);
        return set;
    }

    /**
     * Maps any Chromium context menu item label (images, links, extensions, dev tools, video, text)
     * to its corresponding official Microsoft Fluent UI 24-regular vector icon.
     */
    private static int resolveFluentIcon(CharSequence rawLabel) {
        if (rawLabel == null) return FluentIcons.ARROW_UP_RIGHT;
        String s = rawLabel.toString().trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return FluentIcons.ARROW_UP_RIGHT;

        // Navigation (Back / Forward / Reload)
        if (s.equals("back") || s.startsWith("go back")) return FluentIcons.BACK;
        if (s.equals("forward") || s.startsWith("go forward")) return FluentIcons.FORWARD;
        if (s.contains("reload") || s.contains("refresh")) return FluentIcons.RELOAD;

        // Incognito / Group / New Window / New Tab
        if (s.contains("incognito") || s.contains("private")) return FluentIcons.INCOGNITO;
        if (s.contains("in group") || s.contains("tab group")) return FluentIcons.GROUP_ADD;
        if (s.contains("new window") || s.contains("other window")) return FluentIcons.WINDOW_NEW;
        if (s.contains("new tab") || s.contains("background tab")) return FluentIcons.NEW_TAB;

        // Reading mode / Read later / Bookmark
        if (s.contains("reading mode")) return FluentIcons.BOOK_OPEN;
        if (s.contains("reading list") || s.contains("read later") || s.contains("bookmark")) {
            return FluentIcons.BOOKMARKS;
        }

        // Image / Page Preview
        if (s.contains("preview")) return FluentIcons.EYE;

        // Inspect / View source
        if (s.contains("inspect") || s.contains("source")) return FluentIcons.CODE;

        // Print / QR / Translate / Send to device
        if (s.contains("print")) return FluentIcons.PRINT;
        if (s.contains("qr code") || s.contains("qr")) return FluentIcons.QR_CODE;
        if (s.contains("translate")) return FluentIcons.TRANSLATE;
        if (s.contains("send to")) return FluentIcons.SEND;

        // Search Google / Reverse image search / Lens
        if (s.contains("search") && (s.contains("image") || s.contains("lens") || s.contains("visual"))) {
            return FluentIcons.IMAGE_SEARCH;
        }
        if (s.contains("search")) return FluentIcons.SEARCH_REGULAR;

        // Extension actions (e.g., "Download with download manager")
        if (s.contains("download manager") || s.contains("extension")) return FluentIcons.EXTENSIONS;

        // Download / Save
        if (s.contains("save") || s.contains("download")) return FluentIcons.DOWNLOAD_PAGE;

        // Copy link vs Copy image/text
        if (s.contains("copy") && (s.contains("link address") || s.contains("url") || s.contains("address"))) {
            return FluentIcons.LINK;
        }
        if (s.contains("copy")) return FluentIcons.COPY;

        // Share
        if (s.contains("share")) return FluentIcons.SHARE;

        // Open image / video / link
        if (s.contains("open image") || s.contains("load image")) return FluentIcons.IMAGE;
        if (s.contains("video")) return FluentIcons.VIDEO;
        if (s.contains("open")) return FluentIcons.OPEN;

        // Mail / Phone
        if (s.contains("email") || s.contains("mail")) return FluentIcons.MAIL;
        if (s.contains("call") || s.contains("phone")) return FluentIcons.CALL;

        return FluentIcons.ARROW_UP_RIGHT;
    }

    /**
     * Checks whether an existing BitmapDrawable is a colorful custom extension icon
     * (rather than a monochrome grey placeholder like Chromium's default puzzle icon).
     */
    private static boolean isColorfulExtensionBitmap(Drawable d) {
        if (!(d instanceof BitmapDrawable)) return false;
        Bitmap bmp = ((BitmapDrawable) d).getBitmap();
        if (bmp == null || bmp.isRecycled()) return false;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w < 8 || h < 8) return false;
        try {
            int colorful = 0;
            int stepX = Math.max(1, w / 6);
            int stepY = Math.max(1, h / 6);
            for (int y = stepY / 2; y < h; y += stepY) {
                for (int x = stepX / 2; x < w; x += stepX) {
                    int px = bmp.getPixel(x, y);
                    int a = (px >>> 24) & 0xFF;
                    if (a < 80) continue;
                    int r = (px >>> 16) & 0xFF;
                    int g = (px >>> 8) & 0xFF;
                    int b = px & 0xFF;
                    int maxC = Math.max(r, Math.max(g, b));
                    int minC = Math.min(r, Math.min(g, b));
                    if (maxC - minC >= 36) {
                        colorful++;
                        if (colorful >= 3) return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static Drawable createRowPressDrawable(Context ctx, boolean dark) {
        float r = dpF(ctx, ROW_RADIUS_DP);
        int pressedCol = dark ? 0x1AFFFFFF : 0x10000000;
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(r);
        if (Build.VERSION.SDK_INT >= 21) {
            return new RippleDrawable(ColorStateList.valueOf(pressedCol), null, mask);
        }
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(pressedCol);
        pressed.setCornerRadius(r);
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_pressed}, pressed);
        return sld;
    }

    private static void styleHeaderView(Context ctx, View v, boolean dark) {
        int padH = dp(ctx, 16f);
        int padTop = dp(ctx, 10f);
        int padBot = dp(ctx, 8f);
        v.setPadding(padH, padTop, padH, padBot);
        v.setBackground(null);

        View circleBg = v.findViewById(ID_HEADER_CIRCLE_BG);
        if (circleBg != null) {
            circleBg.setVisibility(View.GONE);
        }

        View imgCont = v.findViewById(ID_HEADER_IMAGE_CONTAINER);
        if (imgCont != null) {
            imgCont.setPadding(0, 0, dp(ctx, 12f), 0);
        }

        View imgV = v.findViewById(ID_HEADER_IMAGE);
        if (imgV instanceof ImageView) {
            ImageView iv = (ImageView) imgV;
            int thumbPx = dp(ctx, 44f);
            ViewGroup.LayoutParams lp = iv.getLayoutParams();
            if (lp != null && (lp.width != thumbPx || lp.height != thumbPx)) {
                lp.width = thumbPx;
                lp.height = thumbPx;
                iv.setLayoutParams(lp);
            }
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            final float thumbR = dpF(ctx, 12f);
            iv.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), thumbR);
                }
            });
            iv.setClipToOutline(true);
            GradientDrawable thumbBg = new GradientDrawable();
            thumbBg.setColor(dark ? 0xFF2E2E32 : 0xFFF2F3F5);
            thumbBg.setCornerRadius(thumbR);
            thumbBg.setStroke(1, dark ? 0x1AFFFFFF : 0x12000000);
            iv.setBackground(thumbBg);
        }

        int primaryCol = dark ? 0xEBFFFFFF : 0xFF1A1A1A;
        int secondaryCol = dark ? 0x8AFFFFFF : 0x8A000000;
        int[] titleIds = {ID_HEADER_TITLE, ID_HEADER_TITLE_AND_URL};
        for (int id : titleIds) {
            View tvV = v.findViewById(id);
            if (tvV instanceof TextView) {
                TextView tv = (TextView) tvV;
                tv.setTextColor(primaryCol);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                tv.setMaxLines(2);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                if (tv.getParent() instanceof View) {
                    ((View) tv.getParent()).setPadding(0, dp(ctx, 2f), 0, dp(ctx, 2f));
                    ((View) tv.getParent()).setBackground(null);
                }
            }
        }
        int[] subIds = {ID_HEADER_URL, ID_HEADER_SECONDARY, ID_HEADER_TERTIARY};
        for (int id : subIds) {
            View tvV = v.findViewById(id);
            if (tvV instanceof TextView) {
                TextView tv = (TextView) tvV;
                tv.setTextColor(secondaryCol);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                tv.setMaxLines(2);
                tv.setEllipsize(TextUtils.TruncateAt.END);
            }
        }
    }

    private static void styleDividerView(Context ctx, View v, boolean dark) {
        int totalH = dp(ctx, 9f);
        v.setMinimumHeight(totalH);
        v.setPadding(dp(ctx, 16f), dp(ctx, 4f), dp(ctx, 16f), dp(ctx, 4f));
        v.setBackground(null);
        int divCol = dark ? 0x1AFFFFFF : 0x12000000;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View line = vg.getChildAt(i);
                line.setBackgroundColor(divCol);
                ViewGroup.LayoutParams lp = line.getLayoutParams();
                if (lp != null) {
                    lp.height = Math.max(1, Math.round(dpF(ctx, 0.5f)));
                    line.setLayoutParams(lp);
                }
            }
        }
    }

    private static void styleMenuItemView(Context ctx, View row, boolean dark, boolean isContextRow) {
        View targetClickable = row;
        ImageView iconView;
        TextView textView;
        TextView subtitleView = null;
        ImageView endIcon = null;

        if (isContextRow) {
            View inner = row.findViewById(ID_ROW_ITEM);
            if (inner != null) targetClickable = inner;
            iconView = (ImageView) row.findViewById(ID_ROW_ICON);
            textView = (TextView) row.findViewById(ID_ROW_TEXT);
            endIcon = (ImageView) row.findViewById(ID_ROW_SHARE_ICON);
            row.setPadding(dp(ctx, 6f), dp(ctx, 1f), dp(ctx, 6f), dp(ctx, 1f));
            row.setBackground(null);
        } else {
            iconView = (ImageView) row.findViewById(ID_LIST_ITEM_ICON);
            textView = (TextView) row.findViewById(ID_LIST_ITEM_TEXT);
            subtitleView = (TextView) row.findViewById(ID_LIST_ITEM_SUBTITLE);
            endIcon = (ImageView) row.findViewById(ID_LIST_ITEM_END_ICON);
        }

        boolean enabled = row.isEnabled() && targetClickable.isEnabled();
        int textCol = dark
                ? (enabled ? 0xF2FFFFFF : 0x59FFFFFF)
                : (enabled ? 0xFF141414 : 0x59141414);
        int iconCol = dark
                ? (enabled ? 0xEBFFFFFF : 0x59FFFFFF)
                : (enabled ? 0xE6141414 : 0x59141414);
        int subCol = dark ? 0x8AFFFFFF : 0x8A000000;

        int padH = isContextRow ? dp(ctx, 12f) : dp(ctx, 18f);
        int padV = dp(ctx, 9.5f);
        targetClickable.setMinimumHeight(dp(ctx, 43f));
        targetClickable.setPadding(padH, padV, padH, padV);
        targetClickable.setBackground(createRowPressDrawable(ctx, dark));
        if (targetClickable instanceof LinearLayout) {
            ((LinearLayout) targetClickable).setGravity(Gravity.CENTER_VERTICAL);
        }

        CharSequence label = (textView != null) ? textView.getText() : null;
        if (textView != null) {
            textView.setTextColor(textCol);
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.0f);
            textView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            textView.setIncludeFontPadding(false);
            textView.setMaxLines(2);
            textView.setEllipsize(TextUtils.TruncateAt.END);
        }
        if (subtitleView != null && subtitleView.getVisibility() == View.VISIBLE) {
            subtitleView.setTextColor(subCol);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        }

        if (iconView != null) {
            int iconPx = dp(ctx, 20f);
            ViewGroup.LayoutParams ilp = iconView.getLayoutParams();
            if (ilp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) ilp;
                mlp.width = iconPx;
                mlp.height = iconPx;
                mlp.setMarginStart(0);
                mlp.setMarginEnd(dp(ctx, 12f));
                iconView.setLayoutParams(mlp);
            } else if (ilp != null) {
                ilp.width = iconPx;
                ilp.height = iconPx;
                iconView.setLayoutParams(ilp);
            }
            iconView.setVisibility(View.VISIBLE);
            iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iconView.setImageTintList(null);
            iconView.clearColorFilter();

            Drawable existing = iconView.getDrawable();
            if (!isColorfulExtensionBitmap(existing)) {
                int fluentId = resolveFluentIcon(label);
                iconView.setImageDrawable(new FluentIcons.FluentDrawable(ctx, fluentId, 20f, iconCol));
            }
        }

        if (endIcon != null && endIcon.getVisibility() == View.VISIBLE) {
            endIcon.setImageTintList(ColorStateList.valueOf(subCol));
            endIcon.setBackground(createRowPressDrawable(ctx, dark));
        }

        // Subtle ColorOS haptic feedback on press without consuming click
        if (enabled && !"coui_haptic_set".equals(targetClickable.getTag(0x7f0107d2))) {
            targetClickable.setTag(0x7f0107d2, "coui_haptic_set");
            targetClickable.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent ev) {
                    if (ev != null && ev.getAction() == MotionEvent.ACTION_DOWN) {
                        CouiBrowserUiEnhancer.performCouiHaptic(v);
                    }
                    return false;
                }
            });
        }
    }

    /**
     * Wrapping ListAdapter delegating 1:1 to Chromium's ModelListAdapter while applying
     * COUI ColorOS 17 styling + Fluent icons on every returned view.
     */
    private static final class CouiContextMenuAdapter implements ListAdapter {
        private final Context ctx;
        private final ListAdapter delegate;

        CouiContextMenuAdapter(Context ctx, ListAdapter delegate) {
            this.ctx = ctx;
            this.delegate = delegate;
        }

        @Override public void registerDataSetObserver(DataSetObserver observer) { delegate.registerDataSetObserver(observer); }
        @Override public void unregisterDataSetObserver(DataSetObserver observer) { delegate.unregisterDataSetObserver(observer); }
        @Override public int getCount() { return delegate.getCount(); }
        @Override public Object getItem(int position) { return delegate.getItem(position); }
        @Override public long getItemId(int position) { return delegate.getItemId(position); }
        @Override public boolean hasStableIds() { return delegate.hasStableIds(); }
        @Override public int getItemViewType(int position) { return delegate.getItemViewType(position); }
        @Override public int getViewTypeCount() { return delegate.getViewTypeCount(); }
        @Override public boolean isEmpty() { return delegate.isEmpty(); }
        @Override public boolean areAllItemsEnabled() { return delegate.areAllItemsEnabled(); }
        @Override public boolean isEnabled(int position) { return delegate.isEnabled(position); }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = delegate.getView(position, convertView, parent);
            if (v == null) return null;
            try {
                boolean dark = isDark(ctx);
                if (v.findViewById(ID_HEADER_IMAGE) != null) {
                    styleHeaderView(ctx, v, dark);
                } else if (v.findViewById(ID_ROW_TEXT) != null) {
                    styleMenuItemView(ctx, v, dark, true);
                } else if (v.findViewById(ID_LIST_ITEM_TEXT) != null) {
                    styleMenuItemView(ctx, v, dark, false);
                } else {
                    styleDividerView(ctx, v, dark);
                }
            } catch (Throwable t) {
                Log.w(TAG, "CouiContextMenuAdapter.getView style failed pos=" + position, t);
            }
            return v;
        }
    }

    /**
     * Clean COUI ColorOS 17 popup container drawable:
     * Translucent frosted neutral glaze when hardware blur is active (or crisp solid COUI fallback)
     * + ultra-thin 1px hairline border (zero thick Liquid Glass outer rim).
     */
    private static final class CouiPopupCardDrawable extends Drawable {
        private final float radiusPx;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        CouiPopupCardDrawable(Context ctx, boolean isDark, float radiusDp, boolean frosted) {
            this.radiusPx = dpF(ctx, radiusDp);
            fillPaint.setStyle(Paint.Style.FILL);
            if (frosted) {
                fillPaint.setColor(isDark ? 0xC2202024 : 0xC2FFFFFF);
            } else {
                fillPaint.setColor(isDark ? 0xF2242426 : 0xF2FFFFFF);
            }
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.0f);
            borderPaint.setColor(isDark ? 0x22FFFFFF : 0x18000000);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            rf.set(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
            canvas.drawRoundRect(rf, radiusPx, radiusPx, fillPaint);
            canvas.drawRoundRect(rf, Math.max(0f, radiusPx - 0.5f), Math.max(0f, radiusPx - 0.5f), borderPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Ultra-thin 1px COUI hairline overlay layered cleanly on top of native BackgroundBlurDrawable. */
    private static final class CouiFrostHairlineDrawable extends Drawable {
        private final float radiusPx;
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        CouiFrostHairlineDrawable(Context ctx, boolean isDark, float radiusDp) {
            this.radiusPx = dpF(ctx, radiusDp);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.0f);
            borderPaint.setColor(isDark ? 0x22FFFFFF : 0x18000000);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            rf.set(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
            canvas.drawRoundRect(rf, Math.max(0f, radiusPx - 0.5f), Math.max(0f, radiusPx - 0.5f), borderPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
