package com.growthos.jarvis;

import android.content.Context;
import android.content.pm.PackageManager;
import java.util.regex.Pattern;

/**
 * "Remind me about this in an hour": "this" is what's on the screen, so the reminder names it ("look at the Amazon
 * screen: boAt Rockerz 450, 1,299") instead of saying "this" an hour later. Read once, only for such a reminder, from
 * apps Jarvis may read; codes, passwords and bank lines are left out. When the screen can't be read, "this" stays.
 */
final class ScreenReminder {
    private ScreenReminder() { }

    private static final Pattern VAGUE = Pattern.compile("^(?:look at |check |see |read |reply to |watch |buy |about )?(?:this|that|it|this one|this page|this screen|this message|this chat|this post|this video|this product|this link|this item|what's on (?:my |the )?screen|whats on (?:my |the )?screen)$");

    static boolean vague(String what) { return what != null && VAGUE.matcher(what.trim()).matches(); }

    /** The reminder's words: unchanged unless they only say "this" and the screen can be read. */
    static String words(Context c, String what) {
        if (!vague(what) || !WhatsAppSender.running()) return what;
        String seen = WhatsAppSender.readScreen(), pkg = WhatsAppSender.foregroundApp();
        if (seen == null || pkg == null || pkg.equals(c.getPackageName())) return what;
        String named = named(appLabel(c, pkg), Moto14.keepable(seen));
        return named == null ? what : named;
    }

    /** Pure: "look at the Amazon screen: boAt Rockerz 450" from the app's name and the screen's kept words, or null. */
    static String named(String app, String kept) {
        if (app == null || app.trim().isEmpty()) return null;
        String head = "";
        for (String part : (kept == null ? "" : kept).split("\\.\\s+")) {
            String p = part.replaceAll("\\s+", " ").trim().replaceAll("\\.$", "");
            if (p.length() >= 4 && p.chars().anyMatch(Character::isLetter)) { head = p; break; }
        }
        if (head.length() > 60) { int cut = head.lastIndexOf(' ', 60); head = head.substring(0, cut > 20 ? cut : 60); }
        return "look at the " + app.trim() + " screen" + (head.isEmpty() ? "" : ": " + head);
    }

    private static String appLabel(Context c, String pkg) {
        try { PackageManager pm = c.getPackageManager(); return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { return null; }
    }
}
