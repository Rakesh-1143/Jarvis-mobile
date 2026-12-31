package com.growthos.jarvis;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The rest of the phone by voice:
 *   alarms and timers ("stop the alarm", "snooze for 10 minutes", "cancel my 6 am alarm", "stop the timer"),
 *   notifications ("clear all notifications"), screens ("open quick settings", "power menu", "split screen",
 *   "switch to last app", "close all apps", "close YouTube"), each volume ("ring volume 50 percent",
 *   "alarm volume max", "mute notifications"), "where is my phone" (rings even on silent), and text boxes
 *   ("select all", "copy", "paste", "clear the text"). Parsing is plain Java (unit-tested).
 */
final class SystemControl {
    private SystemControl() { }

    private static final String CLOCK = "(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|in the morning|in the evening|at night)?";
    private static final Pattern ALARM_STOP = Pattern.compile("^(?:stop|dismiss|turn off|shut off|silence|switch off)\\s+(?:the\\s+|my\\s+|that\\s+|this\\s+)?alarm$|^alarm\\s+(?:stop|off)$");
    private static final Pattern SNOOZE = Pattern.compile("^snooze(?:\\s+(?:the\\s+|my\\s+|that\\s+)?alarm)?(?:\\s+(?:for\\s+)?(\\d{1,2})\\s*(?:minutes?|mins?))?$");
    private static final Pattern ALARM_CANCEL = Pattern.compile("^(?:cancel|delete|remove|turn off|disable|switch off)\\s+(?:my\\s+|the\\s+)?" + CLOCK + "\\s+alarm$"
            + "|^(?:cancel|delete|remove|turn off|disable|switch off)\\s+(?:my\\s+|the\\s+)?alarm\\s+(?:for|at|of)\\s+" + CLOCK + "$");
    private static final Pattern ALARMS_ALL = Pattern.compile("^(?:delete|remove|cancel|clear|turn off|disable)\\s+all\\s+(?:of\\s+)?(?:my\\s+|the\\s+)?alarms$");
    private static final Pattern TIMER_STOP = Pattern.compile("^(?:stop|cancel|dismiss|turn off|end)\\s+(?:the\\s+|my\\s+|that\\s+)?timer$");
    private static final Pattern NOTIF_CLEAR = Pattern.compile("^(?:clear|dismiss|remove|delete|swipe away|clean)\\s+(?:all\\s+)?(?:of\\s+)?(?:my\\s+|the\\s+)?notifications?$");
    private static final Pattern QUICK = Pattern.compile("^(?:open|show|pull down|bring down)\\s+(?:the\\s+)?quick\\s+(?:settings|panel|tiles|toggles)$|^quick settings$");
    private static final Pattern POWER = Pattern.compile("^(?:open|show)\\s+(?:the\\s+)?power\\s+(?:menu|options|button menu|off menu)$|^power menu$");
    private static final Pattern SPLIT = Pattern.compile("^(?:split|toggle split)\\s+(?:the\\s+)?screen$|^(?:open|start|turn on|enter|use)\\s+split\\s+screen(?:\\s+mode)?$|^split screen(?: mode)?$");
    private static final Pattern LAST_APP = Pattern.compile("^(?:switch|go)\\s+(?:back\\s+)?to\\s+(?:the\\s+)?(?:last|previous)\\s+app$|^(?:last|previous) app$|^switch apps?$");
    private static final Pattern CLOSE_ALL = Pattern.compile("^(?:close|clear|kill|remove|stop)\\s+all\\s+(?:the\\s+|my\\s+)?(?:apps|recent apps|recents|open apps|running apps|background apps)$|^clear (?:the\\s+|my\\s+)?recents?(?: apps)?$");
    private static final Pattern CLOSE_APP = Pattern.compile("^(?:close|exit|quit|kill|force close|force stop)\\s+(?:the\\s+)?(.+?)(?:\\s+app)?$");
    private static final Pattern NOT_APPS = Pattern.compile("(?:this |that |the |my )?(?:alarm|timer|reminders?|notifications?|door|window|eyes|it all|everything|popup|pop up|pop-up|ad|ads|advertisement|dialog|dialog box|banner|offer|prompt|keyboard|tab|menu|full ?screen|full-screen|full screen mode)");
    private static final String STREAM = "(ring|ringer|ringtone|alarm|alarms|notification|notifications|call|calls|media|music)";
    private static final Pattern STREAM_SET = Pattern.compile("^(?:set\\s+|make\\s+|put\\s+|turn\\s+)?(?:the\\s+|my\\s+)?" + STREAM + "\\s+volume\\s+(?:to\\s+|at\\s+)?(\\d{1,3})\\s*(?:%|percent|per cent)?$");
    private static final Pattern STREAM_STEP = Pattern.compile("^(?:the\\s+|my\\s+)?" + STREAM + "\\s+volume\\s+(up|down|max|full|maximum|mute|off|zero|higher|lower)$"
            + "|^(increase|raise|turn up|decrease|reduce|lower|turn down|mute|unmute)\\s+(?:the\\s+|my\\s+)?" + STREAM + "\\s+volume$"
            + "|^(mute|unmute|silence)\\s+(?:the\\s+|my\\s+)?(notifications?|notification sounds?|ringer|ringtone|calls?|alarms?)$");
    private static final Pattern FIND = Pattern.compile("^(?:where(?:'s|s| is| are)\\s+(?:my|the)\\s+(?:phone|mobile|cell)|find\\s+(?:my\\s+|the\\s+)?(?:phone|mobile)|i can'?t find (?:my\\s+)?(?:phone|mobile)"
            + "|ring\\s+(?:my\\s+)?(?:phone|mobile)|make (?:a )?(?:noise|sound))$");
    private static final Pattern EDIT = Pattern.compile("^(select all)(?:\\s+(?:the\\s+)?text)?$|^(copy)(?:\\s+(?:that|this|it|the text|all|everything|all the text))?$|^(paste)(?:\\s+(?:it|that|here|the text))?$"
            + "|^(cut)(?:\\s+(?:that|it|the text|everything))?$|^(?:clear|erase|delete)\\s+(?:the\\s+|this\\s+|all\\s+(?:the\\s+)?)?(text|text box|search box|typing|search)$");

    /** {type, target} or null. Types: ALARM_CONTROL, NOTIF_CLEAR, PHONE_ACTION, CLOSE_APP, STREAM_VOLUME, FIND_PHONE, TEXT_EDIT. */
    static String[] parse(String t) {
        Matcher m;
        if (ALARM_STOP.matcher(t).matches()) return new String[]{"ALARM_CONTROL", "dismiss"};
        if ((m = SNOOZE.matcher(t)).matches()) return new String[]{"ALARM_CONTROL", m.group(1) == null ? "snooze" : "snooze:" + Integer.parseInt(m.group(1))};
        if ((m = ALARM_CANCEL.matcher(t)).matches()) {
            String c = m.group(1) != null ? VoiceCommand.clock(m.group(1), m.group(2), m.group(3)) : VoiceCommand.clock(m.group(4), m.group(5), m.group(6));
            return c == null ? null : new String[]{"ALARM_CONTROL", "cancel:" + c};
        }
        if (ALARMS_ALL.matcher(t).matches()) return new String[]{"ALARM_CONTROL", "all"};
        if (TIMER_STOP.matcher(t).matches()) return new String[]{"ALARM_CONTROL", "timer"};
        if (NOTIF_CLEAR.matcher(t).matches()) return new String[]{"NOTIF_CLEAR", ""};
        if (QUICK.matcher(t).matches()) return new String[]{"PHONE_ACTION", "quick_settings"};
        if (POWER.matcher(t).matches()) return new String[]{"PHONE_ACTION", "power_menu"};
        if (SPLIT.matcher(t).matches()) return new String[]{"PHONE_ACTION", "split_screen"};
        if (LAST_APP.matcher(t).matches()) return new String[]{"PHONE_ACTION", "last_app"};
        if (CLOSE_ALL.matcher(t).matches()) return new String[]{"PHONE_ACTION", "close_all"};
        if ((m = STREAM_SET.matcher(t)).matches() && !stream(m.group(1)).equals("media")) { // media volume: the VOLUME commands
            int p = Integer.parseInt(m.group(2));
            return p <= 100 ? new String[]{"STREAM_VOLUME", stream(m.group(1)) + ":" + p} : null;
        }
        if ((m = STREAM_STEP.matcher(t)).matches()) {
            String s = m.group(1) != null ? m.group(1) : m.group(4) != null ? m.group(4) : m.group(6);
            String how = m.group(1) != null ? m.group(2) : m.group(4) != null ? m.group(3) : m.group(5);
            if (!stream(s).equals("media")) return new String[]{"STREAM_VOLUME", stream(s) + ":" + step(how)};
        }
        if (FIND.matcher(t).matches()) return new String[]{"FIND_PHONE", ""};
        if ((m = EDIT.matcher(t)).matches()) {
            for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) {
                String op = m.group(g);
                return new String[]{"TEXT_EDIT", op.equals("select all") ? "select_all" : op.matches("copy|paste|cut") ? op : "clear"};
            }
        }
        if ((m = CLOSE_APP.matcher(t)).matches()) {
            String app = m.group(1).trim();
            if (NOT_APPS.matcher(app).matches() || app.split(" ").length > 3) return null;
            return new String[]{"CLOSE_APP", app.matches("(?:this|this one|current|current one|it|the current one)") ? "" : app};
        }
        return null;
    }

    static String stream(String w) {
        if (w.startsWith("ring")) return "ring";
        if (w.startsWith("alarm")) return "alarm";
        if (w.startsWith("notification")) return "notification";
        if (w.startsWith("call")) return "call";
        return "media";
    }

    private static String step(String w) {
        switch (w) {
            case "up": case "higher": case "increase": case "raise": case "turn up": return "up";
            case "down": case "lower": case "decrease": case "reduce": case "turn down": return "down";
            case "max": case "full": case "maximum": return "100";
            case "unmute": return "unmute";
            default: return "0"; // mute, off, zero, silence
        }
    }

    // ---------- doing it (Android) ----------

    static Intent alarmIntent(String target) {
        if (target.equals("timer")) return new Intent(AlarmClock.ACTION_DISMISS_TIMER);
        if (target.startsWith("snooze")) {
            Intent i = new Intent(AlarmClock.ACTION_SNOOZE_ALARM);
            if (target.contains(":")) i.putExtra(AlarmClock.EXTRA_ALARM_SNOOZE_DURATION, Integer.parseInt(target.substring(7)));
            return i;
        }
        Intent i = new Intent(AlarmClock.ACTION_DISMISS_ALARM);
        if (target.equals("all")) i.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_ALL);
        else if (target.equals("ringing")) i.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT); // the one that rings, else the next one: only sent while one rings
        else if (target.startsWith("cancel:")) {
            String[] hm = target.substring(7).split(":");
            int h = Integer.parseInt(hm[0]);
            i.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_TIME)
                    .putExtra(AlarmClock.EXTRA_HOUR, h > 12 ? h - 12 : h).putExtra(AlarmClock.EXTRA_MINUTES, Integer.parseInt(hm[1])).putExtra(AlarmClock.EXTRA_IS_PM, h >= 12); // with "is PM", the Clock app refuses 13 to 23
        }
        return i;
    }

    static String alarmWords(String target) {
        if (target.equals("timer")) return "Timer stopped, Boss.";
        if (target.startsWith("snooze")) return target.contains(":") ? "Snoozed for " + target.substring(7) + " minutes, Boss." : "Snoozed, Boss.";
        if (target.equals("all")) return "Okay Boss, the Clock app will ask you to confirm deleting all alarms.";
        if (target.startsWith("cancel:")) {
            String[] hm = target.substring(7).split(":");
            return "Turning off your " + DailyBriefing.spokenTime(Integer.parseInt(hm[0]), Integer.parseInt(hm[1])) + " alarm, Boss.";
        }
        return "Alarm stopped, Boss.";
    }

    private static int streamId(String s) {
        switch (s) {
            case "ring": return AudioManager.STREAM_RING;
            case "alarm": return AudioManager.STREAM_ALARM;
            case "notification": return AudioManager.STREAM_NOTIFICATION;
            case "call": return AudioManager.STREAM_VOICE_CALL;
            default: return AudioManager.STREAM_MUSIC;
        }
    }

    static String volume(Context c, String target) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return "Boss, I can't change the volume.";
        String[] p = target.split(":");
        int s = streamId(p[0]), max = am.getStreamMaxVolume(s), now = am.getStreamVolume(s), f = AudioManager.FLAG_SHOW_UI;
        try {
            switch (p[1]) {
                case "up": am.setStreamVolume(s, Math.min(max, now + Math.max(1, max / 5)), f); break;
                case "down": am.setStreamVolume(s, Math.max(0, now - Math.max(1, max / 5)), f); break;
                case "unmute": am.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, f); if (am.getStreamVolume(s) == 0) am.setStreamVolume(s, Math.max(1, max / 2), f); break;
                default: am.setStreamVolume(s, Math.round(max * Integer.parseInt(p[1]) / 100f), f);
            }
        } catch (SecurityException e) { return "Boss, Android needs Do Not Disturb access for that. Turn on notification reading under Basics to get started in Jarvis setup."; }
        int pct = Math.round(100f * am.getStreamVolume(s) / Math.max(1, max));
        String name = p[0].equals("ring") ? "Ring" : p[0].equals("alarm") ? "Alarm" : p[0].equals("notification") ? "Notification" : p[0].equals("call") ? "Call" : "Media";
        return pct == 0 ? name + " volume is muted, Boss." : name + " volume " + pct + " percent, Boss.";
    }

    /** Closes an app: home, then Android ends what it left running in the background. */
    static boolean close(Context c, String pkg) {
        if (pkg == null || pkg.equals(c.getPackageName())) return false;
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        try { am.killBackgroundProcesses(pkg); return true; } catch (Exception e) { return false; }
    }

    // ---------- "where is my phone" ----------
    private static Handler main;
    private static synchronized Handler main() { if (main == null) main = new Handler(Looper.getMainLooper()); return main; }
    private static Ringtone ringing;

    /** Rings the alarm sound at full alarm volume for ~10 s (even on silent), blinks the torch, then puts things back. */
    static void ringPhone(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        final int before = am.getStreamVolume(AudioManager.STREAM_ALARM);
        try { am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0); } catch (Exception ex) { ErrorLog.ignored("SystemControl.ringPhone", ex); }
        try {
            stopRinging();
            ringing = RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
            if (ringing == null) ringing = RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE));
            if (ringing != null) { ringing.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); ringing.play(); }
        } catch (Exception ex) { ErrorLog.ignored("SystemControl.ringPhone", ex); }
        for (int i = 0; i < 10; i++) { final boolean on = i % 2 == 0; main().postDelayed(() -> PhoneActions.torch(c, on), i * 1000L); }
        main().postDelayed(() -> {
            stopRinging();
            PhoneActions.torch(c, false);
            try { am.setStreamVolume(AudioManager.STREAM_ALARM, before, 0); } catch (Exception ex) { ErrorLog.ignored("SystemControl.main", ex); }
        }, 10_500L);
    }

    static void stopRinging() {
        if (ringing != null) { try { ringing.stop(); } catch (Exception ex) { ErrorLog.ignored("SystemControl.stopRinging", ex); } ringing = null; }
    }
}
