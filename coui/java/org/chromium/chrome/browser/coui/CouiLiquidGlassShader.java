package org.chromium.chrome.browser.coui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.util.Log;
import android.view.View;
import java.util.WeakHashMap;

/**
 * Real Android 13+ (API 33+) AGSL RuntimeShader Liquid Glass Optics Engine for OBreeze Browser,
 * adapted from Kyant0/AndroidLiquidGlass (RoundedRectRefractionWithDispersion + DefaultHighlight):
 *
 *  1. True Rounded-Rect SDF optical lens refraction (circleMap curved bezel magnification +
 *     radial convex depth curvature) with 7-band spectral chromatic dispersion along curved edges.
 *  2. True SDF-gradient directional specular glass edge rim lighting (dual-angle key + bounce
 *     highlights + subtle Fresnel prism sheen, zero flat 1D LinearGradient artifacts).
 *  3. Zero idle CPU/GPU overhead: RuntimeShaders & per-piece RenderNodes are cached cleanly
 *     (zero allocation in onDraw, zero time uniforms, zero polling).
 */
public final class CouiLiquidGlassShader {
    private static final String TAG = "CouiLiquidGlass";

    private static final String ROUNDED_RECT_SDF_AGSL =
            "float sdRoundedRect(float2 coord, float2 halfSize, float radius) {\n"
            + "    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n"
            + "    float outside = length(max(cornerCoord, 0.0)) - radius;\n"
            + "    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);\n"
            + "    return outside + inside;\n"
            + "}\n"
            + "float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {\n"
            + "    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n"
            + "    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {\n"
            + "        float2 mc = max(cornerCoord, 0.0);\n"
            + "        float l = max(length(mc), 1e-4);\n"
            + "        return sign(coord) * (mc / l);\n"
            + "    } else {\n"
            + "        float gradX = step(cornerCoord.y, cornerCoord.x);\n"
            + "        return sign(coord) * float2(gradX, 1.0 - gradX);\n"
            + "    }\n"
            + "}\n"
            + "float circleMap(float x) {\n"
            + "    float xc = clamp(x, 0.0, 1.0);\n"
            + "    return 1.0 - sqrt(max(0.0, 1.0 - xc * xc));\n"
            + "}\n";

    /**
     * Real AGSL Liquid Glass lens refraction + 7-band spectral chromatic dispersion
     * (adapted from Kyant0/AndroidLiquidGlass RoundedRectRefractionWithDispersionShaderString).
     */
    private static final String REFRACTION_DISPERSION_AGSL =
            "uniform shader content;\n"
            + "uniform float2 size;\n"
            + "uniform float radius;\n"
            + "uniform float refractionHeight;\n"
            + "uniform float refractionAmount;\n"
            + "uniform float depthEffect;\n"
            + "uniform float chromaticAberration;\n"
            + ROUNDED_RECT_SDF_AGSL
            + "half4 sampleClamped(float2 p) {\n"
            + "    float2 cp = clamp(p, float2(0.5), max(float2(0.5), size - float2(0.5)));\n"
            + "    return content.eval(cp);\n"
            + "}\n"
            + "half4 main(float2 coord) {\n"
            + "    float2 halfSize = max(size * 0.5, float2(1.0));\n"
            + "    float2 centeredCoord = coord - halfSize;\n"
            + "    float r = min(radius, min(halfSize.x, halfSize.y));\n"
            + "    float sd = sdRoundedRect(centeredCoord, halfSize, r);\n"
            + "    if (sd > 0.5) {\n"
            + "        return half4(0.0);\n"
            + "    }\n"
            + "    float edgeDepth = -min(sd, 0.0);\n"
            + "    if (edgeDepth >= refractionHeight) {\n"
            + "        // Subtle convex lens magnification across glass interior\n"
            + "        float2 centerShift = centeredCoord * (-0.018 * depthEffect);\n"
            + "        return sampleClamped(coord + centerShift);\n"
            + "    }\n"
            + "    float d = circleMap(1.0 - edgeDepth / max(refractionHeight, 1.0)) * refractionAmount;\n"
            + "    float gradRadius = min(r * 1.5, min(halfSize.x, halfSize.y));\n"
            + "    float2 baseGrad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);\n"
            + "    float cLen = max(length(centeredCoord), 1e-3);\n"
            + "    float2 radial = centeredCoord / cLen;\n"
            + "    float2 grad = normalize(baseGrad + depthEffect * radial);\n"
            + "    float2 refractedCoord = coord - d * grad;\n"
            + "    float dispFactor = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / max(halfSize.x * halfSize.y, 1.0));\n"
            + "    float2 dispersed = d * grad * dispFactor;\n"
            + "    half4 color = half4(0.0);\n"
            + "    half4 cRed    = sampleClamped(refractedCoord + dispersed);\n"
            + "    half4 cOrange = sampleClamped(refractedCoord + dispersed * 0.6667);\n"
            + "    half4 cYellow = sampleClamped(refractedCoord + dispersed * 0.3333);\n"
            + "    half4 cGreen  = sampleClamped(refractedCoord);\n"
            + "    half4 cCyan   = sampleClamped(refractedCoord - dispersed * 0.3333);\n"
            + "    half4 cBlue   = sampleClamped(refractedCoord - dispersed * 0.6667);\n"
            + "    half4 cPurple = sampleClamped(refractedCoord - dispersed);\n"
            + "    color.r = (cRed.r + cOrange.r + cYellow.r) / 3.5 + cPurple.r / 7.0;\n"
            + "    color.g = cOrange.g / 7.0 + (cYellow.g + cGreen.g + cCyan.g) / 3.5;\n"
            + "    color.b = (cCyan.b + cBlue.b + cPurple.b) / 3.0;\n"
            + "    color.a = (cRed.a + cOrange.a + cYellow.a + cGreen.a + cCyan.a + cBlue.a + cPurple.a) / 7.0;\n"
            + "    return color;\n"
            + "}\n";

    /**
     * Real AGSL SDF-normal directional Specular Glass Edge Rim + subtle Fresnel inner bezel
     * (adapted from Kyant0/AndroidLiquidGlass DefaultHighlightShaderString + AmbientHighlightShaderString).
     */
    private static final String SPECULAR_GLASS_RIM_AGSL =
            "uniform float2 size;\n"
            + "uniform float2 origin;\n"
            + "uniform float radius;\n"
            + "uniform float rimWidth;\n"
            + "uniform float isDark;\n"
            + ROUNDED_RECT_SDF_AGSL
            + "half4 main(float2 fragCoord) {\n"
            + "    float2 local = fragCoord - origin;\n"
            + "    float2 halfSize = max(size * 0.5, float2(1.0));\n"
            + "    float2 centered = local - halfSize;\n"
            + "    float r = min(radius, min(halfSize.x, halfSize.y));\n"
            + "    float sd = sdRoundedRect(centered, halfSize, r);\n"
            + "    // Strictly mask to crisp inner glass bevel + soft 3px Fresnel inner halo\n"
            + "    float outerMask = 1.0 - smoothstep(-0.6, 0.7, sd);\n"
            + "    if (outerMask <= 0.001) return half4(0.0);\n"
            + "    float edgeDist = max(-sd, 0.0);\n"
            + "    float rimBand = (1.0 - smoothstep(rimWidth * 0.45, rimWidth * 1.45, edgeDist)) * outerMask;\n"
            + "    float innerFresnel = exp(-pow(edgeDist / max(rimWidth * 4.5, 4.0), 2.0)) * outerMask;\n"
            + "    float gradRadius = min(r * 1.5, min(halfSize.x, halfSize.y));\n"
            + "    float2 grad = gradSdRoundedRect(centered, halfSize, gradRadius);\n"
            + "    // Primary top-left key light (-135 deg) + crisp bottom-right bounce specular (+45 deg)\n"
            + "    float2 keyDir = float2(-0.7071, -0.7071);\n"
            + "    float d = dot(grad, keyDir);\n"
            + "    float keySpec = pow(max(d, 0.0), 1.65);\n"
            + "    float bounceSpec = pow(max(-d, 0.0), 2.10) * 0.68;\n"
            + "    float baseAmbient = 0.24;\n"
            + "    float rimIntensity = clamp(baseAmbient + keySpec * 0.92 + bounceSpec, 0.0, 1.0);\n"
            + "    // Subtle cool calm-blue glass chromatic tint along curved specular rim\n"
            + "    float3 specTint = (isDark > 0.5)\n"
            + "        ? mix(float3(0.76, 0.88, 1.00), float3(1.00, 1.00, 1.00), keySpec)\n"
            + "        : mix(float3(0.86, 0.92, 0.99), float3(1.00, 1.00, 1.00), keySpec);\n"
            + "    float rimAlpha = rimBand * rimIntensity * (isDark > 0.5 ? 0.68 : 0.94);\n"
            + "    float fresnelAlpha = innerFresnel * (0.06 + 0.09 * keySpec) * (isDark > 0.5 ? 0.55 : 0.72);\n"
            + "    float a = clamp(rimAlpha + fresnelAlpha, 0.0, 1.0);\n"
            + "    return half4(specTint * a, a);\n"
            + "}\n";

    /**
     * Direct BitmapShader-backed AGSL Liquid Glass Refraction + Dispersion shader for NTP Search Pill
     * & NTP 58dp Shortcut Circles (refracts active Calm-Blue Wallpaper directly with zero RenderNode copy!).
     */
    private static final String WALLPAPER_GLASS_REFRACT_AGSL =
            "uniform shader bgShader;\n"
            + "uniform float2 size;\n"
            + "uniform float2 origin;\n"
            + "uniform float radius;\n"
            + "uniform float refractionHeight;\n"
            + "uniform float refractionAmount;\n"
            + "uniform float depthEffect;\n"
            + "uniform float chromaticAberration;\n"
            + ROUNDED_RECT_SDF_AGSL
            + "half4 main(float2 fragCoord) {\n"
            + "    float2 local = fragCoord - origin;\n"
            + "    float2 halfSize = max(size * 0.5, float2(1.0));\n"
            + "    float2 centered = local - halfSize;\n"
            + "    float r = min(radius, min(halfSize.x, halfSize.y));\n"
            + "    float sd = sdRoundedRect(centered, halfSize, r);\n"
            + "    float mask = 1.0 - smoothstep(-0.7, 0.7, sd);\n"
            + "    if (mask <= 0.001) return half4(0.0);\n"
            + "    float edgeDepth = max(-sd, 0.0);\n"
            + "    float2 refrCoord = fragCoord;\n"
            + "    float2 disp = float2(0.0);\n"
            + "    if (edgeDepth < refractionHeight) {\n"
            + "        float d = circleMap(1.0 - edgeDepth / max(refractionHeight, 1.0)) * refractionAmount;\n"
            + "        float gradRadius = min(r * 1.5, min(halfSize.x, halfSize.y));\n"
            + "        float2 baseGrad = gradSdRoundedRect(centered, halfSize, gradRadius);\n"
            + "        float cLen = max(length(centered), 1e-3);\n"
            + "        float2 grad = normalize(baseGrad + depthEffect * (centered / cLen));\n"
            + "        refrCoord = fragCoord - d * grad;\n"
            + "        float dispFactor = chromaticAberration * ((centered.x * centered.y) / max(halfSize.x * halfSize.y, 1.0));\n"
            + "        disp = d * grad * dispFactor;\n"
            + "    } else {\n"
            + "        refrCoord = fragCoord - centered * (0.015 * depthEffect);\n"
            + "    }\n"
            + "    half4 cR = bgShader.eval(refrCoord + disp);\n"
            + "    half4 cG = bgShader.eval(refrCoord);\n"
            + "    half4 cB = bgShader.eval(refrCoord - disp);\n"
            + "    half3 rgb = half3(cR.r, cG.g, cB.b);\n"
            + "    return half4(rgb * mask, mask);\n"
            + "}\n";

    private static boolean sShaderFailed = false;
    private static RuntimeShader sRimShader = null;
    private static final Paint sRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final WeakHashMap<View, PieceRefractHolder> sPieceHolders = new WeakHashMap<>();

    // Cached wallpaper glass shader state for NTP Search Pill & NTP Shortcut Circles
    private static RuntimeShader sWpGlassShader = null;
    private static final Paint sWpGlassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static Bitmap sCachedWpRef = null;
    private static BitmapShader sCachedWpShader = null;
    private static final Matrix sWpMatrix = new Matrix();
    private static final int[] sTmpLoc = new int[2];

    private CouiLiquidGlassShader() {}

    public static boolean isAvailable() {
        return Build.VERSION.SDK_INT >= 33 && !sShaderFailed;
    }

    private static final class PieceRefractHolder {
        final RenderNode node;
        final RuntimeShader shader;
        int lastW = -1, lastH = -1;
        float lastR = -1f;
        boolean lastDark = false;

        PieceRefractHolder() {
            this.node = new RenderNode("coui-liquid-refract");
            this.shader = new RuntimeShader(REFRACTION_DISPERSION_AGSL);
        }
    }

    /**
     * Draws a live blurred RenderNode backdrop through a cached per-piece GPU AGSL
     * Liquid Glass Refraction + 7-Band Chromatic Dispersion RenderEffect!
     * Returns true when hardware AGSL refraction succeeded; caller falls back to plain clip if false.
     */
    public static boolean drawRefractedBackdrop(
            Canvas canvas,
            View pieceView,
            RenderNode backdropNode,
            int backdropSrcX,
            int backdropSrcY,
            float backdropScale,
            int pieceWinX,
            int pieceWinY,
            RectF clipRect,
            float radiusPx,
            boolean isDark) {
        if (!isAvailable() || canvas == null || !canvas.isHardwareAccelerated()
                || pieceView == null || backdropNode == null || !backdropNode.hasDisplayList()) {
            return false;
        }
        int w = pieceView.getWidth();
        int h = pieceView.getHeight();
        if (w <= 4 || h <= 4) return false;
        float sx = pieceView.getScaleX();
        float sy = pieceView.getScaleY();
        if (sx <= 0.05f || sy <= 0.05f) return false;

        try {
            PieceRefractHolder holder = sPieceHolders.get(pieceView);
            if (holder == null) {
                holder = new PieceRefractHolder();
                sPieceHolders.put(pieceView, holder);
            }
            float density = pieceView.getResources().getDisplayMetrics().density;
            float minSide = Math.min(w, h);
            // Scale refraction band cleanly to piece size (14-20dp on pills/circles, 22dp on flyout cards)
            float refractH = Math.min(minSide * 0.42f, Math.max(12f * density, Math.min(22f * density, minSide * 0.30f)));
            float refractAmt = Math.min(20f * density, refractH * 0.92f);
            float depth = 0.22f;
            float chroma = isDark ? 0.46f : 0.36f;

            holder.node.setPosition(0, 0, w, h);
            Canvas rec = holder.node.beginRecording(w, h);
            try {
                rec.scale(1f / sx, 1f / sy);
                rec.translate(backdropSrcX - pieceWinX, backdropSrcY - pieceWinY);
                rec.scale(1f / backdropScale, 1f / backdropScale);
                rec.drawRenderNode(backdropNode);
            } finally {
                holder.node.endRecording();
            }

            if (w != holder.lastW || h != holder.lastH || Math.abs(radiusPx - holder.lastR) > 0.5f || isDark != holder.lastDark) {
                holder.shader.setFloatUniform("size", (float) w, (float) h);
                holder.shader.setFloatUniform("radius", radiusPx);
                holder.shader.setFloatUniform("refractionHeight", refractH);
                holder.shader.setFloatUniform("refractionAmount", refractAmt);
                holder.shader.setFloatUniform("depthEffect", depth);
                holder.shader.setFloatUniform("chromaticAberration", chroma);
                holder.node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(holder.shader, "content"));
                holder.lastW = w;
                holder.lastH = h;
                holder.lastR = radiusPx;
                holder.lastDark = isDark;
            }
            canvas.drawRenderNode(holder.node);
            return true;
        } catch (Throwable t) {
            sShaderFailed = true;
            Log.w(TAG, "AGSL drawRefractedBackdrop fallback", t);
            return false;
        }
    }

    /**
     * Creates a chained RenderEffect adding AGSL Liquid Glass lens refraction + chromatic dispersion
     * onto an existing blur+vibrancy RenderEffect (used by OplusViewBackgroundRenderEffect).
     */
    public static RenderEffect chainRefractionEffect(
            Context ctx, RenderEffect inputEffect, int w, int h, float radiusPx, boolean isDark) {
        if (!isAvailable() || inputEffect == null || w <= 4 || h <= 4) {
            return inputEffect;
        }
        try {
            float density = ctx.getResources().getDisplayMetrics().density;
            float minSide = Math.min(w, h);
            float refractH = Math.min(minSide * 0.40f, 18f * density);
            float refractAmt = Math.min(18f * density, refractH * 0.88f);
            RuntimeShader rs = new RuntimeShader(REFRACTION_DISPERSION_AGSL);
            rs.setFloatUniform("size", (float) w, (float) h);
            rs.setFloatUniform("radius", radiusPx);
            rs.setFloatUniform("refractionHeight", refractH);
            rs.setFloatUniform("refractionAmount", refractAmt);
            rs.setFloatUniform("depthEffect", 0.20f);
            rs.setFloatUniform("chromaticAberration", isDark ? 0.42f : 0.34f);
            RenderEffect refract = RenderEffect.createRuntimeShaderEffect(rs, "content");
            return RenderEffect.createChainEffect(refract, inputEffect);
        } catch (Throwable t) {
            Log.w(TAG, "chainRefractionEffect fallback", t);
            return inputEffect;
        }
    }

    /**
     * Draws true AGSL SDF-normal directional Specular Glass Edge Rim lighting
     * (adapted from Kyant0/AndroidLiquidGlass DefaultHighlightShaderString).
     * Works over EVERY floating glass view (both RenderNode backdrop and SurfaceControl web blur).
     */
    public static boolean drawSpecularGlassRim(
            Canvas canvas, RectF rect, float radiusPx, boolean isDark, float rimWidthPx) {
        if (!isAvailable() || canvas == null || !canvas.isHardwareAccelerated() || rect == null) {
            return false;
        }
        float w = rect.width();
        float h = rect.height();
        if (w <= 4f || h <= 4f) return false;
        try {
            if (sRimShader == null) {
                sRimShader = new RuntimeShader(SPECULAR_GLASS_RIM_AGSL);
            }
            sRimShader.setFloatUniform("size", w, h);
            sRimShader.setFloatUniform("origin", rect.left, rect.top);
            sRimShader.setFloatUniform("radius", radiusPx);
            sRimShader.setFloatUniform("rimWidth", Math.max(1.5f, rimWidthPx));
            sRimShader.setFloatUniform("isDark", isDark ? 1.0f : 0.0f);
            sRimPaint.setShader(sRimShader);
            canvas.drawRoundRect(rect, radiusPx, radiusPx, sRimPaint);
            return true;
        } catch (Throwable t) {
            sShaderFailed = true;
            Log.w(TAG, "AGSL drawSpecularGlassRim fallback", t);
            return false;
        }
    }

    /**
     * Draws live AGSL Liquid Glass Refraction + Chromatic Dispersion of the active Calm-Blue
     * NTP Wallpaper directly through NTP Search Pill & NTP 58dp Shortcut Circles with zero
     * extra RenderNode passes and 0.00% idle CPU.
     */
    public static boolean drawRefractedWallpaperGlass(
            Canvas canvas, View hostView, RectF rect, float radiusPx, boolean isDark) {
        if (!isAvailable() || canvas == null || !canvas.isHardwareAccelerated()
                || hostView == null || rect == null) {
            return false;
        }
        Context ctx = hostView.getContext();
        Bitmap wp = ObreezeCustomizeEngine.getActiveWallpaperForGlass(ctx, isDark);
        if (wp == null || wp.isRecycled()) return false;
        float w = rect.width();
        float h = rect.height();
        if (w <= 4f || h <= 4f) return false;

        try {
            if (sCachedWpRef != wp || sCachedWpShader == null) {
                sCachedWpRef = wp;
                sCachedWpShader = new BitmapShader(wp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            }
            if (sWpGlassShader == null) {
                sWpGlassShader = new RuntimeShader(WALLPAPER_GLASS_REFRACT_AGSL);
            }
            // Map screen coordinates of this pill/circle onto full-bleed center-cropped wallpaper bitmap
            View root = hostView.getRootView();
            int rootW = (root != null && root.getWidth() > 0) ? root.getWidth() : ctx.getResources().getDisplayMetrics().widthPixels;
            int rootH = (root != null && root.getHeight() > 0) ? root.getHeight() : ctx.getResources().getDisplayMetrics().heightPixels;
            hostView.getLocationInWindow(sTmpLoc);
            float bw = wp.getWidth();
            float bh = wp.getHeight();
            float scale = Math.max(rootW / bw, rootH / bh);
            float wpOffX = (rootW - bw * scale) * 0.5f;
            float wpOffY = (rootH - bh * scale) * 0.5f;

            sWpMatrix.reset();
            sWpMatrix.setScale(scale, scale);
            sWpMatrix.postTranslate(wpOffX - sTmpLoc[0], wpOffY - sTmpLoc[1]);
            sCachedWpShader.setLocalMatrix(sWpMatrix);

            float density = ctx.getResources().getDisplayMetrics().density;
            float minSide = Math.min(w, h);
            float refractH = Math.min(minSide * 0.44f, 16f * density);
            float refractAmt = Math.min(18f * density, refractH * 0.90f);

            sWpGlassShader.setInputShader("bgShader", sCachedWpShader);
            sWpGlassShader.setFloatUniform("size", w, h);
            sWpGlassShader.setFloatUniform("origin", rect.left, rect.top);
            sWpGlassShader.setFloatUniform("radius", radiusPx);
            sWpGlassShader.setFloatUniform("refractionHeight", refractH);
            sWpGlassShader.setFloatUniform("refractionAmount", refractAmt);
            sWpGlassShader.setFloatUniform("depthEffect", 0.24f);
            sWpGlassShader.setFloatUniform("chromaticAberration", isDark ? 0.48f : 0.38f);
            sWpGlassPaint.setShader(sWpGlassShader);
            canvas.drawRoundRect(rect, radiusPx, radiusPx, sWpGlassPaint);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "AGSL drawRefractedWallpaperGlass fallback", t);
            return false;
        }
    }
}
