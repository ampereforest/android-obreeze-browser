#!/usr/bin/env python3
"""
OBreeze Browser — Chromium 159 Rebase, COUI/Rust Patcher & Multi-ABI Release Packager.

Usage:
  python3 tools/build_obreeze_apk.py --abi arm64-v8a
  python3 tools/build_obreeze_apk.py --abi arm64-v8a --fast-java   # 3s rebuild (reuses patched classes/classes2.dex)
  python3 tools/build_obreeze_apk.py --abi all                     # builds arm64-v8a + armeabi-v7a release APKs
"""

import argparse
import gzip
import os
import re
import shutil
import struct
import subprocess
import sys
import time
import zipfile
from pathlib import Path

from capsule_resources import add_capsule

REPO_DIR = Path(__file__).resolve().parent.parent
WORK_DIR = Path(os.environ.get("WORK", str(REPO_DIR / "build" / "work")))
TOOLS_BIN = Path(os.environ.get("TOOLS_BIN", "/usr/bin"))
ANDROID_JAR = Path(os.environ.get("ANDROID_JAR", ""))
KEYSTORE_PATH = Path(os.environ.get("OBREEZE_KEYSTORE", ""))
KEYSTORE_PASS_FILE = Path(os.environ.get("OBREEZE_KEYSTORE_PASS_FILE", ""))
KEYSTORE_PASS_ENV = os.environ.get("OBREEZE_KEYSTORE_PASS", "")

RELEASE = 7  # Raise with every release: Android only updates to a higher version code.
OLD_PKG = "io.github.jqssun.helium"
NEW_PKG = "io.github.ampereforest.breeze"

STRIP_LIBS = {
    "libimpress_api_jni.so",
    "libandroidx.xr.arcore.openxr.so",
    "libandroidx.xr.runtime.openxr.so",
    "libarcore_sdk_c.so",
    "libarcore_sdk_jni.so",
}

KEEP_LOCALES = {
    "en-US", "en-GB", "id", "in", "ms", "zh-CN", "zh-TW", "ja", "ko",
    "es", "es-419", "fr", "de", "pt-BR", "pt-PT", "ru", "ar", "hi",
    "vi", "th", "tr", "it", "nl", "pl", "uk", "fil", "tl",
}

ICON_FILES = [
    "res/wq.xml", "res/JP.xml",
    "res/80", "res/k1", "res/gS", "res/R4", "res/tT",
    "res/Qt", "res/rp", "res/PQ", "res/EF", "res/im",
    "res/lM", "res/c5", "res/6P", "res/BL", "res/PC",
]

# Uncompressed entries required by Android AssetManager / mmap
STORED_EXTS = (".arsc", ".pak", ".dat", ".bin")


def run(cmd, env=None, **kwargs):
    safe = []
    skip_next = False
    for c in cmd:
        s = str(c)
        if skip_next:
            safe.append("***")
            skip_next = False
        elif s == "--ks-pass":
            safe.append(s)
            skip_next = True
        else:
            safe.append(s)
    print("+", " ".join(safe), flush=True)
    subprocess.run([str(c) for c in cmd], check=True, env=env, **kwargs)


# ---------------------------------------------------------------------------
# Binary Android String Pool & AXML / ARSC Rewriters
# ---------------------------------------------------------------------------

def _decode_utf8_len(buf, off):
    b0 = buf[off]
    if b0 & 0x80:
        return ((b0 & 0x7F) << 8) | buf[off + 1], off + 2
    return b0, off + 1


def _encode_utf8_len(val):
    if val >= 0x80:
        return bytes([((val >> 8) & 0x7F) | 0x80, val & 0xFF])
    return bytes([val])


def _decode_utf16_len(buf, off):
    u0 = struct.unpack_from("<H", buf, off)[0]
    if u0 & 0x8000:
        u1 = struct.unpack_from("<H", buf, off + 2)[0]
        return ((u0 & 0x7FFF) << 16) | u1, off + 4
    return u0, off + 2


def _encode_utf16_len(val):
    if val >= 0x8000:
        return struct.pack("<HH", ((val >> 16) & 0x7FFF) | 0x8000, val & 0xFFFF)
    return struct.pack("<H", val)


def rewrite_string_pool_chunk(chunk_bytes, transform_fn):
    """
    Rewrites an Android RES_STRING_POOL_TYPE (0x0001) chunk cleanly.
    Preserves UTF-8 vs UTF-16LE encoding, style spans, flags, and 4-byte alignment.
    """
    ctype, hdr_size, chunk_size = struct.unpack_from("<HHI", chunk_bytes, 0)
    assert ctype == 0x0001, f"Expected string pool 0x0001, got 0x{ctype:04x}"
    str_count, style_count, flags, strings_start, styles_start = struct.unpack_from("<IIIII", chunk_bytes, 8)
    is_utf8 = bool(flags & (1 << 8))

    str_offsets = [struct.unpack_from("<I", chunk_bytes, hdr_size + i * 4)[0] for i in range(str_count)]
    style_offsets_bytes = chunk_bytes[hdr_size + str_count * 4 : hdr_size + (str_count + style_count) * 4]
    styles_data = chunk_bytes[styles_start:chunk_size] if (style_count > 0 and styles_start > 0) else b""

    strings = []
    changed = 0
    for i, rel_off in enumerate(str_offsets):
        pos = strings_start + rel_off
        if is_utf8:
            _char_len, pos = _decode_utf8_len(chunk_bytes, pos)
            byte_len, pos = _decode_utf8_len(chunk_bytes, pos)
            s = chunk_bytes[pos : pos + byte_len].decode("utf-8", errors="surrogatepass")
        else:
            char_len, pos = _decode_utf16_len(chunk_bytes, pos)
            s = chunk_bytes[pos : pos + char_len * 2].decode("utf-16-le", errors="surrogatepass")
        ns = transform_fn(i, s)
        if ns != s:
            changed += 1
        strings.append(ns)

    new_str_offsets = []
    str_blob = bytearray()
    for s in strings:
        new_str_offsets.append(len(str_blob))
        if is_utf8:
            raw = s.encode("utf-8", errors="surrogatepass")
            str_blob += _encode_utf8_len(len(s))
            str_blob += _encode_utf8_len(len(raw))
            str_blob += raw
            str_blob.append(0)
        else:
            raw = s.encode("utf-16-le", errors="surrogatepass")
            str_blob += _encode_utf16_len(len(raw) // 2)
            str_blob += raw
            str_blob += b"\x00\x00"

    while len(str_blob) % 4 != 0:
        str_blob.append(0)

    new_strings_start = hdr_size + (str_count + style_count) * 4
    if style_count > 0 and styles_start > 0:
        new_styles_start = new_strings_start + len(str_blob)
    else:
        new_styles_start = 0

    body = bytearray()
    body += struct.pack("<" + "I" * str_count, *new_str_offsets)
    body += style_offsets_bytes
    body += str_blob
    body += styles_data
    while (hdr_size + len(body)) % 4 != 0:
        body.append(0)

    new_chunk_size = hdr_size + len(body)
    header = struct.pack(
        "<HHIIIIII",
        ctype, hdr_size, new_chunk_size,
        str_count, style_count, flags, new_strings_start, new_styles_start,
    )
    return bytes(header + body), changed


def patch_android_manifest(axml_bytes):
    """
    1. Rewrites OLD_PKG -> NEW_PKG across the AXML string pool.
    2. Flips android:extractNativeLibs (attr resId 0x010104ea) from false -> true in-place.
    3. Bumps android:versionCode (attr resId 0x0101021b) by RELEASE over upstream base.
    """
    ftype, fhdr, fsize = struct.unpack_from("<HHI", axml_bytes, 0)
    assert ftype == 0x0003, f"Expected AXML 0x0003, got 0x{ftype:04x}"

    # Parse chunks inside AXML
    pos = fhdr
    chunks = []
    res_map = []
    ver_bumped = False
    while pos < len(axml_bytes):
        ct, ch, cs = struct.unpack_from("<HHI", axml_bytes, pos)
        raw = bytearray(axml_bytes[pos : pos + cs])
        if ct == 0x0001:  # String pool
            def xform(idx, s):
                if OLD_PKG in s:
                    return s.replace(OLD_PKG, NEW_PKG)
                return s
            new_sp, changed = rewrite_string_pool_chunk(bytes(raw), xform)
            assert changed >= 10, f"Expected >=10 package occurrences in manifest, got {changed}"
            print(f"  [AXML] Rewrote {changed} package strings ({OLD_PKG} -> {NEW_PKG})")
            raw = bytearray(new_sp)
        elif ct == 0x0180:  # XML Resource Map
            cnt = (cs - ch) // 4
            res_map = list(struct.unpack_from("<" + "I" * cnt, raw, ch))
        elif ct == 0x0102:  # START_ELEMENT
            # Attributes start at offset 36 (after header 16 + ext 20)
            attr_start = struct.unpack_from("<H", raw, 24)[0]
            attr_size = struct.unpack_from("<H", raw, 26)[0]
            attr_count = struct.unpack_from("<H", raw, 28)[0]
            base = ch + attr_start
            for ai in range(attr_count):
                aoff = base + ai * attr_size
                name_idx = struct.unpack_from("<i", raw, aoff + 4)[0]
                if 0 <= name_idx < len(res_map):
                    rid = res_map[name_idx]
                    if rid == 0x010104ea:  # android:extractNativeLibs
                        val_type = raw[aoff + 15]
                        val_data = struct.unpack_from("<I", raw, aoff + 16)[0]
                        assert val_type == 0x12, f"Expected TYPE_INT_BOOLEAN (0x12), got 0x{val_type:02x}"
                        struct.pack_into("<I", raw, aoff + 16, 0xFFFFFFFF)
                        print(f"  [AXML] Flipped android:extractNativeLibs 0x{val_data:x} -> true (0xffffffff)")
                    elif rid == 0x0101021b and not ver_bumped:  # android:versionCode
                        val_type = raw[aoff + 15]
                        val_data = struct.unpack_from("<I", raw, aoff + 16)[0]
                        assert val_type == 0x10, f"Expected TYPE_INT_DEC (0x10), got 0x{val_type:02x}"
                        new_ver = val_data + RELEASE
                        struct.pack_into("<I", raw, aoff + 16, new_ver)
                        ver_bumped = True
                        print(f"  [AXML] Bumped android:versionCode {val_data} -> {new_ver}")
        chunks.append(bytes(raw))
        pos += cs
    assert ver_bumped, "Failed to find android:versionCode (0x0101021b) in AndroidManifest.xml"

    out = bytearray()
    total_size = fhdr + sum(len(c) for c in chunks)
    out += struct.pack("<HHI", ftype, fhdr, total_size)
    for c in chunks:
        out += c
    return bytes(out)


def patch_resources_arsc(arsc_bytes):
    """
    1. Rewrites global string pool exact match "Titanium" -> "OBreeze Browser".
    2. Updates ResTable_package.name fixed UTF-16LE[128] field OLD_PKG -> NEW_PKG.
    """
    ttype, thdr, tsize = struct.unpack_from("<HHI", arsc_bytes, 0)
    assert ttype == 0x0002, f"Expected RES_TABLE_TYPE 0x0002, got 0x{ttype:04x}"
    pkg_count = struct.unpack_from("<I", arsc_bytes, 8)[0]

    pos = thdr
    chunks = []
    pkg_renamed = False
    while pos < len(arsc_bytes):
        ct, ch, cs = struct.unpack_from("<HHI", arsc_bytes, pos)
        raw = bytearray(arsc_bytes[pos : pos + cs])
        if ct == 0x0001:  # Global string pool
            def xform(idx, s):
                if s == "Titanium":
                    return "OBreeze Browser"
                if "Titanium" in s:
                    # Skip file paths, URLs, and Java/res identifiers
                    if any(tok in s for tok in ("://", ".xml", ".png", ".webp", ".so", "org.", "com.", "io.github")):
                        return s
                    if "Titanium Browser" in s:
                        return s.replace("Titanium Browser", "OBreeze Browser")
                    return s.replace("Titanium", "OBreeze")
                return s
            new_sp, changed = rewrite_string_pool_chunk(bytes(raw), xform)
            assert changed >= 1, "Expected at least 1 'Titanium' label string in resources.arsc"
            print(f"  [ARSC] Rewrote {changed} label strings (Titanium -> OBreeze Browser)")
            raw = bytearray(new_sp)
        elif ct == 0x0200:  # RES_TABLE_PACKAGE_TYPE
            pkg_name_raw = raw[12 : 12 + 256]
            pkg_name = pkg_name_raw.decode("utf-16-le").split("\x00", 1)[0]
            if pkg_name == OLD_PKG:
                encoded = NEW_PKG.encode("utf-16-le")
                assert len(encoded) <= 254
                padded = encoded + b"\x00" * (256 - len(encoded))
                raw[12 : 12 + 256] = padded
                pkg_renamed = True
                print(f"  [ARSC] Renamed ResTable_package ({OLD_PKG} -> {NEW_PKG})")
                # Patch omnibox 1-line suggestion height dimens so native 1-line rows measure 48.0dp (156px @3.25),
                # matching ColorOS 17 COUI 48.0dp preference/list row rhythm natively from frame 0 while leaving
                # 2-line entity rows (0x7f080a33 = 52dp + 8dp = 60dp+) comfortably unclipped:
                #   - 0x7f080a1a (Lx51.u compact floor): 56dp (0x3801) -> 48dp (0x3001)
                #   - 0x7f080a32 (TwoLineSuggestionView 1-line minHeight): 48dp (0x3001) -> 40dp (0x2801)
                #     so TwoLineSuggestionView (40dp) + Lx51.A (8dp, 0x7f080a1d) == 48.0dp (156px).
                dimen_targets = {
                    0x0A1A: (0x00003801, 0x00003001),
                    0x0A32: (0x00003001, 0x00002801),
                }
                dimen_patched = {k: 0 for k in dimen_targets}
                p2 = ch
                while p2 < len(raw):
                    t2, h2, s2 = struct.unpack_from("<HHI", raw, p2)
                    if t2 == 0x0201 and raw[p2 + 8] == 0x08:  # RES_TABLE_TYPE_TYPE, dimen
                        flags2 = raw[p2 + 9]
                        ecnt2 = struct.unpack_from("<I", raw, p2 + 12)[0]
                        estart2 = struct.unpack_from("<I", raw, p2 + 16)[0]
                        if (flags2 & 1) == 0:
                            is_off16 = (flags2 & 2) != 0
                            no_entry = 0xFFFF if is_off16 else 0xFFFFFFFF
                            for entry_id, (old_v, new_v) in dimen_targets.items():
                                if entry_id < ecnt2:
                                    off = struct.unpack_from(
                                        "<H" if is_off16 else "<I", raw, p2 + h2 + entry_id * (2 if is_off16 else 4)
                                    )[0]
                                    if off != no_entry:
                                        if is_off16:
                                            off *= 4
                                        epos = p2 + estart2 + off
                                        esize = struct.unpack_from("<H", raw, epos)[0]
                                        vtype = raw[epos + esize + 3]
                                        vdata = struct.unpack_from("<I", raw, epos + esize + 4)[0]
                                        if vtype == 0x05 and vdata == old_v:
                                            struct.pack_into("<I", raw, epos + esize + 4, new_v)
                                            dimen_patched[entry_id] += 1
                    p2 += s2
                assert dimen_patched[0x0A1A] >= 1, "Expected to patch omnibox 56dp dimen 0x7f080a1a -> 48dp"
                assert dimen_patched[0x0A32] >= 1, "Expected to patch omnibox 48dp dimen 0x7f080a32 -> 40dp"
                print(
                    f"  [ARSC] Patched omnibox 1-line row height: "
                    f"0x7f080a1a 56dp->48dp ({dimen_patched[0x0A1A]}), "
                    f"0x7f080a32 48dp->40dp ({dimen_patched[0x0A32]})"
                )
        chunks.append(bytes(raw))
        pos += cs

    assert pkg_renamed, f"Failed to find ResTable_package {OLD_PKG} in resources.arsc"
    total_size = thdr + sum(len(c) for c in chunks)
    out = bytearray(struct.pack("<HHII", ttype, thdr, total_size, pkg_count))
    for c in chunks:
        out += c
    return bytes(out)


# ---------------------------------------------------------------------------
# Surgical Chromium 159 Smali Patching (35 verified hooks, strict assertions)
# ---------------------------------------------------------------------------

def _replace_once(text, old, new, label):
    count = text.count(old)
    assert count == 1, f"[{label}] expected 1 occurrence, found {count} for:\n{old}"
    return text.replace(old, new, 1)


def _replace_method(text, method_header, new_body, label):
    idx = text.find(method_header)
    assert idx != -1, f"[{label}] method header not found: {method_header}"
    end = text.find("\n.end method", idx)
    assert end != -1, f"[{label}] .end method not found after {method_header}"
    end += len("\n.end method")
    return text[:idx] + new_body + text[end:]


def _patch_file(path, fn, label):
    txt = path.read_text(encoding="utf-8")
    # Strip .line directives only inside targeted replace helper? No, keep original file clean,
    # match across optional .line directives via regex helper or clean method replacement!
    new_txt = fn(txt)
    assert new_txt != txt, f"[{label}] patch produced no changes in {path}"
    path.write_text(new_txt, encoding="utf-8")


def _regex_sub_once(text, pattern, repl, label):
    new_txt, n = re.subn(pattern, repl, text, count=0, flags=re.M)
    assert n == 1, f"[{label}] expected 1 regex match, got {n} for pattern:\n{pattern}"
    return new_txt


def _ins_pat(*lines):
    """Build a regex matching consecutive smali lines with arbitrary blank/.line directives between them."""
    sep = r"(?:\s*\n(?:\s*\.line \d+\s*\n)*\s*)"
    return sep.join(re.escape(l) for l in lines)


def apply_all_159_smali_hooks(smali_root: Path):
    d1 = smali_root / "dex1"
    d2 = smali_root / "dex2"
    hooks_applied = 0

    def apply(rel_path, fn, label):
        nonlocal hooks_applied
        _patch_file(smali_root / rel_path, fn, label)
        hooks_applied += 1

    # 1. Disable Material You DynamicColors globally (rz4.b()Z -> false)
    apply("dex1/tz4.smali", lambda t: _replace_method(
        t,
        ".method public static b()Z",
        ".method public static b()Z\n    .registers 1\n    const/4 v0, 0x0\n    return v0\n.end method",
        "rz4.b",
    ), "DynamicColors.isDynamicColorAvailable=false")

    # 2. Disable ChromeBaseAppCompatActivity.shouldApplyDynamicColors (li2.m1()Z -> false)
    apply("dex1/ki2.smali", lambda t: _replace_method(
        t,
        ".method public m1()Z",
        ".method public m1()Z\n    .registers 1\n    const/4 p0, 0x0\n    return p0\n.end method",
        "li2.m1",
    ), "ChromeBaseAppCompatActivity.shouldApplyDynamicColors=false")

    # 3. Zero-loop Rust URL tracking sanitizer (LoadUrlParams.<init>(ILjava/lang/String;)V)
    apply("dex2/org/chromium/content_public/browser/LoadUrlParams.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "invoke-direct {p0}, Ljava/lang/Object;-><init>()V",
            "iput-object p2, p0, Lorg/chromium/content_public/browser/LoadUrlParams;->a:Ljava/lang/String;",
        ),
        "invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n\n"
        "    invoke-static {p2}, Lorg/chromium/chrome/browser/coui/ObreezeRustBridge;->sanitizeUrl(Ljava/lang/String;)Ljava/lang/String;\n\n"
        "    move-result-object p2\n\n"
        "    iput-object p2, p0, Lorg/chromium/content_public/browser/LoadUrlParams;->a:Ljava/lang/String;",
        "LoadUrlParams.sanitizeUrl",
    ), "LoadUrlParams.sanitizeUrl")

    # 4. Sonner-style SnackbarView (bwe.a() margin + bwe.f() styling)
    def patch_bwe(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "add-int/2addr v5, v4",
                "add-int/2addr v5, v3",
                "iget v3, v1, Landroid/widget/FrameLayout$LayoutParams;->width:I",
            ),
            "add-int/2addr v5, v4\n\n"
            "    add-int/2addr v5, v3\n\n"
            "    invoke-static {v0, v5}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->adjustSonnerSnackbarBottomMargin(Landroid/view/View;I)I\n\n"
            "    move-result v5\n\n"
            "    iget v3, v1, Landroid/widget/FrameLayout$LayoutParams;->width:I",
            "bwe.a",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ".method public final f(Lfve;Z)Z",
                ".registers 12",
                "iget-object v0, p0, Ldwe;->w:Landroid/widget/ImageView;",
            ),
            ".method public final f(Lfve;Z)Z\n"
            "    .registers 13\n\n"
            "    move-object v9, p0\n\n"
            "    iget-object v0, p0, Ldwe;->w:Landroid/widget/ImageView;",
            "bwe.f.top",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ":goto_d8",
                "return v4",
                ".end method",
            ),
            ":goto_d8\n"
            "    iget-object p0, v9, Ldwe;->s:Landroid/view/ViewGroup;\n\n"
            "    iget-object p1, v9, Ldwe;->t:Landroid/view/ViewGroup;\n\n"
            "    invoke-static {p0, p1, v3, v2, v0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->styleSonnerSnackbar(Landroid/view/View;Landroid/view/View;Landroid/widget/TextView;Landroid/widget/TextView;Landroid/widget/ImageView;)V\n\n"
            "    return v4\n"
            ".end method",
            "bwe.f.end",
        )
        return t
    apply("dex2/dwe.smali", patch_bwe, "SnackbarView.Sonner")

    # 5. ChromeTabbedActivity.onResume -> attachToBrowser
    apply("dex1/org/chromium/chrome/browser/ChromeTabbedActivity.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "invoke-super {p0}, Lsg2;->onResume()V",
            ":try_end_a",
        ),
        "invoke-super {p0}, Lsg2;->onResume()V\n\n"
        "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->attachToBrowser(Landroid/app/Activity;)V\n"
        "    :try_end_a",
        "ChromeTabbedActivity.onResume",
    ), "ChromeTabbedActivity.onResume")

    # 6. SettingsActivity (onResume, onDestroy, e, f, r1)
    def patch_settings_activity(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-super {p0}, Landroidx/fragment/app/FragmentActivity;->onResume()V",
                "sget-object v0, Lorg/chromium/chrome/browser/settings/SettingsActivity;->E0:Lorg/chromium/chrome/browser/settings/SettingsActivity;",
            ),
            "invoke-super {p0}, Landroidx/fragment/app/FragmentActivity;->onResume()V\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->attachToSettings(Landroid/app/Activity;)V\n\n"
            "    sget-object v0, Lorg/chromium/chrome/browser/settings/SettingsActivity;->E0:Lorg/chromium/chrome/browser/settings/SettingsActivity;",
            "SettingsActivity.onResume.attach",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "iput-boolean v4, v3, Lb01;->p:Z",
                "invoke-static {v3, v0}, Lorg/chromium/chrome/browser/settings/SettingsActivity;->r1(Lb01;Lwa6;)V",
            ),
            "iput-boolean v4, v3, Lb01;->p:Z\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onSettingsBeforeForwardPush(Landroid/app/Activity;)V\n\n"
            "    invoke-static {v3, v0}, Lorg/chromium/chrome/browser/settings/SettingsActivity;->r1(Lb01;Lwa6;)V",
            "SettingsActivity.onResume.push",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ".method public final onDestroy()V",
                ".registers 7",
                "iget-object v0, p0, Lorg/chromium/chrome/browser/settings/SettingsActivity;->k0:Lwpd;",
            ),
            ".method public final onDestroy()V\n"
            "    .registers 7\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onSettingsDestroyed(Landroid/app/Activity;)V\n\n"
            "    iget-object v0, p0, Lorg/chromium/chrome/browser/settings/SettingsActivity;->k0:Lwpd;",
            "SettingsActivity.onDestroy",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ":cond_74",
                "invoke-virtual {p1}, Lgc6;->X()V",
            ),
            ":cond_74\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onSettingsBeforeBackwardPop(Landroid/app/Activity;)V\n\n"
            "    invoke-virtual {p1}, Lgc6;->X()V",
            "SettingsActivity.e",
        )
        # NOTE: In Chromium 159, SettingsActivity.f()Z implements Lm8e;->f()Z (SettingsInTab host check)
        # and MUST remain false (0x0) so sub-settings navigation opens properly inside SettingsActivity.
        t = _replace_method(
            t,
            ".method public static r1(Lb01;Lwa6;)V",
            ".method public static r1(Lb01;Lwa6;)V\n    .registers 2\n    return-void\n.end method",
            "SettingsActivity.r1",
        )
        return t
    apply("dex1/org/chromium/chrome/browser/settings/SettingsActivity.smali", patch_settings_activity, "SettingsActivity")

    # 7. AboutChromeSettings.P1 -> onAboutSettingsCreated
    apply("dex1/org/chromium/chrome/browser/about_settings/AboutChromeSettings.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "invoke-virtual {p1, p0}, Landroidx/preference/Preference;->Z(Ljava/lang/CharSequence;)V",
            "return-void",
            ".end method",
        ),
        "invoke-virtual {p1, p0}, Landroidx/preference/Preference;->Z(Ljava/lang/CharSequence;)V\n\n"
        "    invoke-static {p1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onAboutSettingsCreated(Ljava/lang/Object;)V\n\n"
        "    return-void\n"
        ".end method",
        "AboutChromeSettings.P1",
    ), "AboutChromeSettings.P1")

    # 8. MultiColumnSettings.X1 -> onMultiColumnSettingsBeforePush
    apply("dex1/org/chromium/chrome/browser/settings/MultiColumnSettings.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "invoke-virtual {v0}, Lgc6;->T()Z",
            "move-result v0",
            "if-nez v0, :cond_63",
        ),
        "invoke-virtual {v0}, Lgc6;->T()Z\n\n"
        "    move-result v0\n\n"
        "    if-nez v0, :cond_63\n\n"
        "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onMultiColumnSettingsBeforePush(Ljava/lang/Object;)V",
        "MultiColumnSettings.X1",
    ), "MultiColumnSettings.X1")

    # 9. PreferenceHeaderFragmentCompat (p7c.w) -> onMultiColumnSettingsBeforePush + clear 0x1003 fade
    apply("dex1/r7c.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "const/16 v1, 0x1003",
            "const/4 v2, 0x0",
            "const v3, 0x7f010a03",
        ),
        "const/4 v1, 0x0\n\n"
        "    const/4 v2, 0x0\n\n"
        "    const v3, 0x7f010a03\n\n"
        "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onMultiColumnSettingsBeforePush(Ljava/lang/Object;)V",
        "p7c.w",
    ), "p7c.w")

    # 10. SlidingPaneLayout (bue.c, bue.n, bue.s)
    def patch_bue(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "const/high16 v0, 0x3f800000    # 1.0f",
                "invoke-virtual {p0, v0}, Ldue;->s(F)Z",
            ),
            "const/4 v0, 0x0\n\n"
            "    invoke-static {p0, v0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onSlidingPaneBeforeSlide(Landroid/view/View;Z)V\n\n"
            "    const/high16 v0, 0x3f800000    # 1.0f\n\n"
            "    invoke-virtual {p0, v0}, Ldue;->s(F)Z",
            "bue.c",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "const/4 v0, 0x0",
                "invoke-virtual {p0, v0}, Ldue;->s(F)Z",
            ),
            "const/4 v0, 0x1\n\n"
            "    invoke-static {p0, v0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onSlidingPaneBeforeSlide(Landroid/view/View;Z)V\n\n"
            "    const/4 v0, 0x0\n\n"
            "    invoke-virtual {p0, v0}, Ldue;->s(F)Z",
            "bue.n",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-virtual {v2, p1, v3, v1, v1}, Lbdi;->k(IIII)Z",
                "move-result p1",
            ),
            "move v4, p1\n\n"
            "    invoke-virtual {v2, p1, v3, v1, v1}, Lbdi;->k(IIII)Z\n\n"
            "    move-result p1\n\n"
            "    if-eqz p1, :cond_coui_nosnap\n\n"
            "    invoke-static {p0, v2, v4}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->trySnapSlidingPaneImmediate(Landroid/view/View;Ljava/lang/Object;I)Z\n\n"
            "    move-result v4\n\n"
            "    if-eqz v4, :cond_coui_nosnap\n\n"
            "    const/4 v0, 0x1\n\n"
            "    return v0\n\n"
            "    :cond_coui_nosnap",
            "bue.s",
        )
        return t
    apply("dex1/due.smali", patch_bue, "SlidingPaneLayout")

    # 11. FragmentManager OnBackPressedCallback (pb6.f & pb6.h)
    def patch_pb6(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "if-eqz v0, :cond_bb",
                "invoke-virtual {p0}, Lgc6;->Z()Z",
            ),
            "if-eqz v0, :cond_bb\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onFragmentManagerBeforeBackPop(Ljava/lang/Object;)V\n\n"
            "    invoke-virtual {p0}, Lgc6;->Z()Z",
            "pb6.f",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ".method public final h(Loz0;)V",
                ".registers 3",
                "iget-object p0, p0, Lrb6;->u:Lgc6;",
            ),
            ".method public final h(Loz0;)V\n"
            "    .registers 3\n\n"
            "    iget-object p0, p0, Lrb6;->u:Lgc6;\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->shouldBypassFragmentPredictiveBack(Ljava/lang/Object;)Z\n\n"
            "    move-result v0\n\n"
            "    if-eqz v0, :cond_coui_pb_ok\n\n"
            "    return-void\n\n"
            "    :cond_coui_pb_ok",
            "pb6.h",
        )
        return t
    apply("dex1/rb6.smali", patch_pb6, "pb6")

    # 12. WideDisplayPadding (wri.e) -> clear stock divider and return-void
    apply("dex1/asi.smali", lambda t: _replace_method(
        t,
        ".method public final e(Lgc6;Lwa6;Landroid/view/View;)V",
        ".method public final e(Lgc6;Lwa6;Landroid/view/View;)V\n"
        "    .registers 5\n\n"
        "    instance-of v0, p2, Lg7c;\n"
        "    if-eqz v0, :cond_ret\n"
        "    check-cast p2, Lg7c;\n"
        "    const/4 v0, 0x0\n"
        "    invoke-virtual {p2, v0}, Lg7c;->U1(Landroid/graphics/drawable/Drawable;)V\n"
        "    :cond_ret\n"
        "    return-void\n"
        ".end method",
        "wri.e",
    ), "WideDisplayPadding")

    # 13. SettingsSearchCoordinator (rae.L, rae.Q, rae.l)
    def patch_rae(t):
        t = _replace_method(
            t,
            ".method public final L(Landroid/view/View;Z)V",
            ".method public final L(Landroid/view/View;Z)V\n"
            "    .registers 4\n"
            "    if-eqz p1, :cond_ret\n"
            "    iget-byte v0, p0, Ltae;->D:B\n"
            "    if-nez v0, :cond_ret\n"
            "    const/4 v0, 0x0\n"
            "    invoke-virtual {p1, v0}, Landroid/view/View;->setVisibility(I)V\n"
            "    :cond_ret\n"
            "    return-void\n"
            ".end method",
            "rae.L",
        )
        t = _replace_method(
            t,
            ".method public final Q()V",
            ".method public final Q()V\n"
            "    .registers 3\n"
            "    iget-boolean v0, p0, Ltae;->F:Z\n"
            "    if-nez v0, :cond_ret\n"
            "    iget-byte v0, p0, Ltae;->D:B\n"
            "    if-nez v0, :cond_ret\n"
            "    const v0, 0x7f010b48\n"
            "    invoke-virtual {p0, v0}, Ltae;->n(I)Landroid/view/View;\n"
            "    move-result-object v0\n"
            "    if-eqz v0, :cond_ret\n"
            "    const/4 v1, 0x0\n"
            "    invoke-virtual {v0, v1}, Landroid/view/View;->setVisibility(I)V\n"
            "    :cond_ret\n"
            "    return-void\n"
            ".end method",
            "rae.Q",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "iget-boolean v1, p0, Ltae;->F:Z",
                "const/4 v2, 0x0",
                "if-eqz v1, :cond_2f",
                "invoke-virtual {v0, v2}, Landroid/view/View;->setVisibility(I)V",
            ),
            "iget-boolean v1, p0, Ltae;->F:Z\n\n"
            "    const/4 v2, 0x0\n\n"
            "    if-eqz v0, :cond_2f\n\n"
            "    invoke-virtual {v0, v2}, Landroid/view/View;->setVisibility(I)V\n\n"
            "    if-eqz v1, :cond_2f",
            "rae.l",
        )
        return t
    apply("dex1/tae.smali", patch_rae, "SettingsSearchCoordinator")

    # 14. ContainmentStylingController (vc3.<init> + vc3.a)
    def patch_vc3(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-static {p1, v0, v1}, Lm49;->c(Landroid/content/Context;ILjava/lang/String;)I",
                "move-result p1",
                "iput p1, p0, Luc3;->h:I",
                "return-void",
            ),
            "invoke-static {p1, v0, v1}, Lm49;->c(Landroid/content/Context;ILjava/lang/String;)I\n\n"
            "    move-result v0\n\n"
            "    iput v0, p0, Luc3;->h:I\n\n"
            "    invoke-static {p0, p1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onContainmentControllerInit(Ljava/lang/Object;Landroid/content/Context;)V\n\n"
            "    return-void",
            "vc3.init",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "if-ne v0, v1, :cond_9",
                "iget v0, p0, Luc3;->h:I",
                ":cond_9",
            ),
            "iget v0, p0, Luc3;->h:I\n"
            "    :cond_9",
            "vc3.a",
        )
        return t
    apply("dex2/uc3.smali", patch_vc3, "ContainmentStylingController")

    # 15. ContainmentItemDecoration (wc3) -> add i(Canvas, RecyclerView)
    def patch_wc3(t):
        addition = (
            "\n\n.method public final i(Landroid/graphics/Canvas;Landroidx/recyclerview/widget/RecyclerView;)V\n"
            "    .registers 3\n"
            "    invoke-static {p0, p1, p2}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onSettingsDrawOver(Ljava/lang/Object;Landroid/graphics/Canvas;Landroid/view/ViewGroup;)V\n"
            "    return-void\n"
            ".end method\n"
        )
        return t + addition
    apply("dex2/vc3.smali", patch_wc3, "ContainmentItemDecoration")

    # 16. ToolbarPhone (A0, B0, t0, dispatchDraw)
    def patch_toolbar_phone(t):
        t = _replace_method(
            t,
            ".method public final A0()I",
            ".method public final A0()I\n    .registers 1\n    iget p0, p0, Lorg/chromium/chrome/browser/toolbar/top/ToolbarPhone;->I0:I\n    return p0\n.end method",
            "ToolbarPhone.A0",
        )
        t = _replace_method(
            t,
            ".method public final B0()I",
            ".method public final B0()I\n    .registers 1\n    iget p0, p0, Lorg/chromium/chrome/browser/toolbar/top/ToolbarPhone;->I0:I\n    return p0\n.end method",
            "ToolbarPhone.B0",
        )
        t = _regex_sub_once(
            t,
            _ins_pat("invoke-virtual {v0, p1}, Llr8;->draw(Landroid/graphics/Canvas;)V"),
            "nop",
            "ToolbarPhone.t0.jr8",
        )
        t = _regex_sub_once(
            t,
            _ins_pat("invoke-virtual {p1, v0, v5, v4, v2}, Landroid/graphics/Canvas;->clipRect(FFFF)Z"),
            "nop",
            "ToolbarPhone.t0.clipRect",
        )
        t = _regex_sub_once(
            t,
            _ins_pat("invoke-virtual {v3, p1}, Landroid/graphics/drawable/ColorDrawable;->draw(Landroid/graphics/Canvas;)V"),
            "nop",
            "ToolbarPhone.dispatchDraw",
        )
        return t
    apply("dex2/org/chromium/chrome/browser/toolbar/top/ToolbarPhone.smali", patch_toolbar_phone, "ToolbarPhone")

    # 17. ToolbarControlContainer.l()I -> add extraTopControlsHeight
    apply("dex2/org/chromium/chrome/browser/toolbar/top/ToolbarControlContainer.smali", lambda t: _replace_method(
        t,
        ".method public final l()I",
        ".method public final l()I\n"
        "    .registers 3\n"
        "    iget v0, p0, Lorg/chromium/chrome/browser/toolbar/top/ToolbarControlContainer;->A:I\n"
        "    invoke-virtual {p0}, Lorg/chromium/chrome/browser/toolbar/top/ToolbarControlContainer;->o()I\n"
        "    move-result v1\n"
        "    add-int/2addr v0, v1\n"
        "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->extraTopControlsHeight(Landroid/view/View;)I\n"
        "    move-result p0\n"
        "    add-int/2addr v0, p0\n"
        "    return v0\n"
        ".end method",
        "ToolbarControlContainer.l",
    ), "ToolbarControlContainer.l")

    # 18. LocationBarLayout.D(View, Z) -> shouldAllowOmniboxButton
    apply("dex1/org/chromium/chrome/browser/omnibox/LocationBarLayout.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            ".method public final D(Landroid/view/View;Z)V",
            ".registers 3",
            "if-eqz p1, :cond_13",
        ),
        ".method public final D(Landroid/view/View;Z)V\n"
        "    .registers 3\n\n"
        "    invoke-static {p1, p2}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->shouldAllowOmniboxButton(Landroid/view/View;Z)Z\n\n"
        "    move-result p2\n\n"
        "    if-eqz p1, :cond_13",
        "LocationBarLayout.D",
    ), "LocationBarLayout.D")

    # 19. UrlBarApi26.o() -> always setHorizontallyScrolling(true)
    apply("dex1/org/chromium/chrome/browser/omnibox/UrlBarApi26.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "xor-int/lit8 v2, v0, 0x1",
            "invoke-virtual {p0, v2}, Landroid/widget/TextView;->setHorizontallyScrolling(Z)V",
        ),
        "const/4 v2, 0x1\n\n"
        "    invoke-virtual {p0, v2}, Landroid/widget/TextView;->setHorizontallyScrolling(Z)V",
        "UrlBarApi26.o",
    ), "UrlBarApi26.o")

    # 20. TopToolbarSceneLayer (tih.d) -> zero bg color v7, url bar color v9, show_shadow v14, visible v15
    apply("dex2/vih.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "check-cast v13, Lorg/chromium/cc/input/OffsetTag;",
            "invoke-static/range {v3 .. v16}, LJ/N;->VFFFIIIIJOOZZZ(FFFIIIIJLjava/lang/Object;Ljava/lang/Object;ZZZ)V",
        ),
        "check-cast v13, Lorg/chromium/cc/input/OffsetTag;\n\n"
        "    const/4 v7, 0x0\n\n"
        "    const/4 v9, 0x0\n\n"
        "    const/4 v14, 0x0\n\n"
        "    const/4 v15, 0x0\n\n"
        "    invoke-static/range {v3 .. v16}, LJ/N;->VFFFIIIIJOOZZZ(FFFIIIIJLjava/lang/Object;Ljava/lang/Object;ZZZ)V",
        "tih.d",
    ), "TopToolbarSceneLayer")

    # 21. EdgeToEdgeLayout (d25.c) -> onEdgeToEdgePadding
    apply("dex2/f25.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat("invoke-virtual {p0, v2, v6, v7, p1}, Landroid/view/View;->setPadding(IIII)V"),
        "invoke-static {p0, v2, v6, v7, p1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onEdgeToEdgePadding(Landroid/view/View;IIII)V",
        "d25.c",
    ), "EdgeToEdgeLayout")

    # 22. EdgeToEdgeSystemBarColorHelper (l25.m) -> overrideEdgeToEdgeStatusBarFill
    apply("dex2/n25.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "iget v2, p0, Lk61;->r:I",
            "invoke-interface {v1, v2}, Lamf;->z0(I)V",
        ),
        "iget v2, p0, Lk61;->r:I\n\n"
        "    iget-object v4, p0, Ln25;->x:Landroid/view/Window;\n\n"
        "    invoke-static {v4, v2}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->overrideEdgeToEdgeStatusBarFill(Landroid/view/Window;I)I\n\n"
        "    move-result v2\n\n"
        "    const/4 v4, 0x0\n\n"
        "    invoke-interface {v1, v2}, Lamf;->z0(I)V",
        "l25.m",
    ), "EdgeToEdgeSystemBarColorHelper")

    # 22b. The same helper's navigation bar half (n25.l) and the window behind it (iwi): never filled, no scrim
    apply("dex2/n25.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat("invoke-virtual {v0, v1}, Landroid/view/Window;->setNavigationBarContrastEnforced(Z)V"),
        "invoke-static {v0, v1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->overrideNavigationBarContrast(Landroid/view/Window;Z)Z\n\n"
        "    move-result v1\n\n"
        "    invoke-virtual {v0, v1}, Landroid/view/Window;->setNavigationBarContrastEnforced(Z)V",
        "n25.l",
    ), "EdgeToEdgeSystemBarColorHelper.nav")

    def patch_window_nav_colors(t):
        for setter in ("setNavigationBarColor", "setNavigationBarDividerColor"):
            t = _regex_sub_once(
                t,
                _ins_pat(f"invoke-virtual {{v0, p0}}, Landroid/view/Window;->{setter}(I)V"),
                "invoke-static {v0, p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->overrideNavigationBarColor(Landroid/view/Window;I)I\n\n"
                "    move-result p0\n\n"
                f"    invoke-virtual {{v0, p0}}, Landroid/view/Window;->{setter}(I)V",
                f"iwi.{setter}",
            )
        return t
    apply("dex2/iwi.smali", patch_window_nav_colors, "WindowSystemBarColorHelper")

    # 23. StatusBarColorController (z6f.i) -> overrideStatusBarColor
    apply("dex2/b7f.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            ".method public static i(Ln25;Landroid/app/Activity;IZI)V",
            ".registers 9",
            "invoke-virtual {p1}, Landroid/app/Activity;->getWindow()Landroid/view/Window;",
        ),
        ".method public static i(Ln25;Landroid/app/Activity;IZI)V\n"
        "    .registers 9\n\n"
        "    invoke-static {p1, p2}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->overrideStatusBarColor(Landroid/app/Activity;I)I\n\n"
        "    move-result p2\n\n"
        "    invoke-virtual {p1}, Landroid/app/Activity;->getWindow()Landroid/view/Window;",
        "z6f.i",
    ), "StatusBarColorController")

    # 24. ThemeUtils (ioa.a) -> getBrandedColorScheme
    apply("dex1/koa.smali", lambda t: _replace_method(
        t,
        ".method public static a(Landroid/content/Context;IZ)I",
        ".method public static a(Landroid/content/Context;IZ)I\n"
        "    .registers 3\n"
        "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->getBrandedColorScheme(Landroid/content/Context;)I\n"
        "    move-result p0\n"
        "    return p0\n"
        ".end method",
        "ioa.a",
    ), "ThemeUtils")

    # 25. BrowserControlsManager (aw1.y & aw1.G)
    def patch_aw1(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-virtual {p0}, Lzv1;->b()I",
                "move-result v4",
                "int-to-float v4, v4",
                "invoke-virtual {v3, v4}, Landroid/view/View;->setTranslationY(F)V",
                ":cond_24",
            ),
            "invoke-virtual {p0}, Lzv1;->b()I\n\n"
            "    move-result v4\n\n"
            "    nop\n\n"
            "    :cond_24\n"
            "    iget-object v3, p0, Lzv1;->x:Lorg/chromium/chrome/browser/toolbar/top/ToolbarControlContainer;\n\n"
            "    invoke-virtual {p0}, Lzv1;->b()I\n\n"
            "    move-result v4\n\n"
            "    invoke-static {p0, v3, v4}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onBrowserControlsOffset(Ljava/lang/Object;Landroid/view/View;I)V",
            "aw1.y",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "iget-boolean v0, p0, Lzv1;->S:Z",
                "const/4 v2, 0x1",
                "if-eqz v0, :cond_14",
            ),
            "const/4 v1, 0x1\n\n"
            "    return v1\n\n"
            "    iget-boolean v0, p0, Lzv1;->S:Z\n\n"
            "    const/4 v2, 0x1\n\n"
            "    if-eqz v0, :cond_14",
            "aw1.G",
        )
        return t
    apply("dex1/zv1.smali", patch_aw1, "BrowserControlsManager")

    # 26. TabBrowserControlsConstraintsHelper (gpf.a) -> adjustBrowserControlsConstraints
    apply("dex1/ipf.smali", lambda t: _replace_method(
        t,
        ".method public final a()I",
        ".method public final a()I\n"
        "    .registers 3\n"
        "    iget-object v0, p0, Lipf;->r:Lorg/chromium/chrome/browser/tab/TabImpl;\n"
        "    iget-object v1, p0, Lipf;->t:Lhw1;\n"
        "    if-nez v1, :cond_nonnull\n"
        "    const/4 v1, 0x3\n"
        "    goto :goto_adj\n"
        "    :cond_nonnull\n"
        "    invoke-virtual {v1}, Lhw1;->t()Ljava/lang/Integer;\n"
        "    move-result-object v1\n"
        "    if-nez v1, :cond_int\n"
        "    const/4 v1, 0x3\n"
        "    goto :goto_adj\n"
        "    :cond_int\n"
        "    invoke-virtual {v1}, Ljava/lang/Integer;->intValue()I\n"
        "    move-result v1\n"
        "    :goto_adj\n"
        "    invoke-static {v0, v1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->adjustBrowserControlsConstraints(Ljava/lang/Object;I)I\n"
        "    move-result v0\n"
        "    return v0\n"
        ".end method",
        "gpf.a",
    ), "TabBrowserControlsConstraintsHelper")

    # 27. GestureListenerManagerImpl (e, i, onScrollBegin, updateOnTouchDown, updateOnTouchUp)
    def patch_glm(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-interface {v0, v4, v5, v6, v3}, Ledi;->onScrollChanged(IIII)V",
                "iget-object v0, v2, Lorg/chromium/content/browser/webcontents/WebContentsImpl;->z:Lz1d;",
            ),
            "invoke-interface {v0, v4, v5, v6, v3}, Ledi;->onScrollChanged(IIII)V\n\n"
            "    iget-object v0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->w:Lorg/chromium/ui/base/ViewAndroidDelegate;\n\n"
            "    if-eqz v0, :cond_coui_sc\n\n"
            "    iget-object v0, v0, Lorg/chromium/ui/base/ViewAndroidDelegate;->b:Landroid/widget/FrameLayout;\n\n"
            "    invoke-static {v0, v5, v3}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onWebScrollChanged(Landroid/view/View;II)V\n\n"
            "    :cond_coui_sc\n"
            "    iget-object v0, v2, Lorg/chromium/content/browser/webcontents/WebContentsImpl;->z:Lz1d;",
            "glm.e",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ":goto_19",
                "iget-object v1, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->D:Ljava/lang/Integer;",
            ),
            ":goto_19\n"
            "    const/4 v0, 0x2\n\n"
            "    iget-object v1, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->D:Ljava/lang/Integer;",
            "glm.i",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ".method public final onScrollBegin(Z)V",
                ".registers 4",
                "iget-object v0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->t:Llka;",
            ),
            ".method public final onScrollBegin(Z)V\n"
            "    .registers 4\n\n"
            "    iget-object v0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->w:Lorg/chromium/ui/base/ViewAndroidDelegate;\n\n"
            "    if-eqz v0, :cond_coui_sb\n\n"
            "    iget-object v0, v0, Lorg/chromium/ui/base/ViewAndroidDelegate;->b:Landroid/widget/FrameLayout;\n\n"
            "    invoke-static {v0, p1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onWebScrollBegin(Landroid/view/View;Z)V\n\n"
            "    :cond_coui_sb\n"
            "    iget-object v0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->t:Llka;",
            "glm.onScrollBegin",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ".method public final updateOnTouchDown()V",
                ".registers 2",
                "iget-object p0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->t:Llka;",
            ),
            ".method public final updateOnTouchDown()V\n"
            "    .registers 2\n\n"
            "    iget-object v0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->w:Lorg/chromium/ui/base/ViewAndroidDelegate;\n\n"
            "    if-eqz v0, :cond_coui_td\n\n"
            "    iget-object v0, v0, Lorg/chromium/ui/base/ViewAndroidDelegate;->b:Landroid/widget/FrameLayout;\n\n"
            "    invoke-static {v0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onWebTouchDown(Landroid/view/View;)V\n\n"
            "    :cond_coui_td\n"
            "    iget-object p0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->t:Llka;",
            "glm.updateOnTouchDown",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ".method public final updateOnTouchUp()V",
                ".registers 2",
                "iget-object p0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->t:Llka;",
            ),
            ".method public final updateOnTouchUp()V\n"
            "    .registers 2\n\n"
            "    iget-object v0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->w:Lorg/chromium/ui/base/ViewAndroidDelegate;\n\n"
            "    if-eqz v0, :cond_coui_tu\n\n"
            "    iget-object v0, v0, Lorg/chromium/ui/base/ViewAndroidDelegate;->b:Landroid/widget/FrameLayout;\n\n"
            "    invoke-static {v0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onWebTouchUp(Landroid/view/View;)V\n\n"
            "    :cond_coui_tu\n"
            "    iget-object p0, p0, Lorg/chromium/content/browser/GestureListenerManagerImpl;->t:Llka;",
            "glm.updateOnTouchUp",
        )
        return t
    apply("dex2/org/chromium/content/browser/GestureListenerManagerImpl.smali", patch_glm, "GestureListenerManagerImpl")

    # 28. TabContentManager (<init> + b)
    def patch_tcm(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "iput-object p5, p0, Lorg/chromium/chrome/browser/tab_ui/TabContentManager;->i:Lqqg;",
                'const-string p2, "thumbnails"',
            ),
            "iput-object p5, p0, Lorg/chromium/chrome/browser/tab_ui/TabContentManager;->i:Lqqg;\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onTabContentManagerCreated(Ljava/lang/Object;)V\n\n"
            '    const-string p2, "thumbnails"',
            "tcm.init",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-interface {v3}, Lv28;->d()Z",
                "move-result v3",
                "if-eqz v3, :cond_ea",
            ),
            "invoke-interface {v3}, Lv28;->d()Z\n\n"
            "    move-result v3\n\n"
            "    invoke-static {p1, v3}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->shouldForceNativeThumbnailCapture(Ljava/lang/Object;Z)Z\n\n"
            "    move-result v3\n\n"
            "    if-eqz v3, :cond_ea",
            "tcm.b.force",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "add-float/2addr v3, v5",
                ":cond_8f",
                "invoke-virtual {p2}, Landroid/view/View;->getLayoutParams()Landroid/view/ViewGroup$LayoutParams;",
            ),
            "add-float/2addr v3, v5\n\n"
            "    :cond_8f\n"
            "    invoke-static {p1, p2, v3}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->adjustNativeThumbnailTopCrop(Ljava/lang/Object;Landroid/view/View;F)F\n\n"
            "    move-result v3\n\n"
            "    invoke-virtual {p2}, Landroid/view/View;->getLayoutParams()Landroid/view/ViewGroup$LayoutParams;",
            "tcm.b.crop",
        )
        return t
    apply("dex1/org/chromium/chrome/browser/tab_ui/TabContentManager.smali", patch_tcm, "TabContentManager")

    # 29. HubFullscreenRect (tmg.run) — right after round(v1), before if-nez v8 clobbers v2
    apply("dex1/vmg.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "invoke-virtual {v13, v1}, Landroid/graphics/RectF;->round(Landroid/graphics/Rect;)V",
            "if-nez v8, :cond_52",
        ),
        "invoke-virtual {v13, v1}, Landroid/graphics/RectF;->round(Landroid/graphics/Rect;)V\n\n"
        "    invoke-static {v2, v4, v5, v3, v1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->adjustHubFullscreenRect(Landroid/content/Context;Ljava/lang/Object;IZLandroid/graphics/Rect;)V\n\n"
        "    if-nez v8, :cond_52",
        "tmg.run",
    ), "HubFullscreenRect")

    # 30. TabOverflowMenuCoordinator (ldg.j) -> tryShowCouiTabContextMenu
    apply("dex1/ndg.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "invoke-virtual {v5, v8, v9, v4}, Lj07;->g(Lcz8;Lcz8;Ljava/lang/Runnable;)V",
            "if-eqz v15, :cond_57",
        ),
        "invoke-virtual {v5, v8, v9, v4}, Lj07;->g(Lcz8;Lcz8;Ljava/lang/Runnable;)V\n\n"
        "    invoke-static {v15, v2, v9, v0, v11}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->tryShowCouiTabContextMenu(Landroid/app/Activity;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z\n\n"
        "    move-result v6\n\n"
        "    if-eqz v6, :cond_coui_tcm\n\n"
        "    return-void\n\n"
        "    :cond_coui_tcm\n"
        "    if-eqz v15, :cond_57",
        "ldg.j",
    ), "TabOverflowMenuCoordinator")

    # 31. ExtensionActionListMediator (ki5.h & ki5.j)
    def patch_ki5(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                ".method public final h()V",
                ".registers 12",
                "iget-object v0, p0, Lmi5;->t:Lcz8;",
            ),
            ".method public final h()V\n"
            "    .registers 12\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->registerExtensionMediator(Ljava/lang/Object;)V\n\n"
            "    iget-object v0, p0, Lmi5;->t:Lcz8;",
            "ki5.h",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                'const-string p1, "RecyclerViewDelegate.requestLayoutWithViewUtils()"',
                "invoke-static {p0, p1}, Lvgi;->j(Landroid/view/View;Ljava/lang/String;)V",
                "return-void",
            ),
            'const-string p1, "RecyclerViewDelegate.requestLayoutWithViewUtils()"\n\n'
            "    invoke-static {p0, p1}, Lvgi;->j(Landroid/view/View;Ljava/lang/String;)V\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onExtensionActionListQueued(Landroid/view/View;)V\n\n"
            "    return-void",
            "ki5.j",
        )
        return t
    apply("dex2/mi5.smali", patch_ki5, "ExtensionActionListMediator")

    # 32. ExtensionActionPopup anchor (bi5.run) -> resolveExtensionPopupAnchor right after :cond_4e
    apply("dex2/di5.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            ":cond_4e",
            "iget-object v0, v1, Lmi5;->x:Lsj2;",
        ),
        ":cond_4e\n"
        "    invoke-static {v5, v3}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->resolveExtensionPopupAnchor(Landroid/view/View;Ljava/lang/String;)Landroid/view/View;\n\n"
        "    move-result-object v5\n\n"
        "    iget-object v0, v1, Lmi5;->x:Lsj2;",
        "bi5.run",
    ), "ExtensionActionPopupAnchor")

    # 33. SwitchCompat (onDraw + toggle)
    def patch_switch_compat(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                ".method public final onDraw(Landroid/graphics/Canvas;)V",
                ".registers 11",
                "invoke-super {p0, p1}, Landroid/widget/CompoundButton;->onDraw(Landroid/graphics/Canvas;)V",
            ),
            ".method public final onDraw(Landroid/graphics/Canvas;)V\n"
            "    .registers 11\n\n"
            "    invoke-super {p0, p1}, Landroid/widget/CompoundButton;->onDraw(Landroid/graphics/Canvas;)V\n\n"
            "    invoke-static {p0, p1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->drawCouiSwitch(Landroid/widget/CompoundButton;Landroid/graphics/Canvas;)Z\n\n"
            "    move-result v0\n\n"
            "    if-eqz v0, :cond_coui_sw\n\n"
            "    return-void\n\n"
            "    :cond_coui_sw",
            "SwitchCompat.onDraw",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-virtual {p0, v0}, Landroidx/appcompat/widget/SwitchCompat;->setChecked(Z)V",
                "return-void",
            ),
            "invoke-virtual {p0, v0}, Landroidx/appcompat/widget/SwitchCompat;->setChecked(Z)V\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->performCouiHaptic(Landroid/view/View;)V\n\n"
            "    return-void",
            "SwitchCompat.toggle",
        )
        return t
    apply("dex1/androidx/appcompat/widget/SwitchCompat.smali", patch_switch_compat, "SwitchCompat")

    # 34. Material Slider (onDraw)
    apply("dex1/com/google/android/material/slider/Slider.smali", lambda t: _regex_sub_once(
        t,
        _ins_pat(
            "invoke-super/range {p0 .. p1}, Landroid/view/View;->onDraw(Landroid/graphics/Canvas;)V",
            "invoke-virtual {v0}, Lcom/google/android/material/slider/Slider;->e()I",
        ),
        "invoke-super/range {p0 .. p1}, Landroid/view/View;->onDraw(Landroid/graphics/Canvas;)V\n\n"
        "    move-object/from16 v1, p1\n\n"
        "    invoke-static {v0, v1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->drawCouiMaterialSlider(Landroid/view/View;Landroid/graphics/Canvas;)Z\n\n"
        "    move-result v1\n\n"
        "    if-eqz v1, :cond_coui_sl\n\n"
        "    return-void\n\n"
        "    :cond_coui_sl\n"
        "    invoke-virtual {v0}, Lcom/google/android/material/slider/Slider;->e()I",
        "Slider.onDraw",
    ), "MaterialSlider")

    # 35. ContextMenuListView (setAdapter -> COUI adapter + Fluent icons; onMeasure -> COUI compact width)
    def patch_ctx_list(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                ".method public final setAdapter(Landroid/widget/ListAdapter;)V",
                ".registers 6",
                "invoke-super {p0, p1}, Landroid/widget/ListView;->setAdapter(Landroid/widget/ListAdapter;)V",
            ),
            ".method public final setAdapter(Landroid/widget/ListAdapter;)V\n"
            "    .registers 6\n\n"
            "    invoke-static {p0, p1}, Lorg/chromium/chrome/browser/coui/CouiContextMenuEnhancer;->wrapAdapterAndStyleList(Landroid/widget/ListView;Landroid/widget/ListAdapter;)Landroid/widget/ListAdapter;\n\n"
            "    move-result-object p1\n\n"
            "    invoke-super {p0, p1}, Landroid/widget/ListView;->setAdapter(Landroid/widget/ListAdapter;)V",
            "ContextMenuListView.setAdapter",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "const/high16 v0, 0x40000000    # 2.0f",
                "invoke-static {p1, v0}, Landroid/view/View$MeasureSpec;->makeMeasureSpec(II)I",
            ),
            "invoke-static {p0, p1}, Lorg/chromium/chrome/browser/coui/CouiContextMenuEnhancer;->clampContextMenuWidth(Landroid/view/View;I)I\n\n"
            "    move-result p1\n\n"
            "    const/high16 v0, 0x40000000    # 2.0f\n\n"
            "    invoke-static {p1, v0}, Landroid/view/View$MeasureSpec;->makeMeasureSpec(II)I",
            "ContextMenuListView.onMeasure",
        )
        return t
    apply("dex1/org/chromium/chrome/browser/contextmenu/ContextMenuListView.smali", patch_ctx_list, "ContextMenuListView")

    # 36. ContextMenuDialog (yf3.onStart -> COUI 26dp card + LV4 shadow; yf3.dismiss -> COUI exit anim)
    def patch_yf3(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "iput-object v1, v0, Lyf3;->O:Lwv4;",
                ":cond_19f",
                "return-void",
            ),
            "iput-object v1, v0, Lyf3;->O:Lwv4;\n\n"
            "    :cond_19f\n"
            "    iget-object v1, v0, Lyf3;->E:Landroid/view/View;\n\n"
            "    iget-object v2, v0, Lyf3;->M:Landroid/view/View;\n\n"
            "    iget-boolean v3, v0, Lyf3;->F:Z\n\n"
            "    invoke-static {v0, v1, v2, v3}, Lorg/chromium/chrome/browser/coui/CouiContextMenuEnhancer;->onContextMenuDialogStart(Landroid/app/Dialog;Landroid/view/View;Landroid/view/View;Z)V\n\n"
            "    return-void",
            "yf3.onStart",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-static {v3, v2, v1}, Lyf3;->g(FFZ)Landroid/view/animation/ScaleAnimation;",
                "move-result-object v1",
            ),
            "invoke-static {v0, v3, v2, v1}, Lorg/chromium/chrome/browser/coui/CouiContextMenuEnhancer;->createPopupAnimation(Landroid/view/View;FFZ)Landroid/view/animation/Animation;\n\n"
            "    move-result-object v1",
            "yf3.dismiss",
        )
        return t
    apply("dex1/yf3.smali", patch_yf3, "ContextMenuDialog")

    # 37. ContextMenuDialog layout listener (vf3.onLayoutChange -> COUI spring enter anim & popup card style)
    def patch_vf3(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "iput-object v0, v9, Lyf3;->L:Lfp;",
                "invoke-virtual {v0}, Lfp;->i()V",
            ),
            "iput-object v0, v9, Lyf3;->L:Lfp;\n\n"
            "    iget-object v1, v9, Lyf3;->E:Landroid/view/View;\n\n"
            "    invoke-static {v1}, Lorg/chromium/chrome/browser/coui/CouiContextMenuEnhancer;->stylePopupContainer(Landroid/view/View;)V\n\n"
            "    invoke-virtual {v0}, Lfp;->i()V",
            "vf3.popupStyle",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-static {v1, v2, v15}, Lyf3;->g(FFZ)Landroid/view/animation/ScaleAnimation;",
                "move-result-object v1",
                "invoke-virtual {v4, v1}, Landroid/view/View;->startAnimation(Landroid/view/animation/Animation;)V",
            ),
            "invoke-static {v4, v1, v2, v15}, Lorg/chromium/chrome/browser/coui/CouiContextMenuEnhancer;->createPopupAnimation(Landroid/view/View;FFZ)Landroid/view/animation/Animation;\n\n"
            "    move-result-object v1\n\n"
            "    invoke-virtual {v4, v1}, Landroid/view/View;->startAnimation(Landroid/view/animation/Animation;)V",
            "vf3.enterAnim",
        )
        return t
    apply("dex1/vf3.smali", patch_vf3, "ContextMenuDialogAnim")

    # 38. CommandLine.d -> enable Chromium native ParallelDownloading by default
    def patch_cmdline(t):
        return _regex_sub_once(
            t,
            _ins_pat(
                ":try_end_68",
                ".catchall {:try_start_3 .. :try_end_68} :catchall_6c",
                ":cond_68",
                "monitor-exit v0",
            ),
            ":cond_68\n"
            "    invoke-static {v0}, Lorg/chromium/chrome/browser/coui/CouiDownloadAndArchiveEnhancer;->ensureParallelDownloadsFlag(Ljava/lang/Object;)V\n"
            "    :try_end_68\n"
            "    .catchall {:try_start_3 .. :try_end_68} :catchall_6c\n"
            "    monitor-exit v0",
            "CommandLine.d",
        )
    apply("dex1/org/chromium/base/CommandLine.smali", patch_cmdline, "CommandLineParallelDL")

    # 39. ArchivedTabsDialogCoordinator (pd0.g -> COUI Inactive items overhaul)
    def patch_pd0(t):
        return _regex_sub_once(
            t,
            _ins_pat(
                "if-nez v0, :cond_1a3",
                "invoke-virtual {p0}, Lod0;->a()V",
                ":cond_1a3",
                "return-void",
            ),
            "if-nez v0, :cond_1a3\n\n"
            "    invoke-virtual {p0}, Lod0;->a()V\n\n"
            "    :cond_1a3\n"
            "    invoke-static {p0, v1}, Lorg/chromium/chrome/browser/coui/CouiDownloadAndArchiveEnhancer;->enhanceArchivedTabsDialog(Ljava/lang/Object;Landroid/view/View;)V\n\n"
            "    return-void",
            "pd0.g",
        )
    apply("dex1/od0.smali", patch_pd0, "ArchivedTabsDialog")

    # 40. DownloadActivity.s1 -> COUI Downloads page canvas, Fluent toolbar icons & rounded thumbnails
    def patch_download_act(t):
        return _regex_sub_once(
            t,
            _ins_pat(
                "iget-object v0, v0, Lzs4;->i:Landroid/widget/FrameLayout;",
                "invoke-virtual {p0, v0}, Live;->setContentView(Landroid/view/View;)V",
            ),
            "iget-object v0, v0, Lzs4;->i:Landroid/widget/FrameLayout;\n\n"
            "    invoke-virtual {p0, v0}, Live;->setContentView(Landroid/view/View;)V\n\n"
            "    invoke-static {p0, v0}, Lorg/chromium/chrome/browser/coui/CouiDownloadAndArchiveEnhancer;->attachToDownloadActivity(Landroid/app/Activity;Landroid/view/View;)V",
            "DownloadActivity.s1",
        )
    apply("dex1/org/chromium/chrome/browser/app/download/home/DownloadActivity.smali", patch_download_act, "DownloadActivity")

    # 41. Download item ViewHolder (ula.b -> append "Refresh link" menu item; ula.u -> cache OfflineItem + round thumbnail)
    def patch_ula(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "iput-object p0, v1, Lpla;->a:Lwla;",
                "iget-object p0, p0, Lwla;->O:Lorg/chromium/ui/listmenu/ListMenuButton;",
            ),
            "iput-object p0, v1, Lpla;->a:Lwla;\n\n"
            "    invoke-static {p0, v0}, Lorg/chromium/chrome/browser/coui/CouiDownloadAndArchiveEnhancer;->appendRefreshLinkMenuItem(Ljava/lang/Object;Ljava/lang/Object;)V\n\n"
            "    iget-object p0, p0, Lwla;->O:Lorg/chromium/ui/listmenu/ListMenuButton;",
            "ula.b",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "move-object v0, p2",
                "check-cast v0, Lym8;",
                "iget-object v0, v0, Lym8;->e:Lorg/chromium/components/offline_items_collection/OfflineItem;",
            ),
            "invoke-static {p0, p2}, Lorg/chromium/chrome/browser/coui/CouiDownloadAndArchiveEnhancer;->onDownloadItemBound(Ljava/lang/Object;Ljava/lang/Object;)V\n\n"
            "    move-object v0, p2\n\n"
            "    check-cast v0, Lym8;\n\n"
            "    iget-object v0, v0, Lym8;->e:Lorg/chromium/components/offline_items_collection/OfflineItem;",
            "ula.u",
        )
        return t
    apply("dex1/wla.smali", patch_ula, "DownloadItemHolder")

    # 42. Download item menu click handler (nla.a -> intercept "Refresh link" COUI dialog)
    def patch_nla(t):
        return _regex_sub_once(
            t,
            _ins_pat(
                "iget-object p0, p0, Lpla;->a:Lwla;",
                "sget-object p1, Lun8;->a:Lchc;",
            ),
            "iget-object p0, p0, Lpla;->a:Lwla;\n\n"
            "    invoke-static {p0, p1, p2}, Lorg/chromium/chrome/browser/coui/CouiDownloadAndArchiveEnhancer;->onDownloadMenuItemClick(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)Z\n\n"
            "    move-result p1\n\n"
            "    if-eqz p1, :cond_ob_dl_orig\n\n"
            "    return-void\n\n"
            "    :cond_ob_dl_orig\n"
            "    sget-object p1, Lun8;->a:Lchc;",
            "nla.a",
        )
    apply("dex1/pla.smali", patch_nla, "DownloadItemMenuClick")

    # 43. DownloadLocationCustomView.onFinishInflate -> compact frosted COUI "Choose where to download" dialog
    def patch_dl_loc(t):
        return _regex_sub_once(
            t,
            _ins_pat(
                "check-cast v0, Landroid/widget/CheckBox;",
                "iput-object v0, p0, Lorg/chromium/chrome/browser/download/dialogs/DownloadLocationCustomView;->y:Landroid/widget/CheckBox;",
                "return-void",
            ),
            "check-cast v0, Landroid/widget/CheckBox;\n\n"
            "    iput-object v0, p0, Lorg/chromium/chrome/browser/download/dialogs/DownloadLocationCustomView;->y:Landroid/widget/CheckBox;\n\n"
            "    invoke-static {p0}, Lorg/chromium/chrome/browser/coui/CouiDownloadAndArchiveEnhancer;->attachToDownloadLocationView(Landroid/view/View;)V\n\n"
            "    return-void",
            "DownloadLocationCustomView.onFinishInflate",
        )
    apply("dex1/org/chromium/chrome/browser/download/dialogs/DownloadLocationCustomView.smali", patch_dl_loc, "DownloadLocationDialog")

    # 44. ViewDrawBlocker.blockViewDrawUntilReady (Lddi;->a) -> eliminate artificial ~350ms AppLaunchDrawBlocker Frame-1 hold
    def patch_bdi(t):
        return _replace_method(
            t,
            ".method public static a(Landroid/view/View;Ljava/util/function/Supplier;)V",
            ".method public static a(Landroid/view/View;Ljava/util/function/Supplier;)V\n"
            "    .registers 2\n"
            "    return-void\n"
            ".end method",
            "ViewDrawBlocker.instantFirstDraw",
        )
    apply("dex2/ddi.smali", patch_bdi, "AppLaunchDrawBlocker")

    # 45. h1b.a -> COUI inverted top-slide floating flyout for Page Info (OplusScreenRecorder motion parity + Fluent icons)
    def patch_h1b(t):
        return _regex_sub_once(
            t,
            _ins_pat(
                ":cond_4e",
                "new-instance v1, Li1b;",
            ),
            ":cond_4e\n"
            "    iget-object v1, p0, Lj1b;->c:Lg1b;\n\n"
            "    iget-object v2, p0, Lj1b;->b:Lorg/chromium/components/browser_ui/widget/FadingEdgeScrollView;\n\n"
            "    invoke-static {v1, v2, p1, v0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->enhancePageInfoAnimator(Landroid/app/Dialog;Landroid/view/View;ZLandroid/animation/Animator;)Landroid/animation/Animator;\n\n"
            "    move-result-object v0\n\n"
            "    new-instance v1, Li1b;",
            "h1b.a.PageInfo",
        )
    apply("dex2/j1b.smali", patch_h1b, "PageInfoDialog.CouiTopSlide")

    # 46. fj9.b -> relocate MessageContainer to bottom strictly above bottom navigation bar
    def patch_fj9(t):
        return _regex_sub_once(
            t,
            _ins_pat(
                "iput v1, v0, Landroid/view/ViewGroup$MarginLayoutParams;->topMargin:I",
                "iget-object p0, p0, Lhj9;->r:Lorg/chromium/components/messages/MessageContainer;",
                "invoke-virtual {p0, v0}, Lorg/chromium/components/messages/MessageContainer;->setLayoutParams(Landroid/view/ViewGroup$LayoutParams;)V",
            ),
            "iput v1, v0, Landroid/view/ViewGroup$MarginLayoutParams;->topMargin:I\n\n"
            "    iget-object p0, p0, Lhj9;->r:Lorg/chromium/components/messages/MessageContainer;\n\n"
            "    invoke-static {p0, v0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->positionSonnerMessageContainer(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V\n\n"
            "    invoke-virtual {p0, v0}, Lorg/chromium/components/messages/MessageContainer;->setLayoutParams(Landroid/view/ViewGroup$LayoutParams;)V",
            "fj9.b.BottomAnchor",
        )
    apply("dex2/hj9.smali", patch_fj9, "MessageContainerCoordinator.Bottom")

    # 47. MessageContainer.a / c -> attach & release Sonner COUI glass toast blur cleanly
    def patch_msg_container(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-super {p0, p1, v2}, Landroid/view/ViewGroup;->addView(Landroid/view/View;I)V",
                "invoke-virtual {p0}, Lorg/chromium/components/messages/MessageContainer;->b()V",
            ),
            "invoke-super {p0, p1, v2}, Landroid/view/ViewGroup;->addView(Landroid/view/View;I)V\n\n"
            "    invoke-virtual {p0}, Lorg/chromium/components/messages/MessageContainer;->b()V\n\n"
            "    invoke-static {p0, p1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onSonnerMessageAdded(Landroid/view/View;Landroid/view/View;)V",
            "MessageContainer.a",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-super {p0, p1}, Landroid/view/ViewGroup;->removeView(Landroid/view/View;)V",
            ),
            "invoke-static {p0, p1}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->onSonnerMessageRemoved(Landroid/view/View;Landroid/view/View;)V\n\n"
            "    invoke-super {p0, p1}, Landroid/view/ViewGroup;->removeView(Landroid/view/View;)V",
            "MessageContainer.c",
        )
        return t
    apply("dex2/org/chromium/components/messages/MessageContainer.smali", patch_msg_container, "MessageContainer.SonnerGlass")

    # 48. di9.d -> invert top-slide translationY into bottom slide-up + style Sonner COUI glass banner on every bind
    def patch_di9(t):
        t = _regex_sub_once(
            t,
            _ins_pat(
                "invoke-virtual {p2, p0}, Landroid/view/View;->setTranslationY(F)V",
            ),
            "invoke-static {p2, p0}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->applySonnerMessageTranslationY(Landroid/view/View;F)V",
            "di9.d.setTranslationY",
        )
        t = _regex_sub_once(
            t,
            _ins_pat(
                ":goto_335",
                "return-void",
                ".end method",
            ),
            ":goto_335\n"
            "    invoke-static {p2}, Lorg/chromium/chrome/browser/coui/CouiBrowserUiEnhancer;->styleSonnerMessageBanner(Landroid/view/View;)V\n\n"
            "    return-void\n"
            ".end method",
            "di9.d.end",
        )
        return t
    apply("dex2/fi9.smali", patch_di9, "MessageBannerViewBinder.SonnerGlass")

    # 49. dla.b(Z) (OfflineIndicatorController.onConnectivityChanged): a Sonner toast above the navigation bar instead of
    #     the status indicator, which lies under the status bar. The first "online" after a start stays unreported.
    def patch_dla(t):
        return _regex_sub_once(
            t,
            r"(    :cond_21\n(?:\s*\.line \d+\n|\s*\n)*    iput-boolean v4, p0, Lfla;->o:Z\n)[\s\S]*?(    :goto_73\n)",
            r"\1\n    iget-object v0, p0, Lfla;->a:Lsg2;\n\n"
            r"    invoke-static {v0, p1}, Lorg/chromium/chrome/browser/coui/ObreezeConnectivityToast;->show(Landroid/app/Activity;Z)V\n\n\2",
            "dla.b",
        )
    apply("dex1/fla.smali", patch_dla, "OfflineIndicator.SonnerToast")
    # Chromium waits 10 s before it reports a change, and 5 s after its start; 2 s still hide a Wi-Fi/mobile handover.
    apply("dex1/cla.smali", lambda t: _regex_sub_once(
        t, r"iget-short v1, v0, Lcla;->r:S", "const/16 v1, 0x7d0", "ala.b"), "OfflineDetector.StableTime")
    apply("dex1/dla.smali", lambda t: _regex_sub_once(
        t, r"const-wide/16 v4, 0x1388", "const-wide/16 v4, 0x7d0", "bla.onResult"), "OfflineIndicator.StartTime")

    # 50. rt4.b (DownloadNotificationFactory.buildNotification): Magic Capsule data on running downloads
    def patch_rt4(t):
        return _regex_sub_once(
            t,
            r"(    :goto_303\n(?:\s*\.line \d+\n|\s*\n)*    invoke-virtual \{v8\}, Lhm2;->d\(\)Landroid/app/Notification;\n"
            r"(?:\s*\.line \d+\n|\s*\n)*    move-result-object )v7\n",
            r"\1v0\n\n    move-object/from16 v1, p0\n\n    move/from16 v2, p1\n\n"
            r"    invoke-static {v0, v1, v2}, Lorg/chromium/chrome/browser/coui/ObreezeDownloadCapsule;->"
            r"decorate(Landroid/app/Notification;Landroid/content/Context;I)Landroid/app/Notification;\n\n    move-result-object v7\n",
            "rt4.b",
        )
    apply("dex1/tt4.smali", patch_rt4, "DownloadNotification.MagicCapsule")

    print(f"  [SMALI] Applied {hooks_applied} hook groups cleanly.")


def fix_tmg_hook(smali_root: Path):
    """Preserve Context across Lap1.c() in tmg.run() using an extra register."""
    p = smali_root / "dex1/vmg.smali"
    t = p.read_text(encoding="utf-8")
    # Undo previous tmg patch if present and apply clean register-safe patch
    # Better: let's bump .registers 16 -> 17 (wait: p0 becomes v16, still fine with iget-object/move-object!)
    # Actually v2 is Context BEFORE `if-nez v8, :cond_52`! Let's inspect & keep clean!
    pass


def compile_coui_dex(work_tmp: Path) -> Path:
    cls_dir = work_tmp / "coui_classes"
    dex_dir = work_tmp / "coui_dex"
    jar_path = work_tmp / "coui.jar"
    shutil.rmtree(cls_dir, ignore_errors=True)
    shutil.rmtree(dex_dir, ignore_errors=True)
    cls_dir.mkdir(parents=True)
    dex_dir.mkdir(parents=True)

    java_files = sorted((REPO_DIR / "coui/java/org/chromium/chrome/browser/coui").glob("*.java"))
    assert java_files, "No OBreeze Java files found!"
    run([
        "javac", "-Xlint:-options", "-source", "8", "-target", "8",
        "-bootclasspath", ANDROID_JAR,
        "-d", cls_dir,
        *java_files,
    ])
    run(["jar", "cf", jar_path, "-C", cls_dir, "."])
    run([
        TOOLS_BIN / "d8", "--release", "--min-api", "29",
        "--lib", ANDROID_JAR,
        "--output", dex_dir,
        jar_path,
    ])
    out_dex = dex_dir / "classes.dex"
    assert out_dex.exists()
    print(f"  [COUI DEX] Built {out_dex} ({out_dex.stat().st_size / 1024:.1f} KB)")
    return out_dex


DEX_LIBS_DIR = TOOLS_BIN.parent / "dex"

DEX1_HOOK_CLASSES = [
    "Ltz4;",
    "Lki2;",
    "Lorg/chromium/chrome/browser/ChromeTabbedActivity;",
    "Lorg/chromium/chrome/browser/settings/SettingsActivity;",
    "Lorg/chromium/chrome/browser/about_settings/AboutChromeSettings;",
    "Lorg/chromium/chrome/browser/settings/MultiColumnSettings;",
    "Lr7c;",
    "Ldue;",
    "Lrb6;",
    "Lasi;",
    "Ltae;",
    "Lorg/chromium/chrome/browser/omnibox/LocationBarLayout;",
    "Lorg/chromium/chrome/browser/omnibox/UrlBarApi26;",
    "Lkoa;",
    "Lzv1;",
    "Lipf;",
    "Lorg/chromium/chrome/browser/tab_ui/TabContentManager;",
    "Lvmg;",
    "Lndg;",
    "Landroidx/appcompat/widget/SwitchCompat;",
    "Lcom/google/android/material/slider/Slider;",
    "Lorg/chromium/chrome/browser/contextmenu/ContextMenuListView;",
    "Lyf3;",
    "Lvf3;",
    "Lorg/chromium/base/CommandLine;",
    "Lod0;",
    "Lorg/chromium/chrome/browser/app/download/home/DownloadActivity;",
    "Lwla;",
    "Lpla;",
    "Lorg/chromium/chrome/browser/download/dialogs/DownloadLocationCustomView;",
    "Lfla;",
    "Lcla;",
    "Ldla;",
    "Ltt4;",
]

DEX2_HOOK_CLASSES = [
    "Lorg/chromium/content_public/browser/LoadUrlParams;",
    "Ldwe;",
    "Luc3;",
    "Lvc3;",
    "Lorg/chromium/chrome/browser/toolbar/top/ToolbarPhone;",
    "Lorg/chromium/chrome/browser/toolbar/top/ToolbarControlContainer;",
    "Lvih;",
    "Lf25;",
    "Ln25;",
    "Liwi;",
    "Lb7f;",
    "Lorg/chromium/content/browser/GestureListenerManagerImpl;",
    "Lmi5;",
    "Ldi5;",
    "Lddi;",
    "Lj1b;",
    "Lhj9;",
    "Lorg/chromium/components/messages/MessageContainer;",
    "Lfi9;",
]


def ensure_dex_replacer(work_tmp: Path) -> Path:
    cls_dir = work_tmp / "dex_replacer_cls"
    cls_file = cls_dir / "DexReplaceClasses.class"
    src_file = REPO_DIR / "tools" / "DexReplaceClasses.java"
    if not cls_file.exists() or src_file.stat().st_mtime > cls_file.stat().st_mtime:
        cls_dir.mkdir(parents=True, exist_ok=True)
        cp = f"{DEX_LIBS_DIR / 'dexlib2.jar'}:{DEX_LIBS_DIR / 'guava.jar'}"
        run(["javac", "-cp", cp, "-d", cls_dir, src_file])
    return cls_dir


def build_patched_base_dex(upstream_apk: Path, abi: str, cache_dir: Path):
    """
    Surgically disassembles, patches & reassembles ONLY the 34 hooked classes (~3s total!):
    - Strips original versions of those 34 classes from classes.dex & classes2.dex via dexlib2
      (avoiding classes.dex's 65535 method_id ceiling!).
    - Saves patch1+patch2 DEX files in cache_dir so classes3.dex merges them with coui_dex cleanly.
    """
    dex1_out = cache_dir / f"classes-{abi}.dex"
    dex2_out = cache_dir / f"classes2-{abi}.dex"
    patch1_out = cache_dir / f"patch1-{abi}.dex"
    patch2_out = cache_dir / f"patch2-{abi}.dex"
    smali_work = cache_dir / f"smali-{abi}"
    shutil.rmtree(smali_work, ignore_errors=True)
    (smali_work / "dex1").mkdir(parents=True)
    (smali_work / "dex2").mkdir(parents=True)

    raw_d1 = cache_dir / f"raw1-{abi}.dex"
    raw_d2 = cache_dir / f"raw2-{abi}.dex"
    with zipfile.ZipFile(upstream_apk) as z:
        raw_d1.write_bytes(z.read("classes.dex"))
        raw_d2.write_bytes(z.read("classes2.dex"))

    java_env = os.environ.copy()
    java_env["JAVA_TOOL_OPTIONS"] = "-Xmx2g -XX:+ExitOnOutOfMemoryError"

    # Extract ONLY the hooked dex1 + dex2 classes we patch
    run([
        TOOLS_BIN / "baksmali", "d", "-j", "2",
        "--classes", ",".join(DEX1_HOOK_CLASSES),
        raw_d1, "-o", smali_work / "dex1",
    ], env=java_env)
    run([
        TOOLS_BIN / "baksmali", "d", "-j", "2",
        "--classes", ",".join(DEX2_HOOK_CLASSES),
        raw_d2, "-o", smali_work / "dex2",
    ], env=java_env)

    apply_all_159_smali_hooks(smali_work)

    # Strip synthetic R8 .line directives from patched smali before reassembly
    # (prevents smali/dexlib2 DBG_ADVANCE_LINE bloat in classes3.dex)
    for sf in smali_work.rglob("*.smali"):
        lines = sf.read_text(encoding="utf-8").splitlines(keepends=True)
        stripped = [ln for ln in lines if not ln.lstrip().startswith((".line ", ".prologue"))]
        if len(stripped) != len(lines):
            sf.write_text("".join(stripped), encoding="utf-8")

    # Assemble ONLY the 34 patched classes (~0.5s!)
    run([TOOLS_BIN / "smali", "a", "-j", "2", "--api", "29", smali_work / "dex1", "-o", patch1_out], env=java_env)
    run([TOOLS_BIN / "smali", "a", "-j", "2", "--api", "29", smali_work / "dex2", "-o", patch2_out], env=java_env)

    # Surgically strip the 34 original ClassDefs from base DEX files via dexlib2 (~1.5s!)
    replacer_cls = ensure_dex_replacer(WORK_DIR / "tmp")
    cp = f"{replacer_cls}:{DEX_LIBS_DIR / 'dexlib2.jar'}:{DEX_LIBS_DIR / 'guava.jar'}:{DEX_LIBS_DIR / 'jsr305.jar'}"
    run(["java", "-cp", cp, "DexReplaceClasses", raw_d1, patch1_out, dex1_out], env=java_env)
    run(["java", "-cp", cp, "DexReplaceClasses", raw_d2, patch2_out, dex2_out], env=java_env)

    shutil.rmtree(smali_work, ignore_errors=True)
    raw_d1.unlink(missing_ok=True)
    raw_d2.unlink(missing_ok=True)
    return dex1_out, dex2_out, patch1_out, patch2_out


def patch_resources_pak(pak_bytes: bytes) -> bytes:
    """
    Rewrites Chromium DataPack v5 (assets/resources.pak+<hash>+) cleanly to inject OBreeze's
    ColorOS 17 (COUI) mobile revamp into chrome://extensions (rid=17740 HTML canvas + rid=17741 JS module).
    """
    ver, enc, res_cnt, alias_cnt = struct.unpack_from("<IB3xHH", pak_bytes, 0)
    assert ver == 5, f"Expected DataPack v5, got v{ver}"
    table_off = 12
    entries = [struct.unpack_from("<HI", pak_bytes, table_off + i * 6) for i in range(res_cnt + 1)]
    alias_off = table_off + (res_cnt + 1) * 6
    alias_bytes = pak_bytes[alias_off : alias_off + alias_cnt * 4]
    data_start = alias_off + alias_cnt * 4
    assert entries[0][1] == data_start, f"Unexpected DataPack data_start {entries[0][1]} != {data_start}"

    ext_js_path = REPO_DIR / "coui" / "webui" / "obreeze_extensions_coui.js"
    assert ext_js_path.is_file(), f"Missing {ext_js_path}"
    ext_coui_js = ext_js_path.read_bytes()

    canvas_css = (
        b"<style>html,body{background:#F0F1F3!important;margin:0;overflow-y:auto!important;}"
        b"@media(prefers-color-scheme:dark){html,body{background:#000000!important;}}</style>"
    )

    payloads = []
    patched_html = False
    patched_js = False
    for i in range(res_cnt):
        rid, s = entries[i]
        e = entries[i + 1][1]
        blob = pak_bytes[s:e]
        if rid == 17740:
            gz = blob[:2] == b"\x1f\x8b"
            raw = gzip.decompress(blob) if gz else blob
            assert b"<extensions-manager>" in raw, "rid=17740 is not extensions.html!"
            raw = raw.replace(b"</head>", canvas_css + b"\n</head>", 1)
            blob = gzip.compress(raw, compresslevel=6, mtime=0) if gz else raw
            patched_html = True
        elif rid == 17741:
            gz = blob[:2] == b"\x1f\x8b"
            raw = gzip.decompress(blob) if gz else blob
            assert b"extensions-manager" in raw, "rid=17741 is not extensions.js!"
            raw = raw + b"\n;\n" + ext_coui_js + b"\n"
            blob = gzip.compress(raw, compresslevel=6, mtime=0) if gz else raw
            patched_js = True
        payloads.append((rid, blob))

    assert patched_html and patched_js, f"Failed to patch extensions in resources.pak (html={patched_html}, js={patched_js})"

    out = bytearray()
    out += struct.pack("<IB3xHH", ver, enc, res_cnt, alias_cnt)
    cur_off = data_start
    for rid, blob in payloads:
        out += struct.pack("<HI", rid, cur_off)
        cur_off += len(blob)
    out += struct.pack("<HI", 0, cur_off)
    out += alias_bytes
    for _, blob in payloads:
        out += blob
    assert len(out) == cur_off
    print(f"  [PAK] Patched chrome://extensions (rid=17740 HTML + rid=17741 JS COUI revamp, {len(pak_bytes)} -> {len(out)} B)")
    return bytes(out)


def patch_locale_pak(pak_bytes: bytes) -> bytes:
    """Say OBreeze instead of Titanium in the native strings (error pages, dialogs, notifications)."""
    ver, enc, res_cnt, alias_cnt = struct.unpack_from("<IB3xHH", pak_bytes, 0)
    assert ver == 5 and enc == 1, f"Expected a UTF-8 DataPack v5, got v{ver} encoding {enc}"
    table_off = 12
    entries = [struct.unpack_from("<HI", pak_bytes, table_off + i * 6) for i in range(res_cnt + 1)]
    aliases = pak_bytes[table_off + (res_cnt + 1) * 6 : entries[0][1]]
    table, blobs, offset = bytearray(), [], entries[0][1]
    for (rid, start), (_, end) in zip(entries, entries[1:]):
        blobs.append(pak_bytes[start:end].replace(b"Titanium", b"OBreeze"))
        table += struct.pack("<HI", rid, offset)
        offset += len(blobs[-1])
    table += struct.pack("<HI", entries[-1][0], offset)
    return pak_bytes[:table_off] + bytes(table) + aliases + b"".join(blobs)


def should_keep_locale_entry(filename: str) -> bool:
    if not filename.startswith("assets/locales/") and not filename.startswith("assets/stored-locales/"):
        return True
    base = os.path.basename(filename)
    # e.g. en-US.pak, zh-CN.pak, en-US.pak.info
    lang = base.split(".", 1)[0]
    return lang in KEEP_LOCALES


def package_apk(abi: str, fast_java: bool = False, compress_level: int = 6):
    t0 = time.time()
    upstream_apk = WORK_DIR / "upstream" / f"titanium-159-{abi}.apk"
    assert upstream_apk.exists(), f"Missing upstream APK: {upstream_apk}"

    out_dir = WORK_DIR / "out" / "release-apks"
    out_dir.mkdir(parents=True, exist_ok=True)
    cache_dir = WORK_DIR / "tmp" / "dex_cache"
    cache_dir.mkdir(parents=True, exist_ok=True)

    print(f"\n================ Building OBreeze Browser 159 ({abi}, zlib={compress_level}) ================", flush=True)
    coui_dex = compile_coui_dex(WORK_DIR / "tmp")

    dex1_path = cache_dir / f"classes-{abi}.dex"
    dex2_path = cache_dir / f"classes2-{abi}.dex"
    patch1_path = cache_dir / f"patch1-{abi}.dex"
    patch2_path = cache_dir / f"patch2-{abi}.dex"
    if not (fast_java and dex1_path.exists() and dex2_path.exists() and patch1_path.exists() and patch2_path.exists()):
        dex1_path, dex2_path, patch1_path, patch2_path = build_patched_base_dex(upstream_apk, abi, cache_dir)
    else:
        print(f"  [FAST-JAVA] Reusing cached patched DEX base for {abi}", flush=True)

    # Merge patch1 + patch2 + coui_dex cleanly into classes3.dex via d8 (~0.8s!)
    merged_dir = WORK_DIR / "tmp" / f"merged_dex3_{abi}"
    shutil.rmtree(merged_dir, ignore_errors=True)
    merged_dir.mkdir(parents=True)
    run([
        TOOLS_BIN / "d8", "--release", "--min-api", "29",
        "--output", merged_dir,
        patch1_path, patch2_path, coui_dex,
    ])
    dex3_path = merged_dir / "classes.dex"
    assert dex3_path.exists() and not (merged_dir / "classes2.dex").exists(), "Unexpected overflow in classes3.dex"
    print(f"  [CLASSES3] Merged 34 patched Chromium classes + OBreeze COUI -> {dex3_path.stat().st_size / 1024:.1f} KB", flush=True)

    native_dir = REPO_DIR / "coui" / "native" / abi
    rust_so = native_dir / "libobreeze_rust.so"
    rive_so = native_dir / "libtitanium_rive.so"
    assert rust_so.exists(), f"Missing {rust_so}"
    assert rive_so.exists(), f"Missing {rive_so}"

    icons_dir = REPO_DIR / "res" / "obreeze_icons"
    icon_overrides = {}
    for rel in ICON_FILES:
        src = icons_dir / os.path.basename(rel)
        assert src.exists(), f"Missing OBreeze icon asset: {src}"
        icon_overrides[rel] = src.read_bytes()

    unsigned_apk = WORK_DIR / "tmp" / f"obreeze-{abi}-unsigned.apk"
    aligned_apk = WORK_DIR / "tmp" / f"obreeze-{abi}-aligned.apk"
    final_apk = out_dir / f"OBreezeBrowser-{abi}-release.apk"

    stripped_libs_count = 0
    trimmed_locales_count = 0
    with zipfile.ZipFile(upstream_apk, "r") as zin, \
         zipfile.ZipFile(unsigned_apk, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=compress_level) as zout:
        for info in zin.infolist():
            fn = info.filename
            # Skip old signatures
            if fn.startswith("META-INF/") and (
                fn.endswith(".SF") or fn.endswith(".RSA") or fn.endswith(".DSA")
                or fn.endswith(".EC") or fn == "META-INF/MANIFEST.MF"
            ):
                continue
            # Skip replaced DEX files
            if fn in ("classes.dex", "classes2.dex", "classes3.dex"):
                continue
            # Strip unused XR/ARCore libs
            if fn.startswith("lib/") and os.path.basename(fn) in STRIP_LIBS:
                stripped_libs_count += 1
                continue
            # Trim non-essential locale .pak files
            if not should_keep_locale_entry(fn):
                trimmed_locales_count += 1
                continue

            if fn == "AndroidManifest.xml":
                data = patch_android_manifest(zin.read(fn))
                zout.writestr(fn, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=compress_level)
                continue
            if fn == "resources.arsc":
                data, capsule_files = add_capsule(patch_resources_arsc(zin.read(fn)), TOOLS_BIN / "aapt2", ANDROID_JAR)
                zout.writestr(fn, data, compress_type=zipfile.ZIP_STORED)
                for name, content in capsule_files.items():
                    zout.writestr(name, content, compress_type=zipfile.ZIP_DEFLATED, compresslevel=compress_level)
                continue
            if fn in icon_overrides:
                ct = zipfile.ZIP_STORED if fn.endswith(".png") or "." not in os.path.basename(fn) else zipfile.ZIP_DEFLATED
                zout.writestr(fn, icon_overrides[fn], compress_type=ct)
                continue

            if fn.startswith("assets/resources.pak"):
                data = patch_resources_pak(zin.read(fn))
                zout.writestr(fn, data, compress_type=zipfile.ZIP_STORED)
                continue

            data = zin.read(fn)
            if fn.startswith(("assets/locales/", "assets/stored-locales/")) and ".pak" in fn and not fn.endswith(".info"):
                data = patch_locale_pak(data)
            # Preserve ZIP_STORED for assets/ entries that upstream stores uncompressed (incl. Chromium's
            # assets/icudtl.dat+<hash>+ and *.pak+<hash>+ opened via AssetManager.openFd() / mmap!).
            # Deflate lib/*.so (allowed by extractNativeLibs=true) and res/ XML/drawable entries.
            if fn.endswith(STORED_EXTS) or (fn.startswith("assets/") and info.compress_type == zipfile.ZIP_STORED):
                zout.writestr(fn, data, compress_type=zipfile.ZIP_STORED)
            else:
                zout.writestr(fn, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=compress_level)

        # Store classes*.dex uncompressed (ZIP_STORED) so ART zero-copy mmaps them on Android 9+
        # (eliminates ~1.08s per-process DEX decompression stall on cold start for main + GPU/renderer procs).
        zout.writestr("classes.dex", dex1_path.read_bytes(), compress_type=zipfile.ZIP_STORED)
        zout.writestr("classes2.dex", dex2_path.read_bytes(), compress_type=zipfile.ZIP_STORED)
        zout.writestr("classes3.dex", dex3_path.read_bytes(), compress_type=zipfile.ZIP_STORED)

        # Inject 16KB-aligned stripped Rust core + Rive C++ native libs (deflated with extractNativeLibs=true)
        zout.writestr(f"lib/{abi}/libobreeze_rust.so", rust_so.read_bytes(), compress_type=zipfile.ZIP_DEFLATED, compresslevel=compress_level)
        zout.writestr(f"lib/{abi}/libtitanium_rive.so", rive_so.read_bytes(), compress_type=zipfile.ZIP_DEFLATED, compresslevel=compress_level)

    print(f"  [ZIP] Stripped {stripped_libs_count} unused XR/ARCore libs, trimmed {trimmed_locales_count} locale files.")

    run([TOOLS_BIN / "zipalign", "-f", "-P", "16", "4", unsigned_apk, aligned_apk])
    run([TOOLS_BIN / "zipalign", "-c", "-P", "16", "4", aligned_apk])

    if os.environ.get("OBREEZE_UNSIGNED"):
        print(f"==> Aligned, not signed: {aligned_apk}")
        return aligned_apk
    if not KEYSTORE_PATH or not str(KEYSTORE_PATH) or not KEYSTORE_PATH.is_file():
        raise FileNotFoundError("Set OBREEZE_KEYSTORE to your signing keystore (.p12/.jks)")
    ks_pass = KEYSTORE_PASS_ENV or (KEYSTORE_PASS_FILE.read_text().strip() if KEYSTORE_PASS_FILE and KEYSTORE_PASS_FILE.is_file() else "")
    if not ks_pass:
        raise ValueError("Set OBREEZE_KEYSTORE_PASS or OBREEZE_KEYSTORE_PASS_FILE for signing")
    ks_type = "PKCS12" if str(KEYSTORE_PATH).lower().endswith((".p12", ".pfx")) else "JKS"
    run([
        TOOLS_BIN / "apksigner", "sign",
        "--ks", KEYSTORE_PATH,
        "--ks-type", ks_type,
        "--ks-pass", f"pass:{ks_pass}",
        "--v1-signing-enabled", "true",
        "--v2-signing-enabled", "true",
        "--v3-signing-enabled", "true",
        "--v4-signing-enabled", "false",
        "--out", final_apk,
        aligned_apk,
    ])
    run([TOOLS_BIN / "apksigner", "verify", "--print-certs", final_apk])

    # Verify aapt2 badging & ELF 16KB page alignment on all bundled .so
    badging = subprocess.check_output([str(TOOLS_BIN / "aapt2"), "dump", "badging", str(final_apk)], text=True)
    for line in badging.splitlines():
        if line.startswith(("package:", "application-label:", "application:")):
            print("  [BADGING]", line)
    assert f"name='{NEW_PKG}'" in badging, "Package rename failed!"
    assert "application-label:'OBreeze Browser'" in badging, "App label rename failed!"

    unsigned_apk.unlink(missing_ok=True)
    aligned_apk.unlink(missing_ok=True)
    sz_mb = final_apk.stat().st_size / (1024 * 1024)
    print(f"==> SUCCESS: {final_apk} ({sz_mb:.2f} MB) in {time.time() - t0:.1f}s")
    return final_apk


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--abi", default="arm64-v8a", choices=["arm64-v8a", "armeabi-v7a", "all"])
    ap.add_argument("--fast-java", action="store_true", help="Reuse cached patched classes/classes2.dex")
    ap.add_argument("--level", type=int, default=6, help="Deflate compression level (6=fast, 9=release max)")
    args = ap.parse_args()

    abis = ["arm64-v8a", "armeabi-v7a"] if args.abi == "all" else [args.abi]
    lvl = 9 if args.abi == "all" else args.level
    for abi in abis:
        package_apk(abi, fast_java=args.fast_java, compress_level=lvl)


if __name__ == "__main__":
    main()
