package com.growthos.jarvis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Jobs tied to a place, as words only: "remind me to call mom when I reach home", "every time I leave office remind me to
 * lock the drawer", "this is home", "save office as cyber towers hyderabad", "which places do you know", "forget the gym
 * location", and the same in Hindi-English and Telugu-English. The command is INFO "moto14:place" with one of these payloads:
 * <ul><li>add|in or out|once or every|PLACE|TASK: a reminder on arriving (in) or leaving (out)
 * <li>do|in or out|once or every|PLACE|ACTION: "when I reach home turn on wifi", something Jarvis can't do by itself there
 * <li>save|PLACE: the owner stands there now <li>saveat|PLACE|ADDRESS <li>list <li>forget|PLACE</ul>
 * A person, a time or a state ("when I reach him", "when I get up", "when I'm free") is no place: null, and the sentence goes
 * on as if this class wasn't there. Plain Java, unit-tested.
 */
final class PlaceReminder {
    private PlaceReminder() { }

    static final String TARGET = "moto14:place";

    // ---------- places ----------
    /** Kinds of places with no name of their own. Only these are believed after a bare "this is ...". */
    private static final String KIND = "(?:home|house|ghar|illu|inti|office|daftar|workplace|work place|shop|shap|dukaa?n|(?:medical|grocery|barber|sweet|kirana|vegetable|book|tea|coffee|mobile|flower|fruit|ration|cloth|clothes|meat|chicken|hardware|stationery|general|departmental)\\s+(?:shop|store)"
            + "|store|(?:super|hyper|mini)\\s?market|(?:vegetable\\s+|fish\\s+)?market|bazaa?r|mall|shopping mall|gym|school|badi|college|university|campus|hostel|pg|hospital|aspatal|clinic|pharmacy"
            + "|(?:(?:metro|railway|train|bus|police|petrol|gas|fire|charging)\\s+)?station|bus\\s+(?:stop|stand|depot)|airport|petrol\\s+(?:pump|bunk)|temple|mandir|gudi|church|mosque|masjid|gurudwara|dargah"
            + "|bank|atm|post office|hotel|restaurant|cafe|canteen|bakery|dairy|park|play\\s?ground|stadium|library|theat(?:er|re)|cinema(?:\\s+hall)?|parlou?r|beauty parlou?r|salon|saloon|garage|parking(?:\\s+lot)?|factory|warehouse|farm|farmhouse|village|flat|apartment|room|lab|swimming pool|pool|tuition|coaching cent(?:er|re))";
    private static final Pattern KIND_ONLY = Pattern.compile(KIND), KIND_LAST = Pattern.compile("(?:[a-z0-9'.]+\\s+){0,3}" + KIND);
    /** "ravi's house", "apollo pharmacy", "ameerpet metro station": a name of one or two words, then the kind. */
    private static final Pattern NAMED_KIND = Pattern.compile("(?:[a-z][a-z'.]*\\s+){0,2}" + KIND), OF_SOMEONE = Pattern.compile("[a-z]+(?:'s|s')\\s+[a-z]+(?:\\s+[a-z]+)?");
    /** Not a name in front of a kind: "this is a good hotel", "this is not my home", "this is the best restaurant". */
    private static final Set<String> NOT_A_NAME = set("a an not no the my just only like also from for what where which how why about best good nice great bad worst big small huge new old favourite favorite same wrong right"
            + " beautiful closed open nearest near last next first second third another any some one your his her their its called really very too so such in at on of is was no real bahut accha acchi achha achhi bura sabse manchi chala chaala pedda chinna bada badi chhota naya purana ek oka kya kaadu mast perfect lovely awesome clean dirty cheap costly famous busy");
    /** Never part of a place. */
    private static final Set<String> NEVER = set("there it him her them this that these those here you me us i we he she they everyone someone anyone everybody somebody nobody up free and or then when if because but with to at is are was were will would should can"
            + " what who how why where remind saying tell reply it's i'm i'll am pm o'clock tomorrow today tonight yesterday followers subscribers likes views percent ko bolo cheppu se ke ka ki ne evari evaru kaun kaunsa kaunsi kiska baje gantalaku nenu main mujhe naaku naku call karo message again");
    /** Something one reaches, gets to, leaves or is at that is no place on a map. It may still start a place's name ("bus stop", "car wash shop"). */
    private static final Set<String> NO_PLACE = set("time bed sleep down out outside inside upstairs downstairs messages calls salary money paid points km kilometers years age level goal goals target limit end top bottom peak conclusion agreement decision chance mood hungry tired"
            + " sick ready done late early busy alone bored sad happy angry thirsty sleepy on off open behind minute minutes hour hours day days week weeks month months morning evening afternoon night noon midnight monday tuesday wednesday thursday friday saturday sunday"
            + " mom mum mummy maa amma ma dad daddy nanna papa mother father wife husband brother sister son daughter boss friend friends doctor sir madam uncle aunty bhai akka anna lunch dinner breakfast meeting interview exam class work"
            + " car bus train bike cab auto taxi lift phone key keys wallet bag job table desk chair bathroom washroom toilet kitchen bedroom hall destination place location spot somewhere anywhere peace risk war ease rest fault know see meet do buy eat drink"
            + " watch play talk speak read write stove gas light lights fan tv power password otp number page chapter step zero half full stage part signal traffic laptop computer pc screen system file");
    private static final Set<String> KIN = set("mom mum mummy maa amma dad daddy nanna papa mother father wife husband brother sister son daughter boss friend doctor uncle aunty bhai akka anna");

    private static Set<String> set(String w) { return new HashSet<>(Arrays.asList(w.split(" "))); }

    private static final Pattern LEAD = Pattern.compile("^(?:(?:the|my|a|an|our|mera|mere|meri|apne|apna|apni|hamare|hamara|maa|ma|naa|na|mana)\\s+)+");
    private static final Pattern DAY_LEAD = Pattern.compile("^(?:(?:kal|aaj|repu|ivala|ee\\s?roju|subah|shaam|sham|raat|sayantram|saayantram|ratri|udayam)(?:\\s+ko)?\\s+)+");
    private static final Pattern DAY_TAIL = Pattern.compile("(?:\\s+(?:today|tonight|tomorrow|now|safely|next|next time|this (?:evening|morning|afternoon|week)|in the (?:evening|morning|afternoon|night)|from .+|for (?:lunch|dinner|work|home|office)))+$");
    private static final Pattern CLOCK_TAIL = Pattern.compile("\\s+(?:at|by|around|before|after|in)\\s+(?:about\\s+)?\\d.*$");
    private static final Pattern HOME = Pattern.compile("(?:home|house|own house|home place|ghar|illu|inti|inti ?ki|intiki|back home)");
    private static final Pattern WORK = Pattern.compile("(?:office|work|workplace|work place|work spot|daftar|office ?ki)");
    private static final Pattern THEIR_HOME = Pattern.compile("([a-z]+)\\s+(?:(?:ka|ke|ki)\\s+ghar|(?:(?:vaa?ll?a|vaa?la|gaari|gari)\\s+)?(?:inti|illu))");
    private static final String[][] SAME = {{"dukaan", "shop"}, {"dukan", "shop"}, {"shap", "shop"}, {"mandir", "temple"}, {"gudi", "temple"}, {"aspatal", "hospital"}, {"masjid", "mosque"}, {"badi", "school"}, {"bazar", "bazaar"}};

    /** The place's name as it is kept ("my house" is "home", "the medical shop" is "medical shop"), or null when it is no place. */
    static String place(String said) {
        if (said == null) return null;
        String p = LEAD.matcher(DAY_TAIL.matcher(DAY_LEAD.matcher(said.trim()).replaceFirst("")).replaceFirst("")).replaceFirst("").trim();
        if (HOME.matcher(p).matches()) return "home";
        if (WORK.matcher(p).matches()) return "office";
        Matcher m = THEIR_HOME.matcher(p);
        if (m.matches()) return NEVER.contains(m.group(1)) || NO_PLACE.contains(m.group(1)) && !KIN.contains(m.group(1)) ? null : m.group(1) + "'s house";
        for (String[] s : SAME) if (p.equals(s[0])) return s[1];
        if (p.length() < 2 || p.length() > 50) return null;
        String[] w = p.split(" ");
        if (w.length > 6) return null;
        boolean letters = false, kind = KIND_LAST.matcher(p).matches();
        for (String x : w) {
            if (NEVER.contains(x) || !kind && NO_PLACE.contains(x)) return null;
            if (x.length() > 1 && Character.isLetter(x.charAt(0))) letters = true;
        }
        if (!letters || !kind && Character.isDigit(p.charAt(0)) && !STREET.matcher(p).find()) return null; // "100 followers", "50 km"
        return p;
    }

    /** A kind of place ("medical shop"), or one with a name in front ("ravi's house", "apollo pharmacy"). */
    private static String kindOf(String said) {
        if (said == null) return null;
        String p = LEAD.matcher(said.trim()).replaceFirst("");
        if (!KIND_ONLY.matcher(p).matches()) {
            if (!NAMED_KIND.matcher(p).matches() && !p.endsWith("'s place")) return null;
            String[] w = p.split(" ");
            for (int i = 0; i < w.length - 1; i++) if (NOT_A_NAME.contains(w[i])) return null;
        }
        return place(p);
    }

    /** With "the" where people say it: "home", "office", "ravi's house", "ameerpet metro station", but "the shop", "the medical shop". */
    static String the(String place) {
        if (place == null || place.isEmpty()) return "";
        return !place.equals("home") && !place.equals("office") && KIND_ONLY.matcher(place).matches() ? "the " + place : place;
    }

    /** What Jarvis says to "when I reach home turn on wifi". */
    static String words(String place, String action) {
        return "Boss, when you reach " + the(place) + " I can remind you, but I can't do things by myself there yet. Say: remind me to " + action + " when I reach " + the(place) + ".";
    }

    // ---------- "when I reach ..." ----------
    private static final String EVERY = "(?:(?:every|each|any)\\s*(?:single\\s+)?time(?:\\s+(?:that|when))?|when\\s?ever|always\\s+(?:when|after|once)|(?:every\\s?(?:day|morning|evening|afternoon|night)|daily)\\s+(?:when|after|once|as soon as))";
    private static final String WHEN = "(" + EVERY + "|(?:the\\s+|on the\\s+)?next time(?:\\s+(?:that|when))?|as soon as|the\\s+(?:moment|minute)|immediately after|right after|when|once|(?:on|upon|after|if|in case|while)(?=\\s+(?:i|we|i'm|im|i've|we're|[a-z]+ing)\\b))\\s+"
            + "(?:(?:i|we)\\s+(?:(?:have|am|are|will|finally|just)\\s+)*|(?:i'm|im|i've|we're|we've)\\s+(?:just\\s+)?)?";
    private static final String OUT = "(?:leave|left|leaving|exit|exiting|(?:go|going|get|getting|come|coming|step|stepping|move|moving|walk|walking)?\\s*out\\s+of|start(?:ing)?\\s+from|set out from)\\s+(?:from\\s+)?";
    private static final String IN = "(?:(?:reach|reached|reaching|visit|visiting|enter|entering|pass by|passing by|pass|passing|near|nearing|at|in|inside|around|close to|near to|next to|back\\s+(?:at|in|to))\\s+(?:back\\s+|near\\s+)?"
            + "|(?:get|got|getting|go|going|come|came|coming|return|returning|returned|reach|walk|drive|arrive|arrived|arriving|be)\\s+(?:back\\s+)?(?:to|at|in|near|into)\\s+"
            + "|(?:(?:get|got|getting|go|going|come|came|coming|return|returning|returned|arrive|arrived|arriving|reach|be|am)\\s+)?(?:back\\s+)?(?=home\\b))";
    private static final String PLACE = "([a-z0-9][a-z0-9'.: ]{1,60}?)";
    private static final String THERE = WHEN + "(" + OUT + "|" + IN + ")" + PLACE;
    private static final String REMIND = "(?:(?:always\\s+|also\\s+)?remind\\s+(?:me|us)(?:\\s+(?:always|again))?|(?:set|add|create|make|put|keep|give me)\\s+(?:me\\s+)?(?:an?\\s+)?reminder(?:\\s+for\\s+me)?|don't\\s+let\\s+me\\s+forget|(?:tell|notify|alert|ask)\\s+me(?=\\s+(?:to|when|once|as soon|every|each)\\b))";
    private static final String TO = "(?:to|about|that|of|for)\\s+";
    /** "remind me to call ravi when i reach home". */
    private static final Pattern TASK_FIRST = Pattern.compile("^(" + REMIND + ")\\s+(?:" + TO + ")?(.+?)\\s+" + THERE + "$");
    /** "remind me when i reach office to send the report". */
    private static final Pattern PLACE_FIRST = Pattern.compile("^(" + REMIND + ")\\s+" + THERE + "\\s+" + TO + "(.+)$");
    /** "remind me when i get home call mom": only after a known kind of place. */
    private static final Pattern PLACE_THEN = Pattern.compile("^(" + REMIND + ")\\s+" + THERE + "\\s+((?:call|message|text|tell|ask|send|buy|take|bring|get|pick|pay|check|charge|drink|eat|turn|switch|wash|clean|water|feed|lock|close|open)\\s.+)$");
    /** "when i get home remind me to call mom". */
    private static final Pattern WHEN_FIRST = Pattern.compile("^" + THERE + "\\s+(?:then\\s+|please\\s+|you\\s+)?(" + REMIND + ")\\s+(?:" + TO + ")?(.+)$");
    private static final String VERB = "(?:turn|switch|set|play|open|start|put|silence|mute|unmute|close|stop|increase|decrease|lower|raise|reduce|enable|disable|lock|connect)";
    private static final String TALK = "(?:call|ring|phone|message|msg|text|tell|e-?mail|sms|whatsapp)";
    /** "when i reach home turn on wifi", "when i reach home call ravi". */
    private static final Pattern WHEN_DO = Pattern.compile("^" + THERE + "\\s+(?:then\\s+|please\\s+|can you\\s+|automatically\\s+)?((?:" + VERB + "|" + TALK + "|send)\\b.{2,60})$");
    /** "turn on wifi when i reach home", "message ravi when i reach office", "call ravi when i reach home". */
    private static final Pattern DO_WHEN = Pattern.compile("^((?:" + VERB + "|" + TALK + "|send)\\s.{1,70}?)\\s+" + THERE + "$");
    private static final Pattern SEND_TO = Pattern.compile("^send\\s+(?:an?\\s+)?(?:whatsapp\\s+)?(?:message|msg|text|sms)\\s+to\\s+|^(?:msg|text|sms|whatsapp)\\s+(?=\\S)");
    /** A second job in the same sentence: each is read by itself. */
    private static final Pattern TWO = Pattern.compile("\\b(?:and|then|also)\\s+(?:then\\s+)?(?:" + VERB + "|" + TALK + "|send|remind|search|take|read|show|go)\\b");
    /** "message ravi i will call when i reach home": the place is part of what Ravi is told. */
    private static final Pattern TOLD = Pattern.compile("^(?:tell|message|msg|text|sms|whatsapp|e-?mail|send)\\b.*\\b(?:will|i'll|we'll|shall|can|could|gonna|going to|let's|would|should)\\b.*");
    private static final Pattern NOT_WHO = Pattern.compile("^(?:" + TALK + "|send)\\s+(?:me|us|it|this|that)(?:\\s.*)?$");
    private static final Pattern QUESTION_END = Pattern.compile("(?:^|.*\\s)(?:check|see|ask|know|verify|confirm|find out|remember|tell)$");
    private static final Pattern TASK_TIME = Pattern.compile("^(?:every\\s?day|daily|always)\\s+(?:to\\s+)?");
    /** "remind me at 6 to call mom when i reach home", "remind me tomorrow to ...": a reminder at that time, as before. */
    private static final Pattern DATED = Pattern.compile("^(?:at|by|around|in|after)\\s+(?:about\\s+)?\\d.*|^(?:today|tomorrow|tonight|(?:this|tomorrow|next)\\s+[a-z]+)\\s+(?:at\\s.*|to\\s.*)");
    private static final Pattern I_MUST = Pattern.compile("^(?:i|we)\\s+(?:have to|need to|should|must|want to|got to|gotta)\\s+");
    private static final Pattern EACH = Pattern.compile("^(?:" + EVERY + ")$"), DAILY = Pattern.compile("\\b(?:always|every\\s?day|daily)\\b");
    /** Said about a person or a thing as well ("when i visit ravi", "when i enter the password", "when i'm in a meeting"): only a known kind of place counts. */
    private static final Pattern ONLY_KIND = Pattern.compile("^(?:visit|visiting|enter|entering|pass|passing|in|inside|around|near to|next to|back in|(?:get|go|going|come|walk)\\s+(?:back\\s+)?(?:in|into))\\s*$");
    private static final Pattern LEAVE_FOR = Pattern.compile("^for\\s+(?:the\\s+|my\\s+)?[a-z]+(?:\\s+[a-z]+)?$");

    /** {"INFO", "moto14:place", payload}, or null. Asked for every sentence, so plain word checks come first. */
    static String[] parse(String t) {
        if (t == null || t.length() < 7 || t.length() > 170) return null;
        String said = null;
        if (t.contains("when") || t.contains("once") || t.contains("time i") || t.contains("time that i") || t.contains("soon as") || t.contains("after") || t.contains("if i") || t.contains("the m") || t.contains("in case") || t.contains("ing ")) said = there(t);
        if (said == null && (t.contains("yaad") || t.contains("gurt") || t.contains("gurut") || t.contains("remind") || t.contains("par ") || t.contains("aka ") || t.contains("appudu ") || t.contains("gane ") || t.contains(" hi ") || t.contains(" ke "))) said = indian(t);
        if (said == null && (t.contains("this") || t.contains("place") || t.contains("location") || t.contains("address") || t.contains(" here") || t.startsWith("save ") || t.startsWith("set ") || t.contains(" is at ")
                || t.contains("where") || t.contains("hai") || t.contains("idi ") || t.startsWith("ee ") || t.contains("jagah"))) said = saved(t);
        return said == null ? null : new String[]{"INFO", TARGET, said};
    }

    /** True for a whole sentence (as heard, any script) that is one job at a place: its "and" and commas belong to the task. */
    static boolean one(String heard) {
        if (heard == null || heard.length() > 400) return false;
        String t = HindiScript.has(heard) ? HindiScript.latin(heard) : TeluguScript.has(heard) ? TeluguScript.latin(heard) : heard;
        t = VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(t)).replaceFirst("");
        return parse(VoicePatterns.withoutEmptyEnding(VoicePatterns.stripRepeated(t, VoiceCommand.POLITE_START), VoiceCommand.THANKS)) != null;
    }

    private static String there(String t) {
        Matcher m;
        String read = null;
        if ((m = TASK_FIRST.matcher(t)).matches()) {
            String task = m.group(2), when = m.group(3);
            if (when.equals("if") && QUESTION_END.matcher(task).matches()) return null; // "remind me to check if i left the stove on"
            read = job("add", when, m.group(4), m.group(5), task, m.group(1), true);
        }
        if (read == null && (m = PLACE_FIRST.matcher(t)).matches()) read = job("add", m.group(2), m.group(3), m.group(4), m.group(5), m.group(1), false); // "remind me every day when i reach office to ..."
        if (read == null && (m = PLACE_THEN.matcher(t)).matches() && kindOf(m.group(4)) != null) read = job("add", m.group(2), m.group(3), m.group(4), m.group(5), m.group(1), false);
        if (read != null) return read;
        if ((m = WHEN_FIRST.matcher(t)).matches()) return job("add", m.group(1), m.group(2), m.group(3), m.group(5), m.group(4), false);
        if ((m = WHEN_DO.matcher(t)).matches()) return doing(m.group(1), m.group(2), m.group(3), m.group(4), false);
        if ((m = DO_WHEN.matcher(t)).matches() && !TWO.matcher(m.group(1)).find()) return doing(m.group(2), m.group(3), m.group(4), m.group(1), true);
        return null;
    }

    private static String doing(String when, String go, String where, String action, boolean last) {
        if (NOT_WHO.matcher(action).matches()) return null;
        if (!Pattern.matches("^(?:" + TALK + "|send)\\b.*", action)) return job("do", when, go, where, action, "", last);
        if (last && TOLD.matcher(action).matches()) return null;
        if (action.startsWith("tell ") && action.split(" ").length < 2) return null;
        return job("add", when, go, where, SEND_TO.matcher(action).replaceFirst("message "), "", last); // nobody is called or messaged by itself: a reminder to do it
    }

    private static String job(String kind, String when, String go, String where, String task, String asked, boolean last) {
        boolean out = Pattern.matches("^(?:leav|left|exit|start|set out|.*\\bout\\s+of).*", go.trim()) || go.trim().equals("out of");
        if (CLOCK_TAIL.matcher(where).find()) {
            if (last) return null; // "... when i get home at 6 pm": a reminder at 6, as before
            where = CLOCK_TAIL.matcher(where).replaceFirst("");
        }
        String place = out && LEAVE_FOR.matcher(where).matches() ? "home" // "when i leave for office": leaving home
                : ONLY_KIND.matcher(go).matches() ? kindOf(DAY_TAIL.matcher(where).replaceFirst("")) : place(where);
        if (place == null) return null;
        boolean every = EACH.matcher(when).matches() || DAILY.matcher(asked).find() || Pattern.matches("^(?:always|every\\s?day|daily)\\s.*", task);
        if (DATED.matcher(task).matches()) return null;
        for (int i = 0; i < 2; i++) task = I_MUST.matcher(TASK_TIME.matcher(task).replaceFirst("")).replaceFirst("");
        return payload(kind, out, every, place, task);
    }

    private static String payload(String kind, boolean out, boolean every, String place, String task) {
        task = task.replace('|', ' ').trim();
        return task.length() < 2 ? null : kind + "|" + (out ? "out" : "in") + "|" + (every ? "every" : "once") + "|" + place + "|" + task;
    }

    /** "on the way home", "after office", "at the office" ({@link Reword9}): no place said as such, and nothing else understood the sentence. */
    static String loose(boolean out, String where, String task) {
        String place = place(where);
        return place == null ? null : payload("add", out, false, place, task);
    }

    // ---------- Hindi-English and Telugu-English ----------
    private static final String YAAD = "(?:mujhe\\s+|muje\\s+)?(?:yaad\\s+(?:dila\\s?(?:na|dena|do|de|o|iye|yega)|dilaana|dilaao|dilwana|kara\\s?(?:na|dena|do)|karwana)|remind\\s+(?:karna|karo|kar do|kar dena|kara dena|karana))";
    private static final String GURTHU = "(?:naaku\\s+|naku\\s+|nannu\\s+)?(?:(?:gurth?u|guruth?u)\\s*(?:chey[a-z]*|chesi[a-z]*|chei|pettu)|remind\\s+(?:chey[a-z]*|chei))";
    private static final String ASK = "(?:" + YAAD + "|" + GURTHU + ")";
    private static final String REACH = "(?:pahu(?:n)?ch|paho(?:n)?ch|poho(?:n)?ch)";
    private static final String HI_IN = "(?:(?:ko\\s+|par\\s+|pe\\s+|mein\\s+|tak\\s+)?(?:" + REACH + "(?:\\s*(?:kar|ke|ne par|ne pe|ne ke baad|te hi|te he|te samay|te waqt|oo?n|u|un|un?ga|ungi|jau|jaun|jaau|jaaun|jaoo?n|jaaoon|gaya|gayi))?|(?:jaa?|aa)te\\s+hi|(?:jaa?|aa)ne\\s+(?:par|pe|ke baad)|jaa?\\s?(?:ke|kar)|aa\\s?(?:ke|kar)|jaa?(?:u|un|oo?n|aoon)|aa(?:u|un|oo?n)|reach\\s+(?:kar(?:ne par|ne pe|ke|te hi|u|un|oon)|ho(?:ne par|te hi|u|un))))";
    private static final String HI_OUT = "(?:se\\s+(?:bahar\\s+)?(?:nika?le?(?:\\s?(?:te|ne|kar|ke|oo?n|u|un|ta|ti|o|ne par|te hi))?|jaa?te)(?:\\s+(?:hi|waqt|wakt|vakt|vaqt|samay|time|par|pe|ke baad|hue|kar|ke))*|chhod(?:te|ne)\\s+(?:waqt|hi|par|samay))";
    private static final String TE_IN = "(?:(?:ki\\s+|ku\\s+|lo\\s+|loki\\s+|daggariki\\s+|daggaraku\\s+)?(?:(?:vell?|velh|cher(?:u?ku(?:nn?|o)?)?|vachh?|poy?i?)(?:aa?ka|ina?\\s?a?ppudu|ina?\\s?a?pudu|ina?\\s?a?ppudalla|a?ppudu|agane|gane|ina\\s+(?:tarvata|taruvata|tarwata|ventane|vente|roju)|ith?e|etappudu|etapudu|intarvata)|(?:reach|enter)\\s+(?:ayy?aa?ka|ayy?ina?ppudu|avvagane|avagane|ayy?ina\\s+(?:tarvata|taruvata|ventane)|ayith?e)))";
    private static final String TE_OUT = "(?:(?:nun(?:d|ch)i|num(?:d|ch)i|nunci)\\s+(?:(?:bayal?u?\\s?(?:d|th?)[eh]r|vell?|velh|vachh?)(?:aa?ka|ina?\\s?a?ppudu|ina?\\s?a?pudu|ina?\\s?a?ppudalla|agane|ina\\s+(?:tarvata|taruvata|ventane)|etappudu|etapudu|e\\s+mundu)|start\\s+ayy?(?:aa?ka|ina?ppudu))|(?:leave|exit)\\s+(?:ayy?aa?ka|ayy?ina?ppudu|avvagane|ayy?etappudu|ayy?ina\\s+(?:tarvata|taruvata)))";
    private static final String EACH_IN = "(?:(?:har\\s+baar|hamesha|har\\s+roz|roz|rozana|daily|har\\s+din|prath?i\\s?saari|prath?i\\s?sari|prath?i\\s?roju|roju|eppudu)\\s+)";
    private static final String OPENING = "^(" + EACH_IN + "?(?:jab\\s+(?:bhi\\s+|jab\\s+)?)?(?:(?:main|mai|mein|me|hum|nenu|mujhe|muje|naaku|naku|nannu)\\s+)?(?:jab\\s+(?:bhi\\s+)?)?" + EACH_IN + "?)";
    private static final String HERE_PLACE = "([a-z][a-z'. ]{1,40}?)(?:\\s+jab(?:\\s+main)?)?(?:\\s+|(?=(?:ki|ku|lo|loki|nundi|nunchi)\\s))"; // "officeki vellaka" in one word
    private static final String GO = "(" + HI_OUT + "|" + TE_OUT + "|" + HI_IN + "|" + TE_IN + ")";
    private static final String THEN = "(?:\\s+(?:to|toh|tab|tabhi|appudu))?\\s+";
    /** "ghar pahunchne par mummy ko call karne ki yaad dilana", "intiki vellaka amma ki call cheyyamani gurtu cheyyi". */
    private static final Pattern IN_TASK_ASK = Pattern.compile(OPENING + HERE_PLACE + GO + THEN + "(.+?)\\s+" + ASK + "$");
    /** "ghar pahunchte hi yaad dilana ki mummy ko call karna hai". */
    private static final Pattern IN_ASK_TASK = Pattern.compile(OPENING + HERE_PLACE + GO + THEN + ASK + "\\s+(.+)$");
    /** "mujhe yaad dilana jab main ghar pahunchu to doodh lena". */
    private static final Pattern IN_ASK_FIRST = Pattern.compile("^" + ASK + "\\s+(?:ki\\s+)?" + OPENING.substring(1) + HERE_PLACE + GO + THEN + "(.+)$");
    /** "doodh lena yaad dilana jab main ghar pahunchu". */
    private static final Pattern IN_TASK_FIRST = Pattern.compile("^(.+?)\\s+" + ASK + "\\s+((?:jab\\s+(?:bhi\\s+)?)?(?:main\\s+|mai\\s+|nenu\\s+)?)" + HERE_PLACE + GO + "(?:\\s+(?:to|toh|tab))?$");
    private static final Pattern IN_EVERY = Pattern.compile("\\b(?:har|hamesha|roz|rozana|daily|prath?i\\s?saa?ri|prath?i\\s?roju|roju|eppudu|bhi|jab jab)\\b");
    /** "ghar pahunchne par wifi on karo": something to do there. */
    private static final Pattern IN_DO = Pattern.compile(OPENING + HERE_PLACE + GO + THEN + "((?:wi-?fi|bluetooth|data|mobile data|hotspot|torch|phone|silent|dnd|music|gaana|gaane|paata|paatalu|volume|sound|light|location)\\b.*\\s(?:karo|kar do|kar dena|karna|karde|chalao|chala do|chala dena|bajao|lagao|laga do|laga dena|chey[a-z]*|pettu|pettandi|veyyi|aapu))$");

    private static String indian(String t) {
        Matcher m;
        boolean asks = t.contains("yaad") || t.contains("gurt") || t.contains("gurut") || t.contains("remind");
        if (!asks) return (m = IN_DO.matcher(t)).matches() ? local("do", m.group(1), m.group(2), m.group(3), english(m.group(4))) : null;
        if ((m = IN_ASK_FIRST.matcher(t)).matches()) return local("add", m.group(1), m.group(2), m.group(3), m.group(4));
        if ((m = IN_ASK_TASK.matcher(t)).matches()) return local("add", m.group(1), m.group(2), m.group(3), m.group(4));
        if ((m = IN_TASK_ASK.matcher(t)).matches()) return local("add", m.group(1), m.group(2), m.group(3), m.group(4));
        if ((m = IN_TASK_FIRST.matcher(t)).matches()) return local("add", m.group(2), m.group(3), m.group(4), m.group(1));
        return null;
    }

    /** "ravi ke aane par", "amma vachaka": somebody comes, unless a place is named. */
    private static final Pattern COMES = Pattern.compile("^(?:(?:ko|par|pe|mein|tak|ki|ku|lo|loki)\\s+)?(?:aa|vach).*");

    private static String local(String kind, String opening, String where, String go, String task) {
        if (Pattern.matches("^(?:kal|repu|parso|ellundi)\\s.*", where)) return null; // "kal ghar pahunchne par ...": a reminder for tomorrow, as before
        String place = COMES.matcher(go).matches() ? kindOf(DAY_LEAD.matcher(where).replaceFirst("")) : place(where);
        if (place == null) return null;
        boolean out = Pattern.matches("^(?:se|chhod|nun|num|leave|exit)[a-z]*\\s.*", go);
        return payload(kind, out, IN_EVERY.matcher(opening).find() || go.endsWith("appudalla"), place, kind.equals("do") ? task : tidyTask(task));
    }

    /** "mummy ko call karne ki" is "mummy ko call karna", "paalu konamani" is "paalu konali". */
    private static String tidyTask(String task) {
        return Pattern.replaceFirst(task.trim(), "^(?:(?:ki|to|toh|mujhe|nenu|naaku|naku|main)\\s+)+", "", "\\s+(?:ani|please)$", "", "([a-z]+[a-z])ne\\s+(?:ki|ka|ke liye|ko)$", "$1na", "\\s+(?:ki|ka|ke liye|kosam)$", "",
                "(karna|karni|karne|lena|leni|dena|deni|jaana|jana|bhejna|lana|laana|khareedna|kharidna)\\s+hai$", "$1", "komani$", "kovali", "([a-z]{2,})amani$", "$1ali").trim();
    }

    private static String english(String action) {
        String en = Spoken.hasTelugu(action) ? Spoken.telugu(action) : action;
        return en.equals(action) && Hinglish.has(action) ? Hinglish.english(action) : en;
    }

    // ---------- places the owner saves, lists and forgets ----------
    private static final String SPOT = "(?:place|location|spot|area|position|address|jagah)", KEEP = "(?:save|store|keep|remember|mark|set|name|label|tag|pin|add|note|record)";
    private static final String HERE = "(?:here|this|(?:this|the current|current|my current|my present|present|my)\\s+" + SPOT + "|where i am(?:\\s+now)?)";
    private static final Pattern THIS_IS = Pattern.compile("^(?:hey\\s+)?this\\s+is\\s+(.+?)(?:\\s+(?:save it|save this|save this place|remember it|remember this|remember this place|now|okay|ok))?$");
    private static final Pattern PLACE_IS = Pattern.compile("^this\\s+" + SPOT + "\\s+is\\s+(?:called\\s+)?(.+)$|^(.+?)\\s+is\\s+(?:here|this place|right here)$");
    private static final Pattern SAVE_AS = Pattern.compile("^" + KEEP + "\\s+(?:this\\s+|(?:my\\s+|the\\s+)?(?:current\\s+|present\\s+)?)" + SPOT + "\\s+(?:as|by the name(?: of)?|with the name|under)\\s+(.+)$|^(?:call|name)\\s+this\\s+" + SPOT + "\\s+(.+)$");
    private static final Pattern SAVE_THIS = Pattern.compile("^" + KEEP + "\\s+(?:this|it|here)\\s+as\\s+(.+)$");
    private static final Pattern I_AM_AT = Pattern.compile("^(?:i'm|im|i am)\\s+(?:now\\s+)?(?:at|in)\\s+(.+?)(?:\\s+(?:now|right now))?\\s+(?:so\\s+|and\\s+|please\\s+)*(?:save|remember|store|mark|pin|note)\\s+(?:this|it|the|my)(?:\\s+(?:current\\s+)?" + SPOT + ")?$");
    private static final Pattern I_LIVE = Pattern.compile("^(?:this is where\\s+i\\s+(live|stay|work)|i\\s+(live|stay|work)\\s+(?:here|at this place|in this place))(?:\\s+(?:save|remember) (?:it|this|this place))?$");
    private static final Pattern SAVE_AT = Pattern.compile("^(?:save|store|set|update|change)\\s+(?:the\\s+|my\\s+)?(" + SPOT + "\\s+of\\s+)?(.+?)(\\s+" + SPOT + ")?\\s+(at|as|to|in|is)\\s+(.+)$");
    private static final Pattern SAVE_HERE = Pattern.compile("^(?:save|store|set|mark|pin)\\s+(.+?)(?:\\s+" + SPOT + ")?\\s+(?:at\\s+|as\\s+|to\\s+)?" + HERE + "$");
    private static final Pattern IS_AT = Pattern.compile("^(?:the|my|our)\\s+(.+?)\\s+is\\s+at\\s+(.+)$");
    private static final Pattern STREET = Pattern.compile("\\b(?:road|rd|street|st|lane|cross|nagar|colony|hills|layout|sector|block|plot|phase|avenue|highway|circle|chowk|marg|gali|h no|house number|door number|flat number|pin ?code|puram|guda|pet|palli|extension|enclave|society)\\b");
    private static final Pattern A_TIME = Pattern.compile("^(?:around\\s+|about\\s+)?\\d{1,2}(?:[: ]\\d{2})?(?:\\s*(?:am|pm|o'clock|baje)(?:\\s.*)?|\\s+.*(?:tomorrow|today|tonight|morning|evening))?$");
    private static final Pattern YE_HAI = Pattern.compile("^(?:ye|yeh|yahi|yehi|yahan|yaha|yahaan)\\s+(?:jagah\\s+|place\\s+)?(?:hi\\s+)?(.+?)\\s+hai(?:\\s+(?:ise\\s+|isko\\s+|ye jagah\\s+)?(?:save|yaad)\\s+(?:karo|kar lo|kar do|rakho|rakhna|rakh lo))?$");
    private static final Pattern IDI = Pattern.compile("^(?:idi|ide|idhi|ee\\s+(?:place|ples|jaaga|chotu))\\s+(.+?)(?:\\s+(?:location|place))?(?:\\s+(?:(?:save|remember)\\s+(?:chey[a-z]*|chesuko)|gurth?u\\s*(?:pettuko|unchuko)))?$");
    private static final Pattern IS_JAGAH = Pattern.compile("^(?:is|iss)\\s+(?:jagah|place|location)\\s+(?:ko|ka naam)\\s+(.+?)\\s+(?:(?:ke\\s+)?naam\\s+se\\s+|bolke\\s+|karke\\s+|as\\s+)?(?:save\\s+(?:karo|kar do|kar lo|karna)|yaad\\s+(?:rakho|rakhna|rakh lo)|rakho|rakh do)$"
            + "|^ee\\s+(?:place|ples|location|jaaga)\\s?(?:ni|nu)?\\s+(.+?)\\s?(?:ga|laga|ani|peru tho)\\s+(?:save|gurth?u)\\s*(?:chey[a-z]*|chesuko|pettuko)$");
    private static final Pattern LIST = Pattern.compile("^(?:what|which|how many)\\s+(?:all\\s+)?(?:places|locations)\\s+(?:do you (?:know|remember|have)|(?:have|did) (?:you|i|we) (?:saved?|stored?|set|told you|tell you)|are (?:saved|stored)|you (?:know|have)|(?:do i|did i) have saved)(?:\\s+(?:for me|now))?$"
            + "|^(?:show|list|read|tell|open|what are|what're|see|check)\\s+(?:me\\s+)?(?:out\\s+)?(?:all\\s+)?(?:of\\s+)?(?:my|the|your)?\\s*(?:all\\s+)?(?:saved\\s+(?:places|locations)|(?:places|locations)\\s+(?:you know|you saved|you have saved|i saved|i have saved|saved)|(?:place|location|location based)\\s+reminders?)$"
            + "|^(?:show|list|what are)\\s+(?:me\\s+)?(?:all\\s+)?my\\s+(?:places|locations)$|^my\\s+(?:saved places|saved locations|place reminders|location reminders)$"
            + "|^(?:do i have|are there)\\s+any\\s+(?:place|location|saved places?|saved locations?)(?:\\s+reminders?)?$|^what\\s+(?:place|location)\\s+reminders?\\s+(?:do i have|are there|have i set|are set)$"
            + "|^(?:meri|mere|naa|na)\\s+(?:saved\\s+)?(?:places|locations|jagah)\\s+(?:dikhao|batao|chupinchu|cheppu)$|^(?:kaun\\s+)?kaun\\s?si\\s+(?:jagah|jagahe|places)\\s+(?:save|saved)\\s+(?:hai|hain)$");
    private static final String DROP = "(?:forget|delete|remove|erase|clear)";
    private static final Pattern FORGET = Pattern.compile("^" + DROP + "\\s+(?:the\\s+|my\\s+)?(?:saved\\s+)?" + SPOT + "\\s+(?:(?:called|named|of|for)\\s+)?(.+)$|^" + DROP + "\\s+(?:about\\s+)?where\\s+(.+?)\\s+is$"
            + "|^" + DROP + "\\s+(?:the\\s+|my\\s+)?(?:saved\\s+)?(.+?)\\s+" + SPOT + "$|^(.+?)\\s+(?:ki|ka)\\s+(?:location|jagah|address)\\s+(?:bhool jao|hata do|hatao|(?:delete|remove)\\s+(?:karo|kar do))$");
    private static final Pattern NOT_SAVED = Pattern.compile("\\b(?:this|that|last|current|live|shared|all|every|history|from|sharing|number|photo|phone|new|old|first|email|web|ip)\\b");

    private static String saved(String t) {
        Matcher m;
        String p;
        boolean spot = t.contains("place") || t.contains("location") || t.contains("address") || t.contains("spot") || t.contains("area") || t.contains("position") || t.contains("jagah") || t.contains("ples");
        if (t.contains("this") || t.contains("current") || t.contains(" here") || t.contains("my ")) {
            if ((m = SAVE_AS.matcher(t)).matches()) return save(name(m.group(1) != null ? m.group(1) : m.group(2)));
            if ((m = SAVE_THIS.matcher(t)).matches()) return save(Pattern.matches("^an?\\s.*", m.group(1)) ? null : kindOf(m.group(1)));
            if ((m = I_AM_AT.matcher(t)).matches()) return save(name(m.group(1)));
            if ((m = I_LIVE.matcher(t)).matches()) return save("work".equals(m.group(1) != null ? m.group(1) : m.group(2)) ? "office" : "home");
            if ((m = PLACE_IS.matcher(t)).matches()) return save(kindOf(m.group(1) != null ? m.group(1) : m.group(2)));
            if ((m = THIS_IS.matcher(t)).matches()) return save(Pattern.matches("^(?:an?|your|his|her|their)\\s.*", m.group(1)) ? null : kindOf(m.group(1)));
            if ((m = SAVE_HERE.matcher(t)).matches() && (p = kindOf(m.group(1))) != null) return save(p);
        }
        if ((t.startsWith("save ") || t.startsWith("store ") || t.startsWith("set ") || spot && (t.startsWith("update ") || t.startsWith("change "))) && (m = SAVE_AT.matcher(t)).matches()) {
            boolean named = m.group(1) != null || m.group(3) != null;
            return at(kindOf(m.group(2)), m.group(5), named || t.startsWith("save "));
        }
        if (t.contains(" is at ") && (m = IS_AT.matcher(t)).matches() && STREET.matcher(m.group(2)).find()) return at(kindOf(m.group(1)), m.group(2), true);
        if (spot || t.contains("where")) {
            if (LIST.matcher(t).matches()) return "list";
            if ((m = FORGET.matcher(t)).matches()) {
                boolean is = m.group(2) != null;
                String who = is ? m.group(2) : m.group(1) != null ? m.group(1) : m.group(3) != null ? m.group(3) : m.group(4);
                if (NOT_SAVED.matcher(who).find() || LEAD.matcher(who + " x").replaceFirst("").equals("x")) return null; // "forget my location"
                p = is ? kindOf(who) : place(who);
                return p == null ? null : "forget|" + p;
            }
        }
        if (t.startsWith("y") && (m = YE_HAI.matcher(t)).matches()) return save(kindOf(m.group(1)));
        if (spot && (m = IS_JAGAH.matcher(t)).matches()) return save(name(m.group(1) != null ? m.group(1) : m.group(2)));
        if ((t.startsWith("id") || t.startsWith("ee ")) && (m = IDI.matcher(t)).matches()) return save(kindOf(m.group(1)));
        return null;
    }

    /** A name the owner gives a place on purpose: any short one ("ravi", "second home"). */
    private static String name(String said) {
        String p = place(said);
        return p == null || p.split(" ").length > 4 || Pattern.matches("^(?:read|unread|favourite|favorite|important|done|spam|default|note|contact)$", p) ? null : p;
    }

    private static String save(String place) { return place == null ? null : "save|" + place; }

    private static String at(String place, String address, boolean sure) {
        if (place == null || A_TIME.matcher(address).matches() || Pattern.matches("^(?:my|default|an?|the)\\s.*|^(?:me|him|her|it|default|favou?rite)$", address)) return null;
        if (Pattern.matches("^" + HERE + "$", address)) return save(place);
        if (!sure && !STREET.matcher(address).find() || address.length() < 4 || !Pattern.matches(".*[a-z]{3}.*", address)) return null;
        return "saveat|" + place + "|" + address.replace('|', ' ').trim();
    }

    /** The parts of a payload: what, in/out, once/every, place, task. */
    static String[] parts(String payload) { return payload == null ? new String[0] : payload.toLowerCase(Locale.ROOT).split("\\|", 5); }
}
