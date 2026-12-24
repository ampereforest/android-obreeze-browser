package org.chromium.chrome.browser.coui;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Parcel;
import android.os.Parcelable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.TextAppearanceSpan;
import android.text.style.TypefaceSpan;
import android.util.Log;
import android.util.LruCache;
import android.widget.RemoteViews;

/**
 * Running downloads in the Magic Capsule of MagicOS.
 *
 * SystemUI shows a notification as a capsule when it carries a CapsuleData parcel, has a heads-up view (the expanded
 * card) and its package is in the ROM's notification_capsulelist.xml. On every other ROM the class does not exist and
 * the notification stays as Chromium built it.
 */
public final class ObreezeDownloadCapsule {
    private static final String TAG = "OBreezeCapsule";
    private static final String CAPSULE = "com.hihonor.android.app.CapsuleData";
    private static final String DOWNLOADS_PAGE = "org.chromium.chrome.browser.app.download.home.DownloadActivity";
    private static final int BLUE = 0xFF3D7BFF;
    /** Ids that tools/build_obreeze_apk.py adds to resources.arsc (res/capsule). */
    static final int DRAWABLE_BLINK = 0x7f0907a9, DRAWABLE_STILL = 0x7f0907aa, LAYOUT_CARD = 0x7f0e045f;
    /** Order of the action buttons in Chromium's download notification: pause or resume, then cancel. */
    private static final int TOGGLE = 0, CANCEL = 1;
    private static final int IN_PROGRESS = 0, PAUSED = 1;

    /** Last percentage by file name: Chromium leaves the progress out while a download is paused. */
    private static final LruCache<String, Integer> PERCENT = new LruCache<>(8);

    private ObreezeDownloadCapsule() {}

    /** Smali hook (rt4.b, DownloadNotificationFactory.buildNotification): called with the finished notification. */
    public static Notification decorate(Notification notification, Context context, int status) {
        if (notification == null || status != IN_PROGRESS && status != PAUSED) return notification;
        if (notification.actions == null || notification.actions.length <= CANCEL) return notification;
        try {
            Class<?> type = Class.forName(CAPSULE);
            boolean paused = status == PAUSED;
            int accent = accent(context);
            int percent = percent(notification);
            String progress = percent < 0 ? "" : percent + "%";
            notification.contentIntent = downloadsPage(context);
            notification.headsUpContentView = card(context, notification, paused, progress, accent);
            Class.forName("com.hihonor.android.app.NotificationEx")
                    .getDeclaredMethod("setHnFeature", Notification.class, String.class, Parcelable.class)
                    .invoke(null, notification, "smart_island_capsule_data", capsule(type, paused, progress, accent));
        } catch (ClassNotFoundException e) {
            return notification;  // Not MagicOS.
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "no capsule", e);
        }
        return notification;
    }

    private static PendingIntent downloadsPage(Context context) {
        Intent page = new Intent().setComponent(new ComponentName(context.getPackageName(), DOWNLOADS_PAGE))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(context, 0, page, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static Parcelable capsule(Class<?> type, boolean paused, String progress, int accent)
            throws ReflectiveOperationException {
        Object capsule = type.getDeclaredConstructor().newInstance();
        type.getMethod("setStatusBarTemplate", String.class).invoke(capsule, "image_text");
        // The names in Chromium's resource table are obfuscated; getIdentifier() also takes the number as text.
        String icon = String.valueOf(paused ? DRAWABLE_STILL : DRAWABLE_BLINK);
        type.getMethod("setIcon", String.class, String.class).invoke(capsule, icon, icon);
        if (!progress.isEmpty()) type.getMethod("setMainText", CharSequence.class).invoke(capsule, condensed(progress));
        type.getMethod("setCustomBrandColor", int.class).invoke(capsule, accent);
        return (Parcelable) capsule;
    }

    /** The font of the screen recorder's timer in the collapsed capsule: Honor's condensed family, weight 500. */
    private static CharSequence condensed(String text) {
        SpannableString styled = new SpannableString(text);
        styled.setSpan(condensedSpan("sans-serif-condensed", 500), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return styled;
    }

    /**
     * SystemUI only gets what a span writes to its parcel, and no public constructor takes a weight, so the weight is
     * put into the parcel, where it follows the family and six numbers. Another layout is noticed and leaves weight 400.
     */
    private static Object condensedSpan(String family, int weight) {
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeString(family);
            int weightPosition = parcel.dataPosition() + 6 * Integer.BYTES;
            parcel.setDataPosition(0);
            new TextAppearanceSpan(family, Typeface.NORMAL, -1, null, null).writeToParcel(parcel, 0);
            parcel.setDataPosition(weightPosition);
            parcel.writeInt(weight);
            parcel.setDataPosition(0);
            TextAppearanceSpan span = new TextAppearanceSpan(parcel);
            if (span.getTextFontWeight() == weight && family.equals(span.getFamily())) return span;
        } catch (RuntimeException e) {
            Log.w(TAG, "weight " + weight + " not possible", e);
        } finally {
            parcel.recycle();
        }
        return new TypefaceSpan(family);
    }

    private static RemoteViews card(Context context, Notification notification, boolean paused, String progress, int accent) {
        RemoteViews card = new RemoteViews(context.getPackageName(), LAYOUT_CARD);
        card.setImageViewBitmap(android.R.id.icon1, dot(context, accent));
        card.setTextViewText(android.R.id.title, "Obreeze Browser");
        String state = paused ? "Paused" : "Downloading...";
        card.setTextViewText(android.R.id.text1, (state + " " + progress).trim());
        Notification.Action toggle = notification.actions[TOGGLE], cancel = notification.actions[CANCEL];
        card.setImageViewBitmap(android.R.id.button1, button(context, paused ? resumeShape() : pauseShape()));
        card.setContentDescription(android.R.id.button1, toggle.title);
        card.setOnClickPendingIntent(android.R.id.button1, toggle.actionIntent);
        card.setImageViewBitmap(android.R.id.button2, button(context, MiuixIcons.getUnitPath(FluentIcons.DISMISS)));
        card.setContentDescription(android.R.id.button2, cancel.title);
        card.setOnClickPendingIntent(android.R.id.button2, cancel.actionIntent);
        return card;
    }

    /** The progress in percent, or -1 as long as the size is unknown. */
    private static int percent(Notification notification) {
        String file = String.valueOf(notification.extras.getCharSequence(Notification.EXTRA_TITLE));
        int max = notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX);
        if (max > 0 && !notification.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) {
            PERCENT.put(file, Math.round(100f * notification.extras.getInt(Notification.EXTRA_PROGRESS) / max));
        }
        Integer last = PERCENT.get(file);
        return last == null ? -1 : last;
    }

    /** The wallpaper's accent, light enough for the black capsule; blue without one. */
    private static int accent(Context context) {
        try {
            return context.getColor(android.R.color.system_accent1_300);
        } catch (RuntimeException e) {
            return BLUE;
        }
    }

    private static Bitmap dot(Context context, int colour) {
        int size = CouiBrowserUiEnhancer.dp(context, 8);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(colour);
        new Canvas(bitmap).drawCircle(size / 2f, size / 2f, size / 2f, paint);
        return bitmap;
    }

    /** A round 44 dp button like those of the screen recorder's capsule, with a 24x24 symbol in its middle. */
    private static Bitmap button(Context context, Path symbol) {
        int size = CouiBrowserUiEnhancer.dp(context, 44);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0x33FFFFFF);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        paint.setColor(0xFFFFFFFF);
        float scale = CouiBrowserUiEnhancer.dpF(context, 22f) / 24f;
        canvas.translate(size / 2f - 12f * scale, size / 2f - 12f * scale);
        canvas.scale(scale, scale);
        canvas.drawPath(symbol, paint);
        return bitmap;
    }

    private static Path pauseShape() {
        Path path = new Path();
        path.addRoundRect(new RectF(6.2f, 4.5f, 9.8f, 19.5f), 1.2f, 1.2f, Path.Direction.CW);
        path.addRoundRect(new RectF(14.2f, 4.5f, 17.8f, 19.5f), 1.2f, 1.2f, Path.Direction.CW);
        return path;
    }

    private static Path resumeShape() {
        Path path = new Path();
        path.moveTo(7.5f, 5.4f);
        path.quadTo(7.5f, 3.6f, 9.1f, 4.5f);
        path.lineTo(19f, 10.6f);
        path.quadTo(20.6f, 12f, 19f, 13.4f);
        path.lineTo(9.1f, 19.5f);
        path.quadTo(7.5f, 20.4f, 7.5f, 18.6f);
        path.close();
        return path;
    }
}
