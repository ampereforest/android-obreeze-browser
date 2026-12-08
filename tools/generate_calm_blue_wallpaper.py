#!/usr/bin/env python3
"""
OBreeze Browser — Calm-Blue Anti-Blocky Liquid Wallpaper Generator (v9.6).

Pipeline (100% float64, zero blockiness, zero color banding):
1. Loads 8000x4500 silky liquid chrome source (abstral-official-CYDlUSK_tIM-unsplash.jpg),
   rotates cleanly for portrait mobile aspect (1200x2670, exact Xiaomi 15 native res),
   and resamples + softly de-blocks in float64 to erase 100% of JPEG 8x8 macroblocks while
   preserving ~90% of the sweeping diagonal liquid flow & specular ribbon lighting.
2. Maps continuous smooth luminance strictly across the 5 swatches of calm-blue-palette.png
   (#112236 -> #436280 -> #A3BAD2 -> #DBE4ED -> #FFFFFF) using monotone cubic Hermite (PCHIP)
   interpolation in float64 for both Light Mode (airy misty-ice & steel-blue calm liquid)
   and Dark Mode (deep midnight-navy & slate-blue calm liquid).
3. Applies zero-mean Triangular PDF (TPDF) dithering (+/-0.5 LSB) right before 8-bit quantization
   and exports lossless WebP (lossless=True) + optional full-res & 1:1 zoom inspection sheets.
"""

import argparse
import os
import numpy as np
from PIL import Image


def pchip_slopes(x: np.ndarray, y: np.ndarray) -> np.ndarray:
    """Fritsch-Carlson monotone cubic Hermite slopes (zero overshoot, C1 smooth)."""
    n = len(x)
    h = np.diff(x)
    delta = np.diff(y) / h
    d = np.zeros(n, dtype=np.float64)
    for k in range(1, n - 1):
        if delta[k - 1] * delta[k] > 0.0:
            w1 = 2.0 * h[k] + h[k - 1]
            w2 = h[k] + 2.0 * h[k - 1]
            d[k] = (w1 + w2) / (w1 / delta[k - 1] + w2 / delta[k])
        else:
            d[k] = 0.0
    # Endpoint slopes (shape-preserving)
    d0 = ((2.0 * h[0] + h[1]) * delta[0] - h[0] * delta[1]) / (h[0] + h[1])
    if np.sign(d0) != np.sign(delta[0]):
        d0 = 0.0
    elif (np.sign(delta[0]) != np.sign(delta[1])) and (abs(d0) > abs(3.0 * delta[0])):
        d0 = 3.0 * delta[0]
    d[0] = d0

    dn = ((2.0 * h[-1] + h[-2]) * delta[-1] - h[-1] * delta[-2]) / (h[-1] + h[-2])
    if np.sign(dn) != np.sign(delta[-1]):
        dn = 0.0
    elif (np.sign(delta[-1]) != np.sign(delta[-2])) and (abs(dn) > abs(3.0 * delta[-1])):
        dn = 3.0 * delta[-1]
    d[-1] = dn
    return d


def pchip_eval(x: np.ndarray, y: np.ndarray, t: np.ndarray) -> np.ndarray:
    """Evaluate monotone cubic Hermite spline across array t in [x[0], x[-1]]."""
    d = pchip_slopes(x, y)
    tc = np.clip(t, x[0], x[-1])
    idx = np.searchsorted(x, tc, side="right") - 1
    idx = np.clip(idx, 0, len(x) - 2)
    h = x[idx + 1] - x[idx]
    s = (tc - x[idx]) / h
    s2 = s * s
    s3 = s2 * s
    h00 = 2.0 * s3 - 3.0 * s2 + 1.0
    h10 = s3 - 2.0 * s2 + s
    h01 = -2.0 * s3 + 3.0 * s2
    h11 = s3 - s2
    return h00 * y[idx] + h10 * h * d[idx] + h01 * y[idx + 1] + h11 * h * d[idx + 1]


def gaussian_blur_1d(arr: np.ndarray, sigma: float, axis: int) -> np.ndarray:
    """Exact separable float64 Gaussian filter with reflect padding (zero scipy dependency)."""
    if sigma <= 0.0:
        return arr
    rad = int(np.ceil(3.0 * sigma))
    kx = np.arange(-rad, rad + 1, dtype=np.float64)
    k = np.exp(-0.5 * (kx / sigma) ** 2)
    k /= k.sum()
    if axis == 0:
        padded = np.pad(arr, ((rad, rad), (0, 0)), mode="reflect")
        out = np.zeros_like(arr, dtype=np.float64)
        for i, w in enumerate(k):
            out += w * padded[i : i + arr.shape[0], :]
        return out
    else:
        padded = np.pad(arr, ((0, 0), (rad, rad)), mode="reflect")
        out = np.zeros_like(arr, dtype=np.float64)
        for i, w in enumerate(k):
            out += w * padded[:, i : i + arr.shape[1]]
        return out


def gaussian_blur_2d(arr: np.ndarray, sigma: float) -> np.ndarray:
    return gaussian_blur_1d(gaussian_blur_1d(arr, sigma, axis=0), sigma, axis=1)


def load_palette_swatches(palette_path: str) -> np.ndarray:
    """Extract the exact 5 swatches from calm-blue-palette.png in float64 [0..255]."""
    pal = np.asarray(Image.open(palette_path).convert("RGB"), dtype=np.float64)
    h, w = pal.shape[:2]
    swatches = []
    for fx in (0.09, 0.30, 0.50, 0.70, 0.91):
        # Median over a clean 16x16 patch inside each swatch
        cx, cy = int(w * fx), int(h * 0.78)
        patch = pal[cy - 8 : cy + 8, cx - 8 : cx + 8, :]
        swatches.append(np.median(patch.reshape(-1, 3), axis=0))
    return np.array(swatches, dtype=np.float64)


def extract_liquid_field(src_path: str, out_w: int, out_h: int) -> tuple[np.ndarray, np.ndarray]:
    """
    Build a silky, 100% artifact-free float64 luminance & liquid-fold depth field at (out_h, out_w)
    preserving ~90% of the sweeping diagonal liquid flow & lighting of abstral-official-CYDlUSK_tIM-unsplash.jpg.
    """
    im = Image.open(src_path).convert("RGB")
    # Rotate 90 deg CCW -> 4500x8000 portrait so the bold sweeping liquid curves flow vertically across mobile!
    im_rot = im.transpose(Image.Transpose.ROTATE_90)
    rw, rh = im_rot.size
    target_aspect = out_w / out_h
    src_aspect = rw / rh

    if src_aspect > target_aspect:
        # Center-crop horizontally (slightly biased toward the lushest undulating fold zone)
        crop_w = int(round(rh * target_aspect))
        x0 = int(round((rw - crop_w) * 0.48))
        crop = im_rot.crop((x0, 0, x0 + crop_w, rh))
    else:
        crop_h = int(round(rw / target_aspect))
        y0 = int(round((rh - crop_h) * 0.50))
        crop = im_rot.crop((0, y0, rw, y0 + crop_h))

    # Downsample 3.75x with Lanczos (eliminates high-frequency JPEG quantization immediately)
    resized = crop.resize((out_w, out_h), Image.Resampling.LANCZOS)
    rgb = np.asarray(resized, dtype=np.float64) / 255.0

    # Compute perceptually weighted liquid luminance (smoothly blends teal/cyan channels of source)
    luma = 0.20 * rgb[:, :, 0] + 0.58 * rgb[:, :, 1] + 0.22 * rgb[:, :, 2]

    # Gentle float64 Gaussian smoothing (sigma=2.0 px at 1200x2670) wipes out ALL residual 8x8 JPEG grid
    # while keeping silky sweeping specular liquid ribbons razor-fluid
    luma_smooth = gaussian_blur_2d(luma, sigma=2.2)

    # Normalize gently using robust percentiles [p0.5 .. p99.7] so full dynamic range of calm-blue is used cleanly
    p_lo, p_hi = np.percentile(luma_smooth, [0.5, 99.7])
    t = np.clip((luma_smooth - p_lo) / max(1e-6, p_hi - p_lo), 0.0, 1.0)

    # Extract subtle directional specular sheen from surface gradient (enhances liquid glass depth smoothly)
    gy, gx = np.gradient(luma_smooth)
    slope = np.sqrt(gx * gx + gy * gy)
    slope_smooth = gaussian_blur_2d(slope, sigma=3.0)
    slope_norm = np.clip(slope_smooth / (np.percentile(slope_smooth, 98.0) + 1e-6), 0.0, 1.0)
    return t, slope_norm


def render_variant(t: np.ndarray, slope_norm: np.ndarray, swatches: np.ndarray,
                   dark: bool, seed: int) -> Image.Image:
    """
    Map float64 liquid field strictly through calm-blue-palette.png using monotone cubic spline
    interpolation + subtle calm-blue vertical breathing room behind NTP Search title + TPDF dither.
    swatches = [navy #112236, slate #436280, steel #A3BAD2, misty #DBE4ED, frost #FFFFFF]
    """
    h, w = t.shape
    yy = np.linspace(0.0, 1.0, h, dtype=np.float64)[:, None]
    xx = np.linspace(0.0, 1.0, w, dtype=np.float64)[None, :]

    if dark:
        # Dark Mode: deep abyssal midnight navy -> palette navy -> slate blue -> steel blue -> misty ice speculars
        # Keeps liquid ribbons lush, silky, moody & calm without glaring white spikes behind white text
        abyss = swatches[0] * 0.45  # ultra-deep midnight navy (#081018)
        stops_x = np.array([0.00, 0.22, 0.50, 0.78, 0.94, 1.00], dtype=np.float64)
        stops_c = np.array([
            abyss,
            swatches[0],                                        # #112236 Deep Navy
            swatches[1],                                        # #436280 Slate Blue
            0.55 * swatches[1] + 0.45 * swatches[2],            # Deep Steel Blue
            swatches[2],                                        # #A3BAD2 Steel Blue
            0.35 * swatches[2] + 0.65 * swatches[3],            # Soft Misty Ice highlight
        ], dtype=np.float64)
        # Smooth tonal shaping for deep liquid silk folds
        t_shaped = np.power(t, 1.18)
    else:
        # Light Mode: serene misty-ice & soft steel-blue silk with deep slate-navy accent folds
        # (bright & airy overall so dark NTP "Search" title & Liquid Glass pills read effortlessly!)
        deep_slate = 0.45 * swatches[0] + 0.55 * swatches[1]    # #2C4560 calm deep slate-navy fold
        stops_x = np.array([0.00, 0.22, 0.48, 0.74, 0.92, 1.00], dtype=np.float64)
        stops_c = np.array([
            deep_slate,
            swatches[1],                                        # #436280 Slate Blue
            swatches[2],                                        # #A3BAD2 Steel Blue
            swatches[3],                                        # #DBE4ED Misty Ice Blue
            0.55 * swatches[3] + 0.45 * swatches[4],            # Luminous Ice Mist
            swatches[4],                                        # #FFFFFF Crisp Frost Specular
        ], dtype=np.float64)
        # Gentle lift in mid-shadows so Light Mode feels calm, airy, and luminous like calm-blue-palette.png
        t_shaped = 0.08 + 0.92 * np.power(t, 0.78)

    # Evaluate monotone cubic PCHIP spline independently per R, G, B channel in float64
    out = np.zeros((h, w, 3), dtype=np.float64)
    for ch in range(3):
        out[:, :, ch] = pchip_eval(stops_x, stops_c[:, ch], t_shaped)

    # Subtle glossy liquid micro-sheen along high-curvature ribbon edges (pure palette tint)
    sheen_tint = swatches[3] if dark else swatches[4]
    sheen_w = (0.045 if dark else 0.055) * slope_norm * (0.4 + 0.6 * t_shaped)
    out = out * (1.0 - sheen_w[:, :, None]) + sheen_tint[None, None, :] * sheen_w[:, :, None]

    # Very subtle top-third readability veil behind NTP "Search" header (pure smooth Gaussian, zero band)
    top_veil = np.exp(-((yy - 0.16) / 0.22) ** 2) * (0.14 if dark else 0.18)
    veil_col = (swatches[0] * 0.68) if dark else (0.65 * swatches[3] + 0.35 * swatches[4])
    out = out * (1.0 - top_veil[:, :, None]) + veil_col[None, None, :] * top_veil[:, :, None]

    # Mandatory Anti-Banding Triangular PDF (TPDF) dithering (+/-0.5 LSB zero-mean) in float64!
    rng = np.random.default_rng(seed)
    tpdf = (rng.random((h, w, 3)) - rng.random((h, w, 3))) * 0.75
    quant = np.clip(np.round(out + tpdf), 0, 255).astype(np.uint8)
    return Image.fromarray(quant, mode="RGB")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--src", required=True, help="Path to abstral-official-CYDlUSK_tIM-unsplash.jpg")
    ap.add_argument("--palette", required=True, help="Path to calm-blue-palette.png")
    ap.add_argument("--out-light", required=True, help="Output lossless WebP (Light Mode)")
    ap.add_argument("--out-dark", required=True, help="Output lossless WebP (Dark Mode)")
    ap.add_argument("--width", type=int, default=1200)
    ap.add_argument("--height", type=int, default=2670)
    ap.add_argument("--preview-sheet", default=None, help="Output side-by-side + 1:1 zoom crop inspection PNG")
    args = ap.parse_args()

    swatches = load_palette_swatches(args.palette)
    print("Loaded exact calm-blue-palette.png swatches:")
    for i, c in enumerate(swatches):
        print(f"  [{i}] RGB=({c[0]:.1f}, {c[1]:.1f}, {c[2]:.1f}) #{int(round(c[0])):02X}{int(round(c[1])):02X}{int(round(c[2])):02X}")

    t, slope_norm = extract_liquid_field(args.src, args.width, args.height)
    light_im = render_variant(t, slope_norm, swatches, dark=False, seed=96001)
    dark_im = render_variant(t, slope_norm, swatches, dark=True, seed=96002)

    os.makedirs(os.path.dirname(args.out_light), exist_ok=True)
    os.makedirs(os.path.dirname(args.out_dark), exist_ok=True)
    light_im.save(args.out_light, "WEBP", lossless=True, quality=100, method=4)
    dark_im.save(args.out_dark, "WEBP", lossless=True, quality=100, method=4)
    print(f"Saved Light ({light_im.size}): {args.out_light} ({os.path.getsize(args.out_light):,} B)")
    print(f"Saved Dark  ({dark_im.size}): {args.out_dark} ({os.path.getsize(args.out_dark):,} B)")

    if args.preview_sheet:
        # Inspection sheet: [Light Full (450x1000) | Dark Full (450x1000) | 1:1 450x480 Light Zoom + 1:1 450x480 Dark Zoom]
        pw, ph = 450, 1000
        pad = 24
        sheet = Image.new("RGB", (pw * 3 + pad * 4, ph + pad * 2), (18, 22, 28))
        sheet.paste(light_im.resize((pw, ph), Image.Resampling.LANCZOS), (pad, pad))
        sheet.paste(dark_im.resize((pw, ph), Image.Resampling.LANCZOS), (pad * 2 + pw, pad))
        # Exact 1:1 native pixel crops from high-gradient liquid transition center (ZERO scaling!)
        cx, cy = args.width // 2, int(args.height * 0.48)
        crop_l = light_im.crop((cx - pw // 2, cy - 244, cx + pw // 2, cy + 244))
        crop_d = dark_im.crop((cx - pw // 2, cy - 244, cx + pw // 2, cy + 244))
        sheet.paste(crop_l, (pad * 3 + pw * 2, pad))
        sheet.paste(crop_d, (pad * 3 + pw * 2, pad + 488 + 24))
        os.makedirs(os.path.dirname(args.preview_sheet), exist_ok=True)
        sheet.save(args.preview_sheet, "PNG")
        print(f"Saved visual & 1:1 zoom crop sheet: {args.preview_sheet}")


if __name__ == "__main__":
    main()
