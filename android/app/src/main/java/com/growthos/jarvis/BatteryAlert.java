package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Tell me when the battery is full", "alert me when battery reaches 80%", "tell me if battery goes below 20%".
 * One alert at a time, kept in Jarvis settings; checked on every battery change while "Hey Jarvis" runs, then
 * said aloud (when it won't disturb) and shown as a notification, once. Parsing and the check are plain Java.
 */
final class BatteryAlert {
    static final String KEY = "battery_alert";
    private BatteryAlert() { }

    private static final String ASK = "^(?:please\\s+)?(?:(?:tell|alert|notify|remind|warn|inform|ping)\\s+me|let me know)\\s+(?:when|once|if|as soon as)\\s+(?:the\\s+|my\\s+|phone\\s+)?";
    private static final Pattern FULL = Pattern.compile(ASK + "(?:battery|phone|charging)\\s+(?:is\\s+)?(?:fully charged|full|charged|done charging|done|complete|finished)$"
            + "|" + ASK + "(?:it'?s?|it is)\\s+(?:fully charged|full)$|^(?:battery full (?:ayyaka|aithe|ayyinappudu) (?:cheppu|chepu))$");
    private static final Pattern UP = Pattern.compile(ASK + "(?:battery|charge|charging)\\s+(?:is\\s+|gets\\s+|goes\\s+)?(?:reaches|hits|crosses|at|to|reaches to|gets to|is at|above|over)\\s+(\\d{1,3})\\s*(?:%|percent|per cent)?$");
    private static final Pattern DOWN = Pattern.compile(ASK + "(?:battery|charge)\\s+(?:is\\s+|gets\\s+|goes\\s+|drops\\s+|falls\\s+)?(?:below|under|less than|drops to|falls to|goes down to)\\s+(\\d{1,3})\\s*(?:%|percent|per cent)?$"
            + "|" + ASK + "(?:battery|charge)\\s+(?:is\\s+|gets\\s+|goes\\s+)?low$");
    private static final Pattern OFF = Pattern.compile("^(?:cancel|stop|turn off|remove|delete)\\s+(?:the\\s+|my\\s+)?(?:battery|charging)\\s+(?:alert|alarm|reminder|notification)$");

    /** "up:80", "down:20", "off", or null. "Full" is up:100; "low" is down:20. */
    static String parse(String t) {
        if (t == null) return null;
        if (OFF.matcher(t).matches()) return "off";
        if (FULL.matcher(t).matches()) return "up:100";
        Matcher m = UP.matcher(t);
        if (m.matches()) { int p = Integer.parseInt(m.group(1)); return p >= 1 && p <= 100 ? "up:" + p : null; }
        m = DOWN.matcher(t);
        if (m.matches()) { int p = m.group(1) == null ? 20 : Integer.parseInt(m.group(1)); return p >= 1 && p <= 99 ? "down:" + p : null; }
        return null;
    }

    static boolean reached(String spec, int level) {
        if (spec == null || level < 0) return false;
        int p = Integer.parseInt(spec.substring(spec.indexOf(':') + 1));
        return spec.startsWith("up:") ? level >= p : level <= p;
    }

    /** What Jarvis says when setting the alert. */
    static String confirm(String spec) {
        int p = Integer.parseInt(spec.substring(spec.indexOf(':') + 1));
        if (spec.equals("up:100")) return "Okay Boss, I'll tell you when the battery is full.";
        return spec.startsWith("up:") ? "Okay Boss, I'll tell you when the battery reaches " + p + " percent."
                : "Okay Boss, I'll tell you if the battery drops to " + p + " percent.";
    }

    /** What Jarvis says when it happens. */
    static String message(String spec, int level, boolean plugged) {
        if (spec.startsWith("up:")) return (level >= 100 ? "Boss, the battery is full." : "Boss, the battery is at " + level + " percent.")
                + (plugged ? " You can unplug the charger." : "");
        return "Boss, the battery is down to " + level + " percent." + (plugged ? "" : " Please charge your phone.");
    }

    /** Called on each battery change while Jarvis listens. */
    static void onBattery(Context c, int level, boolean plugged) {
        String spec = WakeWordService.prefs(c).getString(KEY, null);
        if (!reached(spec, level)) return;
        WakeWordService.prefs(c).edit().remove(KEY).apply(); // once
        String text = message(spec, level, plugged);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.createNotificationChannel(new NotificationChannel("kalki_battery", "KALKI battery alerts", NotificationManager.IMPORTANCE_HIGH));
            Notification n = new Notification.Builder(c, "kalki_battery").setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                    .setContentTitle("KALKI battery alert").setContentText(text).setAutoCancel(true).build();
            try { nm.notify(815, n); } catch (SecurityException ex) { ErrorLog.ignored("BatteryAlert.onBattery", ex); }
        }
        if (DailyBriefing.quietToSpeak(c)) WakeWordService.announce(text);
    }
}
