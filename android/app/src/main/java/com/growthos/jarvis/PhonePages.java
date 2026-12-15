package com.growthos.jarvis;

import android.content.Intent;
import java.util.regex.Pattern;

/**
 * Phone settings that apps can't switch for you, taken to the right page with a word on where to tap ("turn on always
 * on display", "one handed mode", "live caption", "charge limit 80 percent"), plus "take a long screenshot" and "is my
 * phone secure".
 */
final class PhonePages {
    private PhonePages() { }

    private static final String ON = "^(?:(?:turn|switch)\\s+(?:on|off)\\s+|enable\\s+|disable\\s+|open\\s+|start\\s+|use\\s+|set up\\s+)?(?:the\\s+)?";
    private static final Pattern AOD = Pattern.compile(ON + "(?:always on display|always-on display|aod|peek display|ambient display)(?:\\s+settings)?$");
    private static final Pattern ONE_HAND = Pattern.compile(ON + "(?:one handed|one hand|one-handed|single hand) mode$");
    private static final Pattern CAPTION = Pattern.compile(ON + "(?:live caption|live captions|live subtitles)$");
    private static final Pattern CHARGE = Pattern.compile("^(?:set\\s+(?:a\\s+|the\\s+)?|turn on\\s+(?:the\\s+)?)?(?:charge|charging|battery)\\s+(?:limit|protection|cap)(?:\\s+(?:to|at))?(?:\\s+\\d{2}\\s*(?:percent|%))?$"
            + "|^(?:stop|only)\\s+charg(?:e|ing)\\s+(?:at|to|up to)\\s+\\d{2}\\s*(?:percent|%)$|^(?:turn on\\s+)?(?:optimi[sz]ed|adaptive|smart)\\s+charging$");
    private static final Pattern LONG_SHOT = Pattern.compile("^(?:take|capture|grab)\\s+(?:a\\s+)?(?:long|scrolling|scroll|full page|full-page|full|extended)\\s+(?:screenshot|screen shot|ss)(?:\\s+of\\s+(?:this|the)\\s+(?:page|chat|screen))?$|^(?:long|scrolling) screenshot$|^(?:lamba|poora|pura|scrolling|long)\\s+screenshot\\s+(?:lo|le lo|lena|teeyi|tiyyi|teeyandi)$");
    private static final Pattern SECURE = Pattern.compile("^(?:is|how)\\s+(?:my\\s+)?(?:phone|mobile|device)\\s+(?:secure|safe|protected|up to date)$|^(?:check|run)\\s+(?:a\\s+)?(?:my\\s+)?(?:phone(?:'s)?\\s+)?security(?:\\s+(?:check|status))?$"
            + "|^(?:phone\\s+)?security (?:check|status)$|^(?:mera\\s+)?(?:phone|mobile)\\s+(?:safe|secure|surakshit)\\s+hai\\s*(?:kya|na)?$|^(?:naa\\s+)?phone\\s+(?:safe|secure)\\s*(?:ga)?\\s+(?:undha|unda|undi)$|^when was (?:my|the) (?:last )?security (?:update|patch)$|^(?:what(?:'s| is) (?:my|the) )?security patch(?: level| date)?$");

    /** {"INFO", "moto14:page", which}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 70) return null;
        String which = AOD.matcher(t).matches() ? "aod" : ONE_HAND.matcher(t).matches() ? "onehand" : CAPTION.matcher(t).matches() ? "caption"
                : CHARGE.matcher(t).matches() ? "charge" : LONG_SHOT.matcher(t).matches() ? "longshot" : SECURE.matcher(t).matches() ? "secure" : null;
        return which == null ? null : new String[]{"INFO", "moto14:page", which};
    }

    /** Runs "moto14:page" on the main thread. */
    static void run(WakeWordService s, String heard, String which, Runnable done) {
        s.remember(heard, "phone page " + which);
        switch (which) {
            case "longshot": longShot(s, heard, done); return;
            case "secure": s.say(secureWords(screenLock(s), android.os.Build.VERSION.SECURITY_PATCH, android.os.Build.VERSION.RELEASE), done); return;
            default: break;
        }
        String action, words;
        switch (which) {
            case "aod": action = android.provider.Settings.ACTION_DISPLAY_SETTINGS; words = "Always-on display is on this Display page, under Lock screen on some phones, Boss. On a Motorola it's Peek display in the Moto app."; break;
            case "onehand": action = android.provider.Settings.ACTION_SETTINGS; words = "One-handed mode is under System, then Gestures, Boss. On a Motorola it's in the Moto app under Gestures."; break;
            case "caption": action = android.provider.Settings.ACTION_CAPTIONING_SETTINGS; words = "Captions are here, Boss. Live Caption also sits under the volume buttons' pop-up on most phones."; break;
            default: action = Intent.ACTION_POWER_USAGE_SUMMARY; words = "Charging options like a charge limit or optimized charging are on this Battery page, Boss."; break;
        }
        Intent i = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (i.resolveActivity(s.getPackageManager()) == null) i = new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        AppOpener.open(s, i);
        s.say(words, done);
    }

    /** A screenshot, then "Capture more" on the preview so the phone scrolls for the rest of the page. Needs Jarvis control. */
    private static void longShot(WakeWordService s, String heard, Runnable done) {
        if (!WhatsAppSender.running()) { s.say(WakeWordService.CONTROL_OFF, done); return; }
        final int myTurn = s.turn;
        s.say("Taking a long screenshot, Boss.", () -> s.main.postDelayed(() -> {
            if (!WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)) { s.say("Boss, I couldn't take the screenshot.", done); return; }
            s.main.postDelayed(() -> {
                if (myTurn != s.turn) return;
                String hit = null;
                for (String b : new String[]{"capture more", "scroll", "scrolling screenshot", "long screenshot", "expand", "extended screenshot"}) { hit = WhatsAppSender.tap(b); if (hit != null) break; }
                s.remember(heard, hit == null ? "long screenshot: no capture-more button" : "long screenshot: tapped " + hit);
                s.say(hit == null ? "Boss, I took a normal screenshot. This phone didn't show a Capture more button." : "Pick how far down to keep, then tap Save, Boss.", done);
            }, 1600);
        }, 400));
    }

    private static boolean screenLock(WakeWordService s) {
        android.app.KeyguardManager k = (android.app.KeyguardManager) s.getSystemService(android.content.Context.KEYGUARD_SERVICE);
        return k != null && k.isDeviceSecure();
    }

    /** "Boss, your screen lock is on, and the last security update is from November 5, 2026, on Android 14." Plain Java (unit-tested). */
    static String secureWords(boolean lock, String patch, String android) {
        String when = patchDate(patch);
        String old = "";
        if (patch != null && patch.matches("\\d{4}-\\d{2}-\\d{2}")) {
            java.util.Calendar c = java.util.Calendar.getInstance();
            int months = (c.get(java.util.Calendar.YEAR) - Integer.parseInt(patch.substring(0, 4))) * 12 + c.get(java.util.Calendar.MONTH) + 1 - Integer.parseInt(patch.substring(5, 7));
            if (months >= 4) old = " That update is " + months + " months old, so say \"check for updates\" to look for a newer one.";
        }
        return "Boss, your screen lock is " + (lock ? "on" : "off, so anyone who picks up the phone can open it. A PIN or fingerprint is under Security in Settings")
                + (when == null ? "." : (lock ? ", and the" : ". The") + " last security update is from " + when + (android == null ? "." : ", on Android " + android + ".")) + old;
    }

    static String patchDate(String patch) {
        if (patch == null || !patch.matches("\\d{4}-\\d{2}-\\d{2}")) return null;
        String[] m = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
        return m[Integer.parseInt(patch.substring(5, 7)) - 1] + " " + Integer.parseInt(patch.substring(8)) + ", " + patch.substring(0, 4);
    }
}
