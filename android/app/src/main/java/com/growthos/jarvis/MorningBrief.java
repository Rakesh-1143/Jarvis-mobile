package com.growthos.jarvis;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.SystemClock;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The plan of the day, told by itself when the owner wakes up: the first time the phone is unlocked in the morning, Jarvis
 * says the same briefing as "good morning" (calendar, reminders, to-do list, messages, missed calls, weather and what to
 * take along). Once a day, never on a locked phone, in a call, over music or a ringing alarm; with the sound off it is only
 * shown. "Brief me every morning at 7" ({@link DailyBriefing}) takes its place, and on a locked phone that one is told here,
 * at the unlock. On unless "stop the morning brief" was said. The words and when it is due are plain Java (MorningBriefTest).
 */
final class MorningBrief {
    private MorningBrief() { }

    /** DAILY_BRIEFING with this target: when the owner wakes up, not at a set time. */
    static final String WAKE = "wake";
    static final String KEY = "morning_brief";
    private static final String TOLD = "morning_brief_told", SHOWN = "morning_brief_shown", HELD = "morning_brief_held", KNOWN = "morning_brief_known";

    // ---------- the words ----------

    private static final String CLOCK = "(?:at\\s+|by\\s+)?(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m)?(?:\\s+o'?clock)?";
    /** When I wake up, as soon as I get up, every morning, subah uthte hi, nenu levagane. */
    private static final String UP = "(?:(?:when(?:ever)?|once|as soon as|after|the moment|every\\s?(?:day|time)\\s+(?:when\\s+)?)\\s*(?:i\\s+)?(?:wake|woke|get|got)\\s+up(?:\\s+(?:in the|every|each)\\s+morning|\\s+every\\s?day|\\s+daily)?"
            + "|(?:(?:every|each)\\s+morning|in the morning|daily)\\s+(?:when(?:ever)?|once|as soon as|after)\\s+i\\s+(?:wake|get)\\s+up)";
    private static final String DAILY = "(?:(?:every|each|daily)\\s+morning|every\\s?day\\s+(?:in the\\s+)?morning|mornings|every\\s?day|daily|each day)";
    private static final String OURS = "(?:(?:(?:har|roz|roj|daily|every\\s?day)\\s+)?(?:subah|subha|savere)\\s+(?:subah\\s+)?(?:(?:main\\s+|mai\\s+)?uth(?:te|ne|ate)?\\s*(?:hi|hee|ke baad|par|pe))|(?:har|roz|roj)\\s+(?:subah|subha|savere|din)(?:\\s+(?:ko|mein|me))?|(?:roz|roj)|(?:main\\s+|mai\\s+)?uthte\\s+(?:hi|hee)|jab\\s+(?:bhi\\s+)?(?:main|mai|mein)\\s+(?:subah\\s+)?uth(?:u|un|oon|ta hu|ta hoon)(?:\\s+(?:to|tab|toh))?"
            + "|(?:(?:roju|prati\\s?roju|daily)\\s+)?(?:(?:poddunn?e|poddunn?a|udayam|udayanne)\\s+)?(?:nenu\\s+|nen\\s+|nidra\\s+)*(?:levagaa?ne|levaga|lechaka|lechina\\s+(?:ventane|taruvata|tarvata)|lechinappudu)|(?:roju|prati\\s?roju)(?:\\s+(?:poddunn?e|poddunn?a|udayam|udayanne))?)";
    private static final String TELL = "(?:(?:you\\s+(?:should\\s+|have to\\s+|need to\\s+|must\\s+|can\\s+)?|please\\s+|just\\s+|jarvis\\s+|i want you to\\s+)*(?:tell|give|say|read|speak|explain|show)(?:\\s+out)?(?:\\s+to)?(?:\\s+me)?\\s+(?:about\\s+)?)";
    private static final String NEED = "(?:(?:all\\s+|everything\\s+|whatever\\s+|what(?:\\s+all)?\\s+|all\\s+the\\s+(?:things?|stuff)\\s+|(?:the\\s+)?things?\\s+)+(?:that\\s+|what\\s+)?i\\s+(?:need|have|should|must|want)(?:\\s+to\\s+(?:know|do|take|carry|have)|\\s+(?:know|do|take|carry))?)";
    private static final String DAY = "(?:\\s+(?:for|of|on|in|about)?\\s*(?:the\\s+day|that\\s+day|the\\s+whole\\s+day|my\\s+day|today|day))?";
    /** Brief me, tell me my plan, tell me my plan and what I need for the day. */
    private static final Pattern PLAN = Pattern.compile("^(?:brief\\s+me(?:\\s+(?:on|about)\\s+(?:my|the)\\s+day)?|" + TELL + "(?:(?:what(?:'s|s| is| are)?\\s+)?(?:my|the|our|a|your|today's|full|whole|complete|entire|daily|day's|morning|day)\\s+)*(?:plans?|day|schedule|brief(?:ing)?|agenda)(?:\\s+(?:is|looks\\s+like))?" + DAY + "(?:\\s+(?:and|with|plus)\\s+" + NEED + DAY + ")?|" + TELL + NEED + DAY + ")$");

    private static final Pattern FIRST = Pattern.compile("^(?:" + UP + "|" + DAILY + "|" + OURS + ")(?:\\s+" + CLOCK + ")?\\s+(?:then\\s+|please\\s+)*(.+)$"),
            LAST = Pattern.compile("^(.+?)\\s+(?:" + CLOCK + "\\s+)?(?:" + UP + "|" + DAILY + ")(?:\\s+" + CLOCK + ")?$");

    private static final String BRIEF = "(?:(?:the|my|this|that|your|a)\\s+)*(?:(?:daily|morning|wake\\s?up|every\\s?day|automatic|scheduled)\\s+)+(?:plan|brief(?:ing)?s?|summary)";
    private static final String MORNING = "(?:in\\s+the\\s+mornings?|(?:every|each)\\s+(?:morning|day)|every\\s?day|daily|mornings|when(?:ever)?\\s+i\\s+(?:wake|get)\\s+up|(?:as soon as|after)\\s+i\\s+(?:wake|get)\\s+up|when\\s+i\\s+unlock(?:\\s+(?:my|the)\\s+phone)?)";
    private static final Pattern OFF = Pattern.compile("^(?:(?:stop|cancel|turn off|switch off|disable|remove|delete|no more|i don'?t (?:want|need))\\s+" + BRIEF + "|(?:turn|switch)\\s+" + BRIEF + "\\s+off|" + BRIEF + "\\s+(?:off|band\\s+(?:karo|kar\\s+do)|aapu|aapeyi|vaddu)"
            + "|(?:stop|no more)\\s+(?:briefing\\s+me|(?:telling|giving|saying|reading)(?:\\s+me)?\\s+(?:my|the)\\s+(?:plans?|day|schedule|briefing))\\s+" + MORNING + "|(?:don'?t|do not|never)\\s+(?:brief\\s+me|(?:tell|give|say|read)(?:\\s+me)?\\s+(?:my|the)\\s+(?:plans?|day|schedule|briefing))\\s+" + MORNING + ")$");
    private static final Pattern ON = Pattern.compile("^(?:(?:turn on|switch on|enable|set up|activate)\\s+" + BRIEF + "|(?:turn|switch)\\s+" + BRIEF + "\\s+on|" + BRIEF + "\\s+(?:on|chalu\\s+(?:karo|kar\\s+do))|i\\s+want\\s+" + BRIEF + "(?:\\s+" + MORNING + ")?)$");
    private static final Pattern NOW = Pattern.compile("^(?:(?:my|the|today's)\\s+)?morning\\s+brief$"), NEEDED = Pattern.compile("\\b(?:brief(?:ing|ings|s)?|plans?|day|schedule|agenda|summary|need|have|know|do)\\b");

    /** DAILY_BRIEFING "wake", "07:00" or "off" when the plan is wanted by itself each morning, else null. t: small plain letters. */
    static VoiceCommand command(String t) {
        if (t.length() > 130 || !NEEDED.matcher(t).find()) return null;
        t = Spoken.numbers(t);
        if (NOW.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.BRIEFING, "");
        if (OFF.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, "off");
        if (ON.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, WAKE);
        Matcher m = FIRST.matcher(t);
        if (m.matches() && plan(m.group(4))) return at(t, m.group(1), m.group(2), m.group(3));
        m = LAST.matcher(t);
        if (!m.matches() || !plan(m.group(1))) return null;
        return m.group(2) != null ? at(t, m.group(2), m.group(3), m.group(4)) : at(t, m.group(5), m.group(6), m.group(7));
    }

    /** The rest of the sentence asks for the day, not for tomorrow or for something else. */
    private static boolean plan(String rest) {
        if (PLAN.matcher(rest).matches()) return true;
        VoiceCommand c = DayPlan.command(rest);
        return c != null && DayPlan.TODAY.equals(c.target);
    }

    private static VoiceCommand at(String t, String h, String m, String ap) {
        if (h == null) return new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, WAKE);
        String c = VoiceCommand.clock(h, m, ap == null && Pattern.matches(".*\\b(?:morning|subah|subha|savere|poddunn?[ea]|udayam|udayanne|(?:wake|get) up)\\b.*", t) ? "am" : ap);
        return c == null ? null : new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, c);
    }

    // ---------- when it is due ----------

    /** An alarm that still rings this soon: the owner only looked at the phone and sleeps on. */
    private static final long ASLEEP_MINUTES = 90;
    /** How long a briefing that came on the locked phone waits for the unlock. */
    private static final long HELD_MS = 2 * 3600_000L;

    /** told: the day it was last told; alarm: the next one, or null. Plain Java. */
    static boolean due(boolean on, LocalDateTime now, String told, LocalDateTime alarm) {
        if (!on || now.getHour() < 5 || now.getHour() >= 12 || now.toLocalDate().toString().equals(told)) return false;
        return alarm == null || !alarm.isAfter(now) || alarm.isAfter(now.plusMinutes(ASLEEP_MINUTES));
    }

    static boolean held(long since, long now) { return since > 0 && now >= since && now - since <= HELD_MS; }

    private static SharedPreferences prefs(Context c) { return WakeWordService.prefs(c); }

    static boolean on(Context c) { return prefs(c).getBoolean(KEY, true); }
    static void set(Context c, boolean on) { prefs(c).edit().putBoolean(KEY, on).putBoolean(KNOWN, true).remove(HELD).apply(); }

    /** The owner has asked for the briefing another way in the mornings: at a set time, or with an automation of the unlock. */
    private static boolean otherwise(Context c) {
        JSONObject timed = AutomationStore.find(c, DailyBriefing.ID);
        String clock = timed == null ? "" : timed.optString(ClockTimes.CLOCK);
        if (ClockTimes.validClock(clock) && clock.compareTo("04:00") >= 0 && clock.compareTo("12:00") < 0) return true;
        for (JSONObject a : Automations.all(c)) if (MORNINGS.matcher(a.optString("trigger")).matches() && briefs(a, false)) return true;
        return false;
    }

    private static final Pattern MORNINGS = Pattern.compile("unlock(?:_morning)?|time:daily (?:0[4-9]|1[01]):.*");

    /** One of its steps is the briefing; only = all of them are. */
    private static boolean briefs(JSONObject automation, boolean only) {
        int n = 0;
        List<String> steps = Automations.stepsOf(automation);
        for (String step : steps) if (VoiceCommand.parse(step).type == VoiceCommand.Type.BRIEFING) n++;
        return n > 0 && (!only || n == steps.size());
    }

    private static boolean wanted(Context c) {
        LocalDateTime pretend = TestHooks.morning, now = pretend != null ? pretend : LocalDateTime.now();
        if (pretend == null && TestHooks.said != null || !WakeWordService.isEnabled(c)) return false; // other phone tests unlock the phone too
        if (held(prefs(c).getLong(HELD, 0), System.currentTimeMillis())) return true;
        return due(on(c), now, prefs(c).getString(TOLD, ""), Extras.nextAlarmAt(c)) && !otherwise(c);
    }

    // ---------- telling it ----------

    private static final long SETTLE_MS = 1200, AGAIN_MS = 15_000;
    private static final int TRIES = 8;
    /** The briefing that starts now is this one, not one that was asked for. Main thread. */
    private static boolean byItself;
    /** Until when a look is on its way (elapsedRealtime). */
    private static long waiting;

    /** The phone was unlocked. True: Jarvis tells the day now, so "Hello Boss!" is left out. Main thread. */
    static boolean onUnlock(WakeWordService s) {
        if (SystemClock.elapsedRealtime() < waiting) return true;
        try { if (s.mode == WakeWordService.Mode.PAUSED || !wanted(s)) return false; } catch (RuntimeException e) { ErrorLog.ignored("MorningBrief.onUnlock", e); return false; }
        later(s, 0, SETTLE_MS);
        return true;
    }

    private static void later(WakeWordService s, int tries, long ms) {
        waiting = SystemClock.elapsedRealtime() + ms;
        s.main.postDelayed(() -> look(s, tries), ms);
    }

    private static void look(WakeWordService s, int tries) {
        waiting = 0;
        if (s.stopping || s.mode == WakeWordService.Mode.PAUSED || s.phoneLocked() || !wanted(s)) return; // told meanwhile, or the next unlock
        AudioManager am = (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
        boolean busy = s.mode == WakeWordService.Mode.RESPONDING || am == null || am.getMode() != AudioManager.MODE_NORMAL || am.isMusicActive() || Ringing.alarm(s);
        if (!busy && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) { show(s); return; }
        if (busy) {
            if (tries < TRIES) later(s, tries + 1, AGAIN_MS);
            return;
        }
        byItself = true;
        try {
            s.automations.runAutomationNow(new JSONObject().put("id", KEY).put("trigger", "unlock_morning").put("steps", new JSONArray(Collections.singletonList("give me my briefing"))), 0);
        } catch (Exception e) { byItself = false; ErrorLog.ignored("MorningBrief.look", e); }
    }

    /** The sound is off: on the screen, once; it is still told when the sound is on at a later unlock this morning. */
    private static void show(WakeWordService s) {
        String today = LocalDateTime.now().toLocalDate().toString();
        if (today.equals(prefs(s).getString(SHOWN, ""))) return;
        prefs(s).edit().putString(SHOWN, today).apply();
        DailyBriefing.show(s);
    }

    /** The timed briefing came while the phone was locked: it is told at the unlock. */
    static void hold(Context c) { prefs(c).edit().putLong(HELD, System.currentTimeMillis()).apply(); }

    /** The timed briefing was told, or is on the screen. */
    static void timed(Context c) { prefs(c).edit().putString(SHOWN, LocalDateTime.now().toLocalDate().toString()).apply(); }

    /** The day is being told now (asked for, or by itself): not again this morning. Returns what to add: how to stop it, the first time. */
    static String told(WakeWordService c) {
        if (c.quietRun) return ""; // an automation in silent mode: nobody heard it
        boolean self = byItself, known = prefs(c).getBoolean(KNOWN, false);
        byItself = false;
        SharedPreferences.Editor e = prefs(c).edit().remove(HELD);
        LocalDateTime now = TestHooks.morning != null ? TestHooks.morning : LocalDateTime.now();
        if (now.getHour() >= 5) e.putString(TOLD, now.toLocalDate().toString());
        if (self) e.putBoolean(KNOWN, true);
        e.apply();
        return self && !known ? " I'll tell you this each morning. If you don't want it, say: stop the morning brief." : "";
    }

    // ---------- "tell me my plan when I wake up", "stop the morning brief" ----------

    /** DAILY_BRIEFING "wake" or "off". Main thread. */
    static void change(WakeWordService s, String heard, boolean on) {
        boolean had = DailyBriefing.cancel(s) | on(s);
        for (JSONObject a : Automations.all(s)) if (MORNINGS.matcher(a.optString("trigger")).matches() && briefs(a, true)) { Automations.remove(s, a.optString("id")); had = true; } // "when I unlock my phone in the morning, give me my briefing"
        set(s, on);
        s.remember(heard, "daily briefing " + (on ? "at the first unlock" : "off"));
        s.say(!on ? had ? "Okay Boss, no more daily briefings." : "Boss, there was no daily briefing set."
                : "Okay Boss. When you wake up and unlock your phone, I'll tell you your plan and what you need for the day." + (WakeWordService.isEnabled(s) ? "" : " Keep Hey Jarvis on so I can notice that."), s::endInteraction);
    }

    // ---------- what the day needs ----------

    /** "Take an umbrella. Carry some water, it will be hot." from today's weather, or "". Plain Java. */
    static String needs(JSONObject w) {
        JSONObject now = w.optJSONObject("current"), d = w.optJSONObject("daily");
        StringBuilder b = new StringBuilder();
        if (now != null && Weather.describe(now.optInt("weather_code", 3)).matches("drizzling|raining|stormy") || first(d, "precipitation_probability_max") >= 50) b.append(" Take an umbrella.");
        if (first(d, "temperature_2m_max") >= 37) b.append(" Carry some water, it will be hot.");
        if (now != null && !now.isNull("apparent_temperature") && now.optDouble("apparent_temperature", 20) <= 13) b.append(" Wear something warm, it's cold outside.");
        return b.toString();
    }

    private static double first(JSONObject daily, String key) {
        JSONArray a = daily == null ? null : daily.optJSONArray(key);
        return a == null || a.isNull(0) ? -100 : a.optDouble(0, -100);
    }

    /** " Charge your phone before you go out." in the morning with a low battery, else "". Plain Java. */
    static String charge(int percent, boolean charging, int hour) { return percent >= 0 && percent <= 30 && !charging && hour >= 4 && hour < 12 ? "Charge your phone before you go out. " : ""; }

    /** Who wrote while the owner slept, from the notifications that wait, newest first. Plain Java. */
    static List<String> writers(List<String[]> unseen) {
        List<String> out = new java.util.ArrayList<>();
        for (String[] n : unseen) // {app, who, count, "chat" for a person's or group's message}; "VM-HDFCBK" and "57575" are no people
            if (n.length > 3 && "chat".equals(n[3]) && !n[1].isEmpty() && !n[1].matches("[A-Z]{2}-.*|[+\\d\\s-]*") && !out.contains(n[1])) out.add(n[1]);
        return out;
    }
}
