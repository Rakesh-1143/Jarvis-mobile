package com.growthos.jarvis;

import android.content.Intent;
import android.net.Uri;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Update WhatsApp", "is there an update for Instagram", "update my apps": the app's own Play Store page (where the
 * Update button is), or the Play Store for all apps. Jarvis only opens the page; the update is the user's tap.
 */
final class AppUpdate {
    private AppUpdate() { }

    private static final Pattern ONE = Pattern.compile("^(?:please\\s+)?update\\s+(?:the\\s+|my\\s+)?(?!my\\b|the\\b|phone\\b|android\\b|software\\b|mobile\\b|system\\b|apps?\\b|all\\b)(.{2,30}?)(?:\\s+app)?$"
            + "|^(?:is\\s+there\\s+(?:an?|any)\\s+update|check\\s+(?:for\\s+)?(?:an?\\s+)?updates?)\\s+(?:for|of)\\s+(?:the\\s+|my\\s+)?(.{2,30}?)(?:\\s+app)?$");
    private static final Pattern ALL = Pattern.compile("^(?:please\\s+)?(?:update|check\\s+(?:for\\s+)?updates?\\s+(?:for|of))\\s+(?:all\\s+)?(?:(?:of\\s+)?my\\s+|the\\s+)?apps$|^(?:are\\s+there\\s+)?(?:any\\s+)?app\\s+updates$");
    /** Words that are no app name: "update the shopping list", "update me on the news". */
    private static final Pattern NOT_APP = Pattern.compile(".*\\b(?:list|note|notes|reminder|alarm|status|profile|photo|dp|name|location|address|me|him|her|them|everyone|time|news|weather|calendar|meeting)\\b.*");

    /** {"INFO", "moto14:appupdate", app or ""}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || !t.contains("update") || t.length() > 50) return null;
        if (ALL.matcher(t).matches()) return new String[]{"INFO", "moto14:appupdate", ""};
        Matcher m = ONE.matcher(t);
        if (!m.matches()) return null;
        String app = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
        if (NOT_APP.matcher(app).matches() || !AppMatcher.isKnownApp(app) && app.split(" ").length > 2) return null;
        return new String[]{"INFO", "moto14:appupdate", app};
    }

    /** Runs "moto14:appupdate" on the main thread. */
    static void run(WakeWordService s, String heard, String app, Runnable done) {
        if (app.isEmpty()) {
            s.remember(heard, "play store for updates");
            Intent store = s.getPackageManager().getLaunchIntentForPackage("com.android.vending");
            if (store != null) AppOpener.open(s, store);
            s.say(store != null ? "Here's the Play Store, Boss. Tap your picture, then Manage apps, then Update all." : "Boss, this phone has no Play Store.", done);
            return;
        }
        AppMatcher.App a = AppMatcher.match(app, WakeWordService.launcherApps(s));
        if (a == null) { s.remember(heard, "update: no app " + app); s.say("Boss, I couldn't find " + app + " on this phone.", done); return; }
        s.remember(heard, "play store page for " + a.label);
        Intent page = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + a.packageName)).setPackage("com.android.vending");
        if (page.resolveActivity(s.getPackageManager()) == null) page = new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + a.packageName));
        AppOpener.open(s, page);
        s.say("Here's " + a.label + " in the Play Store, Boss. Tap Update if it shows.", done);
    }
}
