package com.growthos.jarvis;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Orders for the lights, fans and plugs in the house: "turn on the bedroom light", "fan band karo", "lights aarpu", "set the
 * hall light to 40 percent", "fan speed 3", "is the fan on", "find my smart lights", "rename light 1 to bedroom light". Every
 * word of the sentence must belong to the order, and the thing must be one {@link HomePick} knows; anything else is null and
 * goes on to the other rules, so the torch, the phone's own settings, messages and reminders stay what they were. It is asked
 * at every sentence, so one without a word of the house is sent away first. Plain Java (HomeWordsTest).
 */
final class HomeWords {
    private HomeWords() { }

    private static final String KARO = "karo|karoo|karen?|karna hai|kijiyega|kar ?do|kar ?de|kar dena|kardena|karna|karke do|kijiye|kar dijiye|kariye|kar", CHEY = "chey+i?|chei|cheyu|cheyyu|cheyy?andi|cheyy?ava|cheyy?ara|chesey+i?|chesei|cheseyandi|chesi pettu|cheyy?agalava|chestava";
    private static final String DO = "(?: (?:" + KARO + "|kar sakte ho(?: kya)?|kar sakthe ho|" + CHEY + "|pettu|pettandi))?";
    private static final String ON = "(?:(?:on|onn|chalu|chaalu|chaloo|start|shuru|switch on|turn on)" + DO + "|cha+la(?:o|o na|iye| ?do| ?de| dena| dijiye)|ja+la(?:o|iye| ?do| ?de| dena| dijiye)"
            + "|ve+y+(?:i|u|andi|ava|ara)?|vei|vese(?:y+i?|i|yandi)|veliginch(?:u|andi|ey+i?)|veluginch(?:u|andi))";
    private static final String OFF = "(?:(?:off|of|band|bandh|bund|stop|switch off|switch of|turn off|turn of)" + DO + "|bu(?:jha|ja)(?:o|iye| ?do| ?de| dena| dijiye)|a+rp(?:u|andi|ey+(?:i|andi)?|esey+i?|ese?i)|a+p(?:u|andi|ey+(?:i|andi)?|esey+i?|ese?i)"
            + "|(?:th?ee?s|a+p|a+rp)i ve+y+i?|th?ees[ei]y+(?:i|andi)?|th?eesei|th?esey+i?|katt(?:u|ey+i?|esey+i?|andi)|rok(?:o| ?do))";

    private static final Pattern TURN = Pattern.compile("^(?:(?:turn|switch|put|power|shut|cut) )?(on|off|of) (.+)$"), TURN_LAST = Pattern.compile("^(?:turn|switch|put|power|shut|keep|get|i want) (.+?) (?:back )?(on|off|of)$");
    private static final Pattern START = Pattern.compile("^(start|activate|enable|stop|deactivate|disable) (.+)$");
    private static final Pattern SAID_ON = Pattern.compile("^(.+?) " + ON + "$"), SAID_OFF = Pattern.compile("^(.+?) " + OFF + "$"), ON_FIRST = Pattern.compile("^" + ON + " (.+)$"), OFF_FIRST = Pattern.compile("^" + OFF + " (.+)$");

    private static final String BIT = "(?: (?:a bit|a little|a little bit|little|slightly|much|even|some|more|by \\d{1,3}(?: percent)?))*", AMOUNT = "(?: (?:thoda|thodi|thode|sa|si|aur|bit|a|little|konchem|koncham|kasta|inka|zara|jara|some|more))*";
    private static final Pattern STEP = Pattern.compile("^(dim down|dim|brighten up|brighten|speed up|slow down|slow|increase|raise|boost|up|turn up|bring up|reduce|decrease|lower|turn down|bring down) (.+?)(?: (brightness|speed))?" + BIT + "$");
    private static final Pattern STEP_LAST = Pattern.compile("^(?:make|turn|bring|get|set|put|keep|run) (.+?)(?: (brightness|speed))?" + BIT + "(?: go)? (more bright|brighter|bright|faster|fast|quicker|higher|up|dimmer|dim|darker|softer|slower|slow|lower|down)" + BIT + "$");
    private static final String MORE = "badha(?:o|iye| ?do| ?de| dena)|pench(?:u|andi|ey+i?)|up|brighter|faster|zyada|jyada|jyaada|tez|tej|bright|fast|increase|high|ekkuva|ekkuvaga",
            LESS = "ghata(?:o|iye| ?do| ?de| dena)|th?agg?inch(?:u|andi|ey+i?)|down|dimmer|slower|kam|dheema|dheemi|dheeme|dheere|dhima|dhimi|slow|dim|low|reduce|decrease|th?akkuva|th?akkuvaga|halka|halki|mellaga";
    private static final Pattern STEP_SAID = Pattern.compile("^(.+?)(?: (brightness|speed|roshni|velugu))?(?: (?:ko|ni|nu))?" + AMOUNT + " (?:(" + MORE + ")|(" + LESS + "))(?: se)?(?:" + DO + "| chala ?o| chala ?do| jala ?o| jala ?do)$");
    private static final Pattern QUICK = Pattern.compile("speed|speed up|faster|fast|quicker|slower|slow"), GLOW = Pattern.compile("brightness|bright|brighter|more bright|dim|dimmer|brighten|darker|dim down|brighten up|roshni|velugu|softer");

    private static final Map<String, Integer> NUMBERS = new HashMap<>();
    private static void put(int from, int step, String words) { for (String same : words.split(" ")) { for (String w : same.split("\\|")) NUMBERS.put(w, from); from += step; } }
    static {
        put(1, 1, "one two three four five six seven eight nine ten"); put(1, 1, "ek do teen chaar|char paanch|panch chhe|che|chhah"); put(1, 1, "okati|oka rendu moodu|mudu naalugu|nalugu aidu|ayidu aaru|aru");
        put(15, 0, "fifteen"); put(20, 10, "twenty thirty forty|fourty fifty sixty seventy eighty ninety hundred"); put(10, 10, "das bees tees chalis|chaalis|chalees pachas|pachaas saath sattar assi nabbe sau");
        put(10, 10, "padi iravai muppai nalabhai|nalabai yabhai|yabai aravai debbai|debbhai enabhai|enabai tombhai|tombai vanda"); put(25, 0, "quarter low"); put(50, 0, "half aadha|aadhi|adha|adhi sagam|sagamu medium");
        put(100, 0, "full max maximum highest poora|pura|poori|puri purtiga|poortiga"); put(10, 0, "minimum min lowest"); put(80, 0, "high");
    }
    private static final Set<String> SHARE = new HashSet<>(Arrays.asList("quarter low half aadha aadhi adha adhi sagam sagamu medium full max maximum highest poora pura poori puri purtiga poortiga minimum min lowest high".split(" ")));
    private static final String N = "(\\d{1,3}|(?:twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety) (?:one|two|three|four|five|six|seven|eight|nine)|" + String.join("|", NUMBERS.keySet()) + ")", WHAT = "(?: (brightness|speed|level))?";
    private static final Pattern LEVEL = Pattern.compile("^(?:turn up|turn down|bring up|bring down|set|make|put|keep|change|turn|bring|dim|brighten|reduce|increase|decrease|lower|raise|adjust|run) (.+?)" + WHAT + "(?: (?:up|down))?( to| at| on)?(?: (speed|number|level))?(?: the)? " + N + "(?: (percent|speed|brightness|level))?(?: brightness)?$");
    /** "turn on the fan at speed 3": "turn on the lights at 7" is a time. */
    private static final Pattern LEVEL_ON = Pattern.compile("^(?:turn|switch|put) on (.+?)(?: (?:to|at|on|with))?(?: (speed|level))?(?: the)? " + N + "(?: (percent|speed|brightness))?$");
    private static final Pattern LEVEL_SAID = Pattern.compile("^(.+?)" + WHAT + "(?: (?:to|at|on|in|ko|ni|nu))?(?: (speed|number|no|level|brightness))? " + N + "(?: (percent|speed|brightness|level|number))?(?: brightness)?((?: (?:pe|par|per|ki|ku|ko|lo|mein|me|tak|varaku))?(?: set)?(?: (?:" + KARO + "|" + CHEY
            + "|rakho|rakh ?do|pettu|pettandi|marchu|maarchu|chala ?o|chala ?do))?)$");
    /** "the brightness of the hall light" is "the hall light brightness". */
    private static final Pattern OF = Pattern.compile("\\b(brightness|speed|level) of (.+?)(?= (?:to|by|at|a bit|a little|up|down)\\b|$)");

    private static final String LIT = "(?:on|off|of|chalu|chaalu|band|bandh|running|working|jal rah[aei]|chal rah[aei]|jal[ai]|bujh[ai])";
    private static final Pattern[] STATUS = {
            Pattern.compile("^(?:is|are|was|were) (?:any (?:of )?)?(.+?) (?:(?:still|already|currently|turned|switched|left|all) )*(?:on|off|of|running|working)(?: or (?:on|off|not))?$"),
            Pattern.compile("^(?:kya )?(.+?) (?:abhi |abhi bhi )?" + LIT + "(?: hu[aei])? (?:hai|hain|he)(?: kya)?(?: ya (?:off|band|nahi|nahin))?(?: kya)?$"),
            Pattern.compile("^(.+?) (?:(?:on|off|of)(?: lo| ayi| ayyi)?|aaripoyi|veligi) (?:undh?a+|unnay+a+|undh?i kada|unnada|unnaya ledha|undh?a ledh?a)$"), Pattern.compile("^(.+?) (?:velugut(?:h)?undh?a+|tirugut(?:h)?undh?a+)$"),
            Pattern.compile("^(?:did i|have i) (?:leave|left|turn(?:ed)? (?:on|off)|switch(?:ed)? (?:on|off)|forget to turn off) (.+?)(?: on| off)?$"),
            Pattern.compile("^(?:what's |what is |check |tell me |show )?(?:the )?(?:status|state) of (.+)$"), Pattern.compile("^(?:check |what's |what is )?(.+?) status(?: kya hai| enti| cheppu| batao| check" + DO + ")?$"), Pattern.compile("^(?:check|see|tell me) (?:if|whether) (.+?) (?:is|are) (?:still )?(?:on|off)$")};
    private static final String KIND = "((?:bedroom |hall |kitchen )?(?:lights?|bulbs?|lamps?|fans?|plugs?|devices|things))";
    private static final Pattern WHICH_ON = Pattern.compile("^(?:(?:check |tell me |show me )?(?:which|what|how many)|(?:kaun )?kaun ?s[iae]|kons[iae]|kitn[iea]|ye|ey|enni) (?:of the |of my |all )?(?:smart )?" + KIND
            + "(?: (?:are|is))?(?: (?:still|left|turned|switched))* " + LIT + "(?: lo)?(?: (?:hai|hain|undh?i|unnay+i))?(?: right now)?$");

    private static final String DET = "(?:(?:all|my|the|our|new|a|an|some|any|your|these|this|mera|meri|mere|naa|na|maa|nearby|for|of) )*", THING = "(?:lights?|bulbs?|lamps?|fans?|plugs?|sockets?|switch(?:es)?|led lights?|tube ?lights?)",
            SMART = "(?:(?:smart|wifi|wi-fi|wi fi|philips|wiz|hue|yeelight|tuya|wipro|syska|atomberg|tapo|xiaomi|mi) )+(?:home devices?|home lights?|home|house|devices?|gadgets?|appliances?|" + THING + ")", AND = "(?: and " + DET + "(?:" + SMART + "|" + THING + "))*",
            OWN = "(?:all )?(?:my|our|a new|new|the new) " + THING + AND;
    private static final Pattern[] FIND = {
            Pattern.compile("^(?:start )?(?:find|search for|scan for|scan|look for|looking for|discover|detect|locate|set ?up|connect|connect to|add|pair|link|install|configure) " + DET + SMART + AND + "(?: (?:to|with)(?: (?:you|this app|the app|this phone|my phone))?)?$"),
            Pattern.compile("^(?:find|scan for|look for|set ?up|connect|connect to|add|pair|link) " + OWN + "$"), Pattern.compile("^(?:set ?up|connect|connect to|pair|link) (?:the )" + THING + AND + "$"),
            Pattern.compile("^" + DET + SMART + AND + " (?:ko |ni |nu )?(?:(?:connect|setup|set up|add|pair|link|search|find|scan)" + DO + "|jod(?:o| ?do)|dh[ou]+ndh?(?:o| ?do)|ve[dt]h?uk+u|kanipettu|kalupu|kalpu)$")};
    private static final Pattern[] LIST = {
            Pattern.compile("^(?:(?:what|which|how many) (?:are (?:the|my) )?(?:(?:" + SMART + "|" + THING + ")" + AND + ") (?:do (?:i|we) have|have i got|can you (?:control|see)|are (?:there|connected|saved|set up|added))|what are (?:my|the) " + SMART + "s?)$"),
            Pattern.compile("^(?:list|show|show me|view|see|open|check) " + DET + SMART + AND + "$"), Pattern.compile("^(?:list|show|show me) (?:all )?(?:my|our|the) " + THING + AND + "$"), Pattern.compile("^(?:my |mera |naa )?smart (?:home|devices)(?: (?:kholo|khol do|open(?: " + "(?:" + KARO + "|" + CHEY + "))?|dikhao|dikha do|chupinchu|chupinchandi|chupi|batao|cheppu|list))?$"),
            Pattern.compile("^(?:mere paas |naa daggara |mere |naa )?(?:kaun ?s[iea]|kitn[iea]|enni|ye|ey) " + SMART + " (?:hai|hain|unnay+i|connected hai|connected hain)$")};

    private static final String ABOUT_HOUSE = "(?:the |my |our |mere |naa )?(?:smart (?:home devices|home list|home|devices?|lights?|device list|things)|home devices?|devices? list)", GONE = "(?:hata(?:o| ?do)|nikal(?:o| ?do)|th?ees[ei]y+i?|th?esey+i?|(?:delete|remove)" + DO + ")";
    private static final Pattern[] FORGET = {Pattern.compile("^(?:remove|forget|delete|unlink|disconnect|take) (.+?) (?:from|off|out of) " + ABOUT_HOUSE + "$"), Pattern.compile("^" + ABOUT_HOUSE + " (?:se|nunchi|nundi|nunchi|lo nunchi|lonchi) (.+?) " + GONE + "$"), Pattern.compile("^(.+?) " + ABOUT_HOUSE + " (?:se|nunchi|nundi|lo nunchi|lonchi) " + GONE + "$")};
    private static final Pattern[] RENAME = {Pattern.compile("^(?:rename|re name) (.+?) (?:to|as|into) (.+)$"), Pattern.compile("^(?:change|set) (?:the )?name of (.+?) (?:to|as) (.+)$"), Pattern.compile("^(?:change|set) (.+?) name (?:to|as) (.+)$"),
            Pattern.compile("^(.+?) ka naam (?:badal ?kar |badal ke |change karke )?(.+?) (?:rakho|rakh ?do|rakh dena|rakhna|" + KARO + ")$"), Pattern.compile("^(.+?) (?:ki|ku|ni) (.+?) (?:ani |ane )?(?:peru|name) (?:pettu|pettandi|ivvu)$"),
            Pattern.compile("^(.+?) (?:peru|name) (?:ni |nu )?(.+?) (?:ga |ani |ki |ku )?(?:marchu|maarchu|marchandi|pettu|pettandi|" + CHEY + ")$")};

    /** The phone's own things: never the house. The second: only when a device is called just that ("music lamp", "night light"). */
    private static final Pattern PHONE = Pattern.compile("\\b(?:wi ?fi|bluetooth|data|hotspot|internet|torch|flash|flash ?lights?|phone|mobile)\\b"), PHONE_TOO = Pattern.compile("\\b(?:music|songs?|alarms?|volume|sound|screen|camera|notifications?|timer|location|mode|video|night ?lights?)\\b");
    private static final String[] HINTS = {"light", "lite", "fan", "bulb", "lamp", "batti", "pankh", "smart", "everything", "devices", "sab", "anni", "pan", "plug", "led", "deepam", "wiz", "yeelight", "hue "};
    private static final Pattern POLITE = Pattern.compile("^(?:please|pls|hey|hi|can you|could you|will you|would you|i want you to|kindly|go ahead and|bhai|bhaiya|yaar|boss|zara|jara|jaldi se|jaldi|abhi|ippudu|now|and|then|also|just|help me|let's|lets) "),
            THANKS = Pattern.compile("(?: (?:please|pls|plz|for me|now|right now|boss|yaar|yar|bhai|na|naa|ra|raa|re|ji|jaldi se|jaldi|abhi|ippudu|thanks|thank you|jarvis|kalki|quickly|immediately|too|also|bhi|kooda))+$");

    private static final Pattern IT = Pattern.compile("\\b(?:it|that|this|them|those|these|isko|ise|usko|use|dinni|deenni|daanni|vaatini)\\b"), HOW_MUCH = Pattern.compile("^(?:a (?:bit|little)|little|thoda|thodi|konchem|much|even|more) .+|^(?:brighter|dimmer|faster|slower|full speed|full brightness|speed .+|\\d{1,3} percent)$");
    private static final Pattern TOO = Pattern.compile("^(?:(?:and|also|aur|same for) )*(?:the )?(.+?)(?: (?:too|also|as well|bhi|kuda|kooda))$|^(?:and|also|aur|same for) (?:the )?(.+)$");

    private static final Pattern IN_HOUSE = Pattern.compile("(?:^|.* )(?:lights?|bulbs?|lamps?|tube ?lights?|batti(?:yan?)?|battilu|leds?|deepam|deepalu|fans?|pankh[ae]|pankhalu|plugs?|sockets?|everything.*)(?: .*)?");

    /** Clearly about the house. A device that is called like something on the phone ("do not disturb", "Spotify") is not: there the phone's own meaning comes first. */
    static boolean sure(VoiceCommand c) { return c.message.isEmpty() || c.target.matches("rename|forget") || IN_HOUSE.matcher(c.message).matches(); }

    /** What these words mean right after an order: "make it 3", "a bit faster", "and the hall light too". Null = nothing about the house. */
    static VoiceCommand after(VoiceCommand last, String t, List<HomeDevice> saved) {
        if (saved.isEmpty() || t.length() > 60 || HomeOrder.of(last.target) == null) return null;
        if (IT.matcher(t).find()) { VoiceCommand c = command(IT.matcher(t).replaceFirst(Matcher.quoteReplacement(last.message)), saved); return c != null && HomeOrder.of(c.target) != null ? c : null; }
        if (HOW_MUCH.matcher(t).matches()) { VoiceCommand c = command(last.message + " " + t, saved); return c != null ? c : command("make the " + last.message + " " + t, saved); }
        Matcher m = TOO.matcher(t);
        return m.matches() && last.target.matches("on|off") ? command("turn " + last.target + " the " + (m.group(1) != null ? m.group(1) : m.group(2)), saved) : null;
    }

    /** What to do in the house, or null when the sentence is about something else. */
    static VoiceCommand command(String text, List<HomeDevice> saved) {
        if (text == null || text.length() > 140) return null;
        boolean native_ = TeluguScript.has(text) || HindiScript.has(text);
        if (!native_ && !hint(text.toLowerCase(Locale.ROOT), saved)) return null;
        String t = Reword12.plain(text.indexOf('%') < 0 ? text : text.replace("%", " percent "));
        if (native_) { // each word in the spelling the rules know
            String[] w = t.split(" ");
            for (int i = 0; i < w.length; i++) w[i] = HomePick.spell(w[i]);
            t = String.join(" ", w);
            if (!hint(t, saved)) return null;
        }
        t = THANKS.matcher(VoicePatterns.stripRepeated(t, POLITE)).replaceFirst("").replace("per cent", "percent").replace(" please ", " ");
        if (t.indexOf(' ') < 0) return null;
        if (any(FIND, t)) return made("find", "");
        if (any(LIST, t)) return made("list", "");
        if (saved == null || saved.isEmpty()) return null;
        if (t.contains("pan") && hasFan(saved)) t = Pattern.replaceAll(t, "\\bpan\\b", "fan");
        VoiceCommand c = about(t, saved);
        if (c == null) c = status(t, saved);
        if (c == null) c = onOff(t, saved);
        if (c == null && t.contains(" of ")) t = OF.matcher(t).replaceFirst("$2 $1");
        if (c == null) c = level(t, saved);
        return c != null ? c : step(t, saved);
    }

    private static VoiceCommand made(String order, String which) { return new VoiceCommand(VoiceCommand.Type.HOME_DEVICE, order, which); }
    private static boolean any(Pattern[] all, String t) { for (Pattern p : all) if (p.matcher(t).matches()) return true; return false; }
    private static boolean hasFan(List<HomeDevice> saved) {
        for (HomeDevice d : saved) if (Pattern.matches("(?i).*\\bpan\\b.*", d.name)) return false;
        for (HomeDevice d : saved) if (HomePick.fan(d)) return true;
        return false;
    }

    /** A word of the house, or of a saved thing's name or room, is in it. */
    private static boolean hint(String t, List<HomeDevice> saved) {
        for (String h : HINTS) if (t.contains(h)) return true;
        if (saved != null) for (HomeDevice d : saved) for (String own : new String[]{d.name, d.room}) for (int i = 0, j; i < own.length(); i = j + 1) {
            j = own.indexOf(' ', i);
            if (j < 0) j = own.length();
            if (j > i && t.contains(own.substring(i, j).toLowerCase(Locale.ROOT)) || own.charAt(i) > 'z') return true;
        }
        return false;
    }

    /** The saved things these words mean; none for the phone's own things. */
    private static HomePick pick(String which, List<HomeDevice> saved) {
        boolean named = false;
        if (which.indexOf(' ') > 0) for (HomeDevice d : saved) named |= HomePick.clean(d.name).equals(which);
        return PHONE.matcher(which).find() || !named && PHONE_TOO.matcher(which).find() ? HomePick.pick(null, saved) : HomePick.pick(which, saved);
    }

    private static VoiceCommand order(String order, String said, List<HomeDevice> saved) {
        String which = HomePick.clean(said);
        return which.equals("sab") || which.equals("all") || pick(which, saved).devices.isEmpty() ? null : made(order, which);
    }

    /** rename and forget. */
    private static VoiceCommand about(String t, List<HomeDevice> saved) {
        if (t.startsWith("call ") || t.startsWith("name ")) return called(t.substring(5), saved);
        for (Pattern p : RENAME) {
            Matcher m = p.matcher(t);
            if (m.matches()) { VoiceCommand c = renamed(HomePick.clean(m.group(1)), m.group(2), saved); if (c != null) return c; }
        }
        for (Pattern p : FORGET) {
            Matcher m = p.matcher(t);
            if (m.matches() && !Pattern.matches("(?:everything|anni|all|sab).*", m.group(1))) return order("forget", m.group(1), saved);
        }
        return null;
    }

    /** "light 1 bedroom light": a device's whole name, then the new one. Any other "call" is a phone call. */
    private static VoiceCommand called(String t, List<HomeDevice> saved) {
        for (int i = t.indexOf(' '); i > 0; i = t.indexOf(' ', i + 1)) {
            String name = HomePick.clean(t.substring(0, i));
            boolean thing = false, known = false;
            for (String w : name.split(" ")) thing |= HomePick.kind(w) != null;
            for (HomeDevice d : saved) known |= HomePick.clean(d.name).equals(name);
            if (thing && known) return renamed(name, t.substring(i + 1).replaceFirst("^as ", ""), saved);
        }
        return null;
    }

    private static VoiceCommand renamed(String from, String said, List<HomeDevice> saved) {
        String to = HomePick.clean(said);
        HomePick p = HomePick.pick(from, saved);
        return to.isEmpty() || to.length() > 40 || to.equals(from) || p.devices.isEmpty() || p.devices.size() > 1 && p.ask == null ? null : made("rename", from + " > " + to);
    }

    private static VoiceCommand status(String t, List<HomeDevice> saved) {
        Matcher m = WHICH_ON.matcher(t);
        if (m.matches()) {
            String which = m.group(1);
            return order("status", which.endsWith("devices") || which.endsWith("things") ? "everything" : which.endsWith("s") ? which : which + "s", saved);
        }
        if (t.equals("is everything working") || t.equals("is everything running")) return null; // asks how Jarvis is
        for (Pattern p : STATUS) if ((m = p.matcher(t)).matches()) {
            VoiceCommand c = order("status", t.contains(" any ") && HomePick.kind(m.group(1)) != null && !m.group(1).endsWith("s") ? m.group(1) + "s" : m.group(1), saved); // "is any light on"
            if (c != null) return c;
        }
        return null;
    }

    private static VoiceCommand onOff(String t, List<HomeDevice> saved) {
        Matcher m = TURN.matcher(t);
        VoiceCommand c = m.matches() ? order(m.group(1).equals("on") ? "on" : "off", m.group(2), saved) : null;
        if (c != null) return c;
        if ((m = TURN_LAST.matcher(t)).matches()) return order(m.group(2).equals("on") ? "on" : "off", m.group(1), saved);
        boolean all = Pattern.matches(".*\\b(?:everything|sab kuch|anni)\\b.*", t), stops = Pattern.matches(".*\\b(?:stop|start|a+p\\w+|th?e+s\\w+|rok\\w*|ve+[sy]\\w*)\\b.*", t);
        if (all && stops && !Pattern.matches(".*(?:light|fan|pankh|bulb|lamp|batti).*", t)) return null; // "stop everything", "anni teesey" are about what Jarvis is doing
        if ((m = START.matcher(t)).matches()) return order(Pattern.matches("start|activate|enable", m.group(1)) ? "on" : "off", m.group(2), saved);
        Pattern[] ways = {SAID_ON, SAID_OFF, ON_FIRST, OFF_FIRST};
        for (int i = 0; i < ways.length; i++) if ((m = ways[i].matcher(t)).matches()) { c = order(i % 2 == 0 ? "on" : "off", m.group(1), saved); if (c != null) return c; }
        return null;
    }

    private static VoiceCommand level(String t, List<HomeDevice> saved) {
        Matcher m = LEVEL.matcher(t = t.replace(" full on", " full"));
        if (m.matches()) { VoiceCommand c = level(m.group(1), words(m.group(2), m.group(4), m.group(6)), m.group(5), m.group(3) != null, saved); if (c != null) return c; }
        if ((m = LEVEL_ON.matcher(t)).matches()) return m.group(2) != null || m.group(4) != null || SHARE.contains(m.group(3)) ? level(m.group(1), words(m.group(2), m.group(4)), m.group(3), true, saved) : null;
        return (m = LEVEL_SAID.matcher(t)).matches() ? level(m.group(1), words(m.group(2), m.group(3), m.group(5)), m.group(4), !m.group(6).isEmpty(), saved) : null;
    }

    /** A plug is only on or off. */
    private static boolean canStep(HomeDevice d) { return HomePick.light(d) || HomePick.fan(d); }

    private static String words(String... groups) { return " " + String.join(" ", groups) + " "; }

    /** said: "speed", "percent", "brightness" around the number; asked: "to 3", "3 pe karo", so a bare number is one. */
    private static VoiceCommand level(String thing, String said, String number, boolean asked, List<HomeDevice> saved) {
        String which = HomePick.clean(thing);
        HomePick p = pick(which, saved);
        if (p.devices.isEmpty()) return null;
        int n = 0;
        for (String w : number.split(" ")) n += NUMBERS.containsKey(w) ? NUMBERS.get(w) : Integer.parseInt(w);
        boolean percent = said.contains(" percent "), speed = said.contains(" speed "), glow = said.contains(" brightness "), share = SHARE.contains(number), fans = true, lights = true;
        for (HomeDevice d : p.devices) { if (!canStep(d)) return null; fans &= HomePick.fan(d); lights &= HomePick.light(d); }
        if (n > 100 || speed && !fans || glow && !lights || !fans && !lights && !percent && !share) return null;
        boolean bare = !percent && !speed && !glow && !share && !said.contains(" level ");
        if (bare && !asked && (!fans || !said.contains(" number ") && !Character.isDigit(number.charAt(0)))) return null;
        if (bare) for (HomeDevice d : saved) if (HomePick.clean(d.name).equals(which + " " + n)) return null; // "fan 3" is the name of one
        if (n == 0) return made("off", which);
        return made((fans && !percent && !share && n < 10 ? HomeOrder.speed(n) : HomeOrder.level(n)).toString(), which);
    }

    private static VoiceCommand step(String t, List<HomeDevice> saved) {
        Matcher m = STEP.matcher(t);
        if (m.matches()) return step(Pattern.matches("brighten.*|speed up|increase|raise|boost|up|turn up|bring up", m.group(1)), m.group(2), m.group(1), m.group(3), saved);
        if ((m = STEP_LAST.matcher(t)).matches()) return step(Pattern.matches("more bright|bright|brighter|fast|faster|quicker|higher|up", m.group(3)), m.group(1), m.group(3), m.group(2), saved);
        return (m = STEP_SAID.matcher(t)).matches() ? step(m.group(3) != null, m.group(1), m.group(3) != null ? m.group(3) : m.group(4), m.group(2), saved) : null;
    }

    private static VoiceCommand step(boolean up, String thing, String how, String of, List<HomeDevice> saved) {
        String which = HomePick.clean(thing), all = (of == null ? "" : of) + "|" + how;
        HomePick p = pick(which, saved);
        for (HomeDevice d : p.devices) for (String w : all.split("\\|"))
            if (!canStep(d) || QUICK.matcher(w).matches() && !HomePick.fan(d) && !(w.equals("slow") || w.equals("fast")) || GLOW.matcher(w).matches() && !HomePick.light(d)) return null; // no "fan brightness"
        return p.devices.isEmpty() ? null : made(up ? "up" : "down", which);
    }
}
