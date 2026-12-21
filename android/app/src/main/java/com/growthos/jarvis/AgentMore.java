package com.growthos.jarvis;

import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Path;
import android.net.Uri;
import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;
import org.json.JSONObject;

/**
 * Screen-agent actions beyond tap, type and scroll, from DroidDive and Skyfall:
 *  - swipe: a finger drag between two points (sliders, carousels, swipe to dismiss, pull down), given in percent.
 *  - open_url: opens an http(s) link in the browser or its app. Links to banks, payments, wallets and password managers
 *    are refused, and a link whose site the owner didn't name in the job is opened only after a spoken "yes" (text on
 *    a screen must never send Jarvis to a site by itself).
 */
final class AgentMore {
    private AgentMore() { }

    /** What a running job lets these actions do (ScreenAgent's Job). */
    interface Host {
        boolean alive();
        String goal();
        void log(String line);
        void later(long ms);
        void finish(String say);
        void confirm(String question, Runnable go);
        void working();
        void sayThen(String text, Runnable then);
        /** The job's scratchpad (AgentClip): notes the agent keeps for later steps. */
        java.util.List<String> notes();
    }

    /** Runs swipe, open_url, or note/copy/paste (AgentClip); false for any other action (the caller logs it as unknown). */
    static boolean act(String action, JSONObject o, boolean sensitive, Host h, android.view.accessibility.AccessibilityNodeInfo node) {
        if ("swipe".equals(action)) { swipe(o, sensitive, h); return true; }
        if ("open_url".equals(action)) { openUrl(o.optString("text", ""), h); return true; }
        if ("find".equals(action)) { AgentFind.run(o, h); return true; } // scroll until the element shows
        return AgentClip.act(action, o, sensitive, h, node);
    }

    // ---------- swipe ----------

    private static void swipe(JSONObject o, boolean sensitive, Host h) {
        double x = o.optDouble("x", 0), y = o.optDouble("y", 0), x2 = o.optDouble("x2", 0), y2 = o.optDouble("y2", 0);
        long ms = swipeMs(o.optLong("ms", 400));
        if (!swipeOk(x, y, x2, y2)) {
            String d = o.optString("direction", "").trim().toLowerCase(Locale.ROOT);
            if (!d.matches("left|right|up|down")) { h.log("swipe: needs x, y, x2 and y2 in percent"); h.later(200); return; }
            boolean ok = d.equals("left") || d.equals("right") ? ScreenGestures.swipe(d) : ScreenGestures.scrollNode(null, d.equals("up") ? "down" : "up");
            h.log("Swiped " + d + (ok ? "" : " (failed)"));
            h.later(1000);
            return;
        }
        Runnable go = () -> {
            if (!h.alive()) return;
            boolean ok = drag(x, y, x2, y2, ms);
            h.log("Swiped from (" + Math.round(x) + "%," + Math.round(y) + "%) to (" + Math.round(x2) + "%," + Math.round(y2) + "%)" + (ok ? "" : " (failed)"));
            h.later(ms + 900);
        };
        if (sensitive) h.confirm("I'm about to swipe there. Shall I, Boss?", go); else go.run();
    }

    /** True when both points are on screen (percent, 0..100) and at least 3% apart. */
    static boolean swipeOk(double x, double y, double x2, double y2) {
        if (!(in(x) && in(y) && in(x2) && in(y2))) return false;
        return Math.hypot(x2 - x, y2 - y) >= 3;
    }

    private static boolean in(double v) { return v > 0 && v < 100; }

    /** A drag's length in time: 100 ms (a flick) to 3 s (a slow drag, for sliders). */
    static long swipeMs(long ms) { return Math.max(100, Math.min(3000, ms <= 0 ? 400 : ms)); }

    private static boolean drag(double x, double y, double x2, double y2, long ms) {
        WhatsAppSender s = WhatsAppSender.instance;
        if (s == null || s.appRoot() == null) return false; // never in money or password apps
        int[] size = ScreenGestures.screenSize(s);
        Path p = new Path();
        p.moveTo(px(x, size[0]), px(y, size[1]));
        p.lineTo(px(x2, size[0]), px(y2, size[1]));
        return s.dispatchGesture(new android.accessibilityservice.GestureDescription.Builder()
                .addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null);
    }

    private static float px(double pct, int size) { return (float) Math.max(1, Math.min(size - 1, size * pct / 100.0)); }

    // ---------- open_url ----------

    private static void openUrl(String raw, Host h) {
        String url = safeUrl(raw);
        if (url == null) { h.log("open_url \"" + shortText(raw) + "\": refused (only http or https links, never banking, payment or password sites)"); h.later(200); return; }
        String host = host(url);
        Runnable go = () -> {
            if (!h.alive()) return;
            WhatsAppSender s = WhatsAppSender.service();
            if (s == null) { h.finish("Boss, Jarvis control turned off, so I stopped."); return; }
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
            ResolveInfo ri = s.getPackageManager().resolveActivity(view, 0);
            String pkg = ri == null || ri.activityInfo == null ? null : ri.activityInfo.packageName;
            if (pkg != null && (WhatsAppSender.blocked(pkg) || WhatsAppSender.payApp(pkg))) { h.finish("Boss, that link opens a money or password app. Please do that part yourself."); return; }
            AppOpener.open(s, view);
            h.log("Opened the link " + host);
            h.later(2500);
        };
        if (named(url, h.goal())) go.run(); else h.confirm("Shall I open " + host + ", Boss?", go);
    }

    private static final Pattern MONEY_HOST = Pattern.compile("(?i).*(bank|upi|paytm|phonepe|wallet|paypal|razorpay|stripe|billdesk|ccavenue|payu|mobikwik|freecharge"
            + "|bhim|npci|sbi|hdfc|icici|kotak|zerodha|groww|upstox|binance|coinbase|wazirx|password|1password|lastpass|bitwarden|dashlane"
            + "|(?:^|\\.)pay\\.|\\.pay$|(?:^|\\.)pay(?:ments?)?\\.).*");

    /** The link made safe to open (https added to a bare "amazon.in/deals"), or null: not http(s), a login in it, or a money site. */
    static String safeUrl(String raw) {
        if (raw == null) return null;
        String t = raw.trim();
        if (t.isEmpty() || t.length() > 500 || t.matches(".*\\s.*")) return null;
        if (!t.matches("(?i)^[a-z][a-z0-9+.-]*:.*")) t = "https://" + t;
        try {
            URI u = new URI(t);
            String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
            String host = u.getHost();
            if (!(scheme.equals("http") || scheme.equals("https")) || host == null || !host.contains(".") || u.getRawUserInfo() != null) return null;
            if (MONEY_HOST.matcher(host).matches()) return null;
            return t;
        } catch (Exception ex) {
            return null;
        }
    }

    /** The site of a safe link, without "www.". */
    static String host(String url) {
        try {
            String h = new URI(url).getHost();
            return h == null ? "" : h.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        } catch (Exception ex) {
            return "";
        }
    }

    /** True when the owner's job names the link's site ("amazon" for amazon.in, or the whole host). */
    static boolean named(String url, String goal) {
        String h = host(url), g = goal == null ? "" : goal.toLowerCase(Locale.ROOT);
        if (h.isEmpty() || g.isEmpty()) return false;
        if (g.contains(h)) return true;
        String[] parts = h.split("\\.");
        if (parts.length < 2) return false;
        int i = parts.length - 2;
        if (i > 0 && parts[i].matches("co|com|org|net|gov|ac|edu")) i--; // amazon.co.uk
        String site = parts[i];
        return site.length() >= 3 && Pattern.compile("\\b" + Pattern.quote(site) + "\\b").matcher(g).find();
    }

    private static String shortText(String s) {
        String t = s == null ? "" : s.trim();
        return t.length() > 60 ? t.substring(0, 60) + "…" : t;
    }
}
