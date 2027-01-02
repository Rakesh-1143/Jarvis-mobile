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
    /** When I wake up, as soon as I get up, in the morning when I wake up, first thing in the morning. */
    private static final String UP = "(?:(?:(?:(?:every|each)\\s+morning|in the morning|daily|every\\s?day)\\s+)?(?:(?:when(?:ever)?|once|as soon as|after|the moment|every\\s?time)\\s+(?:i\\s+)?(?:(?:wake|woke|get|got)\\s+up|wake|(?:am|i'?m)\\s+(?:awake|up)|unlock\\s+(?:my\\s+|the\\s+)?phone)|after\\s+(?:waking|getting)\\s+up)(?:\\s+(?:in the|every|each)\\s+morning|\\s+every\\s?day|\\s+daily)?|first\\s+thing\\s+(?:in\\s+the|every|each)\\s+morning)";
    private static final String MORNINGLY = "(?:(?:every|each|daily)\\s+morning|every\\s?day\\s+(?:in the\\s+)?morning|in\\s+the\\s+mornings?|mornings)", DAILY = "(?:" + MORNINGLY + "|every\\s?day|daily|each day)";
    /** Subah uthte hi, har subah, jab main uthu; nenu levagane, roju poddunne. */
    private static final String SUBAH = "(?:subah|subha|savere)", PODDUNNE = "(?:poddunn?e|poddunn?a|udayam|udayanne|udayaanne)";
    private static final String OURS = "(?:(?:(?:har|roz|roj|daily|every\\s?day)\\s+)?" + SUBAH + "(?:\\s+" + SUBAH + ")*(?:\\s+(?:(?:main\\s+|mai\\s+)?uth(?:te|ne|ate)?\\s*(?:hi|hee|ke baad|par|pe)|ko|mein|me))?|(?:har|roz|roj)\\s+din|(?:roz|roj)|(?:main\\s+|mai\\s+)?uthte\\s+(?:hi|hee)|jab\\s+(?:bhi\\s+)?(?:main|mai|mein)\\s+(?:" + SUBAH + "\\s+)?uth(?:u|un|oon|ta hu|ta hoon)(?:\\s+(?:to|tab|toh))?"
            + "|(?:(?:roju|prati\\s?roju|daily)\\s+)?(?:" + PODDUNNE + "\\s+)?(?:nenu\\s+|nen\\s+|nidra\\s+)*(?:levagaa?ne|levaga|lechaka|lechina\\s+(?:ventane|taruvata|tarvata)|lechinappudu)|(?:roju|prati\\s?roju)(?:\\s+" + PODDUNNE + ")?|" + PODDUNNE + ")";
    private static final String TELL = "(?:(?:(?:you|it|jarvis)\\s+(?:should\\s+|have to\\s+|need to\\s+|must\\s+|can\\s+)?|please\\s+|just\\s+|i want you to\\s+)*(?:tell|give|say|read|speak|explain|show)(?:\\s+out)?(?:\\s+to)?(?:\\s+me)?\\s+(?:about\\s+)?)";
    private static final String NEED = "(?:(?:all\\s+|everything\\s+|whatever\\s+|what(?:\\s+all)?\\s+|all\\s+the\\s+(?:things?|stuff)\\s+|(?:the\\s+)?things?\\s+)+(?:that\\s+|what\\s+)?i\\s+(?:need|have|should|must|want)(?:\\s+to\\s+(?:know|do|take|carry|have)|\\s+(?:know|do|take|carry))?)";
    private static final String DAY = "(?:\\s+(?:for|of|on|in|about)?\\s*(?:the\\s+day|that\\s+day|the\\s+whole\\s+day|my\\s+day|today|day))?";
    /** Brief me, tell me my plan, tell me my plan and what I need for the day, mera plan batao, naa plan cheppu. */
    private static final Pattern PLAN = Pattern.compile("^(?:brief\\s+me(?:\\s+(?:on|about)\\s+(?:my|the)\\s+day)?|(?:" + TELL + "|remind\\s+me\\s+(?:of\\s+)?(?=my\\s+(?:plan|schedule)))(?:(?:what(?:'s|s| is| are)?\\s+)?(?:my|the|our|a|your|today's|full|whole|complete|entire|daily|day's|morning|day)\\s+)*(?:plans?|day|schedule|brief(?:ing)?|agenda|tasks|reminders)(?:\\s+(?:is|looks\\s+like))?" + DAY + "(?:\\s+(?:and|with|plus)\\s+(?:" + NEED + DAY + "|(?:the\\s+|my\\s+)?(?:weather|reminders|tasks|schedule|calendar|meetings)))?|" + TELL + NEED + DAY + ")$"
            + "|^(?:mujhe\\s+|mera\\s+|mere\\s+|apna\\s+|aaj\\s+ka\\s+|aaj\\s+|din\\s+ka\\s+|pura\\s+|poora\\s+)+(?:plan|schedule|din)\\s+(?:batao|batana|bata\\s+do|bata|sunao|sunana|bolo|bolna)$|^(?:naa?ku\\s+|naa?\\s+|ivv?ala\\s+|aa\\s?roju\\s+|ee\\s?roju\\s+)*(?:plan|schedule)\\s+(?:cheppu|cheppandi|cheppali)$");

    private static final Pattern FIRST = Pattern.compile("^(?:(?:" + CLOCK + "\\s+)?(?:" + UP + "|" + DAILY + ")|" + OURS + ")(?:\\s+" + CLOCK + ")?\\s+(?:then\\s+|please\\s+)*(.+)$"),
            LAST = Pattern.compile("^(.+?)\\s+(?:" + CLOCK + "\\s+)?(?:" + UP + "|" + DAILY + ")(?:\\s+" + CLOCK + ")?$"), INSIDE = Pattern.compile("^((?:mujhe\\s+)?mera\\s+(?:plan|schedule))\\s+(" + OURS + ")\\s+(bata.*|suna.*)$");
    private static final Pattern MORNING_SAID = Pattern.compile(".*\\b(?:mornings?|wake|waking|awake|(?:get|getting) up|unlock|" + SUBAH + "|uth\\w*|" + PODDUNNE + "|lech?\\w*|lev\\w*)\\b.*"), WAKING_SAID = Pattern.compile(".*\\b(?:wake|waking|awake|(?:get|getting) up|unlock|uth\\w*|lech?\\w*|lev\\w*)\\b.*");
    /** "Every day" alone is said of much else ("tell me what I should do every day"): then the plan itself must be named. */
    private static final Pattern PLAIN = Pattern.compile("\\b(?:brief(?:ing)?|(?:my|the|mera|naa?|din ka) (?:full |whole |daily |day's )*(?:plan|schedule)|plan (?:cheppu|batao)|my day|for (?:the|my) day|today)\\b"), QUESTION = Pattern.compile("^(?:what|how|plan(?! cheppu| batao)|explain|is|are|do|organi[sz]e)\\b.*");

    private static final String BRIEFING = "brief(?:ing)?s?", OWN = "(?:(?:the|my|this|that|your|a)\\s+)*(?:(?:daily|morning|wake\\s?up|every\\s?day|automatic|scheduled|subah\\s+(?:ka|ki|wala|wali))\\s+)+";
    private static final String MORNING = "(?:(?:for|of)\\s+(?:the|my)\\s+day\\s+)?(?:in\\s+the\\s+mornings?|(?:every|each)\\s+(?:morning|day)|every\\s?day|daily|mornings|when(?:ever)?\\s+i\\s+(?:wake|get)\\s+up|(?:as soon as|after)\\s+i\\s+(?:wake|get)\\s+up|when\\s+i\\s+unlock(?:\\s+(?:my|the)\\s+phone)?)", MINE = "(?:my|the)\\s+(?:plans?|day|schedule|" + BRIEFING + ")";
    private static final Pattern OFF = Pattern.compile("^(?:(?:stop|cancel|turn off|switch off|disable|remove|delete|close|pause|no more|no|(?:i\\s+)?(?:don'?t|do not) (?:want|need|give me|tell me|say|read))\\s+" + OWN + BRIEFING + "|(?:stop|turn off|switch off|disable)\\s+" + OWN + "plan|(?:turn off|switch off|disable)\\s+(?:the\\s+|my\\s+)?briefings?|(?:turn|switch)\\s+" + OWN + "(?:" + BRIEFING + "|plan)\\s+off|" + OWN + "(?:" + BRIEFING + "|plan)\\s+(?:off|band[h]?\\s+(?:karo|kar\\s+do|kardo)|aa?pu|aapeyi|aa?pey|vaddu)"
            + "|(?:stop|no more)\\s+(?:briefing\\s+me|(?:telling|giving|saying|reading)(?:\\s+me)?\\s+" + MINE + ")\\s+" + MORNING + "|(?:don'?t|do not|never)\\s+(?:brief\\s+me|(?:tell|give|say|read)(?:\\s+me)?\\s+" + MINE + ")\\s+" + MORNING + "|i\\s+(?:don'?t|do not)\\s+(?:want|need)\\s+" + MINE + "\\s+" + MORNING
            + "|(?:(?:har|roz|roj)\\s+)?(?:" + SUBAH + "\\s+)?(?:mera\\s+)?plan\\s+(?:batana|bolna|sunana)\\s+(?:band[h]?\\s+(?:karo|kar\\s+do|kardo)|mat)|(?:roju\\s+)?(?:" + PODDUNNE + "\\s+)?naa?\\s+plan\\s+cheppaku)$");
    private static final Pattern ON = Pattern.compile("^(?:(?:turn on|switch on|enable|activate)\\s+" + OWN + "(?:" + BRIEFING + "|plan)|(?:turn|switch)\\s+" + OWN + "(?:" + BRIEFING + "|plan)\\s+on|" + OWN + "(?:" + BRIEFING + "|plan)\\s+(?:on|chalu\\s+(?:karo|kar\\s+do))|(?:i\\s+(?:want|need)|set up|resume|restart)\\s+" + OWN + BRIEFING + "(?:\\s+" + MORNING + ")?|start\\s+briefing\\s+me\\s+" + MORNING + ")$");
    private static final Pattern NOW = Pattern.compile("^(?:(?:start|play|give\\s+me|tell\\s+me|read)\\s+)?(?:(?:my|the|today's)\\s+)?(?:morning\\s+(?:brief(?:ing)?|plan)|daily\\s+brief(?:ing)?)$"), NEEDED = Pattern.compile("\\b(?:brief(?:ing|ings|s)?|plans?|day|schedule|agenda|tasks|reminders|need|have|know|do|karna|cheyali|ch?eyyali|panulu|din)\\b");
    /** "When I unlock my phone in the morning, give me my briefing" is an automation, with other steps if the owner likes. */
    private static final Pattern UNLOCK = Pattern.compile("^when(?:ever)? i unlock\\b");
    private static final Pattern FILLER = Pattern.compile("\\b(?:automatically|by yourself|by itself|on your own|without (?:me )?asking)\\s*"), WAKEUP = Pattern.compile("\\bwakeup\\b");

    /** DAILY_BRIEFING "wake", "07:00" or "off" when the plan is wanted by itself each morning, else null. t: small plain letters. */
    static VoiceCommand command(String t) {
        if (t.length() > 130 || !NEEDED.matcher(t).find() || UNLOCK.matcher(t).find()) return null;
        t = WAKEUP.matcher(FILLER.matcher(Spoken.numbers(t)).replaceAll("")).replaceAll("wake up").trim();
        if (NOW.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.BRIEFING, "");
        if (OFF.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, "off");
        if (ON.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, WAKE);
        Matcher m = INSIDE.matcher(t);
        if (m.matches()) t = m.group(2) + " " + m.group(1) + " " + m.group(3); // "mera plan roz subah batao"
        m = FIRST.matcher(t);
        if (m.matches() && plan(t, m.group(7))) return m.group(1) != null ? at(t, m.group(1), m.group(2), m.group(3)) : at(t, m.group(4), m.group(5), m.group(6));
        m = LAST.matcher(t);
        if (!m.matches() || !plan(t, m.group(1))) return null;
        return m.group(2) != null ? at(t, m.group(2), m.group(3), m.group(4)) : at(t, m.group(5), m.group(6), m.group(7));
    }

    /** The rest of the sentence asks for the day, not for tomorrow or for something else. */
    private static boolean plan(String t, String rest) {
        if (!WAKING_SAID.matcher(t).matches() && QUESTION.matcher(rest).matches()) return false; // "what's my plan in the morning", "plan my day every morning"
        if (!MORNING_SAID.matcher(t).matches() && !PLAIN.matcher(rest).find()) return false;
        if (PLAN.matcher(rest).matches()) return true;
        VoiceCommand c = DayPlan.command(rest);
        return c != null && DayPlan.TODAY.equals(c.target);
    }

    private static VoiceCommand at(String t, String h, String m, String ap) {
        if (h == null) return new VoiceCommand(VoiceCommand.Type.DAILY_BRIEFING, WAKE);
        String c = VoiceCommand.clock(h, m, ap == null && MORNING_SAID.matcher(t).matches() ? "am" : ap);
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
        for (JSONObject a : Automations.all(c)) if (morning(a, LocalDateTime.now().getDayOfWeek().getValue()) && briefs(c, a)) return true;
        return false;
    }

    private static final Pattern MORNINGS = Pattern.compile("unlock(?:_morning)?|time:(?:daily|weekly:([1-7])) (?:0[4-9]|1[01]):.*");

    /** It runs in the mornings; weekday: 1-7 for one that runs on that day, 0 for any day. Plain Java. */
    static boolean morning(JSONObject automation, int weekday) {
        Matcher m = MORNINGS.matcher(automation.optString("trigger"));
        return m.matches() && (weekday == 0 || m.group(1) == null || m.group(1).equals(String.valueOf(weekday)));
    }

    /** The briefing is one of its steps, or of the steps of a routine that it runs. */
    private static boolean briefs(Context c, JSONObject automation) {
        for (String step : Automations.safeSteps(c, automation)) if (brief(step)) return true;
        return false;
    }

    private static boolean brief(String step) { return VoiceCommand.parse(step).type == VoiceCommand.Type.BRIEFING; }

    /** Takes the briefing out of the automations of the morning ("when I unlock my phone in the morning, give me my briefing"); what else they do stays. True: there was one. */
    static boolean only(Context c) {
        boolean any = false;
        for (JSONObject a : Automations.all(c)) {
            if (!morning(a, 0)) continue;
            List<String> steps = Automations.stepsOf(a);
            if (!steps.removeIf(MorningBrief::brief)) continue;
            any = true;
            if (steps.isEmpty()) Automations.remove(c, a.optString("id")); else Automations.steps(c, a.optString("id"), steps);
        }
        return any;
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
        try { if (!wanted(s)) return false; } catch (RuntimeException e) { ErrorLog.ignored("MorningBrief.onUnlock", e); return false; }
        later(s, 0, SETTLE_MS);
        return true;
    }

    private static void later(WakeWordService s, int tries, long ms) {
        waiting = SystemClock.elapsedRealtime() + ms;
        s.main.postDelayed(() -> look(s, tries), ms);
    }

    private static void look(WakeWordService s, int tries) {
        waiting = 0;
        if (s.stopping || s.phoneLocked() || !wanted(s)) return; // told meanwhile, or the next unlock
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

    /** A briefing came, or its weather did, while the phone was locked: it is told at the unlock. */
    static void hold(Context c) { prefs(c).edit().putLong(HELD, System.currentTimeMillis()).apply(); }

    /** Before the day is said, after waiting for the weather: true when the phone was locked meanwhile. Then it is told at the unlock. */
    static boolean locked(WakeWordService s) {
        if (!s.phoneLocked()) return false;
        hold(s);
        s.endInteraction();
        return true;
    }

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
        boolean had = DailyBriefing.cancel(s) | on(s) | only(s);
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
