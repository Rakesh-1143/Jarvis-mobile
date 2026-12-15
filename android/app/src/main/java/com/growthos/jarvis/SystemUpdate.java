package com.growthos.jarvis;

import android.content.Intent;
import android.provider.Settings;
import java.util.regex.Pattern;

/**
 * "Check for updates", "is there a software update", "update my phone": the phone's own System update page, or About
 * phone where a maker hides it. Jarvis only opens the page; installing an update stays the user's tap.
 */
final class SystemUpdate {
    private SystemUpdate() { }

    private static final Pattern ASK = Pattern.compile("^(?:please\\s+)?(?:check\\s+for|look\\s+for|search\\s+for|install)\\s+(?:a\\s+|the\\s+|any\\s+)?(?:new\\s+)?(?:software|system|phone|android|os|security)?\\s*updates?$"
            + "|^update\\s+(?:my\\s+|the\\s+)?(?:phone|android|software|mobile)$|^is\\s+there\\s+(?:a|an|any)\\s+(?:new\\s+)?(?:software\\s+|system\\s+|android\\s+|phone\\s+)?update(?:\\s+for\\s+my\\s+phone)?$"
            + "|^(?:open\\s+)?(?:system|software)\\s+update(?:\\s+settings)?$|^(?:phone|mobile|software)\\s+update\\s+(?:check\\s+karo|karo|cheyi|chudu)$");

    /** {"INFO", "moto14:update", ""}, or null. */
    static String[] parse(String t) {
        if (t == null || !t.contains("update") || t.length() > 60) return null;
        return ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:update", ""} : null;
    }

    static final String PAGE = "android.settings.SYSTEM_UPDATE_SETTINGS";

    /** Runs "moto14:update" on the main thread. */
    static void run(WakeWordService s, String heard, Runnable done) {
        Intent i = new Intent(PAGE);
        boolean found = i.resolveActivity(s.getPackageManager()) != null;
        if (!found) i = new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS);
        s.remember(heard, "system update page");
        AppOpener.open(s, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        s.say(words(found), done);
    }

    /** Plain Java (unit-tested). */
    static String words(boolean updatePage) {
        return updatePage ? "Here's system update, Boss. Tap check for update." : "Here's About phone, Boss. System update is usually under System or here.";
    }
}
