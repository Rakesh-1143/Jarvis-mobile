package com.growthos.jarvis;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Turn on Bluetooth", "turn off Wi-Fi", "airplane mode on": Android doesn't let apps flip these switches,
 * so with Jarvis control (accessibility) on, Jarvis opens the setting's page and taps its switch, only inside
 * the Settings app, only when the switch is in the wrong state, then goes back. Without Jarvis control it opens
 * the page for one tap. Matching is plain Java (unit-tested).
 */
final class Toggles {
    private Toggles() { }

    /** Setting → words its switch row may show (English Android and common OEM wording). */
    static final String[][] SETTINGS = {
            {"wifi", "wi-fi|wifi|wi fi|wlan|use wi-fi"},
            {"bluetooth", "bluetooth|use bluetooth"},
            {"airplane mode", "airplane mode|aeroplane mode|flight mode|airplane"},
            {"mobile data", "mobile data|cellular data|mobile network data"},
            {"hotspot", "hotspot|wi-fi hotspot|portable hotspot|personal hotspot|mobile hotspot|use wi-fi hotspot"},
            {"location", "use location|location|location services|gps"},
            {"battery saver", "battery saver|use battery saver|power saving mode|power saver|power saving"},
            {"dark mode", "dark theme|dark mode|night mode|use dark theme"},
            {"nfc", "nfc|use nfc"},
            {"night light", "night light|eye comfort|eye comfort shield|blue light filter|reading mode|comfort view|night shift|eye protection|eye care|use night light"}};

    private static final String NAMES = "(wi-fi|wifi|wi fi|bluetooth|airplane mode|aeroplane mode|flight mode|mobile data|cellular data|hotspot|wi-fi hotspot|location|gps|battery saver|power saving mode|power saver|dark mode|dark theme|night mode|nfc|night light|eye comfort|eye comfort shield|blue light filter|reading mode|eye protection)";
    private static final Pattern[] FORMS = {
            Pattern.compile("^(?:turn|switch|put)\\s+(on|off)\\s+(?:the\\s+|my\\s+)?" + NAMES + "(?:\\s+mode)?$"),
            Pattern.compile("^(?:turn|switch|put)\\s+(?:the\\s+|my\\s+)?" + NAMES + "(?:\\s+mode)?\\s+(on|off)$"),
            Pattern.compile("^(enable|disable|activate|deactivate|start|stop)\\s+(?:the\\s+|my\\s+)?" + NAMES + "(?:\\s+mode)?$"),
            Pattern.compile("^" + NAMES + "(?:\\s+mode)?\\s+(on|off)$")};

    /** {setting key, "on"/"off"} or null. */
    static String[] parse(String t) {
        for (Pattern p : FORMS) {
            Matcher m = p.matcher(t);
            if (!m.matches()) continue;
            String a = m.group(1), b = m.group(2);
            boolean nameFirst = !a.matches("on|off|enable|disable|activate|deactivate|start|stop");
            String name = nameFirst ? a : b, state = nameFirst ? b : a;
            String key = key(name);
            return key == null ? null : new String[]{key, state.matches("on|enable|activate|start") ? "on" : "off"};
        }
        return null;
    }

    static String key(String spoken) {
        String s = spoken.toLowerCase(Locale.ROOT).trim();
        for (String[] x : SETTINGS) if (s.matches("(?:" + x[1] + ")")) return x[0];
        if (s.matches("aeroplane mode|flight mode")) return "airplane mode";
        return null;
    }

    /** Does a row with this text belong to that setting's switch? */
    static boolean rowMatches(String setting, String rowText) {
        String words = null;
        for (String[] x : SETTINGS) if (x[0].equals(setting)) words = x[1];
        if (words == null || rowText == null) return false;
        String r = " " + rowText.toLowerCase(Locale.ROOT).replace('‑', '-').replaceAll("[^a-z0-9 -]", " ").replaceAll("\\s+", " ").trim() + " ";
        for (String w : words.split("\\|")) if (r.contains(" " + w + " ")) return true;
        return false;
    }

    /**
     * Is a switch row with this title (its first text) that setting's own switch? The whole title must be the setting's
     * name ("Use Bluetooth", "Wi-Fi", "Airplane mode"), so "Bluetooth scanning", "Wi-Fi calling", "Nearby Share" or a
     * row that only mentions the setting in its summary ("... even when Bluetooth is off") is never tapped for it.
     */
    static boolean titleMatches(String setting, String title) {
        String words = null;
        for (String[] x : SETTINGS) if (x[0].equals(setting)) words = x[1];
        if (words == null || title == null) return false;
        String t = title.toLowerCase(Locale.ROOT).replace('\u2011', '-').replaceAll("[^a-z0-9 -]", " ").replaceAll("\\s+", " ").trim()
                .replaceFirst("^use ", "").replaceFirst(" (?:on|off)$", "");
        for (String w : words.split("\\|")) if (t.equals(w.replaceFirst("^use ", ""))) return true;
        return false;
    }

    /** A switch bar's own words that name nothing ("On", "Off", none): the page it sits on says what it is. */
    static boolean plainSwitchBar(String words) {
        return words == null || words.trim().toLowerCase(Locale.ROOT).matches("|on|off|enabled|disabled|turned on|turned off");
    }

    static String spoken(String setting) { return setting.equals("wifi") ? "Wi-Fi" : setting.equals("nfc") ? "NFC" : setting.substring(0, 1).toUpperCase(Locale.ROOT) + setting.substring(1); }

    /** The settings page (or quick panel) that has the switch. */
    static Intent page(String setting) {
        String a;
        switch (setting) {
            case "wifi": a = Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_WIFI : Settings.ACTION_WIFI_SETTINGS; break;
            case "bluetooth": a = Settings.ACTION_BLUETOOTH_SETTINGS; break;
            case "airplane mode": a = Settings.ACTION_AIRPLANE_MODE_SETTINGS; break;
            case "mobile data": a = Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_INTERNET_CONNECTIVITY : Settings.ACTION_WIRELESS_SETTINGS; break;
            case "hotspot": a = Settings.ACTION_WIRELESS_SETTINGS; break;
            case "location": a = Settings.ACTION_LOCATION_SOURCE_SETTINGS; break;
            case "battery saver": a = Settings.ACTION_BATTERY_SAVER_SETTINGS; break;
            case "dark mode": a = Settings.ACTION_DISPLAY_SETTINGS; break;
            case "nfc": a = Settings.ACTION_NFC_SETTINGS; break;
            case "night light": a = Settings.ACTION_DISPLAY_SETTINGS; break; // the row sits on Display on Pixel, OnePlus, Samsung, Xiaomi
            default: a = Settings.ACTION_SETTINGS;
        }
        return new Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    // ---------- tapping the switch (Android, Jarvis control) ----------
    /** Created on first use, so parsing (which runs everywhere, also in unit tests) never needs Android's main thread. */
    private static Handler main;
    private static synchronized Handler main() { if (main == null) main = new Handler(Looper.getMainLooper()); return main; }

    /**
     * Looks at the page from FIRST_LOOK_MS on, every LOOK_MS, instead of once after a fixed 1.2 s: the switch is tapped as
     * soon as it shows the same state twice and STEADY_MS have passed (a page may fill in a switch's state a moment late),
     * at GIVE_UP_MS at the latest (the old 1.2 s + 3 × 0.9 s). After the tap, back as soon as the switch shows the new
     * state (at most AFTER_TAP_MS, the old fixed wait).
     */
    static final long FIRST_LOOK_MS = 300, LOOK_MS = 150, STEADY_MS = 450, GIVE_UP_MS = 3900, AFTER_TAP_MS = 700, TAP_POLL_MS = 100;
    static final int WAIT = 0, ACT = 1, GIVE_UP = 2;
    /** A page with no switch at all after this long may only lead to the switch (Android 11's Connected devices: "Connection preferences" > "Bluetooth"). */
    static final long HOP_MS = 900;
    static final int MAX_HOPS = 2;

    /** One look at the page: elapsed since it was opened, the switch's state now and at the last look (null = not seen). Pure (unit-tested). */
    static int look(long elapsed, Boolean now, Boolean last) {
        if (now != null && (now.equals(last) && elapsed >= STEADY_MS || elapsed >= GIVE_UP_MS)) return ACT;
        return elapsed >= GIVE_UP_MS ? GIVE_UP : WAIT;
    }

    /** Opens the page, then taps the switch. Calls done with what to say. */
    static void flip(Context c, String setting, boolean on, java.util.function.Consumer<String> done) {
        AppOpener.open(c, page(setting));
        main().postDelayed(new Runnable() {
            Boolean last;
            long opened = android.os.SystemClock.elapsedRealtime();
            int hops;
            @Override public void run() {
                long elapsed = android.os.SystemClock.elapsedRealtime() - opened;
                AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
                String pkg = root == null || root.getPackageName() == null ? "" : root.getPackageName().toString();
                // Only ever inside a Settings app: if the page didn't open, tap nothing.
                AccessibilityNodeInfo sw = pkg.contains("settings") ? findSwitch(root, setting) : null;
                // No switch on the page at all, but a row that names the setting ("Connection preferences: Bluetooth"):
                // open that row and look again there (at most MAX_HOPS pages deep; back goes all the way out after).
                if (sw == null && pkg.contains("settings") && elapsed >= HOP_MS && hops < MAX_HOPS && noSwitches(root)) {
                    AccessibilityNodeInfo row = findRow(root, setting);
                    if (row != null && WhatsAppSender.clickNode(row)) {
                        hops++;
                        last = null;
                        opened = android.os.SystemClock.elapsedRealtime();
                        main().postDelayed(this, FIRST_LOOK_MS);
                        return;
                    }
                }
                Boolean now = sw == null ? null : sw.isChecked();
                int d = look(elapsed, now, last);
                last = now;
                if (d == WAIT) { main().postDelayed(this, LOOK_MS); return; }
                if (d == GIVE_UP) {
                    done.accept(pkg.contains("settings") ? "Boss, I opened " + spoken(setting) + " settings but couldn't find the switch. Please tap it."
                            : "Boss, I opened " + spoken(setting) + " settings. Please tap the switch.");
                    return;
                }
                String state = on ? "on" : "off";
                if (sw.isChecked() == on) { back(hops); done.accept(spoken(setting) + " is already " + state + ", Boss."); return; }
                if (!WhatsAppSender.clickNode(sw)) { done.accept("Boss, I couldn't tap the " + spoken(setting) + " switch. Please tap it."); return; }
                long tapped = android.os.SystemClock.elapsedRealtime();
                main().postDelayed(new Runnable() {
                    @Override public void run() {
                        long t = android.os.SystemClock.elapsedRealtime() - tapped;
                        boolean shows = sw.refresh() && sw.isChecked() == on;
                        if (!shows && t < AFTER_TAP_MS) { main().postDelayed(this, TAP_POLL_MS); return; }
                        back(hops);
                        done.accept(spoken(setting) + " is " + state + ", Boss.");
                    }
                }, TAP_POLL_MS);
            }
        }, FIRST_LOOK_MS);
    }

    /** Back out of the switch's page, and out of the pages opened on the way there. */
    private static void back(int hops) {
        for (int i = 0; i <= hops; i++) main().postDelayed(() -> {
            WhatsAppSender s = WhatsAppSender.service();
            if (s != null) s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
        }, i * 350L);
    }

    private static boolean noSwitches(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> switches = new ArrayList<>();
        collectSwitches(root, switches, 0);
        return switches.isEmpty();
    }

    /** The smallest tappable row whose words name the setting ("Connection preferences / Bluetooth, Android Auto"), or null. */
    private static AccessibilityNodeInfo findRow(AccessibilityNodeInfo root, String setting) {
        List<AccessibilityNodeInfo> rows = new ArrayList<>();
        collectRows(root, rows, 0);
        AccessibilityNodeInfo best = null;
        int bestLen = Integer.MAX_VALUE;
        for (AccessibilityNodeInfo r : rows) {
            if (titleMatches(setting, firstText(r, 0))) return r; // the row titled "Bluetooth" before one that only mentions it
            String t = text(r, 0);
            if (t.length() < bestLen && t.length() <= 120 && rowMatches(setting, t)) { best = r; bestLen = t.length(); }
        }
        return best;
    }

    private static void collectRows(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 30) return;
        if (n.isClickable() && n.isVisibleToUser() && !n.isCheckable() && !n.isEditable()) out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) collectRows(n.getChild(i), out, depth + 1);
    }

    /** The checkable switch whose row names the setting; the first one on a single-switch panel. */
    private static AccessibilityNodeInfo findSwitch(AccessibilityNodeInfo root, String setting) {
        List<AccessibilityNodeInfo> switches = new ArrayList<>();
        collectSwitches(root, switches, 0);
        for (AccessibilityNodeInfo s : switches) {
            AccessibilityNodeInfo row = s;
            for (int up = 0; up < 3 && row != null; up++) {
                // Never climb into the list itself: its first text is another row's ("Bluetooth" above the NFC switch).
                if (row.isScrollable() || row.getCollectionInfo() != null) break;
                if (titleMatches(setting, firstText(row, 0))) return s;
                row = row.getParent();
            }
        }
        // One switch bar that only says "On" or "Off" (Android 11's Bluetooth page): that switch, when the page names the setting.
        // Not a switch whose own words name something else ("Use Nearby Share" on a page that mentions Bluetooth).
        if (switches.size() == 1 && plainSwitchBar(firstText(switches.get(0).getParent(), 0))
                && rowMatches(setting, pageText(root, 0, new StringBuilder()).toString())) return switches.get(0);
        return null;
    }

    /** Every text on the page (titles too), for the single-switch case. */
    private static StringBuilder pageText(AccessibilityNodeInfo n, int depth, StringBuilder b) {
        if (n == null || depth > 25 || b.length() > 4000) return b;
        if (n.getText() != null) b.append(n.getText()).append(' ');
        for (int i = 0; i < n.getChildCount(); i++) pageText(n.getChild(i), depth + 1, b);
        return b;
    }

    private static void collectSwitches(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 30) return;
        if (n.isCheckable() && n.isVisibleToUser()) out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) collectSwitches(n.getChild(i), out, depth + 1);
    }

    /** The first words shown in a row (its title); its first description when it shows no words; "" when none. */
    private static String firstText(AccessibilityNodeInfo n, int depth) {
        String t = first(n, depth, false);
        return t.isEmpty() ? first(n, depth, true) : t;
    }

    private static String first(AccessibilityNodeInfo n, int depth, boolean description) {
        if (n == null || depth > 4) return "";
        CharSequence own = description ? n.getContentDescription() : n.getText();
        if (own != null && own.toString().trim().length() > 0) return own.toString();
        for (int i = 0; i < n.getChildCount(); i++) { String t = first(n.getChild(i), depth + 1, description); if (!t.isEmpty()) return t; }
        return "";
    }

    private static String text(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 4) return "";
        StringBuilder b = new StringBuilder();
        if (n.getText() != null) b.append(n.getText()).append(' ');
        if (n.getContentDescription() != null) b.append(n.getContentDescription()).append(' ');
        for (int i = 0; i < n.getChildCount(); i++) b.append(text(n.getChild(i), depth + 1));
        return b.toString();
    }
}
