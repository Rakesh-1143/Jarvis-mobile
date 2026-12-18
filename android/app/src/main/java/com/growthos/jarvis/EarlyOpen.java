package com.growthos.jarvis;

import android.content.Intent;
import android.os.SystemClock;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Opens the app as soon as it is named, while the owner is still speaking ("open youtube and ..."), like Skyfall's
 * early action. Only when the app name is clearly finished (a following "and", "then", "aur" or comma), only
 * installed apps that AppMatcher finds, never money or password apps, never on a locked phone or during a screen
 * job, and only opening: nothing is tapped or typed until the whole command is heard.
 */
final class EarlyOpen {
    private static final String LEAD = "^(?:(?:hey|ok|okay)\\s+)?(?:jarvis[,\\s]+)?(?:please\\s+)?(?:agent\\s+)?(?:do this on screen:?\\s+)?";
    private static final String NAME = "([\\p{L}\\p{N}'.]+(?:\\s+[\\p{L}\\p{N}'.]+){0,2}?)";
    private static final String NEXT = "\\s*(?:,|&|\\b(?:and|then|aur|phir|fir)\\b)";
    private static final Pattern OPEN = Pattern.compile(LEAD + "(?:open|launch|start)\\s+(?:the\\s+|my\\s+)?" + NAME + "(?:\\s+app)?" + NEXT);
    private static final Pattern KHOLO = Pattern.compile(LEAD + NAME + "\\s+(?:kholo|khol do|kholiye|open karo)" + NEXT);
    /** Words that end a name too early ("open it and ..."): nothing to open yet. */
    private static final Pattern NOT_APP = Pattern.compile("(?:it|this|that|the|a|my|settings? and.*|link|file|chat|message|mail|email|photo|video)");
    static final long REPEAT_MS = 15_000;

    private static volatile String lastName;
    private static volatile long lastAt;

    private EarlyOpen() { }

    /** The app words in a part-heard command, when the name is clearly finished; else null. */
    static String appWords(String partial) {
        if (partial == null) return null;
        String t = partial.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        Matcher m = OPEN.matcher(t);
        if (!m.find()) { m = KHOLO.matcher(t); if (!m.find()) return null; }
        String name = m.group(1).trim();
        return name.isEmpty() || NOT_APP.matcher(name).matches() ? null : name;
    }

    /** True when the same app was opened early a moment ago, so later partial results don't open it again. */
    static boolean recently(String name, String last, long now, long at) { return name.equals(last) && now - at < REPEAT_MS; }

    /** Called with each part-heard result while the owner speaks. */
    static void heard(String partial) {
        String name = appWords(partial);
        if (name == null) return;
        long now = SystemClock.elapsedRealtime();
        if (recently(name, lastName, now, lastAt)) return;
        lastName = name;
        lastAt = now;
        WhatsAppSender s = WhatsAppSender.service();
        if (s == null || ScreenAgent.locked(s) || ScreenAgent.busy()) return;
        AppMatcher.App app = AppMatcher.match(name, WakeWordService.launcherApps(s));
        if (app == null || WhatsAppSender.blocked(app.packageName) || WhatsAppSender.payApp(app.packageName)) return;
        Intent launch = s.getPackageManager().getLaunchIntentForPackage(app.packageName);
        if (launch == null) return;
        AppOpener.open(s, launch);
    }
}
