package org.chromium.chrome.browser.coui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;

/**
 * "No internet connection" and "Back online" as one Sonner-style toast above the navigation bar.
 * Replaces Chromium's status indicator, which lies under the status bar icons at the top of the screen.
 */
public final class ObreezeConnectivityToast {
    private static final String TAG = "OBreezeToast";
    private static final String VIEW_TAG = "obreeze_connectivity_toast";
    private static final long ENTER_MS = 400, EXIT_MS = 260, COLOUR_MS = 350, ONLINE_MS = 2200;
    private static final int GREEN_LIGHT = 0xFF16A34A, GREEN_DARK = 0xFF15803D;
    /** Sonner's easing. */
    private static final PathInterpolator EASE = new PathInterpolator(0.22f, 1f, 0.36f, 1f);

    /** Another toast that takes the place above the navigation bar; ours moves up by its height. */
    private static WeakReference<View> sObstacle = new WeakReference<>(null);
    private static WeakReference<View> sToast = new WeakReference<>(null);

    /** "Back online" only makes sense after "No internet connection". */
    private static boolean sOffline;

    private ObreezeConnectivityToast() {}

    /** Smali hook (dla.b(Z)V): the connection was lost (offline) or came back. */
    public static void show(Activity activity, boolean offline) {
        if (!offline && !sOffline) return;
        sOffline = offline;
        try {
            ViewGroup root = activity.findViewById(android.R.id.content);
            if (root == null) return;
            LinearLayout toast = root.findViewWithTag(VIEW_TAG);
            if (offline) {
                if (toast == null) toast = add(activity, root);
                fill(toast, activity, false);
            } else {
                boolean fresh = toast == null;
                if (fresh) toast = add(activity, root);
                fill(toast, activity, true);
                final View shown = toast;
                toast.postDelayed(new Runnable() {
                    @Override public void run() { dismiss(shown); }
                }, fresh ? ONLINE_MS + ENTER_MS : ONLINE_MS);
            }
        } catch (Throwable t) {
            Log.w(TAG, "show failed", t);
        }
    }

    /** A Chromium toast appeared at the same place. */
    static void avoid(View other) {
        if (other == null) return;
        sObstacle = new WeakReference<>(other);
        other.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) {
                v.removeOnAttachStateChangeListener(this);
                if (sObstacle.get() == v) sObstacle.clear();
                settle();
            }
        });
        other.post(new Runnable() {
            @Override public void run() { settle(); }
        });
    }

    private static void settle() {
        View toast = sToast.get();
        if (toast == null || !toast.isAttachedToWindow() || toast.getAlpha() < 1f) return;
        toast.animate().translationY(restingPlace(toast)).setDuration(ENTER_MS).setInterpolator(EASE).start();
    }

    private static float restingPlace(View toast) {
        View other = sObstacle.get();
        if (other == null || !other.isAttachedToWindow() || other.getHeight() == 0) return 0f;
        return -(other.getHeight() + CouiBrowserUiEnhancer.dpF(toast.getContext(), 8f));
    }

    private static LinearLayout add(Activity activity, ViewGroup root) {
        LinearLayout toast = new LinearLayout(activity);
        toast.setTag(VIEW_TAG);
        toast.setGravity(Gravity.CENTER_VERTICAL);
        toast.setMinimumHeight(CouiBrowserUiEnhancer.dp(activity, 56));
        int side = CouiBrowserUiEnhancer.dp(activity, 14), edge = CouiBrowserUiEnhancer.dp(activity, 10);
        toast.setPadding(side, edge, side, edge);
        toast.setElevation(CouiBrowserUiEnhancer.dpF(activity, 12f));
        toast.setOutlineSpotShadowColor(0x33000000);
        toast.setOutlineAmbientShadowColor(0x14000000);
        toast.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ImageView icon = new ImageView(activity);
        int size = CouiBrowserUiEnhancer.dp(activity, 24);
        LinearLayout.LayoutParams iconPlace = new LinearLayout.LayoutParams(size, size);
        iconPlace.setMarginEnd(CouiBrowserUiEnhancer.dp(activity, 12));
        toast.addView(icon, iconPlace);
        TextView label = new TextView(activity);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        label.setTypeface(CouiBrowserUiEnhancer.getCouiSansTypeface(true));
        label.setSingleLine(true);
        toast.addView(label);

        int margin = CouiBrowserUiEnhancer.dp(activity, 16);
        FrameLayout.LayoutParams place = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        place.setMargins(margin, 0, margin, bottomMargin(root));
        root.addView(toast, place);
        toast.setOnTouchListener(new SwipeDown());
        sToast = new WeakReference<>(toast);

        toast.setAlpha(0f);
        toast.setTranslationY(CouiBrowserUiEnhancer.dpF(activity, 56f));
        toast.setScaleX(0.95f);
        toast.setScaleY(0.95f);
        toast.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(restingPlace(toast))
                .setDuration(ENTER_MS).setInterpolator(EASE).start();
        return toast;
    }

    private static int bottomMargin(View root) {
        return CouiBrowserUiEnhancer.adjustSonnerSnackbarBottomMargin(root, 0) + CouiBrowserUiEnhancer.dp(root.getContext(), 2);
    }

    private static void fill(final LinearLayout toast, Context context, boolean online) {
        boolean dark = CouiBrowserUiEnhancer.isDarkMode(context);
        int plain = dark ? 0xFF242428 : 0xFFFFFFFF;
        int ink = online || dark ? 0xFFFFFFFF : 0xFF141414;
        final GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(CouiBrowserUiEnhancer.dpF(context, 20f));
        background.setColor(plain);
        background.setStroke(Math.max(1, CouiBrowserUiEnhancer.dp(context, 0.7f)), dark ? 0x2AFFFFFF : 0x1F000000);
        toast.setBackground(background);
        ImageView icon = (ImageView) toast.getChildAt(0);
        TextView label = (TextView) toast.getChildAt(1);
        icon.setImageDrawable(online ? new FluentIcons.FluentDrawable(context, FluentIcons.CHECKMARK_CIRCLE, 22f, ink)
                : new NoWifi(ink));
        label.setText(context.getString(online ? 0x7f140dbd : 0x7f140dbe));
        label.setTextColor(ink);
        if (!online) return;
        ValueAnimator colour = ValueAnimator.ofArgb(plain, dark ? GREEN_DARK : GREEN_LIGHT);
        colour.setDuration(COLOUR_MS);
        colour.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) { background.setColor((Integer) a.getAnimatedValue()); }
        });
        colour.start();
        icon.setScaleX(0.4f);
        icon.setScaleY(0.4f);
        icon.animate().scaleX(1f).scaleY(1f).setDuration(COLOUR_MS).setInterpolator(EASE).start();
    }

    private static void dismiss(final View toast) {
        if (toast.getParent() == null) return;
        toast.setTag(null);
        toast.setOnTouchListener(null);
        toast.animate().alpha(0f).scaleX(0.95f).scaleY(0.95f)
                .translationY(toast.getTranslationY() + CouiBrowserUiEnhancer.dpF(toast.getContext(), 40f))
                .setDuration(EXIT_MS).withEndAction(new Runnable() {
                    @Override public void run() {
                        if (toast.getParent() instanceof ViewGroup) ((ViewGroup) toast.getParent()).removeView(toast);
                    }
                }).start();
    }

    /** Like Sonner: a toast can be pushed down and away. */
    private static final class SwipeDown implements View.OnTouchListener {
        private float mStart, mRest;

        @Override
        public boolean onTouch(View toast, MotionEvent event) {
            float moved = event.getRawY() - mStart;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mStart = event.getRawY();
                    mRest = restingPlace(toast);
                    break;
                case MotionEvent.ACTION_MOVE:
                    toast.setTranslationY(mRest + Math.max(0f, moved));
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (moved > toast.getHeight() * 0.4f) dismiss(toast);
                    else toast.animate().translationY(mRest).setDuration(200).start();
                    break;
                default:
            }
            return true;
        }
    }

    /** Wi-Fi arcs with a slash, in a 24x24 box. */
    private static final class NoWifi extends Drawable {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPath = new Path();

        NoWifi(int colour) {
            mPaint.setColor(colour);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeCap(Paint.Cap.ROUND);
            for (float radius : new float[] {4.5f, 9f, 13.5f}) {
                mPath.addArc(new RectF(12 - radius, 19 - radius, 12 + radius, 19 + radius), 225, 90);
            }
            mPath.moveTo(12f, 18.8f);
            mPath.lineTo(12f, 19f);
            mPath.moveTo(4f, 3.5f);
            mPath.lineTo(20f, 20.5f);
        }

        @Override
        public void draw(Canvas canvas) {
            float scale = getBounds().width() / 24f;
            mPaint.setStrokeWidth(1.7f);
            canvas.save();
            canvas.translate(getBounds().left, getBounds().top);
            canvas.scale(scale, scale);
            canvas.drawPath(mPath, mPaint);
            canvas.restore();
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
