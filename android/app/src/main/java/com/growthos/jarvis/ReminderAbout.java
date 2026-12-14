package com.growthos.jarvis;

import java.util.List;
import java.util.regex.Pattern;

/**
 * "Remind me about this tomorrow" on a chat or a video: the reminder says what "this" was, like
 * "reply to this (in WhatsApp, Ravi)". Reads the screen only for such a reminder, and only in apps Jarvis may
 * control; nothing is kept beyond the reminder's own words.
 */
final class ReminderAbout {
    private ReminderAbout() {}

    private static final Pattern THIS = Pattern.compile("^(?:(?:reply|respond|answer|check|look at|read|watch|see|listen to|call back|finish|do|open|go back to|come back to|look into|think about)(?: to)? )?"
            + "(?:about )?(?:this|that|it)(?: (?:message|chat|video|page|link|post|one|mail|email|thing|reel|song|photo|article|item|screen))?$");
    private static final Pattern NOT_A_TITLE = Pattern.compile("(?i)^(?:back|search|menu|more options|navigate up|home|share|like|dislike|subscribe|save|download|call|video call|voice call|camera|attach|emoji|message|type a message|\\d.*)$");

    /** True if the reminder's words only point at what's on the screen. */
    static boolean pointsAtScreen(String message) {
        return message != null && THIS.matcher(message.trim().toLowerCase(java.util.Locale.ROOT)).matches();
    }

    /** A title for the screen: one of its first few short lines that reads like a name, else "". */
    static String title(List<String> shown) {
        if (shown == null) return "";
        int seen = 0;
        for (String raw : shown) {
            if (raw == null) continue;
            String t = raw.trim();
            if (t.isEmpty()) continue;
            if (++seen > 4) break;
            if (t.length() >= 2 && t.length() <= 40 && t.matches(".*\\p{L}.*") && !NOT_A_TITLE.matcher(t).matches()) return t;
        }
        return "";
    }

    /** "reply to this (in WhatsApp, Ravi)"; bare "this" becomes "look at this". The message itself if no app name. */
    static String with(String message, String app, String title) {
        if (app == null || app.trim().isEmpty()) return message;
        String m = message.trim().matches("(?i)(?:about )?(?:this|that|it)") ? "look at this" : message.trim();
        return m + " (in " + app.trim() + (title == null || title.isEmpty() || title.equalsIgnoreCase(app.trim()) ? "" : ", " + title) + ")";
    }

    /** The reminder's words with the app and title on screen filled in, when they only say "this". */
    static String about(WakeWordService s, String message) {
        if (!pointsAtScreen(message)) return message;
        String pkg = WhatsAppSender.foregroundApp();
        if (pkg == null || pkg.equals(s.getPackageName())) return message;
        String app = s.appLabel(pkg);
        return "this app".equals(app) ? message : with(message, app, title(ScreenGestures.shownText()));
    }
}
