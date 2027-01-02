package com.growthos.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Automations: a trigger plus steps Jarvis does by itself, with nobody speaking.
 *   "every day at 10 pm, turn on do not disturb and set brightness to 20 percent"   (time)
 *   "when I plug in the charger, set volume to 30 percent"                          (charger_on / charger_off)
 *   "when I connect headphones, play music"                                         (headset_on / headset_off)
 *   "when I unlock my phone in the morning, give me my briefing"                    (unlock / unlock_morning)
 *   "when battery drops below 15 percent, turn on battery saver"                    (battery_below:N)
 * Steps can also be a saved routine ("run my good night routine"). Only actions that need no "yes" are allowed
 * (see {@link VoiceCommand#automationSafe}). Parsing and wording are plain Java (unit-tested).
 */
final class Automations {
    static final int MAX = 20;
    static final String KIND = "automation";
    private static final String PREFS = "kalki_automations", KEY = "list";
    private Automations() { }

    private static final String TIME = "(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a m|p m|in the morning|in the evening|at night|tonight)?";
    private static final String DAY = "(monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    private static final String GLUE = "\\s*,?\\s*(?:then\\s+|please\\s+|do\\s+|you should\\s+|i want you to\\s+|jarvis\\s+)*(.+)$";
    private static final Pattern DAILY = Pattern.compile("^(?:every\\s*day|daily|each day|every (morning|evening|night|afternoon))\\s+at\\s+" + TIME + GLUE
            + "|^at\\s+" + TIME + "\\s+(?:every\\s*day|daily|each day)" + GLUE);
    private static final Pattern WEEKLY = Pattern.compile("^(?:every|each|on)\\s+" + DAY + "s?\\s+at\\s+" + TIME + GLUE);
    /** Once, a while from now: "in 30 minutes, stop the music", "turn off the torch after 5 minutes",
     *  "10 minute baad wifi band karo", "10 nimishala tarvata torch aapu". Trigger "once:in:SECONDS" until saved. */
    private static final String WAIT_UNIT = "(minutes?|mins?|min|hours?|hrs?|hr|ghante|ghanta|ghanton|nimishala|nimishalu|gantala|gantalu)";
    private static final Pattern ONCE_FIRST = Pattern.compile("^(?:in|after)\\s+(\\d{1,3})\\s*" + WAIT_UNIT + "\\s*,?\\s*(?:then\\s+|please\\s+)*(.+)$"
            + "|^(\\d{1,3})\\s*" + WAIT_UNIT + "\\s+(?:baad|ke baad|mein|tarvata|taruvata)\\s*,?\\s+(.+)$");
    /** A music sleep timer: "sleep timer 20 minutes", "set a sleep timer for an hour" stop the music then. */
    private static final Pattern SLEEP = Pattern.compile("^(?:set\\s+|start\\s+|put\\s+on\\s+)?(?:a\\s+|the\\s+)?(?:music\\s+)?sleep\\s+timer\\s+(?:for\\s+|of\\s+)?(\\d{1,3})\\s*" + WAIT_UNIT + "$");
    private static final Pattern ONCE_LAST = Pattern.compile("^(.+?)\\s+(?:in|after)\\s+(\\d{1,3})\\s*" + WAIT_UNIT + "$");
    /** Once at a clock time: "at 10 pm, turn on silent", "lock the phone at 11", "raat 10 baje dnd on karo". Trigger "once:at:HH:MM"
     *  ("once:at:HH:MM:either" when no am/pm was said: the sooner of the two) until saved. */
    private static final Pattern ONCE_AT_FIRST = Pattern.compile("^(?:at|by)\\s+" + TIME + "\\s*,?\\s*(?:then\\s+|please\\s+|today\\s+)*(.+)$");
    private static final Pattern ONCE_AT_LAST = Pattern.compile("^(.+?)\\s+at\\s+" + TIME + "(?:\\s+today)?$");
    private static final Pattern ONCE_AT_SAID = Pattern.compile("^(?:aaj\\s+|ivvala\\s+)?(?:(raat|rat|subah|shaam|sham|dopahar|rathri|ratri|poddunna|podduna|sayantram|madhyanam)\\s+)?(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(?:baje|bajkar|gantalaki|gantaki|gantalaku|ki|ku)\\s*,?\\s+(.+)$");
    /** "phone ko 10 baje silent karo", "wifi 11 ki off chey": what it is about comes first. */
    private static final Pattern ONCE_AT_INSIDE = Pattern.compile("^((?:(?:mera|apna|naa?|my)\\s+)?(?:phone|mobile|wi-?fi|bluetooth|(?:mobile\\s+)?(?:data|hotspot)|torch|dnd|do not disturb|music|gaana|gaane)(?:\\s+(?:ko|ni|nu))?)\\s+((?:(?:aaj|ivvala|raat|rat|subah|shaam|sham|dopahar|rathri|ratri|poddunna|podduna|sayantram|madhyanam)\\s+){0,2}\\d{1,2}(?:[:. ]\\d{2})?\\s*(?:baje|bajkar|gantalaki|gantaki|gantalaku|ki|ku))\\s+(.+)$");
    private static final String WHEN = "^when(?:ever)?\\s+";
    private static final Pattern CHARGER_ON = Pattern.compile(WHEN + "(?:i\\s+(?:plug in|connect|attach|put on)\\s+(?:the\\s+|my\\s+)?charger|i\\s+put\\s+(?:my\\s+|the\\s+)?phone\\s+(?:on|to)\\s+charg(?:e|ing)|i\\s+start\\s+charging|(?:my\\s+|the\\s+)?phone\\s+(?:is|starts)\\s+charging|charging\\s+starts)" + GLUE);
    private static final Pattern CHARGER_OFF = Pattern.compile(WHEN + "(?:i\\s+(?:unplug|remove|disconnect|take off)\\s+(?:the\\s+|my\\s+)?(?:charger|phone from (?:the\\s+)?charger)|(?:my\\s+|the\\s+)?phone\\s+stops\\s+charging|charging\\s+stops)" + GLUE);
    private static final String BUDS = "(?:headphones|earphones|earbuds|headset|airpods|buds|bluetooth headphones|bluetooth earphones|neckband)";
    private static final Pattern HEADSET_ON = Pattern.compile(WHEN + "(?:i\\s+(?:connect|plug in|put on|wear|attach)\\s+(?:my\\s+|the\\s+)?" + BUDS + "|(?:my\\s+|the\\s+)?" + BUDS + "\\s+(?:are\\s+|get\\s+)?connect(?:ed)?)" + GLUE);
    private static final Pattern HEADSET_OFF = Pattern.compile(WHEN + "(?:i\\s+(?:disconnect|unplug|remove|take off)\\s+(?:my\\s+|the\\s+)?" + BUDS + "|(?:my\\s+|the\\s+)?" + BUDS + "\\s+(?:are\\s+|get\\s+)?disconnect(?:ed)?)" + GLUE);
    private static final Pattern UNLOCK = Pattern.compile(WHEN + "i\\s+unlock\\s+(?:my\\s+|the\\s+)?phone(\\s+(?:in the morning|for the first time(?: in the morning| each day| every day| today)?|first thing in the morning))?" + GLUE);
    private static final Pattern BATTERY = Pattern.compile(WHEN + "(?:the\\s+|my\\s+)?battery\\s+(?:is\\s+low|gets\\s+low|goes\\s+low|(?:goes|drops|falls|is|gets)\\s+(?:below|under|to|less than)\\s+(\\d{1,2})\\s*(?:%|percent|per cent)?)" + GLUE);
    private static final Pattern ROUTINE_REF = Pattern.compile("^(?:run|start|do|play)\\s+(?:my\\s+|the\\s+)?(.+?)\\s+routine$");
    private static final Pattern LIST_P = Pattern.compile("^(?:what are|list|show|read|tell me)\\s+(?:all\\s+)?(?:of\\s+)?(?:my\\s+|the\\s+)?automations$|^(?:my|all) automations$");
    private static final Pattern DELETE_P = Pattern.compile("^(?:delete|remove|cancel|stop|turn off)\\s+all\\s+(?:of\\s+)?(?:my\\s+|the\\s+)?automations$|^(?:delete|remove|cancel|stop|turn off)\\s+(?:the\\s+|my\\s+)?(.+?)\\s+automation$"
            + "|^(?:delete|remove|cancel|stop)\\s+(?:the\\s+|my\\s+)?automation\\s+(?:for|about|when|at)\\s+(.+)$");

    /** {trigger, "step | step"} for a new automation, or null. t is lower-case with commas kept. */
    static String[] parse(String t) {
        if (t == null) return null;
        String s = Midnight.fix(Spoken.numbers(t));
        Matcher m;
        String trigger = null, actions = null;
        if ((m = DAILY.matcher(s)).matches()) {
            String part = m.group(1) != null ? m.group(1) : null;
            String h = m.group(2) != null ? m.group(2) : m.group(6), mm = m.group(2) != null ? m.group(3) : m.group(7), ap = m.group(2) != null ? m.group(4) : m.group(8);
            String c = clock(h, mm, ap, part);
            if (c == null) return null;
            trigger = "time:daily " + c; actions = m.group(2) != null ? m.group(5) : m.group(9);
        } else if ((m = WEEKLY.matcher(s)).matches()) {
            String c = clock(m.group(2), m.group(3), m.group(4), null);
            if (c == null) return null;
            int d = java.util.Arrays.asList(Reminders.DAYS).indexOf(m.group(1)) + 1;
            trigger = "time:weekly:" + d + " " + c; actions = m.group(5);
        } else if ((m = CHARGER_ON.matcher(s)).matches()) { trigger = "charger_on"; actions = m.group(1); }
        else if ((m = CHARGER_OFF.matcher(s)).matches()) { trigger = "charger_off"; actions = m.group(1); }
        else if ((m = HEADSET_OFF.matcher(s)).matches()) { trigger = "headset_off"; actions = m.group(1); }
        else if ((m = HEADSET_ON.matcher(s)).matches()) { trigger = "headset_on"; actions = m.group(1); }
        else if ((m = UNLOCK.matcher(s)).matches()) { trigger = m.group(1) != null ? "unlock_morning" : "unlock"; actions = m.group(2); }
        else if ((m = BATTERY.matcher(s)).matches()) {
            int n = m.group(1) == null ? 15 : Integer.parseInt(m.group(1));
            if (n < 1 || n > 95) return null;
            trigger = "battery_below:" + n; actions = m.group(2);
        }
        if (trigger == null) {
            String[] w = onceIn(s);
            String[] at = w == null ? onceAt(s) : null;
            if (w == null && at == null) return null;
            List<String> steps = steps(w != null ? w[1] : at[1]);
            for (String st : steps) if (!onceOk(VoiceCommand.parse(st))) return null;
            return steps.isEmpty() ? null : new String[]{w != null ? "once:in:" + w[0] : "once:at:" + at[0], String.join(" | ", steps)};
        }
        List<String> steps = steps(actions);
        return steps.isEmpty() ? null : new String[]{trigger, String.join(" | ", steps)};
    }

    /** {seconds, actions} for "in 30 minutes, stop the music", or null. One minute to one day. */
    static String[] onceIn(String s) {
        if (Pattern.matches("^(?:lock|turn off) (?:the )?screen after .*", s)) return null; // the screen timeout setting
        Matcher m;
        String n, unit, act;
        if ((m = SLEEP.matcher(s)).matches()) { n = m.group(1); unit = m.group(2); act = "stop the music"; }
        else if ((m = ONCE_FIRST.matcher(s)).matches()) { boolean first = m.group(1) != null; n = first ? m.group(1) : m.group(4); unit = first ? m.group(2) : m.group(5); act = first ? m.group(3) : m.group(6); }
        else if ((m = ONCE_LAST.matcher(s)).matches()) { act = m.group(1); n = m.group(2); unit = m.group(3); }
        else return null;
        long secs = Long.parseLong(n) * (unit.startsWith("h") || unit.startsWith("g") ? 3600 : 60);
        return secs < 60 || secs > 24 * 3600 ? null : new String[]{String.valueOf(secs), act};
    }

    /** {"HH:MM" or "HH:MM:either", actions} for "at 10 pm turn on silent" or "raat 10 baje dnd on karo", or null. */
    static String[] onceAt(String s) {
        Matcher inside = ONCE_AT_INSIDE.matcher(s);
        if (inside.matches()) s = inside.group(2) + " " + inside.group(1) + " " + inside.group(3);
        Matcher m = ONCE_AT_FIRST.matcher(s);
        String h, mm, ap, act;
        if (m.matches()) { h = m.group(1); mm = m.group(2); ap = m.group(3); act = m.group(4); }
        else if ((m = ONCE_AT_LAST.matcher(s)).matches()) { act = m.group(1); h = m.group(2); mm = m.group(3); ap = m.group(4); }
        else if ((m = ONCE_AT_SAID.matcher(s)).matches()) {
            String part = m.group(1);
            ap = part == null ? null : part.matches("subah|poddunna|podduna") ? "am" : part.matches("dopahar|madhyanam") ? (Integer.parseInt(m.group(2)) == 12 ? "pm" : Integer.parseInt(m.group(2)) < 6 ? "pm" : "am") : Midnight.night(part) && Integer.parseInt(m.group(2)) % 12 < 5 ? "am" : "pm"; // "raat 12 baje" was noon, "raat 2 baje" 2 in the afternoon
            h = m.group(2); mm = m.group(3); act = m.group(4);
        } else return null;
        String c = VoiceCommand.clock(h, mm, ap);
        if (c == null || act.trim().isEmpty()) return null;
        int hh = Integer.parseInt(h);
        boolean either = (ap == null || ap.isEmpty()) && hh >= 1 && hh <= 11;
        return new String[]{c + (either ? ":either" : ""), act};
    }

    /** When a "once:at:" automation runs next, from now. */
    static long atTime(String spec, long now) {
        String[] p = spec.split(":");
        long a = Reminders.next("daily " + p[0] + ":" + p[1], now)[0];
        if (p.length < 3) return a;
        long b = Reminders.next("daily " + String.format(Locale.ROOT, "%02d", Integer.parseInt(p[0]) + 12) + ":" + p[1], now)[0];
        return Math.min(a, b);
    }

    private static final Pattern OFF_LATER = Pattern.compile("^(?:(?:after|in)\\s+)?(\\d{1,3})\\s*" + WAIT_UNIT + "\\s+(?:baad|ke baad|mein|tarvata|taruvata)?\\s*"
            + "(?:turn it off|switch it off|stop it|band karo|band kar do|band kardo|off karo|off kar do|aapu|aapeyi|apu|off cheyi|off chey|aapandi)$"
            + "|^(?:turn it off|switch it off|stop it|band karo|band kar do|off karo)\\s+(?:after|in)\\s+(\\d{1,3})\\s*" + WAIT_UNIT + "$");

    /** "torch on karo aur 5 minute baad band karo": the second part said in full ("after 5 minutes turn off torch"), or null. */
    static String offLater(String part, VoiceCommand before) {
        if (before == null) return null;
        Matcher m = OFF_LATER.matcher(part);
        if (!m.matches()) return null;
        String n = m.group(1) != null ? m.group(1) : m.group(3), unit = m.group(1) != null ? m.group(2) : m.group(4);
        String plain = (unit.startsWith("h") || unit.startsWith("g") ? "hour" : "minute") + (n.equals("1") ? "" : "s");
        String what;
        switch (before.type) {
            case TORCH: what = "turn off the torch"; break;
            case HOME_DEVICE: what = "turn off the " + before.message; break;
            case TOGGLE: what = before.target.isEmpty() ? null : "turn off " + before.target; break;
            case DND: what = "turn off do not disturb"; break;
            case MEDIA: what = "stop the music"; break;
            default: what = null;
        }
        return what == null ? null : "after " + n + " " + plain + " " + what;
    }

    /** What may run once later by itself: settings, sound, torch, music, closing or opening an app. */
    private static boolean onceOk(VoiceCommand v) {
        switch (v.type) {
            case DND: case RINGER: case VOLUME: case VOLUME_SET: case BRIGHTNESS: case ROTATE: case SCREEN_TIMEOUT: case TORCH: case HOME_DEVICE: case MEDIA:
            case TOGGLE: case LOCK: case HOME: case STREAM_VOLUME: case OPEN_APP:
                return true;
            case CLOSE_APP:
                return !v.target.isEmpty() && !v.target.matches(".*\\d.*");
            default:
                return false;
        }
    }

    private static String clock(String h, String m, String ap, String part) {
        if (ap == null && part != null) ap = part.equals("morning") || part.equals("night") && h.equals("12") ? "am" : "pm";
        return VoiceCommand.clock(h, m, ap == null ? "" : ap);
    }

    /** The steps an automation may run, or an empty list when any part is unclear or needs a "yes". */
    static List<String> steps(String actions) {
        List<String> out = new ArrayList<>();
        if (actions == null || actions.trim().isEmpty()) return out;
        String a = Pattern.replaceFirst(actions.trim(), "[.!]+$", "");
        List<String> parts = new ArrayList<>(VoiceCommand.stepTexts(a));
        if (parts.isEmpty()) parts.add(Pattern.replaceAll(a.replace(",", " "), "\\s+", " ").trim());
        if (parts.size() > VoiceCommand.MAX_ROUTINE_STEPS) return new ArrayList<>();
        for (String p : parts) {
            Matcher r = ROUTINE_REF.matcher(p.trim());
            if (r.matches()) { out.add("routine:" + r.group(1).trim()); continue; }
            if (!VoiceCommand.automationSafe(VoiceCommand.parse(p).type)) return new ArrayList<>();
            out.add(p.trim());
        }
        return out;
    }

    static boolean isList(String t) { return LIST_P.matcher(t).matches(); }

    /** "all", the words of the one to delete, or null. */
    static String deleteTarget(String t) {
        Matcher m = DELETE_P.matcher(t);
        if (!m.matches()) return null;
        if (m.group(1) == null && m.group(2) == null) return "all";
        return (m.group(1) != null ? m.group(1) : m.group(2)).trim();
    }

    /** "every day at 10:00 PM", "when you plug in the charger", … */
    static String describe(String trigger) {
        if (trigger.startsWith("once:in:")) { long m = Long.parseLong(trigger.substring(8)) / 60; return m % 60 == 0 ? "in " + (m / 60) + (m == 60 ? " hour" : " hours") : "in " + m + (m == 1 ? " minute" : " minutes"); }
        if (trigger.startsWith("once:at:")) return "at " + new java.text.SimpleDateFormat("h:mm a", Locale.US).format(new java.util.Date(atTime(trigger.substring(8), System.currentTimeMillis())));
        if (trigger.startsWith("once:")) return "once at " + new java.text.SimpleDateFormat("h:mm a", Locale.US).format(new java.util.Date(Long.parseLong(trigger.substring(5))));
        if (trigger.startsWith("time:")) {
            String spec = trigger.substring(5);
            return Reminders.describe(spec.startsWith("weekly:") ? spec : spec.replaceFirst("^daily", "daily"));
        }
        switch (trigger) {
            case "charger_on": return "when you plug in the charger";
            case "charger_off": return "when you unplug the charger";
            case "headset_on": return "when you connect headphones";
            case "headset_off": return "when you disconnect headphones";
            case "unlock": return "when you unlock your phone";
            case "unlock_morning": return "the first time you unlock your phone in the morning";
            default: return "when the battery drops below " + trigger.substring(trigger.indexOf(':') + 1) + " percent";
        }
    }

    /** "turn on do not disturb, then set brightness to 20 percent" */
    static String describeSteps(List<String> steps) {
        List<String> words = new ArrayList<>();
        for (String s : steps) words.add(s.startsWith("routine:") ? "run your " + s.substring(8) + " routine" : inWords(s));
        return String.join(", then ", words);
    }

    private static final Pattern IN_ENGLISH = Pattern.compile("^(?:please )?(?:turn|switch|put|set|play|pause|stop|start|open|close|lock|mute|unmute|increase|decrease|lower|raise|reduce|make|keep|go|show|read|give|tell|run|brief|silence|dim|enable|disable|resume|skip|say|check|remind|send|call|launch|change|activate)\\b(?!.*\\b(?:karo|kar|chey|cheyi|cheyyi|pettu)\\b)");

    /** "phone silent lo pettu" is said back as "put the phone on silent": what it does, not the Hindi or Telugu words after "I'll". */
    private static String inWords(String step) {
        if (IN_ENGLISH.matcher(step).find()) return step;
        VoiceCommand v = VoiceCommand.parse(step);
        switch (v.type) {
            case RINGER: return v.target.equals("normal") ? "turn the sound back on" : PlanCheck.describe(v);
            case DND: case TORCH: case TOGGLE: case HOME_DEVICE: case VOLUME: case VOLUME_SET: case BRIGHTNESS: case LOCK: case OPEN_APP: return PlanCheck.describe(v);
            case MEDIA: return Pattern.matches("pause|stop", v.target) ? "stop the music" : step;
            default: return step;
        }
    }

    /** True when the words of the request name this automation ("charger", "10 pm", "headphones", "briefing"). */
    static boolean matches(String trigger, List<String> steps, String request) {
        String all = (describe(trigger).replace(":00", "") + " " + String.join(" ", steps) + " " + trigger.replace('_', ' ').replace(':', ' ')).toLowerCase(Locale.ROOT);
        java.util.Set<String> have = new java.util.HashSet<>(java.util.Arrays.asList(all.replaceAll("[^a-z0-9]+", " ").trim().split(" ")));
        boolean any = false;
        for (String w : request.toLowerCase(Locale.ROOT).replace(":00", "").replaceAll("[^a-z0-9]+", " ").trim().split(" ")) {
            if (w.isEmpty() || w.matches("the|my|a|an|at|for|about|when|automation|automations")) continue;
            any = true;
            if (!have.contains(w) && !have.contains(w.endsWith("s") ? w.substring(0, w.length() - 1) : w + "s")) return false;
        }
        return any;
    }

    // ---------- storage (Android) ----------
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static synchronized List<JSONObject> all(Context c) {
        List<JSONObject> out = new ArrayList<>();
        try { JSONArray a = new JSONArray(prefs(c).getString(KEY, "[]")); for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i)); }
        catch (Exception ex) { ErrorLog.ignored("Automations.all", ex); }
        return out;
    }

    private static synchronized void write(Context c, List<JSONObject> list) {
        JSONArray a = new JSONArray();
        for (JSONObject o : list) a.put(o);
        prefs(c).edit().putString(KEY, a.toString()).apply();
    }

    /** The automation's steps as spoken commands (saved routines expanded), keeping only those safe to run unattended. */
    static java.util.List<String> safeSteps(android.content.Context c, org.json.JSONObject a) {
        java.util.List<String> texts = new java.util.ArrayList<>(), out = new java.util.ArrayList<>();
        java.util.Map<String, java.util.List<String>> routines = Routines.all(c);
        for (String st : stepsOf(a)) {
            if (st.startsWith("routine:")) { java.util.List<String> r = routines.get(AppMatcher.norm(st.substring(8))); if (r != null) texts.addAll(r); }
            else texts.add(st);
        }
        for (String st : texts) if (VoiceCommand.automationSafe(VoiceCommand.parse(st).type)) out.add(st);
        return out;
    }

    static List<String> stepsOf(JSONObject a) {
        List<String> out = new ArrayList<>();
        JSONArray s = a.optJSONArray("steps");
        for (int i = 0; s != null && i < s.length(); i++) out.add(s.optString(i));
        return out;
    }

    /** Saves it (and its alarm for time triggers). Null when there are too many. */
    static synchronized JSONObject add(Context c, String trigger, List<String> steps) throws Exception {
        List<JSONObject> list = all(c);
        if (list.size() >= MAX) return null;
        String id = "a" + System.currentTimeMillis();
        if (trigger.startsWith("once:in:")) trigger = "once:" + (System.currentTimeMillis() + Long.parseLong(trigger.substring(8)) * 1000L);
        else if (trigger.startsWith("once:at:")) trigger = "once:" + atTime(trigger.substring(8), System.currentTimeMillis());
        JSONObject o = new JSONObject().put("id", id).put("trigger", trigger).put("steps", new JSONArray(steps)).put("createdAt", System.currentTimeMillis());
        list.add(o);
        write(c, list);
        if (trigger.startsWith("once:")) {
            AutomationStore.put(c, new JSONObject().put("id", "auto-" + id).put("text", "Automation " + describe(trigger)).put("at", Long.parseLong(trigger.substring(5)))
                    .put("repeat", "none").put("kind", KIND).put("ref", id).put("createdAt", System.currentTimeMillis()));
        }
        if (trigger.startsWith("time:")) {
            long[] next = Reminders.next(trigger.substring(5).replaceFirst("^daily", "daily"), System.currentTimeMillis());
            AutomationStore.put(c, new JSONObject().put("id", "auto-" + id).put("text", "Automation " + describe(trigger)).put("at", next[0])
                    .put("repeat", Reminders.repeatName(next[1])).put("kind", KIND).put("ref", id).put("createdAt", System.currentTimeMillis()));
        }
        return o;
    }

    static synchronized void remove(Context c, String id) {
        List<JSONObject> list = all(c);
        list.removeIf(o -> id.equals(o.optString("id")));
        write(c, list);
        AutomationStore.remove(c, "auto-" + id);
    }

    /** Gives a saved automation other steps. */
    static synchronized void steps(Context c, String id, List<String> steps) {
        List<JSONObject> list = all(c);
        try { for (JSONObject o : list) if (id.equals(o.optString("id"))) o.put("steps", new JSONArray(steps)); }
        catch (org.json.JSONException ex) { ErrorLog.ignored("Automations.steps", ex); }
        write(c, list);
    }

    static JSONObject find(Context c, String id) {
        for (JSONObject o : all(c)) if (id.equals(o.optString("id"))) return o;
        return null;
    }

    // ---------- events (called by the listening service and the alarm receiver) ----------
    private static final java.util.Map<String, Long> lastRun = new java.util.concurrent.ConcurrentHashMap<>();

    /** Runs every automation for this trigger (once a minute at most each). */
    static void onEvent(Context c, String trigger) {
        for (JSONObject a : all(c)) if (trigger.equals(a.optString("trigger"))) fire(c, a);
    }

    /** First unlock between 5 AM and noon, once a day. */
    static void onUnlock(Context c) {
        onEvent(c, "unlock");
        Calendar now = Calendar.getInstance();
        int h = now.get(Calendar.HOUR_OF_DAY);
        String today = now.get(Calendar.YEAR) + "-" + now.get(Calendar.DAY_OF_YEAR);
        if (h < 5 || h >= 12 || today.equals(prefs(c).getString("morning_done", ""))) return;
        boolean any = false;
        for (JSONObject a : all(c)) if ("unlock_morning".equals(a.optString("trigger"))) { fire(c, a); any = true; }
        if (any) prefs(c).edit().putString("morning_done", today).apply();
    }

    /** Fires once when the battery drops to the level (not while charging); re-arms 5% higher or on charging. */
    static void onBattery(Context c, int level, boolean plugged) {
        for (JSONObject a : all(c)) {
            String t = a.optString("trigger");
            if (!t.startsWith("battery_below:")) continue;
            int n = Integer.parseInt(t.substring(14));
            String armKey = "armed_" + a.optString("id");
            boolean armed = prefs(c).getBoolean(armKey, true);
            if (plugged || level >= n + 5) { if (!armed) prefs(c).edit().putBoolean(armKey, true).apply(); continue; }
            if (level <= n && armed) { prefs(c).edit().putBoolean(armKey, false).apply(); fire(c, a); }
        }
    }

    static void fire(Context c, JSONObject a) {
        String id = a.optString("id");
        long now = System.currentTimeMillis();
        Long last = lastRun.get(id);
        if (last != null && now - last < 60_000L) return;
        lastRun.put(id, now);
        boolean ran = WakeWordService.runAutomation(c, a);
        if (!ran) tapToRun(c, a);
        else if (a.optString("trigger").startsWith("once:")) remove(c, id); // done: a one-time automation is not kept
    }

    /** Hey Jarvis is off, so nothing can run by itself: one tap runs it. */
    private static void tapToRun(Context c, JSONObject a) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel("kalki_automations", "KALKI automations", NotificationManager.IMPORTANCE_DEFAULT));
        Intent run = new Intent(c, WakeWordService.class).setAction(WakeWordService.ACTION_RUN_AUTOMATION).putExtra("id", a.optString("id"));
        PendingIntent tap = PendingIntent.getForegroundService(c, a.optString("id").hashCode(), run, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String what = describeSteps(stepsOf(a));
        Notification n = new Notification.Builder(c, "kalki_automations").setSmallIcon(R.drawable.ic_jarvis).setColor(Look.EMBER_DEEP)
                .setContentTitle("KALKI automation").setContentText("Tap to " + what).setStyle(new Notification.BigTextStyle().bigText("Tap to " + what + ". Turn on Hey Jarvis and it runs by itself."))
                .setContentIntent(tap).setAutoCancel(true).build();
        try { nm.notify(a.optString("id").hashCode(), n); } catch (SecurityException ex) { ErrorLog.ignored("Automations.tapToRun", ex); }
    }
}
