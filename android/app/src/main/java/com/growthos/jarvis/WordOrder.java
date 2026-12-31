package com.growthos.jarvis;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hindi and Telugu put the words of a sentence in any order: "weather batao hyderabad ka", "alarm band karo subah 6 baje ka",
 * "kaato call", "message pampu ravi ki nenu vastunna ani", "varsham padutunda repu". The rules know the usual order, the verb
 * at the end; a sentence nothing understood is said again that way and read once more. Plain Java (WordOrderTest).
 */
final class WordOrder {
    private WordOrder() { }

    private static final String HINDI = "(?:karo|kar\\s*do|kar\\s+dena|kijiye|lagao|laga\\s*do|lagana|jalao|jala\\s*do|bujhao|bujha\\s*do|badhao|badha\\s*do|ghatao|ghata\\s*do|kholo|khol\\s*do|chalao|chala\\s*do|bajao|baja\\s*do|bhejo|bhej\\s*do|bhejna|batao|bata\\s*do|bataiye|bolo|bol\\s*do"
            + "|sunao|suna\\s*do|dikhao|dikha\\s*do|padho|padh\\s*do|kheencho|khicho|kheech\\s*do|hatao|hata\\s*do|likho|likh\\s*do|daalo|dalo|daal\\s*do|dal\\s*do|khelo|jao|kaato|kaat\\s*do|uthao|utha\\s*lo|roko|rok\\s*do|dhundho|dhundo|dhoondho|dhoondo|dilao|dila\\s*do|dilana|le\\s+chalo)";
    private static final String TELUGU = "(?:chey|cheyyi|cheyi|cheyyandi|cheyandi|cheyyava|pettu|pettandi|penchu|penchandi|tagginchu|thagginchu|aapu|aapeyi|aapeyyi|aapandi|teruvu|tervu|cheppu|cheppandi|pampu|pampandi|pampinchu|chaduvu|chadvu|chadivi\\s+vinipinchu|vinipinchu|chupinchu|choopinchu|teeseyi|teesey|teeseyyi"
            + "|teesuko|teeyi|vellu|vellali|ettu|ivvu|ivvandi|vetuku|vethuku|lekkinchu|raasuko|rasuko|raayi)";
    /** English words said with "karo" or "chey". */
    private static final String LIGHT = "(?:(?:video\\s+call|whatsapp\\s+call|on|off|open|close|call|play|search|add|delete|remove|cancel|set|share|send|like|subscribe|unsubscribe|follow|comment|mute|unmute|stop|pause|start|reply|translate|calculate|scroll|zoom|lock|record|save|download|remind|band|bandh|bund|chalu|kam|jawab|yaad|gurth?u|skip|forward)\\s+)";
    private static final String VERB = "(?:" + LIGHT + "?(?:" + HINDI + "|" + TELUGU + "))";
    /** A question's verb: "mausam kaisa hai mumbai mein", "gold rate entha undi ee roju". */
    private static final String ASKS = "(?:kais[aie]\\s+(?:hai|rahega|hoga)|kya\\s+hai|kitn[aie]\\s+(?:hai|hain|hua)|kitne\\s+baje\\s+(?:hai|hain)|kab\\s+(?:hai|hoga)|hogi\\s+kya|hoga\\s+kya|hogi|hoga|padegi|ela\\s+undi|ela\\s+untundi|entha\\s+undi|entha\\s+ayindi|entha|enti|eppudu|padutunda|padthunda|paduthunda|vastunda|undaa?|unnaya)";
    private static final Pattern FIRST = Pattern.compile("^(" + VERB + ")\\s+(.+)$"), LAST = Pattern.compile("^(.+?)\\s+(" + VERB + "|" + ASKS + ")\\s+(.+)$"), ENDS = Pattern.compile("(?:^|.*\\s)(?:" + HINDI + "|" + TELUGU + ")$");
    /** "ravi ko ki main late hoon", "ravi ki nenu vastunna ani": who, then the words for them. */
    private static final Pattern WHO = Pattern.compile("^([a-z]{2,}(?:\\s(?!ko\\b|ki\\b|ku\\b)[a-z]{2,})?)\\s+(ko|ki|ku)\\s+(?:(?:ki|ke)\\s+)?(.+?)(\\s+ani)?$");
    private static final Pattern TELLS = Pattern.compile("^(?:bolo|bol\\s*do|batao|bata\\s*do|cheppu|cheppandi|pampu|pampandi|bhejo|bhej\\s*do|" + "(?:send|message)\\s+(?:karo|kar\\s*do|chey|cheyyi|cheyi))$"), IN_TELUGU = Pattern.compile("^(?:.*\\s)?" + TELUGU + "$");
    /** Words that belong in front of everything: "alarm lagao 6 baje ka roz". */
    private static final Pattern OFTEN = Pattern.compile("^(.+)\\s+(roz|rozana|daily|har\\s+din|roju|prathi\\s+roju|everyday|every\\s+day|kal|repu|aaj|ee\\s+roju|ivala)$");

    /** Read as something, but with a verb where a name or a place belongs ("news" about "sunao", a video call to "karo ravi"). */
    private static final Pattern VERB_NAME = Pattern.compile("^(?:play\\s+|(?:.*\\s)?(?:" + HINDI + "|" + TELUGU + ")(?:\\s.*)?$).*"), TO_ME = Pattern.compile("(?:^|\\s)(?:mujhe|mujhko|muje|mere\\s+(?:liye|ko)|naa?ku|na\\s?ku|naa?\\s+kosam|naa?\\s+koraku|hume|hamein|maaku|zara|jara|phir\\s+se|fir\\s+se|dobara|dubara|malli|inkosari)(?=\\s|$)");
    private static final String APPS = "(?:youtube|yt|google|spotify|instagram|amazon|flipkart|play\\s*store|maps|chrome|jiosaavn|gaana|netflix|hotstar)", IN = "(?:pe|par|mein|me|lo)";
    private static final Pattern APP_LEFT = Pattern.compile("^" + APPS + "\\s+" + IN + "\\s+.+|.+\\s" + APPS + "\\s+" + IN + "$");

    /** Is a verb of the sentence sitting where the name, the place or the search words belong? */
    static boolean wrong(String t, VoiceCommand c) {
        if (c == null || c.target == null) return false;
        switch (c.type) {
            case NEWS: case NAVIGATE: case WHATSAPP_CALL: case CALL: case WEATHER: case WORLD_TIME: case EMAIL: return VERB_NAME.matcher(c.target).matches();
            case OPEN_CHAT: return c.target.matches("mer[aie]|naa?|my") && c.message.isEmpty();
            case SEARCH: return c.message != null && (APP_LEFT.matcher(c.message).matches() || TO_ME.matcher(c.message).lookingAt());
            case SEND_MESSAGE: return c.target.matches("gantala|nimishala|\\d+|ke|ka|vi|lo|pe|mein");
            case REPLY: return FIRST.matcher(t).matches() && c.message != null && WHO.matcher(c.message).matches();
            default: return false;
        }
    }

    private static final ThreadLocal<Boolean> BUSY = ThreadLocal.withInitial(() -> false);

    /** The command, once the words stand in the usual order; null when they do already or it helps nothing. read = how a sentence is read. */
    static VoiceCommand read(String t, Function<String, VoiceCommand> read) {
        if (BUSY.get()) return null;
        Set<String> orders = orders(t);
        if (orders.isEmpty()) return null;
        BUSY.set(true);
        try {
            VoiceCommand maybe = null;
            for (String s : orders) {
                VoiceCommand v = read.apply(s);
                if (v == null || v.type == VoiceCommand.Type.UNKNOWN || v.type == VoiceCommand.Type.CANCEL || Reword13.wrongName(v) || wrong(s, v)) continue;
                if (v.type == VoiceCommand.Type.TYPE) continue; // "essay likho cow par": nobody wants "cow par essay" typed
                if (v.type == VoiceCommand.Type.SEND_MESSAGE && (v.target.isEmpty() || Reword12.nobody(v.target) || !SENDS.matcher(t).find())) continue; // "capital batao france ki"
                // "believer chalao" may be an app nobody has: a sure reading goes first
                if (!v.loose && v.type != VoiceCommand.Type.OPEN_APP) return v;
                if (maybe == null) maybe = v;
            }
            return maybe;
        } finally {
            BUSY.set(false);
        }
    }

    /** A message is only read out of a sentence that sends or tells one. */
    private static final Pattern SENDS = Pattern.compile("\\b(?:bhej\\w*|pampu|pampandi|pampinchu|send|message|msg|text|whatsapp|bolo|bol|cheppu|cheppandi|reply|jawab|ko\\s+(?:batao|bata))\\b");
    /** Verbs that only ask to be told: "cheppu time entha" is "time entha". */
    private static final Pattern TELL_LAST = Pattern.compile("^(.+\\s(?:hai|hain|undi|unnayi|entha|enti|ayindi|hua|kya|kaun|evaru))\\s+(?:batao|bata\\s*do|bataiye|bolo|cheppu|cheppandi|chudu|dekho)$");
    /** "vellali ani undi naaku goa ki": a wish, not a job. */
    private static final Pattern NOT_NOW = Pattern.compile("\\bvellali\\b.*\\b(?:ani|undi|undu|anukuntunna)\\b");
    private static final Pattern TELL_ME = Pattern.compile("^(?:batao|bata\\s*do|bataiye|bolo|cheppu|cheppandi|chudu|dekho)$");
    /** "sid sriram vi", "whatsapp ke", "selfie wala": whose or which; "hyderabad lo", "10 minute ke liye": where, how long. */
    private static final Pattern WHOSE = Pattern.compile("^(.+)\\s+(?:di|vi|yokka|wala|wali|wale)$"), OF = Pattern.compile("^.+\\s(?:ka|ki|ke|di|vi|yokka|wala|wali|wale)$");
    private static final Pattern PLACE_LAST = Pattern.compile("^(.+?)\\s+((?:\\S+\\s+)??\\S+\\s+(?:lo|mein|me|ka|ki|ke|di|vi|pe|par|ko|ku|wala|wali|wale|kosam|ke\\s+liye))$");

    /** The same words with the verb at the end, the likeliest first. */
    static Set<String> orders(String t) {
        Set<String> out = new LinkedHashSet<>();
        if (t.indexOf(' ') < 0 || t.length() > 160) return out;
        String said = t, me = VoicePatterns.oneSpace(TO_ME.matcher(t).replaceAll("")).trim(); // "mere liye alarm lagao 6 baje ka"
        if (!me.equals(t) && me.indexOf(' ') > 0) { out.add(me); t = me; }
        Matcher m = TELL_LAST.matcher(t);
        if (m.matches()) out.add(m.group(1)); // "kitne baje hain batao"
        if (NOT_NOW.matcher(t).find()) { out.remove(said); return out; }
        m = FIRST.matcher(t);
        if (m.matches()) {
            String verb = m.group(1), rest = m.group(2);
            Matcher who = WHO.matcher(rest);
            if (who.matches() && TELLS.matcher(verb).matches()) out.add(who.group(1) + " " + who.group(2) + " " + (IN_TELUGU.matcher(verb).matches() ? who.group(3) + " ani " + verb : verb + " ki " + who.group(3)));
            add(out, rest, verb);
            Matcher last = PLACE_LAST.matcher(rest);
            if (last.matches()) front(out, last.group(1), last.group(2), verb);
            if (TELL_ME.matcher(verb).matches()) out.add(rest);
        }
        if ((m = LAST.matcher(t)).matches()) {
            String head = m.group(1), verb = m.group(2), tail = m.group(3);
            Matcher often = OFTEN.matcher(tail);
            if (often.matches()) add(out, often.group(2) + " " + often.group(1) + " " + head, verb);
            if (!ENDS.matcher(head).matches() && !ENDS.matcher(tail).matches()) {
                front(out, head, tail, verb);
                if (!OF.matcher(tail).matches()) add(out, head + " " + tail, verb); // "volume karo 50 percent"
            }
        }
        out.remove(said);
        return out;
    }

    /** "sid sriram vi" goes in front as "sid sriram", else as it is. */
    private static void front(Set<String> out, String head, String tail, String verb) {
        Matcher whose = WHOSE.matcher(tail);
        if (whose.matches()) add(out, whose.group(1) + " " + head, verb);
        add(out, tail + " " + head, verb);
    }

    private static void add(Set<String> out, String words, String verb) {
        if (!ENDS.matcher(words).matches()) out.add(words + " " + verb);
    }
}
