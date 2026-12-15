package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Small offline answers the command list missed, used by {@link Everyday#parse} (answered in {@link EverydayJobs}):
 * <ul>
 * <li>the time in Hindi/Telugu: "abhi kitne baje hain", "kitne baj gaye", "ippudu enni gantalu", "enni gantalu ayyindi";</li>
 * <li>today's day/date: "ivvala e vaaram", "eeroju e roju", "aaj din kya hai", "aaj kitni tarikh hai", "ivvala thedi enti";</li>
 * <li>"say that slower" / "phir se dheere bolo" / "malli nemmadiga cheppu": Jarvis's own voice slows down (kept in
 * Jarvis's own settings, like "speak slower") and the last answer is said again; "say that faster" the same way.</li>
 * </ul>
 * Whole sentences only, so nothing that already worked changes meaning. Calls, texts and pays nothing.
 */
final class Talk12 {
    private Talk12() { }

    static final String PREFIX = "talk12:";
    static final float MIN_RATE = 0.6f, MAX_RATE = 2.0f, STEP = 0.2f;

    private static final String END = "(?:\\s+(?:please|pls|boss|jarvis|kalki|ji|yaar|bhai|andi|ra|cheppu|cheppandi|batao|bataiye|bolo))*";
    private static final Pattern TIME = Pattern.compile("^(?:"
            + "(?:abhi|ab|is waqt|abhi abhi)\\s+(?:kitne|kitna)\\s+(?:baje|baj)\\s+(?:hain|hai|he|hue|huye|gaye|gaye hain|rahe hain)"
            + "|(?:abhi\\s+)?(?:kitne|kitna)\\s+baj\\s+(?:gaye|gaye hain|gaya|gaya hai|rahe hain|raha hai)"
            + "|(?:ippudu|ipudu|ippudu time)?\\s*(?:enni|enniki|yenni)\\s+(?:gantalu|gantalaindi|gantalu ayyindi|gantalu ayindi|gantalu avutundi|gantalu aindi)(?:\\s+(?:ayyindi|ayindi|aindi|avutundi))?"
            + ")" + END + "$");
    private static final Pattern DATE = Pattern.compile("^(?:"
            + "(?:ivvala|ivala|iyyala|eeroju|ee roju|eroju|ee rooju|nedu)\\s+(?:e|ye|emi|yemi|edi|enti|em|ey)\\s+(?:vaaram|varam|vaaramu|roju|day)(?:\\s+(?:undi|ayindi|ayyindi))?"
            + "|(?:ivvala|ivala|iyyala|eeroju|ee roju)\\s+(?:thedi|tedi|teedi|theedi|thedee)\\s+(?:enti|entha|enta|emi|yemi|entidi)"
            + "|(?:aaj|aj)\\s+(?:din|vaar|waar)\\s+(?:kya|kaun sa|kaunsa|konsa)\\s+hai"
            + "|(?:aaj|aj)\\s+(?:kitni|kitne|kaunsi|konsi)\\s+(?:tarikh|tareekh|tarik|taarikh|date)\\s+(?:hai|he)"
            + ")" + END + "$");
    private static final Pattern AGAIN_SLOWER = Pattern.compile("^(?:can you\\s+|could you\\s+|please\\s+)?(?:"
            + "(?:say|tell me|read)\\s+(?:that|it|this)(?:\\s+again)?\\s+(?:a\\s+(?:bit|little)\\s+|bit\\s+|little\\s+|more\\s+)?(?:slower|slowly|more slowly)"
            + "|repeat(?:\\s+(?:that|it))?\\s+(?:a\\s+(?:bit|little)\\s+)?(?:slower|slowly|more slowly)"
            + "|(?:phir se|phirse|fir se|firse|dobara|ek baar aur|ek baar phir)\\s+(?:thoda\\s+)?(?:dheere|dhire|aaram se)(?:\\s+se)?\\s+(?:bolo|bol|boliye|batao)"
            + "|(?:thoda\\s+)?(?:dheere|dhire)(?:\\s+se)?\\s+(?:phir se|phirse|fir se|dobara)\\s+(?:bolo|bol|boliye|batao)"
            + "|(?:malli|inkosari|inko sari|inkokasari)\\s+(?:konchem\\s+)?(?:nemmadiga|nidanamga|slow ga|slowga)\\s+(?:cheppu|cheppandi|chadivi vinipinchu)"
            + "|(?:konchem\\s+)?(?:nemmadiga|nidanamga|slow ga|slowga)\\s+(?:malli|inkosari|inko sari)\\s+(?:cheppu|cheppandi)"
            + ")" + END + "$");
    private static final Pattern AGAIN_FASTER = Pattern.compile("^(?:can you\\s+|could you\\s+|please\\s+)?(?:"
            + "(?:say|tell me|read)\\s+(?:that|it|this)\\s+again\\s+(?:a\\s+(?:bit|little)\\s+)?(?:faster|quickly|quicker)"
            + "|(?:say|tell me|read)\\s+that\\s+(?:a\\s+(?:bit|little)\\s+)?(?:faster|quickly|quicker)"
            + "|repeat(?:\\s+(?:that|it))?\\s+(?:a\\s+(?:bit|little)\\s+)?(?:faster|quickly|quicker)"
            + "|(?:phir se|phirse|fir se|dobara)\\s+(?:thoda\\s+)?(?:jaldi|tez)(?:\\s+se)?\\s+(?:bolo|bol|boliye)"
            + "|(?:malli|inkosari|inko sari)\\s+(?:konchem\\s+)?(?:tondaraga|twaraga|fast ga|fastga)\\s+(?:cheppu|cheppandi)"
            + ")" + END + "$");

    /** {type, target, message} for {@link Everyday#parse}, or null. */
    static String[] parse(String text) {
        if (text == null) return null;
        String t = text.toLowerCase(Locale.ROOT).replaceAll("[.!?,।]+", " ").replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return null;
        if (TIME.matcher(t).matches()) return new String[]{"TIME", "", ""};
        if (DATE.matcher(t).matches()) return new String[]{"DATE", "", ""};
        if (AGAIN_SLOWER.matcher(t).matches()) return new String[]{"INFO", PREFIX + "again:slower", ""};
        if (AGAIN_FASTER.matcher(t).matches()) return new String[]{"INFO", PREFIX + "again:faster", ""};
        return null;
    }

    /** The new speech rate after "slower"/"faster" from the current one, kept in the same bounds as "speak slower". */
    static float nextRate(float now, boolean slower) {
        float r = Float.isNaN(now) || now <= 0 ? 1.0f : now;
        float next = slower ? r - STEP : r + STEP;
        return Math.round(Math.max(MIN_RATE, Math.min(MAX_RATE, next)) * 10f) / 10f;
    }

    /** What Jarvis says: the last answer again, or a short line when there is nothing to repeat. */
    static String reply(String lastSpoken, boolean slower, boolean atLimit) {
        if (lastSpoken == null || lastSpoken.trim().isEmpty()) {
            return atLimit ? (slower ? "This is my slowest, Boss." : "This is my fastest, Boss.")
                    : (slower ? "Okay Boss, I'll speak slower." : "Okay Boss, I'll speak faster.");
        }
        return lastSpoken;
    }

    /** Runs a "talk12:" answer; false when the target is not one. */
    static boolean run(WakeWordService s, String heard, VoiceCommand c, Runnable done) {
        if (c == null || c.target == null || !c.target.startsWith(PREFIX)) return false;
        boolean slower = c.target.endsWith(":slower");
        float now = WakeWordService.prefs(s).getFloat(WakeWordService.KEY_RATE, 1.0f);
        float r = nextRate(now, slower);
        WakeWordService.prefs(s).edit().putFloat(WakeWordService.KEY_RATE, r).apply();
        s.remember(heard, "speech rate " + r + ", said again");
        s.say(reply(s.lastSpoken, slower, r == now), done);
        return true;
    }
}
