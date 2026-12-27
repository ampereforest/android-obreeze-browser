package org.chromium.chrome.browser.coui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * The centre pill of the navigation bar with "Enable miuix navmenu" on: tabs on a pill, a grey pill below the active one.
 * Held or moved, the grey pill becomes a glass lens that is taller than the bar, bends what is below it, colours the icon
 * it covers and stretches with its speed.
 *
 * Refraction and spring constants follow Kyant0/AndroidLiquidGlass (Apache License 2.0): Lens.kt, Shaders.kt,
 * LiquidBottomTabs.kt and DampedDragAnimation.kt.
 */
final class LiquidNavPill implements Choreographer.FrameCallback {
    interface Host {
        void drawIcon(Canvas canvas, int index, float x, float y, float size, Paint paint);
        String label(int index);
        void onHover();
        void onChosen(int index);
        void onBarShift();
    }

    private static final int TABS = 3;
    private static final int SEARCH = 0;
    /** Measured in MagicOS's Phone app, whose bar is 52 dp high. */
    private static final float ICON_DP = 24f;
    private static final float ICON_Y_DP = 20f;
    private static final float LABEL_DP = 10f;
    private static final float LABEL_BASELINE_DP = 41.4f;
    private static final float TABS_INSET_DP = 9f;
    private static final float LENS_INSET_DP = 3f;
    private static final float LENS_GROWTH_DP = 16f;
    private static final float ICON_GROWTH = 0.12f;
    private static final float NUDGE_DP = 5f;
    private static final float SHADOW_DP = 12f;
    private static final long HOLD_MS = 90;
    /** The lens stays glass until it is this close to its tab, in tabs. */
    private static final float ARRIVED = 0.05f;
    private static final float STEP_SECONDS = 1f / 480f;

    private static final String LENS =
            "uniform shader content;\n"
            + "uniform float2 center;\n"
            + "uniform float2 halfSize;\n"
            + "uniform float depth;\n"
            + "uniform float bend;\n"
            + "uniform float press;\n"
            + "uniform float dp;\n"
            + "uniform float dark;\n"
            + "layout(color) uniform half4 rest;\n"
            + "float capsule(float2 p) {\n"
            + "    float2 q = abs(p) - (halfSize - float2(halfSize.y));\n"
            + "    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - halfSize.y;\n"
            + "}\n"
            + "float2 outward(float2 p) {\n"
            + "    float2 q = float2(max(abs(p.x) - (halfSize.x - halfSize.y), 0.0) * sign(p.x), p.y);\n"
            + "    return q / max(length(q), 0.001);\n"
            + "}\n"
            + "half4 main(float2 at) {\n"
            + "    float2 p = at - center;\n"
            + "    float sd = capsule(p);\n"
            + "    float shade = max(capsule(p - float2(0.0, 2.5 * dp)), 0.0) / (5.0 * dp);\n"
            + "    half4 shadow = half4(0.0, 0.0, 0.0, half(press * 0.12 * exp(-shade * shade)));\n"
            + "    float cover = clamp(0.5 - sd, 0.0, 1.0);\n"
            + "    if (cover <= 0.0) return shadow;\n"
            + "    float x = clamp(1.0 + min(sd, 0.0) / max(depth, 0.001), 0.0, 1.0);\n"
            + "    float2 normal = outward(p);\n"
            + "    float2 shift = -normal * (1.0 - sqrt(1.0 - x * x)) * bend;\n"
            + "    float2 fringe = shift * 0.06 * (p.x * p.y) / (halfSize.x * halfSize.y);\n"
            + "    half4 mid = content.eval(at + shift);\n"
            + "    half4 color = mid;\n"
            + "    if (x > 0.0) {\n"
            + "        half4 warm = content.eval(at + shift + fringe);\n"
            + "        half4 cold = content.eval(at + shift - fringe);\n"
            + "        color = half4(warm.r, mid.g, cold.b, max(mid.a, max(warm.a, cold.a)));\n"
            + "    }\n"
            + "    half glass = half(press * (dark > 0.5 ? 0.14 : 0.34));\n"
            + "    color += half4(glass) * (1.0 - color.a);\n"
            + "    half tint = rest.a * half(1.0 - press);\n"
            + "    color = half4(rest.rgb * tint, tint) + color * (1.0 - tint);\n"
            + "    float edge = -sd / dp;\n"
            + "    float light = pow(abs(dot(normal, float2(0.5, 0.866))), 1.5);\n"
            + "    half rim = half(press * (dark > 0.5 ? 0.55 : 0.92) * light * (1.0 - smoothstep(0.4, 1.5, edge)));\n"
            + "    half inner = half(press * 0.05 * exp(-edge * edge / 16.0));\n"
            + "    color.rgb *= 1.0 - inner;\n"
            + "    color = half4(rim) + color * (1.0 - rim);\n"
            + "    return mix(shadow, color, half(cover));\n"
            + "}\n";

    private static final class Spring {
        final float stiffness;
        final float damping;
        float value;
        float speed;
        float target;

        Spring(float stiffness, float dampingRatio, float value) {
            this.stiffness = stiffness;
            this.damping = 2f * dampingRatio * (float) Math.sqrt(stiffness);
            this.value = value;
            this.target = value;
        }

        void step(float seconds) {
            speed += (stiffness * (target - value) - damping * speed) * seconds;
            value += speed * seconds;
        }

        boolean settle() {
            if (Math.abs(target - value) > 0.0005f || Math.abs(speed) > 0.005f) return false;
            value = target;
            speed = 0f;
            return true;
        }
    }

    private final View view;
    private final Host host;
    private final float dp;
    private final int slop;
    private final Spring position;
    private final Spring press = new Spring(700f, 1f, 0f);
    private final Spring width = new Spring(250f, 0.6f, 0f);
    private final Spring height = new Spring(250f, 0.7f, 0f);
    private final Spring flow = new Spring(300f, 0.5f, 0f);
    private final Spring barShift = new Spring(260f, 0.72f, 0f);
    private final Spring[] springs;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hairline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private final RectF lens = new RectF();
    private final Path lensPath = new Path();
    private final RenderNode glass = new RenderNode("liquid-nav-lens");
    private final RuntimeShader shader = Build.VERSION.SDK_INT >= 33 ? new RuntimeShader(LENS) : null;
    private final Runnable hold = new Runnable() {
        @Override
        public void run() {
            grab(downX);
        }
    };
    private int selected;
    private int hovered;
    private float searchWidth = 1f;
    private float downX;
    private boolean held;
    private boolean releasing;
    private boolean running;
    private long lastFrame;
    private boolean dark;
    private int accent;
    private int surface;

    LiquidNavPill(View view, int selected, Host host) {
        this.view = view;
        this.host = host;
        this.selected = selected;
        dp = view.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        position = new Spring(1000f, 1f, selected);
        springs = new Spring[] {position, press, width, height, flow, barShift};
        icon.setTextAlign(Paint.Align.CENTER);
        icon.setTextSize(LABEL_DP * dp);
        icon.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        hairline.setStyle(Paint.Style.STROKE);
        hairline.setStrokeWidth(1f);
    }

    void setColors(boolean dark, int accent, int surface) {
        this.dark = dark;
        this.accent = accent;
        this.surface = surface;
    }

    /** 1: all three tabs; 0: Search is gone, as in the tab switcher. */
    void setSearchWidth(float fraction) {
        searchWidth = fraction;
    }

    void select(int index) {
        if (held || index == selected && position.target == index) return;
        selected = index;
        if (!view.isAttachedToWindow() || view.getWidth() == 0) {
            position.value = position.target = index;
            view.invalidate();
            return;
        }
        press();
        position.target = index;
        releasing = true;
    }

    void stop() {
        view.removeCallbacks(hold);
        Choreographer.getInstance().removeFrameCallback(this);
        running = false;
        held = false;
        position.target = selected;
        press.target = width.target = height.target = flow.target = barShift.target = 0f;
        for (Spring spring : springs) {
            spring.value = spring.target;
            spring.speed = 0f;
        }
        if (view.getTranslationX() != 0f) {
            view.setTranslationX(0f);
            host.onBarShift();
        }
    }

    boolean onTouch(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                view.getParent().requestDisallowInterceptTouchEvent(true);
                view.postDelayed(hold, HOLD_MS);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (held) {
                    follow(event.getX());
                } else if (Math.abs(event.getX() - downX) > slop) {
                    grab(event.getX());
                }
                return true;
            case MotionEvent.ACTION_UP:
                choose(Math.round(tabAt(event.getX())));
                return true;
            case MotionEvent.ACTION_CANCEL:
                letGo(selected);
                return true;
            default:
                return false;
        }
    }

    private void grab(float x) {
        view.removeCallbacks(hold);
        held = true;
        hovered = Math.round(position.value);
        press();
        follow(x);
    }

    private void follow(float x) {
        float minTab = searchWidth < 0.5f ? 1f : 0f;
        float maxTab = TABS - 1;
        float rawTab = 1f + (x - center(1)) / Math.max(1f, tabWidth());
        float clampedTab = clamp(rawTab, minTab, maxTab);
        float midTab = (minTab + maxTab) * 0.5f;
        float overscroll = rawTab - clampedTab;
        // Subtle 1:1 Phone-app underlying pill horizontal follow + gentle edge rubber-band during hold/drag
        barShift.target = clamp(((clampedTab - midTab) * 3.8f + overscroll * 6.5f) * dp, -7.5f * dp, 7.5f * dp);
        position.target = clampedTab;
        int tab = Math.round(position.target);
        if (tab != hovered) {
            hovered = tab;
            host.onHover();
        }
        run();
    }

    private void choose(int tab) {
        letGo(tab);
        host.onChosen(tab);
    }

    private void letGo(int tab) {
        view.removeCallbacks(hold);
        held = false;
        selected = tab;
        barShift.target = 0f;
        press();
        position.target = tab;
        releasing = true;
    }

    private void press() {
        releasing = false;
        press.target = width.target = height.target = 1f;
        run();
    }

    private void run() {
        if (running) return;
        running = true;
        lastFrame = 0;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    public void doFrame(long nanos) {
        if (!running) return;
        float seconds = lastFrame == 0 ? 1f / 120f : Math.min((nanos - lastFrame) / 1e9f, 1f / 30f);
        lastFrame = nanos;
        if (releasing && Math.abs(position.target - position.value) < ARRIVED && press.value > 0.5f) {
            releasing = false;
            press.target = width.target = height.target = 0f;
        }
        int steps = Math.max(1, Math.round(seconds / STEP_SECONDS));
        for (int i = 0; i < steps; i++) {
            flow.target = clamp(position.speed / 12f, -1f, 1f);
            for (Spring spring : springs) spring.step(seconds / steps);
        }
        boolean settled = !held && !releasing;
        for (Spring spring : springs) settled &= spring.settle();
        float nextTx = settled ? 0f : barShift.value;
        if (Math.abs(view.getTranslationX() - nextTx) > 0.1f) {
            view.setTranslationX(nextTx);
            host.onBarShift();
        }
        view.invalidate();
        running = !settled;
        if (running) Choreographer.getInstance().postFrameCallback(this);
    }

    void draw(Canvas canvas) {
        bar.set(0, 0, view.getWidth(), view.getHeight());
        placeLens();
        float progress = clamp(press.value, 0f, 1f);
        int rest = MiuixStyle.barSelection(dark);
        if (progress < 0.002f || shader == null || !canvas.isHardwareAccelerated()) {
            drawBar(canvas);
            fill.setColor(rest);
            canvas.drawRoundRect(lens, lens.height() / 2, lens.height() / 2, fill);
            drawIcons(canvas, false);
            return;
        }
        lensPath.rewind();
        lensPath.addRoundRect(lens, lens.height() / 2, lens.height() / 2, Path.Direction.CW);
        int saved = canvas.save();
        canvas.clipOutPath(lensPath);
        drawBar(canvas);
        drawIcons(canvas, false);
        canvas.restoreToCount(saved);
        drawGlass(canvas, progress, rest);
    }

    private void placeLens() {
        float tab = position.value;
        float x = tab < 1f ? mix(center(0), center(1), tab) : mix(center(1), center(2), tab - 1f);
        float stretch = Math.min(Math.abs(flow.value), 1f);
        float growth = LENS_GROWTH_DP * dp;
        float halfWidth = (tabWidth() + 2 * (TABS_INSET_DP - LENS_INSET_DP) * dp + growth * width.value) * (1f + 0.22f * stretch) / 2;
        float halfHeight = (bar.height() - 2 * LENS_INSET_DP * dp + growth * height.value) * (1f - 0.12f * stretch) / 2;
        lens.set(x - halfWidth, bar.centerY() - halfHeight, x + halfWidth, bar.centerY() + halfHeight);
    }

    private void drawGlass(Canvas canvas, float progress, int rest) {
        float margin = SHADOW_DP * dp;
        int left = (int) Math.floor(lens.left - margin);
        int top = (int) Math.floor(lens.top - margin);
        glass.setPosition(left, top, (int) Math.ceil(lens.right + margin), (int) Math.ceil(lens.bottom + margin));
        shader.setFloatUniform("center", lens.centerX() - left, lens.centerY() - top);
        shader.setFloatUniform("halfSize", lens.width() / 2, lens.height() / 2);
        shader.setFloatUniform("depth", 7.5f * dp * progress);
        shader.setFloatUniform("bend", 3.8f * dp * progress);
        shader.setFloatUniform("press", progress);
        shader.setFloatUniform("dp", dp);
        shader.setFloatUniform("dark", dark ? 1f : 0f);
        shader.setColorUniform("rest", rest);
        glass.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"));
        Canvas inside = glass.beginRecording();
        inside.translate(-left, -top);
        drawBar(inside);
        drawIcons(inside, true);
        glass.endRecording();
        canvas.drawRenderNode(glass);
    }

    private void drawBar(Canvas canvas) {
        float radius = bar.height() / 2;
        fill.setColor(surface);
        canvas.drawRoundRect(bar, radius, radius, fill);
        hairline.setColor(dark ? 0x22FFFFFF : 0x14000000);
        canvas.drawRoundRect(0.5f, 0.5f, bar.right - 0.5f, bar.bottom - 0.5f, radius, radius, hairline);
    }

    /** Inside the lens every icon has the accent colour and is larger; outside only the active one, and only at rest. */
    private void drawIcons(Canvas canvas, boolean inLens) {
        float progress = clamp(press.value, 0f, 1f);
        for (int tab = 0; tab < TABS; tab++) {
            float alpha = tab == SEARCH ? clamp(1f - (1f - searchWidth) * 2.1f, 0f, 1f) : 1f;
            if (alpha < 0.02f) continue;
            float distance = (center(tab) - lens.centerX()) / tabWidth();
            float near = (float) Math.exp(-2f * distance * distance);
            boolean active = inLens || progress < 0.002f && tab == selected;
            icon.setColor(active ? accent : MiuixStyle.barIcon(dark));
            icon.setAlpha(Math.round(255 * alpha));
            float scale = (1f + (inLens ? ICON_GROWTH * progress * near : 0f)) * (0.72f + 0.28f * alpha);
            int saved = canvas.save();
            canvas.translate(center(tab) + NUDGE_DP * dp * flow.value * near, bar.centerY());
            canvas.scale(scale, scale);
            canvas.translate(0f, -bar.centerY());
            host.drawIcon(canvas, tab, 0f, ICON_Y_DP * dp, ICON_DP * dp, icon);
            canvas.drawText(host.label(tab), 0f, LABEL_BASELINE_DP * dp, icon);
            canvas.restoreToCount(saved);
        }
    }

    private float tabWidth() {
        return (view.getWidth() - 2 * TABS_INSET_DP * dp) / (searchWidth + 2f);
    }

    private float center(int tab) {
        return TABS_INSET_DP * dp + tabWidth() * (tab == SEARCH ? searchWidth / 2 : searchWidth + tab - 0.5f);
    }

    private float tabAt(float x) {
        return clamp(1f + (x - center(1)) / tabWidth(), searchWidth < 0.5f ? 1f : 0f, TABS - 1);
    }

    private static float mix(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    private static float clamp(float value, float low, float high) {
        return Math.max(low, Math.min(high, value));
    }
}
