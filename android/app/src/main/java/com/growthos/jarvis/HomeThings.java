package com.growthos.jarvis;

import java.util.List;
import java.util.function.Supplier;

/**
 * What Jarvis can't do and nobody told: "turn on the fan", "AC band karo", "TV on chey" (it looked like a job for the AI, which
 * can't reach them either), and "what's my OTP" (it explained what an OTP is). One honest line, and nothing is done. With an app
 * for smart things on the phone ("Google Home", "Smart Life") the request goes on as before: that app may do it.
 * Plain Java (HomeThingsTest).
 */
final class HomeThings {
    private HomeThings() { }

    private static final String ROOM = "(?:(?:bed ?room|living room|drawing room|dining room|bath ?room|kitchen|hall|room|house|home|ghar|illu|inti|balcony|porch|garden|office|hostel)(?:'s| ka| ki| ke| lo| loni)? )";
    private static final String THING = "(" + ROOM + "?(?:ceiling fan|exhaust fan|table fan|fans?|a ?c|air ?conditioner|air cooler|cooler|geyser|gey?ser|water heater|room heater|heater|tv|t v|television|tube ?lights?|led lights?|bulbs?|night lamp|lamps?|lights|water motor|motor|water pump|washing machine|"
            + "fridge|refrigerator|microwave|oven|induction(?: stove)?|gas(?: stove)?|stove|mixer|grinder|smart plug|plug|inverter|water purifier|vacuum(?: cleaner)?|robot vacuum)|" + ROOM + "lights?)";
    private static final String DO = "(?:karo|kar ?do|kar dena|kardena|karna|chey|cheyi|cheyyi|cheyandi|cheyyandi|cheyava|cheyyava|pettu)";
    private static final Pattern SWITCH = Pattern.compile("(?:please )?(?:can you |could you )?(?:(?:turn|switch|put) (?:on|off) (?:the |my |our )?" + THING + "|(?:turn|switch|put) (?:the |my |our )?" + THING + " (?:on|off)|(?:start|stop) (?:the |my |our )?" + THING
            + "|(?:the |my |mera |meri |naa? )?" + THING + "(?: ko| ni| nu)? (?:(?:on|off|chalu|chaalu|band|bandh|start|stop)(?: " + DO + ")?|chalao|chala do|jalao|jala do|bujhao|bujha do|veyyi|vey|veyyandi|aapu|aapey|aapeyi|aapeyyi|aarpu|kattey|katteyi))(?: please)?");
    private static final Pattern DOOR = Pattern.compile("(?:please )?(?:open|close|shut|lock|unlock) (?:the |my |our )?((?:garage |main |front |back )?(?:door|gate|shutter)|curtains?|blinds?|windows)(?: please)?|(?:the |my )?((?:main |garage )?(?:door|gate|darwaza|darwaja|talupu|gate)) (?:ko |ni )?(?:open|close|lock|band|kholo|khol do|teeyi|teey|veyyi|mooyi)(?: " + DO + ")?");
    private static final Pattern OTP = Pattern.compile("(?:what(?:'s| is|s| was) (?:my|the) (?:new |latest |last )?otp(?: code| number)?|(?:read|tell me|say|show me|give me|check|find)(?: out)? (?:my|the) (?:new |latest |last )?otp(?: code| number| aloud| out loud)?"
            + "|(?:mera|meri|naa?|my) otp (?:kya hai|kya he|batao|bata do|bolo|cheppu|cheppandi|enti|entha|enta|chadhuvu|chaduvu|padho)|otp (?:batao|bata do|bolo|cheppu|cheppandi|padho|padhkar sunao|chadhuvu|chaduvu|kya aaya(?: hai)?|entha|enta))");
    /** Apps that switch things in a house. */
    private static final Pattern SMART = Pattern.compile("(?i).*\\b(?:google home|home assistant|smart life|smart ?things|tuya|alexa|mi home|xiaomi home|homemate|atomberg|wipro|syska|havells|hue|kasa|tapo|thinq|realme link|jio ?home|mi remote|remote|fire tv|google tv|android tv|smart home).*");

    /** The apps that switch lights and fans, the ones that know most brands first. */
    private static final String[] BY_APP = {"google home", "smart life", "tuya", "home assistant", "smartthings", "mi home", "xiaomi home", "tapo", "kasa", "atomberg", "homemate", "wipro", "syska", "havells", "qubo", "wiz", "yeelight", "alexa"};
    private static final Pattern HOT = Pattern.compile(".*\\b(?:gas|stove|oven|induction|microwave|vacuum|motor|pump)\\b.*");
    private static final Pattern OFF = Pattern.compile(".*\\b(?:off|band|bandh|stop|bujhao|bujha|aapu|aapey|aapeyi|aapeyyi|aarpu|kattey|katteyi)\\b.*");

    /** "Turn on the fan" with Google Home (or the brand's own app) on the phone: the screen job that does it there. Null = something else, or no such app. */
    static VoiceCommand byApp(String heard, VoiceCommand c, Supplier<List<AppMatcher.App>> apps) {
        if (heard == null || c == null || c.type != VoiceCommand.Type.UNKNOWN || heard.length() > 80) return null;
        String t = Reword12.plain(heard), thing = null;
        Matcher m = SWITCH.matcher(t);
        if (m.matches()) for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) thing = m.group(g);
        if (thing == null || HOT.matcher(thing).matches()) return null;
        List<AppMatcher.App> on = apps.get();
        if (on == null) return null;
        for (String name : BY_APP) for (AppMatcher.App a : on) if ((" " + a.label.toLowerCase(java.util.Locale.ROOT) + " ").contains(" " + name + " "))
            return new VoiceCommand(VoiceCommand.Type.SCREEN_TASK, "", "open " + a.label + " and turn " + (OFF.matcher(t).matches() ? "off" : "on") + " the " + thing);
        return null;
    }

    /** What Jarvis says instead of doing it, or null when it is something else. apps = what is on the phone, asked only when it matters. */
    static String cant(String heard, VoiceCommand c, Supplier<List<AppMatcher.App>> apps) {
        if (heard == null || c == null || heard.length() > 80) return null;
        String t = Reword12.plain(heard);
        if ((c.type == VoiceCommand.Type.UNKNOWN || c.type == VoiceCommand.Type.RECALL) && OTP.matcher(t).matches()) return "Boss, I never read OTPs or codes aloud. Swipe down from the top of the screen to see it in your notifications.";
        if (c.type != VoiceCommand.Type.UNKNOWN && c.type != VoiceCommand.Type.OPEN_APP && c.type != VoiceCommand.Type.CLOSE_APP) return null;
        Matcher m = SWITCH.matcher(t);
        String thing = null;
        if (m.matches()) for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null) thing = m.group(g);
        if (thing == null && (m = DOOR.matcher(t)).matches()) thing = m.group(1) != null ? m.group(1) : "door";
        if (thing == null) return null;
        List<AppMatcher.App> on = apps.get();
        if (on != null) for (AppMatcher.App a : on) if (SMART.matcher(a.label).matches() || c.type == VoiceCommand.Type.OPEN_APP && a.label.equalsIgnoreCase(c.target)) return null;
        return "Boss, I can't reach the " + thing.replaceAll("^t v$", "TV").replaceAll("^tv$", "TV").replaceAll("^a ?c$", "AC") + " from this phone, so I haven't done anything. If it's a smart one, say: find my smart lights.";
    }
}
