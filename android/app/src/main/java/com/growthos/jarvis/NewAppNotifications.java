package com.growthos.jarvis;

import android.content.Intent;

/**
 * "turn off whatsapp notifications" / "instagram notifications band karo": opens that app's own notification settings
 * page so the owner flips the switch. Jarvis never changes a setting silently.
 */
final class NewAppNotifications {
    private NewAppNotifications() { }

    /** What Jarvis says once the page is open. Pure Java, unit-tested. */
    static String words(String label) {
        String l = label == null ? "" : label.trim();
        if (l.isEmpty()) return "Here are the notification settings, Boss.";
        return "Here are " + l + (l.endsWith("s") ? "'" : "'s") + " notification settings, Boss.";
    }

    static void open(WakeWordService s, String heard, String spoken, Runnable done) {
        AppMatcher.App app = AppMatcher.match(spoken, s.launcherApps());
        if (app == null) { s.remember(heard, "notifications: no app " + spoken); s.say("Boss, I couldn't find " + spoken + " on this phone.", done); return; }
        Intent i = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, app.packageName)
                .putExtra("app_package", app.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        s.remember(heard, "opened notification settings of " + app.packageName);
        AppOpener.open(s, i);
        s.say(words(app.label), done);
    }
}
