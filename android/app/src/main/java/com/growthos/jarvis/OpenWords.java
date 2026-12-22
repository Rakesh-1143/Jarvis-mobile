package com.growthos.jarvis;

import android.content.Intent;
import android.net.Uri;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "open youtube.com" and "start a new message": an "open" that names no app. Before, both were "an app called
 * youtube.com / a new message" and Jarvis said it wasn't installed (or asked the AI). Now a web address opens in the
 * browser (or the site's own app, which Android picks), and a new message opens the messaging app's empty compose
 * screen, where nothing is sent until the owner taps Send.
 */
final class OpenWords {
    private OpenWords() { }

    private static final Pattern NEW_MESSAGE = Pattern.compile("^(?:a\\s+|an\\s+)?(?:new|fresh|blank)\\s+(?:text\\s+|sms\\s+)?(?:message|text|sms|chat|conversation)$");
    private static final Pattern ADDRESS = Pattern.compile("^(?:https?://)?((?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+"
            + "(?:com|in|org|net|io|co|gov|edu|ai|app|dev|me|tv|info|news|uk|us|ca|au|de|fr|jp|xyz|site|online|store|tech|blog|live|wiki))(/[^\\s]*)?$");

    /** True for "a new message", "new text", "a new chat". Pure (unit-tested). */
    static boolean newMessage(String target) {
        return target != null && NEW_MESSAGE.matcher(target.toLowerCase(Locale.ROOT).trim()).matches();
    }

    /** "youtube.com", "youtube dot com", "www.google.co.in/maps" → its https address; anything else → null. Pure (unit-tested). */
    static String url(String target) {
        if (target == null) return null;
        String t = target.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+dot\\s+", ".").replaceAll("\\s*\\.\\s*", ".");
        if (t.startsWith("the ")) t = t.substring(4);
        Matcher m = ADDRESS.matcher(t);
        if (!m.matches()) return null;
        return "https://" + m.group(1) + (m.group(2) == null ? "" : m.group(2));
    }

    /** An installed app's name, even said as an address ("booking dot com" is the Booking.com app). Pure (unit-tested). */
    static boolean anApp(String target, List<AppMatcher.App> apps) {
        String url = url(target);
        return AppMatcher.match(target, apps) != null || url != null && AppMatcher.match(url.substring("https://".length()), apps) != null;
    }

    /**
     * A bank, payment or password website, or a look-alike of one ("hdfcbank.com.secure-kyc.top"): never opened by
     * voice, where a misheard or phishing address could pass for the real one (WebSafe). Pure (unit-tested).
     */
    static boolean refused(String url) {
        return url == null || WebSafe.offLimitsAddress(url);
    }

    /** Opens it and ends the turn when the target is a web address or a new message; false = an app name, go on. */
    static boolean open(WakeWordService s, String heard, String target, List<AppMatcher.App> apps) {
        if (newMessage(target)) {
            Intent compose = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
            if (s.getPackageManager().resolveActivity(compose, 0) == null) return false;
            s.remember(heard, "opened a new message (nothing sent)");
            s.say("Starting a new message, Boss.", () -> { AppOpener.open(s, compose); s.endInteraction(); });
            return true;
        }
        String url = url(target);
        String site = url == null ? null : url.substring("https://".length());
        if (url == null || anApp(target, apps)) return false;
        if (refused(url)) {
            s.remember(heard, "didn't open " + site + ": a bank, payment or password website");
            s.say("Boss, " + site + " is a bank, payment or password website, so I won't open it. Please open it yourself.", s::endInteraction);
            return true;
        }
        s.remember(heard, "opened " + url);
        s.say("Opening " + site + ".", () -> { AppOpener.open(s, new Intent(Intent.ACTION_VIEW, Uri.parse(url))); s.endInteraction(); });
        return true;
    }
}
