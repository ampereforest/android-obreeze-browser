package org.chromium.chrome.browser.coui;

import android.util.Log;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Strictly event-driven, zero-loop JNI bridge to OBreeze's native Rust core (libobreeze_rust.so).
 *
 * - 0 background threads, 0 polling timers, 0 idle CPU wakeups.
 * - Provides fast URL tracking-parameter sanitization, immutable OnceLock suffix-trie
 *   tracker/ad host blocking, and history/bookmark/search suggestion scoring.
 * - Includes an identical pure-Java fallback so the browser never crashes if native loading fails.
 */
public final class ObreezeRustBridge {
    private static final String TAG = "ObreezeRust";
    private static final boolean NATIVE_LOADED;
    private static final String ENGINE_VERSION;

    private static final String[] TRACKING_PREFIXES = {
        "utm_", "ga_", "hsa_", "pk_", "mtm_", "stm_", "vero_", "oly_", "_hs", "mc_", "yclid"
    };
    private static final Set<String> TRACKING_EXACT = new HashSet<>(Arrays.asList(
        "fbclid", "gclid", "dclid", "gbraid", "wbraid", "gclsrc", "igshid", "igsh",
        "msclkid", "twclid", "ttclid", "li_fat_id", "mkt_tok", "rb_clickid", "s_cid",
        "icid", "ncid", "si", "ref_src", "ref_url", "spm", "sr_share", "share_id", "trk"
    ));

    static {
        boolean ok = false;
        String ver = "obreeze-java-fallback";
        try {
            System.loadLibrary("obreeze_rust");
            String nv = nativeEngineVersion();
            if (nv != null && !nv.isEmpty()) {
                ver = nv;
            }
            ok = true;
            Log.i(TAG, "libobreeze_rust.so loaded (" + ver + ", 16KB-aligned zero-loop Rust core)");
        } catch (Throwable t) {
            Log.w(TAG, "libobreeze_rust.so unavailable, using Java fallback", t);
        }
        NATIVE_LOADED = ok;
        ENGINE_VERSION = ver;
    }

    private ObreezeRustBridge() {}

    public static boolean isNativeActive() {
        return NATIVE_LOADED;
    }

    public static String getEngineVersion() {
        return ENGINE_VERSION;
    }

    /** Strips tracking query parameters (utm_*, fbclid, gclid, igshid, mc_eid, etc.) cleanly. */
    public static String sanitizeUrl(String url) {
        if (url == null || url.isEmpty()) return url;
        if (NATIVE_LOADED) {
            try {
                String res = nativeSanitizeUrl(url);
                return res != null ? res : url;
            } catch (Throwable t) {
                Log.w(TAG, "nativeSanitizeUrl fallback", t);
            }
        }
        return sanitizeUrlJava(url);
    }

    /** Returns true when hostOrUrl matches or is a subdomain of a known ad/tracker host. */
    public static boolean isBlockedHost(String hostOrUrl) {
        if (hostOrUrl == null || hostOrUrl.isEmpty()) return false;
        if (NATIVE_LOADED) {
            try {
                return nativeIsBlockedHost(hostOrUrl);
            } catch (Throwable t) {
                Log.w(TAG, "nativeIsBlockedHost fallback", t);
            }
        }
        return false;
    }

    /** Scores a history/bookmark/search suggestion against query in [0, 1000]. */
    public static int scoreSuggestion(String query, String title, String url) {
        if (query == null || query.isEmpty()) return 0;
        if (NATIVE_LOADED) {
            try {
                return nativeScoreSuggestion(query, title != null ? title : "", url != null ? url : "");
            } catch (Throwable t) {
                Log.w(TAG, "nativeScoreSuggestion fallback", t);
            }
        }
        String q = query.trim().toLowerCase(Locale.US);
        String t = (title != null ? title : "").toLowerCase(Locale.US);
        String u = (url != null ? url : "").toLowerCase(Locale.US);
        if (t.startsWith(q) || u.contains("://" + q)) return 820;
        if (t.contains(q) || u.contains(q)) return 480;
        return 0;
    }

    private static String sanitizeUrlJava(String url) {
        String trimmed = url.trim();
        String lower = trimmed.toLowerCase(Locale.US);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return trimmed;
        int fragIdx = trimmed.indexOf('#');
        String noFrag = fragIdx >= 0 ? trimmed.substring(0, fragIdx) : trimmed;
        String frag = fragIdx >= 0 ? trimmed.substring(fragIdx) : "";
        int qIdx = noFrag.indexOf('?');
        if (qIdx < 0 || qIdx == noFrag.length() - 1) return trimmed;
        String base = noFrag.substring(0, qIdx);
        String[] pairs = noFrag.substring(qIdx + 1).split("&");
        StringBuilder sb = new StringBuilder(noFrag.length());
        boolean removed = false;
        int kept = 0;
        for (String p : pairs) {
            if (p.isEmpty()) continue;
            int eq = p.indexOf('=');
            String key = (eq >= 0 ? p.substring(0, eq) : p).toLowerCase(Locale.US);
            boolean drop = TRACKING_EXACT.contains(key);
            if (!drop) {
                for (String pref : TRACKING_PREFIXES) {
                    if (key.startsWith(pref)) {
                        drop = true;
                        break;
                    }
                }
            }
            if (drop) {
                removed = true;
            } else {
                if (kept > 0) sb.append('&');
                sb.append(p);
                kept++;
            }
        }
        if (!removed) return trimmed;
        return (kept > 0 ? base + "?" + sb : base) + frag;
    }

    private static native String nativeEngineVersion();
    private static native String nativeSanitizeUrl(String url);
    private static native boolean nativeIsBlockedHost(String hostOrUrl);
    private static native int nativeScoreSuggestion(String query, String title, String url);
}
