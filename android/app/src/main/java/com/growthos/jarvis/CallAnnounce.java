package com.growthos.jarvis;

/**
 * "Announce calls", "turn on caller name announcement", "stop announcing calls", "don't tell me who's calling": whether
 * Jarvis says the caller's name when the phone rings (on by default, see {@link IncomingCalls}). Plain Java (unit-tested).
 */
final class CallAnnounce {
    private CallAnnounce() { }

    private static final String WHAT = "(?:calls?|callers?|caller names?|caller name announcements?|call announcements?|caller id|incoming calls?|who(?:'s| is) calling)";
    private static final Pattern ON = Pattern.compile("^(?:turn on|switch on|enable|start)\\s+" + WHAT + "(?:\\s+announcements?)?$"
            + "|^(?:announce|read out|say|speak|tell me)\\s+(?:the\\s+)?" + WHAT + "(?:\\s+(?:name|names|aloud|out loud|when (?:the phone|it) rings))*$"
            + "|^(?:caller name|call) (?:announcement|announce) (?:on|chalu karo|on karo|on cheyyi)$"
            + "|^(?:please )?(?:tell|inform|alert|notify|inform to) me (?:if|when|whenever) (?:[a-z]+(?: [a-z]+)? (?:calls|is calling|rings|phones)|(?:i get|there(?:'s| is)) an? (?:incoming )?call|an? call comes)(?: me)?$"
            + "|^(?:jab |agar )?(?:[a-z]+(?: [a-z]+)? ka call aaye|koi call (?:kare|aaye)|[a-z]+ call kare|call aaye) (?:to |toh |tab )?(?:mujhe )?(?:batana|bata dena|bata do|batao|bolna|bol dena)$"
            + "|^(?:[a-z]+(?: [a-z]+)? |evaraina |evarina )?call (?:cheste|chesthe|chesina ?ppudu|vaste|vasthe|vachinappudu|vachina ?ppudu) (?:naku )?(?:cheppu|cheppandi|cheppava)$");
    private static final Pattern OFF = Pattern.compile("^(?:turn off|switch off|disable|stop)\\s+" + WHAT + "(?:\\s+announcements?)?$"
            + "|^(?:stop|don'?t|do not|dont)\\s+(?:announcing|announce|reading out|read out|saying|say|telling me|tell me)\\s+(?:the\\s+)?" + WHAT + "(?:\\s+(?:name|names|aloud|anymore|any more))*$"
            + "|^(?:caller name|call) (?:announcement|announce) (?:off|band karo|off karo|off cheyyi)$");

    /** {"INFO", "moto14:callannounce", "on" or "off"}, or null. */
    static String[] parse(String t) {
        if (t == null || t.length() > 70 || !t.contains("call")) return null;
        if (OFF.matcher(t).matches()) return new String[]{"INFO", "moto14:callannounce", "off"};
        if (ON.matcher(t).matches()) return new String[]{"INFO", "moto14:callannounce", "on"};
        return null;
    }

    static String words(boolean on) {
        return on ? "Okay Boss, I'll say who's calling when the phone rings." : "Okay Boss, I won't announce calls. Say: announce calls, to turn it back on.";
    }
}
