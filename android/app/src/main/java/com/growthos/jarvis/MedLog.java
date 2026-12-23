package com.growthos.jarvis;

import android.content.Context;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * "I took my BP tablet" is noted with the time, and "did I take my BP tablet today" says what was noted, so a dose isn't
 * taken twice or missed. Jarvis only repeats what it was told: it never says a medicine was not taken, and gives no
 * medical advice. Kept on the phone. Plain Java (unit-tested) except {@link #answer}.
 */
final class MedLog {
    private MedLog() { }

    static final String FILE = "medicine.json";
    static final int MAX = 400;
    /** Said again within this long, the earlier time is read out too: a double dose is the thing to catch. */
    private static final long SOON_MS = 6 * 3_600_000L;

    private static final String MED = "(?:medicines?|medicene|medication|meds|tablets?|tablet's|pills?|vitamins?|syrup|insulin|capsules?|injection|inhaler|eye drops|dawai|dawa|dawaai|dawaiyan|goli|goliyan|mandu|mandulu|tabletlu)";
    /** Which one: up to three words before "tablet" ("bp", "blood pressure", "vitamin d"). A count is never a name. */
    private static final String KIND = "((?:(?!(?:all|whole|entire|extra|too|many|\\d+|two|three|four|five|six|seven|eight|nine|ten|twenty|more|friend's|wife's|husband's)\\b)[a-z0-9']+ ){0,3}" + MED + ")";
    private static final String WHEN = "(?: (?:now|just now|already|today|for today))?";
    private static final Pattern TOOK = Pattern.compile("^i(?: have|'ve)?(?: just| already)? (?:took|taken|had) (?:my|the) " + KIND + WHEN + "$"
            + "|^(?:maine |mainne )?(?:apni |apna |meri |mera )?" + KIND + " (?:kha li|kha lee|kha liya|khali|le li|le liya|kha chuka|kha chuki|le chuka|le chuki)(?: hai| hoon| hu)?$"
            + "|^(?:nenu )?(?:naa |na )?" + KIND + " (?:vesukunnanu|vesukunna|vesukunnaanu|teesukunnanu|tisukunnanu)$|^(?:log|note|mark) (?:my |the )?" + KIND + "(?: as)?(?: taken)?$");
    private static final Pattern ASK = Pattern.compile("^(?:did i|have i) (?:already )?(?:take|taken|took|have|had) (?:my|the|any) " + KIND + WHEN + "(?: yet)?$|^(?:when did i|what time did i) (?:last )?(?:take|have) (?:my|the) " + KIND + "(?: last| today)?$"
            + "|^(?:kya )?(?:maine |mainne )(?:aaj )?(?:apni |apna |meri |mera )?" + KIND + " (?:khayi|khaayi|khai|kha lee|kha li|khali|li|le li|khaya)(?: thi| hai)?(?: kya| ya nahi| ki nahi)?$"
            + "|^(?:nenu )?(?:eeroju |ee roju |ivala |ivvala )?(?:naa |na )?" + KIND + " (?:vesukunnana|vesukunnaana|vesukunnanaa|teesukunnana)$");
    private static final Pattern UNDO = Pattern.compile("^(?:delete|remove|undo|cancel) (?:the |my )?last (?:medicine|medication|tablet|pill)(?: entry| note| log)?$");
    private static final Pattern MAYBE = Pattern.compile("\\b" + MED + "\\b");

    static String[] parse(String t) {
        if (!MAYBE.matcher(t).find()) return null;
        if (UNDO.matcher(t).matches()) return LifeLog.info("med|undo|");
        boolean hindiQuestion = t.startsWith("kya ") || t.endsWith(" kya") || t.endsWith(" nahi");
        String what = hindiQuestion ? null : kind(TOOK, t);
        if (what != null) return LifeLog.info("med|took|" + what);
        what = kind(ASK, t);
        return what == null ? null : LifeLog.info("med|ask|" + what);
    }

    private static String kind(Pattern p, String t) {
        Matcher m = p.matcher(t);
        if (!m.matches()) return null;
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) return m.group(g).trim();
        return null;
    }

    /** What sets one medicine apart: "bp" for "bp tablet"; "" for plain "medicine" or "tablet". Insulin and the like name themselves. */
    static String key(String what) {
        String k = what.replaceAll("^(?:morning|evening|night|daily|afternoon) ", "").trim();
        if (k.matches("(?:insulin|syrup|inhaler|eye drops|injection|vitamins?)")) return k.replaceAll("s$", "");
        return k.replaceAll("\\b" + MED + "$", "").trim();
    }

    private static String spoken(String what) { return what.replaceAll("\\bbp\\b", "BP"); }

    /** Applies one job to the list (changed in place) and gives the words to say. Plain Java, unit-tested. */
    static String apply(JSONArray a, String payload, long now) throws JSONException {
        String[] p = payload.split("\\|", -1);
        String kind = p[0], what = p[1], key = key(what);
        if (kind.equals("undo")) {
            if (a.length() == 0) return "Boss, there's no medicine note to delete.";
            JSONObject last = a.getJSONObject(a.length() - 1);
            a.remove(a.length() - 1);
            return "Deleted the note for your " + spoken(last.getString("what")) + " at " + when(last.getLong("at"), now) + ", Boss.";
        }
        JSONObject last = null, other = null; // the newest note for this medicine; the newest note today that may be another one
        for (int i = a.length() - 1; i >= 0 && last == null; i--) {
            JSONObject o = a.getJSONObject(i);
            if (key.isEmpty() || key.equals(key(o.getString("what")))) last = o;
            else if (other == null && today(o.getLong("at"), now)) other = o;
        }
        if (kind.equals("took")) {
            String soon = last != null && now - last.getLong("at") < SOON_MS && now >= last.getLong("at") ? " You also told me about your " + spoken(last.getString("what")) + " at " + when(last.getLong("at"), now) + "." : "";
            a.put(new JSONObject().put("at", now).put("what", what));
            while (a.length() > MAX) a.remove(0);
            return "Noted, Boss. Your " + spoken(what) + " at " + clock(now) + "." + soon;
        }
        if (last != null && today(last.getLong("at"), now)) return "Yes Boss, you told me you took your " + spoken(last.getString("what")) + " at " + when(last.getLong("at"), now) + ".";
        StringBuilder b = new StringBuilder("Boss, you haven't told me about your ").append(spoken(what)).append(" today, so I can't be sure.");
        if (last != null) b.append(" The last time you told me was ").append(when(last.getLong("at"), now)).append(".");
        if (other != null) b.append(" You did tell me about your ").append(spoken(other.getString("what"))).append(" at ").append(clock(other.getLong("at"))).append(".");
        return b.toString();
    }

    private static boolean today(long at, long now) { return WaterLog.day(at).equals(WaterLog.day(now)); }

    private static String clock(long at) { return new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date(at)); }

    /** "9:05 AM today", "9:05 PM yesterday", "9:05 AM on 5 March". */
    static String when(long at, long now) {
        Calendar y = Calendar.getInstance();
        y.setTimeInMillis(now);
        y.add(Calendar.DAY_OF_YEAR, -1);
        String day = today(at, now) ? " today" : WaterLog.day(at).equals(WaterLog.day(y.getTimeInMillis())) ? " yesterday" : " on " + new SimpleDateFormat("d MMMM", Locale.ENGLISH).format(new Date(at));
        return clock(at) + day;
    }

    static synchronized String answer(Context c, String payload, long now) throws IOException, JSONException {
        JSONArray a = LifeLog.load(c, FILE);
        String before = a.toString(), words = apply(a, payload, now);
        if (!a.toString().equals(before)) LifeLog.save(c, FILE, a);
        return words;
    }
}
