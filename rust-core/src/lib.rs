//! Zero-loop, strictly event-driven Rust native core for OBreeze Browser (`libobreeze_rust.so`).
//!
//! Design guarantees:
//! - 0 background threads, 0 polling timers, 0 idle CPU wakeups.
//! - Immutable `OnceLock` reversed-label domain suffix trie (lock-free after one-time lazy build).
//! - Fast URL tracking-parameter sanitizer preserving non-tracking queries and fragments.
//! - Fast ASCII-folded fuzzy/prefix/word-boundary/domain suggestion scorer.

use std::collections::HashMap;
use std::ffi::c_void;
use std::ptr;
use std::slice;
use std::sync::OnceLock;

const ENGINE_VERSION: &str = "obreeze-rust-1.0-zeroloop";

// ============================================================================
// 1. Tracking-Parameter URL Sanitizer
// ============================================================================

const TRACKING_PREFIXES: &[&str] = &[
    "utm_",
    "ga_",
    "hsa_",
    "pk_",
    "mtm_",
    "stm_",
    "vero_",
    "oly_",
    "_hs",
    "mc_",
    "yclid",
];

const TRACKING_EXACT: &[&str] = &[
    "fbclid",
    "gclid",
    "dclid",
    "gbraid",
    "wbraid",
    "gclsrc",
    "igshid",
    "igsh",
    "msclkid",
    "twclid",
    "ttclid",
    "li_fat_id",
    "mkt_tok",
    "rb_clickid",
    "s_cid",
    "icid",
    "ncid",
    "cid",
    "si",
    "ref_src",
    "ref_url",
    "spm",
    "scm",
    "algo_pvid",
    "algo_exp_id",
    "btsid",
    "ws_ab_test",
    "sr_share",
    "share_id",
    "trk",
    "trkcampaign",
    "sc_campaign",
    "sc_channel",
    "sc_content",
    "sc_medium",
    "sc_outcome",
    "sc_geo",
    "sc_country",
    "wickedid",
    "epik",
    "pp",
    "zanpid",
    "irclickid",
    "irgwc",
    "s_kwcid",
    "ef_id",
    "cmpid",
    "ocid",
    "cvid",
    "form",
    "pq",
    "sp",
    "qs",
    "sc",
    "sk",
    "gh_jid",
    "feature",
    "ab_channel",
    "_openstat",
    "ymclid",
    "ysclid",
    "guccounter",
    "guce_referrer",
    "guce_referrer_sig",
];

#[inline]
fn is_tracking_param(key: &str) -> bool {
    if key.is_empty() || key.len() > 48 {
        return false;
    }
    let mut lower_buf = [0u8; 48];
    let bytes = key.as_bytes();
    for (i, &b) in bytes.iter().enumerate() {
        lower_buf[i] = b.to_ascii_lowercase();
    }
    let lower = match std::str::from_utf8(&lower_buf[..bytes.len()]) {
        Ok(s) => s,
        Err(_) => return false,
    };
    for &p in TRACKING_PREFIXES {
        if lower.starts_with(p) {
            return true;
        }
    }
    for &e in TRACKING_EXACT {
        if lower == e {
            return true;
        }
    }
    false
}

/// Strips known tracking query parameters from http/https URLs while leaving
/// scheme, authority, path, functional query params, and `#fragment` intact.
pub fn sanitize_url(url: &str) -> String {
    let trimmed = url.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    let lower_scheme = trimmed.get(..8).unwrap_or(trimmed).to_ascii_lowercase();
    if !(lower_scheme.starts_with("http://") || lower_scheme.starts_with("https://")) {
        return trimmed.to_string();
    }

    let (without_frag, frag) = match trimmed.find('#') {
        Some(idx) => (&trimmed[..idx], Some(&trimmed[idx..])),
        None => (trimmed, None),
    };
    let (base, query) = match without_frag.find('?') {
        Some(idx) => (&without_frag[..idx], &without_frag[idx + 1..]),
        None => return trimmed.to_string(),
    };
    if query.is_empty() {
        return trimmed.to_string();
    }

    let mut kept = Vec::new();
    let mut removed_any = false;
    for pair in query.split('&') {
        if pair.is_empty() {
            continue;
        }
        let key = match pair.find('=') {
            Some(eq) => &pair[..eq],
            None => pair,
        };
        if is_tracking_param(key) {
            removed_any = true;
        } else {
            kept.push(pair);
        }
    }

    if !removed_any {
        return trimmed.to_string();
    }

    let mut out = String::with_capacity(trimmed.len());
    out.push_str(base);
    if !kept.is_empty() {
        out.push('?');
        for (i, pair) in kept.iter().enumerate() {
            if i > 0 {
                out.push('&');
            }
            out.push_str(pair);
        }
    }
    if let Some(f) = frag {
        out.push_str(f);
    }
    out
}

// ============================================================================
// 2. Immutable OnceLock Domain Suffix Trie (Ad / Tracker / Telemetry Blocker)
// ============================================================================

struct TrieNode {
    terminal: bool,
    children: HashMap<&'static str, TrieNode>,
}

impl TrieNode {
    fn new() -> Self {
        Self {
            terminal: false,
            children: HashMap::new(),
        }
    }

    fn insert_domain(&mut self, domain: &'static str) {
        let mut cur = self;
        for label in domain.rsplit('.') {
            if label.is_empty() {
                continue;
            }
            cur = cur.children.entry(label).or_insert_with(TrieNode::new);
        }
        cur.terminal = true;
    }

    fn matches_host(&self, host_lower: &str) -> bool {
        let mut cur = self;
        let mut saw_label = false;
        for label in host_lower.rsplit('.') {
            if label.is_empty() {
                continue;
            }
            saw_label = true;
            match cur.children.get(label) {
                Some(next) => {
                    if next.terminal {
                        return true;
                    }
                    cur = next;
                }
                None => return false,
            }
        }
        saw_label && cur.terminal
    }
}

const BLOCKED_DOMAINS: &[&str] = &[
    // Ad networks & exchanges
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "adservice.google.com",
    "fundingchoicesmessages.google.com",
    "amazon-adsystem.com",
    "ads.yahoo.com",
    "advertising.com",
    "adnxs.com",
    "adroll.com",
    "adsrvr.org",
    "adform.net",
    "adcolony.com",
    "applovin.com",
    "appnexus.com",
    "bidswitch.net",
    "casalemedia.com",
    "contextweb.com",
    "criteo.com",
    "criteo.net",
    "exoclick.com",
    "indexww.com",
    "inmobi.com",
    "juicyads.com",
    "lijit.com",
    "media.net",
    "mgid.com",
    "moatads.com",
    "mopub.com",
    "openx.net",
    "outbrain.com",
    "popads.net",
    "popcash.net",
    "propellerads.com",
    "pubmatic.com",
    "revcontent.com",
    "rubiconproject.com",
    "sharethrough.com",
    "smartadserver.com",
    "taboola.com",
    "teads.tv",
    "trafficjunky.net",
    "unityads.unity3d.com",
    "vungle.com",
    "yieldmo.com",
    "zedo.com",
    "ads.twitter.com",
    "ads.linkedin.com",
    "px.ads.linkedin.com",
    "ads.pinterest.com",
    "ct.pinterest.com",
    "ads.reddit.com",
    "alb.reddit.com",
    "events.reddit.com",
    "ads.tiktok.com",
    "analytics.tiktok.com",
    "business-api.tiktok.com",
    "tr.snapchat.com",
    "sc-static.net",
    "pixel.facebook.com",
    "an.facebook.com",
    // Analytics, telemetry & cross-site trackers
    "google-analytics.com",
    "googletagmanager.com",
    "googletagservices.com",
    "analytics.google.com",
    "scorecardresearch.com",
    "quantserve.com",
    "quantcount.com",
    "comscore.com",
    "chartbeat.com",
    "chartbeat.net",
    "hotjar.com",
    "hotjar.io",
    "mixpanel.com",
    "segment.io",
    "segment.com",
    "amplitude.com",
    "appsflyer.com",
    "adjust.com",
    "branch.io",
    "braze.com",
    "demdex.net",
    "omtrdc.net",
    "2o7.net",
    "newrelic.com",
    "nr-data.net",
    "clarity.ms",
    "bat.bing.com",
    "pixel.wp.com",
    "stats.wp.com",
    "flurry.com",
    "analytics.yahoo.com",
    "mc.yandex.ru",
    "metrica.yandex.com",
    "rlcdn.com",
    "bluekai.com",
    "krxd.net",
    "exelator.com",
    "eyeota.net",
    "lotame.com",
    "tapad.com",
    "liveramp.com",
    "id5-sync.com",
    "uidapi.com",
    "permutive.com",
    "fullstory.com",
    "mouseflow.com",
    "crazyegg.com",
    "optimizely.com",
    "kissmetrics.com",
    "heapanalytics.com",
    "pendo.io",
    "bugsnag.com",
    "sentry.io",
    "browser.sentry-cdn.com",
    "onesignal.com",
    "pushwoosh.com",
    "clevertap.com",
    "leanplum.com",
    "kochava.com",
    "singular.net",
    "tenjin.io",
];

static BLOCKLIST_TRIE: OnceLock<TrieNode> = OnceLock::new();

fn blocklist() -> &'static TrieNode {
    BLOCKLIST_TRIE.get_or_init(|| {
        let mut root = TrieNode::new();
        for &d in BLOCKED_DOMAINS {
            root.insert_domain(d);
        }
        root
    })
}

fn extract_host(input: &str) -> &str {
    let s = input.trim();
    let after_scheme = match s.find("://") {
        Some(idx) => &s[idx + 3..],
        None => s,
    };
    let authority = after_scheme
        .split(['/', '?', '#'])
        .next()
        .unwrap_or(after_scheme);
    let no_user = match authority.rfind('@') {
        Some(idx) => &authority[idx + 1..],
        None => authority,
    };
    if no_user.starts_with('[') {
        return no_user;
    }
    match no_user.find(':') {
        Some(idx) => &no_user[..idx],
        None => no_user,
    }
}

/// Returns true if `host_or_url` matches or is a subdomain of any blocked tracker/ad domain.
pub fn is_blocked_host(host_or_url: &str) -> bool {
    let host = extract_host(host_or_url).trim_end_matches('.');
    if host.is_empty() || host.len() > 253 {
        return false;
    }
    let mut buf = [0u8; 253];
    let bytes = host.as_bytes();
    for (i, &b) in bytes.iter().enumerate() {
        buf[i] = b.to_ascii_lowercase();
    }
    let host_lower = match std::str::from_utf8(&buf[..bytes.len()]) {
        Ok(s) => s,
        Err(_) => return false,
    };
    blocklist().matches_host(host_lower)
}

// ============================================================================
// 3. Fast History / Bookmark / Search Suggestion Scorer
// ============================================================================

fn score_field(query_lower: &str, text: &str, exact_bonus: i32, prefix_bonus: i32, word_bonus: i32, substr_bonus: i32) -> i32 {
    if query_lower.is_empty() || text.is_empty() {
        return 0;
    }
    let lower = text.to_ascii_lowercase();
    if lower == query_lower {
        return exact_bonus;
    }
    if lower.starts_with(query_lower) {
        return prefix_bonus;
    }
    if let Some(pos) = lower.find(query_lower) {
        let prev = lower.as_bytes().get(pos.wrapping_sub(1)).copied().unwrap_or(b' ');
        let is_boundary = matches!(prev, b' ' | b'-' | b'_' | b'/' | b'.' | b':' | b'?');
        let pos_penalty = (pos.min(40) as i32) * 2;
        if is_boundary {
            return (word_bonus - pos_penalty).max(10);
        }
        return (substr_bonus - pos_penalty).max(5);
    }
    // Lightweight subsequence score for typo-tolerant initials / compact typing
    let q_bytes = query_lower.as_bytes();
    let t_bytes = lower.as_bytes();
    let mut qi = 0usize;
    let mut consecutive = 0i32;
    let mut best_consec = 0i32;
    for &tb in t_bytes {
        if qi < q_bytes.len() && tb == q_bytes[qi] {
            qi += 1;
            consecutive += 1;
            if consecutive > best_consec {
                best_consec = consecutive;
            }
        } else {
            consecutive = 0;
        }
    }
    if qi == q_bytes.len() {
        return (35 + best_consec * 12).min(substr_bonus - 10);
    }
    0
}

/// Scores a history/bookmark/search suggestion against `query` in range `0..=1000`.
pub fn score_suggestion(query: &str, title: &str, url: &str) -> i32 {
    let q = query.trim().to_ascii_lowercase();
    if q.is_empty() {
        return 0;
    }
    let host = extract_host(url);
    let host_clean = host.strip_prefix("www.").unwrap_or(host);

    let mut best = 0i32;
    best = best.max(score_field(&q, host_clean, 1000, 880, 720, 520));
    best = best.max(score_field(&q, title, 940, 820, 680, 480));
    best = best.max(score_field(&q, url, 900, 760, 600, 420));

    // Multi-token query boost when all space-separated tokens match title or url
    if q.contains(' ') {
        let title_l = title.to_ascii_lowercase();
        let url_l = url.to_ascii_lowercase();
        let mut tokens = 0i32;
        let mut matched = 0i32;
        for tok in q.split_whitespace() {
            if tok.is_empty() {
                continue;
            }
            tokens += 1;
            if title_l.contains(tok) || url_l.contains(tok) {
                matched += 1;
            }
        }
        if tokens > 1 && matched == tokens {
            best = best.max(740);
        } else if tokens > 1 && matched > 0 {
            best = best.max((matched * 420) / tokens);
        }
    }
    best.clamp(0, 1000)
}

// ============================================================================
// 4. Minimal Zero-Dependency JNI 1.6 Bindings (Verified against Android NDK jni.h)
// ============================================================================

type JNIEnv = *const *const *const c_void;
type JClass = *mut c_void;
type JString = *mut c_void;
type JBoolean = u8;
type JInt = i32;
type JSize = i32;
type JChar = u16;

const JNI_FALSE: JBoolean = 0;
const JNI_TRUE: JBoolean = 1;

// Verified JNINativeInterface table offsets (Android NDK r26b jni.h):
const IDX_NEW_STRING: usize = 163;
const IDX_GET_STRING_LENGTH: usize = 164;
const IDX_GET_STRING_CHARS: usize = 165;
const IDX_RELEASE_STRING_CHARS: usize = 166;

unsafe fn jstring_to_rust(env: JNIEnv, js: JString) -> Option<String> {
    if env.is_null() || js.is_null() {
        return None;
    }
    let vtable = *env;
    if vtable.is_null() {
        return None;
    }
    let get_len: extern "C" fn(JNIEnv, JString) -> JSize =
        std::mem::transmute(*vtable.add(IDX_GET_STRING_LENGTH));
    let get_chars: extern "C" fn(JNIEnv, JString, *mut JBoolean) -> *const JChar =
        std::mem::transmute(*vtable.add(IDX_GET_STRING_CHARS));
    let rel_chars: extern "C" fn(JNIEnv, JString, *const JChar) =
        std::mem::transmute(*vtable.add(IDX_RELEASE_STRING_CHARS));

    let len = get_len(env, js);
    if len <= 0 {
        return Some(String::new());
    }
    let chars = get_chars(env, js, ptr::null_mut());
    if chars.is_null() {
        return None;
    }
    let utf16 = slice::from_raw_parts(chars, len as usize);
    let out = String::from_utf16_lossy(utf16);
    rel_chars(env, js, chars);
    Some(out)
}

unsafe fn rust_to_jstring(env: JNIEnv, s: &str) -> JString {
    if env.is_null() {
        return ptr::null_mut();
    }
    let vtable = *env;
    if vtable.is_null() {
        return ptr::null_mut();
    }
    let new_str: extern "C" fn(JNIEnv, *const JChar, JSize) -> JString =
        std::mem::transmute(*vtable.add(IDX_NEW_STRING));
    let utf16: Vec<u16> = s.encode_utf16().collect();
    let ptr_u16 = if utf16.is_empty() {
        ptr::null()
    } else {
        utf16.as_ptr()
    };
    new_str(env, ptr_u16, utf16.len() as JSize)
}

#[no_mangle]
pub unsafe extern "C" fn Java_org_chromium_chrome_browser_coui_ObreezeRustBridge_nativeEngineVersion(
    env: JNIEnv,
    _cls: JClass,
) -> JString {
    rust_to_jstring(env, ENGINE_VERSION)
}

#[no_mangle]
pub unsafe extern "C" fn Java_org_chromium_chrome_browser_coui_ObreezeRustBridge_nativeSanitizeUrl(
    env: JNIEnv,
    _cls: JClass,
    url: JString,
) -> JString {
    match jstring_to_rust(env, url) {
        Some(raw) => {
            let clean = sanitize_url(&raw);
            rust_to_jstring(env, &clean)
        }
        None => ptr::null_mut(),
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_org_chromium_chrome_browser_coui_ObreezeRustBridge_nativeIsBlockedHost(
    env: JNIEnv,
    _cls: JClass,
    host_or_url: JString,
) -> JBoolean {
    match jstring_to_rust(env, host_or_url) {
        Some(s) if is_blocked_host(&s) => JNI_TRUE,
        _ => JNI_FALSE,
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_org_chromium_chrome_browser_coui_ObreezeRustBridge_nativeScoreSuggestion(
    env: JNIEnv,
    _cls: JClass,
    query: JString,
    title: JString,
    url: JString,
) -> JInt {
    let q = jstring_to_rust(env, query).unwrap_or_default();
    let t = jstring_to_rust(env, title).unwrap_or_default();
    let u = jstring_to_rust(env, url).unwrap_or_default();
    score_suggestion(&q, &t, &u)
}

// ============================================================================
// 5. Host Unit Tests (`cargo test`)
// ============================================================================

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn strips_tracking_params_preserving_functional_and_fragment() {
        let u = "https://example.com/article?id=42&utm_source=x&fbclid=abc&page=2&gclid=999#sec2";
        assert_eq!(sanitize_url(u), "https://example.com/article?id=42&page=2#sec2");
    }

    #[test]
    fn strips_all_tracking_leaves_clean_base() {
        let u = "https://example.com/post?utm_medium=social&igshid=12345";
        assert_eq!(sanitize_url(u), "https://example.com/post");
    }

    #[test]
    fn ignores_non_http_urls() {
        assert_eq!(sanitize_url("chrome://extensions/?utm_source=1"), "chrome://extensions/?utm_source=1");
    }

    #[test]
    fn blocks_exact_and_subdomains_only() {
        assert!(is_blocked_host("doubleclick.net"));
        assert!(is_blocked_host("https://stats.g.doubleclick.net/collect?x=1"));
        assert!(is_blocked_host("PIXEL.FACEBOOK.COM"));
        assert!(!is_blocked_host("notdoubleclick.net"));
        assert!(!is_blocked_host("https://github.com/ampereforest/android-obreeze-browser"));
    }

    #[test]
    fn scores_suggestions_monotonically() {
        let s_exact = score_suggestion("github.com", "GitHub", "https://github.com/");
        let s_prefix = score_suggestion("git", "GitHub", "https://github.com/");
        let s_sub = score_suggestion("hub", "GitHub", "https://github.com/");
        let s_none = score_suggestion("zzzzz", "GitHub", "https://github.com/");
        assert!(s_exact > s_prefix);
        assert!(s_prefix > s_sub);
        assert!(s_sub > s_none);
        assert_eq!(s_none, 0);
    }
}
