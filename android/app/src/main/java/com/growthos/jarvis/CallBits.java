package com.growthos.jarvis;

import java.util.regex.Pattern;

/**
 * Three phone asks that Android keeps in its own hands, answered plainly:
 *  - "block the last caller", "unblock ravi", "show blocked numbers": opens the phone app's blocked numbers page,
 *    because only the phone app may block or unblock a number. The tap stays yours.
 *  - "record this call", "turn on call recording": Android doesn't let other apps record calls, so Jarvis says so.
 *  - "how long has my phone been on": the time since the last restart, worked out on the phone.
 */
final class CallBits {
    private CallBits() { }

    private static final Pattern BLOCKED = Pattern.compile("^(?:block|unblock) (?:the |my )?last (?:caller|number|call)$|^(?:un)?block (?!(?:this|that|the|it|a)\\b)[a-z]+(?: [a-z]+)?'?s? number$"
            + "|^unblock [a-z]+(?: [a-z]+)?$|^(?:open |show(?: me)? |see )?(?:my |the )?blocked (?:numbers|contacts|callers|list)$|^who (?:have i|did i) block(?:ed)?$");
    private static final Pattern RECORD = Pattern.compile("^(?:record|start recording) (?:this|the|my) (?:call|phone call)$|^(?:turn on|start|enable) call recording$"
            + "|^can you record (?:this|the|my) call$|^call record (?:karo|kar do|cheyi)$");
    private static final Pattern UPTIME = Pattern.compile("^how long has (?:my|the) phone been (?:on|running)$|^when did (?:my|the) phone (?:last )?(?:restart|start|reboot)$"
            + "|^(?:phone )?uptime$|^when did i last restart(?: my phone)?$");

    static final String RECORD_WORDS = "Boss, Android doesn't let other apps record calls. If your phone app shows a record button, say: tap record.";

    /** {"INFO", "moto14:blocked" | "moto14:callrecord" | "moto14:uptime", ""}, or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 50) return null;
        if (t.contains("block") && BLOCKED.matcher(t).matches()) return new String[]{"INFO", "moto14:blocked", ""};
        if (t.contains("record") && RECORD.matcher(t).matches()) return new String[]{"INFO", "moto14:callrecord", ""};
        if ((t.contains("phone") || t.contains("uptime") || t.contains("restart")) && UPTIME.matcher(t).matches()) return new String[]{"INFO", "moto14:uptime", ""};
        return null;
    }

    /** "Your phone has been on for 2 days and 3 hours since it last restarted, Boss." */
    static String uptime(long ms) {
        long mins = ms / 60000, days = mins / 1440, hours = mins % 1440 / 60, m = mins % 60;
        String w;
        if (days > 0) w = days + (days == 1 ? " day" : " days") + (hours > 0 ? " and " + hours + (hours == 1 ? " hour" : " hours") : "");
        else if (hours > 0) w = hours + (hours == 1 ? " hour" : " hours") + (m > 0 ? " and " + m + (m == 1 ? " minute" : " minutes") : "");
        else w = Math.max(1, m) + (m <= 1 ? " minute" : " minutes");
        return "Your phone has been on for " + w + " since it last restarted, Boss." + (days >= 7 ? " A restart now and then keeps it quick." : "");
    }

    /** The phone app's blocked numbers page, or null where this phone has none. */
    static android.content.Intent blockedPage(android.content.Context c) {
        try {
            android.telecom.TelecomManager tm = (android.telecom.TelecomManager) c.getSystemService(android.content.Context.TELECOM_SERVICE);
            return tm == null ? null : tm.createManageBlockedNumbersIntent();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
